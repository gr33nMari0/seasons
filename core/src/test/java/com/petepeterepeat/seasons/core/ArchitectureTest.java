// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.port.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The seams that keep Seasons map- and platform-agnostic (docs/architecture.md, 1.10.1). Each rule
 * here is one the spec makes (Architecture and engineering standards; Multi-platform design), so a
 * change that would tie the core to one game, platform or map fails the build rather than a port
 * years later.
 */
class ArchitectureTest {
  private static final Path CORE = Path.of("src", "main", "java");
  private static final Path API = Path.of("..", "api", "src", "main", "java");
  private static final Path GUIDE = Path.of("..", "docs", "architecture.md");

  /** Game, platform and map packages: never in the core or the API. */
  private static final List<String> PLATFORM_PACKAGES =
      List.of(
          "org.bukkit",
          "io.papermc",
          "com.destroystokyo",
          "net.kyori",
          "net.minecraft",
          "com.mojang",
          "net.fabricmc",
          "net.neoforged",
          "net.minecraftforge",
          "org.spongepowered.api",
          "org.spongepowered.asm",
          "de.bluecolored",
          "org.dynmap",
          "xyz.jpenilla.squaremap",
          "com.github.kokorin",
          "io.github.pluginmapper",
          "net.pl3x");

  /**
   * Plugins the core still names through World's escape hatches: debt D2 in docs/architecture.md.
   * Shrink this list; never add to it.
   */
  private static final Set<String> NAMED_PLUGINS_ALLOWED = Set.of("chunky");

  private static final Pattern IMPORT = Pattern.compile("(?m)^import\\s+(?:static\\s+)?([\\w.]+)");
  private static final Pattern NAMED_PLUGIN =
      Pattern.compile("\\.(?:pluginEnabled|console)\\(\\s*\"\\s*([A-Za-z][\\w-]*)");

  @Test
  void theCoreImportsNoGameOrPlatformPackage() {
    assertThat(imports(CORE, PLATFORM_PACKAGES)).as("platform imports in core").isEmpty();
  }

  @Test
  void theApiIsPlainJava() {
    List<String> found = new ArrayList<>();
    for (Path file : javaFiles(API)) {
      Matcher m = IMPORT.matcher(read(file));
      while (m.find()) {
        String name = m.group(1);
        if (!name.startsWith("java.")
            && !name.startsWith("org.jspecify.")
            && !name.startsWith("com.petepeterepeat.seasons.api")) {
          found.add(API.relativize(file) + ": " + name);
        }
      }
    }
    assertThat(found).as("imports in api beyond Java and JSpecify").isEmpty();
  }

  @Test
  void theCoreNamesNoOtherPluginButTheRecordedDebts() {
    Set<String> named = new TreeSet<>();
    for (Path file : javaFiles(CORE)) {
      Matcher m = NAMED_PLUGIN.matcher(read(file));
      while (m.find()) {
        named.add(m.group(1).toLowerCase(java.util.Locale.ROOT));
      }
    }
    assertThat(named)
        .as("plugins the core names; a map or plugin goes behind a seam (docs/architecture.md)")
        .isSubsetOf(NAMED_PLUGINS_ALLOWED);
  }

  @Test
  void everyPortIsAnInterfaceInThePortPackage() {
    for (RecordComponent c : Platform.class.getRecordComponents()) {
      Class<?> type = c.getType();
      if (type == String.class) {
        continue;
      }
      assertThat(type.getPackageName()).as(c.getName()).isEqualTo(Platform.class.getPackageName());
      if (type != com.petepeterepeat.seasons.core.port.Capabilities.class) {
        assertThat(type.isInterface()).as(c.getName() + " is an interface").isTrue();
      }
    }
  }

  @Test
  void theArchitectureGuideHasARowForEveryPort() {
    String guide = read(GUIDE);
    List<String> missing = new ArrayList<>();
    for (RecordComponent c : Platform.class.getRecordComponents()) {
      if (c.getType() == String.class) {
        continue;
      }
      if (!guide.contains("| `" + c.getType().getSimpleName() + "` |")) {
        missing.add(c.getType().getSimpleName());
      }
    }
    assertThat(missing).as("ports without a row in docs/architecture.md").isEmpty();
  }

  private static List<String> imports(Path root, List<String> forbidden) {
    List<String> found = new ArrayList<>();
    for (Path file : javaFiles(root)) {
      Matcher m = IMPORT.matcher(read(file));
      while (m.find()) {
        String name = m.group(1);
        if (forbidden.stream().anyMatch(p -> name.equals(p) || name.startsWith(p + "."))) {
          found.add(root.relativize(file) + ": " + name);
        }
      }
      // Fully qualified uses, such as org.bukkit.Bukkit.getServer(), outside comments.
      for (String line : read(file).lines().toList()) {
        String code = line.strip();
        if (code.startsWith("*") || code.startsWith("//") || code.startsWith("/*")) {
          continue;
        }
        for (String p : forbidden) {
          if (code.contains(p + ".") && !code.startsWith("import")) {
            found.add(root.relativize(file) + ": " + code);
          }
        }
      }
    }
    return found;
  }

  private static List<Path> javaFiles(Path root) {
    assertThat(root).as("source folder").isDirectory();
    try (Stream<Path> files = Files.walk(root)) {
      return files.filter(p -> p.toString().endsWith(".java")).sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String read(Path file) {
    try {
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
