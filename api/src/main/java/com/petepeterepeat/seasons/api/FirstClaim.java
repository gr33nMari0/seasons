// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;

/**
 * A season first and who claimed it (since 1.5).
 *
 * @param key what was reached, such as {@code advancement:minecraft:story/mine_stone}, {@code
 *     nether}, {@code end}, {@code dragon} or {@code item:minecraft:diamond}
 * @param label how the announcement named it, such as {@code Stone Age}
 */
public record FirstClaim(String key, String label, PlayerName player, Instant at) {}
