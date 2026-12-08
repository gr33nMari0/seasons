// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.GalleryFiles;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.InventorySnapshot;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.snapshot.Measure;
import com.petepeterepeat.seasons.core.snapshot.Measures;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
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
 * Live cells and measures (M14): a live figure wears what its owner wears now and keeps it after
 * they leave; the plaque says online or last seen; the live view follows privacy; first-join
 * dealing; typed measures count from their first use.
 */
class LiveHallTest {
  private static final String WORLD = "minecraft:overworld";
  private static final NeutralItem HELMET = FakeItems.item("minecraft:diamond_helmet", 1);
  private static final NeutralItem SWORD = FakeItems.item("minecraft:iron_sword", 1);
  private static final NeutralItem BREAD = FakeItems.item("minecraft:bread", 5);

  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private final Map<String, PlayerRef> players = new HashMap<>();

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
              - { type: plaque, pos: [6, 66, 8] }
              - { type: archive, pos: [7, 64, 6] }
          c2:
            bounds: { min: [10, 64, 4], max: [14, 67, 8] }
            anchors:
              - { type: figure, pos: [12, 64, 6], yaw: 0 }
              - { type: plaque, pos: [12, 66, 8] }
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
  }

  @AfterEach
  void stop() {
    seasons.stop();
  }

  @Test
  void aLiveFigureWearsWhatItsOwnerWearsAndKeepsItAfterTheyLeave() {
    join("Alex");
    hof("/hof cell assign c1 Alex");
    wear("Alex", Optional.of(HELMET), Optional.of(SWORD));
    standNear("Alex");

    runFor(Duration.ofSeconds(6));

    FakePlatform.Drawn figure = figureIn(6);
    assertThat(figure.equipment().get(0)).contains(HELMET);
    assertThat(figure.equipment().get(4)).contains(SWORD);
    assertThat(plaqueText(6)).contains("Online now").contains("Played");

    // Takes the helmet off: drawn again within 5 s.
    wear("Alex", Optional.empty(), Optional.of(SWORD));
    runFor(Duration.ofSeconds(6));
    assertThat(figureIn(6).equipment().get(0)).isEmpty();

    // Leaves in a helmet: the cell keeps it, and says when they were last seen.
    wear("Alex", Optional.of(HELMET), Optional.of(SWORD));
    fake.sessions.left(players.get("Alex").id());
    fake.leave(players.get("Alex"));
    join("Sam");
    standNear("Sam");
    fake.clock.advance(Duration.ofHours(2));
    runFor(Duration.ofSeconds(6));
    assertThat(figureIn(6).equipment().get(0)).contains(HELMET);
    assertThat(plaqueText(6)).contains("Last seen 2 hours ago");
  }

  @Test
  void theLiveViewFollowsPrivacy() {
    join("Alex");
    join("Sam");
    hof("/hof cell assign c1 Alex");
    // Admins see every live view; Sam isn't one.
    fake.withoutAdmin.add(players.get("Sam").id());
    fake.setBlock(
        7,
        64,
        6,
        new com.petepeterepeat.seasons.core.port.BlockInfo("minecraft:barrel", true, false, false));
    wear("Alex", Optional.of(HELMET), Optional.empty());
    fake.player(players.get("Alex")).inventory =
        carrying(fake.player(players.get("Alex")).inventory);

    // Sam played the season: by default players see it.
    clickArchive("Sam");
    assertThat(fake.opened).hasSize(1);
    assertThat(fake.opened.getLast().pages().getFirst()).contains(Optional.of(BREAD));

    // A visitor who never played this season sees nothing.
    PlayerRef zed = fake.join("Zed");
    fake.withoutAdmin.add(zed.id());
    clickArchive(zed);
    assertThat(fake.opened).hasSize(1);

    // Alex keeps it to themselves.
    asPlayer("Alex", "/hof privacy inventory off");
    clickArchive("Sam");
    assertThat(fake.opened).hasSize(1);
    clickArchive("Alex");
    assertThat(fake.opened).hasSize(2);
  }

  @Test
  void hidingTheFigureLeavesItInTheirSkinOnly() {
    join("Alex");
    hof("/hof cell assign c1 Alex");
    wear("Alex", Optional.of(HELMET), Optional.empty());
    standNear("Alex");
    List<String> said = asPlayer("Alex", "/hof privacy figure off");
    assertThat(said.getFirst()).contains("figure's gear off (your choice)");

    runFor(Duration.ofSeconds(6));

    assertThat(figureIn(6).equipment().stream().allMatch(Optional::isEmpty)).isTrue();
  }

  @Test
  void withDealAtFirstJoinAPlayerGetsACellAsTheyFirstPlay() throws IOException {
    run("/season config set cells.dealAt first-join");

    join("Alex");
    fake.tick();

    assertThat(owned()).containsValue(players.get("Alex").id().uuid().toString());
  }

  @Test
  void aWatchedCellReadsOnlyTheWornAndHeldSlots() {
    join("Alex");
    hof("/hof cell assign c1 Alex");
    wear("Alex", Optional.of(HELMET), Optional.of(SWORD));
    standNear("Alex");
    runFor(Duration.ofSeconds(6));
    assertThat(figureIn(6).equipment().get(0)).contains(HELMET);

    // Watched for a minute: the figure follows the gear without reading the whole inventory.
    int before = fake.snapshotReads.get();
    runFor(Duration.ofSeconds(60));
    assertThat(fake.snapshotReads.get() - before).isZero();
  }

  @Test
  void aLaunchNeverServesLastSeasonsStandings() {
    join("Alex");
    Measures measures = seasons.measures().orElseThrow();
    Measure time = Measure.parse("play-time").orElseThrow();
    // The first look learns the season being played.
    measures.board(time, new Measure.Span.This()).join();
    Measures.Board before = measures.board(time, new Measure.Span.This()).join();
    // Within the reuse period the same board is handed out...
    assertThat(measures.board(time, new Measure.Span.This()).join()).isSameAs(before);
    // ...but not across a launch.
    measures.launched(4);
    assertThat(measures.board(time, new Measure.Span.This()).join()).isNotSameAs(before);
  }

  @Test
  void aTypedMeasureCountsFromItsFirstUseAndSaysSince() {
    join("Alex");
    join("Sam");
    typed("Alex", 10);
    typed("Sam", 2);
    Measures measures = seasons.measures().orElseThrow();
    measures.keepFor(Duration.ofSeconds(1));
    Measure diamonds = Measure.parse("mined:diamond_ore").orElseThrow();

    Measures.Board first = measures.board(diamonds, new Measure.Span.This()).join();
    assertThat(first.standings()).allMatch(s -> s.value() == 0);
    assertThat(first.since()).isEmpty();

    typed("Alex", 13);
    typed("Sam", 7);
    fake.clock.advance(Duration.ofSeconds(2));
    Measures.Board later = measures.board(diamonds, new Measure.Span.This()).join();
    assertThat(later.standings().getFirst().player().name()).isEqualTo("Sam");
    assertThat(later.standings().getFirst().value()).isEqualTo(5);
    assertThat(later.total()).isEqualTo(8);

    // All seasons: the game's own totals.
    Measures.Board all = measures.board(diamonds, new Measure.Span.All()).join();
    assertThat(all.standings().getFirst().value()).isEqualTo(13);
  }

  @Test
  void measuresAreWrittenAsTheyArePlanned() {
    assertThat(Measure.parse("play-time").orElseThrow().kind()).isEqualTo(Measure.Kind.GENERAL);
    assertThat(Measure.parse("minecraft:jump").orElseThrow().kind())
        .isEqualTo(Measure.Kind.GENERAL);
    assertThat(Measure.parse("diamonds").orElseThrow().kind()).isEqualTo(Measure.Kind.COUNT);
    assertThat(Measure.parse("killed:zombie").orElseThrow().stat())
        .isEqualTo("killed:minecraft:zombie");
    assertThat(Measure.parse("firsts").orElseThrow().kind()).isEqualTo(Measure.Kind.FIRSTS);
    assertThat(Measure.parse("eaten:cake")).isEmpty();
    assertThat(Measure.parse("mined:diamond_ore").orElseThrow().covers(new Measure.Span.Past(2)))
        .isFalse();
    assertThat(Measure.parse("deaths").orElseThrow().covers(new Measure.Span.Past(2))).isTrue();
  }

  // Helpers

  private void join(String name) {
    PlayerRef player = fake.join(name);
    fake.sessions.joined(player, false);
    players.put(name, player);
  }

  private void typed(String name, long diamonds) {
    fake.player(players.get(name)).typed.put("mined:minecraft:diamond_ore", diamonds);
  }

  private void standNear(String name) {
    fake.player(players.get(name)).position = Position.of(WORLD, 6, 64, 12);
  }

  private void wear(String name, Optional<NeutralItem> helmet, Optional<NeutralItem> held) {
    InventorySnapshot was = fake.player(players.get(name)).inventory;
    List<Optional<NeutralItem>> storage = new ArrayList<>(was.storage());
    storage.set(0, held);
    List<Optional<NeutralItem>> armour = new ArrayList<>(was.armour());
    armour.set(3, helmet);
    fake.player(players.get(name)).inventory =
        new InventorySnapshot(storage, armour, was.offHand(), was.enderChest());
  }

  private static InventorySnapshot carrying(InventorySnapshot was) {
    List<Optional<NeutralItem>> storage = new ArrayList<>(was.storage());
    storage.set(5, Optional.of(BREAD));
    return new InventorySnapshot(storage, was.armour(), was.offHand(), was.enderChest());
  }

  private FakePlatform.Drawn figureIn(int x) {
    return fake.displays.values().stream()
        .filter(d -> d.kind().equals("figure") && d.at().blockX() == x)
        .reduce((a, b) -> b)
        .orElseThrow();
  }

  private String plaqueText(int x) {
    return fake.displays.entrySet().stream()
        .filter(e -> e.getValue().at().blockX() == x && fake.texts.containsKey(e.getKey()))
        .map(e -> TestSource.plain(fake.texts.get(e.getKey())))
        .reduce((a, b) -> b)
        .orElse("");
  }

  private void clickArchive(String name) {
    clickArchive(players.get(name));
  }

  private void clickArchive(PlayerRef player) {
    var _ =
        fake.handler.decide(
            new com.petepeterepeat.seasons.core.event.Intent.UseBlock(
                player.id(), Position.of(WORLD, 7, 64, 6), true));
  }

  private Map<Integer, String> owned() throws IOException {
    Path file = dir.resolve("world/seasons/galleries/season-3.yml");
    try {
      Gallery gallery =
          GalleryFiles.read(
              "season-3", YamlConfigurationLoader.builder().path(file).build().load());
      Map<Integer, String> out = new HashMap<>();
      gallery
          .cells()
          .forEach(c -> c.owner(3).ifPresent(o -> out.put(c.id().hashCode(), o.uuid().toString())));
      return out;
    } catch (GalleryFiles.Invalid e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  private void runFor(Duration duration) {
    for (long i = 0; i < duration.toSeconds(); i++) {
      fake.clock.advance(Duration.ofSeconds(1));
      fake.tick();
    }
  }

  private List<String> run(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(0), source, command);
    return source.text();
  }

  private List<String> hof(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }

  private List<String> asPlayer(String name, String command) {
    TestSource source = new TestSource(Optional.of(players.get(name).id()));
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }
}
