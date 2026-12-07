// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.season.ZoneState;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What is coming this season, worked out from the state, the season file and config.yml, as the
 * game and the dashboard both say it (1.8.0): the season's end, Homecoming, each locked zone and
 * the decorating window, each with when, in one of a few ways. Pure.
 */
public final class Upcoming {
  private Upcoming() {}

  /** What a moment is about. */
  public enum Kind {
    END,
    HOMECOMING,
    ZONE,
    DECORATING,
    /** Final decorating (1.8.4), with {@code decorating.finalStarts: before-end}. */
    FINAL
  }

  /** How a moment comes. */
  public enum When {
    /** At a known time: a date, a time after launch, a wait after the dragon, the planned end. */
    AT,
    /** At the end of a countdown running now, an admin's or the season's end countdown. */
    COUNTDOWN,
    /** When the dragon falls, or {@code after} it. */
    DRAGON,
    /** Once {@code players} players have reached the End. */
    PLAYERS_IN_END,
    /** When an admin says. */
    MANUAL,
    /** At Homecoming. */
    HOMECOMING,
    /** {@code after} before the planned end, once one is planned. */
    BEFORE_END,
    /** Now: the decorating window is open. */
    OPEN,
    /** Nothing is planned: the season has no planned end. */
    NONE
  }

  /**
   * One moment coming.
   *
   * @param target the zone or group id, {@code homecoming}, {@code end}, {@code decorating} or
   *     {@code final}
   * @param name as players read it: a zone's name, else empty
   * @param at when, for {@link When#AT} and {@link When#COUNTDOWN}
   * @param from when the wait began, for a bar's fill, if it has a beginning
   * @param after the wait after the dragon, or before the end
   * @param players how many must reach the End, for {@link When#PLAYERS_IN_END}
   * @param dimension a zone's dimension
   * @param mode what a zone stops now, or empty
   * @param afterUnlock what a zone becomes once it unlocks, or empty
   * @param group a zone's group, if it is in one
   */
  public record Moment(
      Kind kind,
      String target,
      String name,
      When when,
      Optional<Instant> at,
      Optional<Instant> from,
      Optional<Duration> after,
      int players,
      Optional<String> dimension,
      Optional<ZoneMode> mode,
      Optional<ZoneMode> afterUnlock,
      Optional<String> group) {
    static Moment of(Kind kind, String target, How how) {
      return new Moment(
          kind,
          target,
          "",
          how.when(),
          how.at(),
          how.from(),
          how.after(),
          how.players(),
          Optional.empty(),
          Optional.empty(),
          Optional.empty(),
          Optional.empty());
    }

    /** Whether it has a time to count down to. */
    public boolean timed() {
      return at.isPresent() && (when == When.AT || when == When.COUNTDOWN);
    }
  }

  /** How and when, before it is given a kind. */
  record How(
      When when,
      Optional<Instant> at,
      Optional<Instant> from,
      Optional<Duration> after,
      int players) {
    static How of(When when) {
      return new How(when, Optional.empty(), Optional.empty(), Optional.empty(), 0);
    }

    static How at(When when, Optional<Instant> from, Instant at) {
      return new How(when, Optional.of(at), from, Optional.empty(), 0);
    }
  }

