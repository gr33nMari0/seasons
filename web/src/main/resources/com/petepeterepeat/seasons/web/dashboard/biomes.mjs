// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Biomes for the explorer (M10 plan, R1): each vanilla biome's climate group, which gives its
// tile's colour, and an id in words. The list of biomes itself is the server's: Adventuring
// Time's criteria. A biome this file doesn't know, from a datapack or a new drop, goes in "other"
// until it's added here. Pure, so Node's test runner checks it.

const GROUPS = {
  snowy: ['snowy_plains', 'ice_spikes', 'snowy_taiga', 'snowy_beach', 'grove', 'snowy_slopes', 'jagged_peaks', 'frozen_peaks', 'frozen_river'],
  cold: ['windswept_hills', 'windswept_gravelly_hills', 'windswept_forest', 'taiga', 'old_growth_pine_taiga', 'old_growth_spruce_taiga', 'stony_shore', 'stony_peaks'],
  temperate: ['plains', 'sunflower_plains', 'forest', 'flower_forest', 'birch_forest', 'old_growth_birch_forest', 'dark_forest', 'pale_garden', 'swamp', 'mangrove_swamp', 'river', 'beach', 'mushroom_fields', 'meadow', 'cherry_grove'],
  warm: ['desert', 'savanna', 'savanna_plateau', 'windswept_savanna', 'jungle', 'sparse_jungle', 'bamboo_jungle', 'badlands', 'eroded_badlands', 'wooded_badlands'],
  ocean: ['ocean', 'deep_ocean', 'warm_ocean', 'lukewarm_ocean', 'deep_lukewarm_ocean', 'cold_ocean', 'deep_cold_ocean', 'frozen_ocean', 'deep_frozen_ocean'],
  cave: ['dripstone_caves', 'lush_caves', 'deep_dark'],
  nether: ['nether_wastes', 'crimson_forest', 'warped_forest', 'soul_sand_valley', 'basalt_deltas'],
  end: ['the_end', 'small_end_islands', 'end_midlands', 'end_highlands', 'end_barrens']
}

const GROUP_OF = new Map(Object.entries(GROUPS).flatMap(([group, ids]) => ids.map((id) => [`minecraft:${id}`, group])))

/** A biome's climate group, such as 'snowy' for minecraft:ice_spikes; 'other' if unknown. */
export function biomeGroup (id) {
  return GROUP_OF.get(id) ?? 'other'
}

/** An id in words: "minecraft:old_growth_pine_taiga" as "Old Growth Pine Taiga". */
export function words (id) {
  const bare = String(id).slice(String(id).indexOf(':') + 1).split('/').pop()
  return bare.split('_').filter(Boolean).map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ')
}

/** The bare name of an id, for messages.yml keys: "minecraft:ice_spikes" as "ice_spikes". */
export const bare = (id) => String(id).slice(String(id).indexOf(':') + 1)
