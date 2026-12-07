// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.api.PickerView;
import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.picker.PickerService;
import com.petepeterepeat.seasons.core.picker.PickerState;
import com.petepeterepeat.seasons.core.picker.SeedSecret;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.scenario.ScenarioHooks;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The season picker, votes and versions through Seasons (M13): A115 to A118, A120, A121 and A123 at
 * the level of the core; the scenarios check them on a real server.
 */
class PickerTest {
  @TempDir Path dir;
  private FakePlatform fake = new FakePlatform();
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

  /** A small, coarse map so the survey is quick, and a set seed if one is given. */
  private void start(Optional<Long> seed) throws Exception {
    Path config = dir.resolve("plugins/Seasons");
    Files.createDirectories(config);
    Files.writeString(
        config.resolve("config.yml"),
        "schema-version: 1\npicker:\n  resolution: 1024\n  previewBudget: 64\n  preview: 48\n");
    if (seed.isPresent()) {
      Files.writeString(
          config.resolve("secrets.yml"), "schema-version: 1\nseed: \"" + seed.get() + "\"\n");
    }
    ScenarioHooks hooks = TestHooks.of(() -> {});
    seasons =
        new Seasons(
            fake.platform(new Capabilities(EnumSet.allOf(Capability.class)), dir),
            "1.10.0",
            fake.clock,
            webhooks,
            MapPublisher.NONE,
            Map.of("SEASONS_DISCORD_WEBHOOK", "https://discord.example/hook"),
            new SerialWriter(Runnable::run),
            Optional.of(hooks));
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

  private List<String> runAs(PlayerRef player, String command) {
    TestSource source = new TestSource(Optional.of(player.id()));
    TestCommands.run(fake.commands.getFirst(), source, command);
    return source.text();
  }

  private PlayerRef join(String name) {
    PlayerRef player = fake.join(name);
    if (fake.sessions != null) {
      fake.sessions.joined(player, false);
    }
    return player;
  }

  private void standAt(PlayerRef player, int x, int z) {
    fake.player(player).position = Position.of("minecraft:overworld", x + 0.5, 70, z + 0.5);
  }

  private PickerService picker() {
    return seasons.pickerService().orElseThrow();
  }

  private List<String> broadcasts() {
    return fake.broadcasts.stream().map(Messages::plain).toList();
  }

  /** Seasons 1 and 2 with spawns; season 2 being played; strongholds in the ring. */
  private void twoSeasons() throws Exception {
    Path files = dir.resolve("world/seasons/seasons");
    Files.createDirectories(files);
    Files.writeString(
        files.resolve("1.yml"),
        """
        schema-version: 1
        season: 1
        spawn: { dimension: "minecraft:overworld", pos: [-18000, 70, 0], yaw: 0 }
        game: { versions: ["1.21.6"], lastKnown: true, generatedOn: unknown }
        """);
    Files.writeString(
        files.resolve("2.yml"),
        "schema-version: 1\nseason: 2\nspawn: { dimension: \"minecraft:overworld\", pos: [0, 70, 18000], yaw: 0 }\n");
    fake.strongholds.add(Position.of("minecraft:overworld", 17000, 30, 3000));
    fake.strongholds.add(Position.of("minecraft:overworld", 0, 30, -19000));
    start(Optional.empty());
    run("/season init 2");
    assertThat(run("/season reload")).isNotEmpty();
  }

  @Test
  void aPinNearAPastSeasonIsWarnedAGreenOneIsGoodAndTheVoteHasAWinner() throws Exception {
    twoSeasons();
    PlayerRef alex = join("Alex");
    PlayerRef sam = join("Sam");
    assertThat(run("/season pick open")).anyMatch(l -> l.contains("Season 3 is open"));
    assertThat(posts).anyMatch(p -> p.contains("season picker for Season 3 is open"));

    standAt(alex, 500, 18500);
    assertThat(runAs(alex, "/season pick here Near home"))
        .anyMatch(l -> l.contains("Too close to Season 2's land"));
    standAt(sam, 17500, 2500);
    assertThat(runAs(sam, "/season pick here Cherry valley"))
        .anyMatch(l -> l.contains("Good start"));
    assertThat(runAs(sam, "/season pick info p2")).anyMatch(l -> l.contains("Nearest stronghold"));

    PickerView view = picker().view(Optional.of(alex.id().uuid())).orElseThrow();
    assertThat(view.pins())
        .extracting(PickerView.Pin::name)
        .containsExactly("Near home", "Cherry valley");
    assertThat(view.patches()).anyMatch(p -> p.kind().equals("good"));
    assertThat(view.lands()).extracting(PickerView.Land::season).containsExactly(1, 2);

    assertThat(run("/season pick start --time 5m")).anyMatch(l -> l.contains("Round 1 is open"));
    assertThat(runAs(alex, "/season pick vote p2"))
        .anyMatch(l -> l.contains("You voted for Cherry valley"));
    fake.clock.advance(java.time.Duration.ofSeconds(3));
    assertThat(runAs(sam, "/season pick vote p2")).anyMatch(l -> l.contains("You voted"));
    assertThat(picker().view(Optional.empty()).orElseThrow().round().orElseThrow().voters())
        .containsExactly("Alex", "Sam");
    // The round closes by itself when its time is up.
    fake.runFor(java.time.Duration.ofMinutes(5));
    assertThat(broadcasts()).anyMatch(l -> l.contains("Season 3 will start at Cherry valley"));
    assertThat(picker().view(Optional.empty()).orElseThrow().winner()).contains("p2");
  }

  @Test
  void acceptingTheWinnerMakesItACandidateThenTheSpawn() throws Exception {
    twoSeasons();
    PlayerRef sam = join("Sam");
    run("/season pick open");
    standAt(sam, 17500, 2500);
    runAs(sam, "/season pick here Cherry valley");
    assertThat(runAs(sam, "/season pick"))
        .anyMatch(l -> l.contains("p1") && l.contains("Cherry valley"));
    run("/season pick winner p1");
    assertThat(run("/season pick accept"))
        .anyMatch(l -> l.contains("spawn candidate pick-cherry-valley"));
    assertThat(seasons.configSnapshot().season(3).orElseThrow().spawnCandidates())
        .containsKey("pick-cherry-valley");
    List<String> said = run("/season pick accept --confirm");
    assertThat(said).anyMatch(l -> l.contains("Nearest stronghold"));
    Position spawn = seasons.configSnapshot().season(3).orElseThrow().spawn().orElseThrow();
    assertThat(spawn.blockX()).isEqualTo(17500);
    assertThat(spawn.blockZ()).isEqualTo(2500);
    assertThat(broadcasts()).anyMatch(l -> l.contains("Season 3 starts at Cherry valley"));
  }

  @Test
  void aWinnerFarFromEveryStrongholdNeedsABypassWithAReasonWhichIsAudited() throws Exception {
    twoSeasons();
    PlayerRef sam = join("Sam");
    run("/season pick open");
    standAt(sam, -12000, 14000);
    runAs(sam, "/season pick here Far away");
    run("/season pick winner p1");
    assertThat(run("/season pick accept")).anyMatch(l -> l.contains("The winner has warnings"));
    assertThat(run("/season pick bypass p1 The group wants the mesa"))
        .anyMatch(l -> l.contains("bypassed"));
    assertThat(run("/season pick accept")).anyMatch(l -> l.contains("spawn candidate"));
    String audit = Files.readString(dir.resolve("world/seasons/audit/2026-11.jsonl"));
    assertThat(audit)
        .contains("picker-bypass")
        .contains("The group wants the mesa")
        .contains("stronghold");
  }

  @Test
  void theSeedLeavesTheServerNowhereAndDetectionNeverOverwritesTheOneSet() throws Exception {
    long set = 8_675_309_123_456_789L;
    fake.seed = -4_242_424_242_424_242L;
    Path files = dir.resolve("world/seasons/seasons");
    Files.createDirectories(files);
    Files.writeString(
        files.resolve("2.yml"),
        "schema-version: 1\nseason: 2\nspawn: { dimension: \"minecraft:overworld\", pos: [0, 70, 18000], yaw: 0 }\n");
    start(Optional.of(set));
    run("/season init 2");
    String secrets = Files.readString(dir.resolve("plugins/Seasons/secrets.yml"));
    SeedSecret seed = seasons.seedSecret();
    assertThat(seed.seed()).hasValue(set);
    PlayerRef alex = join("Alex");
    run("/season pick open");
    standAt(alex, 17000, 0);
    runAs(alex, "/season pick here " + set);
    runAs(alex, "/season pick vote p1");
    run("/season pick start");
    List<String> everything = new ArrayList<>(posts);
    everything.addAll(broadcasts());
    everything.add(String.valueOf(picker().view(Optional.of(alex.id().uuid()))));
    everything.add(String.valueOf(picker().verdictView(100, 100)));
    everything.addAll(run("/season config get seed"));
    everything.add(Files.readString(dir.resolve("world/seasons/data/picker.json")));
    for (String text : everything) {
      assertThat(seed.leaks(text)).as(text).isFalse();
      for (String form : SeedSecret.forms(fake.seed)) {
        assertThat(text).doesNotContain(form);
      }
    }
    assertThat(Files.readString(dir.resolve("plugins/Seasons/secrets.yml"))).isEqualTo(secrets);
    assertThat(seed.scrub("seed " + Long.toHexString(set).toUpperCase(java.util.Locale.ROOT)))
        .isEqualTo("seed " + SeedSecret.MASK);
  }

  @Test
  void versionsAreBackdatedByCommandAndANewOneIsAppendedToTheSeasonPlayedOnly() throws Exception {
    twoSeasons();
    assertThat(run("/season version set 1 1.21.6 --last --generated unknown"))
        .anyMatch(l -> l.contains("1.21.6 or earlier"));
    assertThat(run("/season version set 2 1.21.10 --generated 1.21.10"))
        .anyMatch(l -> l.contains("1.21.10"));
    assertThat(run("/season version show"))
        .anyMatch(l -> l.contains("Season 1: 1.21.6 or earlier"))
        .anyMatch(l -> l.contains("Season 2: 1.21.10, 26.3") || l.contains("Season 2: 1.21.10"));
    seasons.stop();
    FakePlatform before = fake;
    fake = new FakePlatform();
    fake.players.putAll(before.players);
    fake.gameVersion = "26.4";
    start(Optional.empty());
    assertThat(seasons.configSnapshot().season(2).orElseThrow().game().versions()).endsWith("26.4");
    assertThat(seasons.configSnapshot().season(1).orElseThrow().game().versions())
        .containsExactly("1.21.6");
    run("/season pick open");
    assertThat(picker().view(Optional.empty()).orElseThrow().lands())
        .anyMatch(l -> l.season() == 1 && l.versions().equals("1.21.6 or earlier"));
  }

  @Test
  void suggestionsArePreparedWithinTheBudgetAndAVersionChangeIsWarnedAtLaunch() throws Exception {
    twoSeasons();
    run("/season pick open");
    assertThat(run("/season pick suggest")).anyMatch(l -> l.contains("Suggested"));
    PickerState state = picker().state().orElseThrow();
    assertThat(state.pins()).anyMatch(PickerState.Pin::suggested);
    assertThat(run("/season pick prepare")).anyMatch(l -> l.contains("The server runs 26.3"));
    run("/season pick budget 20");
    run("/season pick prepare --confirm");
    for (int i = 0; i < 200; i++) {
      fake.tick();
    }
    List<PickerState.Pin> pins = picker().state().orElseThrow().standing();
    assertThat(pins).anyMatch(p -> p.preview().state() == PickerState.PreviewState.READY);
    // The budget (20 chunks) runs out before every suggestion (16 each) is ready.
    assertThat(picker().previews().used()).isLessThanOrEqualTo(20);
    assertThat(pins).anyMatch(p -> p.preview().state() == PickerState.PreviewState.NO_BUDGET);
    String ready =
        pins.stream()
            .filter(p -> p.preview().state() == PickerState.PreviewState.READY)
            .findFirst()
            .orElseThrow()
            .id();
    run("/season pick winner " + ready);
    run("/season pick accept");
    run("/season pick accept --confirm");
    fake.gameVersion = "26.4";
    assertThat(run("/season status")).anyMatch(l -> l.contains("preview was generated on 26.3"));
  }

  @Test
  void seasonFilesWrittenAfterInitAreSeenOnReload() throws Exception {
    start(Optional.empty());
    run("/season init 2");
    Path files = dir.resolve("world/seasons/seasons");
    Files.createDirectories(files);
    Files.writeString(
        files.resolve("2.yml"),
        "schema-version: 1\nseason: 2\nspawn: { dimension: \"minecraft:overworld\", pos: [0, 70, 18000], yaw: 0 }\n");
    run("/season reload");
    run("/season pick open");
    assertThat(picker().verdictView(300, 18300).warnings())
        .contains("Too close to Season 2's land");
  }

  @Test
  void aPinAnywhereInTheRingGetsAVerdictAtOnceWithNoPreview() throws Exception {
    twoSeasons();
    run("/season pick open");
    var verdict = picker().verdictView(-20000, 3000);
    assertThat(verdict.headline()).isNotBlank();
    assertThat(verdict.biome()).contains("minecraft:plains");
    assertThat(fake.generated).isEmpty();
  }

  @Test
  void aCustomVotePassesAndOffersItsCommandWhileAnEndVoteOffersTheScheduleCommand()
      throws Exception {
    twoSeasons();
    PlayerRef alex = join("Alex");
    PlayerRef sam = join("Sam");
    PlayerRef jo = join("Jo");
    assertThat(
            run("/season vote start end 2026-12-20T19:00+11:00 2026-12-27T19:00+11:00 --quorum 2"))
        .anyMatch(l -> l.contains("Vote 1 is open"));
    runAs(alex, "/season vote 1 1");
    fake.clock.advance(java.time.Duration.ofSeconds(3));
    runAs(sam, "/season vote 1 1");
    runAs(jo, "/season vote 1 2");
    assertThat(run("/season vote close 1")).anyMatch(l -> l.contains("The group chose"));
    var view = seasons.voteService().orElseThrow().views(Optional.empty()).getFirst();
    assertThat(view.passed()).isTrue();
    assertThat(view.command()).contains("/season schedule end 2026-12-20T08:00:00Z");
    assertThat(seasons.configSnapshot().season(2).orElseThrow().plannedEnd()).isEmpty();

    run("/season vote start custom Build contest theme? | Castles | Ships --quorum 3");
    runAs(alex, "/season vote 2 Castles");
    assertThat(run("/season vote close 2"))
        .anyMatch(l -> l.contains("No result") && l.contains("1 ballots, 3 needed"));
  }
}
