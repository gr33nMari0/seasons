// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import com.petepeterepeat.seasons.core.config.YamlEdits;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Presets (M11 plan, S6): settings for a kind of server, written into config.yml and changeable
 * like any others. Friendly is for trusting groups and what a new install gets; Strict is what
 * Seasons did before presets; Minimal archives and shows, and nothing else.
 */
public final class Presets {
  public static final String FRIENDLY = "friendly";
  public static final String STRICT = "strict";
  public static final String MINIMAL = "minimal";

  public static final List<String> NAMES = List.of(FRIENDLY, STRICT, MINIMAL);

  private static final String EVERYWHERE =
      "[hub, hallways, own-cell, others-cells, locked-cells, museum]";

  private Presets() {}

  /** A preset's settings by path, as config.yml writes them; empty for no such preset. */
  public static Map<String, String> settings(String name) {
    Map<String, String> out = new LinkedHashMap<>();
    switch (name) {
      case FRIENDLY -> {
        hall(out, EVERYWHERE, EVERYWHERE, EVERYWHERE, "[hub]", "[hub]");
        out.put("hof.exchange", "after-homecoming");
        out.put("cells.gates", "open");
        items(out, "vault", "true");
      }
      case STRICT -> {
        hall(out, "[]", "[]", "[]", "[]", "[]");
        out.put("hof.exchange", "never");
        out.put("cells.gates", "open");
        items(out, "vault", "true");
      }
      case MINIMAL -> {
        hall(out, "[]", "[]", "[]", "[]", "[]");
        out.put("hof.exchange", "never");
        out.put("cells.gates", "open");
        items(out, "keep", "false");
      }
      default -> {}
    }
    return out;
  }

  private static void hall(
      Map<String, String> out,
      String sound,
      String ride,
      String read,
      String redstone,
      String craft) {
    out.put("hof.interactions.sound", sound);
    out.put("hof.interactions.ride", ride);
    out.put("hof.interactions.read", read);
    out.put("hof.interactions.redstone", redstone);
    out.put("hof.interactions.doors", EVERYWHERE);
    out.put("hof.interactions.sit", EVERYWHERE);
    out.put("hof.interactions.craft", craft);
  }

  private static void items(Map<String, String> out, String enderChest, String pets) {
    out.put("resets.enderChest", enderChest);
    out.put("pets.enabled", pets);
  }

  /** config.yml's text with some settings written into it, each in its place. */
  public static String apply(String text, Map<String, String> settings) throws IOException {
    String edited = text;
    try {
      for (Map.Entry<String, String> e : settings.entrySet()) {
        edited = YamlEdits.set(edited, List.of(e.getKey().split("\\.")), e.getValue());
      }
    } catch (YamlEdits.Refused e) {
      throw new IOException(String.valueOf(e.getMessage()), e);
    }
    return edited;
  }
}
