// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.player;

import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import java.util.Optional;
import java.util.UUID;

/**
 * Finds the player a command names: online, with a record, or one the server has seen even before
 * Seasons was installed, by name or UUID (questions 409).
 */
public final class PlayerLookup {
  private final Platform platform;
  private final PlayerStore players;

  public PlayerLookup(Platform platform, PlayerStore players) {
    this.platform = platform;
    this.players = players;
  }

  public Optional<PlayerId> find(String typed) {
    Optional<PlayerRef> online = platform.players().findByName(typed);
    if (online.isPresent()) {
      return Optional.of(online.get().id());
    }
    Optional<PlayerId> recorded =
        players.all().stream()
            .filter(r -> r.lastName().equalsIgnoreCase(typed))
            .findFirst()
            .map(PlayerRecord::id);
    if (recorded.isPresent()) {
      return recorded;
    }
    Optional<PlayerId> uuid = uuid(typed);
    return uuid.isPresent()
        ? uuid.filter(this::known)
        : platform.players().knownByName(typed).filter(this::known);
  }

  private boolean known(PlayerId id) {
    return players.find(id).isPresent() || platform.players().knownName(id).isPresent();
  }

  private static Optional<PlayerId> uuid(String typed) {
    try {
      return Optional.of(new PlayerId(UUID.fromString(typed)));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
