// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The season picker as a viewer may see it (since 1.10): the map's red and green land, the
 * strongholds it shows, every pin with its verdict, the rounds with their counts, and the winner.
 * Never the seed, and never who voted for what: a round shows its counts and the names of who has
 * voted. Only while a picker is open, and only for logged-in players.
 *
 * @param season the season it chooses a spawn for
 * @param pinning whether pins may be added now
 * @param ring how far from 0, 0 good land lies, nearest then furthest
 * @param lands past seasons' land, in red
 * @param zones the locked zones' outlines, in red
 * @param patches the map's land as rectangles of one kind: red, near, far or good
 * @param strongholds the strongholds shown, rounded to 16 blocks; none with {@code nearest-only}
 * @param pins every standing pin
 * @param round the latest round, open or closed
 * @param winner the winning pin, once there is one
 * @param accepted when an admin made the winner the next spawn in game
 * @param you the viewer's own pins left and ballot, for a logged-in player
 * @param previews the chunks previews have used and may use
 * @param focus the pin a moderator asked the presenter's view to follow, if any
 * @param presenterView {@code flat} or {@code perspective}: the presenter's map, on a moderator's
 *     cue
 */
public record PickerView(
    int season,
    boolean open,
    boolean pinning,
    Instant opened,
    List<Integer> ring,
    List<Land> lands,
    List<ZoneOutline> zones,
    List<Patch> patches,
    List<Point> strongholds,
    List<Pin> pins,
    Optional<Round> round,
    Optional<String> winner,
    Optional<Instant> accepted,
    Optional<You> you,
    Previews previews,
    String gameVersion,
    Optional<String> focus,
    String presenterView) {
  public PickerView {
    ring = List.copyOf(ring);
    lands = List.copyOf(lands);
    zones = List.copyOf(zones);
    patches = List.copyOf(patches);
    strongholds = List.copyOf(strongholds);
    pins = List.copyOf(pins);
  }

  /** A point on the map, in blocks. */
  public record Point(int x, int z) {}

  /** A past season's land: its spawn and the land drawn around it, with its game versions. */
  public record Land(int season, int x, int z, int radius, String versions) {}

  /** A locked zone's outline, as corners around it, in blocks. */
  public record ZoneOutline(String zone, String label, List<Point> corners) {
    public ZoneOutline {
      corners = List.copyOf(corners);
    }
  }

  /**
   * A rectangle of the map with one kind of land: {@code red}, {@code near}, {@code far} or {@code
   * good}.
   */
  public record Patch(String kind, int minX, int minZ, int maxX, int maxZ) {}

  /**
   * A pin.
   *
   * @param owner who pinned it; empty for one Seasons suggested
   * @param verdict its verdict, as {@link PickerVerdict}
   * @param bypass a moderator's reason to bypass its warnings, if any
   * @param preview {@code none}, {@code queued}, {@code rendering}, {@code ready} or {@code
   *     no-budget}
   * @param previewDone chunks of its preview generated so far, out of {@code previewTotal}
   */
  public record Pin(
      String id,
      String name,
      int x,
      int z,
      Optional<PlayerName> owner,
      boolean suggested,
      PickerVerdict verdict,
      Optional<String> bypass,
      String preview,
      int previewDone,
      int previewTotal,
      Optional<String> previewVersion,
      int votes) {}

  /**
   * A round of voting.
   *
   * @param kind {@code single}, {@code shortlist} or {@code final}
   * @param method {@code one-vote} or {@code ranked}
   * @param counts each candidate's votes (first choices, for ranked)
   * @param voters the names of who has voted, never their choices
   * @param through what a closed shortlist kept
   * @param tie whether a closed round ended in a tie
   */
  public record Round(
      int number,
      String kind,
      String method,
      List<String> candidates,
      Map<String, Integer> counts,
      List<String> voters,
      Optional<Instant> endsAt,
      boolean closed,
      List<String> through,
      Optional<String> winner,
      boolean tie) {
    public Round {
      candidates = List.copyOf(candidates);
      counts = Map.copyOf(counts);
      voters = List.copyOf(voters);
      through = List.copyOf(through);
    }
  }

  /** The viewer's own part: may they pin and vote, how many pins they have left, their ballot. */
  public record You(boolean mayTakePart, int pinsLeft, List<String> ballot, boolean moderator) {
    public You {
      ballot = List.copyOf(ballot);
    }
  }

  /** Chunks previews have generated for this picker, and the most they may. */
  public record Previews(int used, int budget, boolean busy) {}
}
