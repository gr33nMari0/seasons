// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.store.AtomicFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Carries out a confirmed prune (M13) at startup, before any world loads, when nothing has the
 * region files open: Paper's plugin bootstrap calls it first. Each affected region, entities and
 * POI file is copied to {@code backups/prune-<time>/} first; then each chunk whose stored bytes are
 * still as planned has its entries cleared, and one that changed is skipped. Region files left
 * empty are moved into the backup, not deleted.
 *
 * <p>It is journalled in {@code data/prune.journal}: {@code PRUNE_STARTED} with the backup, {@code
 * PRUNE_BACKED_UP} once every copy is complete and on disk, then {@code PRUNE_DONE}. Nothing in the
 * world changes before {@code PRUNE_BACKED_UP}. A start that finds a prune not done looks at how
 * far it got:
 *
 * <ul>
 *   <li>started but not backed up: the world wasn't touched, so the partial backup is set aside and
 *       nothing is put back (a part-copied backup must never overwrite the world);
 *   <li>backed up: every backed-up file is put back, so the world is as the backup has it;
 *   <li>its result already written to the plan: it finished, and only {@code PRUNE_DONE} was
 *       missing, which is added.
 * </ul>
 *
 * <p>Then a plan with no result is carried out again from the start. Either way the world ends as
 * the plan or as the backup, never half.
 */
public final class PruneRunner {
  static final String STARTED = "PRUNE_STARTED";
  static final String BACKED_UP = "PRUNE_BACKED_UP";
  static final String DONE = "PRUNE_DONE";
  static final List<String> FOLDERS = List.of("region", "entities", "poi");
  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  /** For tests: stops after so many files have been cleared, as a crash would. */
  interface Crash {
    void after(int cleared) throws IOException;

    /** Stops after so many files have been copied into the backup. */
    default void copied(int files) throws IOException {}
  }

  /** A prune started and not done: its backup, and whether every copy was made. */
  record Open(String backup, boolean backedUp) {}

  private PruneRunner() {}

  /**
   * Runs a confirmed plan in {@code <world>/seasons/data/prune.json}, if there is one not done.
   *
   * @param seasons {@code <world>/seasons}
   * @param log where each step is told, such as the bootstrap's logger
   * @return the result, if a plan was carried out now
   */
  public static Optional<PrunePlan.Result> run(Path seasons, Clock clock, Consumer<String> log)
      throws IOException {
    return run(seasons, clock, log, cleared -> {});
  }

