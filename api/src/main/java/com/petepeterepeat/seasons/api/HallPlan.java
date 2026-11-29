// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;

/**
 * A season's Hall of Fame as a floor plan (since 1.5): each wing as a rectangle, and its cells as
 * tiles inside it, in blocks from the wing's own corner. Never where in the world the Hall is.
 */
public record HallPlan(int season, List<Wing> wings) {
  public HallPlan {
    wings = List.copyOf(wings);
  }

  /**
   * One gallery.
   *
   * @param width its size along x, in blocks
   * @param depth its size along z, in blocks
   * @param cells its cells that have bounds
   */
  public record Wing(String gallery, int width, int depth, List<Tile> cells) {
    public Wing {
      cells = List.copyOf(cells);
    }
  }

  /**
   * A cell's tile: {@code x} and {@code z} from the wing's corner, {@code width} and {@code depth}
   * in blocks.
   */
  public record Tile(
      String cell, int x, int z, int width, int depth, Optional<PlayerName> owner) {}
}
