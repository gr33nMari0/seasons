// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.petepeterepeat.seasons.core.port.Statistics;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What players are ranked by (M14): ranked dealing, gallery ordering, showcases and the Hall's
 * displays all use it, as the dashboard's leaderboards do.
 *
 * @param id as written, such as {@code play-time}, {@code mined:diamond_ore} or {@code firsts}
 * @param kind where its numbers come from
 * @param stat the statistic it reads: a General-tab id or name for {@link Kind#GENERAL}, a {@code
 *     seasons:} count for {@link Kind#COUNT}, {@code kind:namespace:key} for {@link Kind#TYPED};
 *     empty for the rest
 */
public record Measure(String id, Kind kind, String stat) {
  /** Where a measure's numbers come from. */
  public enum Kind {
    /** The General tab: play time, deaths, travelled, mob kills or any statistic id. */
    GENERAL,
    /** Seasons' own counts, the season card's: diamonds, ancient debris, blocks placed, mined. */
    COUNT,
    /** A typed statistic: a block mined, an item used, a mob killed. */
    TYPED,
    /** Season firsts claimed. */
    FIRSTS,
    /** Awards won. */
    AWARDS,
    /** Advancements completed. */
    ADVANCEMENTS,
    /** One for each player, for a counter of players. */
    PLAYERS
  }

  /** Which seasons a measure covers. */
  public sealed interface Span {
    /** The season being played. */
    record This() implements Span {}

    /** Every season: the game's own totals. */
    record All() implements Span {}

    /** A finished season. */
    record Past(int season) implements Span {}

    /** {@code this}, {@code all} or a season number. */
    static Optional<Span> of(String text) {
      String t = text.strip().toLowerCase(Locale.ROOT);
      return switch (t) {
        case "", "this" -> Optional.of(new This());
        case "all" -> Optional.of(new All());
        default -> {
          try {
            int n = Integer.parseInt(t);
            yield n >= 1 ? Optional.of(new Past(n)) : Optional.empty();
          } catch (NumberFormatException e) {
            yield Optional.empty();
          }
        }
      };
    }

    /** As written in a file or a command. */
    default String id() {
      return switch (this) {
        case This t -> "this";
        case All a -> "all";
        case Past p -> Integer.toString(p.season());
      };
    }
  }

  /** The General-tab measures by name. */
  private static final List<String> GENERAL_NAMES =
      List.of("play-time", "deaths", "travelled", "distance", "mob-kills");

  /**
   * A measure as written: {@code play-time}, {@code deaths}, {@code travelled}, {@code mob-kills},
   * a General-tab id such as {@code minecraft:jump}; {@code diamonds}, {@code debris}, {@code
   * blocks-placed}, {@code blocks-mined}; a typed statistic {@code <kind>:<key>} such as {@code
   * mined:diamond_ore} or {@code killed:minecraft:zombie}; {@code firsts}, {@code awards}, {@code
   * advancements} or {@code players}. Empty for anything else.
   */
  public static Optional<Measure> parse(String text) {
    String t = text.strip().toLowerCase(Locale.ROOT);
    if (GENERAL_NAMES.contains(t)) {
      return Optional.of(new Measure(t, Kind.GENERAL, t));
    }
    switch (t) {
      case "diamonds" -> {
        return Optional.of(new Measure(t, Kind.COUNT, Statistics.DIAMONDS_MINED));
      }
      case "debris" -> {
        return Optional.of(new Measure(t, Kind.COUNT, Statistics.DEBRIS_MINED));
      }
      case "blocks-placed" -> {
        return Optional.of(new Measure(t, Kind.COUNT, Statistics.BLOCKS_PLACED));
      }
      case "blocks-mined" -> {
        return Optional.of(new Measure(t, Kind.COUNT, Statistics.BLOCKS_MINED));
      }
      case "firsts" -> {
        return Optional.of(new Measure(t, Kind.FIRSTS, ""));
      }
      case "awards" -> {
        return Optional.of(new Measure(t, Kind.AWARDS, ""));
      }
      case "advancements" -> {
        return Optional.of(new Measure(t, Kind.ADVANCEMENTS, ""));
      }
      case "players" -> {
        return Optional.of(new Measure(t, Kind.PLAYERS, ""));
      }
      default -> {}
    }
    int colon = t.indexOf(':');
    if (colon > 0) {
      String kind = t.substring(0, colon);
      String key = t.substring(colon + 1);
      if (kind.equals("minecraft")) {
        return key.matches("[a-z0-9_./-]+")
            ? Optional.of(new Measure(t, Kind.GENERAL, t))
            : Optional.empty();
      }
      if (Statistics.TYPED_KINDS.contains(kind) && key.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")) {
        String namespaced = key.contains(":") ? key : "minecraft:" + key;
        return Optional.of(new Measure(t, Kind.TYPED, kind + ":" + namespaced));
      }
    }
    return Optional.empty();
  }

  /**
   * Whether a span can be shown for this measure: typed and advancements only this season or all.
   */
  public boolean covers(Span span) {
    return !(span instanceof Span.Past)
        || (kind != Kind.TYPED && kind != Kind.ADVANCEMENTS && kind != Kind.PLAYERS);
  }

  /** For a typed measure, the statistic's kind, such as {@code mined}. */
  public String typedKind() {
    return stat.substring(0, stat.indexOf(':'));
  }

  /** For a typed measure, the block, item or entity, such as {@code minecraft:diamond_ore}. */
  public String typedKey() {
    return stat.substring(stat.indexOf(':') + 1);
  }
}
