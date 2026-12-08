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
import com.petepeterepeat.seasons.core.port.Imports;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.scenario.CrashPoint;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * Moving cells' contents (M14): swaps and moves take blocks, containers' items, decoration
 * entities, anchors and owners exactly once; a move a crash cut short is rolled back from both
 * snapshots; doorways that face apart turn the contents; ordering and shifting are runs of swaps.
 */
class CellMovesTest {
  private static final String WORLD = "minecraft:overworld";
  private static final NeutralItem DIAMONDS = new NeutralItem(new byte[] {1, 2, 3});
  private static final NeutralItem BREAD = new NeutralItem(new byte[] {4, 5});

  @TempDir Path dir;
  private FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private final Map<String, PlayerRef> players = new HashMap<>();
  private final SavingImports imports = new SavingImports();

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
    // c1 to c3 open south onto a hallway at z 9 to 11, c4 opens north onto it, c5 is taller.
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
              - { type: gate, pos: [5, 64, 9] }
              - { type: gate, pos: [7, 66, 9] }
              - { type: figure, pos: [6, 64, 6], yaw: 0 }
          c2:
            bounds: { min: [10, 64, 4], max: [14, 67, 8] }
            anchors:
              - { type: gate, pos: [11, 64, 9] }
              - { type: gate, pos: [13, 66, 9] }
              - { type: figure, pos: [12, 64, 5], yaw: 0 }
          c3:
            bounds: { min: [16, 64, 4], max: [20, 67, 8] }
            anchors:
              - { type: gate, pos: [17, 64, 9] }
              - { type: gate, pos: [19, 66, 9] }
          c4:
            bounds: { min: [4, 64, 12], max: [8, 67, 16] }
            anchors:
              - { type: gate, pos: [5, 64, 11] }
              - { type: gate, pos: [7, 66, 11] }
          c5:
            bounds: { min: [22, 64, 4], max: [26, 69, 8] }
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

  private com.petepeterepeat.seasons.core.scenario.@org.jspecify.annotations.Nullable ScenarioHooks
      hooks;

  /** While true, the writer's work waits in {@link #heldWrites}, as a slow disk would. */
  private boolean holdWrites;

  private final List<Runnable> heldWrites = new java.util.ArrayList<>();

  private void start() {
    fake.imports = imports;
    seasons =
        new Seasons(
            fake.platform(new Capabilities(EnumSet.allOf(Capability.class)), dir),
            "1.2.3",
            fake.clock,
            webhooks,
            MapPublisher.NONE,
            Map.of(),
            new SerialWriter(task -> {
              if (holdWrites) {
                heldWrites.add(task);
              } else {
                task.run();
              }
            }),
            Optional.ofNullable(hooks));
    seasons.start();
  }

  @AfterEach
  void stop() {
    seasons.stop();
  }

  @Test
  void aSwapTakesBlocksItemsEntitiesAnchorsAndOwnersExactlyOnce() throws IOException {
    decorate();

    List<String> said = hof("/hof cell contents swap c1 c2");

    assertThat(said.getFirst()).contains("Swapped the contents of season-3:c1 and season-3:c2");
    // c1's chest and its items are in c2 now, at the same place in the cell; c2's frame in c1.
    assertThat(fake.blockAt(Position.of(WORLD, 11, 64, 5)).type()).isEqualTo("minecraft:chest");
    assertThat(fake.containers.get(List.of(11, 64, 5)))
        .containsExactly(Optional.of(DIAMONDS), Optional.of(BREAD));
    assertThat(fake.containers).doesNotContainKey(List.of(5, 64, 5));
    assertThat(fake.keptEntities).containsEntry(List.of(7, 65, 7), "minecraft:item_frame");
    assertThat(fake.keptEntities).doesNotContainKey(List.of(13, 65, 7));
    assertThat(fake.blockAt(Position.of(WORLD, 5, 64, 5))).isEqualTo(BlockInfo.AIR);
    assertThat(owner("c1")).contains("Sam");
    assertThat(owner("c2")).contains("Alex");
    // Figures go with their contents; gates stay with the doorway.
    assertThat(cell("c2").anchor(AnchorType.FIGURE).orElseThrow().at().blockX()).isEqualTo(12);
    assertThat(cell("c2").anchor(AnchorType.FIGURE).orElseThrow().at().blockZ()).isEqualTo(6);
    assertThat(cell("c1").anchor(AnchorType.FIGURE).orElseThrow().at().blockZ()).isEqualTo(5);
    assertThat(cell("c1").anchors(AnchorType.GATE))
        .extracting(a -> a.at().blockX())
        .containsExactlyInAnyOrder(5, 7);
    assertThat(imports.saves).isPositive();
    assertThat(lastJournalLine()).contains("CELL_MOVE_DONE");
  }

