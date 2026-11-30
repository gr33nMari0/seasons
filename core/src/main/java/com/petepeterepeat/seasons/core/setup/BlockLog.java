// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.petepeterepeat.seasons.core.hall.Bounds;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The blocks Seasons itself changes in Setup, stamps and gates, each with what was there before and
 * what it left, so a rollback can put them back (M11 plan, S2). Read on the server thread; written
 * through the writer, one line a block, under the newest checkpoint.
 */
public final class BlockLog {
  private static final Logger LOG = SeasonsLog.get();

  /** The most blocks one change may be recorded for: far more than a stamp's copy. */
  private static final int MAX = 200_000;

  /** Records nothing: before Seasons has started. */
  public static final BlockLog NONE = new BlockLog(null, null, () -> false, () -> Path.of(""));

  private final @Nullable Platform platform;
  private final @Nullable SerialWriter writer;
  private final BooleanSupplier on;
  private final Supplier<Path> file;

  /**
   * One block.
   *
   * @param before its block data before Seasons changed it
   * @param after its block data as Seasons left it
   */
  public record Change(Position at, String before, String after) {}

  /**
   * @param on whether changes are recorded now: in Setup, with a checkpoint
   * @param file the newest checkpoint's block file
   */
  public BlockLog(
      @Nullable Platform platform,
      @Nullable SerialWriter writer,
      BooleanSupplier on,
      Supplier<Path> file) {
    this.platform = platform;
    this.writer = writer;
    this.on = on;
    this.file = file;
  }

  /** What a box's blocks are, before a change; nothing while nothing is recorded. */
  public Map<Position, String> before(Bounds box) {
    long size =
        (long) (box.maxX() - box.minX() + 1)
            * (box.maxY() - box.minY() + 1)
            * (box.maxZ() - box.minZ() + 1);
    return on.getAsBoolean() && size <= MAX ? before(box.blocks()) : Map.of();
  }

  /** What some blocks are, before a change; nothing while nothing is recorded. */
  public Map<Position, String> before(List<Position> blocks) {
    Map<Position, String> found = new LinkedHashMap<>();
    Platform live = platform;
    if (live != null && on.getAsBoolean()) {
      blocks.forEach(at -> found.put(at, live.world().blockData(at)));
    }
    return found;
  }

  /** After the change, in the same tick: the ones it changed are written down. */
  public void after(Map<Position, String> before) {
    Platform live = platform;
    SerialWriter to = writer;
    if (live == null || to == null || before.isEmpty()) {
      return;
    }
    List<String> lines = new ArrayList<>();
    before.forEach((at, was) -> {
      String now = live.world().blockData(at);
      if (!now.equals(was)) {
        lines.add(
            String.join(
                "\t",
                at.dimension(),
                Integer.toString(at.blockX()),
                Integer.toString(at.blockY()),
                Integer.toString(at.blockZ()),
                was,
                now));
      }
    });
    if (lines.isEmpty()) {
      return;
    }
    Path path = file.get();
    var _ =
        to.submit(
                () -> {
                  Files.createDirectories(path.getParent());
                  Files.writeString(
                      path,
                      String.join("\n", lines) + "\n",
                      UTF_8,
                      StandardOpenOption.CREATE,
                      StandardOpenOption.APPEND);
                  return Boolean.TRUE;
                })
            .exceptionally(failure -> {
              LOG.error("Can't record the blocks changed in {}", path, failure);
              return Boolean.FALSE;
            });
  }

  /**
   * The blocks changed, each with what it was before the first change and after the last, from some
   * files oldest first. Writer thread.
   */
  static List<Change> read(List<Path> files) throws IOException {
    Map<Position, Change> found = new LinkedHashMap<>();
    for (Path file : files) {
      if (Files.notExists(file)) {
        continue;
      }
      for (String line : Files.readAllLines(file, UTF_8)) {
        String[] parts = line.split("\t", -1);
        if (parts.length != 6) {
          continue;
        }
        Position at =
            Position.of(
                parts[0],
                Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2]),
                Integer.parseInt(parts[3]));
        Change earlier = found.get(at);
        found.put(at, new Change(at, earlier == null ? parts[4] : earlier.before(), parts[5]));
      }
    }
    return List.copyOf(found.values());
  }
}
