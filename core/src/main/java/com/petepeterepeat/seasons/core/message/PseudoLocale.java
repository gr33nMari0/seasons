// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.message;

/**
 * The pseudo-locale {@code en_xa} (M15): English with every letter accented and each line a third
 * longer, for tests and for spotting text that would clip once translated. Tags and placeholders
 * are kept as they are, so a pseudo line works wherever the English one does.
 */
public final class PseudoLocale {
  /** The locale a client sets to see it. */
  public static final String LOCALE = "en_xa";

  private static final String PLAIN = "aceinosuyACEINOSUY";
  private static final String ACCENTED = "áçéîñöšüýÁÇÉÎÑÖŠÜÝ";

  private PseudoLocale() {}

  /** A MiniMessage template in the pseudo-locale. */
  public static String of(String template) {
    StringBuilder out = new StringBuilder(template.length() * 4 / 3 + 4);
    int letters = 0;
    int depth = 0;
    for (int i = 0; i < template.length(); i++) {
      char c = template.charAt(i);
      if (c == '\\' && i + 1 < template.length()) {
        out.append(c).append(template.charAt(++i));
        continue;
      }
      if (c == '<') {
        depth++;
      } else if (c == '>' && depth > 0) {
        depth--;
        out.append(c);
        continue;
      }
      if (depth > 0) {
        out.append(c);
        continue;
      }
      int at = PLAIN.indexOf(c);
      out.append(at >= 0 ? ACCENTED.charAt(at) : c);
      if (Character.isLetter(c)) {
        letters++;
      }
    }
    if (letters == 0) {
      return template;
    }
    return "⟦" + out + " " + "~".repeat(Math.max(1, letters / 3)) + "⟧";
  }
}