  @Test
  void undoSwapsThemBackAndIsRefusedOnceACellChanged() throws IOException {
    decorate();
    hof("/hof cell contents swap c1 c2");

    List<String> said = hof("/hof cell contents undo");

    assertThat(said.getFirst()).contains("back where they were");
    assertThat(fake.containers.get(List.of(5, 64, 5)))
        .containsExactly(Optional.of(DIAMONDS), Optional.of(BREAD));
    assertThat(owner("c1")).contains("Alex");
    assertThat(hof("/hof cell contents undo").getFirst()).contains("No cell move to put back");

    hof("/hof cell contents swap c1 c2");
    fake.setBlock(12, 66, 6, FakePlatform.STONE);
    assertThat(hof("/hof cell contents undo").getFirst()).contains("changed after the move");
    assertThat(hof("/hof cell contents undo --force").getFirst()).contains("back where they were");
    assertThat(owner("c1")).contains("Alex");

    // /hof undo puts back the last move too.
    hof("/hof cell contents swap c1 c2");
    assertThat(owner("c1")).contains("Sam");
    assertThat(hof("/hof undo").getFirst()).contains("back where they were");
    assertThat(owner("c1")).contains("Alex");
  }

  @Test
  void aMoveThatFailsPartWayIsPutBackAtOnce() throws IOException {
    decorate();
    // The first cell is written, then writing the second fails.
    fake.placesBeforeCrash = 1;

    assertThat(hof("/hof cell contents swap c1 c2").getFirst())
        .contains("failed and nothing changed");

    // Put back at once, not left for the next start: every item once, in its own cell.
    assertThat(lastJournalLine()).contains("CELL_MOVE_DONE");
    assertThat(fake.containers.get(List.of(5, 64, 5)))
        .containsExactly(Optional.of(DIAMONDS), Optional.of(BREAD));
    assertThat(fake.keptEntities).containsOnlyKeys(List.of(13, 65, 7));
    assertThat(fake.blockAt(Position.of(WORLD, 12, 66, 6)).type()).isEqualTo("minecraft:stone");
    assertThat(owner("c1")).contains("Alex");
    assertThat(hof("/hof cell contents swap c1 c2").getFirst()).contains("Swapped the contents");
  }

