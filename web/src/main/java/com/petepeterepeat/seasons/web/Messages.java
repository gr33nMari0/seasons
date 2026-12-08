// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.ConfigurationNode;

/**
 * {@code plugins/SeasonsWeb/messages.yml}: every line players see, by dotted key, in MiniMessage.
 * Placeholders are always filled in as plain text, never parsed.
 */
final class Messages {
  /** The pseudo-locale (M15): English accented and lengthened, for tests and clipping. */
  static final String PSEUDO = "en_xa";

  private final Map<String, String> lines;

  /** The dashboard's lines in other languages, by locale then key (M15). */
  private final Map<String, Map<String, String>> translations;

  private Messages(Map<String, String> lines, Map<String, Map<String, String>> translations) {
    this.lines = Map.copyOf(lines);
    this.translations = Map.copyOf(translations);
  }

  static Messages load(Path folder) throws ConfigurateException {
    Map<String, String> lines = new HashMap<>();
    flatten("", SettingsFile.loadMerged(folder, SettingsFile.MESSAGES), lines);
    Map<String, String> english = new HashMap<>();
    flatten("", SettingsFile.bundledNode(SettingsFile.MESSAGES), english);
    // A line the server changed is shown as written in every language.
    java.util.Set<String> changed = new java.util.HashSet<>();
    lines.forEach((k, v) -> {
      if (!v.equals(english.get(k))) {
        changed.add(k);
      }
    });
    Map<String, Map<String, String>> translations = new HashMap<>();
    Path lang = folder.resolve("lang");
    if (java.nio.file.Files.isDirectory(lang)) {
      try (var files = java.nio.file.Files.list(lang)) {
        for (Path one : files.sorted().toList()) {
          String name = one.getFileName().toString();
          if (!name.endsWith(".yml")) {
            continue;
          }
          Map<String, String> read = new HashMap<>();
          flatten(
              "",
              org.spongepowered.configurate.yaml.YamlConfigurationLoader.builder()
                  .path(one)
                  .build()
                  .load(),
              read);
          Map<String, String> usable = new HashMap<>();
          read.forEach((k, v) -> {
            if (english.containsKey(k) && !changed.contains(k) && same(english.get(k), v)) {
              usable.put(k, v);
            }
          });
          translations.put(
              name.substring(0, name.length() - 4).toLowerCase(java.util.Locale.ROOT), usable);
        }
      } catch (java.io.IOException e) {
        throw new ConfigurateException(e);
      }
    }
    Map<String, String> pseudo = new HashMap<>();
    lines.forEach((k, v) -> {
      if (!changed.contains(k)) {
        pseudo.put(k, pseudo(v));
      }
    });
    translations.putIfAbsent(PSEUDO, pseudo);
    return new Messages(lines, translations);
  }

  /** Whether a translated line keeps English's placeholders. */
  private static boolean same(String english, String translated) {
    return placeholders(english).equals(placeholders(translated));
  }

  private static java.util.Set<String> placeholders(String line) {
    java.util.Set<String> out = new java.util.TreeSet<>();
    java.util.regex.Matcher m =
        java.util.regex.Pattern.compile("<([a-z][a-z0-9_-]*)>").matcher(line);
    while (m.find()) {
      out.add(m.group(1));
    }
    return out;
  }

  /** A line in the pseudo-locale: letters accented, tags kept, a third longer. */
  static String pseudo(String line) {
    String plain = "aceinosuyACEINOSUY";
    String accented = "áçéîñöšüýÁÇÉÎÑÖŠÜÝ";
    StringBuilder out = new StringBuilder();
    int depth = 0;
    int letters = 0;
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (c == '<') {
        depth++;
      }
      if (depth > 0) {
        out.append(c);
        if (c == '>') {
          depth--;
        }
        continue;
      }
      int at = plain.indexOf(c);
      out.append(at >= 0 ? accented.charAt(at) : c);
      if (Character.isLetter(c)) {
        letters++;
      }
    }
    return letters == 0 ? line : "⟦" + out + " " + "~".repeat(Math.max(1, letters / 3)) + "⟧";
  }

  /**
   * Every line under a key in a reader's language (M15): their locale's, then another of the same
   * language, then the server's, line by line.
   */
  Map<String, String> section(String prefix, String locale) {
    Map<String, String> out = section(prefix);
    String wanted = locale.toLowerCase(java.util.Locale.ROOT).replace('-', '_');
    Map<String, String> chosen = translations.get(wanted);
    if (chosen == null && !wanted.isEmpty()) {
      String language = wanted.contains("_") ? wanted.substring(0, wanted.indexOf('_')) : wanted;
      chosen =
          translations.entrySet().stream()
              .filter(e -> !e.getKey().equals(PSEUDO))
              .filter(e -> e.getKey().startsWith(language + "_") || e.getKey().equals(language))
              .sorted(Map.Entry.comparingByKey())
              .map(Map.Entry::getValue)
              .findFirst()
              .orElse(null);
    }
    if (chosen != null) {
      chosen.forEach((k, v) -> {
        if (k.startsWith(prefix + ".")) {
          out.put(k.substring(prefix.length() + 1), v);
        }
      });
    }
    return out;
  }

  /** The languages the dashboard can be shown in besides the server's own. */
  java.util.Set<String> locales() {
    return translations.keySet();
  }

  private static void flatten(String prefix, ConfigurationNode node, Map<String, String> into) {
    if (node.isMap()) {
      node.childrenMap()
          .forEach((key, child) ->
              flatten(prefix.isEmpty() ? key.toString() : prefix + "." + key, child, into));
    } else if (node.rawScalar() instanceof String text) {
      into.put(prefix, text);
    }
  }

  /**
   * A plain-text piece placed inside another line, such as a device's name or "10 min ago": the
   * key's text with each {@code <name>} replaced by its value. Never parsed as formatting, so these
   * pieces carry no tags.
   *
   * @param pairs placeholder names and values, alternating
   */
  String text(String key, String... pairs) {
    String out = get(key);
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      out = out.replace("<" + pairs[i] + ">", pairs[i + 1]);
    }
    return out;
  }

  /** Every line under a key, by the rest of its key, such as {@code feed.join} under dashboard. */
  Map<String, String> section(String prefix) {
    Map<String, String> out = new java.util.TreeMap<>();
    lines.forEach((k, v) -> {
      if (k.startsWith(prefix + ".")) {
        out.put(k.substring(prefix.length() + 1), v);
      }
    });
    return out;
  }

  /** The line for a key, or the key itself if messages.yml lost it. */
  String get(String key) {
    return lines.getOrDefault(key, key);
  }
}
