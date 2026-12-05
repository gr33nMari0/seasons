// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

/**
 * When a zone unlocks by itself, or Homecoming happens. The manual command always works as well,
 * whatever the condition.
 */
public sealed interface UnlockCondition {
  /** Whether the condition holds, given what has happened this season. */
  boolean met(Facts facts);

  /**
   * What has happened this season.
   *
   * @param launchedAt when the season launched, if it did
   * @param homecoming whether Homecoming has happened
   * @param dragonKilledAt when the dragon was first killed this season, if Seasons knows
   * @param playersReachedEnd how many players have arrived in the End this season
   */
  record Facts(
      Instant now,
      Optional<Instant> launchedAt,
      boolean homecoming,
      boolean dragonKilled,
      Optional<Instant> dragonKilledAt,
      int playersReachedEnd) {}

  /**
   * Only an admin's command: {@code /season unlock homecoming} or {@code /season unlock <zone>}.
   */
  record Manual() implements UnlockCondition {
    @Override
    public boolean met(Facts facts) {
      return false;
    }
  }

  /** With Homecoming, the default for a zone. */
  record Homecoming() implements UnlockCondition {
    @Override
    public boolean met(Facts facts) {
      return facts.homecoming();
    }
  }

  /** At a fixed time, such as {@code date: 2027-01-10T19:00+11:00}. */
  record At(ZonedDateTime time) implements UnlockCondition {
    @Override
    public boolean met(Facts facts) {
      return !facts.now().isBefore(time.toInstant());
    }
  }

  /** A while after launch, such as {@code after: 21d}. */
  record After(Duration after) implements UnlockCondition {
    @Override
    public boolean met(Facts facts) {
      return facts.launchedAt().map(at -> !facts.now().isBefore(at.plus(after))).orElse(false);
    }
  }

  /**
   * Once anyone has killed the ender dragon this season, and {@code after} has gone by since, such
   * as {@code dragonKilled: 15m}. A kill Seasons knows of but not when counts as long ago.
   */
  record DragonKilled(Duration after) implements UnlockCondition {
    public DragonKilled {
      if (after.isNegative()) {
        throw new IllegalArgumentException("a wait after the dragon can't be negative");
      }
    }

    /** As soon as the dragon is killed. */
    public DragonKilled() {
      this(Duration.ZERO);
    }

    @Override
    public boolean met(Facts facts) {
      return facts.dragonKilled()
          && facts.dragonKilledAt().map(at -> !facts.now().isBefore(at.plus(after))).orElse(true);
    }
  }

  /** Once this many players have arrived in the End this season. */
  record PlayersReachedEnd(int players) implements UnlockCondition {
    @Override
    public boolean met(Facts facts) {
      return facts.playersReachedEnd() >= players;
    }
  }

  /** Once any of these holds. */
  record Any(List<UnlockCondition> any) implements UnlockCondition {
    public Any {
      any = List.copyOf(any);
    }

    @Override
    public boolean met(Facts facts) {
      return any.stream().anyMatch(c -> c.met(facts));
    }
  }

  /** Once all of these hold. */
  record All(List<UnlockCondition> all) implements UnlockCondition {
    public All {
      all = List.copyOf(all);
    }

    @Override
    public boolean met(Facts facts) {
      return all.stream().allMatch(c -> c.met(facts));
    }
  }

  /**
   * When the condition will come true by time alone, given what has happened, if it isn't true yet
   * and nothing else has to happen first: for a countdown players can watch.
   */
  default Optional<Due> due(Facts facts) {
    if (met(facts)) {
      return Optional.empty();
    }
    return switch (this) {
      case At at -> Optional.of(new Due(Optional.empty(), at.time().toInstant()));
      case After after ->
          facts.launchedAt().map(l -> new Due(Optional.of(l), l.plus(after.after())));
      case DragonKilled dragon ->
          facts.dragonKilled()
              ? facts.dragonKilledAt().map(k -> new Due(Optional.of(k), k.plus(dragon.after())))
              : Optional.empty();
      case Any any ->
          any.any().stream()
              .flatMap(c -> c.due(facts).stream())
              .min(java.util.Comparator.comparing(Due::at));
      case All all -> {
        List<Due> waits = new java.util.ArrayList<>();
        for (UnlockCondition part : all.all()) {
          if (part.met(facts)) {
            continue;
          }
          Optional<Due> due = part.due(facts);
          if (due.isEmpty()) {
            yield Optional.empty();
          }
          waits.add(due.get());
        }
        yield waits.stream().max(java.util.Comparator.comparing(Due::at));
      }
      default -> Optional.empty();
    };
  }

  /**
   * When a condition comes true by itself.
   *
   * @param from when the wait began, if it has a beginning, such as the dragon's death
   */
  record Due(Optional<Instant> from, Instant at) {}

  /** The first date this condition names, if it names one, for telling players when. */
  default Optional<ZonedDateTime> firstDate() {
    return switch (this) {
      case At at -> Optional.of(at.time());
      case Any any -> any.any().stream().flatMap(c -> c.firstDate().stream()).findFirst();
      case All all -> all.all().stream().flatMap(c -> c.firstDate().stream()).findFirst();
      default -> Optional.empty();
    };
  }
}
