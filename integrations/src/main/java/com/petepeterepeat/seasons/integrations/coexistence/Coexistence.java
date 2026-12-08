// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.coexistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Plugins known to need a setting or a habit beside Seasons (M15), by the plugin's name, each with
 * the advisory id {@code /season setup check} explains ({@code setup.check.other.<id>} in
 * messages.yml). The names live here, not in the core (docs/architecture.md, D2).
 */
public final class Coexistence {
  /** Plugin name, then advisory id. */
  static final Map<String, String> KNOWN =
      Map.of(
          "WorldGuard", "worldguard",
          "CoreProtect", "coreprotect");

  private Coexistence() {}

  /** The advisories for the plugins installed, in a steady order. */
  public static List<String> advisories(Predicate<String> installed) {
    List<String> out = new ArrayList<>();
    KNOWN.entrySet().stream()
        .sorted(Map.Entry.comparingByValue())
        .filter(e -> installed.test(e.getKey()))
        .forEach(e -> out.add(e.getValue()));
    return out;
  }
}
