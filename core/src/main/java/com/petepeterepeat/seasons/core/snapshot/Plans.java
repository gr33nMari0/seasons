// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.petepeterepeat.seasons.api.HallMap;
import com.petepeterepeat.seasons.api.HallPlan;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.core.hall.Bounds;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.HallLayout;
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
    return of(season, galleries, names, HallLayout.NONE);
  }

  /**
   * A season's plan, each wing placed relative to the hub's centre (or the Hall spawn without a
   * hub) when the Hall has either, in the hub's dimension (since 1.8).
   */
  static HallPlan of(
      int season, List<Gallery> galleries, Function<PlayerId, PlayerName> names, HallLayout hall) {
    Optional<int[]> origin = origin(hall);
    List<HallPlan.Wing> wings = new ArrayList<>();
    for (Gallery gallery : galleries) {
      wing(gallery, season, names, origin, hall.dimension()).ifPresent(wings::add);
    }
    return new HallPlan(season, wings, hub(hall, origin));
  }

  /** Every gallery and museum, oldest season first and museums last, relative to the hub. */
  static HallMap map(
      List<Gallery> galleries, Function<PlayerId, PlayerName> names, HallLayout hall) {
    Optional<int[]> origin = origin(hall);
    List<HallMap.Gallery> out = new ArrayList<>();
    List<Gallery> sorted =
        galleries.stream()
            .sorted(
                java.util.Comparator.<Gallery>comparingInt(
                        g -> g.kind() == Gallery.Kind.MUSEUM ? 1 : 0)
                    .thenComparingInt(Gallery::season)
                    .thenComparing(Gallery::id))
            .toList();
    for (Gallery gallery : sorted) {
      boolean museum = gallery.kind() == Gallery.Kind.MUSEUM;
      wing(gallery, gallery.season(), names, origin, hall.dimension())
          .ifPresent(w ->
              out.add(
                  new HallMap.Gallery(
                      gallery.kind().name().toLowerCase(java.util.Locale.ROOT),
                      museum
                          ? java.util.OptionalInt.empty()
                          : java.util.OptionalInt.of(gallery.season()),
                      w)));
    }
    return new HallMap(hub(hall, origin), out);
  }

  /** A box relative to the hub's centre (or the Hall spawn), if the Hall has either (M15). */
  static Optional<HallPlan.Area> place(HallLayout hall, Bounds box) {
    return origin(hall).map(o -> area(box, o));
  }

  /** The hub's centre, or the Hall spawn's block, as whole x and z. */
  private static Optional<int[]> origin(HallLayout hall) {
    if (hall.hub().isPresent()) {
      Bounds b = hall.hub().get();
      return Optional.of(
          new int[] {
            Math.floorDiv(b.minX() + b.maxX() + 1, 2), Math.floorDiv(b.minZ() + b.maxZ() + 1, 2)
          });
    }
    return hall.spawn().map(p -> new int[] {p.blockX(), p.blockZ()});
  }

  private static Optional<HallPlan.Area> hub(HallLayout hall, Optional<int[]> origin) {
    if (hall.hub().isEmpty() || origin.isEmpty()) {
      return Optional.empty();
    }
    Bounds b = hall.hub().get();
    return Optional.of(area(b, origin.get()));
  }

  private static HallPlan.Area area(Bounds b, int[] origin) {
    return new HallPlan.Area(b.minX() - origin[0], b.minZ() - origin[1], width(b), depth(b));
  }

  private static Optional<HallPlan.Wing> wing(
      Gallery gallery,
      int season,
      Function<PlayerId, PlayerName> names,
      Optional<int[]> origin,
      String hubDimension) {
    {
      List<Bounds> cells = gallery.cells().stream().flatMap(c -> c.bounds().stream()).toList();
      Optional<Bounds> outline = gallery.bounds().or(() -> around(cells));
      if (outline.isEmpty()) {
        return Optional.empty();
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
      // Placed only beside a hub in its own dimension: a museum elsewhere is drawn on its own.
      Optional<HallPlan.Area> placed =
          origin.filter(o -> wing.dimension().equals(hubDimension)).map(o -> area(wing, o));
      return Optional.of(new HallPlan.Wing(gallery.id(), width(wing), depth(wing), tiles, placed));
    }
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
