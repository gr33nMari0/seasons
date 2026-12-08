// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * Reads and writes {@code hall.yml} (questions 243). Commands and hand edits share the format, as
 * gallery files do.
 *
 * <pre>
 * schema-version: 1
 * dimension: minecraft:overworld
 * hub: { min: [-12, 250, -12], max: [12, 290, 12] }
 * spawn: { pos: [0, 256, 0], yaw: 180 }
 * exits: [[0, 256, 10]]
 * links:
 *   s3: { pos: [3, 256, 2], to: { season: 3 } }
 *   s1: { pos: [3, 256, 4], to: { pos: [120, 70, -300], yaw: 90 } }
 *   back: { dimension: minecraft:overworld, pos: [18452, 72, -9120], to: hall }
 * </pre>
 */
public final class HallFiles {
  /** Link ids, as gallery and cell ids. */
  public static final Pattern ID = GalleryFiles.ID;

  private static final String HALL = "hall";

  private HallFiles() {}

  /** The Hall's parts from {@code hall.yml}'s root node. */
  public static HallLayout read(ConfigurationNode node) throws GalleryFiles.Invalid {
    String dimension = dimension(node.node("dimension"), HallLayout.OVERWORLD, "dimension");
    Optional<Bounds> hub = GalleryFiles.bounds(node.node("hub"), dimension, "hub");
    Optional<Position> spawn =
        node.node("spawn").virtual()
            ? Optional.empty()
            : Optional.of(GalleryFiles.point(node.node("spawn"), dimension, "spawn"));
    Optional<Bounds> spawnArea = GalleryFiles.area(node.node("spawn"), spawn, dimension, "spawn");
    List<Position> exits = new ArrayList<>();
    List<Bounds> exitAreas = new ArrayList<>();
    GalleryFiles.readExits(node.node("exits"), dimension, exits, exitAreas);
    Map<String, HallLayout.Link> links = new LinkedHashMap<>();
    for (Map.Entry<Object, ? extends ConfigurationNode> entry :
        node.node("links").childrenMap().entrySet()) {
      String id = String.valueOf(entry.getKey());
      String path = "links." + id;
      if (!ID.matcher(id).matches()) {
        throw new GalleryFiles.Invalid(path, "link ids are lower-case letters, digits, - and _");
      }
      ConfigurationNode link = entry.getValue();
      String at = dimension(link.node("dimension"), dimension, path + ".dimension");
      Optional<Bounds> area = GalleryFiles.bounds(link.node("area"), at, path + ".area");
      if (area.isPresent()) {
        GalleryFiles.checkArea(area.get(), path + ".area");
      }
      Position block =
          link.node("pos").virtual() && area.isPresent()
              ? area.get().min()
              : GalleryFiles.xyz(link.node("pos"), at, 0f, path + ".pos");
      links.put(
          id, new HallLayout.Link(id, block, target(link.node("to"), at, path + ".to"), area));
    }
    // hall.yml's links are 1.1's: they become links.yml's at the upgrade, and stay here as they
    // were, frozen, so the previous Seasons still reads them (M8).
    Map<String, Bounds> displayAreas = new java.util.LinkedHashMap<>();
    for (Map.Entry<Object, ? extends ConfigurationNode> entry :
        node.node("displayAreas").childrenMap().entrySet()) {
      String id = String.valueOf(entry.getKey());
      Optional<Bounds> box = GalleryFiles.bounds(entry.getValue(), dimension, "displayAreas." + id);
      if (box.isPresent()) {
        displayAreas.put(id, box.get());
      }
    }
    return new HallLayout(
        dimension,
        hub,
        spawn,
        exits,
        links,
        new Gallery.Areas(spawnArea, exitAreas),
        Map.of(),
        links,
        Optional.empty(),
        displayAreas);
  }

  private static Optional<HallLayout.Target> target(
      ConfigurationNode node, String dimension, String path) throws GalleryFiles.Invalid {
    if (node.virtual() || node.isNull()) {
      return Optional.empty();
    }
    if (!node.isMap()) {
      if (HALL.equals(node.getString())) {
        return Optional.of(new HallLayout.Target.Hall());
      }
      throw new GalleryFiles.Invalid(
          path, "is hall, { season: <n> } or { pos: [x, y, z], yaw: <yaw> }");
    }
    if (!node.node("season").virtual()) {
      int season = node.node("season").getInt(0);
      if (season < 1) {
        throw new GalleryFiles.Invalid(path + ".season", "is a season number");
      }
      return Optional.of(new HallLayout.Target.SeasonSpawn(season));
    }
    String at = dimension(node.node("dimension"), dimension, path + ".dimension");
    return Optional.of(new HallLayout.Target.At(GalleryFiles.point(node, at, path)));
  }

  private static String dimension(ConfigurationNode node, String fallback, String path)
      throws GalleryFiles.Invalid {
    String dimension = node.getString(fallback);
    if (!GalleryFiles.DIMENSION.matcher(dimension).matches()) {
      throw new GalleryFiles.Invalid(path, "'" + dimension + "' is not a dimension id");
    }
    return dimension;
  }

  /** Writes {@code hall.yml} atomically, keeping the last copies in {@code backupDir}. */
  public static void write(Path file, Path backupDir, HallLayout hall) throws IOException {
    ConfigurationNode node = YamlConfigurationLoader.builder().build().createNode();
    node.node("schema-version").set(ConfigLoader.SCHEMA_VERSION);
    node.node("dimension").set(hall.dimension());
    if (hall.hub().isPresent()) {
      GalleryFiles.setBounds(node.node("hub"), hall.hub().get());
    }
    if (hall.spawn().isPresent()) {
      GalleryFiles.setPoint(node.node("spawn"), hall.spawn().get(), hall.areas().entry());
    }
    GalleryFiles.writeExits(node.node("exits"), hall.exits(), hall.areas().exits());
    for (Map.Entry<String, Bounds> area : hall.displayAreas().entrySet()) {
      GalleryFiles.setBounds(node.node("displayAreas", area.getKey()), area.getValue());
    }
    // Only the frozen 1.1 links, exactly as they were read: links.yml holds the live ones (M8).
    for (HallLayout.Link link : hall.frozen().values()) {
      ConfigurationNode at = node.node("links", link.id());
      if (!link.block().dimension().equals(hall.dimension())) {
        at.node("dimension").set(link.block().dimension());
      }
      if (link.area().isPresent()) {
        GalleryFiles.setBounds(at.node("area"), link.area().get());
      } else {
        GalleryFiles.setXyz(at.node("pos"), link.block());
      }
      if (link.to().isPresent()) {
        setTarget(at.node("to"), link.to().get(), link.block().dimension());
      }
    }
    StringWriter out = new StringWriter();
    YamlConfigurationLoader.builder()
        .nodeStyle(NodeStyle.BLOCK)
        .sink(() -> new BufferedWriter(out))
        .build()
        .save(node);
    AtomicFiles.writeKeepingBackups(file, out.toString().getBytes(UTF_8), backupDir);
  }

  private static void setTarget(ConfigurationNode node, HallLayout.Target to, String dimension)
      throws SerializationException {
    switch (to) {
      case HallLayout.Target.Hall() -> node.set(HALL);
      case HallLayout.Target.SeasonSpawn(int season) -> node.node("season").set(season);
      case HallLayout.Target.At(Position at) -> {
        if (!at.dimension().equals(dimension)) {
          node.node("dimension").set(at.dimension());
        }
        GalleryFiles.setPoint(node, at);
      }
      // Frozen links only ever hold 1.1's destinations; the rest are never written here.
      default -> node.set(null);
    }
  }
}
