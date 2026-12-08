// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.luckperms;

import com.petepeterepeat.seasons.core.reach.SeasonContexts;
import java.util.Map;
import java.util.Set;
import net.luckperms.api.context.ContextCalculator;
import net.luckperms.api.context.ContextConsumer;
import net.luckperms.api.context.ContextSet;
import net.luckperms.api.context.ImmutableContextSet;
import org.bukkit.entity.Player;

/**
 * Seasons' contexts for LuckPerms (M15): {@code seasons-phase}, {@code seasons-stage} and {@code
 * seasons-zone}, so a permission can depend on the season. Read from {@link SeasonContexts}, which
 * answers at once on any thread, as LuckPerms requires of a calculator.
 */
public final class SeasonsContexts implements ContextCalculator<Player> {
  private final SeasonContexts contexts;

  public SeasonsContexts(SeasonContexts contexts) {
    this.contexts = contexts;
  }

  @Override
  public void calculate(Player target, ContextConsumer consumer) {
    for (Map.Entry<String, Set<String>> context : contexts.of(target.getUniqueId()).entrySet()) {
      for (String value : context.getValue()) {
        consumer.accept(context.getKey(), value);
      }
    }
  }

  @Override
  public ContextSet estimatePotentialContexts() {
    ImmutableContextSet.Builder builder = ImmutableContextSet.builder();
    for (Map.Entry<String, Set<String>> context : contexts.potential().entrySet()) {
      for (String value : context.getValue()) {
        builder.add(context.getKey(), value);
      }
    }
    return builder.build();
  }
}