  @Test
  void aMoveACrashCutShortIsRolledBackFromBothSnapshots() throws IOException {
    seasons.stop();
    hooks =
        TestHooks.of(() -> {
          throw new IllegalStateException("halted");
        });
    // A fresh platform, so only the new Seasons' commands are registered.
    fake = new FakePlatform();
    players.clear();
    start();
    decorate();
    hooks.arm(CrashPoint.CELL_MOVE_WRITTEN, players.get("Alex").id());
    List<String> said = asPlayer("Alex", "/hof cell contents swap c1 c2");
    assertThat(lastJournalLine())
        .as(
            "said %s, journal %s",
            said, Files.readAllLines(dir.resolve("world/seasons/data/journal.log")))
        .contains("CELL_MOVE_STARTED");
    seasons.stop();

    FakePlatform before = fake;
    fake = new FakePlatform();
    fake.blocks.putAll(before.blocks);
    fake.containers.putAll(before.containers);
    fake.keptEntities.putAll(before.keptEntities);
    hooks = null;
    start();
    settle();

    // Exactly as before the move: every item once, in its own cell.
    assertThat(fake.containers.get(List.of(5, 64, 5)))
        .containsExactly(Optional.of(DIAMONDS), Optional.of(BREAD));
    assertThat(
            fake.containers.values().stream().filter(c -> c.stream().anyMatch(Optional::isPresent)))
        .hasSize(1);
    assertThat(fake.keptEntities).containsOnlyKeys(List.of(13, 65, 7));
    assertThat(fake.blockAt(Position.of(WORLD, 12, 66, 6)).type()).isEqualTo("minecraft:stone");
    assertThat(cell("c1").owner(3)).isPresent();
    assertThat(lastJournalLine()).contains("CELL_MOVE_DONE");
  }

  @Test
  void aCellBeingMovedCantBeUsedAndAChangeMeanwhileStopsTheMove() throws IOException {
    decorate();
    // The move's snapshots are being saved: its writes wait.
    holdWrites = true;
    TestSource source = hofAsync("/hof cell contents swap c1 c2");

    // Meanwhile nothing in either cell can be used.
    var decision =
        fake.handler.decide(
            new com.petepeterepeat.seasons.core.event.Intent.UseBlock(
                players.get("Sam").id(), Position.of(WORLD, 5, 64, 5), true));
    assertThat(decision).isInstanceOf(com.petepeterepeat.seasons.core.event.Decision.Deny.class);

    // Something changes all the same (a hopper, another plugin): the move stops and writes nothing.
    fake.containers.put(List.of(5, 64, 5), List.of(Optional.of(DIAMONDS)));
    holdWrites = false;
    while (!heldWrites.isEmpty()) {
      heldWrites.removeFirst().run();
    }
    settle();

    assertThat(source.text().getFirst()).contains("changed while the move was being saved");
    assertThat(fake.containers.get(List.of(5, 64, 5))).containsExactly(Optional.of(DIAMONDS));
    assertThat(fake.keptEntities).containsOnlyKeys(List.of(13, 65, 7));
    assertThat(owner("c1")).contains("Alex");
    assertThat(lastJournalLine()).contains("CELL_MOVE_DONE");
  }

  @Test
  void contentsTurnWhenTheDoorwaysFaceApart() throws IOException {
    decorate();

    List<String> said = hof("/hof cell contents move c1 c4");

    assertThat(said.getFirst()).contains("turned 180°");
    // The chest at the back-left of c1 (5, 5) is at the back-left of c4, seen from its doorway.
    assertThat(fake.containers.get(List.of(7, 64, 15)))
        .containsExactly(Optional.of(DIAMONDS), Optional.of(BREAD));
    Position figure = cell("c4").anchor(AnchorType.FIGURE).orElseThrow().at();
    assertThat(List.of(figure.blockX(), figure.blockZ())).containsExactly(6, 14);
    assertThat(Math.abs(figure.yaw())).isEqualTo(180f);
    assertThat(owner("c4")).contains("Alex");
    assertThat(cell("c1").owners()).isEmpty();
    assertThat(fake.containers).doesNotContainKey(List.of(5, 64, 5));
  }

