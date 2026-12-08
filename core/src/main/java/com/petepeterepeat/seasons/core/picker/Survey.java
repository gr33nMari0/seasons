// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The picker's survey of the overworld (M13): a coarse biome map and the strongholds, worked out
 * from the generator without generating a chunk, within the map's bounds only. Strongholds are
 * looked for on the server thread a few at a time; biomes are read off it in slices, pausing while
 * the server is busy, so neither lags the game. Kept in {@code data/picker-map.json} for the game
 * version and settings it was made with, so a restart doesn't redo it.
 */
public final class Survey {
  private static final Logger LOG = SeasonsLog.get();

  /** Biomes that mean the sample hit underground: read again higher up. */
  private static final Set<String> CAVES =
      Set.of("minecraft:lush_caves", "minecraft:dripstone_caves", "minecraft:deep_dark");

  /** How far apart stronghold searches start, in blocks. */
  static final int SEARCH_STEP = 2000;

  /** Searches per tick. */
  private static final int SEARCHES_PER_TICK = 8;

  /** Biome samples per slice, between pauses. */
  private static final int SAMPLES_PER_SLICE = 2048;

  /** Above this average tick time, in milliseconds, the biome survey waits. */
  private static final double BUSY_MS = 40;

  /**
   * A finished survey.
   *
   * @param bound the map covers -bound to bound on x and z
   * @param resolution blocks per cell
   * @param palette the biomes, by index
   * @param rows each row of cells, north first, run-length coded as index, count, index, count...;
   *     index -1 is outside the ring, not surveyed
   */
  public record Result(
      int bound,
      int resolution,
      boolean biomes,
      List<String> palette,
      List<int[]> rows,
      List<PickerMap.Stronghold> strongholds,
      String version,
      Instant made) {
    public Result {
      palette = List.copyOf(palette);
      rows = List.copyOf(rows);
      strongholds = List.copyOf(strongholds);
    }

    /** The biome at a block, if surveyed. */
    public Optional<String> biome(int x, int z) {
      if (palette.isEmpty()) {
        return Optional.empty();
      }
      int row = Math.floorDiv(z + bound, resolution);
      int col = Math.floorDiv(x + bound, resolution);
      if (row < 0 || row >= rows.size() || col < 0) {
        return Optional.empty();
      }
      int[] runs = rows.get(row);
      int at = 0;
      for (int i = 0; i + 1 < runs.length; i += 2) {
        at += runs[i + 1];
        if (col < at) {
          return runs[i] < 0 ? Optional.empty() : Optional.of(palette.get(runs[i]));
        }
      }
      return Optional.empty();
    }

    /** Whether it was made for these settings and this game version. */
    boolean fits(int bound, int resolution, boolean biomes, String version) {
      return this.bound == bound
          && this.resolution == resolution
          && this.biomes == biomes
          && this.version.equals(version);
    }
  }

  private final Platform platform;
  private final Path file;
  private final SerialWriter writer;
  private final Clock clock;
  private volatile @Nullable Result result;
  private volatile boolean running;
  private volatile double progress;

  public Survey(Platform platform, Path file, SerialWriter writer, Clock clock) {
    this.platform = platform;
    this.file = file;
    this.writer = writer;
    this.clock = clock;
  }

  /** The survey, once there is one. */
  public Optional<Result> result() {
    return Optional.ofNullable(result);
  }

  /** Whether a survey is being made now, and how far it has got, from 0 to 1. */
  public boolean running() {
    return running;
  }

  public double progress() {
    return progress;
  }

