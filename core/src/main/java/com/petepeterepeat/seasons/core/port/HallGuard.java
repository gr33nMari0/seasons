// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.util.List;

/**
 * The Hall of Fame's say on changes nobody in particular makes: explosions, fire, pistons, liquids,
 * hoppers, growth and spawning. The adapter asks it from the world's events and refuses what it
 * refuses. Every method runs on the server thread and must stay cheap: some events fire often.
 */
public interface HallGuard {
  /** Nothing is protected: before Seasons has started. */
  HallGuard NONE =
      new HallGuard() {
        @Override
        public boolean protects(Position block) {
          return false;
        }

        @Override
        public boolean allows(List<Position> blocks) {
          return true;
        }

        @Override
        public void entitiesLoaded(String dimension, int chunkX, int chunkZ) {}
      };

  /** Whether a block is in the Hall, where nothing changes by itself. */
  boolean protects(Position block);

  /**
   * Whether a block is a link's, which stays even when what holds it up goes (a button's wall, a
   * plate's floor), since only the link's own block is protected outside the Hall.
   */
  default boolean holdsLink(Position block) {
    return false;
  }

  /**
   * Whether a change touching all these blocks may go ahead, such as a piston's push or water
   * flowing: none is in the Hall, or all are in one cell its owner may still decorate.
   */
  boolean allows(List<Position> blocks);

  /**
   * Whether an item a player drops now is dropped to trade in the hub, so it is marked with them
   * (M11 plan, H3).
   */
  default boolean exchanging(PlayerId player) {
    return false;
  }

  /**
   * An item a player's closing menu had no room for, which the Hall doesn't let fall to the floor:
   * it goes on their vault's Returned page. False if Seasons doesn't take it, so it stays refused.
   *
   * @param settled told, on the server thread, whether it got there; the item stays in the world,
   *     locked, until then, and is let go of if it didn't
   */
  default boolean overflow(
      PlayerId player, NeutralItem item, java.util.function.Consumer<Boolean> settled) {
    return false;
  }

  /**
   * Whether a boat or minecart may cross from one block to another: nothing rides one out of the
   * Hall or pushes it out, unless a builder is aboard.
   *
   * @param aboard the players riding it
   */
  default boolean vehicleMayMove(List<PlayerId> aboard, Position from, Position to) {
    return true;
  }

  /** The entities of a chunk have loaded, so the cells there can be reconciled. */
  void entitiesLoaded(String dimension, int chunkX, int chunkZ);
}
