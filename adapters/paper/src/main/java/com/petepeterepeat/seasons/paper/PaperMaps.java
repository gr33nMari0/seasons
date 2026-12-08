// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.map.MapPublishers;
import com.petepeterepeat.seasons.integrations.bluemap.BlueMapPublisher;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.slf4j.Logger;

/**
 * The web maps Seasons publishes to: each of BlueMap, squaremap and Pl3xMap that is installed (M15:
 * all of them at once), else none. Each map's classes are on Seasons' classpath only when it is
 * installed ({@code paper-plugin.yml} joins its classpath), so nothing touches them unless it is.
 */
final class PaperMaps {
  private PaperMaps() {}

  static MapPublisher publisher(Server server, Logger log) {
    List<MapPublisher> maps = new ArrayList<>();
    add(server, log, "BlueMap", maps, () -> WithBlueMap.publisher());
    add(server, log, "squaremap", maps, () -> WithSquaremap.publisher());
    add(server, log, "Pl3xMap", maps, () -> WithPl3xMap.publisher());
    return MapPublishers.of(maps);
  }

  private static void add(
      Server server,
      Logger log,
      String plugin,
      List<MapPublisher> maps,
      Supplier<MapPublisher> make) {
    if (server.getPluginManager().getPlugin(plugin) == null) {
      return;
    }
    try {
      maps.add(make.get());
    } catch (LinkageError | RuntimeException e) {
      log.warn(
          "{} is installed, but not a version whose API Seasons can use ({}), so no map markers"
              + " are published to it",
          plugin,
          e.toString());
    }
  }

  /** Loaded only once BlueMap is known to be installed. */
  private static final class WithBlueMap {
    static MapPublisher publisher() {
      // BlueMap finds a world by Paper's own World.
      return new BlueMapPublisher(dimension -> PaperPositions.world(dimension).map(w -> w));
    }
  }

  /** Loaded only once squaremap is known to be installed. */
  private static final class WithSquaremap {
    static MapPublisher publisher() {
      return new com.petepeterepeat.seasons.integrations.squaremap.SquaremapPublisher(
          xyz.jpenilla.squaremap.api.SquaremapProvider::get,
          dimension ->
              PaperPositions.world(dimension)
                  .map(xyz.jpenilla.squaremap.api.BukkitAdapter::worldIdentifier));
    }
  }

  /** Loaded only once Pl3xMap is known to be installed. */
  private static final class WithPl3xMap {
    static MapPublisher publisher() {
      return new com.petepeterepeat.seasons.integrations.pl3xmap.Pl3xMapPublisher(
          dimension -> PaperPositions.world(dimension).map(org.bukkit.World::getName));
    }
  }
}
