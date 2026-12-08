// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.squaremap;

import com.petepeterepeat.seasons.core.map.FlatMap;
import com.petepeterepeat.seasons.integrations.flat.FlatPublisher;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import xyz.jpenilla.squaremap.api.Key;
import xyz.jpenilla.squaremap.api.MapWorld;
import xyz.jpenilla.squaremap.api.Point;
import xyz.jpenilla.squaremap.api.SimpleLayerProvider;
import xyz.jpenilla.squaremap.api.Squaremap;
import xyz.jpenilla.squaremap.api.WorldIdentifier;
import xyz.jpenilla.squaremap.api.marker.Marker;
import xyz.jpenilla.squaremap.api.marker.MarkerOptions;

/**
 * Seasons' markers on squaremap (M15): one layer per Seasons layer ({@code seasons}, the season
 * picker's, each waypoint set) in each world that has something to show.
 */
public final class SquaremapPublisher extends FlatPublisher {
  private final java.util.function.Supplier<Squaremap> api;
  private final Function<String, Optional<WorldIdentifier>> worlds;

  /** The layers drawn, by world. */
  private final Map<WorldIdentifier, Set<Key>> drawn = new HashMap<>();

  /**
   * @param api squaremap's API, asked for each time, as squaremap reloads it
   * @param worlds a dimension's world, such as {@code minecraft:overworld}'s
   */
  public SquaremapPublisher(
      java.util.function.Supplier<Squaremap> api,
      Function<String, Optional<WorldIdentifier>> worlds) {
    super("squaremap");
    this.api = api;
    this.worlds = worlds;
  }

  @Override
  public String name() {
    return "squaremap";
  }

  @Override
  protected int draw(List<FlatMap.Shape> shapes) {
    clear();
    Squaremap map = api.get();
    Map<WorldIdentifier, Map<String, SimpleLayerProvider>> layers = new HashMap<>();
    for (FlatMap.Shape shape : shapes) {
      Optional<WorldIdentifier> id = worlds.apply(shape.dimension());
      if (id.isEmpty() || map.getWorldIfEnabled(id.get()).isEmpty()) {
        continue;
      }
      SimpleLayerProvider layer =
          layers
              .computeIfAbsent(id.get(), w -> new HashMap<>())
              .computeIfAbsent(
                  shape.layer(),
                  l ->
                      SimpleLayerProvider.builder(shape.layerLabel())
                          .showControls(true)
                          .defaultHidden(false)
                          .build());
      layer.addMarker(Key.of(key(shape.id())), marker(shape));
    }
    for (Map.Entry<WorldIdentifier, Map<String, SimpleLayerProvider>> world : layers.entrySet()) {
      MapWorld mapWorld = map.getWorldIfEnabled(world.getKey()).orElseThrow();
      Set<Key> keys = new HashSet<>();
      for (Map.Entry<String, SimpleLayerProvider> layer : world.getValue().entrySet()) {
        Key key = Key.of(key(layer.getKey()));
        if (mapWorld.layerRegistry().hasEntry(key)) {
          mapWorld.layerRegistry().unregister(key);
        }
        mapWorld.layerRegistry().register(key, layer.getValue());
        keys.add(key);
      }
      drawn.put(world.getKey(), keys);
    }
    return layers.size();
  }

  @Override
  protected boolean shown() {
    Squaremap map = api.get();
    for (Map.Entry<WorldIdentifier, Set<Key>> world : drawn.entrySet()) {
      Optional<MapWorld> mapWorld = map.getWorldIfEnabled(world.getKey());
      if (mapWorld.isEmpty()
          || !world.getValue().stream().allMatch(mapWorld.get().layerRegistry()::hasEntry)) {
        return false;
      }
    }
    return true;
  }

  @Override
  protected void clear() {
    Squaremap map = api.get();
    for (Map.Entry<WorldIdentifier, Set<Key>> world : drawn.entrySet()) {
      map.getWorldIfEnabled(world.getKey())
          .ifPresent(w -> {
            for (Key key : world.getValue()) {
              if (w.layerRegistry().hasEntry(key)) {
                w.layerRegistry().unregister(key);
              }
            }
          });
    }
    drawn.clear();
  }

  private static Marker marker(FlatMap.Shape shape) {
    Color colour = new Color(shape.rgb());
    MarkerOptions.Builder options =
        MarkerOptions.builder()
            .strokeColor(colour)
            .strokeWeight(2)
            .fillColor(colour)
            .fillOpacity(0.15);
    if (!shape.label().isEmpty()) {
      options.hoverTooltip(escape(shape.label()));
    }
    Marker marker;
    if (shape.point().isPresent()) {
      FlatMap.Corner at = shape.point().get();
      marker = Marker.circle(Point.of(at.x(), at.z()), 3);
      options.fillOpacity(0.8);
    } else {
      List<List<Point>> holes = new ArrayList<>();
      shape.holes().forEach(h -> holes.add(points(h)));
      marker = Marker.polygon(points(shape.outline()), holes);
    }
    return marker.markerOptions(options);
  }

  private static List<Point> points(List<FlatMap.Corner> corners) {
    return corners.stream().map(c -> Point.of(c.x(), c.z())).toList();
  }

  /** A squaremap key: lowercase letters, digits, dashes and underscores. */
  static String key(String id) {
    return "seasons_" + id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
  }
}
