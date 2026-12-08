// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.message;

import java.util.Map;

/**
 * Player-facing text: a MiniMessage template from messages.yml and the values for its placeholders.
 * Adapters insert placeholder values as plain literal text, never as formatting, so player names
 * and other player text can't inject formatting or click events.
 *
 * <p>Since 1.12 (M15) a message also carries its template in each language a translation has it in,
 * so the adapter shows each player their own as it sends: {@link #in(String)}.
 *
 * @param template a MiniMessage string, in the server's language
 * @param placeholders values by placeholder name, such as {@code version} for {@code <version>}
 * @param translated the template in other languages, by locale such as {@code de_de}
 */
public record Message(
    String template, Map<String, String> placeholders, Map<String, String> translated) {
  public Message {
    placeholders = Map.copyOf(placeholders);
    translated = Map.copyOf(translated);
  }

  /** A message in the server's language only. */
  public Message(String template, Map<String, String> placeholders) {
    this(template, placeholders, Map.of());
  }

  public static Message of(String template) {
    return new Message(template, Map.of());
  }

  /**
   * The message as a player whose game is set to {@code locale} reads it (M15): their language's
   * template if there is one (exactly, such as {@code de_at}, or another of the same language, such
   * as {@code de_de}), else the server's.
   */
  public Message in(String locale) {
    if (translated.isEmpty()) {
      return this;
    }
    String wanted = locale.toLowerCase(java.util.Locale.ROOT).replace('-', '_');
    String chosen = translated.get(wanted);
    if (chosen == null) {
      String language = wanted.contains("_") ? wanted.substring(0, wanted.indexOf('_')) : wanted;
      chosen =
          translated.entrySet().stream()
              .filter(e -> !e.getKey().equals(PseudoLocale.LOCALE))
              .filter(e -> e.getKey().equals(language) || e.getKey().startsWith(language + "_"))
              .sorted(Map.Entry.comparingByKey())
              .map(Map.Entry::getValue)
              .findFirst()
              .orElse(null);
    }
    return chosen == null ? new Message(template, placeholders) : new Message(chosen, placeholders);
  }

  /**
   * Several messages as one, each on its own line, such as a plaque with an award line. Each
   * message's placeholders are renamed apart, so their values can't meet.
   */
  public static Message lines(java.util.List<Message> messages) {
    Map<String, String> values = new java.util.HashMap<>();
    for (int i = 0; i < messages.size(); i++) {
      for (Map.Entry<String, String> placeholder : messages.get(i).placeholders().entrySet()) {
        values.put("l" + i + "_" + placeholder.getKey(), placeholder.getValue());
      }
    }
    // Each language a line has, the others as the server has them.
    java.util.Set<String> locales = new java.util.TreeSet<>();
    messages.forEach(m -> locales.addAll(m.translated().keySet()));
    Map<String, String> translated = new java.util.HashMap<>();
    for (String locale : locales) {
      translated.put(
          locale, joined(messages, m -> m.translated().getOrDefault(locale, m.template())));
    }
    return new Message(joined(messages, Message::template), values, translated);
  }

  private static String joined(
      java.util.List<Message> messages, java.util.function.Function<Message, String> template) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < messages.size(); i++) {
      Message message = messages.get(i);
      String line = template.apply(message);
      for (String name : message.placeholders().keySet()) {
        line = line.replace("<" + name + ">", "<l" + i + "_" + name + ">");
      }
      if (i > 0) {
        out.append("<newline>");
      }
      out.append(line);
    }
    return out.toString();
  }
}
