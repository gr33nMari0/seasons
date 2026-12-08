// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.placeholderapi;

import com.petepeterepeat.seasons.core.reach.SeasonPlaceholders;
import java.util.Optional;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.Nullable;

/**
 * Seasons' {@code %seasons_...%} placeholders for PlaceholderAPI (M15). Every answer comes from
 * {@link SeasonPlaceholders}, which reads one snapshot made on the server thread, so a scoreboard
 * may ask from any thread as often as it likes. Registered only when PlaceholderAPI is installed,
 * kept across PlaceholderAPI's own reloads.
 */
public final class SeasonsExpansion extends PlaceholderExpansion {
  private final SeasonPlaceholders placeholders;
  private final String version;

  public SeasonsExpansion(SeasonPlaceholders placeholders, String version) {
    this.placeholders = placeholders;
    this.version = version;
  }

  @Override
  public String getIdentifier() {
    return "seasons";
  }

  @Override
  public String getAuthor() {
    return "Seasons";
  }

  @Override
  public String getVersion() {
    return version;
  }

  /** Seasons registers it itself; PlaceholderAPI's reload keeps it. */
  @Override
  public boolean persist() {
    return true;
  }

  @Override
  public @Nullable String onRequest(@Nullable OfflinePlayer player, String params) {
    return placeholders.answer(
        Optional.ofNullable(player).map(OfflinePlayer::getUniqueId), params);
  }
}
