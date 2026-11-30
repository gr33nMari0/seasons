// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.BlockInfo;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.setup.BlockLog;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Setup phase, its wizard, checks, checkpoints and presets (M11, questions 398 to 402). */
class SetupTest {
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

  private void start(boolean offered) {
    fake.commands.clear();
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
    if (offered) {
      seasons.offerSetup();
    }
    seasons.start();
  }

  @AfterEach
  void stop() {
    if (seasons != null) {
      seasons.stop();
    }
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

  private Path config() {
    return dir.resolve("plugins/Seasons/config.yml");
  }

  @Test
  void aFreshInstallIsInSetupWithTheFriendlyPresetAndNothingEndsOrLaunches() throws IOException {
    start(true);
    assertThat(run("/season config get hof.exchange"))
        .containsExactly("hof.exchange = after-homecoming");
    assertThat(run("/season config get hof.interactions.redstone"))
        .containsExactly("hof.interactions.redstone = [hub]");
    // Comments are kept.
    assertThat(Files.readString(config())).contains("# Ring bells and play note blocks");
    run("/season init 2");
    for (String command : List.of("/season end --now", "/season launch")) {
      assertThat(run(command).getFirst()).startsWith("The server is still being set up");
    }
    assertThat(run("/season setup next").getFirst()).contains("step 1 of 11: Welcome");
    // Remembered across a restart.
    seasons.stop();
    start(true);
    assertThat(run("/season launch").getFirst()).startsWith("The server is still being set up");
  }

  @Test
  void aServerThatRecordedASeasonIsSetUpAlready() throws IOException {
    start(false);
    run("/season init 2");
    seasons.stop();
    Files.deleteIfExists(dir.resolve("world/seasons/setup.json"));
    start(true);
    assertThat(run("/season setup next").getFirst()).contains("set up already");
    assertThat(run("/season end --now").getFirst()).startsWith("Ending Season 2 now");
  }

  @Test
  void theWizardGoesThroughEveryStepInTheConsoleAndFinishes() {
    start(true);
    assertThat(run("/season setup"))
        .anyMatch(l -> l.contains("step 1 of 11: Welcome"))
        .anyMatch(l -> l.contains("1. A new server (changes nothing)"));
    run("/season setup choose 2");
    assertThat(run("/season setup choose strict"))
        .contains("Preset: done.")
        .anyMatch(l -> l.contains("step 3 of 11: Season number"));
    assertThat(run("/season config get hof.exchange")).containsExactly("hof.exchange = never");
    assertThat(run("/season setup choose init").getFirst()).startsWith("Say which season");
    assertThat(run("/season setup choose init 2")).contains("Season number: done.");
    assertThat(run("/season setup choose legacy")).anyMatch(l -> l.contains("--legacy"));
    run("/season setup choose none");
    assertThat(run("/season setup choose stamp")).anyMatch(l -> l.contains("/hof stamp alcove"));
    run("/season setup skip");
    assertThat(run("/season setup choose create")).anyMatch(l -> l.startsWith("Created museum"));
    run("/season setup choose none");
    run("/season setup choose later");
    run("/season setup choose pets-off");
    assertThat(run("/season config get pets.enabled")).containsExactly("pets.enabled = false");
    run("/season setup choose done");
    assertThat(run("/season setup choose nothing"))
        .containsExactly("nothing isn't one of this step's choices.");
    run("/season setup choose done");
    assertThat(run("/season setup")).anyMatch(l -> l.contains("step 11 of 11: Review"));
    assertThat(run("/season setup choose finish"))
        .anyMatch(l -> l.startsWith("! Zones:"))
        .anyMatch(l -> l.startsWith("Those are worth a look."));
    assertThat(run("/season setup finish confirm"))
        .anyMatch(l -> l.startsWith("Setup is finished."));
    assertThat(run("/season end --now").getFirst()).startsWith("Ending Season 2 now");
    // Too late to go back now.
    assertThat(run("/season setup reopen").getFirst()).startsWith("A season has ended or launched");
    assertThat(run("/season setup rollback").getFirst())
        .startsWith("A season has ended or launched");
  }

  @Test
  void finishingIsRefusedWhileACheckFails() {
    start(true);
    assertThat(run("/season setup finish"))
        .anyMatch(l -> l.startsWith("✗ Season: No season is recorded"))
        .anyMatch(l -> l.startsWith("Fix these first"));
    run("/season init 2");
    assertThat(run("/season setup finish")).noneMatch(l -> l.startsWith("✗"));
    run("/season setup finish");
    assertThat(run("/season setup next").getFirst()).contains("set up already");
    assertThat(run("/season setup reopen").getFirst()).startsWith("Setup is open again");
    assertThat(run("/season launch").getFirst()).startsWith("The server is still being set up");
  }

  @Test
  void aRollbackPutsFilesSettingsAndTheSeasonBack() throws IOException {
    start(true);
    PlayerRef alex = fake.join("Alex");
    fake.sessions.joined(alex, true);
    assertThat(run("/season setup checkpoint start")).containsExactly("Took checkpoint start.");
    run("/season init 2");
    run("/season config set pets.enabled false");
    hof("/hof gallery create season-2 2");
    hof("/hof gallery bounds season-2 0 60 0 20 80 20");

    assertThat(run("/season setup rollback start --dry-run"))
        .anyMatch(l -> l.startsWith("Going back to start changes"))
        .contains("  - galleries/season-2.yml", "  ~ Seasons/config.yml")
        .contains("Nothing was changed.");
    assertThat(run("/season setup rollback confirm").getFirst())
        .startsWith("There is no rollback to confirm");
    run("/season setup rollback start");
    assertThat(run("/season setup rollback confirm")).containsExactly("Back at start.");

    assertThat(run("/season info").getFirst()).startsWith("No season is recorded yet");
    assertThat(run("/season config get pets.enabled")).containsExactly("pets.enabled = true");
    assertThat(hof("/hof gallery info season-2")).containsExactly("There is no gallery season-2.");
    assertThat(Files.exists(dir.resolve("world/seasons/galleries/season-2.yml"))).isFalse();
    // Recorded as another season instead, Alex has played only that one.
    run("/season init 3");
    assertThat(run("/season players")).noneMatch(l -> l.contains("2, 3"));
  }

  @Test
  void blocksSeasonsChangedGoBackUnlessAPlayerChangedThemSince() throws IOException {
    start(true);
    run("/season setup checkpoint start");
    Position a = Position.of("minecraft:overworld", 5, 70, 5);
    Position b = Position.of("minecraft:overworld", 6, 70, 5);
    BlockLog log = seasons.blockLog();
    var before = log.before(List.of(a, b));
    for (Position at : List.of(a, b)) {
      fake.setBlock(at.blockX(), 70, 5, new BlockInfo("minecraft:iron_bars", true, false, false));
    }
    log.after(before);
    assertThat(run("/season setup rollback start --dry-run"))
        .anyMatch(l -> l.endsWith("files and 2 blocks."));
    fake.setBlock(6, 70, 5, new BlockInfo("minecraft:dirt", true, false, false));
    assertThat(run("/season setup rollback start"))
        .anyMatch(l -> l.startsWith("1 blocks Seasons placed have been changed"))
        .contains("  6, 70, 5 in minecraft:overworld");
    fake.setBlock(6, 70, 5, new BlockInfo("minecraft:iron_bars", true, false, false));
    run("/season setup rollback start");
    run("/season setup rollback confirm");
    assertThat(fake.blockType(a)).isEqualTo("minecraft:air");
    assertThat(fake.blockType(b)).isEqualTo("minecraft:air");
  }

  @Test
  void pastPlayersAreRecordedAndNeverArchivedIntoThePast() {
    start(false);
    run("/season init 3");
    PlayerRef alex = fake.join("Alex");
    fake.sessions.joined(alex, true);
    assertThat(run("/season setup past 3 Alex").getFirst()).startsWith("Season 3 isn't before");
    assertThat(run("/season setup past 1 Alex, Nobody"))
        .anyMatch(l -> l.startsWith("Nobody called Nobody"))
        .contains("Recorded that 1 player played Season 1.");
    fake.leave(alex);
    run("/season end --now");
    fake.join("Alex");
    fake.sessions.joined(alex, true);
    assertThat(Files.exists(dir.resolve("world/seasons/data/archives/1/" + alex.id() + ".dat")))
        .isFalse();
  }

  @Test
  void presetsShowWhatTheyChangeAndUpgradesAddWhatIsMissingWithItsComments() throws IOException {
    start(false);
    assertThat(run("/season config preset friendly --dry-run"))
        .contains("hof.exchange: never → after-homecoming")
        .anyMatch(l -> l.startsWith("Nothing was written."));
    assertThat(run("/season config preset loud").getFirst()).startsWith("loud isn't a preset");
    run("/season config preset minimal");
    assertThat(run("/season config get resets.enderChest"))
        .containsExactly("resets.enderChest = keep");
    assertThat(run("/season config preset minimal"))
        .containsExactly("Every setting of minimal is as it is already.");

    assertThat(run("/season config check").getLast())
        .isEqualTo("config.yml and messages.yml have everything this version has.");
    // As a 1.5 server's file: a section without 1.6's keys, the admin's own line and a typo.
    Files.writeString(
        config(),
        """
        schema-version: 1
        # ours
        cells:
          assignment: ordered
        hof:
          exchnge: always
        """);
    run("/season reload");
    assertThat(run("/season config check"))
        .contains("config.yml lacks cells.kitItem.", "config.yml lacks resets.")
        .contains("config.yml has hof.exchnge, which this version doesn't know.");
    String was = Files.readString(config());
    assertThat(run("/season config upgrade --dry-run"))
        .contains("config.yml would get cells.kitItem.");
    assertThat(Files.readString(config())).isEqualTo(was);
    assertThat(run("/season config upgrade")).contains("Done, with a backup of each file kept.");
    String now = Files.readString(config());
    assertThat(now).contains("# ours", "  assignment: ordered", "  kitItem: brush");
    assertThat(now).contains("  # The item /hof kit gives owners");
    assertThat(run("/season config get cells.assignment"))
        .containsExactly("cells.assignment = ordered");
    assertThat(run("/season config upgrade"))
        .containsExactly("config.yml and messages.yml lack nothing.");
  }

  @Test
  void anEarlierCheckpointsBlocksOutliveALaterOneTakenAgain() throws IOException {
    start(true);
    run("/season setup checkpoint first");
    run("/season setup checkpoint second");
    Position at = Position.of("minecraft:overworld", 5, 70, 5);
    BlockLog log = seasons.blockLog();
    var before = log.before(List.of(at));
    fake.setBlock(5, 70, 5, new BlockInfo("minecraft:iron_bars", true, false, false));
    log.after(before);
    run("/season setup checkpoint second");
    assertThat(run("/season setup rollback second --dry-run"))
        .anyMatch(l -> l.endsWith("files and 0 blocks."));
    run("/season setup rollback first");
    assertThat(run("/season setup rollback confirm")).containsExactly("Back at first.");
    assertThat(fake.blockType(at)).isEqualTo("minecraft:air");
  }

  @Test
  void aPastSeasonIsntRecordedOverOneStillToBeArchived() {
    start(false);
    run("/season init 1");
    PlayerRef alex = fake.join("Alex");
    fake.sessions.joined(alex, true);
    fake.leave(alex);
    run("/season end --now");
    PlayerRef admin = fake.join("Admin");
    fake.player(admin).position = Position.of("minecraft:overworld", 3000, 70, 3000);
    TestCommands.run(
        fake.commands.getFirst(), new TestSource(Optional.of(admin.id())), "/season spawn set");
    run("/season launch");
    run("/season end --now");
    run("/season launch");
    assertThat(run("/season setup past 1 Alex")).anyMatch(l -> l.startsWith("Not recorded: Alex"));
  }
}
