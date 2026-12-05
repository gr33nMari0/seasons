// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Something coming this season (since 1.8), as the game says it.
 *
 * @param kind {@code end}, {@code homecoming}, {@code zone} or {@code decorating}
 * @param target the zone or group id, or the kind
 * @param name a zone's name as players read it, such as {@code old world}; empty for the rest
 * @param when how it comes: {@code at} (a known time), {@code countdown} (one running now), {@code
 *     dragon} (when the dragon falls, or {@code after} it), {@code players-in-end}, {@code manual},
 *     {@code homecoming}, {@code before-end} ({@code after} before an end not planned yet), {@code
 *     open} (the decorating window, now) or {@code none} (no end planned)
 * @param at when, for {@code at} and {@code countdown}
 * @param from when the wait began, for a bar's fill
 * @param after the wait after the dragon, or before the end
 * @param players how many must reach the End, for {@code players-in-end}
 */
public record UpcomingView(
    String kind,
    String target,
    String name,
    String when,
    Optional<Instant> at,
    Optional<Instant> from,
    Optional<Duration> after,
    int players) {}