  /**
   * Everything coming while a season is played: none between seasons.
   *
   * @param zones the zones in force now
   * @param facts what has happened, for the conditions
   */
  public static List<Moment> of(
      SeasonState state,
      Optional<SeasonFile> file,
      SeasonsConfig config,
      List<ZoneMap.Live> zones,
      UnlockCondition.Facts facts) {
    Phase phase = state.phase();
    if (!(phase instanceof Phase.Active) && !(phase instanceof Phase.Countdown)) {
      return List.of();
    }
    boolean frontier =
        switch (phase) {
          case Phase.Active active -> active.stage() == Stage.FRONTIER;
          case Phase.Countdown countdown -> countdown.stageBefore() == Stage.FRONTIER;
          default -> false;
        };
    ZoneState zoneState = state.zones();
    List<Moment> out = new ArrayList<>();

    // The season's end.
    if (phase instanceof Phase.Countdown countdown) {
      out.add(
          Moment.of(
              Kind.END,
              "end",
              How.at(When.COUNTDOWN, Optional.of(countdown.startedAt()), countdown.endsAt())));
    } else {
      out.add(
          Moment.of(
              Kind.END,
              "end",
              state
                  .plannedEnd()
                  .map(end -> How.at(When.AT, Optional.empty(), end.toInstant()))
                  .orElse(How.of(When.NONE))));
    }

    // Homecoming, while it is still to come.
    if (frontier) {
      ZoneState.Countdown countdown = zoneState.countdowns().get(Zone.HOMECOMING);
      How how =
          countdown != null
              ? How.at(When.COUNTDOWN, Optional.of(countdown.from()), countdown.at())
              : describe(
                  file.map(SeasonFile::homecoming).orElse(new UnlockCondition.Manual()), facts);
      out.add(Moment.of(Kind.HOMECOMING, Zone.HOMECOMING, how));
    }

    // Each locked zone, or group, once.
    Set<String> seen = new HashSet<>();
    for (ZoneMap.Live live : zones) {
      Zone zone = live.zone();
      if (!live.locked() || !seen.add(zone.region())) {
        continue;
      }
      ZoneState.Countdown countdown = zoneState.countdowns().get(zone.region());
      if (countdown == null) {
        countdown = zoneState.countdowns().get(zone.id());
      }
      How how;
      if (countdown != null) {
        how = How.at(When.COUNTDOWN, Optional.of(countdown.from()), countdown.at());
      } else if (!frontier || zoneState.unlocked().containsKey(zone.id())) {
        // Locked again on its own: only a command opens it.
        how = How.of(When.MANUAL);
      } else {
        how = describe(zone.lockedUntil(), facts);
      }
      out.add(
          new Moment(
              Kind.ZONE,
              zone.region(),
              zone.displayName(),
              how.when(),
              how.at(),
              how.from(),
              how.after(),
              how.players(),
              Optional.of(zone.dimension()),
              Optional.of(live.now()),
              Optional.of(zone.afterUnlock()),
              zone.group()));
    }

    // The decorating window.
    SeasonsConfig.Decorating decorating = config.decorating();
    How window;
    if (state.decorating().open()) {
      window = How.of(When.OPEN);
    } else if (state.decorating().openedAt().isPresent()) {
      window = How.of(When.MANUAL);
    } else {
      window =
          switch (decorating.opens()) {
            case HOMECOMING -> frontier ? How.of(When.HOMECOMING) : How.of(When.MANUAL);
            case MANUAL -> How.of(When.MANUAL);
            case BEFORE_END ->
                state
                    .plannedEnd()
                    .map(ZonedDateTime::toInstant)
                    .map(end ->
                        How.at(When.AT, Optional.empty(), end.minus(decorating.opensBefore())))
                    .orElse(
                        new How(
                            When.BEFORE_END,
                            Optional.empty(),
                            Optional.empty(),
                            Optional.of(decorating.opensBefore()),
                            0));
          };
    }
    out.add(Moment.of(Kind.DECORATING, "decorating", window));

    // Final decorating (1.8.4), until it starts, before the end countdown.
    if (decorating.finalStarts() == SeasonsConfig.FinalStarts.BEFORE_END
        && phase instanceof Phase.Active
        && !state.decorating().finalStarted()) {
      How last =
          state
              .plannedEnd()
              .map(ZonedDateTime::toInstant)
              .map(end -> How.at(When.AT, Optional.empty(), end.minus(decorating.finalBefore())))
              .orElse(
                  new How(
                      When.BEFORE_END,
                      Optional.empty(),
                      Optional.empty(),
                      Optional.of(decorating.finalBefore()),
                      0));
      out.add(Moment.of(Kind.FINAL, "final", last));
    }
    return out;
  }

  /** The soonest timed moments first, then the rest in the order they were found. */
  public static List<Moment> soonestFirst(List<Moment> moments) {
    List<Moment> timed =
        moments.stream()
            .filter(Moment::timed)
            .sorted(Comparator.comparing(m -> m.at().orElseThrow()))
            .toList();
    List<Moment> rest = moments.stream().filter(m -> !m.timed()).toList();
    List<Moment> out = new ArrayList<>(timed);
    out.addAll(rest);
    return out;
  }

  /** How a condition comes true, as best it can be said. */
  static How describe(UnlockCondition condition, UnlockCondition.Facts facts) {
    Optional<UnlockCondition.Due> due = condition.due(facts);
    if (due.isPresent()) {
      return How.at(When.AT, due.get().from(), due.get().at());
    }
    return switch (condition) {
      case UnlockCondition.Manual m -> How.of(When.MANUAL);
      case UnlockCondition.Homecoming h -> How.of(When.HOMECOMING);
      case UnlockCondition.DragonKilled d ->
          new How(When.DRAGON, Optional.empty(), Optional.empty(), Optional.of(d.after()), 0);
      case UnlockCondition.PlayersReachedEnd p ->
          new How(
              When.PLAYERS_IN_END,
              Optional.empty(),
              Optional.empty(),
              Optional.empty(),
              p.players());
      case UnlockCondition.Any any ->
          any.any().stream()
              .map(c -> describe(c, facts))
              .filter(h -> h.when() != When.MANUAL && h.when() != When.NONE)
              .findFirst()
              .orElse(How.of(When.MANUAL));
      case UnlockCondition.All all ->
          all.all().stream()
              .filter(c -> !c.met(facts))
              .map(c -> describe(c, facts))
              .findFirst()
              .orElse(How.of(When.MANUAL));
      // A date already past, or a time after a launch that hasn't happened.
      default -> How.of(When.NONE);
    };
  }
}
