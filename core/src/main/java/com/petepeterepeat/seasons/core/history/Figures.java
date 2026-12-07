// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.archive.ArchiveRecord;
import com.petepeterepeat.seasons.core.hall.SeasonCard;
import com.petepeterepeat.seasons.core.player.FurthestBlock;
import com.petepeterepeat.seasons.core.port.Statistics;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The headline figures of a season (M12), as the season card has them, from an archive: play time
 * in seconds, distances in blocks, damage in hearts' halves, the rest as counts.
 */
public final class Figures {
  /** Figures where fewer is better, which recaps never boast about. */
  public static final Set<String> FEWER_IS_BETTER = Set.of("deaths");

  private Figures() {}

  /** An archive's figures, keyed by {@link SeasonFigures#FIGURES}; empty for an imported cell. */
  public static Map<String, Long> of(ArchiveRecord archive) {
    if (archive.imported().isPresent()) {
      return Map.of();
    }
    Map<String, Long> stats = archive.statistics();
    Map<String, Long> out = new LinkedHashMap<>();
    out.put("play-time", stat(stats, "minecraft:play_time") / 20);
    out.put("deaths", stat(stats, "minecraft:deaths"));
    out.put("mob-kills", stat(stats, "minecraft:mob_kills"));
    out.put("player-kills", stat(stats, "minecraft:player_kills"));
    out.put("travelled", SeasonCard.TRAVEL.stream().mapToLong(id -> stat(stats, id)).sum() / 100);
    out.put("diamonds", stat(stats, Statistics.DIAMONDS_MINED));
    out.put("debris", stat(stats, Statistics.DEBRIS_MINED));
    out.put("placed", stat(stats, Statistics.BLOCKS_PLACED));
    out.put("mined", stat(stats, Statistics.BLOCKS_MINED));
    out.put("advancements", (long) archive.advancements().completed());
    out.put(
        "furthest",
        archive
            .furthest()
            .flatMap(f -> f.fromSpawn().or(f::fromOrigin))
            .map(FurthestBlock.Best::distance)
            .orElse(0L));
    out.put("jumps", stat(stats, "minecraft:jump"));
    out.put("fish", stat(stats, "minecraft:fish_caught"));
    out.put("trades", stat(stats, "minecraft:traded_with_villager"));
    out.put("bred", stat(stats, "minecraft:animals_bred"));
    // Damage is counted in tenths of a point; a heart is two points.
    out.put("damage-dealt", stat(stats, "minecraft:damage_dealt") / 20);
    return out;
  }

  private static long stat(Map<String, Long> stats, String id) {
    return stats.getOrDefault(id, 0L);
  }
}
