// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.Optional;

/**
 * A live cell (since 1.12): a cell of the season being played that shows its owner as they are now.
 * Only what its plaque in the Hall says, by the same privacy: never their gear, what they carry, or
 * where they are.
 *
 * @param season the season being played
 * @param gallery the gallery's id
 * @param cell the cell's id
 * @param owner whose cell it is
 * @param status {@code online}, {@code away} (vanished, in locked land or hiding), {@code seen}
 *     (offline, with {@code lastSeen}), or {@code none} where the plaque says nothing
 * @param lastSeen when an offline owner was last seen, with {@code seen}
 */
public record LiveCell(
    int season,
    String gallery,
    String cell,
    PlayerName owner,
    String status,
    Optional<Instant> lastSeen) {}
