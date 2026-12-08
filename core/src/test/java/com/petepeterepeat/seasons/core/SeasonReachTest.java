// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.reach.Reach;
import com.petepeterepeat.seasons.core.reach.SeasonContexts;
import com.petepeterepeat.seasons.core.reach.SeasonFacts;
import com.petepeterepeat.seasons.core.reach.SeasonPlaceholders;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What other plugins read of the season (M15): placeholders and permission contexts, both from one
 * snapshot made on the server thread and read from any thread.
 */
class SeasonReachTest {
  private static final String WORLD = "minecraft:overworld";

  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private Reach reach;
  private SeasonPlaceholders placeholders;

  private final Webhooks webhooks =
      new Webhooks() {
        @Override
        public void post(URI webhook, String content) {}

        @Override
        public void close() {}
      };

  @BeforeEach
  void setUp() throws IOException {
    Path world = dir.resolve("world/seasons");
    Files.createDirectories(world.resolve("data"));
    Files.createDirectories(world.resolve("seasons"));
    Files.writeString(
        world.resolve("seasons/3.yml"),
        """
        schema-version: 1
        season: 3
        spawn: { dimension: minecraft:overworld, pos: [3000, 64, 0] }
        zones:
          farm: { dimension: minecraft:overworld, shape: { box: { min: [800, 0, 800], max: [810, 100, 810] } }, mode: no-build }
        """);
    Files.createDirectories(dir.resolve("plugins/Seasons"));
    new SeasonStore(world.resolve("data/season.json"), new SerialWriter(Runnable::run))
        .save(
            SeasonState.start(3, Stage.FRONTIER, Optional.of(fake.clock.instant()))
                .withLaunchApplied())
        .join();
    seasons =
        new Seasons(
            fake.platform(new Capabilities(EnumSet.allOf(Capability.class)), dir),
            "1.2.3",
            fake.clock,
            webhooks,
            MapPublisher.NONE,
            Map.of(),
            new SerialWriter(Runnable::run),
            Optional.empty());
    seasons.start();
    reach = seasons.reach().orElseThrow();
    reach.wantBoards();
    placeholders =
        new SeasonPlaceholders(
            reach::facts,
            () -> seasons.configSnapshot().messages(),
            () -> seasons.configSnapshot().config().placeholders().playerZone(),
            reach::measuresNamed,
            fake.clock);
  }

  @AfterEach
  void stop() {
    seasons.stop();
  }

  @Test
  void placeholdersSayTheSeasonAndRanksButNothingOfHiddenPlayers() {
    PlayerRef alex = join("Alex", 90);
    PlayerRef sam = join("Sam", 30);
    tick();

    assertThat(placeholders.answer(Optional.empty(), "season")).isEqualTo("3");
    assertThat(placeholders.answer(Optional.empty(), "phase")).isEqualTo("active");
    assertThat(placeholders.answer(Optional.empty(), "stage")).isEqualTo("frontier");
    assertThat(placeholders.answer(Optional.empty(), "days")).isEqualTo("1");
    eventually(() -> {
      assertThat(placeholders.answer(Optional.empty(), "top_play-time_1_name")).isEqualTo("Alex");
      assertThat(placeholders.answer(Optional.of(sam.id().uuid()), "rank_play-time"))
          .isEqualTo("2");
    });
    assertThat(placeholders.answer(Optional.empty(), "top_play-time_9_name")).isEmpty();
    // Not a measure placeholders may name: nothing, and no baselines started for it.
    assertThat(placeholders.answer(Optional.empty(), "top_killed:zombie_1_name")).isEmpty();
    assertThat(placeholders.answer(Optional.empty(), "nonsense")).isEmpty();

    seasons.setLeaderboardHidden(alex.id().uuid(), true).join();
    seasons.measures().orElseThrow().forget();
    eventually(() -> {
      assertThat(placeholders.answer(Optional.empty(), "top_play-time_1_name")).isEqualTo("Sam");
      assertThat(placeholders.answer(Optional.of(alex.id().uuid()), "rank_play-time")).isEmpty();
      assertThat(placeholders.answer(Optional.of(alex.id().uuid()), "stat_play-time")).isEmpty();
    });
  }

  @Test
  void theZonePlaceholderIsOffUnlessTurnedOnAndContextsFollowTheZones() {
    PlayerRef alex = join("Alex", 10);
    List<Optional<UUID>> told = new ArrayList<>();
    reach.onContextsChanged(told::add);
    fake.player(alex).position = new Position(WORLD, 805, 64, 805, 0, 0);
    tick();

    assertThat(placeholders.answer(Optional.of(alex.id().uuid()), "zone")).isEmpty();
    SeasonContexts contexts = new SeasonContexts(reach::facts);
    assertThat(contexts.of(alex.id().uuid()))
        .containsEntry(SeasonContexts.PHASE, Set.of("active"))
        .containsEntry(SeasonContexts.STAGE, Set.of("frontier"))
        .containsEntry(SeasonContexts.ZONE, Set.of("farm"));
    assertThat(told).contains(Optional.of(alex.id().uuid()));
    assertThat(contexts.potential().get(SeasonContexts.ZONE)).contains("farm", "none");

    fake.player(alex).position = new Position(WORLD, 3000, 64, 0, 0, 0);
    tick();
    assertThat(contexts.of(alex.id().uuid())).containsEntry(SeasonContexts.ZONE, Set.of("none"));
  }

  @Test
  void readsFromOtherThreadsNeverWaitOrFail() throws Exception {
    join("Alex", 10);
    tick();
    var pool = Executors.newFixedThreadPool(4);
    CountDownLatch done = new CountDownLatch(4);
    List<String> seen = java.util.Collections.synchronizedList(new ArrayList<>());
    for (int i = 0; i < 4; i++) {
      pool.execute(() -> {
        for (int n = 0; n < 2000; n++) {
          seen.add(placeholders.answer(Optional.empty(), "season"));
          SeasonFacts facts = reach.facts();
          assertThat(facts).isNotNull();
        }
        done.countDown();
      });
    }
    for (int n = 0; n < 50; n++) {
      tick();
    }
    assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
    pool.shutdown();
    assertThat(seen).containsOnly("3");
  }

  private PlayerRef join(String name, long minutes) {
    PlayerRef player = fake.join(name);
    fake.sessions.joined(player, false);
    fake.player(player).statistics.put("minecraft:play_time", 20L * 60 * minutes);
    fake.player(player).position = new Position(WORLD, 3000, 64, 0, 0, 0);
    return player;
  }

  private void tick() {
    fake.clock.advance(Duration.ofSeconds(1));
    fake.tick();
  }

  private void eventually(Runnable check) {
    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (true) {
      try {
        check.run();
        return;
      } catch (AssertionError e) {
        if (System.nanoTime() > until) {
          throw e;
        }
      }
      tick();
      try {
        Thread.sleep(20);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }
}
