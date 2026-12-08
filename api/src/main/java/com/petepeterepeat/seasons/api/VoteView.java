// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A group vote (since 1.10): {@code end}, {@code homecoming}, {@code spawn} (the picker) or {@code
 * custom}. A passed vote offers its command to an admin; it never runs it.
 *
 * @param options what can be chosen, in order
 * @param counts each option's votes
 * @param voters who voted, by name, only when ballots are open
 * @param passed once closed: whether it met its quorum with a winner
 * @param command what a passed vote offers an admin to run, such as {@code /season schedule end …}
 * @param yours the viewer's own choice, if any
 */
public record VoteView(
    String id,
    String kind,
    String question,
    List<String> options,
    Map<String, Integer> counts,
    int ballots,
    int quorum,
    Instant deadline,
    boolean anonymous,
    List<String> voters,
    boolean closed,
    Optional<String> winner,
    boolean passed,
    Optional<String> command,
    Optional<String> yours) {
  public VoteView {
    options = List.copyOf(options);
    counts = Map.copyOf(counts);
    voters = List.copyOf(voters);
  }
}
