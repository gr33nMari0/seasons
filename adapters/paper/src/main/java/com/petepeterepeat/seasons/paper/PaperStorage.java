// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.port.Storage;
import java.nio.file.Path;
import java.util.Optional;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

final class PaperStorage implements Storage {
  private final Plugin plugin;
  private final Server server;

  PaperStorage(Plugin plugin, Server server) {
    this.plugin = plugin;
    this.server = server;
  }

  @Override
  public Path configDirectory() {
    return plugin.getDataPath();
  }

  @Override
  public Path worldDataDirectory() {
    return server.getWorlds().getFirst().getWorldFolder().toPath().resolve("seasons");
  }

  @Override
  public Optional<Path> regionFolder(String dimension) {
    return PaperPositions.world(dimension)
        .map(world -> world.getWorldFolder().toPath().resolve("region"));
  }

  /** Disables Seasons on the next tick, after the command that asked has finished. */
  @Override
  public void stopSeasons() {
    server
        .getGlobalRegionScheduler()
        .execute(plugin, () -> server.getPluginManager().disablePlugin(plugin));
  }
}