  @Test
  void movesAreRefusedWithTheReason() throws IOException {
    decorate();

    assertThat(hof("/hof cell contents swap c1 c5").getFirst()).contains("aren't the same size");
    assertThat(hof("/hof cell contents move c1 c2").getFirst()).contains("isn't empty");
    fake.player(players.get("Sam")).position = Position.of(WORLD, 12, 64, 6);
    assertThat(hof("/hof cell contents swap c1 c2").getFirst()).contains("Sam is in season-3:c2");
    fake.player(players.get("Sam")).position = Position.of(WORLD, 35, 64, 10);
    run("/season config set cells.moveEntities false");
    assertThat(hof("/hof cell contents swap c1 c2").getFirst())
        .contains("holds minecraft:item_frame at 13 65 7");
    // Nothing moved.
    assertThat(owner("c1")).contains("Alex");
    assertThat(fake.containers).containsKey(List.of(5, 64, 5));
  }

  @Test
  void aDryRunSaysWhatWouldMoveAndMovesNothing() throws IOException {
    decorate();

    assertThat(hof("/hof cell contents swap c1 c2 --dry-run").getFirst())
        .contains("Would swap the contents of season-3:c1 and season-3:c2");

    assertThat(owner("c1")).contains("Alex");
    assertThat(Files.exists(dir.resolve("world/seasons/data/cells/moves"))).isFalse();
  }

  @Test
  void orderingByNamePutsTheFirstNameNearestTheHub() throws IOException {
    join("Zed");
    join("Amy");
    join("Max");
    hof("/hof cell assign c1 Zed");
    hof("/hof cell assign c2 Amy");
    hof("/hof cell assign c3 Max");

    List<String> plan = hof("/hof gallery order season-3 by name --dry-run");
    assertThat(plan.getFirst()).contains("season-3: 1 to do");
    assertThat(plan.get(1)).contains("swap c3 and c2");
    assertThat(owner("c1")).contains("Zed");

    hof("/hof gallery order season-3 by name");
    // The hub is east, so c3 is nearest.
    assertThat(owner("c3")).contains("Amy");
    assertThat(owner("c2")).contains("Max");
    assertThat(owner("c1")).contains("Zed");
    assertThat(hof("/hof gallery order season-3 by name").getFirst())
        .contains("already in that order");
  }

  @Test
  void aShiftMovesARunAlongByOneIntoTheEmptyCell() throws IOException {
    join("Zed");
    join("Amy");
    hof("/hof cell assign c1 Zed");
    hof("/hof cell assign c2 Amy");
    fake.setBlock(11, 64, 5, FakePlatform.STONE);

    hof("/hof gallery shift season-3 c1 c3");

    assertThat(owner("c3")).contains("Amy");
    assertThat(owner("c2")).contains("Zed");
    assertThat(cell("c1").owners()).isEmpty();
    assertThat(fake.blockAt(Position.of(WORLD, 17, 64, 5)).type()).isEqualTo("minecraft:stone");
    assertThat(fake.blockAt(Position.of(WORLD, 11, 64, 5))).isEqualTo(BlockInfo.AIR);
  }

  @Test
  void aGalleryKeptInRankOrderIsOrderedDailyButNeverWhileDecoratingIsOpen() throws IOException {
    join("Zed");
    join("Amy");
    join("Max");
    hof("/hof cell assign c1 Zed");
    hof("/hof cell assign c2 Amy");
    hof("/hof cell assign c3 Max");
    playTime("Zed", 90);
    playTime("Max", 50);
    playTime("Amy", 10);
    Path file = dir.resolve("world/seasons/galleries/season-3.yml");
    Files.writeString(
        file, Files.readString(file).replace("season: 3\n", "season: 3\norder: rank\n"));
    run("/season reload");
    // The fake clock stands at 12:00.
    run("/season config set cells.orderAt 11:59");
    // Today's ordering already ran (with nothing to order) as the commands above ticked.
    fake.clock.advance(java.time.Duration.ofDays(1));
    fake.tick();
    settleUntil(() -> "Amy".equals(owner("c1").orElse("")));

    // Best nearest the hub (east): Zed, Max, Amy.
    assertThat(owner("c3")).contains("Zed");
    assertThat(owner("c2")).contains("Max");
    assertThat(owner("c1")).contains("Amy");

    // Once the window is open, out-of-order cells stay put the next day.
    run("/season decorate open");
    settle();
    hof("/hof cell contents swap c3 c1");
    fake.clock.advance(java.time.Duration.ofDays(1));
    fake.tick();
    settle();
    assertThat(owner("c3")).contains("Amy");

    // With cells.orderWhileDecorating, they're ordered the next day all the same.
    run("/season config set cells.orderWhileDecorating true");
    fake.clock.advance(java.time.Duration.ofDays(1));
    fake.tick();
    settleUntil(() -> "Amy".equals(owner("c1").orElse("")));
    assertThat(owner("c3")).contains("Zed");
  }

