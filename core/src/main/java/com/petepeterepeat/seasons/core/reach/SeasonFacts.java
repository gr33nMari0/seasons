// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.reach;

import com.petepeterepeat.seasons.api.SeasonView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The season as other plugins read it (M15): PlaceholderAPI's placeholders and LuckPerms' contexts.
 * Made whole on the server thread and swapped in at once, so a read from any thread, as often as a
 * scoreboard asks, is a lookup in an immutable record: no port call, no lock, no wait.
 *
 * @param at when it was made
 * @param season the season as Seasons API shows it, if there is one
 * @param zones the zones in force, by id, each with when it unlocks if it's waiting to
 * @param firsts the season's firsts so far: the first's key, then who holds it
 * @param players each online player's own facts, by UUID
 * @param boards each measure placeholders may name, by its id as written: the players a board may
 *     name, best first, then everyone's standing (hidden players included), by UUID
 */
public record SeasonFacts(
    Instant at,
    Optional<SeasonView> season,
    Map<String, Optional<Instant>> zones,
    Map<String, String> firsts,
    Map<UUID, Player> players,
    Map<String, Board> boards) {
  public SeasonFacts {
    zones = Map.copyOf(zones);
    firsts = Map.copyOf(firsts);
    players = Map.copyOf(players);
    boards = Map.copyOf(boards);
  }

  /** Nothing yet, as before the first tick. */
  public static final SeasonFacts NONE =
      new SeasonFacts(Instant.EPOCH, Optional.empty(), Map.of(), Map.of(), Map.of(), Map.of());

  /**
   * One online player.
   *
   * @param cell their cell this season, as {@code season-3 c12}
   * @param zones the zones they stand in, by id
   * @param hidden whether they hide from the leaderboards ({@code /web privacy})
   */
  public record Player(Optional<String> cell, Set<String> zones, boolean hidden) {
    public Player {
      zones = Set.copyOf(zones);
    }
  }

  /**
   * A measure's standings.
   *
   * @param shown who a board may name, best first: hidden players and alts left out
   * @param everyone each player's value and rank among those shown (0 if hidden)
   */
  public record Board(List<Ranked> shown, Map<UUID, Ranked> everyone) {
    public Board {
      shown = List.copyOf(shown);
      everyone = Map.copyOf(everyone);
    }
  }

  /**
   * A player on a board.
   *
   * @param rank 1 for the best of those shown; 0 for a hidden player
   * @param text the value as players read it, such as {@code 3 hours} or {@code 1,204}
   */
  public record Ranked(String name, long value, int rank, String text, boolean hidden) {}

  /** The phase as contexts and placeholders name it: the API's, or {@code setup} with no season. */
  public String phase() {
    return season.map(SeasonView::phase).orElse("setup");
  }
}
