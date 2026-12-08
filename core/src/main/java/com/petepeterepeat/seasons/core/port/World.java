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

  /**
   * A box taken whole, for moving a cell's contents (M14): its blocks with their states and block
   * entities, and the decoration entities inside it (item frames, armour stands, paintings,
   * cushions, items lying there), never players or Seasons' own displays. {@link #placeWhole} puts
   * it into a box of the same size, turned. The chunks must be loaded; server thread. Only where
   * {@link Capability#CELL_MOVES} is declared.
   */
  default byte[] captureWhole(Position min, Position max) {
    throw new UnsupportedOperationException("captureWhole");
  }

  /**
   * Puts a {@link #captureWhole} snapshot into the box from {@code min} to {@code max}, turned
   * clockwise (seen from above) by {@code quarterTurns} quarters, so that it fills the box exactly:
   * the decoration entities in the box are removed first, then every block and entity of the
   * snapshot placed, nothing dropped. The box must be the snapshot's size, turned. The chunks must
   * be loaded; server thread. Only where {@link Capability#CELL_MOVES} is declared.
   */
  default void placeWhole(byte[] snapshot, Position min, Position max, int quarterTurns) {
    throw new UnsupportedOperationException("placeWhole");
  }

  /**
   * Empties a box for a move whose snapshot already holds what is in it (M14): every container and
   * other block holding items (a lectern's book, a jukebox's disc, a campfire's food) is emptied
   * and the decoration entities removed, so writing other blocks over them drops nothing and the
   * snapshot's entities, which keep their ids, can be placed. The chunks must be loaded; server
   * thread. Only where {@link Capability#CELL_MOVES} is declared.
   */
  default void emptyForMove(Position min, Position max) {
    throw new UnsupportedOperationException("emptyForMove");
  }

  /**
   * The decoration entities in a box, each as {@code type at x y z}, such as {@code
   * minecraft:item_frame at 4 65 7}, sorted: what {@link #captureWhole} takes besides blocks. The
   * chunks must be loaded; server thread.
   */
  default List<String> decorationIn(Position min, Position max) {
    throw new UnsupportedOperationException("decorationIn");
  }

  /**
   * The world's seed, as the game reports it (M13); empty where the platform can't say. A secret:
   * see {@link com.petepeterepeat.seasons.core.picker.SeedSecret}.
   */
  default java.util.OptionalLong seed() {
    return java.util.OptionalLong.empty();
  }

  /** The game version the server runs, such as {@code 26.3} (M13). */
  default String gameVersion() {
    return "unknown";
  }

  /**
   * The biome the generator puts at a block, without generating or loading anything (M13), such as
   * {@code minecraft:plains}. Safe from any thread; empty where the platform can't say.
   */
  default Optional<String> computedBiome(String dimension, int x, int y, int z) {
    return Optional.empty();
  }

  /**
   * The nearest stronghold to a spot within {@code radius} blocks, found from the generator's
   * placement without generating land (M13). Server thread.
   */
  default Optional<Position> nearestStronghold(String dimension, int x, int z, int radius) {
    return Optional.empty();
  }

  /** Whether a chunk has been generated (M13). Never loads it. */
  default boolean chunkGenerated(String dimension, int chunkX, int chunkZ) {
    return false;
  }

  /**
   * Generates a chunk if it hasn't been, then lets it unload (M13), for a candidate's preview.
   * Completes on the server thread.
   */
  default CompletableFuture<Void> generateChunk(String dimension, int chunkX, int chunkZ) {
    return CompletableFuture.completedFuture(null);
  }

  /**
   * The y to stand at on the surface at x z, generating the chunk if needed (M13). Completes on the
   * server thread.
   */
  default CompletableFuture<Integer> surface(String dimension, int x, int z) {
    return CompletableFuture.completedFuture(64);
  }

  /** The server's average tick time in milliseconds, for pacing work (M13). */
  default double tickMillis() {
    return 0;
  }

  /**
   * Whether a plugin is installed and enabled, such as {@code Chunky} (M13). Names another plugin
   * from the core, so it's an escape hatch too (docs/architecture.md, D2).
   */
  default boolean pluginEnabled(String name) {
    return false;
  }

  /** The name the server gives a dimension's world, such as {@code world} (M13). */
  default Optional<String> worldName(String dimension) {
    return Optional.empty();
  }

  /**
   * Runs a command as the console (M13): Chunky's own, for now. An escape hatch, not a port: a
   * typed port should replace it (docs/architecture.md, D2). Server thread.
   */
  default void console(String command) {}

  /** Loads (and generates if needed) the chunk holding a position without stalling the tick. */
  CompletableFuture<Void> loadChunk(Position position);
}
