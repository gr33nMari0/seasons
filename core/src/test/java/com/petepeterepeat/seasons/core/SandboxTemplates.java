// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The practice world's buildings (M11 plan, P), written as code so they can be reviewed, until the
 * owner's own Hall is exported in their place. Run {@code ./gradlew :core:writeSandboxTemplates} to
 * write them into {@code templates/sandbox/}; SandboxTemplatesTest checks the committed files
 * match. They carry no names, skins, signs, books or items.
 */
public final class SandboxTemplates {
  private static final String FLOOR = "minecraft:polished_andesite";
  private static final String WALL = "minecraft:stone_bricks";
  private static final String PILLAR = "minecraft:chiseled_stone_bricks";
  private static final String LIGHT = "minecraft:sea_lantern";

  private SandboxTemplates() {}

  /** A 17 × 7 × 17 hall with a doorway in each side, 5 wide. */
  static byte[] hub() {
    StructureBuilder b = new StructureBuilder(17, 7, 17);
    room(b, 17, 7, 17);
    for (int i = 6; i <= 10; i++) {
      b.fill(i, 1, 0, i, 4, 0, "minecraft:air");
      b.fill(i, 1, 16, i, 4, 16, "minecraft:air");
      b.fill(0, 1, i, 0, 4, i, "minecraft:air");
      b.fill(16, 1, i, 16, 4, i, "minecraft:air");
    }
    for (int x : new int[] {3, 13}) {
      for (int z : new int[] {3, 13}) {
        b.fill(x, 1, z, x, 5, z, PILLAR);
        b.block(x, 3, z, LIGHT);
      }
    }
    return b.build();
  }

  /**
   * A 25 × 6 × 13 wing: a hallway 3 wide along x with four cells of 5 × 4 × 4 on each side, open to
   * the hallway. Finished, each cell has a barrel for its archive and a lectern for its plaque.
   */
  static byte[] wing(boolean finished) {
    StructureBuilder b = new StructureBuilder(25, 6, 13);
    room(b, 25, 6, 13);
    b.fill(0, 1, 5, 0, 4, 7, "minecraft:air");
    b.fill(24, 1, 5, 24, 4, 7, "minecraft:air");
    for (int x = 0; x <= 24; x += 6) {
      b.fill(x, 1, 1, x, 4, 4, WALL);
      b.fill(x, 1, 8, x, 4, 11, WALL);
    }
    for (int x = 3; x < 24; x += 6) {
      b.block(x, 5, 3, LIGHT);
      b.block(x, 5, 9, LIGHT);
      if (finished) {
        for (int z : new int[] {1, 11}) {
          b.block(
              x - 2,
              1,
              z,
              "minecraft:barrel",
              Map.of("facing", "up", "open", "false"),
              Map.of("id", "minecraft:barrel"));
          b.block(
              x + 2,
              1,
              z,
              "minecraft:lectern",
              Map.of("facing", z == 1 ? "south" : "north", "has_book", "false", "powered", "false"),
              Map.of("id", "minecraft:lectern"));
        }
      }
    }
    return b.build();
  }

  /** A 13 × 6 × 13 room with three plinths. */
  static byte[] museum() {
    StructureBuilder b = new StructureBuilder(13, 6, 13);
    room(b, 13, 6, 13);
    b.fill(5, 1, 0, 7, 4, 0, "minecraft:air");
    for (int x : new int[] {3, 6, 9}) {
      b.block(x, 1, 8, "minecraft:quartz_block");
    }
    b.block(6, 5, 6, LIGHT);
    return b.build();
  }

  /** A 11 × 6 × 9 house: somebody's old base, to draw a zone around. */
  static byte[] oldBase() {
    StructureBuilder b = new StructureBuilder(11, 6, 9);
    b.fill(0, 1, 0, 10, 4, 8, "minecraft:oak_planks");
    b.fill(1, 1, 1, 9, 4, 7, "minecraft:air");
    b.fill(0, 0, 0, 10, 0, 8, "minecraft:cobblestone");
    b.fill(0, 5, 0, 10, 5, 8, "minecraft:spruce_planks");
    b.fill(5, 1, 0, 5, 2, 0, "minecraft:air");
    b.block(2, 1, 6, "minecraft:crafting_table");
    b.block(
        3,
        1,
        6,
        "minecraft:furnace",
        Map.of("facing", "north", "lit", "false"),
        Map.of("id", "minecraft:furnace"));
    return b.build();
  }

  private static void room(StructureBuilder b, int x, int y, int z) {
    b.fill(0, 1, 0, x - 1, y - 2, z - 1, WALL);
    b.fill(1, 1, 1, x - 2, y - 2, z - 2, "minecraft:air");
    b.fill(0, 0, 0, x - 1, 0, z - 1, FLOOR);
    b.fill(0, y - 1, 0, x - 1, y - 1, z - 1, WALL);
  }

  static Map<String, byte[]> all() {
    Map<String, byte[]> all = new LinkedHashMap<>();
    all.put("hub", hub());
    all.put("wing", wing(true));
    all.put("wing_empty", wing(false));
    all.put("museum", museum());
    all.put("old_base", oldBase());
    return all;
  }

  /** Writes them into a directory, by default the repository's {@code templates/sandbox/}. */
  public static void main(String[] args) throws IOException {
    Path directory = Path.of(args.length > 0 ? args[0] : "templates/sandbox");
    Files.createDirectories(directory);
    for (Map.Entry<String, byte[]> e : all().entrySet()) {
      Files.write(directory.resolve(e.getKey() + ".nbt"), e.getValue());
    }
  }
}
