// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import com.petepeterepeat.seasons.core.store.AtomicFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Copies of Seasons' files at a checkpoint (M11 plan, S2): its settings and Seasons Web's, and the
 * Hall, seasons, zones and markers in the world. Never a secret, and never what holds items or
 * players: archives, vaults, the journal, the museum's store and player records stay as they are.
 * Writer thread only.
 */
final class Checkpoints {
  /** Under {@code <world>/seasons}: folders and files a checkpoint holds. */
  private static final List<String> WORLD =
      List.of(
          "galleries",
          "seasons",
          "templates",
          "hall.yml",
          "links.yml",
          "markers.yml",
          "data/season.json");

  private static final String SECRETS = "secrets.yml";

  private final Path world;
  private final Path config;
  private final Path directory;

  /**
   * @param world {@code <world>/seasons}
   * @param config {@code plugins/Seasons}
   */
  Checkpoints(Path world, Path config) {
    this.world = world;
    this.config = config;
    this.directory = world.resolve("setup").resolve("checkpoints");
  }

  Path folder(String name) {
    return directory.resolve(name);
  }

  /** Where the blocks changed after a checkpoint are written. */
  Path blocks(String name) {
    return folder(name).resolve("blocks.tsv");
  }

  /** The live files a checkpoint covers, by their path inside it. */
  private List<Source> sources() {
    List<Source> found = new ArrayList<>();
    for (String path : WORLD) {
      found.add(new Source("world/" + path, world.resolve(path)));
    }
    found.add(new Source("config", config));
    found.add(new Source("web", config.resolveSibling("SeasonsWeb")));
    return found;
  }

  private record Source(String inside, Path live) {
    boolean settings() {
      return inside.equals("config") || inside.equals("web");
    }
  }

  void take(String name) throws IOException {
    Path to = folder(name);
    delete(to);
    Files.createDirectories(to);
    for (Source source : sources()) {
      for (Path file : files(source)) {
        Path target = target(to, source, file);
        Files.createDirectories(target.getParent());
        Files.copy(file, target);
      }
    }
  }

  /** What restoring a checkpoint would change, by path. */
  List<String> changes(String name) throws IOException {
    List<String> out = new ArrayList<>();
    Path from = folder(name);
    for (Source source : sources()) {
      Set<Path> seen = new HashSet<>();
      for (Path file : files(source)) {
        Path kept = target(from, source, file);
        seen.add(kept);
        if (Files.notExists(kept)) {
          out.add("- " + label(source, file));
        } else if (Files.mismatch(file, kept) != -1) {
          out.add("~ " + label(source, file));
        }
      }
      for (Path kept : kept(from, source)) {
        if (!seen.contains(kept)) {
          out.add("+ " + label(source, live(from, source, kept)));
        }
      }
    }
    out.sort(Comparator.naturalOrder());
    return out;
  }

  /** Puts every file back as it was at a checkpoint, removing the ones made since. */
  void restore(String name) throws IOException {
    Path from = folder(name);
    if (!Files.isDirectory(from)) {
      throw new IOException("checkpoint " + name + " is gone");
    }
    for (Source source : sources()) {
      for (Path file : files(source)) {
        if (Files.notExists(target(from, source, file))) {
          Files.delete(file);
        }
      }
      for (Path kept : kept(from, source)) {
        Path live = live(from, source, kept);
        Files.createDirectories(live.getParent());
        AtomicFiles.write(live, Files.readAllBytes(kept));
      }
    }
  }

  void remove(String name) throws IOException {
    delete(folder(name));
  }

  private String label(Source source, Path live) {
    if (source.settings()) {
      return (source.inside().equals("web") ? "SeasonsWeb/" : "Seasons/") + live.getFileName();
    }
    return world.relativize(live).toString();
  }

  /** The live files of one source: of a settings folder, its own YAML files but the secrets. */
  private static List<Path> files(Source source) throws IOException {
    if (!Files.exists(source.live())) {
      return List.of();
    }
    if (Files.isRegularFile(source.live())) {
      return List.of(source.live());
    }
    if (source.settings()) {
      try (Stream<Path> found = Files.list(source.live())) {
        return found
            .filter(Files::isRegularFile)
            .filter(p -> p.getFileName().toString().endsWith(".yml"))
            .filter(p -> !p.getFileName().toString().equals(SECRETS))
            .sorted()
            .toList();
      }
    }
    try (Stream<Path> found = Files.walk(source.live())) {
      return found.filter(Files::isRegularFile).sorted().toList();
    }
  }

  private static List<Path> kept(Path from, Source source) throws IOException {
    Path at = from.resolve(source.inside());
    if (Files.isRegularFile(at)) {
      return List.of(at);
    }
    if (!Files.isDirectory(at)) {
      return List.of();
    }
    try (Stream<Path> found = Files.walk(at)) {
      return found.filter(Files::isRegularFile).sorted().toList();
    }
  }

  private static Path target(Path folder, Source source, Path live) {
    return folder.resolve(source.inside()).resolve(source.live().relativize(live).toString());
  }

  private static Path live(Path folder, Source source, Path kept) {
    return source.live().resolve(folder.resolve(source.inside()).relativize(kept).toString());
  }

  private static void delete(Path folder) throws IOException {
    if (Files.notExists(folder)) {
      return;
    }
    try (Stream<Path> found = Files.walk(folder)) {
      for (Path path : found.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }
}
