// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * What's at a spot on the picker's map (since 1.10), worked out on the server: the biome, how far
 * the nearest stronghold, past spawn and 0, 0 are, and a verdict. A warning never stops anyone.
 *
 * @param kind the land there: {@code outside}, {@code red}, {@code near}, {@code far} or {@code
 *     good}
 * @param headline "Good start", or the first warning
 * @param warnings every warning, as text
 * @param notes for moderators, such as land from an older game version nearby
 */
public record PickerVerdict(
    int x,
    int z,
    Optional<String> biome,
    OptionalLong strongholdDistance,
    Optional<Integer> nearestSeason,
    OptionalLong nearestSeasonDistance,
    long fromOrigin,
    String kind,
    boolean good,
    String headline,
    List<String> warnings,
    List<String> notes) {
  public PickerVerdict {
    warnings = List.copyOf(warnings);
    notes = List.copyOf(notes);
  }
}
