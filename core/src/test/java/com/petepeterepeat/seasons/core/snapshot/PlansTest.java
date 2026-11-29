// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.api.HallPlan;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.core.hall.Bounds;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.port.PlayerId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlansTest {
  private static final String WORLD = "minecraft:overworld";
  private final PlayerId alex = new PlayerId(UUID.randomUUID());

  private PlayerName name(PlayerId id) {
    return new PlayerName(id.uuid(), "Alex");
  }

  @Test
  void cellsAreTilesFromTheGallerysCorner() {
    Gallery gallery =
        Gallery.create("season-2", 2, WORLD)
            .withBounds(new Bounds(WORLD, 1000, -61, 2000, 1018, -50, 2010));
    gallery =
        gallery.withCell(
            Cell.create("c1")
                .withBounds(new Bounds(WORLD, 1000, -61, 2002, 1004, -54, 2010))
                .withOwner(2, Optional.of(alex)));
    gallery =
        gallery.withCell(
            Cell.create("c2").withBounds(new Bounds(WORLD, 1006, -61, 2002, 1010, -54, 2010)));
    gallery = gallery.withCell(Cell.create("c3"));

    HallPlan plan = Plans.of(2, List.of(gallery), this::name);

    HallPlan.Wing wing = plan.wings().getFirst();
    assertThat(wing.width()).isEqualTo(19);
    assertThat(wing.depth()).isEqualTo(11);
    assertThat(wing.cells())
        .containsExactly(
            new HallPlan.Tile("c1", 0, 2, 5, 9, Optional.of(new PlayerName(alex.uuid(), "Alex"))),
            new HallPlan.Tile("c2", 6, 2, 5, 9, Optional.empty()));
  }

  @Test
  void aGalleryWithoutBoundsIsDrawnAroundItsCells() {
    Gallery gallery =
        Gallery.create("old", 1, WORLD)
            .withCell(Cell.create("a").withBounds(new Bounds(WORLD, -10, 0, -10, -6, 5, -6)))
            .withCell(Cell.create("b").withBounds(new Bounds(WORLD, -4, 0, -10, 0, 5, -6)));

    HallPlan.Wing wing = Plans.of(1, List.of(gallery), this::name).wings().getFirst();

    assertThat(wing.width()).isEqualTo(11);
    assertThat(wing.depth()).isEqualTo(5);
    assertThat(wing.cells()).extracting(HallPlan.Tile::x).containsExactly(0, 6);
  }

  @Test
  void aGalleryWithNothingToDrawIsLeftOut() {
    assertThat(Plans.of(1, List.of(Gallery.create("empty", 1, WORLD)), this::name).wings())
        .isEmpty();
  }
}
