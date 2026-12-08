// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.Seasons;
import com.petepeterepeat.seasons.core.reach.Reach;
import com.petepeterepeat.seasons.core.reach.SeasonContexts;
import com.petepeterepeat.seasons.core.reach.SeasonPlaceholders;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.slf4j.Logger;

/**
 * Hands Seasons' placeholders to PlaceholderAPI and its contexts to LuckPerms (M15), each only when
 * its plugin is installed: their classes load behind nested classes, so a server without them never
 * touches them. Closed when Seasons stops, which takes both away again.
 */
final class PaperReach implements AutoCloseable {
  private final List<Runnable> undo = new ArrayList<>();

  private PaperReach() {}

  static PaperReach start(Server server, Seasons seasons, Clock clock, Logger log) {
    PaperReach out = new PaperReach();
    Optional<Reach> reach = seasons.reach();
    if (reach.isEmpty()) {
      return out;
    }
    if (server.getPluginManager().getPlugin("PlaceholderAPI") != null) {
      try {
        out.undo.add(WithPlaceholderApi.register(seasons, reach.get(), clock));
        log.info("PlaceholderAPI found: %seasons_...% placeholders registered");
      } catch (LinkageError | RuntimeException e) {
        log.warn("PlaceholderAPI is installed, but Seasons couldn't register its placeholders", e);
      }
    }
    if (server.getPluginManager().getPlugin("LuckPerms") != null) {
      try {
        out.undo.add(WithLuckPerms.register(server, reach.get()));
        log.info("LuckPerms found: seasons-phase, seasons-stage and seasons-zone contexts added");
      } catch (LinkageError | RuntimeException e) {
        log.warn("LuckPerms is installed, but Seasons couldn't add its contexts", e);
      }
    }
    return out;
  }

  @Override
  public void close() {
    undo.forEach(Runnable::run);
    undo.clear();
  }

  /** Loaded only once PlaceholderAPI is known to be installed. */
  private static final class WithPlaceholderApi {
    static Runnable register(Seasons seasons, Reach reach, Clock clock) {
      var expansion =
          new com.petepeterepeat.seasons.integrations.placeholderapi.SeasonsExpansion(
              new SeasonPlaceholders(
                  reach::facts,
                  () -> seasons.messages(),
                  () -> seasons.placeholderSettings().playerZone(),
                  reach::measuresNamed,
                  clock),
              seasons.version());
      expansion.register();
      reach.wantBoards();
      return expansion::unregister;
    }
  }

  /** Loaded only once LuckPerms is known to be installed. */
  private static final class WithLuckPerms {
    static Runnable register(Server server, Reach reach) {
      net.luckperms.api.LuckPerms luckPerms = net.luckperms.api.LuckPermsProvider.get();
      var calculator =
          new com.petepeterepeat.seasons.integrations.luckperms.SeasonsContexts(
              new SeasonContexts(reach::facts));
      luckPerms.getContextManager().registerCalculator(calculator);
      reach.onContextsChanged(who -> {
        if (who.isEmpty()) {
          for (Player player : server.getOnlinePlayers()) {
            luckPerms.getContextManager().signalContextUpdate(player);
          }
          return;
        }
        UUID id = who.get();
        Player player = server.getPlayer(id);
        if (player != null) {
          luckPerms.getContextManager().signalContextUpdate(player);
        }
      });
      return () -> luckPerms.getContextManager().unregisterCalculator(calculator);
    }
  }
}
