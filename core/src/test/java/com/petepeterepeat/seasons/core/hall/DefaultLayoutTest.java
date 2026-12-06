// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.port.Position;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The {@code auto} default layout (1.8.2): where each anchor goes, at any size and doorway. */
class DefaultLayoutTest {
  private static final String WORLD = "minecraft:overworld";

  /** TheRanch's cells: 7 across, 6 high, 7 deep inside. */
  private static final Bounds RANCH = new Bounds(WORLD, 0, 64, 0, 6, 69, 6);

  private static Position at(int x, int y, int z) {
    return Position.of(WORLD, x, y, z);
  }

  private static DefaultLayout.Plan plan(
      Bounds bounds, PlaqueFit.Facing door, List<Anchor> existing, boolean neverOwned) {
    boolean clear =
        neverOwned && existing.stream().noneMatch(a -> DefaultLayout.TYPES.contains(a.type()));
    DefaultLayout.Outcome outcome =
        DefaultLayout.plan(bounds, door, existing, neverOwned, clear, p -> true);
    assertThat(outcome).isInstanceOf(DefaultLayout.Outcome.Planned.class);
    return ((DefaultLayout.Outcome.Planned) outcome).plan();
  }

  private static Map<AnchorType, Anchor> byType(DefaultLayout.Plan plan) {
    return plan.anchors().stream().collect(Collectors.toMap(Anchor::type, a -> a));
  }

  private static void block(Anchor anchor, int x, int y, int z) {
    assertThat(List.of(anchor.at().blockX(), anchor.at().blockY(), anchor.at().blockZ()))
        .as(anchor.type().id())
        .containsExactly(x, y, z);
  }

  @Test
  void aNewCellGetsEveryAnchorButTheGateWithTheFigureInTheMiddleFacingTheDoorway() {
    DefaultLayout.Plan plan = plan(RANCH, PlaqueFit.Facing.SOUTH, List.of(), true);

    assertThat(plan.clear()).isTrue();
    assertThat(plan.missed()).isEmpty();
    Map<AnchorType, Anchor> anchors = byType(plan);
    assertThat(anchors.keySet())
        .containsExactlyInAnyOrder(
            AnchorType.FIGURE,
            AnchorType.PLAQUE,
            AnchorType.ARCHIVE,
            AnchorType.TROPHY,
            AnchorType.ENTRY);
    // The doorway is on the south (z 6): the figure two-thirds back on the centre line, facing it.
    block(anchors.get(AnchorType.FIGURE), 3, 64, 2);
    assertThat(anchors.get(AnchorType.FIGURE).at().yaw()).isEqualTo(PlaqueFit.Facing.SOUTH.yaw());
    // The plaque at the back on the same line, above the figure's head, read from the doorway.
    block(anchors.get(AnchorType.PLAQUE), 3, 66, 0);
    assertThat(anchors.get(AnchorType.PLAQUE).facing()).contains(PlaqueFit.Facing.SOUTH);
    // The archive and the trophy either side of the figure, mirrored.
    block(anchors.get(AnchorType.ARCHIVE), 1, 64, 2);
    block(anchors.get(AnchorType.TROPHY), 5, 65, 2);
    assertThat(plan.blocks())
        .containsEntry(at(1, 64, 2), DefaultLayout.ARCHIVE_BLOCK)
        .containsEntry(at(5, 64, 2), DefaultLayout.PEDESTAL_BLOCK)
        .hasSize(2);
    // The entry just inside the doorway, facing in.
    block(anchors.get(AnchorType.ENTRY), 3, 64, 6);
    assertThat(anchors.get(AnchorType.ENTRY).at().yaw()).isEqualTo(PlaqueFit.Facing.NORTH.yaw());
  }

  @Test
  void eachDoorwaySideTurnsTheLayoutWithIt() {
    for (PlaqueFit.Facing door : PlaqueFit.Facing.SIDES) {
      Map<AnchorType, Anchor> anchors = byType(plan(RANCH, door, List.of(), true));
      Anchor figure = anchors.get(AnchorType.FIGURE);
      Anchor entry = anchors.get(AnchorType.ENTRY);
      // The figure stands on the centre line, the entry in the doorway row on the same line.
      assertThat(figure.at().yaw()).as(door.id()).isEqualTo(door.yaw());
      boolean alongZ = door == PlaqueFit.Facing.NORTH || door == PlaqueFit.Facing.SOUTH;
      if (alongZ) {
        assertThat(figure.at().blockX()).as(door.id()).isEqualTo(3);
        assertThat(entry.at().blockX()).as(door.id()).isEqualTo(3);
        assertThat(entry.at().blockZ())
            .as(door.id())
            .isEqualTo(door == PlaqueFit.Facing.NORTH ? 0 : 6);
      } else {
        assertThat(figure.at().blockZ()).as(door.id()).isEqualTo(3);
        assertThat(entry.at().blockZ()).as(door.id()).isEqualTo(3);
        assertThat(entry.at().blockX())
            .as(door.id())
            .isEqualTo(door == PlaqueFit.Facing.WEST ? 0 : 6);
      }
      // Nothing stands between the entry and the figure.
      assertThat(anchors.values())
          .filteredOn(a -> a.type() != AnchorType.FIGURE && a.type() != AnchorType.ENTRY)
          .noneMatch(a ->
              alongZ
                  ? a.at().blockX() == 3
                      && a.at().blockY() == 64
                      && between(a.at().blockZ(), entry.at().blockZ(), figure.at().blockZ())
                  : a.at().blockZ() == 3
                      && a.at().blockY() == 64
                      && between(a.at().blockX(), entry.at().blockX(), figure.at().blockX()));
    }
  }