  /** Reads the kept survey, if any. */
  public void load() {
    if (!Files.exists(file)) {
      return;
    }
    try {
      result = read(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
    } catch (IOException | RuntimeException e) {
      LOG.warn("Can't read {}; the picker's map will be surveyed again: {}", file, e.getMessage());
    }
  }

  /**
   * Surveys again unless the kept survey fits these settings and the game version. Server thread;
   * {@code done} is called on the server thread.
   */
  public void ensure(
      int bound, int resolution, boolean biomes, int ringFrom, int ringTo, Consumer<Result> done) {
    String version = platform.world().gameVersion();
    Result now = result;
    if (now != null && now.fits(bound, resolution, biomes, version)) {
      done.accept(now);
      return;
    }
    if (running) {
      return;
    }
    running = true;
    progress = 0;
    var _ =
        strongholds(bound)
            .thenCompose(found ->
                biomes
                    ? biomes(bound, resolution, ringFrom, ringTo)
                        .thenApply(map -> Map.entry(found, map))
                    : CompletableFuture.completedFuture(
                        Map.entry(found, Map.entry(List.<String>of(), List.<int[]>of()))))
            .whenComplete((both, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      running = false;
                      if (failure != null || both == null) {
                        LOG.warn(
                            "The picker's map couldn't be surveyed: {}",
                            failure == null ? "no result" : failure.getMessage());
                        return;
                      }
                      Result made =
                          new Result(
                              bound,
                              resolution,
                              biomes,
                              both.getValue().getKey(),
                              both.getValue().getValue(),
                              both.getKey(),
                              version,
                              clock.instant());
                      result = made;
                      progress = 1;
                      var _ =
                          writer.submit(() -> {
                            write(made);
                            return Boolean.TRUE;
                          });
                      done.accept(made);
                    }));
  }

  /** Every stronghold within the bounds, searched for from a grid a few at a time. */
  private CompletableFuture<List<PickerMap.Stronghold>> strongholds(int bound) {
    List<int[]> starts = new ArrayList<>();
    for (int x = -bound; x <= bound; x += SEARCH_STEP) {
      for (int z = -bound; z <= bound; z += SEARCH_STEP) {
        starts.add(new int[] {x, z});
      }
    }
    Set<PickerMap.Stronghold> found = new LinkedHashSet<>();
    CompletableFuture<List<PickerMap.Stronghold>> out = new CompletableFuture<>();
    new Object() {
      int next;

      void step() {
        try {
          for (int i = 0; i < SEARCHES_PER_TICK && next < starts.size(); i++, next++) {
            int[] at = starts.get(next);
            Optional<Position> near =
                platform
                    .world()
                    .nearestStronghold(PickerMap.OVERWORLD, at[0], at[1], SEARCH_STEP * 2);
            near.map(PickerMap.Stronghold::rounded)
                .filter(s -> Math.abs(s.x()) <= bound && Math.abs(s.z()) <= bound)
                .ifPresent(found::add);
          }
        } catch (RuntimeException e) {
          out.completeExceptionally(e);
          return;
        }
        progress = 0.2 * next / Math.max(1, starts.size());
        if (next >= starts.size()) {
          out.complete(List.copyOf(found));
        } else {
          platform.scheduler().runGlobalLater(java.time.Duration.ofMillis(50), this::step);
        }
      }
    }.step();
    return out;
  }

  /** The biome of each cell within the ring and its margin, off the server thread, in slices. */
  private CompletableFuture<Map.Entry<List<String>, List<int[]>>> biomes(
      int bound, int resolution, int ringFrom, int ringTo) {
    CompletableFuture<Map.Entry<List<String>, List<int[]>>> out = new CompletableFuture<>();
    platform
        .scheduler()
        .runAsync(() -> {
          try {
            Map<String, Integer> palette = new LinkedHashMap<>();
            List<int[]> rows = new ArrayList<>();
            int n = (2 * bound) / resolution + 1;
            int samples = 0;
            int inner = Math.max(0, ringFrom - resolution * 4);
            int outer = ringTo + resolution * 4;
            for (int row = 0; row < n; row++) {
              int z = -bound + row * resolution + resolution / 2;
              List<Integer> runs = new ArrayList<>();
              int current = Integer.MIN_VALUE;
              int count = 0;
              for (int col = 0; col < n; col++) {
                int x = -bound + col * resolution + resolution / 2;
                double from = Math.hypot(x, z);
                int index = -1;
                if (from >= inner && from <= outer) {
                  String biome = sample(x, z);
                  index = palette.computeIfAbsent(biome, b -> palette.size());
                  samples++;
                  if (samples % SAMPLES_PER_SLICE == 0) {
                    pause();
                  }
                }
                if (index == current) {
                  count++;
                } else {
                  if (count > 0) {
                    runs.add(current);
                    runs.add(count);
                  }
                  current = index;
                  count = 1;
                }
              }
              runs.add(current);
              runs.add(count);
              rows.add(runs.stream().mapToInt(Integer::intValue).toArray());
              progress = 0.2 + 0.8 * (row + 1) / n;
            }
            out.complete(Map.entry(List.copyOf(palette.keySet()), rows));
          } catch (RuntimeException e) {
            out.completeExceptionally(e);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            out.completeExceptionally(e);
          }
        });
    return out;
  }

