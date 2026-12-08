// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * What the picker's map knows (M13): past seasons' land and the locked zones in red, the ring good
 * land lies in, and the strongholds; and from those, a verdict for any spot. Warnings explain; they
 * never stop a pin or a vote. Everything here is worked out on the server from the season files and
 * what the generator says, never from the seed.
 *
 * @param lands each past season's spawn with the land drawn around it
 * @param zones every zone over the old world, in red
 * @param strongholds every stronghold within the map's bounds, rounded to 16 blocks
 */
public record PickerMap(
    SeasonsConfig.Picker settings,
    List<Land> lands,
    List<Locked> zones,
    List<Stronghold> strongholds,
    String gameVersion) {
  public static final String OVERWORLD = "minecraft:overworld";

  /** The y the 2D checks read zones at: land at sea level. */
  private static final int SURFACE = 64;

  /** Directions a margin is checked in around a spot. */
  private static final int DIRECTIONS = 16;

  public PickerMap {
    lands = List.copyOf(lands);
    zones = List.copyOf(zones);
    strongholds = List.copyOf(strongholds);
  }

  /**
   * A past season's land: its spawn and how far around it is drawn.
   *
   * @param versions the game versions the season ran, as {@link SeasonFile.Game#describe} says
   */
  public record Land(int season, int x, int z, int radius, String versions, boolean current) {}

  /** A zone over the old world, from a season's file. */
  public record Locked(int season, Zone zone) {}

  /** A stronghold, rounded to 16 blocks. */
  public record Stronghold(int x, int z) {
    public static Stronghold rounded(Position at) {
      return new Stronghold(round(at.blockX()), round(at.blockZ()));
    }

    private static int round(int v) {
      return Math.round(v / 16f) * 16;
    }
  }

  /** What land is like at a spot, for the map's colours. */
  public enum Kind {
    /** Outside the ring. */
    OUTSIDE,
    /** Past seasons' land, or a locked zone. */
    RED,
    /** Within the margin of red land. */
    NEAR,
    /** Too far from any stronghold. */
    FAR,
    /** Good land. */
    GOOD;

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /**
   * The map from the season files: every season before {@code season} with a spawn, and every zone
   * in any season's file.
   */
  public static PickerMap of(
      SeasonsConfig.Picker settings,
      Map<Integer, SeasonFile> seasons,
      int season,
      List<Stronghold> strongholds,
      String gameVersion) {
    List<Land> lands = new ArrayList<>();
    List<Locked> zones = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (SeasonFile file :
        seasons.values().stream().sorted(Comparator.comparingInt(SeasonFile::season)).toList()) {
      if (file.season() < season) {
        file.spawn()
            .filter(at -> at.dimension().equals(OVERWORLD))
            .ifPresent(at ->
                lands.add(
                    new Land(
                        file.season(),
                        at.blockX(),
                        at.blockZ(),
                        settings.seasonRadius(),
                        file.game().describe(),
                        file.season() == season - 1)));
      }
      for (Zone zone : file.zones().values()) {
        if (zone.dimension().equals(OVERWORLD) && seen.add(zone.id() + "/" + describeShape(zone))) {
          zones.add(new Locked(file.season(), zone));
        }
      }
    }
    return new PickerMap(settings, lands, zones, strongholds, gameVersion);
  }

  private static String describeShape(Zone zone) {
    return String.valueOf(zone.shape());
  }

  /** The square the map covers: everything within the ring and its margin, around 0, 0. */
  public int bound() {
    return settings.ringTo() + settings.oldSeasonMargin();
  }

  private boolean red(int x, int z) {
    return inLand(x, z, 0).isPresent() || inZone(x, z).isPresent();
  }

  private Optional<Land> inLand(int x, int z, int margin) {
    return lands.stream()
        .filter(l -> Math.hypot(x - l.x(), z - l.z()) <= l.radius() + margin)
        .min(Comparator.comparingDouble(l -> Math.hypot(x - l.x(), z - l.z())));
  }

  private Optional<Locked> inZone(int x, int z) {
    return zones.stream().filter(l -> l.zone().shape().contains(x, SURFACE, z)).findFirst();
  }

  private Optional<Locked> nearZone(int x, int z, int margin) {
    for (int i = 0; i < DIRECTIONS; i++) {
      double angle = 2 * Math.PI * i / DIRECTIONS;
      for (int step = 1; step <= 4; step++) {
        double reach = margin * step / 4.0;
        int px = (int) Math.round(x + Math.cos(angle) * reach);
        int pz = (int) Math.round(z + Math.sin(angle) * reach);
        Optional<Locked> found = inZone(px, pz);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    return Optional.empty();
  }

  /** The nearest stronghold and its distance. */
  public Optional<Stronghold> nearestStronghold(int x, int z) {
    return strongholds.stream()
        .min(Comparator.comparingDouble(s -> Math.hypot(x - s.x(), z - s.z())));
  }

  /** What land is like at a spot, cheaply, for the map's colours. */
  public Kind kind(int x, int z) {
    double from = Math.hypot(x, z);
    if (from < settings.ringFrom() || from > settings.ringTo()) {
      return Kind.OUTSIDE;
    }
    if (red(x, z)) {
      return Kind.RED;
    }
    if (inLand(x, z, settings.oldSeasonMargin()).isPresent()) {
      return Kind.NEAR;
    }
    if (!zones.isEmpty() && nearZone(x, z, settings.oldSeasonMargin()).isPresent()) {
      return Kind.NEAR;
    }
    if (!strongholds.isEmpty()) {
      Stronghold s = nearestStronghold(x, z).orElseThrow();
      if (Math.hypot(x - s.x(), z - s.z()) > settings.strongholdReach()) {
        return Kind.FAR;
      }
    }
    return Kind.GOOD;
  }

  /**
   * A spot's verdict.
   *
   * @param biome the biome there, if known
   * @param stronghold the nearest stronghold, if one is known
   * @param strongholdDistance how far it is, in blocks
   * @param nearest the nearest past season's spawn
   * @param nearestDistance how far that is
   * @param fromOrigin how far from 0, 0
   * @param warnings what to bear in mind; empty for a good start
   * @param notes for moderators, such as land from an older version nearby
   */
  public record Verdict(
      int x,
      int z,
      Optional<String> biome,
      Optional<Stronghold> stronghold,
      OptionalLong strongholdDistance,
      Optional<Land> nearest,
      OptionalLong nearestDistance,
      long fromOrigin,
      Kind kind,
      List<Message> warnings,
      List<Message> notes) {
    public Verdict {
      warnings = List.copyOf(warnings);
      notes = List.copyOf(notes);
    }

    public boolean good() {
      return warnings.isEmpty();
    }

    /** The headline: "Good start", or the first warning. */
    public Message headline(Messages messages) {
      return warnings.isEmpty() ? messages.get("picker.verdict.good") : warnings.getFirst();
    }
  }

  /** A spot's verdict, with every warning that applies. */
  public Verdict verdict(int x, int z, Optional<String> biome, Messages messages) {
    List<Message> warnings = new ArrayList<>();
    List<Message> notes = new ArrayList<>();
    long fromOrigin = Math.round(Math.hypot(x, z));
    if (fromOrigin < settings.ringFrom()) {
      warnings.add(
          messages.get(
              "picker.verdict.too-near-origin",
              "distance",
              blocks(fromOrigin),
              "ring",
              blocks(settings.ringFrom())));
    } else if (fromOrigin > settings.ringTo()) {
      warnings.add(
          messages.get(
              "picker.verdict.too-far-out",
              "distance",
              blocks(fromOrigin),
              "ring",
              blocks(settings.ringTo())));
    }
    Optional<Locked> zone = inZone(x, z);
    zone.ifPresent(
        l -> warnings.add(messages.get("picker.verdict.in-zone", "zone", l.zone().displayName())));
    Optional<Land> land = inLand(x, z, settings.oldSeasonMargin());
    land.ifPresent(l ->
        warnings.add(
            messages.get("picker.verdict.too-close", "season", Integer.toString(l.season()))));
    if (zone.isEmpty() && land.isEmpty()) {
      nearZone(x, z, settings.oldSeasonMargin())
          .ifPresent(l ->
              warnings.add(
                  messages.get("picker.verdict.near-zone", "zone", l.zone().displayName())));
    }
    Optional<Stronghold> stronghold = nearestStronghold(x, z);
    OptionalLong strongholdDistance =
        stronghold
            .map(s -> OptionalLong.of(Math.round(Math.hypot(x - s.x(), z - s.z()))))
            .orElse(OptionalLong.empty());
    if (strongholdDistance.isPresent()
        && strongholdDistance.getAsLong() > settings.strongholdReach()) {
      warnings.add(
          messages.get(
              "picker.verdict.stronghold-far",
              "distance",
              blocks(strongholdDistance.getAsLong()),
              "reach",
              blocks(settings.strongholdReach())));
    } else if (strongholdDistance.isEmpty()) {
      notes.add(messages.get("picker.verdict.no-stronghold"));
    }
    Optional<Land> nearest =
        lands.stream().min(Comparator.comparingDouble(l -> Math.hypot(x - l.x(), z - l.z())));
    OptionalLong nearestDistance =
        nearest
            .map(l -> OptionalLong.of(Math.round(Math.hypot(x - l.x(), z - l.z()))))
            .orElse(OptionalLong.empty());
    for (Land l : lands) {
      double away = Math.hypot(x - l.x(), z - l.z()) - l.radius();
      if (away <= settings.oldSeasonMargin() * 2.0
          && !l.versions().contains(gameVersion)
          && !l.versions().equals(SeasonFile.Game.UNKNOWN)) {
        notes.add(
            messages.get(
                "picker.verdict.older-edge",
                "season",
                Integer.toString(l.season()),
                "versions",
                l.versions()));
      }
    }
    return new Verdict(
        x,
        z,
        biome,
        stronghold,
        strongholdDistance,
        nearest,
        nearestDistance,
        fromOrigin,
        kind(x, z),
        warnings,
        notes);
  }

  /** A distance as people read it: 7,200. */
  public static String blocks(long distance) {
    return String.format(Locale.ROOT, "%,d", distance);
  }

  /**
   * The map's land in cells of {@code cell} blocks, as rectangles of one kind merged along rows and
   * then down, for drawing the red and green areas on a web map.
   */
  public List<Patch> patches(int cell, Set<Kind> kinds) {
    int b = bound();
    int n = (2 * b) / cell + 1;
    List<Patch> open = new ArrayList<>();
    List<Patch> done = new ArrayList<>();
    for (int row = 0; row < n; row++) {
      int z = -b + row * cell;
      List<Patch> runs = new ArrayList<>();
      Kind current = null;
      int start = 0;
      for (int col = 0; col <= n; col++) {
        Kind k = col < n ? kind(-b + col * cell + cell / 2, z + cell / 2) : null;
        if (k != current) {
          if (current != null && kinds.contains(current)) {
            runs.add(new Patch(current, -b + start * cell, z, -b + col * cell, z + cell));
          }
          current = k;
          start = col;
        }
      }
      List<Patch> still = new ArrayList<>();
      for (Patch p : open) {
        Optional<Patch> below =
            runs.stream()
                .filter(r -> r.kind() == p.kind() && r.minX() == p.minX() && r.maxX() == p.maxX())
                .findFirst();
        if (below.isPresent()) {
          runs.remove(below.get());
          still.add(new Patch(p.kind(), p.minX(), p.minZ(), p.maxX(), below.get().maxZ()));
        } else {
          done.add(p);
        }
      }
      still.addAll(runs);
      open = still;
    }
    done.addAll(open);
    return done;
  }

  /** A rectangle of one kind of land, in blocks. */
  public record Patch(Kind kind, int minX, int minZ, int maxX, int maxZ) {}
}