  private static boolean between(int value, int a, int b) {
    return value >= Math.min(a, b) && value <= Math.max(a, b);
  }

  @Test
  void aNarrowCellPutsTheArchiveAndTrophyBesideTheFigure() {
    Bounds narrow = new Bounds(WORLD, 0, 64, 0, 2, 66, 4);
    Map<AnchorType, Anchor> anchors = byType(plan(narrow, PlaqueFit.Facing.SOUTH, List.of(), true));
    block(anchors.get(AnchorType.FIGURE), 1, 64, 1);
    block(anchors.get(AnchorType.ARCHIVE), 0, 64, 1);
    block(anchors.get(AnchorType.TROPHY), 2, 65, 1);
  }

  @Test
  void aCellTooSmallIsRefusedWithItsSize() {
    DefaultLayout.Outcome outcome =
        DefaultLayout.plan(
            new Bounds(WORLD, 0, 64, 0, 1, 69, 6),
            PlaqueFit.Facing.SOUTH,
            List.of(),
            true,
            true,
            p -> true);
    assertThat(outcome).isEqualTo(new DefaultLayout.Outcome.TooSmall(2, 7, 6));
  }

  @Test
  void aCellWithAnchorsKeepsThemAndItsBlocksAndGainsOnlyWhatItLacks() {
    Anchor figure = Anchor.of(AnchorType.FIGURE, at(1, 64, 1));
    DefaultLayout.Plan plan = plan(RANCH, PlaqueFit.Facing.SOUTH, List.of(figure), true);

    assertThat(plan.clear()).isFalse();
    assertThat(byType(plan)).doesNotContainKey(AnchorType.FIGURE);
    assertThat(byType(plan).keySet())
        .containsExactlyInAnyOrder(
            AnchorType.PLAQUE, AnchorType.ARCHIVE, AnchorType.TROPHY, AnchorType.ENTRY);
    // Blocks only into air, in a cell nobody has owned: the barrel and the pedestal.
    assertThat(plan.blocks()).hasSize(2);
  }

  @Test
  void anOwnedCellGetsNoBlocksSoAnArchiveWithNoBlockToGoOnIsMissed() {
    Anchor figure = Anchor.of(AnchorType.FIGURE, at(3, 64, 2));
    DefaultLayout.Plan plan = plan(RANCH, PlaqueFit.Facing.SOUTH, List.of(figure), false);

    assertThat(plan.blocks()).isEmpty();
    assertThat(plan.missed()).containsExactly(AnchorType.ARCHIVE);
    // The trophy floats where it would have stood on its pedestal.
    block(byType(plan).get(AnchorType.TROPHY), 5, 65, 2);
  }

  @Test
  void anOwnedCellsArchiveGoesOnABlockAlreadyThere() {
    Anchor figure = Anchor.of(AnchorType.FIGURE, at(3, 64, 2));
    Predicate<Position> passable = p -> !(p.blockX() == 1 && p.blockY() == 64 && p.blockZ() == 2);
    DefaultLayout.Outcome outcome =
        DefaultLayout.plan(RANCH, PlaqueFit.Facing.SOUTH, List.of(figure), false, false, passable);
    DefaultLayout.Plan plan = ((DefaultLayout.Outcome.Planned) outcome).plan();

    assertThat(plan.missed()).isEmpty();
    block(byType(plan).get(AnchorType.ARCHIVE), 1, 64, 2);
    assertThat(plan.blocks()).isEmpty();
  }

  @Test
  void theDoorwayIsTheGatesSideOrTheOpenSideOrTowardsTheGalleryEntry() {
    Bounds gate = new Bounds(WORLD, 2, 64, 7, 4, 65, 7);
    assertThat(DefaultLayout.door(RANCH, Optional.of(gate), Optional.empty(), p -> false))
        .isEqualTo(PlaqueFit.Facing.SOUTH);

    // Walled all round but for a two-high opening on the east.
    Predicate<Position> walls =
        p -> RANCH.contains(p) || (p.blockX() == 7 && p.blockZ() == 3 && p.blockY() <= 65);
    assertThat(DefaultLayout.door(RANCH, Optional.empty(), Optional.empty(), walls))
        .isEqualTo(PlaqueFit.Facing.EAST);

    // No opening at all: towards the gallery's entry.
    assertThat(
            DefaultLayout.door(
                RANCH, Optional.empty(), Optional.of(at(3, 64, -20)), RANCH::contains))
        .isEqualTo(PlaqueFit.Facing.NORTH);
  }
}
