// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Items players dropped in the hub to trade, each marked with who dropped it (M11 plan, H3). The
 * adapter marks one when the drop is allowed in the Hall, keeps it from merging, despawning, being
 * hurt or being taken by anything but a player, and knows every marked one loaded.
 */
public interface DroppedItems {
  DroppedItems NONE =
      new DroppedItems() {
        @Override
        public List<Dropped> all() {
          return List.of();
        }

        @Override
        public Optional<NeutralItem> take(UUID item) {
          return Optional.empty();
        }

        @Override
        public void lock(UUID item) {}
      };

  /**
   * One marked item lying somewhere loaded.
   *
   * @param by who dropped it
   * @param fresh whether it was dropped since it was last loaded, rather than read from the world
   * @param lying how long it has been lying there
   */
  record Dropped(
      UUID id, PlayerId by, NeutralItem item, Position at, boolean fresh, Duration lying) {}

  /** Every marked item that is loaded. */
  List<Dropped> all();

  /** Removes a marked item from the world, if it is still there, and says what it was. */
  Optional<NeutralItem> take(UUID item);

  /** Keeps a marked item from being picked up by anyone. */
  void lock(UUID item);
}
