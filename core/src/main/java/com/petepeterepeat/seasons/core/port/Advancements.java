// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Advancements and a player's progress in them. Recipe unlocks are the advancements under {@code
 * recipes/}; they have no display, so they are never visible. Hidden entries aren't visible either.
 */
public interface Advancements {
  /** Ids of every visible advancement, such as {@code minecraft:story/mine_stone}. */
  List<String> visible();

  /** Awarded criteria per visible advancement the player has any progress in. */
  Map<String, Set<String>> awarded(PlayerId player);

  /**
   * Every criterion an online player has been awarded, in every advancement except recipe unlocks
   * unless {@code includeRecipes}, with the completed and visible counts.
   */
  AdvancementSnapshot snapshot(PlayerId player, boolean includeRecipes);

  /**
   * Revokes every criterion of every advancement except recipe unlocks unless {@code
   * includeRecipes}. Revoking twice changes nothing.
   */
  void revokeAll(PlayerId player, boolean includeRecipes);

  /** Awards criteria back, without announcing them in chat. */
  void award(PlayerId player, Map<String, Map<String, Instant>> criteria);

  /** Forgets every recipe the player has discovered, for {@code recipes: reset}. */
  void forgetRecipes(PlayerId player);

  /**
   * Every advancement with a display, hidden ones included, in the server's order, for Seasons
   * API's catalogue (M10). Server thread.
   */
  default List<Spec> catalogue() {
    return List.of();
  }

  /** Every biome the server has, by id, such as {@code minecraft:plains}. Server thread. */
  default List<String> biomes() {
    return List.of();
  }

  /**
   * An online player's progress in every advancement with a display. Server thread.
   *
   * @throws IllegalStateException if they're offline
   */
  default Progress progress(PlayerId player) {
    return new Progress(Map.of(), Set.of());
  }

  /**
   * An offline player's progress as the game last saved it; empty if it saved none. Any thread: it
   * reads the game's own file.
   */
  default Optional<Progress> stored(PlayerId player) {
    return Optional.empty();
  }

  /**
   * An advancement as the catalogue lists it.
   *
   * @param title in English, as the advancement screen shows it
   * @param parent the advancement before it; empty for a tab's root
   */
  record Spec(
      String id, String title, Optional<String> parent, List<String> criteria, boolean hidden) {
    public Spec {
      criteria = List.copyOf(criteria);
    }
  }

  /**
   * A player's progress.
   *
   * @param awarded awarded criteria by advancement id, for those with any
   * @param done completed advancements' ids
   */
  record Progress(Map<String, Set<String>> awarded, Set<String> done) {
    public Progress {
      awarded = Map.copyOf(awarded);
      done = Set.copyOf(done);
    }
  }
}
