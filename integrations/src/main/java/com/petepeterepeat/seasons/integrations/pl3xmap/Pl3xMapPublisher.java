// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.pl3xmap;

import com.petepeterepeat.seasons.core.map.FlatMap;
import com.petepeterepeat.seasons.integrations.flat.FlatPublisher;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.pl3x.map.core.Pl3xMap;
import net.pl3x.map.core.markers.Point;
import net.pl3x.map.core.markers.layer.SimpleLayer;
import net.pl3x.map.core.markers.marker.Marker;
import net.pl3x.map.core.markers.marker.Polyline;
import net.pl3x.map.core.markers.option.Options;
import net.pl3x.map.core.world.World;

/**
 * Seasons' markers on Pl3xMap (M15): one layer per Seasons layer ({@code seasons}, the season
 * picker's, each waypoint set) in each world that has something to show.
 */
public final class Pl3xMapPublisher extends FlatPublisher {
  private final Function<String, Optional<String>> worlds;

  /** The layers drawn, by Pl3xMap world name. */
  private final Map<String, Set<String>> drawn = new HashMap<>();

  /**
   * @param worlds a dimension's world name as Pl3xMap knows it, the server's own world name
   */
  public Pl3xMapPublisher(Function<String, Optional<String>> worlds) {
    super("Pl3xMap");
    this.worlds = worlds;
  }

  @Override
  public String name() {
    return "Pl3xMap";
  }

  @Override
  protected int draw(List<FlatMap.Shape> shapes) {
    clear();
    Map<String, Map<String, SimpleLayer>> layers = new HashMap<>();
    for (FlatMap.Shape shape : shapes) {
      Optional<World> world = worlds.apply(shape.dimension()).flatMap(Pl3xMapPublisher::world);
      if (world.isEmpty()) {
        continue;
      }
      String key = key(shape.layer());
      SimpleLayer layer =
          layers
              .computeIfAbsent(world.get().getName(), w -> new HashMap<>())
              .computeIfAbsent(key, k -> new SimpleLayer(k, shape::layerLabel));
      layer.addMarker(marker(key + "_" + key(shape.id()), shape));
    }
    for (Map.Entry<String, Map<String, SimpleLayer>> world : layers.entrySet()) {
      World mapWorld = world(world.getKey()).orElseThrow();
      Set<String> keys = new HashSet<>();
      for (Map.Entry<String, SimpleLayer> layer : world.getValue().entrySet()) {
        if (mapWorld.getLayerRegistry().has(layer.getKey())) {
          mapWorld.getLayerRegistry().unregister(layer.getKey());
        }
        layer.getValue().setShowControls(true).setDefaultHidden(false).setUpdateInterval(15);
        mapWorld.getLayerRegistry().register(layer.getKey(), layer.getValue());
        keys.add(layer.getKey());
      }
      drawn.put(world.getKey(), keys);
    }
    return layers.size();
  }

  @Override
  protected boolean shown() {
    for (Map.Entry<String, Set<String>> world : drawn.entrySet()) {
      Optional<World> mapWorld = world(world.getKey());
      if (mapWorld.isEmpty()
          || !world.getValue().stream().allMatch(mapWorld.get().getLayerRegistry()::has)) {
        return false;
      }
    }
    return true;
  }

  @Override
  protected void clear() {
    for (Map.Entry<String, Set<String>> world : drawn.entrySet()) {
      world(world.getKey())
          .ifPresent(w -> {
            for (String key : world.getValue()) {
              if (w.getLayerRegistry().has(key)) {
                w.getLayerRegistry().unregister(key);
              }
            }
          });
    }
    drawn.clear();
  }

  private static Optional<World> world(String name) {
    return Optional.ofNullable(Pl3xMap.api().getWorldRegistry().get(name));
  }

  private static Marker<?> marker(String key, FlatMap.Shape shape) {
    int argb = 0xff000000 | shape.rgb();
    int fill = 0x26000000 | shape.rgb();
    Options.Builder options = Options.builder().strokeColor(argb).strokeWeight(2).fillColor(fill);
    if (!shape.label().isEmpty()) {
      options.tooltipContent(escape(shape.label()));
    }
    Marker<?> marker;
    if (shape.point().isPresent()) {
      FlatMap.Corner at = shape.point().get();
      marker = Marker.circle(key, at.x(), at.z(), 3);
      options.fillColor(0xcc000000 | shape.rgb());
    } else {
      List<Polyline> rings = new ArrayList<>();
      rings.add(Polyline.of(key + "_o", points(shape.outline())));
      int n = 0;
      for (List<FlatMap.Corner> hole : shape.holes()) {
        rings.add(Polyline.of(key + "_h" + n++, points(hole)));
      }
      marker = Marker.polygon(key, rings);
    }
    return marker.setOptions(options.build());
  }

  private static List<Point> points(List<FlatMap.Corner> corners) {
    return corners.stream().map(c -> Point.of(c.x(), c.z())).toList();
  }

  /** A Pl3xMap key: lowercase letters, digits, dashes and underscores. */
  static String key(String id) {
    return "seasons_" + id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
  }
}