  // Helpers

  /** Alex owns c1 with a chest of diamonds and bread; Sam owns c2 with an item frame and stone. */
  private void decorate() {
    join("Alex");
    join("Sam");
    hof("/hof cell assign c1 Alex");
    hof("/hof cell assign c2 Sam");
    fake.setBlock(5, 64, 5, new BlockInfo("minecraft:chest", true, false, false));
    fake.containers.put(List.of(5, 64, 5), List.of(Optional.of(DIAMONDS), Optional.of(BREAD)));
    fake.keptEntities.put(List.of(13, 65, 7), "minecraft:item_frame");
    fake.setBlock(12, 66, 6, FakePlatform.STONE);
  }

  private void playTime(String name, long minutes) {
    fake.player(players.get(name)).statistics.put("minecraft:play_time", 20L * 60 * minutes);
  }

  /** Settles until a condition holds, or 5 seconds pass. */
  private void settleUntil(IoCheck check) throws IOException {
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until && !check.holds()) {
      settle();
    }
  }

  @FunctionalInterface
  private interface IoCheck {
    boolean holds() throws IOException;
  }

  private void join(String name) {
    PlayerRef player = fake.join(name);
    fake.sessions.joined(player, false);
    fake.player(player).position = Position.of(WORLD, 35, 64, 10);
    players.put(name, player);
  }

  private List<String> run(String command) {
    return answered(0, command);
  }

  private List<String> hof(String command) {
    return answered(1, command);
  }

  private List<String> asPlayer(String name, String command) {
    TestSource source = new TestSource(Optional.of(players.get(name).id()));
    TestCommands.run(fake.commands.get(1), source, command);
    settle();
    return source.text();
  }

  private TestSource hofAsync(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(1), source, command);
    return source;
  }

  private List<String> answered(int root, String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(root), source, command);
    long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < until && source.text().isEmpty()) {
      settle();
    }
    settle();
    return source.text();
  }

  private void settle() {
    for (int i = 0; i < 20; i++) {
      fake.tick();
      try {
        Thread.sleep(2);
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

  private String lastJournalLine() throws IOException {
    return Files.readAllLines(dir.resolve("world/seasons/data/journal.log"), StandardCharsets.UTF_8)
        .getLast();
  }

  /** Counts the world saves a move asks for; nothing else of imports is used. */
  private static final class SavingImports implements Imports {
    int saves;

    @Override
    public CompletableFuture<Scan> scan(Position min, Position max) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean emptyContainer(Position block) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean fillContainer(Position block, List<Optional<NeutralItem>> slots) {
      throw new UnsupportedOperationException();
    }

    @Override
    public boolean remove(UUID entity) {
      throw new UnsupportedOperationException();
    }

    @Override
    public UUID spawnStand(
        Position at, Map<String, Object> properties, List<Optional<NeutralItem>> worn) {
      throw new UnsupportedOperationException();
    }

    @Override
    public UUID spawnFrame(
        Position at, Map<String, Object> properties, Optional<NeutralItem> item) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void saveWorld(String dimension) {
      saves++;
    }
  }

  @SuppressWarnings("unused")
  private static PlayerId unused() {
    return new PlayerId(UUID.randomUUID());
  }
}
