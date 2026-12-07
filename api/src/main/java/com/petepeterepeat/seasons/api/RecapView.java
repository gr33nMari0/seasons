// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * A player's recap of a finished season (since 1.9): a few cards picked by fixed rules from the
 * season's summary and the player's earlier seasons. Every card can be traced to a number; nothing
 * is invented.
 *
 * @param hidden the player keeps their recaps private ({@code /web recap private})
 * @param headline the season in one line, as the first card says it
 * @param cards in the order they're shown
 */
public record RecapView(
    PlayerName player, int season, boolean hidden, String headline, List<Card> cards) {
  public RecapView {
    cards = List.copyOf(cards);
  }

  /**
   * One card.
   *
   * @param kind {@code season}, {@code placing}, {@code first}, {@code award}, {@code change},
   *     {@code best}, {@code record}, {@code cell} or {@code server}
   * @param text what it says, as plain text
   * @param figure the figure it is about, one of {@link SeasonFigures#FIGURES}
   * @param value the figure's value this season, in its unit
   * @param rank the player's rank for it, 1 for the most
   * @param of how many were ranked
   * @param before the figure in the earlier season it compares with
   * @param beforeSeason that earlier season
   */
  public record Card(
      String kind,
      String text,
      Optional<String> figure,
      OptionalLong value,
      OptionalInt rank,
      int of,
      OptionalLong before,
      OptionalInt beforeSeason) {
    /** A card with only words. */
    public static Card of(String kind, String text) {
      return new Card(
          kind,
          text,
          Optional.empty(),
          OptionalLong.empty(),
          OptionalInt.empty(),
          0,
          OptionalLong.empty(),
          OptionalInt.empty());
    }
  }
}
