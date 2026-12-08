// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.reach;

import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.UpcomingView;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.season.HumanTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What each {@code %seasons_...%} placeholder says (M15), worked out from {@link SeasonFacts}
 * alone, so any thread may ask as often as it likes. Plain text in the server's language: a
 * placeholder doesn't know who reads it. Anything unknown or not shown is empty, never an error.
 *
 * <p>Privacy: nothing gives where anyone is ({@code %seasons_zone%} only with {@code
 * placeholders.playerZone}); a player hidden from the leaderboards has no {@code stat} or {@code
 * rank} and is left out of {@code top}.
 */
public final class SeasonPlaceholders {
  private static final Pattern ZONE_OPENS = Pattern.compile("zone_(.+)_opens_in");
  private static final Pattern FIRST = Pattern.compile("first_(.+)");
  private static final Pattern STAT = Pattern.compile("(stat|rank)_(.+)");
  private static final Pattern TOP = Pattern.compile("top_(.+)_(\\d{1,3})_(name|value)");

  private final Supplier<SeasonFacts> facts;
  private final Supplier<Messages> messages;
  private final BooleanSupplier playerZone;
  private final Supplier<Set<String>> measures;
  private final Clock clock;
  private final Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();

  public SeasonPlaceholders(
      Supplier<SeasonFacts> facts,
      Supplier<Messages> messages,
      BooleanSupplier playerZone,
      Supplier<Set<String>> measures,
      Clock clock) {
    this.facts = facts;
    this.messages = messages;
    this.playerZone = playerZone;
    this.measures = measures;
    this.clock = clock;
  }

  /**
   * A placeholder's text, without its {@code %seasons_} and {@code %}.
   *
   * @param player who it's for, if anyone
   * @param params such as {@code end_in} or {@code top_play-time_1_name}
   */
  public String answer(Optional<UUID> player, String params) {
    try {
      return answered(player, params).orElse("");
    } catch (RuntimeException e) {
      return "";
    }
  }

  private Optional<String> answered(Optional<UUID> player, String params) {
    SeasonFacts now = facts.get();
    Optional<SeasonView> season = now.season();
    Optional<SeasonFacts.Player> me = player.map(now.players()::get);
    switch (params) {
      case "season" -> {
        return season.map(s -> Integer.toString(s.season()));
      }
      case "phase" -> {
        return Optional.of(now.phase());
      }
      case "stage" -> {
        return season.flatMap(SeasonView::stage);
      }
      case "days" -> {
        return season
            .flatMap(SeasonView::launchedAt)
            .map(at -> Long.toString(Duration.between(at, clock.instant()).toDays() + 1));
      }
      case "end_in" -> {
        return season.flatMap(s -> s.countdownEndsAt().or(s::plannedEnd)).flatMap(this::in);
      }
      case "homecoming_in" -> {
        return season
            .filter(s -> s.homecomingAt().isEmpty())
            .flatMap(SeasonView::plannedHomecoming)
            .flatMap(this::in);
      }
      case "next" -> {
        return next(season).map(n -> nextText(n));
      }
      case "next_in" -> {
        return next(season).flatMap(UpcomingView::at).flatMap(this::in);
      }
      case "firsts_claimed" -> {
        return season.map(s -> Integer.toString(now.firsts().size()));
      }
      case "cell" -> {
        return me.flatMap(SeasonFacts.Player::cell);
      }
      case "zone" -> {
        if (!playerZone.getAsBoolean()) {
          return Optional.empty();
        }
        return me.flatMap(p -> p.zones().stream().sorted().findFirst());
      }
      default -> {}
    }
    Matcher zone = ZONE_OPENS.matcher(params);
    if (zone.matches()) {
      return Optional.ofNullable(now.zones().get(zone.group(1)))
          .flatMap(at -> at)
          .flatMap(this::in);
    }
    Matcher top = TOP.matcher(params);
    if (top.matches()) {
      int n = Integer.parseInt(top.group(2));
      return board(now, top.group(1))
          .filter(b -> n >= 1 && n <= b.shown().size())
          .map(b -> b.shown().get(n - 1))
          .map(r -> top.group(3).equals("name") ? r.name() : r.text());
    }
    Matcher stat = STAT.matcher(params);
    if (stat.matches() && player.isPresent()) {
      return board(now, stat.group(2))
          .map(b -> b.everyone().get(player.get()))
          .filter(r -> !r.hidden())
          .map(r -> stat.group(1).equals("rank") ? Integer.toString(r.rank()) : r.text());
    }
    Matcher first = FIRST.matcher(params);
    if (first.matches()) {
      return season.map(s ->
          Optional.ofNullable(now.firsts().get(first.group(1)))
              .orElseGet(() -> messages.get().text("placeholders.unclaimed")));
    }
    return Optional.empty();
  }

  private Optional<SeasonFacts.Board> board(SeasonFacts now, String measure) {
    if (!measures.get().contains(measure)) {
      if (warned.add(measure)) {
        com.petepeterepeat.seasons.core.log.SeasonsLog.get()
            .info(
                "%seasons_..._{}%: {} isn't in placeholders.measures or used by the Hall, so it"
                    + " shows nothing",
                measure, measure);
      }
      return Optional.empty();
    }
    return Optional.ofNullable(now.boards().get(measure));
  }

  /** What's coming next in words: "Homecoming", "old world opens". */
  private String nextText(UpcomingView next) {
    String key = "placeholders.next." + next.kind();
    Messages m = messages.get();
    return m.has(key) ? m.text(key, "name", next.name()) : next.name();
  }

  private static Optional<UpcomingView> next(Optional<SeasonView> season) {
    return season.flatMap(s -> s.upcoming().stream().findFirst());
  }

  /** How long until a moment, in words; empty once it has passed. */
  private Optional<String> in(Instant at) {
    Duration left = Duration.between(clock.instant(), at);
    if (left.isNegative()) {
      return Optional.empty();
    }
    return Optional.of(HumanTime.roughly(messages.get(), left));
  }
}
