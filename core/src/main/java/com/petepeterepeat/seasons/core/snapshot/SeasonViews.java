// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.UpcomingView;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.zone.UnlockCondition;
import com.petepeterepeat.seasons.core.zone.Upcoming;
import com.petepeterepeat.seasons.core.zone.ZoneMode;
import com.petepeterepeat.seasons.core.zone.Zones;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The season state as Seasons API shows it. */
public final class SeasonViews {
  private SeasonViews() {}

  public static SeasonView of(SeasonState state, List<Zones.InForce> zones) {
    return of(state, zones, Optional.empty());
  }

  /**
   * The season state as Seasons API shows it, with when Homecoming is planned.
   *
   * @param homecoming the season file's condition for Homecoming, if it has a file
   */
  public static SeasonView of(
      SeasonState state, List<Zones.InForce> zones, Optional<UnlockCondition> homecoming) {
    return of(state, zones, homecoming, List.of());
  }

  /**
   * The season state as Seasons API shows it, with what is coming (since 1.8): each locked zone
   * says when it opens, and a Homecoming waiting a while after the dragon is planned.
   */
  public static SeasonView of(
      SeasonState state,
      List<Zones.InForce> zones,
      Optional<UnlockCondition> homecoming,
      List<Upcoming.Moment> upcoming) {
    return of(state, zones, homecoming, upcoming, Optional.empty());
  }

  /**
   * {@link #of(SeasonState, List, Optional, List)}, with free play and final decorating (1.8.4)
   * when {@code decorating} says late players wait for final decorating.
   */
  public static SeasonView of(
      SeasonState state,
      List<Zones.InForce> zones,
      Optional<UnlockCondition> homecoming,
      List<Upcoming.Moment> upcoming,
      Optional<SeasonsConfig.Decorating> decorating) {
    Phase phase = state.phase();
    Map<String, Upcoming.Moment> opens = new HashMap<>();
    for (Upcoming.Moment m : upcoming) {
      if (m.kind() == Upcoming.Kind.ZONE) {
        opens.put(m.target(), m);
      }
    }
    Optional<Instant> planned =
        homecoming
            .flatMap(
                h -> ApiReference.plannedHomecoming(h, state.launchedAt(), state.homecomingAt()))
            .or(() ->
                upcoming.stream()
                    .filter(m -> m.kind() == Upcoming.Kind.HOMECOMING && m.timed())
                    .findFirst()
                    .flatMap(Upcoming.Moment::at));
    return new SeasonView(
        state.season(),
        phase(phase),
        stage(phase).map(SeasonViews::text),
        state.plannedEnd().map(ZonedDateTime::toInstant),
        phase instanceof Phase.Countdown c ? Optional.of(c.endsAt()) : Optional.empty(),
        state.launchedAt(),
        state.homecomingAt(),
        zones.stream()
            .map(z ->
                new SeasonView.ZoneView(
                    z.zone().displayName(),
                    mode(z.now()),
                    Optional.of(z.zone().dimension()),
                    z.zone().group(),
                    Optional.of(mode(z.zone().afterUnlock())),
                    Optional.ofNullable(opens.get(z.zone().region())).map(SeasonViews::view)))
            .toList(),
        planned,
        upcoming.stream().map(SeasonViews::view).toList(),
        decorating.flatMap(d -> decorating(state, d, upcoming)));
  }

  /** Free play or final decorating (1.8.4), on a server whose late players wait for it. */
  static Optional<SeasonView.DecoratingView> decorating(
      SeasonState state, SeasonsConfig.Decorating settings, List<Upcoming.Moment> upcoming) {
    if (settings.lateCells() != SeasonsConfig.LateCells.FINAL) {
      return Optional.empty();
    }
    if (state.decorating().finalStarted()
        && (state.phase() instanceof Phase.Active || state.phase() instanceof Phase.Countdown)) {
      return Optional.of(new SeasonView.DecoratingView("final", state.decorating().finalAt()));
    }
    if (state.phase() instanceof Phase.Active active && active.stage() == Stage.OPEN) {
      Optional<Instant> at =
          upcoming.stream()
              .filter(m -> m.kind() == Upcoming.Kind.FINAL && m.timed())
              .findFirst()
              .flatMap(Upcoming.Moment::at);
      return Optional.of(new SeasonView.DecoratingView("free-play", at));
    }
    return Optional.empty();
  }

  /** A moment coming, as Seasons API shows it. */
  static UpcomingView view(Upcoming.Moment m) {
    return new UpcomingView(
        m.kind().name().toLowerCase(Locale.ROOT),
        m.target(),
        m.name(),
        m.when().name().toLowerCase(Locale.ROOT).replace('_', '-'),
        m.at(),
        m.from(),
        m.after(),
        m.players());
  }

  /** The phase's name in the API. */
  public static String phase(Phase phase) {
    return switch (phase) {
      case Phase.Active a -> "active";
      case Phase.Countdown c -> "countdown";
      case Phase.Archiving a -> "archiving";
      case Phase.Intermission i -> "intermission";
    };
  }

  /** The stage, while the season is active or counting down to its end. */
  public static Optional<Stage> stage(Phase phase) {
    return switch (phase) {
      case Phase.Active a -> Optional.of(a.stage());
      case Phase.Countdown c -> Optional.of(c.stageBefore());
      default -> Optional.empty();
    };
  }

  static String text(Stage stage) {
    return stage.name().toLowerCase(Locale.ROOT);
  }

  static String mode(ZoneMode mode) {
    return mode.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }
}
