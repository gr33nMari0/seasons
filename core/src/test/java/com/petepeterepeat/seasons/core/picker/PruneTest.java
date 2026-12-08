// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.store.nbt.Nbt;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Pruning against real region files (M13, A122 at the level of the files): the plan keeps what a
 * player built in or spent time in, and its neighbours; the startup runner backs up, clears and
 * skips what changed; a crash part-way leaves the world as the backup at the next start.
 */
class PruneTest {
  @TempDir Path dir;
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);

  /**
   * A chunk's data: untouched land, or with play time or a block players place. Its palette is
   * text, as games since 26 write it, for a concrete block, and compounds otherwise.
   */
  private static byte[] chunk(long inhabited, String block) {
    Map<String, Object> palette = new LinkedHashMap<>();
    palette.put("Name", block);
    Map<String, Object> states = new LinkedHashMap<>();
    states.put(
        "palette",
        block.endsWith("_concrete")
            ? new Nbt.NbtList(Nbt.stringType(), List.of(block))
            : Nbt.NbtList.ofCompounds(List.of(palette)));
    Map<String, Object> section = new LinkedHashMap<>();
    section.put("block_states", states);
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("InhabitedTime", inhabited);
    root.put("sections", Nbt.NbtList.ofCompounds(List.of(section)));
    root.put("block_entities", Nbt.NbtList.ofCompounds(List.of()));
    return Nbt.writeCompressed(root);
  }

  /** Writes a region file holding chunks (local index → gzipped data). */
  private static void region(Path file, Map<Integer, byte[]> chunks) throws IOException {
    Files.createDirectories(file.getParent());
    List<byte[]> sectors = new ArrayList<>();
    ByteBuffer header = ByteBuffer.allocate(8192);
    int next = 2;
    for (Map.Entry<Integer, byte[]> c : chunks.entrySet()) {
      byte[] data = c.getValue();
      int length = data.length + 1;
      int count = (length + 4 + 4095) / 4096;
      ByteBuffer body = ByteBuffer.allocate(count * 4096);
      body.putInt(length).put((byte) 1).put(data);
      sectors.add(body.array());
      header.putInt(4 * c.getKey(), (next << 8) | count);
      header.putInt(4096 + 4 * c.getKey(), 1);
      next += count;
    }
    try (var out = Files.newOutputStream(file)) {
      out.write(header.array());
      for (byte[] s : sectors) {
        out.write(s);
      }
    }
  }

  private Path world() throws IOException {
    Path folder = dir.resolve("world");
    Map<Integer, byte[]> chunks = new LinkedHashMap<>();
    for (int x = 0; x < 8; x++) {
      chunks.put(x, chunk(0, "minecraft:grass_block"));
    }
    chunks.put(8, chunk(0, "minecraft:white_concrete"));
    chunks.put(31, chunk(20 * 60 * 60, "minecraft:stone"));
    region(folder.resolve("region/r.0.0.mca"), chunks);
    return folder;
  }

  @Test
  void theMarginDoesNotSpreadFromChunksKeptOnlyForTheMargin() throws IOException {
    Path folder = dir.resolve("wide");
    Map<Integer, byte[]> chunks = new LinkedHashMap<>();
    for (int x = 0; x < 20; x++) {
      chunks.put(x, chunk(0, x == 0 ? "minecraft:white_concrete" : "minecraft:grass_block"));
    }
    region(folder.resolve("region/r.0.0.mca"), chunks);
    java.util.Set<Long> wanted = new java.util.LinkedHashSet<>();
    for (int x = 0; x < 20; x++) {
      wanted.add(Pruner.key(x, 0));
    }
    PrunePlan plan =
        new Pruner(null, null, clock, null, null, null, MapPublisher.NONE, dir, "x")
            .scan(folder, wanted, Map.of(), 6000, 2, "Admin");
    assertThat(plan.kept()).containsEntry("built", 1).containsEntry("margin", 2);
    assertThat(plan.chunks()).hasSize(17);
  }

  private PrunePlan plan(Path folder) throws IOException {
    java.util.Set<Long> wanted = new java.util.LinkedHashSet<>();
    for (int x = 0; x < 10; x++) {
      wanted.add(Pruner.key(x, 0));
    }
    wanted.add(Pruner.key(31, 0));
    Pruner pruner = new Pruner(null, null, clock, null, null, null, MapPublisher.NONE, dir, "x");
    return pruner.scan(folder, wanted, Map.of(), 5 * 60 * 20, 2, "Admin");
  }

  @Test
  void thePlanKeepsBuildsTimeSpentAndAMarginAroundThem() throws IOException {
    PrunePlan plan = plan(world());
    assertThat(plan.chunks()).extracting(PrunePlan.Chunk::x).containsExactly(0, 1, 2, 3, 4, 5);
    assertThat(plan.kept())
        .containsEntry("built", 1)
        .containsEntry("inhabited", 1)
        .containsEntry("margin", 2);
    assertThat(
            PrunePlan.keep(RegionFiles.raw(dir.resolve("world/region"), 9, 0), Optional.empty(), 0))
        .contains("absent");
  }

  @Test
  void atStartupChunksAreClearedTheBackupHoldsTheOriginalsAndAChangedOneIsSkipped()
      throws IOException {
    Path folder = world();
    Path seasons = dir.resolve("world/seasons");
    PrunePlan plan = plan(folder).confirmedNow();
    plan.write(seasons.resolve("data/prune.json"));
    byte[] before = Files.readAllBytes(folder.resolve("region/r.0.0.mca"));
    // A player went to chunk 3 between the plan and the restart.
    Map<Integer, byte[]> changed = new LinkedHashMap<>();
    for (int x = 0; x < 8; x++) {
      changed.put(x, chunk(x == 3 ? 40 : 0, "minecraft:grass_block"));
    }
    changed.put(8, chunk(0, "minecraft:white_concrete"));
    changed.put(31, chunk(20 * 60 * 60, "minecraft:stone"));
    region(folder.resolve("region/r.0.0.mca"), changed);
    byte[] restart = Files.readAllBytes(folder.resolve("region/r.0.0.mca"));
    PrunePlan.Result result = PruneRunner.run(seasons, clock, line -> {}).orElseThrow();
    assertThat(result.pruned()).isEqualTo(5);
    assertThat(result.skipped()).containsExactly("3,0");
    Path region = folder.resolve("region");
    assertThat(RegionFiles.raw(region, 0, 0)).isEmpty();
    assertThat(RegionFiles.raw(region, 3, 0)).isPresent();
    assertThat(RegionFiles.raw(region, 8, 0)).isPresent();
    assertThat(Files.readAllBytes(seasons.resolve(result.backup()).resolve("region/r.0.0.mca")))
        .isEqualTo(restart);
    assertThat(before).isNotEqualTo(restart);
    // Done once: a second start does nothing.
    assertThat(PruneRunner.run(seasons, clock, line -> {})).isEmpty();
  }

  @Test
  void aCrashPartWayIsPutBackFromTheBackupAndRunAgain() throws IOException {
    Path folder = world();
    Path entities = folder.resolve("entities/r.0.0.mca");
    Map<Integer, byte[]> none = new LinkedHashMap<>();
    none.put(0, chunk(0, "minecraft:air"));
    region(entities, none);
    Path seasons = dir.resolve("world/seasons");
    plan(folder).confirmedNow().write(seasons.resolve("data/prune.json"));
    byte[] original = Files.readAllBytes(folder.resolve("region/r.0.0.mca"));
    assertThatThrownBy(() ->
            PruneRunner.run(
                seasons,
                clock,
                line -> {},
                cleared -> {
                  if (cleared == 1) {
                    throw new IOException("crash");
                  }
                }))
        .hasMessage("crash");
    assertThat(PruneRunner.openBackup(seasons.resolve("data/prune.journal"))).isPresent();
    PrunePlan.Result result = PruneRunner.run(seasons, clock, line -> {}).orElseThrow();
    assertThat(result.pruned()).isEqualTo(6);
    assertThat(Files.readAllBytes(seasons.resolve(result.backup()).resolve("region/r.0.0.mca")))
        .isEqualTo(original);
    assertThat(RegionFiles.raw(folder.resolve("region"), 1, 0)).isEmpty();
  }

  @Test
  void aCrashWhileBackingUpNeverPutsAPartialCopyOverTheWorld() throws IOException {
    Path folder = world();
    Path entities = folder.resolve("entities/r.0.0.mca");
    Map<Integer, byte[]> none = new LinkedHashMap<>();
    none.put(0, chunk(0, "minecraft:air"));
    region(entities, none);
    Path seasons = dir.resolve("world/seasons");
    plan(folder).confirmedNow().write(seasons.resolve("data/prune.json"));
    byte[] original = Files.readAllBytes(folder.resolve("region/r.0.0.mca"));
    assertThatThrownBy(() ->
            PruneRunner.run(
                seasons,
                clock,
                line -> {},
                new PruneRunner.Crash() {
                  @Override
                  public void after(int cleared) {}

                  @Override
                  public void copied(int files) throws IOException {
                    throw new IOException("crash");
                  }
                }))
        .hasMessage("crash");
    PruneRunner.Open open =
        PruneRunner.openBackup(seasons.resolve("data/prune.journal")).orElseThrow();
    assertThat(open.backedUp()).isFalse();
    // As a power cut might leave it: the one copy made, cut short.
    Path copy = seasons.resolve(open.backup()).resolve("region/r.0.0.mca");
    if (Files.exists(copy)) {
      Files.write(copy, new byte[100]);
    }
    assertThat(Files.readAllBytes(folder.resolve("region/r.0.0.mca"))).isEqualTo(original);

    PrunePlan.Result result = PruneRunner.run(seasons, clock, line -> {}).orElseThrow();
    assertThat(result.pruned()).isEqualTo(6);
    // The new backup holds the whole original, and the partial one is kept aside, never used.
    assertThat(Files.readAllBytes(seasons.resolve(result.backup()).resolve("region/r.0.0.mca")))
        .isEqualTo(original);
    assertThat(seasons.resolve(open.backup() + "-partial")).isDirectory();
    assertThat(RegionFiles.raw(folder.resolve("region"), 1, 0)).isEmpty();
  }

  @Test
  void aPruneThatFinishedButWasntRecordedAsDoneIsNotPutBack() throws IOException {
    Path folder = world();
    Path seasons = dir.resolve("world/seasons");
    plan(folder).confirmedNow().write(seasons.resolve("data/prune.json"));
    var _ = PruneRunner.run(seasons, clock, line -> {}).orElseThrow();
    // The power went between writing the result and journalling PRUNE_DONE.
    Path journal = seasons.resolve("data/prune.journal");
    List<String> lines = Files.readAllLines(journal);
    Files.write(journal, lines.subList(0, lines.size() - 1));
    assertThat(PruneRunner.openBackup(journal).orElseThrow().backedUp()).isTrue();

    assertThat(PruneRunner.run(seasons, clock, line -> {})).isEmpty();
    assertThat(RegionFiles.raw(folder.resolve("region"), 1, 0)).isEmpty();
    assertThat(PruneRunner.openBackup(journal)).isEmpty();
  }
}
