// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.nbt.Nbt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A plan to prune candidates' land nobody chose (M13), in {@code data/prune.json}: the chunks to
 * remove, each with the hashes of its region, entities and POI entries as they were when planned,
 * so a chunk that changed since (a player went there) is skipped. Written once an admin confirms;
 * carried out at the next start, before any world loads.
 *
 * @param folder the dimension's folder, holding {@code region}, {@code entities} and {@code poi}
 * @param kept how many chunks were kept, by reason
 * @param result what the start that carried it out did, once done
 */
public record PrunePlan(
    Instant created,
    String by,
    String folder,
    List<Chunk> chunks,
    Map<String, Integer> kept,
    boolean confirmed,
    Optional<Result> result) {
  public PrunePlan {
    chunks = List.copyOf(chunks);
    kept = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(kept));
  }

  /** A chunk to remove, with its stored bytes' hashes as planned. */
  public record Chunk(int x, int z, String region, String entities, String poi) {}

  /**
   * What carrying it out did.
   *
   * @param backup where the region files were copied first
   * @param skipped chunks that changed after the plan, as {@code x,z}
   * @param reported whether admins and BlueMap have heard of it
   */
  public record Result(
      Instant at, int pruned, List<String> skipped, String backup, int emptied, boolean reported) {
    public Result {
      skipped = List.copyOf(skipped);
    }
  }

  public PrunePlan confirmedNow() {
    return new PrunePlan(created, by, folder, chunks, kept, true, result);
  }

  public PrunePlan withResult(Result done) {
    return new PrunePlan(created, by, folder, chunks, kept, confirmed, Optional.of(done));
  }

  // Judging a chunk

  /** Block entities the overworld's generator places; any other was put there by someone. */
  static final Set<String> NATURAL_BLOCK_ENTITIES =
      Set.of(
          "minecraft:chest",
          "minecraft:trapped_chest",
          "minecraft:barrel",
          "minecraft:mob_spawner",
          "minecraft:spawner",
          "minecraft:trial_spawner",
          "minecraft:vault",
          "minecraft:beehive",
          "minecraft:bee_nest",
          "minecraft:brushable_block",
          "minecraft:suspicious_sand",
          "minecraft:suspicious_gravel",
          "minecraft:decorated_pot",
          "minecraft:dispenser",
          "minecraft:lectern",
          "minecraft:bell",
          "minecraft:furnace",
          "minecraft:blast_furnace",
          "minecraft:smoker",
          "minecraft:campfire",
          "minecraft:soul_campfire",
          "minecraft:brewing_stand",
          "minecraft:sculk_sensor",
          "minecraft:calibrated_sculk_sensor",
          "minecraft:sculk_shrieker",
          "minecraft:sculk_catalyst",
          "minecraft:chiseled_bookshelf",
          "minecraft:crafter",
          "minecraft:creaking_heart",
          "minecraft:bed",
          "minecraft:end_portal",
          "minecraft:enchanting_table");

  /** Entities a player places or leaves; any with a name or an owner counts too. */
  static boolean madeEntity(String id) {
    return id.endsWith("_boat")
        || id.endsWith("_raft")
        || (id.endsWith("minecart") && !id.equals("minecraft:chest_minecart"))
        || Set.of(
                "minecraft:armor_stand",
                "minecraft:item_frame",
                "minecraft:glow_item_frame",
                "minecraft:painting",
                "minecraft:leash_knot",
                "minecraft:end_crystal",
                "minecraft:item",
                "minecraft:tnt",
                "minecraft:mannequin",
                "minecraft:text_display",
                "minecraft:item_display",
                "minecraft:block_display",
                "minecraft:interaction")
            .contains(id);
  }

  /** Blocks the overworld's generator never places. */
  static boolean madeBlock(String id) {
    return id.endsWith("_concrete")
        || id.endsWith("_concrete_powder")
        || Set.of(
                "minecraft:observer",
                "minecraft:note_block",
                "minecraft:target",
                "minecraft:honey_block",
                "minecraft:netherite_block",
                "minecraft:respawn_anchor",
                "minecraft:scaffolding",
                "minecraft:redstone_lamp",
                "minecraft:daylight_detector",
                "minecraft:beacon",
                "minecraft:shulker_box",
                "minecraft:jukebox",
                "minecraft:loom",
                "minecraft:cartography_table",
                "minecraft:hopper")
            .contains(id);
  }

  /**
   * Why a chunk is kept, or empty if it is safe to lose: players spent long enough there, or it has
   * something a player made in it. A chunk Seasons can't read is kept.
   */
  @SuppressWarnings("unchecked")
  public static Optional<String> keep(
      Optional<byte[]> region, Optional<byte[]> entities, long inhabitedLimit) {
    if (region.isEmpty()) {
      return Optional.of("absent");
    }
    Map<String, Object> data;
    try {
      Optional<Map<String, Object>> read = RegionFiles.data(region.get());
      if (read.isEmpty()) {
        return Optional.of("unreadable");
      }
      data = read.get();
    } catch (IOException | RuntimeException e) {
      return Optional.of("unreadable");
    }
    Object level = data.get("Level");
    if (level instanceof Map<?, ?> old) {
      data = (Map<String, Object>) old;
    }
    if (data.get("InhabitedTime") instanceof Long ticks && ticks > inhabitedLimit) {
      return Optional.of("inhabited");
    }
    if (data.get("block_entities") instanceof Nbt.NbtList list) {
      for (Map<String, Object> be : list.compounds()) {
        String id = String.valueOf(be.getOrDefault("id", ""));
        if (be.containsKey("CustomName") || !NATURAL_BLOCK_ENTITIES.contains(id)) {
          return Optional.of("built");
        }
        if (be.get("Items") instanceof Nbt.NbtList items
            && !items.values().isEmpty()
            && !be.containsKey("LootTable")) {
          return Optional.of("built");
        }
      }
    }
    if (data.get("sections") instanceof Nbt.NbtList sections) {
      for (Map<String, Object> section : sections.compounds()) {
        if (section.get("block_states") instanceof Map<?, ?> states
            && states.get("palette") instanceof Nbt.NbtList palette) {
          // A palette of compounds with a Name, or, in newer games, of block states as text.
          for (Object block : palette.values()) {
            String name =
                block instanceof Map<?, ?> compound
                    ? String.valueOf(compound.get("Name"))
                    : String.valueOf(block);
            int state = name.indexOf('[');
            if (madeBlock(state < 0 ? name : name.substring(0, state))) {
              return Optional.of("built");
            }
          }
        }
      }
    }
    if (entities.isPresent()) {
      try {
        Optional<Map<String, Object>> read = RegionFiles.data(entities.get());
        if (read.isEmpty()) {
          return Optional.of("unreadable");
        }
        if (read.get().get("Entities") instanceof Nbt.NbtList list) {
          for (Map<String, Object> entity : list.compounds()) {
            String id = String.valueOf(entity.getOrDefault("id", ""));
            if (madeEntity(id)
                || entity.containsKey("CustomName")
                || entity.containsKey("Owner")
                || (id.equals("minecraft:chest_minecart") && !entity.containsKey("LootTable"))) {
              return Optional.of("entity");
            }
          }
        }
      } catch (IOException | RuntimeException e) {
        return Optional.of("unreadable");
      }
    }
    return Optional.empty();
  }

  // Files

  public JsonObject toJson() {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    o.addProperty("created", created.toString());
    o.addProperty("by", by);
    o.addProperty("folder", folder);
    o.addProperty("confirmed", confirmed);
    JsonArray list = new JsonArray();
    for (Chunk c : chunks) {
      JsonArray a = new JsonArray();
      a.add(c.x());
      a.add(c.z());
      a.add(c.region());
      a.add(c.entities());
      a.add(c.poi());
      list.add(a);
    }
    o.add("chunks", list);
    JsonObject k = new JsonObject();
    kept.forEach(k::addProperty);
    o.add("kept", k);
    result.ifPresent(r -> {
      JsonObject ro = new JsonObject();
      ro.addProperty("at", r.at().toString());
      ro.addProperty("pruned", r.pruned());
      JsonArray skipped = new JsonArray();
      r.skipped().forEach(skipped::add);
      ro.add("skipped", skipped);
      ro.addProperty("backup", r.backup());
      ro.addProperty("emptied", r.emptied());
      ro.addProperty("reported", r.reported());
      o.add("result", ro);
    });
    return o;
  }

  public static PrunePlan fromJson(JsonObject o) {
    List<Chunk> chunks = new ArrayList<>();
    for (JsonElement e : o.getAsJsonArray("chunks")) {
      JsonArray a = e.getAsJsonArray();
      chunks.add(
          new Chunk(
              a.get(0).getAsInt(),
              a.get(1).getAsInt(),
              a.get(2).getAsString(),
              a.get(3).getAsString(),
              a.get(4).getAsString()));
    }
    Map<String, Integer> kept = new LinkedHashMap<>();
    if (o.has("kept")) {
      o.getAsJsonObject("kept")
          .entrySet()
          .forEach(e -> kept.put(e.getKey(), e.getValue().getAsInt()));
    }
    Optional<Result> result = Optional.empty();
    if (o.has("result")) {
      JsonObject r = o.getAsJsonObject("result");
      List<String> skipped = new ArrayList<>();
      r.getAsJsonArray("skipped").forEach(e -> skipped.add(e.getAsString()));
      result =
          Optional.of(
              new Result(
                  Instant.parse(r.get("at").getAsString()),
                  r.get("pruned").getAsInt(),
                  skipped,
                  r.get("backup").getAsString(),
                  r.has("emptied") ? r.get("emptied").getAsInt() : 0,
                  r.has("reported") && r.get("reported").getAsBoolean()));
    }
    return new PrunePlan(
        Instant.parse(o.get("created").getAsString()),
        o.get("by").getAsString(),
        o.get("folder").getAsString(),
        chunks,
        kept,
        o.get("confirmed").getAsBoolean(),
        result);
  }

  public static Optional<PrunePlan> read(Path file) throws IOException {
    if (!Files.exists(file)) {
      return Optional.empty();
    }
    return Optional.of(fromJson(JsonParser.parseString(Files.readString(file)).getAsJsonObject()));
  }

  public void write(Path file) throws IOException {
    Files.createDirectories(file.getParent());
    AtomicFiles.write(file, toJson().toString().getBytes(StandardCharsets.UTF_8));
  }
}
