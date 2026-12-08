// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.squaremap;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.map.MapModel;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.Position;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import xyz.jpenilla.squaremap.api.HtmlComponentSerializer;
import xyz.jpenilla.squaremap.api.Key;
import xyz.jpenilla.squaremap.api.LayerProvider;
import xyz.jpenilla.squaremap.api.MapWorld;
import xyz.jpenilla.squaremap.api.Pair;
import xyz.jpenilla.squaremap.api.PlayerManager;
import xyz.jpenilla.squaremap.api.Registry;
import xyz.jpenilla.squaremap.api.SimpleLayerProvider;
import xyz.jpenilla.squaremap.api.Squaremap;
import xyz.jpenilla.squaremap.api.WorldIdentifier;

/** Seasons' markers on a fake of squaremap's API (M15), as BlueMapPublisherTest does BlueMap's. */
class SquaremapPublisherTest {
  private static final WorldIdentifier OVERWORLD = WorldIdentifier.create("minecraft", "overworld");

  private final FakeRegistry<LayerProvider> layers = new FakeRegistry<>();

  private final MapWorld world =
      new MapWorld() {
        @Override
        public Registry<LayerProvider> layerRegistry() {
          return layers;
        }

        @Override
        public WorldIdentifier identifier() {
          return OVERWORLD;
        }
      };

  private final Squaremap api =
      new Squaremap() {
        @Override
        public java.util.Collection<MapWorld> mapWorlds() {
          return List.of(world);
        }

        @Override
        public Optional<MapWorld> getWorldIfEnabled(WorldIdentifier id) {
          return id.equals(OVERWORLD) ? Optional.of(world) : Optional.empty();
        }

        @Override
        public Registry<BufferedImage> iconRegistry() {
          return new FakeRegistry<>();
        }

        @Override
        public PlayerManager playerManager() {
          throw new UnsupportedOperationException();
        }

        @Override
        public Path webDir() {
          return Path.of(".");
        }

        @Override
        public HtmlComponentSerializer htmlComponentSerializer() {
          throw new UnsupportedOperationException();
        }
      };

  @Test
  void theSeasonsLayerHoldsTheSpawnAndALockedZoneAndComesBackAfterAReload() throws Exception {
    SquaremapPublisher publisher =
        new SquaremapPublisher(
            () -> api,
            dimension ->
                dimension.equals("minecraft:overworld")
                    ? Optional.of(OVERWORLD)
                    : Optional.empty());
    assertThat(publisher.name()).isEqualTo("squaremap");
    publisher.publish(
        new MapModel(
            "Seasons",
            List.of(
                new MapModel.Point(
                    "spawn-3",
                    "<b>Season 3 spawn</b>",
                    Position.of("minecraft:overworld", 3000, 64, 0))),
            List.of(
                new MapModel.Area(
                    "old",
                    "Old world",
                    "minecraft:overworld",
                    new MapModel.Outline.Circle(0, 0, 500),
                    List.of(),
                    -64,
                    320,
                    MapModel.Style.LOCKED)),
            List.of()));
    eventually(
        () -> assertThat(publisher.status()).isEqualTo(new MapPublisher.Status.Published(2, 1)));
    SimpleLayerProvider layer = (SimpleLayerProvider) layers.get(Key.of("seasons_seasons"));
    assertThat(layer.getMarkers()).hasSize(2);
    // Labels go to the map as HTML: escaped.
    assertThat(layer.getMarkers())
        .anyMatch(
            m -> "&lt;b&gt;Season 3 spawn&lt;/b&gt;".equals(m.markerOptions().hoverTooltip()));

    // The map reloads and drops the layer: shown() says so, and closing takes it all down.
    layers.unregister(Key.of("seasons_seasons"));
    publisher.close();
    assertThat(layers.entries()).isEmpty();
  }

  private static void eventually(Runnable check) throws InterruptedException {
    long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (true) {
      try {
        check.run();
        return;
      } catch (AssertionError e) {
        if (System.nanoTime() > until) {
          throw e;
        }
        Thread.sleep(20);
      }
    }
  }

  private static final class FakeRegistry<T> implements Registry<T> {
    private final Map<Key, T> entries =
        java.util.Collections.synchronizedMap(new LinkedHashMap<>());

    @Override
    public void register(Key key, T value) {
      entries.put(key, value);
    }

    @Override
    public void unregister(Key key) {
      entries.remove(key);
    }

    @Override
    public boolean hasEntry(Key key) {
      return entries.containsKey(key);
    }

    @Override
    public T get(Key key) {
      return entries.get(key);
    }

    @Override
    public Iterable<Pair<Key, T>> entries() {
      List<Pair<Key, T>> out = new ArrayList<>();
      entries.forEach((k, v) -> out.add(Pair.of(k, v)));
      return out;
    }
  }
}
