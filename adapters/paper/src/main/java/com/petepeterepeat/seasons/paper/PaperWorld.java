// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.port.BlockInfo;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.World;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.type.NoteBlock;
import org.bukkit.inventory.ItemStack;

final class PaperWorld implements World {
  private final @org.jspecify.annotations.Nullable PaperText text;

  PaperWorld() {
    this(null);
  }

  PaperWorld(@org.jspecify.annotations.Nullable PaperText text) {
    this.text = text;
  }

  @Override
  public CompletableFuture<Long> inhabited(Position position) {
    Location at = PaperPositions.toLocation(position);
    return at.getWorld()
        .getChunkAtAsync(at, false)
        .thenApply(chunk -> chunk == null ? 0L : chunk.getInhabitedTime());
  }

  @Override
  public String blockData(Position position) {
    return isLoaded(position)
        ? PaperPositions.toLocation(position).getBlock().getBlockData().getAsString(false)
        : "minecraft:air";
  }

  @Override
  public void setBlockData(Position position, String data) {
    PaperPositions.toLocation(position)
        .getBlock()
        .setBlockData(org.bukkit.Bukkit.createBlockData(data), false);
  }

  @Override
  public List<String> keepsIn(Position min, Position max) {
    org.bukkit.World world = world(min.dimension());
    List<String> found = new java.util.ArrayList<>();
    for (int cx = min.blockX() >> 4; cx <= max.blockX() >> 4; cx++) {
      for (int cz = min.blockZ() >> 4; cz <= max.blockZ() >> 4; cz++) {
        for (org.bukkit.block.BlockState state : world.getChunkAt(cx, cz).getTileEntities()) {
          if (inside(state.getX(), state.getY(), state.getZ(), min, max) && holdsItems(state)) {
            found.add(
                state.getType().getKey()
                    + " at "
                    + state.getX()
                    + " "
                    + state.getY()
                    + " "
                    + state.getZ());
          }
        }
      }
    }
    org.bukkit.util.BoundingBox box =
        new org.bukkit.util.BoundingBox(
            min.blockX(),
            min.blockY(),
            min.blockZ(),
            max.blockX() + 1,
            max.blockY() + 1,
            max.blockZ() + 1);
    for (org.bukkit.entity.Entity entity : world.getNearbyEntities(box)) {
      if (entity instanceof org.bukkit.entity.Player || seasons(entity)) {
        continue;
      }
      Location at = entity.getLocation();
      found.add(
          entity.getType().getKey()
              + " at "
              + at.getBlockX()
              + " "
              + at.getBlockY()
              + " "
              + at.getBlockZ());
    }
    return found;
  }

  private static boolean inside(int x, int y, int z, Position min, Position max) {
    return x >= min.blockX()
        && x <= max.blockX()
        && y >= min.blockY()
        && y <= max.blockY()
        && z >= min.blockZ()
        && z <= max.blockZ();
  }

  /** Whether a block keeps items of its own: a container's, a lectern's book, a jukebox's disc. */
  private static boolean holdsItems(org.bukkit.block.BlockState state) {
    if (state instanceof org.bukkit.block.Jukebox jukebox) {
      return jukebox.hasRecord();
    }
    if (state instanceof org.bukkit.block.Campfire campfire) {
      for (int slot = 0; slot < campfire.getSize(); slot++) {
        ItemStack item = campfire.getItem(slot);
        if (item != null && !item.isEmpty()) {
          return true;
        }
      }
      return false;
    }
    if (state instanceof org.bukkit.block.BrushableBlock brushable) {
      return !brushable.getItem().isEmpty();
    }
    if (state instanceof org.bukkit.inventory.BlockInventoryHolder holder) {
      return !holder.getInventory().isEmpty();
    }
    return false;
  }

  /** Whether an entity is one Seasons made and keeps: a display, an outline, a marked pet. */
  private static boolean seasons(org.bukkit.entity.Entity entity) {
    return entity.getPersistentDataContainer().getKeys().stream()
        .anyMatch(key -> key.getNamespace().equals(SEASONS_NAMESPACE));
  }

  /** The namespace of every key Seasons marks its own entities with: the plugin's name. */
  private static final String SEASONS_NAMESPACE = "seasons";

