// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Good starts Seasons suggests before the picker night (M13): one in each slice of the ring, in
 * good land, as close to a stronghold as it can be, in a biome not suggested yet where there's a
 * choice, and where the land around is most varied.
 */
final class Suggestions {
  /** How far apart spots are tried within a slice, in blocks. */
  private static final int STEP = 256;

  /** How far around a spot its variety is counted, in survey cells. */
  private static final int AROUND = 3;

  private Suggestions() {}

  /** Up to {@code count} spots, as x and z, spread around the ring. */
  static List<int[]> pick(PickerMap map, Survey.Result survey, int count) {
    List<int[]> out = new ArrayList<>();
    if (count <= 0) {
      return out;
    }
    Set<String> used = new HashSet<>();
    int from = map.settings().ringFrom();
    int to = map.settings().ringTo();
    for (int slice = 0; slice < count; slice++) {
      double start = 2 * Math.PI * slice / count;
      double end = 2 * Math.PI * (slice + 1) / count;
      int[] best = null;
      double bestScore = Double.NEGATIVE_INFINITY;
      for (int r = from + STEP; r <= to - STEP; r += STEP) {
        double arc = STEP / (double) r;
        for (double a = start + arc / 2; a < end; a += arc) {
          int x = (int) Math.round(Math.cos(a) * r);
          int z = (int) Math.round(Math.sin(a) * r);
          if (map.kind(x, z) != PickerMap.Kind.GOOD) {
            continue;
          }
          Optional<String> biome = survey.biome(x, z);
          double score = variety(survey, x, z);
          if (biome.isPresent() && used.contains(biome.get())) {
            score -= 4;
          }
          score -=
              map.nearestStronghold(x, z)
                  .map(s -> Math.hypot(x - s.x(), z - s.z()) / map.settings().strongholdReach())
                  .orElse(1.0);
          if (score > bestScore) {
            bestScore = score;
            best = new int[] {x, z};
          }
        }
      }
      if (best != null) {
        out.add(best);
        survey.biome(best[0], best[1]).ifPresent(used::add);
      }
    }
    return out;
  }

  /** How many biomes are around a spot. */
  private static double variety(Survey.Result survey, int x, int z) {
    Set<String> seen = new HashSet<>();
    int step = survey.resolution();
    for (int dx = -AROUND; dx <= AROUND; dx++) {
      for (int dz = -AROUND; dz <= AROUND; dz++) {
        survey.biome(x + dx * step, z + dz * step).ifPresent(seen::add);
      }
    }
    return seen.size();
  }
}
