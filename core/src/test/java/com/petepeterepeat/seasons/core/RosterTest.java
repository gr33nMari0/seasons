// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Alts, the season a returning player played, and placeholders for players without a record. */
class RosterTest {
  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;

  private final Webhooks webhooks =
      new Webhooks() {
        @Override
        public void post(URI webhook, String content) {}

        @Override
        public void close() {}
      };

  @BeforeEach
  void setUp() throws IOException {
    Path galleries = dir.resolve("world/seasons/galleries");
    Files.createDirectories(galleries);
    Files.writeString(
        galleries.resolve("season-2.yml"),
        """
        schema-version: 1
        id: season-2
        season: 2
        bounds: { min: [0, 60, 0], max: [30, 80, 20] }
        entry: { pos: [1, 64, 1] }
        cells:
          c1:
            bounds: { min: [4, 64, 4], max: [8, 70, 8] }
            anchors:
              - { type: figure, pos: [6, 64, 7] }
          c2:
            bounds: { min: [10, 64, 4], max: [14, 70, 8] }
            anchors:
              - { type: figure, pos: [12, 64, 7] }
        """);
    Files.writeString(
        galleries.resolve("season-3.yml"),
        """
        schema-version: 1
        id: season-3
        season: 3
        bounds: { min: [0, 60, 40], max: [30, 80, 60] }
        entry: { pos: [1, 64, 41] }
        cells:
          c1:
            bounds: { min: [4, 64, 44], max: [8, 70, 48] }
        """);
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

  private List<String> hof(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }

  /** A player who played here before Seasons, then left. */
  private PlayerRef fromBefore(String name) {
    PlayerRef player = fake.join(name);
    fake.player(player).inventory = FakeItems.gear();
    fake.player(player).saves = 1;
    fake.leave(player);
    fake.remember(player);
    return player;
  }

  private void back(String name) {
    PlayerRef player = fake.join(name);
    fake.sessions.joined(player, true);
  }

  /** Season 2 recorded, ended and followed by Season 3. */
  private void launchSeason3() {
    seasons.start();
    run("/season init 2");
    run("/season end --now");
    PlayerRef admin = fake.join("Admin");
    fake.player(admin).position = Position.of("minecraft:overworld", 300.3, -60, 300.7);
    TestCommands.run(
        fake.commands.getFirst(), new TestSource(Optional.of(admin.id())), "/season spawn set");
    fake.leave(admin);
    run("/season launch");
  }

  private boolean archived(int season, PlayerRef player) {
    return Files.exists(
        dir.resolve("world/seasons/data/archives/s" + season + "/" + player.id() + ".dat"));
  }

  private long figures() {
    return fake.displays.values().stream().filter(d -> d.kind().equals("figure")).count();
  }

  @Test
  void aPlayerWithoutARecordHasAPlaceholderByNameAndTheirLoginReplacesIt() {
    PlayerRef absent = fromBefore("Absent");
    launchSeason3();

    assertThat(hof("/hof cell placeholder season-2:c2 absent"))
        .containsExactly("Cell season-2:c2 shows a placeholder of Absent for Season 2.");
    assertThat(figures()).isEqualTo(1);
    assertThat(hof("/hof cell list season-2 owned")).containsExactly("Cell c2: Absent");

    back("Absent");

    assertThat(archived(2, absent)).isTrue();
    assertThat(figures()).isEqualTo(1);
    assertThat(hof("/hof cell list season-2 owned")).containsExactly("Cell c2: Absent");
    assertThat(hof("/hof cell placeholder season-2:c2 Absent"))
        .containsExactly("Absent is archived into Season 2: /hof cell assign gives them a cell.");
  }

  @Test
  void aPlayerTheServerHasNeverSeenIsUnknown() {
    launchSeason3();

    assertThat(hof("/hof cell placeholder season-2:c2 Nobody"))
        .containsExactly("Nobody called Nobody has played here.");
    assertThat(run("/season alt add Nobody Absent"))
        .containsExactly("Nobody called Nobody has played here.");
  }

  @Test
  void aPlayerOnlyRecordedAsHavingPlayedMayHaveAPlaceholder() {
    launchSeason3();
    PlayerRef late = fake.join("Late");
    fake.sessions.joined(late, false);
    run("/season setup past 2 Late");

    assertThat(hof("/hof cell placeholder season-2:c1 Late"))
        .containsExactly("Cell season-2:c1 shows a placeholder of Late for Season 2.");
  }

  @Test
  void aReturningPlayerIsArchivedIntoTheSeasonAnAdminSaid() {
    PlayerRef old = fromBefore("OldTimer");
    PlayerRef other = fromBefore("Other");
    launchSeason3();

    assertThat(run("/season returning set OldTimer 3")).containsExactly("Season 3 isn't over.");
    assertThat(run("/season returning set OldTimer 1"))
        .containsExactly("When OldTimer next logs in, what they carry is archived into Season 1.");
    assertThat(run("/season returning list")).containsExactly("OldTimer: Season 1");

    back("OldTimer");
    back("Other");

    assertThat(archived(1, old)).isTrue();
    assertThat(archived(2, old)).isFalse();
    assertThat(archived(2, other)).isTrue();
    // One cell, the other player's: Season 1 has no gallery, and theirs isn't Season 2's.
    assertThat(hof("/hof cell list season-2 owned")).hasSize(1);
    assertThat(run("/season returning list"))
        .containsExactly("No returning player's season is set.");
    assertThat(run("/season returning set OldTimer 1"))
        .containsExactly(
            "Seasons already has a record of OldTimer: what they carry is of the season they last"
                + " played.");
  }

  @Test
  void anAltIsArchivedButHasNoCellAndItsMainMustBeAMain() {
    fromBefore("Main");
    PlayerRef alt = fromBefore("Alt");
    fromBefore("Third");
    launchSeason3();

    assertThat(run("/season alt add Alt Alt")).containsExactly("Alt can't be its own alt.");
    assertThat(run("/season alt add Alt Main").getFirst()).startsWith("Alt is now an alt of Main:");
    assertThat(run("/season alt add Third Alt"))
        .containsExactly("Alt is an alt of Main: link to Main instead.");
    assertThat(run("/season alt add Main Third"))
        .containsExactly("Main has alts of its own: remove those links first.");
    assertThat(run("/season alt list")).containsExactly("Alt: alt of Main");

    back("Alt");
    assertThat(archived(2, alt)).isTrue();
    assertThat(hof("/hof cell list season-2 owned")).containsExactly("No such cells in season-2.");
    back("Main");
    assertThat(hof("/hof cell list season-2 owned")).hasSize(1);
    assertThat(hof("/hof cell list season-2 owned").getFirst()).endsWith("Main");

    assertThat(run("/season alt remove Alt"))
        .containsExactly("Alt is a player of their own again.");
    assertThat(run("/season alt remove Alt")).containsExactly("Alt isn't anyone's alt.");
  }

  @Test
  void linkingAnAltSaysWhichCellItStillOwns() {
    fromBefore("Main");
    fromBefore("Alt");
    launchSeason3();
    hof("/hof cell placeholder season-2:c1 Alt");

    assertThat(run("/season alt add Alt Main"))
        .contains("Alt still owns season-2:c1. /hof cell unassign season-2:c1 frees it.");
  }

  @Test
  void whySaysCellsLackFigures() {
    launchSeason3();
    PlayerRef new3 = fake.join("New");
    fake.sessions.joined(new3, false);

    assertThat(hof("/hof why New"))
        .containsExactly(
            "Season 3: no cell can be given to New: the unowned cells have no figure anchor. Place"
                + " them with the wand or /hof cell anchor; /hof hall check lists the cells.");
  }

  @Test
  void theRosterIsKeptAndOneItCannotReadIsNeverReplaced() throws IOException {
    PlayerRef alt = fromBefore("Alt");
    PlayerRef main = fromBefore("Main");
    Path file = dir.resolve("roster.json");
    Roster roster = new Roster(file, new SerialWriter(Runnable::run));
    roster.addAlt(alt.id(), main.id()).join();
    roster.setReturning(main.id(), 1).join();

    Roster again = new Roster(file, new SerialWriter(Runnable::run));
    again.load();
    assertThat(again.main(alt.id())).contains(main.id());
    assertThat(again.alts(main.id())).containsExactly(alt.id());
    assertThat(again.samePerson(alt.id(), main.id())).isTrue();
    assertThat(again.returning(main.id())).hasValue(1);

    Files.writeString(file, "{ \"format-version\": 9 }");
    Roster unreadable = new Roster(file, new SerialWriter(Runnable::run));
    unreadable.load();
    assertThat(unreadable.readable()).isFalse();
    assertThat(unreadable.addAlt(alt.id(), main.id())).isCompletedExceptionally();
    assertThat(Files.readString(file)).contains("9");
  }
}
