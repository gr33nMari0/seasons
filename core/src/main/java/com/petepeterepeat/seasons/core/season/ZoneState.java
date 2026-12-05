// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.season;

import com.petepeterepeat.seasons.core.port.PlayerId;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What this season's zones remember, kept in {@code season.json}: the zones unlocked or locked
 * again one at a time, by command or by their own condition, the milestones unlock conditions wait
 * for, and the unlock countdowns an admin started.
 *
 * @param unlocked zones switched one at a time, by id: true once unlocked, false once locked again,
 *     whatever their condition says, until Homecoming clears them all
 * @param dragonKilled whether anyone has killed the ender dragon this season
 * @param reachedEnd players who have arrived in the End this season
 * @param dragonKilledAt when the dragon was first killed this season, if Seasons saw it; a season
 *     recorded before 1.7.0 knows only that it was
 * @param countdowns unlock countdowns running, by target: a zone, a group, or {@code homecoming}
 */
public record ZoneState(
    Map<String, Boolean> unlocked,
    boolean dragonKilled,
    Set<PlayerId> reachedEnd,
    Optional<Instant> dragonKilledAt,
    Map<String, Countdown> countdowns) {
  /** A season whose zones are as their files say. */
  public static final ZoneState NONE =
      new ZoneState(Map.of(), false, Set.of(), Optional.empty(), Map.of());

  public ZoneState {
    unlocked = Map.copyOf(unlocked);
    reachedEnd = Set.copyOf(reachedEnd);
    countdowns = Map.copyOf(countdowns);
  }

  /**
   * An unlock an admin started with {@code --countdown}: it happens at {@code at}.
   *
   * @param from when it started, for the bar's fill
   */
  public record Countdown(Instant from, Instant at) {}

  /** One zone unlocked, or locked again. */
  public ZoneState with(String zone, boolean open) {
    Map<String, Boolean> next = new HashMap<>(unlocked);
    next.put(zone, open);
    return new ZoneState(next, dragonKilled, reachedEnd, dragonKilledAt, countdowns);
  }

  /** No zone switched on its own, as at Homecoming, keeping the milestones. */
  public ZoneState withoutSwitches() {
    return new ZoneState(Map.of(), dragonKilled, reachedEnd, dragonKilledAt, Map.of());
  }

  /** The dragon killed, now. */
  public ZoneState withDragonKilled(Instant at) {
    return new ZoneState(unlocked, true, reachedEnd, Optional.of(at), countdowns);
  }

  public ZoneState withReachedEnd(PlayerId player) {
    Set<PlayerId> next = new HashSet<>(reachedEnd);
    next.add(player);
    return new ZoneState(unlocked, dragonKilled, next, dragonKilledAt, countdowns);
  }

  /** A countdown started for a target, replacing any it had. */
  public ZoneState withCountdown(String target, Countdown countdown) {
    Map<String, Countdown> next = new HashMap<>(countdowns);
    next.put(target, countdown);
    return new ZoneState(unlocked, dragonKilled, reachedEnd, dragonKilledAt, next);
  }

  /** A target's countdown stopped, or done. */
  public ZoneState withoutCountdown(String target) {
    Map<String, Countdown> next = new HashMap<>(countdowns);
    next.remove(target);
    return new ZoneState(unlocked, dragonKilled, reachedEnd, dragonKilledAt, next);
  }
}