  static Optional<PrunePlan.Result> run(
      Path seasons, Clock clock, Consumer<String> log, Crash crash) throws IOException {
    Path planFile = seasons.resolve("data/prune.json");
    Path journal = seasons.resolve("data/prune.journal");
    Optional<PrunePlan> read = PrunePlan.read(planFile);
    Optional<Open> open = openBackup(journal);
    if (open.isPresent()) {
      String name = open.get().backup();
      boolean finished =
          read.flatMap(PrunePlan::result).filter(r -> r.backup().equals(name)).isPresent();
      if (finished) {
        log.accept("The last prune finished; recording that it did");
        append(journal, DONE + " " + name);
      } else if (open.get().backedUp()) {
        log.accept("A prune was cut short; putting back " + name + " first");
        restore(seasons.resolve(name), Path.of(read.map(PrunePlan::folder).orElse("")));
        append(journal, DONE + " rolled-back");
      } else {
        // Cut short while copying: nothing in the world changed, and the copies may be partial.
        log.accept(
            "A prune was cut short before it changed anything; its partial backup is set"
                + " aside");
        setAside(seasons.resolve(name));
        append(journal, DONE + " rolled-back");
      }
    }
    if (read.isEmpty() || !read.get().confirmed() || read.get().result().isPresent()) {
      return Optional.empty();
    }
    PrunePlan plan = read.get();
    Path folder = Path.of(plan.folder());
    if (!Files.isDirectory(folder.resolve("region"))) {
      log.accept("The prune's world folder " + folder + " isn't there; nothing pruned");
      PrunePlan.Result none = new PrunePlan.Result(clock.instant(), 0, List.of(), "", 0, false);
      plan.withResult(none).write(planFile);
      return Optional.of(none);
    }
    Instant at = clock.instant();
    String backupName = "backups/prune-" + STAMP.format(at);
    Path backup = seasons.resolve(backupName);
    append(journal, STARTED + " " + backupName);
    Map<String, List<int[]>> byFile = new LinkedHashMap<>();
    List<String> skipped = new ArrayList<>();
    List<PrunePlan.Chunk> going = new ArrayList<>();
    for (PrunePlan.Chunk c : plan.chunks()) {
      String region = RegionFiles.hash(RegionFiles.raw(folder.resolve("region"), c.x(), c.z()));
      String entities = RegionFiles.hash(RegionFiles.raw(folder.resolve("entities"), c.x(), c.z()));
      String poi = RegionFiles.hash(RegionFiles.raw(folder.resolve("poi"), c.x(), c.z()));
      if (!region.equals(c.region()) || !entities.equals(c.entities()) || !poi.equals(c.poi())) {
        skipped.add(c.x() + "," + c.z());
        continue;
      }
      going.add(c);
      for (String sub : FOLDERS) {
        Path file = RegionFiles.file(folder.resolve(sub), c.x(), c.z());
        if (Files.isRegularFile(file)) {
          byFile
              .computeIfAbsent(sub + "/" + file.getFileName(), k -> new ArrayList<>())
              .add(new int[] {c.x(), c.z()});
        }
      }
    }
    int copied = 0;
    for (String relative : byFile.keySet()) {
      AtomicFiles.copy(folder.resolve(relative), backup.resolve(relative));
      copied++;
      crash.copied(copied);
    }
    // Only now, with every copy complete and on disk, may the world change.
    append(journal, BACKED_UP + " " + backupName);
    int cleared = 0;
    int emptied = 0;
    for (Map.Entry<String, List<int[]>> entry : byFile.entrySet()) {
      Path file = folder.resolve(entry.getKey());
      RegionFiles.clear(file, entry.getValue());
      cleared++;
      crash.after(cleared);
      if (RegionFiles.empty(file)) {
        Path moved = backup.resolve("emptied").resolve(entry.getKey());
        Files.createDirectories(moved.getParent());
        Files.move(file, moved, StandardCopyOption.REPLACE_EXISTING);
        emptied++;
      }
    }
    PrunePlan.Result result =
        new PrunePlan.Result(clock.instant(), going.size(), skipped, backupName, emptied, false);
    plan.withResult(result).write(planFile);
    append(journal, DONE + " " + backupName);
    log.accept(
        "Pruned "
            + going.size()
            + " chunks of candidates' land nobody chose; "
            + skipped.size()
            + " changed since the plan and were kept; the originals are in "
            + backupName);
    return Optional.of(result);
  }

  /** The prune started and not done, if the journal ends with one. */
  static Optional<Open> openBackup(Path journal) throws IOException {
    if (!Files.exists(journal)) {
      return Optional.empty();
    }
    Optional<Open> open = Optional.empty();
    for (String stamped : Files.readAllLines(journal, StandardCharsets.UTF_8)) {
      int space = stamped.indexOf(' ');
      String line = space < 0 ? stamped : stamped.substring(space + 1);
      if (line.startsWith(STARTED + " ")) {
        open = Optional.of(new Open(line.substring(STARTED.length() + 1).strip(), false));
      } else if (line.startsWith(BACKED_UP + " ")) {
        String name = line.substring(BACKED_UP.length() + 1).strip();
        open = open.filter(o -> o.backup().equals(name)).map(o -> new Open(name, true));
      } else if (line.startsWith(DONE)) {
        open = Optional.empty();
      }
    }
    return open;
  }

  /** Renames a partial backup out of the way, so it's never mistaken for a whole one. */
  private static void setAside(Path backup) throws IOException {
    if (Files.isDirectory(backup)) {
      Path aside = backup.resolveSibling(backup.getFileName() + "-partial");
      int n = 1;
      while (Files.exists(aside)) {
        aside = backup.resolveSibling(backup.getFileName() + "-partial-" + n++);
      }
      Files.move(backup, aside);
    }
  }

  /** Puts every backed-up file back where it was. */
  static void restore(Path backup, Path folder) throws IOException {
    if (!Files.isDirectory(backup) || folder.toString().isEmpty()) {
      return;
    }
    for (String sub : FOLDERS) {
      Path from = backup.resolve(sub);
      if (!Files.isDirectory(from)) {
        continue;
      }
      try (Stream<Path> files = Files.list(from)) {
        for (Path file : files.toList()) {
          String name = file.getFileName().toString();
          if (name.endsWith(".tmp")) {
            continue;
          }
          AtomicFiles.copy(file, folder.resolve(sub).resolve(name));
        }
      }
    }
  }

  private static void append(Path journal, String line) throws IOException {
    Files.createDirectories(journal.getParent());
    Files.writeString(
        journal,
        Instant.now().toString() + " " + line + "\n",
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND,
        StandardOpenOption.SYNC);
  }
}
