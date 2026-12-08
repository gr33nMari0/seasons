// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.message;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a translation against English (M15): every key exists in English, and each line keeps
 * English's placeholders and click and hover tags, so a translated line can't lose a player's name
 * or a command. A line that fails is left out, and English shows instead; a missing line is fine.
 */
public final class Translations {
  /** A tag's name: {@code <name>}, {@code </gray>}, {@code <click:run_command:'...'>}. */
  private static final Pattern TAG = Pattern.compile("<(/?)([a-z_#!][a-z0-9_]*)(:[^<>]*)?>");

  private Translations() {}

  /** What's wrong with a translation file, one line each; empty if nothing. */
  public static List<String> check(
      String file, Map<String, String> english, Map<String, String> translated) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, String> line : new java.util.TreeMap<>(translated).entrySet()) {
      String key = line.getKey();
      if (!english.containsKey(key)) {
        out.add(file + ": " + key + " isn't a line of messages.yml; left out");
      } else if (!matches(english.get(key), line.getValue())) {
        out.add(
            file
                + ": "
                + key
                + " has placeholders or links "
                + names(line.getValue())
                + ", English has "
                + names(english.get(key))
                + "; English is shown");
      }
    }
    return out;
  }

  /** How much of English a translation covers, as a whole percentage. */
  public static int coverage(Map<String, String> english, Map<String, String> translated) {
    if (english.isEmpty()) {
      return 100;
    }
    long covered = english.keySet().stream().filter(translated::containsKey).count();
    return (int) (100 * covered / english.size());
  }

  /** Whether a translated line keeps English's placeholders, clicks and hovers. */
  public static boolean matches(String english, String translated) {
    return names(english).equals(names(translated));
  }

  /**
   * The tags that matter: placeholders (any tag MiniMessage doesn't style with) and clicks and
   * hovers with what they run. Colours and styles may differ between languages.
   */
  static Set<String> names(String template) {
    Set<String> out = new TreeSet<>();
    Matcher m = TAG.matcher(template);
    while (m.find()) {
      if (!m.group(1).isEmpty()) {
        continue;
      }
      String name = m.group(2);
      if (name.equals("click") || name.equals("hover")) {
        out.add(m.group());
      } else if (!STYLES.contains(name) && !name.startsWith("#")) {
        out.add("<" + name + ">");
      }
    }
    return out;
  }

  private static final Set<String> STYLES =
      Set.of(
          "black",
          "dark_blue",
          "dark_green",
          "dark_aqua",
          "dark_red",
          "dark_purple",
          "gold",
          "gray",
          "grey",
          "dark_gray",
          "dark_grey",
          "blue",
          "green",
          "aqua",
          "red",
          "light_purple",
          "yellow",
          "white",
          "bold",
          "b",
          "italic",
          "i",
          "em",
          "underlined",
          "u",
          "strikethrough",
          "st",
          "obfuscated",
          "obf",
          "reset",
          "newline",
          "br",
          "color",
          "colour",
          "c",
          "gradient",
          "rainbow",
          "font",
          "lang",
          "key",
          "insertion",
          "transition",
          "shadow",
          "pride",
          "sprite",
          "head",
          "score",
          "selector",
          "nbt");
}