  private String sample(int x, int z) {
    String biome =
        platform.world().computedBiome(PickerMap.OVERWORLD, x, 96, z).orElse("minecraft:plains");
    if (CAVES.contains(biome)) {
      biome = platform.world().computedBiome(PickerMap.OVERWORLD, x, 160, z).orElse(biome);
    }
    return biome;
  }

  /** A breath between slices, longer while the server is busy. */
  private void pause() throws InterruptedException {
    Thread.sleep(5);
    int waited = 0;
    while (platform.world().tickMillis() > BUSY_MS && waited < 200) {
      Thread.sleep(50);
      waited++;
    }
  }

  private void write(Result made) throws IOException {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    o.addProperty("bound", made.bound());
    o.addProperty("resolution", made.resolution());
    o.addProperty("biomes", made.biomes());
    o.addProperty("game", made.version());
    o.addProperty("made", made.made().toString());
    JsonArray palette = new JsonArray();
    made.palette().forEach(palette::add);
    o.add("palette", palette);
    JsonArray rows = new JsonArray();
    for (int[] row : made.rows()) {
      JsonArray r = new JsonArray();
      for (int v : row) {
        r.add(v);
      }
      rows.add(r);
    }
    o.add("rows", rows);
    JsonArray strongholds = new JsonArray();
    for (PickerMap.Stronghold s : made.strongholds()) {
      JsonArray p = new JsonArray();
      p.add(s.x());
      p.add(s.z());
      strongholds.add(p);
    }
    o.add("strongholds", strongholds);
    Files.createDirectories(file.getParent());
    com.petepeterepeat.seasons.core.store.AtomicFiles.write(
        file, o.toString().getBytes(StandardCharsets.UTF_8));
  }

  private static Result read(JsonObject o) {
    List<String> palette = new ArrayList<>();
    o.getAsJsonArray("palette").forEach(e -> palette.add(e.getAsString()));
    List<int[]> rows = new ArrayList<>();
    o.getAsJsonArray("rows")
        .forEach(e -> {
          JsonArray r = e.getAsJsonArray();
          int[] row = new int[r.size()];
          for (int i = 0; i < row.length; i++) {
            row[i] = r.get(i).getAsInt();
          }
          rows.add(row);
        });
    List<PickerMap.Stronghold> strongholds = new ArrayList<>();
    o.getAsJsonArray("strongholds")
        .forEach(e ->
            strongholds.add(
                new PickerMap.Stronghold(
                    e.getAsJsonArray().get(0).getAsInt(), e.getAsJsonArray().get(1).getAsInt())));
    return new Result(
        o.get("bound").getAsInt(),
        o.get("resolution").getAsInt(),
        o.get("biomes").getAsBoolean(),
        palette,
        rows,
        strongholds,
        o.get("game").getAsString(),
        Instant.parse(o.get("made").getAsString()));
  }

  /** Forgets the survey, so the next {@link #ensure} makes it again. */
  public void forget() {
    result = null;
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      LOG.warn("Can't remove {}: {}", file, e.getMessage());
    }
  }
}
