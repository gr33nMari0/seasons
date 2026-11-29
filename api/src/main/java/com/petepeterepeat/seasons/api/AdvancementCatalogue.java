// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;

/**
 * The server's own advancements and what counts as a season first (since 1.5): read from the
 * server's advancements once they are loaded, so a datapack's or a new drop's show without a
 * release. Recipe unlocks and advancements without a display are left out.
 *
 * @param advancements every advancement with a display, hidden ones included, in the server's order
 * @param biomes every biome the server has, by id such as {@code minecraft:plains}, for the biomes
 *     Adventuring Time doesn't need
 * @param firstItems the items whose first carrier is a season first, such as {@code
 *     minecraft:diamond}
 */
public record AdvancementCatalogue(
    List<Advancement> advancements, List<String> biomes, List<String> firstItems) {
  public AdvancementCatalogue {
    advancements = List.copyOf(advancements);
    biomes = List.copyOf(biomes);
    firstItems = List.copyOf(firstItems);
  }

  /** Nothing yet: before the server has loaded its advancements. */
  public static final AdvancementCatalogue EMPTY =
      new AdvancementCatalogue(List.of(), List.of(), List.of());

  /**
   * One advancement.
   *
   * @param id such as {@code minecraft:adventure/adventuring_time}
   * @param title as the advancement screen shows it, in English
   * @param parent the advancement before it in its tree; empty for a tab's root
   * @param criteria what completes it, by name; Adventuring Time's are the biomes it needs
   * @param hidden whether the advancement screen hides it until it's done
   */
  public record Advancement(
      String id, String title, Optional<String> parent, List<String> criteria, boolean hidden) {
    public Advancement {
      criteria = List.copyOf(criteria);
    }
  }
}
