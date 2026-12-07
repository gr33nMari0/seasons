// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.RecapView;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.hall.SeasonCard;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.season.Awards;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * A player's recap of a finished season (M12): cards picked by fixed rules from the summaries, with
 * the words in messages.yml, so the book, the dashboard and the preview image say the same. Every
 * card is a number from a summary. A recap never says last place: a placing is shown only in the
 * top half, and a change only when it is large.
 */
public final class Recaps {
  /** At most this many placings, changes and bests each. */
  static final int TOP = 3;

  /** A change smaller than this, as a share, isn't worth a card. */
  static final double CHANGE = 0.25;

  /** Firsts named one by one; the rest are counted. */
  static final int FIRSTS_NAMED = 4;

  /** Figures a placing may be about; deaths are never boasted of. */
  static final List<String> PLACINGS =
      SeasonFigures.FIGURES.stream().filter(f -> !Figures.FEWER_IS_BETTER.contains(f)).toList();

  private Recaps() {}

  /** A card with the message it was made from, for the book. */
  public record Entry(RecapView.Card card, Message message) {}

  /** A recap with its messages. */
  public record Recap(RecapView view, Message headline, List<Entry> entries) {}

  /**
   * A player's recap of a season, if they played it.
   *
   * @param all every summary, for the comparisons with earlier seasons and all-time records
   */
  public static Optional<Recap> of(
      SeasonFigures season, List<SeasonFigures> all, UUID player, Messages messages) {
    Optional<SeasonFigures.PlayerFigures> found = season.player(player);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    SeasonFigures.PlayerFigures me = found.get();
    String number = Integer.toString(season.season());
    List<Entry> entries = new ArrayList<>();
    Message headline;
    if (me.imported()) {
      headline =
          messages.get("recap.headline-imported", "season", number, "name", me.player().name());
    } else {
      long days = Math.max(1, Duration.between(me.firstSeen(), me.lastSeen()).toDays() + 1);
      headline =
          messages.get(
              "recap.headline",
              "season",
              number,
              "name",
              me.player().name(),
              "time",
              hours(messages, me.playTime()),
              "days",
              messages.text(days == 1 ? "recap.day" : "recap.days", "n", SeasonCard.group(days)),
              "deaths",
              SeasonCard.group(me.figure("deaths")));
    }
    entries.add(new Entry(card("season", headline), headline));

    if (!me.imported() && season.ranked() > 1) {
      int half = (season.ranked() + 1) / 2;
      List<String> placed =
          PLACINGS.stream()
              .filter(
                  f -> me.figure(f) > 0 && me.ranks().getOrDefault(f, Integer.MAX_VALUE) <= half)
              .sorted(Comparator.comparingInt((String f) -> me.ranks().getOrDefault(f, 0)))
              .limit(TOP)
              .toList();
      for (String figure : placed) {
        int rank = me.ranks().getOrDefault(figure, 0);
        Message m =
            messages.get(
                "recap.placing",
                "figure",
                capital(figureName(messages, figure)),
                "value",
                value(messages, figure, me.figure(figure)),
                "rank",
                ordinal(rank),
                "of",
                Integer.toString(season.ranked()));
        entries.add(
            new Entry(
                new RecapView.Card(
                    "placing",
                    Messages.plain(m),
                    Optional.of(figure),
                    OptionalLong.of(me.figure(figure)),
                    OptionalInt.of(rank),
                    season.ranked(),
                    OptionalLong.empty(),
                    OptionalInt.empty()),
                m));
      }
    }

    List<PlayerProfile.First> firsts = me.firsts();
    for (int i = 0; i < Math.min(FIRSTS_NAMED, firsts.size()); i++) {
      PlayerProfile.First first = firsts.get(i);
      Message m =
          messages.get(
              "recap.first",
              "what",
              Messages.plain(
                  com.petepeterepeat.seasons.core.season.FirstsTracker.what(
                      messages,
                      new com.petepeterepeat.seasons.core.season.SeasonFirst(
                          season.season(),
                          first.key(),
                          first.label(),
                          new com.petepeterepeat.seasons.core.port.PlayerId(player),
                          me.player().name(),
                          first.at()))),
              "day",
              Long.toString(day(season.firstSeen(), first.at())));
      entries.add(new Entry(card("first", m), m));
    }
    if (firsts.size() > FIRSTS_NAMED) {
      Message m =
          messages.get("recap.firsts-more", "n", Integer.toString(firsts.size() - FIRSTS_NAMED));
      entries.add(new Entry(card("first", m), m));
    }

    for (String award : me.awards()) {
      Message m = messages.get("recap.award", "award", Awards.name(messages, award));
      entries.add(new Entry(card("award", m), m));
    }

    Optional<SeasonFigures.PlayerFigures> before = Optional.empty();
    int beforeSeason = 0;
    for (SeasonFigures earlier : all) {
      if (earlier.season() >= season.season()) {
        continue;
      }
      Optional<SeasonFigures.PlayerFigures> them =
          earlier.player(player).filter(p -> !p.imported());
      if (them.isPresent()) {
        before = them;
        beforeSeason = earlier.season();
      }
    }
    if (!me.imported() && before.isPresent()) {
      SeasonFigures.PlayerFigures was = before.get();
      int previous = beforeSeason;
      List<String> changed =
          SeasonFigures.FIGURES.stream()
              .filter(f -> was.figure(f) > 0 && me.figure(f) > 0)
              .filter(f -> Math.abs(ratio(me.figure(f), was.figure(f)) - 1) >= CHANGE)
              .sorted(
                  Comparator.comparingDouble(
                      (String f) -> -Math.abs(Math.log(ratio(me.figure(f), was.figure(f))))))
              .limit(TOP)
              .toList();
      for (String figure : changed) {
        double r = ratio(me.figure(figure), was.figure(figure));
        String key =
            r >= 2 ? "recap.change-times" : r > 1 ? "recap.change-up" : "recap.change-down";
        String by =
            r >= 2
                ? String.format(java.util.Locale.ROOT, "%.1f", r).replace(".0", "")
                : Long.toString(Math.round(Math.abs(r - 1) * 100));
        Message m =
            messages.get(
                key,
                "figure",
                capital(figureName(messages, figure)),
                "value",
                value(messages, figure, me.figure(figure)),
                "before",
                value(messages, figure, was.figure(figure)),
                "by",
                by,
                "season",
                Integer.toString(previous));
        entries.add(
            new Entry(
                new RecapView.Card(
                    "change",
                    Messages.plain(m),
                    Optional.of(figure),
                    OptionalLong.of(me.figure(figure)),
                    OptionalInt.empty(),
                    0,
                    OptionalLong.of(was.figure(figure)),
                    OptionalInt.of(previous)),
                m));
      }
      // Personal bests: better than every earlier season of theirs.
      List<String> bests =
          PLACINGS.stream()
              .filter(f -> me.figure(f) > 0)
              .filter(f ->
                  all.stream()
                      .filter(s -> s.season() < season.season())
                      .flatMap(s -> s.player(player).stream())
                      .filter(p -> !p.imported())
                      .allMatch(p -> p.figure(f) < me.figure(f)))
              .filter(f -> !changed.contains(f))
              .limit(TOP)
              .toList();
      for (String figure : bests) {
        Message m =
            messages.get(
                "recap.best",
                "figure",
                figureName(messages, figure),
                "value",
                value(messages, figure, me.figure(figure)));
        entries.add(
            new Entry(
                new RecapView.Card(
                    "best",
                    Messages.plain(m),
                    Optional.of(figure),
                    OptionalLong.of(me.figure(figure)),
                    OptionalInt.empty(),
                    0,
                    OptionalLong.empty(),
                    OptionalInt.empty()),
                m));
      }
    }

    // Server records: the most anyone has done in one season, up to this one.
    if (!me.imported() && all.stream().filter(s -> s.season() <= season.season()).count() > 1) {
      int shown = 0;
      for (String figure : PLACINGS) {
        long mine = me.figure(figure);
        if (mine <= 0 || shown >= TOP) {
          continue;
        }
        boolean record =
            all.stream()
                .filter(s -> s.season() <= season.season())
                .flatMap(s -> s.players().stream())
                .filter(p -> !p.imported() && !p.player().id().equals(player))
                .allMatch(p -> p.figure(figure) < mine);
        if (record) {
          shown++;
          Message m =
              messages.get(
                  "recap.record",
                  "figure",
                  figureName(messages, figure),
                  "value",
                  value(messages, figure, mine));
          entries.add(
              new Entry(
                  new RecapView.Card(
                      "record",
                      Messages.plain(m),
                      Optional.of(figure),
                      OptionalLong.of(mine),
                      OptionalInt.empty(),
                      0,
                      OptionalLong.empty(),
                      OptionalInt.empty()),
                  m));
        }
      }
    }

    me.cell()
        .ifPresent(cell -> {
          Message m = messages.get("recap.cell", "cell", cell, "season", number);
          entries.add(new Entry(card("cell", m), m));
        });

    if (season.players().size() > 1) {
      Message m =
          messages.get(
              "recap.server",
              "players",
              Integer.toString(season.players().size()),
              "travelled",
              value(messages, "travelled", season.totals().getOrDefault("travelled", 0L)),
              "diamonds",
              SeasonCard.group(season.totals().getOrDefault("diamonds", 0L)),
              "time",
              hours(messages, season.totals().getOrDefault("play-time", 0L)));
      entries.add(new Entry(card("server", m), m));
    }

    RecapView view =
        new RecapView(
            me.player(),
            season.season(),
            me.recapHidden(),
            Messages.plain(headline),
            entries.stream().map(Entry::card).toList());
    return Optional.of(new Recap(view, headline, List.copyOf(entries)));
  }

