// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * The world's seed, as a secret (M13). With the seed every structure and ore is a lookup away, so
 * Seasons never sends it anywhere: not to a browser, a log line, the audit log, a Discord post or
 * an API view. It comes from the world ({@code World#getSeed}) or from {@code seed} in secrets.yml,
 * which always wins and which detection never overwrites. Everything Seasons draws for the picker
 * is computed on the server from the world's own generator.
 *
 * <p>This is the last line of defence: text about to leave the server that holds any known seed, in
 * decimal, hex or base64, has it replaced, and tests check that nothing leaves with it.
 */
public final class SeedSecret {
  /** What stands where a seed was. */
  public static final String MASK = "[hidden]";

  /** Shorter forms would match ordinary numbers. */
  private static final int SHORTEST = 6;

  private volatile Optional<Long> set = Optional.empty();
  private volatile OptionalLong detected = OptionalLong.empty();
  private volatile List<String> forms = List.of();

  /** The seed from secrets.yml, which wins; on each load. */
  public void set(Optional<Long> seed) {
    set = seed;
    forms = forms();
  }

  /** The seed the world reports; never written anywhere. */
  public void detected(OptionalLong seed) {
    detected = seed;
    forms = forms();
  }

  /** The seed in force: the one set in secrets.yml, else the world's. */
  public OptionalLong seed() {
    Optional<Long> chosen = set;
    return chosen.isPresent() ? OptionalLong.of(chosen.get()) : detected;
  }

  /** Whether a seed was set in secrets.yml, which detection never replaces. */
  public boolean setByAdmin() {
    return set.isPresent();
  }

  /** Every way a seed could be written: decimal, unsigned, hex and base64, both byte orders. */
  public static List<String> forms(long seed) {
    Set<String> out = new LinkedHashSet<>();
    out.add(Long.toString(seed));
    out.add(Long.toUnsignedString(seed));
    out.add(Long.toHexString(seed).toLowerCase(Locale.ROOT));
    out.add(Long.toString(Math.abs(seed), 16));
    for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
      byte[] bytes = ByteBuffer.allocate(Long.BYTES).order(order).putLong(seed).array();
      out.add(Base64.getEncoder().encodeToString(bytes));
      out.add(Base64.getEncoder().withoutPadding().encodeToString(bytes));
      out.add(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }
    out.removeIf(form -> form.replace("-", "").length() < SHORTEST);
    return List.copyOf(out);
  }

  private List<String> forms() {
    List<String> out = new ArrayList<>();
    set.ifPresent(s -> out.addAll(forms(s)));
    OptionalLong seen = detected;
    if (seen.isPresent()) {
      out.addAll(forms(seen.getAsLong()));
    }
    // Longest first, so a longer form is replaced whole before a shorter one inside it.
    out.sort((a, b) -> Integer.compare(b.length(), a.length()));
    return List.copyOf(out);
  }

  /** Whether text holds a known seed in any of its forms. Hex is matched in either case. */
  public boolean leaks(String text) {
    String lower = text.toLowerCase(Locale.ROOT);
    for (String form : forms) {
      if (text.contains(form) || lower.contains(form.toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  /** Text with every known seed replaced by {@link #MASK}. */
  public String scrub(String text) {
    if (forms.isEmpty() || !leaks(text)) {
      return text;
    }
    String out = text;
    for (String form : forms) {
      out = replaceIgnoringCase(out, form);
    }
    return out;
  }

  private static String replaceIgnoringCase(String text, String form) {
    String lower = text.toLowerCase(Locale.ROOT);
    String needle = form.toLowerCase(Locale.ROOT);
    // Base64 is case-sensitive: only an exact match counts.
    boolean exact =
        !needle.chars().allMatch(c -> Character.isDigit(c) || (c >= 'a' && c <= 'f') || c == '-');
    StringBuilder out = new StringBuilder();
    int from = 0;
    while (true) {
      int at = exact ? text.indexOf(form, from) : lower.indexOf(needle, from);
      if (at < 0) {
        break;
      }
      out.append(text, from, at).append(MASK);
      from = at + form.length();
    }
    return out.append(text.substring(from)).toString();
  }
}
