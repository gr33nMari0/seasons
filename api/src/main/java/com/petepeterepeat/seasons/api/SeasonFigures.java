// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A finished season's summary (since 1.9): what every player did in it, as the headline figures of
 * the season card, with their rank among the season's players. Written when the season's awards are
 * worked out and kept for good, so history, recaps and exports never read an archive.
 *
 * <p>Figures are keyed by {@link #FIGURES}: play time in seconds, distances in blocks, the rest as
 * counts. A player whose archive was imported has no figures.
 *
 * @param firstSeen when the first of its players was first seen in it
 * @param lastSeen when the last of its players was last seen in it
 * @param slayer the dragon's slayer, if it fell to a player
 * @param dragonAt when the dragon fell
 * @param firsts every season first claimed in it
 * @param awards its awards, in config order
 * @param totals each figure added up over its players
 * @param ranked how many players were ranked (alts and imported cells aren't)
 * @param players its players, by name
 * @param written when this summary was written
 */
public record SeasonFigures(
    int season,
    Instant firstSeen,
    Instant lastSeen,
    Optional<PlayerName> slayer,
    Optional<Instant> dragonAt,
    List<FirstClaim> firsts,
    List<Award> awards,
    Map<String, Long> totals,
    int ranked,
    List<PlayerFigures> players,
    Instant written) {
  /** The figures every summary has, in the order recaps and the dashboard show them. */
  public static final List<String> FIGURES =
      List.of(
          "play-time",
          "deaths",
          "mob-kills",
          "player-kills",
          "travelled",
          "diamonds",
          "debris",
          "placed",
          "mined",
          "advancements",
          "furthest",
          "jumps",
          "fish",
          "trades",
          "bred",
          "damage-dealt");

  public SeasonFigures {
    firsts = List.copyOf(firsts);
    awards = List.copyOf(awards);
    totals = Map.copyOf(totals);
    players = List.copyOf(players);
  }

  /** One player's figures, if they played the season. */
  public Optional<PlayerFigures> player(java.util.UUID id) {
    return players.stream().filter(p -> p.player().id().equals(id)).findFirst();
  }

  /**
   * An award as it was given.
   *
   * @param id such as {@code most-deaths}
   * @param measure what it counted, such as {@code deaths}
   * @param value the winning value of the measure, in its own unit
   */
  public record Award(String id, String measure, long value, List<PlayerName> winners) {
    public Award {
      winners = List.copyOf(winners);
    }
  }

  /**
   * One player's season.
   *
   * @param figures by {@link SeasonFigures#FIGURES}; empty for an imported cell
   * @param ranks each figure's rank, 1 for the most; ties share a rank
   * @param cell their Hall of Fame cell, as {@code gallery/cell}
   * @param awards the ids of the awards they won
   * @param imported their archive was imported, so its figures are unknown
   * @param leaderboardHidden they hide themselves from leaderboards and records ({@code /web
   *     privacy}), as of now
   * @param recapHidden they keep their recaps and yearbook figures private ({@code /web recap
   *     private}), as of now
   */
  public record PlayerFigures(
      PlayerName player,
      Instant firstSeen,
      Instant lastSeen,
      long playTime,
      Map<String, Long> figures,
      Map<String, Integer> ranks,
      Optional<String> cell,
      List<PlayerProfile.First> firsts,
      List<String> awards,
      boolean imported,
      boolean leaderboardHidden,
      boolean recapHidden) {
    public PlayerFigures {
      figures = Map.copyOf(figures);
      ranks = Map.copyOf(ranks);
      firsts = List.copyOf(firsts);
      awards = List.copyOf(awards);
    }

    /** A figure, or 0. */
    public long figure(String key) {
      return figures.getOrDefault(key, 0L);
    }

    /** The same player with their privacy as it is now. */
    public PlayerFigures withPrivacy(boolean leaderboard, boolean recap) {
      return new PlayerFigures(
          player,
          firstSeen,
          lastSeen,
          playTime,
          figures,
          ranks,
          cell,
          firsts,
          awards,
          imported,
          leaderboard,
          recap);
    }
  }
}
