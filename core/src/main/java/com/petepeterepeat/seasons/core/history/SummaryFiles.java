// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * {@code data/summaries/s<n>.json}: a finished season's summary, kept for good (M12), and {@code
 * s<n>-opened.txt}, who has had their recap opened for them. Only the writer thread reads and
 * writes them. Privacy isn't stored: it's a player's choice now, read from their record.
 */
public final class SummaryFiles {
  /** The format of a summary file; a later one is left alone. */
  public static final int FORMAT_VERSION = 1;

  private static final Pattern NAME = Pattern.compile("s(\\d+)\\.json");
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

  private final Path directory;

  public SummaryFiles(Path directory) {
    this.directory = directory;
  }

  public Path directory() {
    return directory;
  }

  public Path path(int season) {
    return directory.resolve("s" + season + ".json");
  }

  public boolean exists(int season) {
    return Files.isRegularFile(path(season));
  }

  /** Every season with a summary, oldest first. */
  public List<Integer> seasons() throws IOException {
    if (!Files.isDirectory(directory)) {
      return List.of();
    }
    List<Integer> out = new ArrayList<>();
    try (Stream<Path> files = Files.list(directory)) {
      for (Path file : (Iterable<Path>) files::iterator) {
        Matcher m = NAME.matcher(file.getFileName().toString());
        if (m.matches()) {
          out.add(Integer.parseInt(m.group(1)));
        }
      }
    }
    out.sort(null);
    return out;
  }

  public void write(SeasonFigures figures) throws IOException {
    Files.createDirectories(directory);
    AtomicFiles.write(
        path(figures.season()), GSON.toJson(encode(figures)).getBytes(StandardCharsets.UTF_8));
  }

  public Optional<SeasonFigures> read(int season) throws IOException {
    Path file = path(season);
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    JsonObject root =
        JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    if (root.get("format-version").getAsInt() > FORMAT_VERSION) {
      throw new IOException(file + " is from a later Seasons");
    }
    return Optional.of(decode(root));
  }

