// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.reach;

import com.petepeterepeat.seasons.api.SeasonView;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The contexts a permissions plugin may grant by (M15): {@code seasons-phase}, {@code
 * seasons-stage} and {@code seasons-zone}, from {@link SeasonFacts} alone, so they answer on any
 * thread at once. LuckPerms reads them through {@code integrations/luckperms}.
 */
public final class SeasonContexts {
  public static final String PHASE = "seasons-phase";
  public static final String STAGE = "seasons-stage";
  public static final String ZONE = "seasons-zone";

  /** Every phase a context may name: the API's, and {@code setup} before the first season. */
  static final List<String> PHASES =
      List.of("setup", "active", "countdown", "archiving", "intermission");

  static final List<String> STAGES = List.of("frontier", "open");

  private final Supplier<SeasonFacts> facts;

  public SeasonContexts(Supplier<SeasonFacts> facts) {
    this.facts = facts;
  }

  /** A player's contexts now: each key with its values; a key with none is left out. */
  public Map<String, Set<String>> of(UUID player) {
    SeasonFacts now = facts.get();
    Map<String, Set<String>> out = new LinkedHashMap<>();
    out.put(PHASE, Set.of(now.phase()));
    now.season().flatMap(SeasonView::stage).ifPresent(stage -> out.put(STAGE, Set.of(stage)));
    SeasonFacts.Player me = now.players().get(player);
    Set<String> zones = me == null || me.zones().isEmpty() ? Set.of("none") : me.zones();
    out.put(ZONE, zones);
    return out;
  }

  /** Every value each context can take, for a permissions plugin's editor. */
  public Map<String, Set<String>> potential() {
    Map<String, Set<String>> out = new LinkedHashMap<>();
    out.put(PHASE, new LinkedHashSet<>(PHASES));
    out.put(STAGE, new LinkedHashSet<>(STAGES));
    Set<String> zones = new LinkedHashSet<>(facts.get().zones().keySet());
    zones.add("none");
    out.put(ZONE, zones);
    return out;
  }
}
