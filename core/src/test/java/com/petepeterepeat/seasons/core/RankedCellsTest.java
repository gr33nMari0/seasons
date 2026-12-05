// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Cells by rank and decorating with Homecoming (1.8.0): the best on {@code cells.rankBy} gets the
 * cell nearest the hub, wherever the gallery's cells were tagged; and {@code decorating.opens:
 * homecoming} opens the window, hands out the cells and tells everyone, the moment Homecoming
 * comes.
 */
class RankedCellsTest {
  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private final List<String> posts = new ArrayList<>();

  private final Webhooks webhooks =
      new Webhooks() {
        @Override
        public void post(URI webhook, String content) {
          posts.add(content);
        }

        @Override
        public void close() {}
      };

  @BeforeEach
  void setUp() throws IOException {
    Path world = dir.resolve("world/seasons");
    Files.createDirectories(world.resolve("galleries"));
    Files.createDirectories(world.resolve("data"));
    Files.createDirectories(world.resolve("seasons"));
    // Tagged west to east; the hub is to the east, so c3 is nearest it.
    Files.writeString(
        world.resolve("galleries/season-3.yml"),
        """
        schema-version: 1
        id: season-3
        season: 3
        bounds: { min: [0, 60, 0], max: [30, 80, 20] }
        entry: { pos: [29, 64, 10] }
        assignment: ranked
        cells:
          c1:
            bounds: { min: [4, 60, 4], max: [8, 70, 8] }
            anchors:
              - { type: figure, pos: [6, 64, 7] }
          c2:
            bounds: { min: [10, 60, 4], max: [14, 70, 8] }
            anchors:
              - { type: figure, pos: [12, 64, 7] }
          c3:
            bounds: { min: [16, 60, 4], max: [20, 70, 8] }
            anchors:
              - { type: figure, pos: [18, 64, 7] }
        """);
    Files.writeString(
        world.resolve("hall.yml"),
        """
        schema-version: 1
        hub: { min: [31, 60, 0], max: [40, 80, 20] }
        spawn: { pos: [35, 64, 10] }
        """);
    Files.writeString(
        world.resolve("seasons/3.yml"),
        "schema-version: 1\nseason: 3\nspawn: { pos: [3000, 64, 0] }\n");
    Files.createDirectories(dir.resolve("plugins/Seasons"));
    Files.writeString(
        dir.resolve("plugins/Seasons/secrets.yml"),
        "schema-version: 1\ndiscordWebhook: \"https://discord.example/hook\"\n");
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
  }

  @AfterEach
  void stop() {
    seasons.stop();
  }

  private List<String> run(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.getFirst(), source, command);
    return source.text();
  }

  private String owner(String cell) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(1), source, "/hof cell info " + cell);
    return source.text().getFirst();
  }

  private final Map<String, PlayerRef> players = new java.util.HashMap<>();

  /** Alex, Sam and Kim play, Sam the most and Alex the least. */
  private void played() {
    for (String name : List.of("Alex", "Sam", "Kim")) {
      PlayerRef player = fake.join(name);
      fake.sessions.joined(player, false);
      players.put(name, player);
    }
    stat("Alex", "minecraft:play_time", 20L * 60 * 10);
    stat("Sam", "minecraft:play_time", 20L * 60 * 90);
    stat("Kim", "minecraft:play_time", 20L * 60 * 40);
  }

  /**
   * Waits for the cells to go out: the ranking reads statistics on a worker, and the fake server
   * runs what it hands back to the server thread on that worker's thread at once.
   */
  private void handedOut() {
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until
        && List.of("c1", "c2", "c3").stream().anyMatch(c -> owner(c).contains("free"))) {
      fake.tick();
      try {
        Thread.sleep(10);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }

  private void stat(String name, String id, long value) {
    fake.player(players.get(name)).statistics.put(id, value);
  }

  @Test
  void theBestByPlayTimeGetsTheCellNearestTheHub() {
    played();

    assertThat(run("/season decorate open"))
        .singleElement()
        .asString()
        .startsWith("The decorating window for Season 3 is open: cells go out by play-time");
    handedOut();

    assertThat(owner("c3")).contains("owner Sam");
    assertThat(owner("c2")).contains("owner Kim");
    assertThat(owner("c1")).contains("owner Alex");
    assertThat(fake.broadcasts.stream().map(TestSource::plain))
        .contains(
            "Decorating is open! Everyone who played Season 3 has a cell to make their own: /hof"
                + " takes you to the Hall.");
  }

  @Test
  void anotherMeasureRanksByIt() {
    played();
    stat("Alex", "minecraft:deaths", 9L);
    run("/season config set cells.rankBy deaths");

    run("/season decorate open");
    handedOut();

    assertThat(owner("c3")).contains("owner Alex");
  }

  @Test
  void decoratingOpensWithHomecomingAndCellsGoOutThen() {
    run("/season config set decorating.opens homecoming");
    played();
    assertThat(run("/season info")).contains("Decorating opens at Homecoming");

    run("/season unlock homecoming");
    handedOut();

    assertThat(owner("c3")).contains("owner Sam");
    assertThat(posts).anyMatch(p -> p.startsWith("Decorating is open!"));
    assertThat(run("/season info")).contains("Decorating is open: /hof takes you to the Hall");
  }

  @Test
  void statusWarnsWhenThereAreFewerCellsThanPlayers() {
    played();
    PlayerRef extra = fake.join("Lee");
    fake.sessions.joined(extra, false);

    assertThat(run("/season status"))
        .contains(
            "Cells: 1 players who played this season would have no cell; add cells before"
                + " decorating opens.");
  }
}
