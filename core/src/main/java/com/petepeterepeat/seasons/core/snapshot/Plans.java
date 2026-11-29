// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.petepeterepeat.seasons.api.HallPlan;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.core.hall.Bounds;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.port.PlayerId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The Hall's floor plan for Seasons API (M10 plan, R8): each gallery as a rectangle seen from
 * above, and its cells as tiles in blocks from the gallery's own corner, so the plan never tells
 * where in the world the Hall is. A gallery without bounds is drawn around its cells.
 */
final class Plans {
  private Plans() {}

  static HallPlan of(int season, List<Gallery> galleries, Function<PlayerId, PlayerName> names) {
    List<HallPlan.Wing> wings = new ArrayList<>();
    for (Gallery gallery : galleries) {
      List<Bounds> cells = gallery.cells().stream().flatMap(c -> c.bounds().stream()).toList();
      Optional<Bounds> outline = gallery.bounds().or(() -> around(cells));
      if (outline.isEmpty()) {
        continue;
      }
      Bounds wing = outline.get();
      List<HallPlan.Tile> tiles = new ArrayList<>();
      for (Cell cell : gallery.cells()) {
        if (cell.bounds().isEmpty()) {
          continue;
        }
        Bounds b = cell.bounds().get();
        int x = Math.max(0, b.minX() - wing.minX());
        int z = Math.max(0, b.minZ() - wing.minZ());
        int width = Math.min(b.maxX() - b.minX() + 1, width(wing) - x);
        int depth = Math.min(b.maxZ() - b.minZ() + 1, depth(wing) - z);
        if (width <= 0 || depth <= 0) {
          continue;
        }
        tiles.add(new HallPlan.Tile(cell.id(), x, z, width, depth, cell.owner(season).map(names)));
      }
      wings.add(new HallPlan.Wing(gallery.id(), width(wing), depth(wing), tiles));
    }
    return new HallPlan(season, wings);
  }

  private static int width(Bounds b) {
    return b.maxX() - b.minX() + 1;
  }

  private static int depth(Bounds b) {
    return b.maxZ() - b.minZ() + 1;
  }

  /** The smallest box around some cells, if there are any. */
  private static Optional<Bounds> around(List<Bounds> cells) {
    if (cells.isEmpty()) {
      return Optional.empty();
    }
    Bounds first = cells.getFirst();
    int minX = first.minX();
    int minY = first.minY();
    int minZ = first.minZ();
    int maxX = first.maxX();
    int maxY = first.maxY();
    int maxZ = first.maxZ();
    for (Bounds b : cells) {
      minX = Math.min(minX, b.minX());
      minY = Math.min(minY, b.minY());
      minZ = Math.min(minZ, b.minZ());
      maxX = Math.max(maxX, b.maxX());
      maxY = Math.max(maxY, b.maxY());
      maxZ = Math.max(maxZ, b.maxZ());
    }
    return Optional.of(new Bounds(first.dimension(), minX, minY, minZ, maxX, maxY, maxZ));
  }
}
