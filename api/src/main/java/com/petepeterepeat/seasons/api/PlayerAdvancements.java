// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A player's progress in this season's advancements (since 1.5): for an online player as the game
 * has it now, for an offline one as the game last saved it. Advancements are reset each season, so
 * this is always the season in progress.
 *
 * @param awarded the criteria awarded, by advancement id, for each advancement in {@link
 *     AdvancementCatalogue} with any
 * @param done the ids of the advancements completed
 * @param hidden whether they hide themselves with {@code /web privacy}, so callers leave them out
 *     of what others see
 */
public record PlayerAdvancements(
    PlayerName player, Map<String, List<String>> awarded, List<String> done, boolean hidden) {
  public PlayerAdvancements {
    awarded = Map.copyOf(awarded);
    done = List.copyOf(done);
  }

  /** The player's id. */
  public UUID id() {
    return player.id();
  }
}
