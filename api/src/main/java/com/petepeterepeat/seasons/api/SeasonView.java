// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The season now.
 *
 * @param season its number
 * @param phase {@code active}, {@code countdown}, {@code archiving} or {@code intermission}
 * @param stage while active or counting down, {@code frontier} (the old world locked) or {@code
 *     open} (after Homecoming)
 * @param plannedEnd when the season is planned to end, if set
 * @param countdownEndsAt when the end countdown running now finishes
 * @param launchedAt when the season launched, if Seasons launched it
 * @param homecomingAt when Homecoming came, if it has
 * @param zones the zones in force now, by name, never with their bounds
 * @param plannedHomecoming when Homecoming comes by itself, if its condition is a date or a time
 *     after launch and it hasn't come yet (since 1.3); since 1.8 also a wait after a dragon slain
 * @param upcoming what is coming this season, soonest first, as the game says it (since 1.8)
 * @param decorating on a server whose late players wait for final decorating, which part of the
 *     season it is (since 1.8.4)
 */
public record SeasonView(
    int season,
    String phase,
    Optional<String> stage,
    Optional<Instant> plannedEnd,
    Optional<Instant> countdownEndsAt,
    Optional<Instant> launchedAt,
    Optional<Instant> homecomingAt,
    List<ZoneView> zones,
    Optional<Instant> plannedHomecoming,
    List<UpcomingView> upcoming,
    Optional<DecoratingView> decorating) {
  public SeasonView {
    zones = List.copyOf(zones);
    upcoming = List.copyOf(upcoming);
  }

  /** A season view as Seasons API 1.8 made it. */
  public SeasonView(
      int season,
      String phase,
      Optional<String> stage,
      Optional<Instant> plannedEnd,
      Optional<Instant> countdownEndsAt,
      Optional<Instant> launchedAt,
      Optional<Instant> homecomingAt,
      List<ZoneView> zones,
      Optional<Instant> plannedHomecoming,
      List<UpcomingView> upcoming) {
    this(
        season,
        phase,
        stage,
        plannedEnd,
        countdownEndsAt,
        launchedAt,
        homecomingAt,
        zones,
        plannedHomecoming,
        upcoming,
        Optional.empty());
  }

  /**
   * Free play and final decorating (since 1.8.4).
   *
   * @param stage {@code free-play} (the Open stage, cells dealt, late players waiting) or {@code
   *     final} (final decorating has started)
   * @param finalAt when final decorating starts, once an end is planned, or when it started
   */
  public record DecoratingView(String stage, Optional<Instant> finalAt) {}

  /** A season view as Seasons API 1.3 made it, with nothing coming. */
  public SeasonView(
      int season,
      String phase,
      Optional<String> stage,
      Optional<Instant> plannedEnd,
      Optional<Instant> countdownEndsAt,
      Optional<Instant> launchedAt,
      Optional<Instant> homecomingAt,
      List<ZoneView> zones,
      Optional<Instant> plannedHomecoming) {
    this(
        season,
        phase,
        stage,
        plannedEnd,
        countdownEndsAt,
        launchedAt,
        homecomingAt,
        zones,
        plannedHomecoming,
        List.of());
  }

  /** A season view as Seasons API 1.2 made it, with no planned Homecoming. */
  public SeasonView(
      int season,
      String phase,
      Optional<String> stage,
      Optional<Instant> plannedEnd,
      Optional<Instant> countdownEndsAt,
      Optional<Instant> launchedAt,
      Optional<Instant> homecomingAt,
      List<ZoneView> zones) {
    this(
        season,
        phase,
        stage,
        plannedEnd,
        countdownEndsAt,
        launchedAt,
        homecomingAt,
        zones,
        Optional.empty(),
        List.of());
  }

  /**
   * A zone in force.
   *
   * @param name as players read it, such as {@code old world}
   * @param mode what it stops now: {@code block}, {@code no-build}, {@code announce} or {@code off}
   * @param dimension its dimension, such as {@code minecraft:the_end} (since 1.8)
   * @param group its group, if it is in one (since 1.8)
   * @param afterUnlock what it becomes once unlocked: {@code off} or {@code no-build} (since 1.8)
   * @param opens when it unlocks, while it is locked (since 1.8)
   */
  public record ZoneView(
      String name,
      String mode,
      Optional<String> dimension,
      Optional<String> group,
      Optional<String> afterUnlock,
      Optional<UpcomingView> opens) {
    /** A zone as Seasons API 1.2 made it. */
    public ZoneView(String name, String mode) {
      this(name, mode, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }
  }
}
