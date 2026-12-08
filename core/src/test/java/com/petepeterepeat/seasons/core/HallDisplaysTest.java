// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.GalleryFiles;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * Hall displays (M14): leaderboards, counters and podiums drawn from measures near a watcher,
 * hidden players left off, display areas protected as Hall, showcases following the ranking and
 * dealt at the season's end, and /hof undo.
 */
class HallDisplaysTest {
  private static final String WORLD = "minecraft:overworld";

  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private final Map<String, PlayerRef> players = new HashMap<>();
  private PlayerRef admin;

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
    Files.createDirectories(world.resolve("galleries"));
    Files.createDirectories(world.resolve("data"));
    Files.createDirectories(world.resolve("seasons"));
    Files.writeString(
        world.resolve("galleries/season-3.yml"),
        """
        schema-version: 1
        id: season-3
        season: 3
        bounds: { min: [0, 60, 0], max: [30, 80, 20] }
        entry: { pos: [29, 64, 10] }
        cells:
          c1:
            bounds: { min: [4, 64, 4], max: [8, 67, 8] }
            anchors:
              - { type: figure, pos: [6, 64, 6], yaw: 0 }
          c2:
            bounds: { min: [22, 64, 4], max: [26, 67, 8] }
            anchors:
              - { type: figure, pos: [24, 64, 6], yaw: 0 }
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
    admin = fake.join("Admin");
    fake.sessions.joined(admin, false);
    fake.player(admin).position = new Position(WORLD, 35, 64, 10, 0, 0);
  }

  @AfterEach
  void stop() {
    seasons.stop();
  }

  @Test
  void aLeaderboardListsTheTopByAMeasureAndLeavesHiddenPlayersOff() {
    played("Alex", 10);
    played("Sam", 90);
    played("Kim", 40);
    seasons.setLeaderboardHidden(players.get("Sam").id().uuid(), true).join();
    lookAt(34, 63, 5);

    List<String> said = hof("/hof display add top leaderboard play-time --top 2");
    assertThat(said.getFirst()).contains("Added the leaderboard top");
    runFor(Duration.ofSeconds(2));

    String text = textNear(34, 5);
    assertThat(text)
        .contains("Play time")
        .contains("1. Kim")
        .contains("2. Alex")
        .doesNotContain("Sam");
  }

  @Test
  void eachViewerSeesTheirOwnLineUnderALeaderboardAndNobodyElseDoes() {
    played("Alex", 10);
    played("Sam", 90);
    played("Kim", 40);
    seasons.setLeaderboardHidden(players.get("Sam").id().uuid(), true).join();
    for (PlayerRef p : players.values()) {
      fake.player(p).position = new Position(WORLD, 35, 64, 8, 0, 0);
    }
    lookAt(34, 63, 5);
    hof("/hof display add top leaderboard play-time --top 1");

    eventually(() -> {
      assertThat(ownLine("Kim")).contains("You're number 1");
      assertThat(ownLine("Alex")).contains("2. You");
      assertThat(ownLine("Sam")).contains("hidden from others");
    });
    // The shared board is the same for everyone.
    assertThat(textNear(34, 5)).contains("1. Kim").doesNotContain("Alex");

    // Alex walks away: their line goes.
    fake.player(players.get("Alex")).position = new Position(WORLD, 3000, 64, 0, 0, 0);
    eventually(() -> assertThat(ownLine("Alex")).isEmpty());
  }

  @Test
  void aCounterTotalsEveryoneAndAPodiumStandsTheTopThree() {
    played("Alex", 10);
    played("Sam", 90);
    played("Kim", 40);
    fake.player(players.get("Alex")).counts.put("seasons:diamonds_mined", 7L);
    fake.player(players.get("Sam")).counts.put("seasons:diamonds_mined", 5L);
    lookAt(33, 63, 2);
    hof("/hof display add gems counter diamonds");
    lookAt(37, 63, 15);
    hof("/hof display add best podium play-time");
    eventually(() -> assertThat(textNear(33, 2)).contains("Diamonds mined").contains("12"));
    eventually(() -> {
      List<FakePlatform.Drawn> figures =
          fake.displays.values().stream()
              .filter(d -> d.tag().equals("hall-display/best") && d.figure().isPresent())
              .toList();
      assertThat(figures).hasSize(3);
      assertThat(figures.getFirst().figure().orElseThrow().profile())
          .contains(players.get("Sam").id());
    });
  }

  @Test
  void displaysGoOnlyInTheHallAndDisplayAreasCountAsHall() {
    lookAt(100, 63, 100);
    assertThat(hof("/hof display add far counter players").getFirst())
        .contains("Displays go in the hub");
    hof("/hof sel pos1 95 60 95");
    hof("/hof sel pos2 105 70 105");
    assertThat(hof("/hof area add plaza").getFirst()).contains("Display area plaza");
    assertThat(hof("/hof display add far counter players").getFirst())
        .contains("Added the counter far");

    assertThat(hof("/hof area remove plaza").getFirst()).contains("still holds display far");
    assertThat(hof("/hof undo").getFirst()).contains("back as they were");
    assertThat(hof("/hof display list").getFirst()).contains("No Hall displays");
  }

  @Test
  void aShowcaseShowsTheLeadersAndDealsThemItsCellsAtTheEnd() throws IOException {
    played("Alex", 10);
    played("Sam", 90);
    assertThat(hof("/hof gallery showcase season-3 play-time").getFirst())
        .contains("showcase of play-time");
    fake.player(admin).position = new Position(WORLD, 20, 64, 10, 0, 0);
    // The hub is east: c2 is nearest, so it shows Sam, the leader.
    eventually(() -> {
      assertThat(figureAt(24).figure().orElseThrow().profile()).contains(players.get("Sam").id());
      assertThat(figureAt(6).figure().orElseThrow().profile()).contains(players.get("Alex").id());
    });
    assertThat(gallery().cells()).allMatch(c -> c.owner(3).isEmpty());

    // Alex overtakes: the figures change places, no block changes.
    played("Alex", 200);
    runFor(Duration.ofSeconds(31));
    eventually(() ->
        assertThat(figureAt(24).figure().orElseThrow().profile())
            .contains(players.get("Alex").id()));

    List<String> ended = run("/season end --now");
    eventually(() -> {
      Gallery after;
      try {
        after = gallery();
      } catch (IOException e) {
        throw new AssertionError(e);
      }
      assertThat(after.showcase()).as("ended: %s", ended).isEmpty();
      assertThat(after.cell("c2").orElseThrow().owner(3)).contains(players.get("Alex").id());
      assertThat(after.cell("c1").orElseThrow().owner(3)).contains(players.get("Sam").id());
    });
  }

  @Test
  void aShowcaseNobodyVisitedStillDealsItsCellsByTheRankingAtTheEnd() {
    played("Alex", 10);
    played("Sam", 90);
    hof("/hof gallery showcase season-3 play-time");
    // Everyone far from the Hall: nothing is drawn, but the standings are kept.
    fake.player(admin).position = new Position(WORLD, 3000, 64, 0, 0, 0);
    for (PlayerRef p : players.values()) {
      fake.player(p).position = new Position(WORLD, 3000, 64, 0, 0, 0);
    }
    runFor(Duration.ofSeconds(2));
    try {
      Thread.sleep(200);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }

    List<String> ended = run("/season end --now");
    eventually(() -> {
      Gallery after;
      try {
        after = gallery();
      } catch (IOException e) {
        throw new AssertionError(e);
      }
      assertThat(after.cell("c2").orElseThrow().owner(3))
          .as("ended: %s", ended)
          .contains(players.get("Sam").id());
    });
  }

  // Helpers

  private void played(String name, long minutes) {
    PlayerRef player = players.get(name);
    if (player == null) {
      player = fake.join(name);
      fake.sessions.joined(player, false);
      players.put(name, player);
    }
    fake.player(player).statistics.put("minecraft:play_time", 20L * 60 * minutes);
    seasons.measures().orElseThrow().forget();
  }

  private void lookAt(int x, int y, int z) {
    fake.lookingAtBlock.put(admin.id(), Position.of(WORLD, x, y, z));
  }

  private String textNear(int x, int z) {
    return fake.displays.entrySet().stream()
        .filter(e ->
            e.getValue().tag().startsWith("hall-display/")
                && Math.abs(e.getValue().at().x() - x - 0.5) < 2
                && Math.abs(e.getValue().at().z() - z - 0.5) < 2
                && fake.texts.containsKey(e.getKey()))
        .map(e -> TestSource.plain(fake.texts.get(e.getKey())))
        .reduce("", (a, b) -> a + "\n" + b);
  }

  /** What a player's own line under a board says, seen by them alone; empty if none. */
  private String ownLine(String name) {
    return fake.seenOnlyBy.entrySet().stream()
        .filter(e -> e.getValue().equals(players.get(name).id()))
        .filter(e -> fake.texts.containsKey(e.getKey()) && fake.displays.containsKey(e.getKey()))
        .map(e -> TestSource.plain(fake.texts.get(e.getKey())))
        .reduce("", (a, b) -> a + b);
  }

  private FakePlatform.Drawn figureAt(int x) {
    return fake.displays.values().stream()
        .filter(d -> d.figure().isPresent() && d.at().blockX() == x)
        .reduce((a, b) -> b)
        .orElseThrow(() -> new AssertionError("no figure at x " + x));
  }

  private Gallery gallery() throws IOException {
    Path file = dir.resolve("world/seasons/galleries/season-3.yml");
    try {
      return GalleryFiles.read(
          "season-3", YamlConfigurationLoader.builder().path(file).build().load());
    } catch (GalleryFiles.Invalid e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  /** Ticks a second at a time until a check passes, as the measures are worked out off-thread. */
  private void eventually(Runnable check) {
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (true) {
      try {
        check.run();
        return;
      } catch (AssertionError e) {
        if (System.nanoTime() > until) {
          throw e;
        }
      }
      runFor(Duration.ofSeconds(1));
      try {
        Thread.sleep(20);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }

  private void runFor(Duration duration) {
    for (long i = 0; i < duration.toSeconds(); i++) {
      fake.clock.advance(Duration.ofSeconds(1));
      fake.tick();
    }
  }

  private List<String> run(String command) {
    TestSource source = new TestSource(Optional.of(admin.id()));
    TestCommands.run(fake.commands.get(0), source, command);
    return source.text();
  }

  private List<String> hof(String command) {
    TestSource source = new TestSource(Optional.of(admin.id()));
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }
}
