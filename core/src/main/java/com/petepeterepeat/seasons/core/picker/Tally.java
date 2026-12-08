// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Counting ballots (M13), for the picker's rounds and every other vote: one person one vote, or
 * ranked choice. A tie is never broken here: it goes to a runoff or a moderator.
 */
public final class Tally {
  private Tally() {}

  /** How ballots count. */
  public enum Method {
    /** Each ballot's first choice is one vote. */
    ONE_VOTE,
    /**
     * Ranked choice: the last choice is dropped and its ballots move on until one has a majority.
     */
    RANKED;

    public String id() {
      return this == ONE_VOTE ? "one-vote" : "ranked";
    }

    public static Optional<Method> of(String id) {
      return switch (id) {
        case "one-vote", "one", "plurality" -> Optional.of(ONE_VOTE);
        case "ranked", "ranked-choice" -> Optional.of(RANKED);
        default -> Optional.empty();
      };
    }
  }

  /** One choice and its votes, in the first count. */
  public record Count(String choice, int votes) {}

  /**
   * What counting found.
   *
   * @param counts each choice's first-choice votes, most first, then in the candidates' order
   * @param leaders the choices with the most votes at the end of counting: one is a winner, more
   *     are a tie
   * @param ballots how many ballots were counted
   */
  public record Outcome(List<Count> counts, List<String> leaders, int ballots) {
    public Outcome {
      counts = List.copyOf(counts);
      leaders = List.copyOf(leaders);
    }

    public Optional<String> winner() {
      return leaders.size() == 1 ? Optional.of(leaders.getFirst()) : Optional.empty();
    }

    public boolean tie() {
      return leaders.size() > 1;
    }

    /**
     * The best {@code places} choices for a shortlist, with every choice tied at the last place
     * included, so a shortlist never drops someone level with one it keeps. Choices with no votes
     * never go through.
     */
    public List<String> top(int places) {
      List<String> out = new ArrayList<>();
      int last = -1;
      for (Count count : counts) {
        if (count.votes() == 0) {
          break;
        }
        if (out.size() >= places && count.votes() != last) {
          break;
        }
        out.add(count.choice());
        last = count.votes();
      }
      return out;
    }

    public int votes(String choice) {
      return counts.stream().filter(c -> c.choice().equals(choice)).mapToInt(Count::votes).sum();
    }
  }

  /**
   * Counts ballots, each a list of choices best first; choices not among {@code candidates} are
   * ignored. With {@link Method#ONE_VOTE} only each ballot's first choice counts.
   */
  public static Outcome count(Method method, List<String> candidates, List<List<String>> ballots) {
    Set<String> allowed = new HashSet<>(candidates);
    List<List<String>> valid = new ArrayList<>();
    for (List<String> ballot : ballots) {
      List<String> kept = new ArrayList<>();
      for (String choice : ballot) {
        if (allowed.contains(choice) && !kept.contains(choice)) {
          kept.add(choice);
        }
      }
      if (!kept.isEmpty()) {
        valid.add(method == Method.ONE_VOTE ? List.of(kept.getFirst()) : kept);
      }
    }
    Map<String, Integer> first = firstChoices(candidates, valid, Set.of());
    List<Count> counts = sorted(candidates, first);
    if (valid.isEmpty()) {
      return new Outcome(counts, List.of(), 0);
    }
    if (method == Method.ONE_VOTE) {
      return new Outcome(counts, leaders(first), valid.size());
    }
    Set<String> out = new HashSet<>();
    while (true) {
      Map<String, Integer> round = firstChoices(candidates, valid, out);
      int total = round.values().stream().mapToInt(Integer::intValue).sum();
      List<String> top = leaders(round);
      if (total == 0) {
        return new Outcome(counts, List.of(), valid.size());
      }
      if (round.getOrDefault(top.getFirst(), 0) * 2 > total || round.size() <= top.size()) {
        return new Outcome(counts, top, valid.size());
      }
      int least = round.values().stream().mapToInt(Integer::intValue).min().orElse(0);
      List<String> lowest =
          round.entrySet().stream()
              .filter(e -> e.getValue() == least)
              .map(Map.Entry::getKey)
              .toList();
      if (lowest.size() == round.size()) {
        return new Outcome(counts, List.copyOf(round.keySet()), valid.size());
      }
      out.addAll(lowest);
    }
  }

  /** Each standing choice's votes from the ballots' best standing choice. */
  private static Map<String, Integer> firstChoices(
      List<String> candidates, List<List<String>> ballots, Set<String> out) {
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (String c : candidates) {
      if (!out.contains(c)) {
        counts.put(c, 0);
      }
    }
    for (List<String> ballot : ballots) {
      for (String choice : ballot) {
        if (!out.contains(choice)) {
          counts.merge(choice, 1, Integer::sum);
          break;
        }
      }
    }
    return counts;
  }

  private static List<String> leaders(Map<String, Integer> counts) {
    int most = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    if (most == 0) {
      return List.of();
    }
    return counts.entrySet().stream()
        .filter(e -> e.getValue() == most)
        .map(Map.Entry::getKey)
        .toList();
  }

  private static List<Count> sorted(List<String> candidates, Map<String, Integer> counts) {
    List<Count> out = new ArrayList<>();
    for (String c : candidates) {
      out.add(new Count(c, counts.getOrDefault(c, 0)));
    }
    out.sort(Comparator.comparingInt(Count::votes).reversed());
    return out;
  }
}
