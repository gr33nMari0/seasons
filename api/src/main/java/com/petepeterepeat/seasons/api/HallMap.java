// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The whole Hall seen from above (since 1.8): the hub, and every gallery of every season and every
 * museum where it lies relative to the hub's centre, with its cells. Never where in the world the
 * Hall is.
 *
 * @param hub the hub, if the Hall has one
 * @param galleries every gallery that can be drawn, oldest season first, museums last
 */
public record HallMap(Optional<HallPlan.Area> hub, List<Gallery> galleries) {
  public HallMap {
    galleries = List.copyOf(galleries);
  }

  /**
   * One gallery.
   *
   * @param kind {@code season}, {@code legacy} or {@code museum}
   * @param season its season, but for a museum
   * @param wing its plan: size, cells and, with a hub or spawn, where it lies
   */
  public record Gallery(String kind, OptionalInt season, HallPlan.Wing wing) {}
}