  /** A one-line summary for the season card, such as "3rd furthest travelled · 2 firsts". */
  public static Optional<Message> cardLine(Recap recap, Messages messages) {
    List<String> parts = new ArrayList<>();
    recap.view().cards().stream()
        .filter(c -> c.kind().equals("placing"))
        .findFirst()
        .ifPresent(c ->
            parts.add(
                messages.text(
                    "recap.card-placing",
                    "rank",
                    ordinal(c.rank().orElse(0)),
                    "figure",
                    figureName(messages, c.figure().orElse("")))));
    long firsts = recap.view().cards().stream().filter(c -> c.kind().equals("first")).count();
    if (firsts > 0) {
      parts.add(
          messages.text(
              firsts == 1 ? "recap.card-first" : "recap.card-firsts", "n", Long.toString(firsts)));
    }
    long awards = recap.view().cards().stream().filter(c -> c.kind().equals("award")).count();
    if (awards > 0) {
      parts.add(
          messages.text(
              awards == 1 ? "recap.card-award" : "recap.card-awards", "n", Long.toString(awards)));
    }
    if (parts.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(messages.get("recap.card-line", "line", String.join(" · ", parts)));
  }

  /** The book a recap opens as: the headline, then a few cards a page. */
  public static List<List<Message>> pages(Recap recap, Messages messages) {
    List<List<Message>> pages = new ArrayList<>();
    List<Message> page = new ArrayList<>();
    page.add(messages.get("recap.book-title", "season", Integer.toString(recap.view().season())));
    page.add(recap.headline());
    pages.add(page);
    page = new ArrayList<>();
    for (Entry entry : recap.entries().subList(1, recap.entries().size())) {
      if (page.size() == 3) {
        pages.add(page);
        page = new ArrayList<>();
      }
      page.add(entry.message());
    }
    if (!page.isEmpty()) {
      pages.add(page);
    }
    List<Message> last = new ArrayList<>();
    last.add(
        messages.get(
            recap.view().hidden() ? "recap.book-private" : "recap.book-shared",
            "season",
            Integer.toString(recap.view().season())));
    pages.add(last);
    return pages;
  }

  /** A figure's name as recaps say it. */
  public static String figureName(Messages messages, String figure) {
    String key = "recap.figures." + figure;
    return messages.has(key) ? messages.text(key) : figure.replace('-', ' ');
  }

  /** A figure's value in its unit. */
  public static String value(Messages messages, String figure, long value) {
    return switch (figure) {
      case "play-time" -> hours(messages, value);
      case "travelled", "furthest" -> messages.text("card.blocks", "n", SeasonCard.group(value));
      case "damage-dealt" -> messages.text("recap.hearts", "n", SeasonCard.group(value));
      default -> SeasonCard.group(value);
    };
  }

  /** Seconds as hours, or minutes under an hour. */
  static String hours(Messages messages, long seconds) {
    return SeasonCard.time(messages, seconds * 20);
  }

  /** 1st, 2nd, 3rd, 4th, 11th, 21st. */
  public static String ordinal(int n) {
    int tens = n % 100;
    String suffix =
        tens >= 11 && tens <= 13
            ? "th"
            : switch (n % 10) {
              case 1 -> "st";
              case 2 -> "nd";
              case 3 -> "rd";
              default -> "th";
            };
    return n + suffix;
  }

  /** The text with its first letter a capital, for a figure that starts a sentence. */
  public static String capital(String text) {
    return text.isEmpty()
        ? text
        : text.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + text.substring(1);
  }

  private static double ratio(long now, long before) {
    return (double) now / (double) before;
  }

  private static long day(Instant start, Instant at) {
    return Math.max(1, Duration.between(start, at).toDays() + 1);
  }

  private static RecapView.Card card(String kind, Message message) {
    return RecapView.Card.of(kind, Messages.plain(message));
  }
}
