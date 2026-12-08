// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TallyTest {
  private static final List<String> PINS = List.of("p1", "p2", "p3");

  @Test
  void oneVoteCountsFirstChoicesAndATieHasNoWinner() {
    Tally.Outcome won =
        Tally.count(
            Tally.Method.ONE_VOTE,
            PINS,
            List.of(List.of("p2"), List.of("p2", "p1"), List.of("p1")));
    assertThat(won.winner()).contains("p2");
    assertThat(won.votes("p1")).isEqualTo(1);
    Tally.Outcome tied =
        Tally.count(Tally.Method.ONE_VOTE, PINS, List.of(List.of("p1"), List.of("p2")));
    assertThat(tied.tie()).isTrue();
    assertThat(tied.winner()).isEmpty();
  }

  @Test
  void rankedChoiceMovesTheLastPlacesBallotsOn() {
    // p3 is last; its ballot goes to p2, which then has a majority.
    Tally.Outcome outcome =
        Tally.count(
            Tally.Method.RANKED,
            PINS,
            List.of(
                List.of("p1"), List.of("p1"), List.of("p2"), List.of("p2"), List.of("p3", "p2")));
    assertThat(outcome.winner()).contains("p2");
    assertThat(outcome.votes("p1")).isEqualTo(2);
  }

  @Test
  void aShortlistKeepsEveryoneLevelWithItsLastPlaceAndNobodyWithoutVotes() {
    Tally.Outcome outcome =
        Tally.count(
            Tally.Method.ONE_VOTE,
            List.of("p1", "p2", "p3", "p4"),
            List.of(List.of("p1"), List.of("p1"), List.of("p2"), List.of("p3")));
    assertThat(outcome.top(2)).containsExactly("p1", "p2", "p3");
    assertThat(outcome.top(5)).doesNotContain("p4");
  }

  @Test
  void choicesNotOnTheBallotAreIgnored() {
    Tally.Outcome outcome =
        Tally.count(Tally.Method.ONE_VOTE, PINS, List.of(List.of("p9"), List.of("p3")));
    assertThat(outcome.ballots()).isEqualTo(1);
    assertThat(outcome.winner()).contains("p3");
  }
}
