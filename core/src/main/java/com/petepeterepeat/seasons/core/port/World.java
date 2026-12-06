// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Blocks, chunks, dimensions and spawn. */
public interface World {
  boolean dimensionExists(String dimension);

  Position spawn(String dimension);

  /** Sets the world spawn, where new players and players with no respawn point appear. */
  void setSpawn(Position position);

  /** The block at a position, in a loaded chunk; air if its chunk isn't loaded. */
  BlockInfo block(Position position);

  /**
   * Sets every block to one type, such as {@code minecraft:iron_bars}, as the game would place it,
   * so panes and bars join their neighbours. Nothing is dropped. The chunks must be loaded.
   */
  void setBlocks(List<Position> blocks, String type);

  /** Whether the game knows an item, such as {@code minecraft:trident}. */
  boolean isItem(String id);

  /** One of an item, such as an award's trophy, if the game knows it. */
  Optional<NeutralItem> item(String id);

  /**
   * Whether the game knows a block that can stand as a cell's gate, such as {@code
   * minecraft:iron_bars}: solid, not falling, and holding nothing of its own (no block entity).
   * Liquids, air, sand and containers aren't.
   */
  boolean isGateBlock(String id);

  /**
   * Whether the block at a position keeps contents or data of its own, as a container, sign,
   * lectern or decorated pot does (a block entity). False if its chunk isn't loaded.
   */
  boolean holdsContents(Position position);

  /** Whether the chunk holding a position is loaded, entities included. Never loads it. */
  boolean isLoaded(Position position);

  /** The lowest y a block can have in a dimension, such as -64 in the overworld. */
  int minHeight(String dimension);

  /** One above the highest y a block can have in a dimension, such as 320 in the overworld. */
  int maxHeight(String dimension);

  /**
   * Writes one line (0 to 3) on the front of a sign (M8); false if the block isn't a sign. The
   * chunk must be loaded.
   */
  default boolean writeSignLine(
      Position sign, int line, com.petepeterepeat.seasons.core.message.Message text) {
    return false;
  }

  /** Makes a sign's front glow, as glow ink does, or not (M8); false if it isn't a sign. */
  default boolean glowSign(Position sign, boolean glowing) {
    return false;
  }

  /**
   * How long players have spent in the chunk holding a position, in ticks, loading it if it exists
   * and never generating it; 0 if it doesn't exist. Completes on the server thread.
   */
  default CompletableFuture<Long> inhabited(Position position) {
    return CompletableFuture.completedFuture(0L);
  }

  /** The block at a position with its state, as {@code /setblock} writes it; air if not loaded. */
  default String blockData(Position position) {
    return block(position).type();
  }

  /** Sets a block to what {@link #blockData} gave, with nothing dropped and no neighbour moved. */
  default void setBlockData(Position position, String data) {
    setBlocks(List.of(position), data);
  }

  /** Plays a note block's note, as hitting it does; nothing if the block isn't one. */
  default void playNote(Position block) {}

  /**
   * What in a box would be lost by clearing it (1.8.2): each block holding items (a container's, a
   * lectern's book, a jukebox's disc), and each entity but players and Seasons' own displays,
   * described for a refusal, such as {@code minecraft:chest at 4 64 7}. Empty if there is nothing.
   * The chunks must be loaded.
   */
  default List<String> keepsIn(Position min, Position max) {
    return List.of();
  }

  /**
   * The blocks of a box, both corners included, as a snapshot {@link #restore} puts back exactly:
   * block states and block entities, never entities (1.8.2). The chunks must be loaded; server
   * thread.
   */
  default byte[] capture(Position min, Position max) {
    throw new UnsupportedOperationException("capture");
  }

  /**
   * Puts a box's blocks back as {@link #capture} took them, from its minimum corner, nothing
   * dropped. The chunks must be loaded; server thread.
   */
  default void restore(byte[] snapshot, Position min) {
    throw new UnsupportedOperationException("restore");
  }

  /** Loads (and generates if needed) the chunk holding a position without stalling the tick. */
  CompletableFuture<Void> loadChunk(Position position);
}
