// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.hall.HallDisplays.Display;
import com.petepeterepeat.seasons.core.hall.HallDisplays.Kind;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Position;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * {@code displays.yml}, the Hall's displays (M14; split out of {@link HallDisplays} in M15, D7).
 */
final class DisplaysFile {
  private static final Logger LOG = SeasonsLog.get();

  private DisplaysFile() {}

  static Map<String, Display> read(Path file) {
    Map<String, Display> displays = new LinkedHashMap<>();
    if (!Files.exists(file)) {
      return displays;
    }
    try {
      ConfigurationNode root = YamlConfigurationLoader.builder().path(file).build().load();
      for (Map.Entry<Object, ? extends ConfigurationNode> entry :
          root.node("displays").childrenMap().entrySet()) {
        String id = String.valueOf(entry.getKey());
        ConfigurationNode n = entry.getValue();
        Optional<Kind> kind = Kind.of(n.node("kind").getString(""));
        List<Integer> pos = n.node("pos").getList(Integer.class, List.of());
        if (kind.isEmpty() || pos.size() != 3) {
          LOG.warn("{}: display {} has no kind or position; left out", file, id);
          continue;
        }
        Position at =
            new Position(
                n.node("dimension").getString(HallLayout.OVERWORLD),
                pos.get(0),
                pos.get(1),
                pos.get(2),
                (float) n.node("yaw").getDouble(0),
                0);
        String measure = n.node("measure").getString("");
        long goal = n.node("goal").getLong(0);
        String facing = n.node("facing").getString(HallDisplays.VIEWER);
        Optional<Boolean> fixed = HallDisplays.fixedOf(facing);
        if (fixed.isEmpty()) {
          LOG.warn("{}: display {} has facing {}; it turns to its reader", file, id, facing);
        }
        double asked = n.node("scale").getDouble(1.0);
        double scale = Math.max(HallDisplays.MIN_SCALE, Math.min(HallDisplays.MAX_SCALE, asked));
        if (scale != asked) {
          LOG.warn("{}: display {} has scale {}; drawn at {}", file, id, asked, scale);
        }
        displays.put(
            id,
            new Display(
                id,
                kind.get(),
                at,
                measure.isEmpty() ? Optional.empty() : Optional.of(measure),
                n.node("top").getInt(kind.get() == Kind.PODIUM ? 3 : 5),
                n.node("season").getString("this"),
                goal > 0 ? OptionalLong.of(goal) : OptionalLong.empty(),
                fixed.orElse(false),
                scale));
      }
    } catch (IOException e) {
      LOG.warn("Can't read {}; no Hall displays are drawn", file, e);
    }
    return displays;
  }

  static byte[] encode(Collection<Display> displays) throws IOException {
    ConfigurationNode root = YamlConfigurationLoader.builder().build().createNode();
    {
      root.node("schema-version").set(ConfigLoader.SCHEMA_VERSION);
      for (Display d : displays) {
        ConfigurationNode n = root.node("displays", d.id());
        n.node("kind").set(d.kind().id());
        n.node("dimension").set(d.at().dimension());
        n.node("pos")
            .setList(Integer.class, List.of(d.at().blockX(), d.at().blockY(), d.at().blockZ()));
        n.node("yaw").set((double) d.at().yaw());
        if (d.measure().isPresent()) {
          n.node("measure").set(d.measure().get());
        }
        n.node("top").set(d.top());
        n.node("season").set(d.span());
        if (d.goal().isPresent()) {
          n.node("goal").set(d.goal().getAsLong());
        }
        // Only when not the default, so files from before 1.12.1 read and write the same.
        if (d.fixed()) {
          n.node("facing").set(HallDisplays.FIXED);
        }
        if (d.scale() != 1.0) {
          n.node("scale").set(d.scale());
        }
      }
      StringWriter out = new StringWriter();
      YamlConfigurationLoader.builder()
          .nodeStyle(NodeStyle.BLOCK)
          .sink(() -> new BufferedWriter(out))
          .build()
          .save(root);
      return out.toString().getBytes(StandardCharsets.UTF_8);
    }
  }
}
