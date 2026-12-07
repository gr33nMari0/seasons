// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.config;

import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.zone.UnlockCondition;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * {@code <world>/seasons/seasons/<n>.yml}: one season's command-editable definition.
 *
 * @param plannedEnd the time reminders count down to; the source of truth for it
 * @param spawn where the season starts: launch sends everyone here and makes it the world spawn
 * @param zones the zones over the old world, by id, which lock from this season's launch
 * @param homecoming when Homecoming happens by itself; manual unless the file says otherwise
 * @param spawnCandidates places the spawn might go, by name, marked before the group votes
 * @param game the game versions the server ran during the season (M13)
 */
public record SeasonFile(
    int season,
    Optional<ZonedDateTime> plannedEnd,
    Optional<Position> spawn,
    Map<String, Zone> zones,
    UnlockCondition homecoming,
    Map<String, Position> spawnCandidates,
    Game game) {
  /**
   * The game versions a season ran (M13): recorded at launch and at every start that finds a new
   * one, and backdated by hand for seasons before Seasons. Detection only ever appends.
   *
   * @param versions first to last
   * @param lastKnown whether the first listed is only the earliest known: earlier ones are unknown
   * @param generatedOn the version the season's spawn land was generated on, if known
   */
  public record Game(List<String> versions, boolean lastKnown, Optional<String> generatedOn) {
    /** Nothing recorded. */
    public static final Game NONE = new Game(List.of(), false, Optional.empty());

    /** What {@code generatedOn} says when it isn't known. */
    public static final String UNKNOWN = "unknown";

    public Game {
      versions = List.copyOf(versions);
      generatedOn = generatedOn.filter(v -> !v.isBlank() && !v.equals(UNKNOWN));
    }

    /** With a version appended, if it isn't the last one already. */
    public Game seen(String version) {
      if (!versions.isEmpty() && versions.getLast().equals(version)) {
        return this;
      }
      List<String> next = new java.util.ArrayList<>(versions);
      next.add(version);
      return new Game(next, lastKnown, generatedOn);
    }

    /** As a person reads it, such as "1.21.6 or earlier" or "1.21.10, 26.3". */
    public String describe() {
      if (versions.isEmpty()) {
        return UNKNOWN;
      }
      return String.join(", ", versions) + (lastKnown ? " or earlier" : "");
    }
  }

  public SeasonFile(
      int season,
      Optional<ZonedDateTime> plannedEnd,
      Optional<Position> spawn,
      Map<String, Zone> zones,
      UnlockCondition homecoming,
      Map<String, Position> spawnCandidates) {
    this(season, plannedEnd, spawn, zones, homecoming, spawnCandidates, Game.NONE);
  }

  /**
   * How far from 0, 0 an overworld spawn can be with strongholds still in reach: Java's last
   * stronghold ring ends at 24,320 blocks. Beyond it is a warning, never a refusal.
   */
  public static final int STRONGHOLD_REACH = 24_000;

  private static final String OVERWORLD = "minecraft:overworld";

  /**
   * A spawn candidate's name: lower-case letters, digits and dashes, such as {@code north-mesa}.
   */
  public static final Pattern CANDIDATE_NAME = Pattern.compile("[a-z][a-z0-9-]{0,31}");

  public SeasonFile {
    zones = Collections.unmodifiableMap(new TreeMap<>(zones));
    spawnCandidates = Collections.unmodifiableMap(new TreeMap<>(spawnCandidates));
  }

  public SeasonFile(
      int season,
      Optional<ZonedDateTime> plannedEnd,
      Optional<Position> spawn,
      Map<String, Zone> zones,
      UnlockCondition homecoming) {
    this(season, plannedEnd, spawn, zones, homecoming, Map.of());
  }

  public SeasonFile(int season, Optional<ZonedDateTime> plannedEnd, Optional<Position> spawn) {
    this(season, plannedEnd, spawn, Map.of(), new UnlockCondition.Manual());
  }

  public SeasonFile(int season, Optional<ZonedDateTime> plannedEnd) {
    this(season, plannedEnd, Optional.empty());
  }

  /** The first zone, by id, that holds the spawn, if any does. */
  public Optional<Zone> zoneHoldingSpawn() {
    return spawn.flatMap(at -> zoneHolding(at));
  }

  /** The first zone, by id, that holds a position, if any does. */
  public Optional<Zone> zoneHolding(Position at) {
    return zones.values().stream().filter(zone -> zone.contains(at)).findFirst();
  }

  /**
   * How far a block is from 0, 0 across x and z, measured from its middle and rounded down, as the
   * furthest block placed is.
   */
  public static long distanceFromOrigin(Position at) {
    return (long) Math.floor(Math.hypot(at.blockX() + 0.5, at.blockZ() + 0.5));
  }

  /** Whether an overworld spawn is further from 0, 0 than {@link #STRONGHOLD_REACH}. */
  public static boolean beyondStrongholds(Position at) {
    return at.dimension().equals(OVERWORLD)
        && Math.hypot(at.blockX() + 0.5, at.blockZ() + 0.5) > STRONGHOLD_REACH;
  }

  /** The first spawn candidate, by name, that a zone would hold, if any. */
  public Optional<Map.Entry<String, Position>> candidateIn(Zone zone) {
    return spawnCandidates.entrySet().stream().filter(c -> zone.contains(c.getValue())).findFirst();
  }
}
