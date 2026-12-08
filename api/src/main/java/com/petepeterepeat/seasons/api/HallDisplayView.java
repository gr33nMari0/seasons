// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;

/**
 * The Hall's displays and display areas (since 1.12), placed as {@link HallMap} places galleries:
 * relative to the hub's centre, never where in the world.
 *
 * @param areas the display areas
 * @param displays every display: podiums, leaderboards, counters, races, firsts boards, clocks
 */
public record HallDisplayView(List<Area> areas, List<Display> displays) {
  public HallDisplayView {
    areas = List.copyOf(areas);
    displays = List.copyOf(displays);
  }

  /** Nothing, as before 1.12. */
  public static final HallDisplayView NONE = new HallDisplayView(List.of(), List.of());

  /**
   * A display area.
   *
   * @param id its id
   * @param area where it lies, if the Hall has a hub or spawn to place it by
   */
  public record Area(String id, Optional<HallPlan.Area> area) {}

  /**
   * One display.
   *
   * @param id its id
   * @param kind {@code podium}, {@code leaderboard}, {@code counter}, {@code race}, {@code firsts}
   *     or {@code clock}
   * @param measure what it measures, as written ({@code play-time}, {@code mined:diamond_ore}), for
   *     a podium, leaderboard, counter or race
   * @param span {@code this}, {@code all} or a season's number
   * @param box what holds it: {@code hub}, a gallery's or museum's id, or a display area's id
   * @param at its block, as a one-block area, if the Hall has a hub or spawn to place it by
   * @param visit the command that takes a player to it, such as {@code /hof} or {@code /hof 3}
   */
  public record Display(
      String id,
      String kind,
      Optional<String> measure,
      String span,
      String box,
      Optional<HallPlan.Area> at,
      String visit) {}
}