  /** Who has had their recap of a season opened for them at the Intermission. */
  public Set<UUID> opened(int season) throws IOException {
    Path file = directory.resolve("s" + season + "-opened.txt");
    Set<UUID> out = new HashSet<>();
    if (Files.isRegularFile(file)) {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (!line.isBlank()) {
          out.add(UUID.fromString(line.strip()));
        }
      }
    }
    return out;
  }

  public void markOpened(int season, Set<UUID> players) throws IOException {
    Files.createDirectories(directory);
    List<String> lines = players.stream().map(UUID::toString).sorted().toList();
    AtomicFiles.write(
        directory.resolve("s" + season + "-opened.txt"),
        (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
  }

  static JsonObject encode(SeasonFigures f) {
    JsonObject root = new JsonObject();
    root.addProperty("format-version", FORMAT_VERSION);
    root.addProperty("season", f.season());
    root.addProperty("firstSeen", f.firstSeen().toString());
    root.addProperty("lastSeen", f.lastSeen().toString());
    root.addProperty("written", f.written().toString());
    f.slayer().ifPresent(s -> root.add("slayer", name(s)));
    f.dragonAt().ifPresent(at -> root.addProperty("dragonAt", at.toString()));
    root.addProperty("ranked", f.ranked());
    JsonArray firsts = new JsonArray();
    for (FirstClaim first : f.firsts()) {
      JsonObject o = name(first.player());
      o.addProperty("key", first.key());
      o.addProperty("label", first.label());
      o.addProperty("at", first.at().toString());
      firsts.add(o);
    }
    root.add("firsts", firsts);
    JsonArray awards = new JsonArray();
    for (SeasonFigures.Award award : f.awards()) {
      JsonObject o = new JsonObject();
      o.addProperty("id", award.id());
      o.addProperty("measure", award.measure());
      o.addProperty("value", award.value());
      JsonArray winners = new JsonArray();
      award.winners().forEach(w -> winners.add(name(w)));
      o.add("winners", winners);
      awards.add(o);
    }
    root.add("awards", awards);
    root.add("totals", numbers(f.totals()));
    JsonArray players = new JsonArray();
    for (SeasonFigures.PlayerFigures p : f.players()) {
      JsonObject o = name(p.player());
      o.addProperty("firstSeen", p.firstSeen().toString());
      o.addProperty("lastSeen", p.lastSeen().toString());
      o.addProperty("playTime", p.playTime());
      o.add("figures", numbers(p.figures()));
      JsonObject ranks = new JsonObject();
      new TreeMap<>(p.ranks()).forEach(ranks::addProperty);
      o.add("ranks", ranks);
      p.cell().ifPresent(c -> o.addProperty("cell", c));
      JsonArray theirs = new JsonArray();
      for (PlayerProfile.First first : p.firsts()) {
        JsonObject fo = new JsonObject();
        fo.addProperty("key", first.key());
        fo.addProperty("label", first.label());
        fo.addProperty("at", first.at().toString());
        theirs.add(fo);
      }
      o.add("firsts", theirs);
      JsonArray won = new JsonArray();
      p.awards().forEach(won::add);
      o.add("awards", won);
      if (p.imported()) {
        o.addProperty("imported", true);
      }
      players.add(o);
    }
    root.add("players", players);
    return root;
  }

  static SeasonFigures decode(JsonObject root) {
    List<FirstClaim> firsts = new ArrayList<>();
    for (JsonElement e : root.getAsJsonArray("firsts")) {
      JsonObject o = e.getAsJsonObject();
      firsts.add(
          new FirstClaim(
              o.get("key").getAsString(),
              o.get("label").getAsString(),
              player(o),
              Instant.parse(o.get("at").getAsString())));
    }
    List<SeasonFigures.Award> awards = new ArrayList<>();
    for (JsonElement e : root.getAsJsonArray("awards")) {
      JsonObject o = e.getAsJsonObject();
      List<PlayerName> winners = new ArrayList<>();
      o.getAsJsonArray("winners").forEach(w -> winners.add(player(w.getAsJsonObject())));
      awards.add(
          new SeasonFigures.Award(
              o.get("id").getAsString(),
              o.get("measure").getAsString(),
              o.get("value").getAsLong(),
              winners));
    }
    List<SeasonFigures.PlayerFigures> players = new ArrayList<>();
    for (JsonElement e : root.getAsJsonArray("players")) {
      JsonObject o = e.getAsJsonObject();
      Map<String, Integer> ranks = new LinkedHashMap<>();
      o.getAsJsonObject("ranks")
          .entrySet()
          .forEach(r -> ranks.put(r.getKey(), r.getValue().getAsInt()));
      List<PlayerProfile.First> theirs = new ArrayList<>();
      for (JsonElement fe : o.getAsJsonArray("firsts")) {
        JsonObject fo = fe.getAsJsonObject();
        theirs.add(
            new PlayerProfile.First(
                fo.get("key").getAsString(),
                fo.get("label").getAsString(),
                Instant.parse(fo.get("at").getAsString())));
      }
      List<String> won = new ArrayList<>();
      o.getAsJsonArray("awards").forEach(a -> won.add(a.getAsString()));
      players.add(
          new SeasonFigures.PlayerFigures(
              player(o),
              Instant.parse(o.get("firstSeen").getAsString()),
              Instant.parse(o.get("lastSeen").getAsString()),
              o.get("playTime").getAsLong(),
              numbers(o.getAsJsonObject("figures")),
              ranks,
              Optional.ofNullable(o.get("cell")).map(JsonElement::getAsString),
              theirs,
              won,
              o.has("imported") && o.get("imported").getAsBoolean(),
              false,
              false));
    }
    return new SeasonFigures(
        root.get("season").getAsInt(),
        Instant.parse(root.get("firstSeen").getAsString()),
        Instant.parse(root.get("lastSeen").getAsString()),
        Optional.ofNullable(root.getAsJsonObject("slayer")).map(SummaryFiles::player),
        Optional.ofNullable(root.get("dragonAt")).map(a -> Instant.parse(a.getAsString())),
        firsts,
        awards,
        numbers(root.getAsJsonObject("totals")),
        root.get("ranked").getAsInt(),
        players,
        Instant.parse(root.get("written").getAsString()));
  }

  private static JsonObject name(PlayerName player) {
    JsonObject o = new JsonObject();
    o.addProperty("uuid", player.id().toString());
    o.addProperty("name", player.name());
    return o;
  }

  private static PlayerName player(JsonObject o) {
    return new PlayerName(
        UUID.fromString(o.get("uuid").getAsString()), o.get("name").getAsString());
  }

  private static JsonObject numbers(Map<String, Long> values) {
    JsonObject o = new JsonObject();
    // In the summary's own order, so a person reading the file finds them as the card has them.
    for (String key : SeasonFigures.FIGURES) {
      if (values.containsKey(key)) {
        o.addProperty(key, values.get(key));
      }
    }
    new TreeMap<>(values)
        .forEach((k, v) -> {
          if (!o.has(k)) {
            o.addProperty(k, v);
          }
        });
    return o;
  }

  private static Map<String, Long> numbers(JsonObject o) {
    Map<String, Long> out = new LinkedHashMap<>();
    o.entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsLong()));
    return out;
  }
}
