// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

/**
 * A player's own choices for their live cell (since 1.12), as {@code /hof privacy} shows them: each
 * part they show, and whether the server lets it show at all. A player can turn a part down, and
 * back up to what the server allows, never above it.
 *
 * @param figure their gear on their live figure
 * @param inventory what they carry, in the live view
 * @param online whether their plaque says online or when they were last seen
 * @param figureAllowed whether the server shows anyone's gear
 * @param inventoryAllowed whether the server shows anyone's live view
 * @param onlineAllowed whether the server shows anyone's online status
 */
public record LivePrivacy(
    boolean figure,
    boolean inventory,
    boolean online,
    boolean figureAllowed,
    boolean inventoryAllowed,
    boolean onlineAllowed) {}
