// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.IntSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Previews of candidates (M13): a small square of land around a suggestion or a shortlisted pin,
 * generated so BlueMap can render it in 3D before the vote. A few chunks a tick, pausing while the
 * server's tick time is high, never past the picker's budget; chunks already generated are left
 * alone and cost nothing. Every chunk Seasons generates is recorded, with its region and the game
 * version, in {@code data/previews.json}, so the land nobody chose can be pruned later and a
 * restart carries on where it stopped.
 */
public final class Previews {
  private static final Logger LOG = SeasonsLog.get();

  /** Chunks asked for at once. */
  private static final int AT_ONCE = 2;

  /** Above this average tick time, in milliseconds, previews wait. */
  private static final double BUSY_MS = 45;

  /** A chunk Seasons generated for a preview. */
  public record Chunk(int x, int z, String pin, String version) {}

  /** What a pin's preview needs: its square of chunks. */
  public record Job(String pin, int centerX, int centerZ, int side) {
    /** Every chunk of the square, nearest the middle first. */
    List<int[]> chunks() {
      int half = side / 2;
      int fromX = (centerX - half) >> 4;
      int toX = (centerX + half) >> 4;
      int fromZ = (centerZ - half) >> 4;
      int toZ = (centerZ + half) >> 4;
      int cx = centerX >> 4;
      int cz = centerZ >> 4;
      List<int[]> out = new ArrayList<>();
      for (int x = fromX; x <= toX; x++) {
        for (int z = fromZ; z <= toZ; z++) {
          out.add(new int[] {x, z});
        }
      }
      out.sort((a, b) ->
          Integer.compare(
              Math.max(Math.abs(a[0] - cx), Math.abs(a[1] - cz)),
              Math.max(Math.abs(b[0] - cx), Math.abs(b[1] - cz))));
      return out;
    }
  }

  /** How a job stands, reported as it goes. */
  public record Progress(String pin, int done, int total, boolean finished, boolean outOfBudget) {}

  private final Platform platform;
  private final Path file;
  private final SerialWriter writer;
  private final Map<String, Chunk> generated = new LinkedHashMap<>();
  private final Deque<Job> queue = new ArrayDeque<>();
  private @Nullable Job current;
  private List<int[]> remaining = List.of();
  private int done;
  private int total;
  private int inFlight;
  private @Nullable ScheduledTask task;
  private IntSupplier budget = () -> 0;
  private BiConsumer<Progress, String> progress = (p, v) -> {};

  public Previews(Platform platform, Path file, SerialWriter writer) {
    this.platform = platform;
    this.file = file;
    this.writer = writer;
  }

  /** The budget, in chunks, read each time; and who hears how jobs go. */
  public void bind(IntSupplier budget, BiConsumer<Progress, String> progress) {
    this.budget = budget;
    this.progress = progress;
  }

  public void load() {
    if (!Files.exists(file)) {
      return;
    }
    try {
      JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
      for (var e : o.getAsJsonArray("chunks")) {
        JsonArray c = e.getAsJsonArray();
        Chunk chunk =
            new Chunk(
                c.get(0).getAsInt(),
                c.get(1).getAsInt(),
                c.get(2).getAsString(),
                c.get(3).getAsString());
        generated.put(key(chunk.x(), chunk.z()), chunk);
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("Can't read {}: {}", file, e.getMessage());
    }
  }

  public void start() {
    task = platform.scheduler().runGlobalRepeating(Duration.ofMillis(100), this::tick);
  }

  public void stop() {
    if (task != null) {
      task.cancel();
      task = null;
    }
  }

  /** Every chunk Seasons generated for previews. */
  public List<Chunk> generated() {
    return List.copyOf(generated.values());
  }

  /** The chunks used against the budget so far. */
  public int used() {
    return generated.size();
  }

  /** Forgets chunks once they are pruned or kept for good, such as the winner's. */
  public void forget(java.util.Collection<String> pins) {
    generated.values().removeIf(c -> pins.contains(c.pin()));
    save();
  }

  /** Queues a pin's preview, unless it is queued or running already. */
  public void queue(Job job) {
    if ((current != null && current.pin().equals(job.pin()))
        || queue.stream().anyMatch(j -> j.pin().equals(job.pin()))) {
      return;
    }
    queue.add(job);
  }

  /** Drops every queued and running job, such as when the picker closes. */
  public void clear() {
    queue.clear();
    current = null;
    remaining = List.of();
  }

  /** Whether any preview is queued or being generated. */
  public boolean busy() {
    return current != null || !queue.isEmpty();
  }

  /** The pin being generated, if any. */
  public Optional<String> running() {
    return Optional.ofNullable(current).map(Job::pin);
  }

  private void tick() {
    if (inFlight > 0) {
      return;
    }
    if (current == null) {
      current = queue.poll();
      if (current == null) {
        return;
      }
      List<int[]> needed = new ArrayList<>();
      for (int[] c : current.chunks()) {
        if (!platform.world().chunkGenerated(PickerMap.OVERWORLD, c[0], c[1])) {
          needed.add(c);
        }
      }
      remaining = needed;
      done = 0;
      total = needed.size();
    }
    Job job = current;
    if (remaining.isEmpty()) {
      progress.accept(new Progress(job.pin(), total, total, true, false), version());
      current = null;
      save();
      return;
    }
    if (platform.world().tickMillis() > BUSY_MS) {
      return;
    }
    if (used() >= budget.getAsInt()) {
      progress.accept(new Progress(job.pin(), done, total, true, true), version());
      current = null;
      remaining = List.of();
      save();
      return;
    }
    int room = budget.getAsInt() - used();
    List<int[]> batch =
        new ArrayList<>(remaining.subList(0, Math.min(Math.min(AT_ONCE, room), remaining.size())));
    remaining = new ArrayList<>(remaining.subList(batch.size(), remaining.size()));
    String version = version();
    for (int[] c : batch) {
      inFlight++;
      var _ =
          platform
              .world()
              .generateChunk(PickerMap.OVERWORLD, c[0], c[1])
              .whenComplete((ok, failure) ->
                  platform
                      .scheduler()
                      .runGlobal(() -> {
                        inFlight--;
                        if (failure == null) {
                          generated.put(key(c[0], c[1]), new Chunk(c[0], c[1], job.pin(), version));
                        } else {
                          LOG.warn(
                              "A preview chunk at {} {} couldn't be generated: {}",
                              c[0],
                              c[1],
                              failure.getMessage());
                        }
                        done++;
                        if (done % 16 == 0) {
                          save();
                        }
                        progress.accept(
                            new Progress(job.pin(), done, total, false, false), version);
                      }));
    }
  }

  private String version() {
    return platform.world().gameVersion();
  }

  private static String key(int x, int z) {
    return x + "," + z;
  }

  private void save() {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    JsonArray chunks = new JsonArray();
    for (Chunk c : generated.values()) {
      JsonArray a = new JsonArray();
      a.add(c.x());
      a.add(c.z());
      a.add(c.pin());
      a.add(c.version());
      chunks.add(a);
    }
    o.add("chunks", chunks);
    byte[] bytes = o.toString().getBytes(StandardCharsets.UTF_8);
    var _ =
        writer.submit(() -> {
          Files.createDirectories(file.getParent());
          AtomicFiles.write(file, bytes);
          return Boolean.TRUE;
        });
  }
}
