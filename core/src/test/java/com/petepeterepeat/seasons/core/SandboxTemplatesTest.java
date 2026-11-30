// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.store.nbt.Nbt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The practice world's templates (M11 plan, P). */
class SandboxTemplatesTest {
  private static final Path FOLDER = Path.of("..", "templates", "sandbox");

  @Test
  void theCommittedFilesAreWhatTheGeneratorWrites() throws IOException {
    for (Map.Entry<String, byte[]> e : SandboxTemplates.all().entrySet()) {
      byte[] committed = Files.readAllBytes(FOLDER.resolve(e.getKey() + ".nbt"));
      assertThat(Nbt.canonical(Nbt.read(committed)))
          .as("%s.nbt: run ./gradlew :core:writeSandboxTemplates", e.getKey())
          .isEqualTo(Nbt.canonical(Nbt.read(e.getValue())));
    }
  }

  /** Whatever stands in for them, they go on the public site: no names, skins, signs or items. */
  @Test
  void theyHoldNoNamesSkinsSignsBooksOrItems() throws IOException {
    try (var files = Files.list(FOLDER)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".nbt")).toList()) {
        // NBT keeps its strings as they are, so a plain search of the uncompressed bytes finds
        // them.
        String text =
            new String(Nbt.canonical(Nbt.read(Files.readAllBytes(file))), StandardCharsets.UTF_8);
        assertThat(text)
            .as(file.toString())
            .doesNotContain("_sign", "player_head", "textures", "Items", "Book", "front_text");
      }
    }
  }
}