  @Override
  public byte[] capture(Position min, Position max) {
    org.bukkit.structure.StructureManager structures = org.bukkit.Bukkit.getStructureManager();
    org.bukkit.structure.Structure structure = structures.createStructure();
    structure.fill(
        PaperPositions.toLocation(
            Position.of(min.dimension(), min.blockX(), min.blockY(), min.blockZ())),
        new org.bukkit.util.BlockVector(
            max.blockX() - min.blockX() + 1,
            max.blockY() - min.blockY() + 1,
            max.blockZ() - min.blockZ() + 1),
        false);
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    try {
      structures.saveStructure(out, structure);
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  @Override
  public void restore(byte[] snapshot, Position min) {
    org.bukkit.structure.Structure structure;
    try {
      structure =
          org.bukkit.Bukkit.getStructureManager()
              .loadStructure(new java.io.ByteArrayInputStream(snapshot));
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
    structure.place(
        PaperPositions.toLocation(
            Position.of(min.dimension(), min.blockX(), min.blockY(), min.blockZ())),
        false,
        org.bukkit.block.structure.StructureRotation.NONE,
        org.bukkit.block.structure.Mirror.NONE,
        0,
        1.0f,
        new java.util.Random());
  }

  /** Whether a move is placing a cell's contents now, entities included; server thread only. */
  private static boolean placingWhole;

  /**
   * Whether a cell move is placing its snapshot this moment, so the Hall guard lets the armour
   * stands and other creatures it brings be placed: they were in the Hall already (M14).
   */
  static boolean placingWhole() {
    return placingWhole;
  }

  @Override
  public byte[] captureWhole(Position min, Position max) {
    org.bukkit.structure.StructureManager structures = org.bukkit.Bukkit.getStructureManager();
    org.bukkit.structure.Structure structure = structures.createStructure();
    // With entities: the game leaves players out; Seasons' own are left out when placed.
    structure.fill(
        PaperPositions.toLocation(
            Position.of(min.dimension(), min.blockX(), min.blockY(), min.blockZ())),
        new org.bukkit.util.BlockVector(
            max.blockX() - min.blockX() + 1,
            max.blockY() - min.blockY() + 1,
            max.blockZ() - min.blockZ() + 1),
        true);
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    try {
      structures.saveStructure(out, structure);
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  @Override
  public void placeWhole(byte[] snapshot, Position min, Position max, int quarterTurns) {
    org.bukkit.structure.Structure structure;
    try {
      structure =
          org.bukkit.Bukkit.getStructureManager()
              .loadStructure(new java.io.ByteArrayInputStream(snapshot));
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
    for (org.bukkit.entity.Entity entity : decoration(min, max)) {
      entity.remove();
    }
    org.bukkit.util.BlockVector size = structure.getSize();
    int sx = size.getBlockX();
    int sz = size.getBlockZ();
    int turn = Math.floorMod(quarterTurns, 4);
    // The game turns a structure about its first corner; this corner lands it on the box.
    int ox =
        switch (turn) {
          case 1 -> sz - 1;
          case 2 -> sx - 1;
          default -> 0;
        };
    int oz =
        switch (turn) {
          case 2 -> sz - 1;
          case 3 -> sx - 1;
          default -> 0;
        };
    org.bukkit.block.structure.StructureRotation rotation =
        switch (turn) {
          case 1 -> org.bukkit.block.structure.StructureRotation.CLOCKWISE_90;
          case 2 -> org.bukkit.block.structure.StructureRotation.CLOCKWISE_180;
          case 3 -> org.bukkit.block.structure.StructureRotation.COUNTERCLOCKWISE_90;
          default -> org.bukkit.block.structure.StructureRotation.NONE;
        };
    // Seasons' own displays in the box now, which stay; any the snapshot brings are removed.
    java.util.Set<java.util.UUID> before = new java.util.HashSet<>();
    for (org.bukkit.entity.Entity entity : inBox(min, max)) {
      if (seasons(entity)) {
        before.add(entity.getUniqueId());
      }
    }
    placingWhole = true;
    try {
      structure.place(
          PaperPositions.toLocation(
              Position.of(min.dimension(), min.blockX() + ox, min.blockY(), min.blockZ() + oz)),
          true,
          rotation,
          org.bukkit.block.structure.Mirror.NONE,
          0,
          1.0f,
          new java.util.Random());
    } finally {
      placingWhole = false;
    }
    for (org.bukkit.entity.Entity entity : inBox(min, max)) {
      if (seasons(entity) && !before.contains(entity.getUniqueId())) {
        entity.remove();
      }
    }
  }

  @Override
  public void emptyForMove(Position min, Position max) {
    org.bukkit.World world =
        PaperPositions.toLocation(
                Position.of(min.dimension(), min.blockX(), min.blockY(), min.blockZ()))
            .getWorld();
    for (int cx = min.blockX() >> 4; cx <= max.blockX() >> 4; cx++) {
      for (int cz = min.blockZ() >> 4; cz <= max.blockZ() >> 4; cz++) {
        for (org.bukkit.block.BlockState state : world.getChunkAt(cx, cz).getTileEntities()) {
          if (inside(state.getX(), state.getY(), state.getZ(), min, max)) {
            empty(state);
          }
        }
      }
    }
    for (org.bukkit.entity.Entity entity : decoration(min, max)) {
      entity.remove();
    }
  }

  /** Takes every item out of a block that holds them, nothing dropped. */
  private static void empty(org.bukkit.block.BlockState state) {
    if (state instanceof org.bukkit.block.Jukebox jukebox) {
      jukebox.getInventory().clear();
    } else if (state instanceof org.bukkit.block.Campfire campfire) {
      for (int slot = 0; slot < campfire.getSize(); slot++) {
        campfire.setItem(slot, null);
      }
      campfire.update(true, false);
    } else if (state instanceof org.bukkit.block.BrushableBlock brushable) {
      brushable.setItem(null);
      brushable.update(true, false);
    } else if (state instanceof org.bukkit.inventory.BlockInventoryHolder holder) {
      holder.getInventory().clear();
    }
  }

  @Override
  public List<String> decorationIn(Position min, Position max) {
    List<String> found = new java.util.ArrayList<>();
    for (org.bukkit.entity.Entity entity : decoration(min, max)) {
      Location at = entity.getLocation();
      found.add(
          entity.getType().getKey()
              + " at "
              + at.getBlockX()
              + " "
              + at.getBlockY()
              + " "
              + at.getBlockZ());
    }
    java.util.Collections.sort(found);
    return found;
  }

  /**
   * The entities in a box a move takes with it: all but players and Seasons' own, those whose
   * bounding box reaches into it, as the game's structures take them.
   */
  private static List<org.bukkit.entity.Entity> decoration(Position min, Position max) {
    List<org.bukkit.entity.Entity> out = new java.util.ArrayList<>();
    for (org.bukkit.entity.Entity entity : inBox(min, max)) {
      if (!(entity instanceof org.bukkit.entity.Player) && !seasons(entity)) {
        out.add(entity);
      }
    }
    return out;
  }

  /** Every entity whose bounding box reaches into a box. */
  private static java.util.Collection<org.bukkit.entity.Entity> inBox(Position min, Position max) {
    Location corner =
        PaperPositions.toLocation(
            Position.of(min.dimension(), min.blockX(), min.blockY(), min.blockZ()));
    org.bukkit.util.BoundingBox box =
        new org.bukkit.util.BoundingBox(
            min.blockX(),
            min.blockY(),
            min.blockZ(),
            max.blockX() + 1,
            max.blockY() + 1,
            max.blockZ() + 1);
    return corner.getWorld().getNearbyEntities(box);
  }

  @Override
  public void playNote(Position block) {
    Location at = PaperPositions.toLocation(block);
    if (at.getBlock().getBlockData() instanceof NoteBlock note) {
      at.getWorld().playNote(at, note.getInstrument(), note.getNote());
    }
  }

  @Override
  public boolean writeSignLine(
      Position at, int line, com.petepeterepeat.seasons.core.message.Message message) {
    Optional<org.bukkit.block.Sign> sign = sign(at);
    if (sign.isEmpty() || text == null || line < 0 || line > 3) {
      return false;
    }
    sign.get().getSide(org.bukkit.block.sign.Side.FRONT).line(line, text.render(message).compact());
    sign.get().update(true, false);
    return true;
  }

  @Override
  public boolean glowSign(Position at, boolean glowing) {
    Optional<org.bukkit.block.Sign> sign = sign(at);
    if (sign.isEmpty()) {
      return false;
    }
    sign.get().getSide(org.bukkit.block.sign.Side.FRONT).setGlowingText(glowing);
    sign.get().update(true, false);
    return true;
  }

  private static Optional<org.bukkit.block.Sign> sign(Position at) {
    Optional<org.bukkit.World> world = PaperPositions.world(at.dimension());
    if (world.isEmpty() || !world.get().isChunkLoaded(at.blockX() >> 4, at.blockZ() >> 4)) {
      return Optional.empty();
    }
    return world.get().getBlockAt(at.blockX(), at.blockY(), at.blockZ()).getState(false)
            instanceof org.bukkit.block.Sign sign
        ? Optional.of(sign)
        : Optional.empty();
  }

  @Override
  public boolean dimensionExists(String dimension) {
    return PaperPositions.world(dimension).isPresent();
  }

  @Override
  public Position spawn(String dimension) {
    return PaperPositions.toPosition(world(dimension).getSpawnLocation());
  }

  @Override
  public void setSpawn(Position position) {
    world(position.dimension()).setSpawnLocation(PaperPositions.toLocation(position));
  }

  @Override
  public BlockInfo block(Position position) {
    Optional<org.bukkit.World> world = PaperPositions.world(position.dimension());
    if (world.isEmpty()
        || !world.get().isChunkLoaded(position.blockX() >> 4, position.blockZ() >> 4)) {
      return BlockInfo.AIR;
    }
    Block block = world.get().getBlockAt(position.blockX(), position.blockY(), position.blockZ());
    Material type = block.getType();
    return new BlockInfo(
        type.getKey().asString(),
        block.isSolid(),
        block.isPassable(),
        isBed(type),
        PaperEvents.isInteractable(block));
  }

  /** Every kind of bed, straw beds included. */
  static boolean isBed(Material type) {
    return Tag.BEDS.isTagged(type) || type == Material.STRAW_BED;
  }

  @Override
  public void setBlocks(List<Position> blocks, String type) {
    Material material = Material.matchMaterial(type);
    if (material == null || !material.isBlock()) {
      throw new IllegalArgumentException(type + " is not a block");
    }
    for (Position position : blocks) {
      // Physics on, so bars and panes join their neighbours; setType never drops anything.
      world(position.dimension())
          .getBlockAt(position.blockX(), position.blockY(), position.blockZ())
          .setType(material, true);
    }
  }

  @Override
  public boolean isItem(String id) {
    Material material = Material.matchMaterial(id);
    return material != null && material.isItem();
  }

  @Override
  public Optional<NeutralItem> item(String id) {
    Material material = Material.matchMaterial(id);
    return material == null || !material.isItem()
        ? Optional.empty()
        : Optional.of(new NeutralItem(ItemStack.of(material).serializeAsBytes()));
  }

  @Override
  public boolean isGateBlock(String id) {
    Material material = Material.matchMaterial(id);
    return material != null
        && material.isBlock()
        && material.isSolid()
        && !material.hasGravity()
        && !(material.createBlockData().createBlockState() instanceof TileState);
  }

  @Override
  public boolean holdsContents(Position position) {
    if (!isLoaded(position)) {
      return false;
    }
    return world(position.dimension())
            .getBlockAt(position.blockX(), position.blockY(), position.blockZ())
            .getState(false)
        instanceof TileState;
  }

  @Override
  public boolean isLoaded(Position position) {
    Optional<org.bukkit.World> world = PaperPositions.world(position.dimension());
    int x = position.blockX() >> 4;
    int z = position.blockZ() >> 4;
    return world.isPresent()
        && world.get().isChunkLoaded(x, z)
        && world.get().getChunkAt(x, z).isEntitiesLoaded();
  }

  @Override
  public int minHeight(String dimension) {
    return world(dimension).getMinHeight();
  }

  @Override
  public int maxHeight(String dimension) {
    return world(dimension).getMaxHeight();
  }

  @Override
  public CompletableFuture<Void> loadChunk(Position position) {
    return world(position.dimension())
        .getChunkAtAsync(position.blockX() >> 4, position.blockZ() >> 4, true)
        .thenApply(chunk -> null);
  }

  @Override
  public java.util.OptionalLong seed() {
    List<org.bukkit.World> worlds = org.bukkit.Bukkit.getWorlds();
    return worlds.isEmpty()
        ? java.util.OptionalLong.empty()
        : java.util.OptionalLong.of(worlds.getFirst().getSeed());
  }

  @Override
  public String gameVersion() {
    // A scenario server may say it runs another version, to try what changes with one (M13).
    if (Boolean.getBoolean("seasons.scenario")) {
      java.nio.file.Path file =
          org.bukkit.Bukkit.getPluginsFolder()
              .toPath()
              .resolve("Seasons/scenario-game-version.txt");
      try {
        if (java.nio.file.Files.exists(file)) {
          String version = java.nio.file.Files.readString(file).strip();
          if (!version.isEmpty()) {
            return version;
          }
        }
      } catch (java.io.IOException e) {
        // The real version, then.
      }
    }
    return org.bukkit.Bukkit.getMinecraftVersion();
  }

  @Override
  public Optional<String> computedBiome(String dimension, int x, int y, int z) {
    return PaperPositions.world(dimension)
        .map(w -> w.getComputedBiome(x, y, z).getKey().asString());
  }

  @Override
  public Optional<Position> nearestStronghold(String dimension, int x, int z, int radius) {
    // A scenario server's flat world has no strongholds: a test may say where they are (M13).
    if (Boolean.getBoolean("seasons.scenario")) {
      java.nio.file.Path file =
          org.bukkit.Bukkit.getPluginsFolder().toPath().resolve("Seasons/scenario-strongholds.txt");
      if (java.nio.file.Files.exists(file)) {
        try {
          return java.nio.file.Files.readAllLines(file).stream()
              .map(String::strip)
              .filter(l -> l.matches("-?\\d+ -?\\d+"))
              .map(l -> l.split(" ", -1))
              .map(p ->
                  new Position(dimension, Integer.parseInt(p[0]), 30, Integer.parseInt(p[1]), 0, 0))
              .filter(p -> Math.hypot(p.x() - x, p.z() - z) <= radius)
              .min(java.util.Comparator.comparingDouble(p -> Math.hypot(p.x() - x, p.z() - z)));
        } catch (java.io.IOException e) {
          return Optional.empty();
        }
      }
    }
    Optional<org.bukkit.World> world = PaperPositions.world(dimension);
    if (world.isEmpty()) {
      return Optional.empty();
    }
    org.bukkit.util.StructureSearchResult found =
        world
            .get()
            .locateNearestStructure(
                new Location(world.get(), x, 64, z),
                org.bukkit.generator.structure.Structure.STRONGHOLD,
                Math.max(1, radius / 16),
                false);
    return found == null
        ? Optional.empty()
        : Optional.of(PaperPositions.toPosition(found.getLocation()));
  }

  @Override
  public boolean chunkGenerated(String dimension, int chunkX, int chunkZ) {
    return PaperPositions.world(dimension)
        .map(w -> w.isChunkGenerated(chunkX, chunkZ))
        .orElse(false);
  }

  @Override
  public CompletableFuture<Void> generateChunk(String dimension, int chunkX, int chunkZ) {
    return world(dimension).getChunkAtAsync(chunkX, chunkZ, true).thenApply(chunk -> null);
  }

  @Override
  public CompletableFuture<Integer> surface(String dimension, int x, int z) {
    org.bukkit.World w = world(dimension);
    return w.getChunkAtAsync(x >> 4, z >> 4, true)
        .thenApply(chunk ->
            w.getHighestBlockYAt(x, z, org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1);
  }

  @Override
  public double tickMillis() {
    return org.bukkit.Bukkit.getAverageTickTime();
  }

  @Override
  public boolean pluginEnabled(String name) {
    return org.bukkit.Bukkit.getPluginManager().isPluginEnabled(name);
  }

  @Override
  public Optional<String> worldName(String dimension) {
    return PaperPositions.world(dimension).map(org.bukkit.World::getName);
  }

  @Override
  public void console(String command) {
    org.bukkit.Bukkit.dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), command);
  }

  private static org.bukkit.World world(String dimension) {
    return PaperPositions.world(dimension)
        .orElseThrow(() -> new IllegalArgumentException("No dimension " + dimension));
  }
}
