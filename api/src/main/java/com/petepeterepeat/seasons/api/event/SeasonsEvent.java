// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api.event;

import com.petepeterepeat.seasons.api.PlayerName;
import java.time.Instant;
import java.util.Optional;

/**
 * Something that happened in the season, as {@link com.petepeterepeat.seasons.api.SeasonsApi}
 * delivers it. Never with coordinates.
 */
public sealed interface SeasonsEvent {
  /** When it happened. */
  Instant at();

  /** A player joined the server. */
  record PlayerJoined(Instant at, PlayerName player) implements SeasonsEvent {}

  /**
   * A season first.
   *
   * @param key what was reached, such as {@code nether}
   * @param label how it reads, such as {@code reached the Nether}
   */
  record SeasonFirst(Instant at, int season, String key, String label, PlayerName player)
      implements SeasonsEvent {}

  /**
   * The season's first dragon kill.
   *
   * @param slayer the slayer, if a player had a hand in it
   */
  record DragonSlain(Instant at, int season, Optional<PlayerName> slayer) implements SeasonsEvent {}

  /**
   * A player walked into an announce-mode zone.
   *
   * @param zone the zone's name as players read it
   */
  record ZoneEntered(Instant at, PlayerName player, String zone) implements SeasonsEvent {}

  /**
   * The season's phase or stage changed: a countdown began or was cancelled, the season ended, the
   * Intermission began, or the next season launched.
   *
   * @param phase as {@link com.petepeterepeat.seasons.api.SeasonView#phase()}
   * @param stage as {@link com.petepeterepeat.seasons.api.SeasonView#stage()}
   */
  record PhaseChanged(Instant at, int season, String phase, Optional<String> stage)
      implements SeasonsEvent {}

  /** Homecoming: the old world opened. */
  record HomecomingStarted(Instant at, int season) implements SeasonsEvent {}

  /** A player was archived into a season. */
  record PlayerArchived(Instant at, int season, PlayerName player) implements SeasonsEvent {}

  /**
   * A zone, or a group of them, unlocked on its own before Homecoming: by command, a countdown or
   * its condition (since 1.8).
   *
   * @param zone its name as players read it
   */
  record ZoneUnlocked(Instant at, int season, String zone) implements SeasonsEvent {}

  /**
   * A countdown to an unlock began (since 1.8).
   *
   * @param target {@code homecoming}, or the zone's name as players read it
   * @param endsAt when it runs out
   */
  record CountdownStarted(Instant at, int season, String target, Instant endsAt)
      implements SeasonsEvent {}

  /** The decorating window opened: cells are handed out (since 1.8). */
  record DecoratingOpened(Instant at, int season) implements SeasonsEvent {}

  /** The season's dragon egg became its slayer's, in hand or in their vault (since 1.8). */
  record EggHeld(Instant at, int season, PlayerName player) implements SeasonsEvent {}

  /**
   * A season ended (since 1.12): its Intermission began and its awards were worked out. New events
   * are added in minor versions, so a {@code switch} over events needs a {@code default} branch.
   *
   * @param awards each award given, with its winners; ties share one
   */
  record SeasonEnded(Instant at, int season, java.util.List<Award> awards) implements SeasonsEvent {
    public SeasonEnded {
      awards = java.util.List.copyOf(awards);
    }
  }

  /**
   * One award at a season's end (since 1.12).
   *
   * @param id its id in config.yml, such as {@code most-dedicated}
   * @param measure what it measures, such as {@code play-time}
   * @param value the winning figure, in the measure's own unit
   * @param winners who won it; more than one for a tie
   */
  record Award(String id, String measure, long value, java.util.List<PlayerName> winners) {
    public Award {
      winners = java.util.List.copyOf(winners);
    }
  }

  /** A finished season's summary was written for the first time, so its recaps are ready (1.9). */
  record RecapsReady(Instant at, int season) implements SeasonsEvent {}

  /** The season picker opened, to choose the next season's spawn (since 1.10). */
  record PickerOpened(Instant at, int season) implements SeasonsEvent {}

  /** A spot was pinned on the picker's map, or suggested: its id and name, never where (1.10). */
  record PinAdded(Instant at, int season, String pin, String name) implements SeasonsEvent {}

  /**
   * A ballot was cast or changed (since 1.10): the counts now, never who voted for what.
   *
   * @param vote {@code picker:<round>} for a round of the picker, or {@code vote:<id>}
   * @param counts each choice's votes
   */
  record VoteCast(Instant at, String vote, java.util.Map<String, Integer> counts, int ballots)
      implements SeasonsEvent {
    public VoteCast {
      counts = java.util.Map.copyOf(counts);
    }
  }

  /**
   * A vote, or a round of the picker, closed (since 1.10).
   *
   * @param winner the winning choice, if one won outright
   * @param passed whether it met its quorum with a winner
   */
  record VoteClosed(Instant at, String vote, Optional<String> winner, boolean passed)
      implements SeasonsEvent {}

  /**
   * Something else about the picker or a vote changed: a pin renamed, merged or removed, a round
   * started, a preview ready, the winner accepted (since 1.10). Callers read the picker again.
   */
  record PickerChanged(Instant at, int season) implements SeasonsEvent {}
}
