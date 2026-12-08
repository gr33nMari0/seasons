// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.List;

/**
 * The picker's coarse biome map (since 1.10), worked out from the generator without generating
 * land, within the map's bounds only. Rows run north to south, each run-length coded as palette
 * index then count; index -1 is outside what was surveyed.
 *
 * @param bound the map covers -bound to bound on x and z
 * @param resolution blocks per cell
 */
public record PickerSurvey(
    int bound, int resolution, List<String> palette, List<int[]> rows, Instant made) {
  public PickerSurvey {
    palette = List.copyOf(palette);
    rows = List.copyOf(rows);
  }
}
