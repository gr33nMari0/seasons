// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.picker.PruneRunner;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Properties;

/**
 * Seasons' Paper bootstrap (M13): runs before any world loads, while nothing has the region files
 * open. Its one job is a prune an admin confirmed with {@code /season prune confirm}: candidates'
 * land nobody chose, chunk by chunk, with a backup first ({@link PruneRunner}). Anything else waits
 * for the plugin to enable.
 */
public final class SeasonsBootstrap implements PluginBootstrap {
  @Override
  public void bootstrap(BootstrapContext context) {
    try {
      Path world = world(context.getDataDirectory());
      Path seasons = world.resolve("seasons");
      if (!Files.isDirectory(seasons.resolve("data"))) {
        return;
      }
      var _ = PruneRunner.run(seasons, Clock.systemUTC(), line -> context.getLogger().info(line));
    } catch (IOException | RuntimeException e) {
      context
          .getLogger()
          .error(
              "The confirmed prune couldn't be carried out; nothing was lost, and the backup, if"
                  + " any was made, is in the world's seasons/backups: "
                  + e.getMessage());
    }
  }

  /**
   * The overworld's folder: {@code level-name} in server.properties, under bukkit.yml's {@code
   * world-container} if one is set, from the server's root (the folder plugins/ is in); on Paper 26
   * its {@code dimensions/minecraft/overworld}, where Seasons keeps its files.
   */
  static Path world(Path dataDirectory) throws IOException {
    Path plugins = dataDirectory.toAbsolutePath().getParent();
    Path root = plugins == null ? null : plugins.getParent();
    if (root == null) {
      throw new IOException("The server's folder can't be found from " + dataDirectory);
    }
    Properties server = new Properties();
    Path properties = root.resolve("server.properties");
    if (Files.exists(properties)) {
      try (InputStream in = Files.newInputStream(properties)) {
        server.load(in);
      }
    }
    String level = server.getProperty("level-name", "world").strip();
    Path container = root;
    Path bukkit = root.resolve("bukkit.yml");
    if (Files.exists(bukkit)) {
      for (String line : Files.readAllLines(bukkit)) {
        String t = line.strip();
        if (t.startsWith("world-container:")) {
          String value =
              t.substring("world-container:".length()).strip().replace("\"", "").replace("'", "");
          if (!value.isEmpty()) {
            container = root.resolve(value);
          }
        }
      }
    }
    Path main = container.resolve(level.isEmpty() ? "world" : level);
    // Paper 26 keeps the overworld's own files, Seasons' with them, in dimensions/.
    Path overworld = main.resolve("dimensions/minecraft/overworld");
    return Files.isDirectory(overworld.resolve("seasons")) ? overworld : main;
  }
}
