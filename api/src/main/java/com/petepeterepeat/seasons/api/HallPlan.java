// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;

/**
 * A season's Hall of Fame as a floor plan (since 1.5): each wing as a rectangle, and its cells as
 * tiles inside it, in blocks from the wing's own corner. Never where in the world the Hall is:
 * since 1.8, where each wing and the hub lie only relative to the hub's centre (or the Hall spawn,
 * without a hub).
 *
 * @param hub the hub, relative to its own centre, if the Hall has one (since 1.8)
 */
public record HallPlan(int season, List<Wing> wings, Optional<Area> hub) {
  public HallPlan {
    wings = List.copyOf(wings);
  }

  /** A plan as Seasons API 1.5 made it, with nothing relative to the hub. */
  public HallPlan(int season, List<Wing> wings) {
    this(season, wings, Optional.empty());
  }

  /**
   * One gallery.
   *
   * @param width its size along x, in blocks
   * @param depth its size along z, in blocks
   * @param cells its cells that have bounds
   * @param area where it lies relative to the hub's centre, if the Hall has a hub or spawn (since
   *     1.8)
   */
  public record Wing(String gallery, int width, int depth, List<Tile> cells, Optional<Area> area) {
    public Wing {
      cells = List.copyOf(cells);
    }

    /** A wing as Seasons API 1.5 made it, with nothing relative to the hub. */
    public Wing(String gallery, int width, int depth, List<Tile> cells) {
      this(gallery, width, depth, cells, Optional.empty());
    }
  }

  /**
   * A cell's tile: {@code x} and {@code z} from the wing's corner, {@code width} and {@code depth}
   * in blocks.
   */
  public record Tile(String cell, int x, int z, int width, int depth, Optional<PlayerName> owner) {}

  /**
   * A rectangle seen from above, relative to the hub's centre: its north-west corner, x growing
   * east and z south, and its size, in blocks (since 1.8).
   */
  public record Area(int x, int z, int width, int depth) {}
}
