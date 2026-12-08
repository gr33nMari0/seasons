// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.hall.AnchorType;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.GalleryFiles;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.BlockInfo;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * The Hall at Homecoming (1.8.2): cells with no figure laid out and dealt, cells that hold items
 * left alone, clearing and putting back, taking back and dealing again, and the figure a cell shows
 * while its season is played.
 */
class CellDealTest {
  private static final String WORLD = "minecraft:overworld";
  @TempDir Path dir;
  private FakePlatform fake = new FakePlatform();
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
    // Three cells with bounds and nothing else, tagged west to east; the hub is to the east.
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
            bounds: { min: [4, 64, 4], max: [8, 67, 8] }
          c2:
            bounds: { min: [10, 64, 4], max: [14, 67, 8] }
          c3:
            bounds: { min: [16, 64, 4], max: [20, 67, 8] }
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
    start();
  }

  private void start() {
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
    return answered(0, command);
  }

  private List<String> hof(String command) {
    return answered(1, command);
  }

  /**
   * Runs a command and waits for its reply, which comes once a worker (the ranking) is back for a
   * deal: up to 5 seconds, then a little more for anything after it.
   */
  private List<String> answered(int root, String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(root), source, command);
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    // A redeal answers twice: what it took back, then the deal.
    boolean redeal = command.contains("redeal") && !command.contains("--dry-run");
    while (System.nanoTime() < until
        && (source.text().isEmpty()
            || (redeal
                && source.text().stream()
                    .noneMatch(l -> l.startsWith("Dealt") || l.startsWith("Nobody is waiting"))))) {
      settle();
    }
    settle();
    return source.text();
  }

  /** Lets work handed to a worker (the ranking) come back, and the draws run. */
  private void settle() {
    for (int i = 0; i < 20; i++) {
      fake.tick();
      try {
        Thread.sleep(5);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }

  private Cell cell(String id) throws IOException {
    Path file = dir.resolve("world/seasons/galleries/season-3.yml");
    try {
      Gallery gallery =
          GalleryFiles.read(
              "season-3", YamlConfigurationLoader.builder().path(file).build().load());
      return gallery.cell(id).orElseThrow();
    } catch (GalleryFiles.Invalid e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  private Optional<String> owner(String id) throws IOException {
    return cell(id)
        .owner(3)
        .map(p ->
            players.entrySet().stream()
                .filter(e -> e.getValue().id().equals(p))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("?"));
  }

  /** Alex, Sam and Kim play, Sam the most and Alex the least. */
  private void played() {
    for (String name : List.of("Alex", "Sam", "Kim")) {
      PlayerRef player = fake.join(name);
      fake.sessions.joined(player, false);
      players.put(name, player);
    }
    stat("Alex", 10);
    stat("Sam", 90);
    stat("Kim", 40);
  }

  private void stat(String name, long minutes) {
    fake.player(players.get(name)).statistics.put("minecraft:play_time", 20L * 60 * minutes);
  }

  private BlockInfo block(Position at) {
    return fake.blockAt(at);
  }

  private Position archiveOf(String id) throws IOException {
    return cell(id).anchor(AnchorType.ARCHIVE).orElseThrow().at();
  }

  /** Opens decorating and waits for the cells to go out. */
  private List<String> open() throws IOException {
    List<String> said = run("/season decorate open");
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until && owner("c3").isEmpty()) {
      settle();
    }
    return said;
  }

  @Test
  void cellsWithNoFigureAreLaidOutThenDealtByRank() throws IOException {
    played();

    assertThat(open()).singleElement().asString().contains("cells go out by play-time");

    assertThat(owner("c3")).contains("Sam");
    assertThat(owner("c2")).contains("Kim");
    assertThat(owner("c1")).contains("Alex");
    for (String id : List.of("c1", "c2", "c3")) {
      Cell laid = cell(id);
      for (AnchorType type :
          List.of(
              AnchorType.FIGURE,
              AnchorType.PLAQUE,
              AnchorType.ARCHIVE,
              AnchorType.TROPHY,
              AnchorType.ENTRY)) {
        assertThat(laid.anchor(type)).as(id + " " + type.id()).isPresent();
      }
      assertThat(block(archiveOf(id)).type()).startsWith("minecraft:barrel");
    }
    assertThat(run("/season decorate status"))
        .contains("Decorating, Season 3", "Everyone who earned a cell has one.");
  }

  @Test
  void aHandPlacedFigureStaysAndTheRestIsAddedAroundIt() throws IOException {
    played();
    hof("/hof cell anchor season-3:c1 figure 5 64 5");
    hof("/hof cell anchor season-3:c2 figure 12 64 6");
    hof("/hof cell anchor season-3:c3 figure 18 64 6");
    fake.setBlock(8, 66, 8, FakePlatform.STONE);

    // Cells with a figure are dealt as built; laying out adds what they lack.
    open();
    assertThat(cell("c1").anchor(AnchorType.PLAQUE)).isEmpty();
    hof("/hof cell layout season-3:c1");
    hof("/hof cell layout confirm");

    Cell c1 = cell("c1");
    assertThat(c1.anchor(AnchorType.FIGURE).orElseThrow().at().blockX()).isEqualTo(5);
    assertThat(c1.anchor(AnchorType.PLAQUE)).isPresent();
    assertThat(c1.anchor(AnchorType.ENTRY)).isPresent();
    assertThat(block(Position.of(WORLD, 8, 66, 8))).isEqualTo(FakePlatform.STONE);
  }

  @Test
  void aCellHoldingItemsIsNeitherClearedNorDealt() throws IOException {
    played();
    fake.setBlock(12, 64, 6, FakePlatform.CHEST);
    fake.containers.put(
        List.of(12, 64, 6), List.of(Optional.of(FakeItems.item("minecraft:diamond", 3))));

    open();

    assertThat(cell("c2").anchors()).isEmpty();
    assertThat(owner("c2")).isEmpty();
    assertThat(block(Position.of(WORLD, 12, 64, 6))).isEqualTo(FakePlatform.CHEST);
    assertThat(owner("c3")).contains("Sam");
    assertThat(owner("c1")).contains("Kim");
    assertThat(run("/season decorate status"))
        .anyMatch(line -> line.startsWith("1 earned a cell and have none: Alex."));
  }

  @Test
  void aClearIsUndoneBlockForBlockAndARefusalSaysWhatHoldsSomething() throws IOException {
    fake.setBlock(5, 65, 5, FakePlatform.STONE);

    assertThat(hof("/hof cell clear season-3:c1")).contains("Cleared cell season-3:c1.");
    assertThat(block(Position.of(WORLD, 5, 65, 5))).isEqualTo(BlockInfo.AIR);

    assertThat(hof("/hof cell clear undo season-3:c1"))
        .containsExactly("Put cell season-3:c1 back as it was.");
    assertThat(block(Position.of(WORLD, 5, 65, 5)).type()).isEqualTo("minecraft:stone");

    fake.keptEntities.put(List.of(6, 64, 6), "minecraft:item_frame");
    assertThat(hof("/hof cell clear season-3:c1"))
        .containsExactly(
            "Cell season-3:c1 isn't cleared: minecraft:item_frame at 6 64 6 holds something. Take"
                + " it out first.");
  }

  @Test
  void aCellChangedSinceItsClearIsPutBackOnlyWhenForced() throws IOException {
    fake.setBlock(5, 65, 5, FakePlatform.STONE);
    hof("/hof cell clear season-3:c1");
    fake.setBlock(6, 65, 6, FakePlatform.STONE);

    assertThat(hof("/hof cell clear undo season-3:c1"))
        .singleElement()
        .asString()
        .contains("changed after it was laid out or cleared");
    assertThat(hof("/hof cell clear undo season-3:c1 --force"))
        .containsExactly("Put cell season-3:c1 back as it was.");
    assertThat(block(Position.of(WORLD, 5, 65, 5)).type()).isEqualTo("minecraft:stone");
    assertThat(block(Position.of(WORLD, 6, 65, 6))).isEqualTo(BlockInfo.AIR);
  }

  @Test
  void anOwnedCellIsClearedOnlyWhenAskedFor() throws IOException {
    played();
    open();

    assertThat(hof("/hof cell clear season-3:c3"))
        .containsExactly("Cell season-3:c3 belongs to Sam. Add --owned to clear it anyway.");
    assertThat(hof("/hof cell clear season-3:c3 --owned")).contains("Cleared cell season-3:c3.");
  }

  @Test
  void undealKeepsWhatWasBuiltInAndRedealDealsTheRestAgainInOrder() throws IOException {
    played();
    open();
    // Kim builds in her cell; Sam and Alex haven't touched theirs.
    fake.setBlock(11, 66, 5, FakePlatform.STONE);

    List<String> back = run("/season decorate undeal --all");
    assertThat(back)
        .contains(
            "Took back 2 cells.",
            "• season-3:c2 is kept: something was built in it since it was dealt");
    assertThat(owner("c3")).isEmpty();
    assertThat(owner("c2")).contains("Kim");

    // Alex now leads: redealt, Alex gets the cell nearest the hub that is free.
    stat("Alex", 500);
    run("/season decorate redeal");
    assertThat(owner("c3")).contains("Alex");
    assertThat(owner("c1")).contains("Sam");
    assertThat(owner("c2")).contains("Kim");
  }

  @Test
  void aDryRunDealsNothing() throws IOException {
    played();
    run("/season config set decorating.opens manual");
    open();
    run("/season decorate undeal --all");
    assertThat(owner("c3")).isEmpty();

    assertThat(run("/season decorate deal --dry-run"))
        .contains("A deal now would give 3 cells:", "• Sam → season-3:c3");
    assertThat(owner("c3")).isEmpty();
    assertThat(run("/season decorate deal")).contains("Dealt 3 cells:");
    assertThat(owner("c3")).contains("Sam");
  }

  @Test
  void playersLeftWaitingAreDealtByRankWhenCellsAppearNotInTheOrderTheyComeBy() throws IOException {
    played();
    run("/season config set cells.defaultLayout none");
    run("/season decorate open");
    assertThat(owner("c3")).isEmpty();

    for (String[] at :
        List.of(new String[] {"c1", "6"}, new String[] {"c2", "12"}, new String[] {"c3", "18"})) {
      hof("/hof cell anchor season-3:" + at[0] + " figure " + at[1] + " 64 6");
    }
    settle();
    assertThat(owner("c3")).as("nobody is handed a cell by the sweep").isEmpty();

    assertThat(run("/season decorate deal")).contains("Dealt 3 cells:");
    assertThat(owner("c3")).contains("Sam");
    assertThat(owner("c2")).contains("Kim");
    assertThat(owner("c1")).contains("Alex");
  }

  @Test
  void aTemplateThatFitsIsStampedAndOneThatDoesntLeavesTheCellToAuto() throws IOException {
    hof("/hof cell new season-3 c9");
    hof("/hof cell bounds season-3:c9 22 64 12 26 68 16");
    run("/season config set cells.defaultLayout alcove");

    hof("/hof cell layout season-3:c9");
    assertThat(hof("/hof cell layout confirm")).contains("Laid out 1 cells.");
    assertThat(fake.templates.placed).isNotEmpty();
    assertThat(cell("c9").anchor(AnchorType.FIGURE)).isPresent();
    assertThat(cell("c9").anchor(AnchorType.PLAQUE)).isPresent();

    // c1 is 5 × 4 × 5 inside, alcove 5 × 5 × 5: auto instead.
    int placed = fake.templates.placed.size();
    hof("/hof cell layout season-3:c1");
    assertThat(hof("/hof cell layout confirm")).contains("Laid out 1 cells.");
    assertThat(fake.templates.placed).hasSize(placed);
    assertThat(block(archiveOf("c1")).type()).startsWith("minecraft:barrel");
  }

  @Test
  void openingAgainOffersToDealWhenAnyoneIsWaiting() throws IOException {
    played();
    open();
    run("/season decorate undeal --all");

    assertThat(run("/season decorate open"))
        .anyMatch(line -> line.contains("is already open"))
        .anyMatch(line -> line.contains("3 players have no cell yet"));
  }

  @Test
  void aCellShowsItsOwnersFigureWhileTheSeasonIsPlayed() throws IOException {
    // The skin-only figure of 1.8.2; live is M14's default (LiveHallTest).
    run("/season config set cells.inProgressFigure skin");
    played();
    open();

    List<FakePlatform.Drawn> figures =
        fake.displays.values().stream()
            .filter(d -> d.tag().endsWith("/placeholder") && d.figure().isPresent())
            .toList();
    assertThat(figures).hasSize(3);
    assertThat(fake.texts.values().stream().map(TestSource::plain))
        .anyMatch(text -> text.contains("Sam · Season 3 in progress"));

    run("/season config set cells.inProgressFigure none");
    hof("/hof gallery render season-3");
    assertThat(fake.displays.values())
        .noneMatch(d -> d.tag().endsWith("/placeholder") && d.figure().isPresent());
  }

  @Test
  void anOfflineOwnersCellStillShowsTheirFigureWhileTheSeasonIsPlayed() throws IOException {
    played();
    open();
    for (PlayerRef player : players.values()) {
      fake.leave(player);
    }
    fake.displays.clear();

    hof("/hof gallery render season-3");

    assertThat(fake.displays.values())
        .filteredOn(d -> d.tag().endsWith("/placeholder") && d.figure().isPresent())
        .hasSize(3);
  }

  @Test
  void aCellAssignedByUuidToSomeoneSeasonsHasNoRecordOfIsNamedOnTheDashboard() throws Exception {
    PlayerRef robin =
        new PlayerRef(
            new PlayerId(
                java.util.UUID.nameUUIDFromBytes("Robin".getBytes(StandardCharsets.UTF_8))),
            "Robin");
    fake.remember(robin);

    hof("/hof cell assign season-3:c1 " + robin.id().uuid());

    var view = seasons.gallery(3).get(10, java.util.concurrent.TimeUnit.SECONDS).orElseThrow();
    assertThat(view.cells())
        .filteredOn(c -> c.cell().equals("c1"))
        .singleElement()
        .satisfies(c ->
            assertThat(c.owner()).hasValueSatisfying(o -> assertThat(o.name()).isEqualTo("Robin")));
  }

  /** Alex and Sam play, Sam the most; decorating opens and deals them; then Kim first plays. */
  private PlayerRef kimComesLate() throws IOException {
    for (String name : List.of("Alex", "Sam")) {
      PlayerRef player = fake.join(name);
      fake.sessions.joined(player, false);
      players.put(name, player);
    }
    stat("Alex", 10);
    stat("Sam", 90);
    open();
    assertThat(owner("c3")).contains("Sam");
    fake.clock.advance(java.time.Duration.ofMinutes(5));
    PlayerRef kim = fake.join("Kim");
    fake.sessions.joined(kim, false);
    players.put("Kim", kim);
    stat("Kim", 40);
    settle();
    return kim;
  }

  private long broadcastsWith(String text) {
    return fake.broadcasts.stream().map(TestSource::plain).filter(t -> t.contains(text)).count();
  }

  @Test
  void aPlayerWhoFirstPlaysAfterDecoratingOpensWaitsForFinalDecorating() throws IOException {
    run("/season config set decorating.lateCells final");
    kimComesLate();

    assertThat(owner("c1")).isEmpty();
    assertThat(run("/season decorate status"))
        .anyMatch(l -> l.contains("1 first played after decorating opened") && l.contains("Kim"))
        .anyMatch(l -> l.contains("Everyone who earned a cell has one."));
    assertThat(run("/season decorate deal")).anyMatch(l -> l.startsWith("Nobody is waiting"));
    assertThat(run("/season decorate deal --late --dry-run"))
        .anyMatch(l -> l.contains("Kim") && l.contains("season-3:c1"));
    assertThat(owner("c1")).isEmpty();

    assertThat(run("/season decorate final"))
        .anyMatch(l -> l.startsWith("Final decorating for Season 3 has started"));
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until && owner("c1").isEmpty()) {
      settle();
    }
    assertThat(owner("c1")).contains("Kim");
    assertThat(broadcastsWith("Final decorating has started for Season 3!")).isEqualTo(1);
    assertThat(run("/season decorate final"))
        .anyMatch(l -> l.contains("has already started this season"));
  }

  @Test
  void dealLateDealsTheLatePlayersWithoutStartingFinalDecorating() throws IOException {
    run("/season config set decorating.lateCells final");
    kimComesLate();

    run("/season decorate deal --late");

    assertThat(owner("c1")).contains("Kim");
    assertThat(broadcastsWith("Final decorating")).isZero();
  }

  @Test
  void finalDecoratingStartsOnceFinalBeforeThePlannedEnd() throws IOException {
    run("/season config set decorating.lateCells final");
    run("/season config set decorating.finalStarts before-end");
    kimComesLate();
    java.time.Instant end = fake.clock.instant().plus(java.time.Duration.ofDays(30));
    run("/season schedule end " + end);
    assertThat(run("/season decorate status")).anyMatch(l -> l.contains("Final decorating starts"));

    fake.clock.advance(java.time.Duration.ofDays(23).minusHours(1));
    settle();
    assertThat(owner("c1")).isEmpty();

    fake.clock.advance(java.time.Duration.ofHours(2));
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until && owner("c1").isEmpty()) {
      settle();
    }
    assertThat(owner("c1")).contains("Kim");
    assertThat(broadcastsWith("Final decorating has started: Season 3 ends in")).isEqualTo(1);

    // Moving the end later doesn't start it again.
    run("/season schedule end " + end.plus(java.time.Duration.ofDays(30)));
    settle();
    assertThat(broadcastsWith("Final decorating has started")).isEqualTo(1);
  }

  @Test
  void withLateCellsAtLoginALatePlayerIsDealtStraightAway() throws IOException {
    kimComesLate();

    assertThat(owner("c1")).contains("Kim");
  }

  @Test
  void aChangeACrashCutShortIsPutBackAtTheNextStart() throws IOException {
    fake.setBlock(5, 65, 5, FakePlatform.STONE);
    hof("/hof cell clear season-3:c1");
    assertThat(block(Position.of(WORLD, 5, 65, 5))).isEqualTo(BlockInfo.AIR);
    seasons.stop();

    // As if the server stopped before the change's finish was written.
    Path journal = dir.resolve("world/seasons/data/journal.log");
    List<String> lines = new ArrayList<>(Files.readAllLines(journal, StandardCharsets.UTF_8));
    assertThat(lines.getLast()).contains("CELL_CLEAR_DONE");
    lines.removeLast();
    Files.write(journal, lines, StandardCharsets.UTF_8);

    FakePlatform before = fake;
    fake = new FakePlatform();
    fake.blocks.putAll(before.blocks);
    start();
    settle();

    assertThat(block(Position.of(WORLD, 5, 65, 5)).type()).isEqualTo("minecraft:stone");
    assertThat(Files.readAllLines(journal, StandardCharsets.UTF_8).getLast())
        .contains("CELL_CLEAR_DONE");
  }
}
