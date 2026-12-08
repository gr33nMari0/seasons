// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.util.Map;

/** A player's statistics. */
public interface Statistics {
  /** General-tab statistics of an online player, by statistic id. */
  Map<String, Long> general(PlayerId player);

  /**
   * The block counts the season card shows, which the General tab doesn't have, under {@code
   * seasons:} ids: {@link #DIAMONDS_MINED}, {@link #DEBRIS_MINED}, {@link #BLOCKS_PLACED} and
   * {@link #BLOCKS_MINED}. Taken with the General-tab statistics, so they have baselines too.
   */
  Map<String, Long> counts(PlayerId player);

  /**
   * General-tab statistics of any player, online or not, as last saved to disk by the game; empty
   * if it has none. Reads a file, so it runs off the server thread.
   */
  default java.util.Optional<Map<String, Long>> stored(PlayerId player) {
    return java.util.Optional.empty();
  }

  /**
   * One typed statistic of an online player (M14): {@code kind} is one of the game's typed
   * statistics ({@code mined}, {@code crafted}, {@code used}, {@code broken}, {@code picked_up},
   * {@code dropped}, {@code killed}, {@code killed_by}) and {@code key} the block, item or entity
   * it counts, such as {@code minecraft:diamond_ore}; 0 for an unknown key. Server thread. Only
   * where {@link Capability#TYPED_STATISTICS} is declared.
   */
  default long typed(PlayerId player, String kind, String key) {
    throw new UnsupportedOperationException("typed");
  }

  /**
   * Every typed statistic of any player, online or not, as last saved to disk by the game, keyed
   * {@code kind:key} such as {@code mined:minecraft:diamond_ore}; empty if it has none. Reads a
   * file, so it runs off the server thread. Only where {@link Capability#TYPED_STATISTICS} is
   * declared.
   */
  default java.util.Optional<Map<String, Long>> storedTyped(PlayerId player) {
    throw new UnsupportedOperationException("storedTyped");
  }

  /** The kinds of typed statistic, as the game names them (M14). */
  java.util.List<String> TYPED_KINDS =
      java.util.List.of(
          "mined", "crafted", "used", "broken", "picked_up", "dropped", "killed", "killed_by");

  /** Diamond ore and deepslate diamond ore mined. */
  String DIAMONDS_MINED = "seasons:diamonds_mined";

  /** Ancient debris mined. */
  String DEBRIS_MINED = "seasons:ancient_debris_mined";

  /** Blocks placed: every block item used. */
  String BLOCKS_PLACED = "seasons:blocks_placed";

  /** Every block mined. */
  String BLOCKS_MINED = "seasons:blocks_mined";
}
