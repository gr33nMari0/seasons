// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.OnlinePlayer;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonsApi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.slf4j.Logger;

/**
 * Seasons Web's own history (M10 plan, R7): how many players were online, with server health, and
 * each online player's headline stats, sampled on a timer into small daily files in {@code
 * <world>/seasons-web/history/}, {@code online-YYYY-MM-DD.jsonl} and {@code
 * players-YYYY-MM-DD.jsonl}. Append-only, on the writer thread; days older than {@code
 * history.keep} are deleted. It is derived data: deleting it loses charts, nothing more. Counts and
 * statistics only, never positions.
 */
final class History {
  /** The headline stats kept for each player, by the name the API gives them. */
  static final List<String> HEADLINE =
      List.of("play-time", "deaths", "distance", "mob-kills", "player-kills", "jumps");

  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);
  private static final String ONLINE = "online-";
  private static final String PLAYERS = "players-";

  /** One look at the server: how many were online, and its health then. */
  record Online(Instant at, int online, double tps, double tickMs) {}

  /** One look at a player's headline stats for the season in progress. */
  record Player(Instant at, UUID player, Map<String, Long> stats) {
    Player {
      stats = Map.copyOf(stats);
    }
  }

  private final Path folder;
  private final FileWriter writer;
  private final Clock clock;
  private final Logger log;
  private volatile WebSettings.History settings;
  private Instant nextOnline = Instant.MIN;
  private Instant nextPlayers = Instant.MIN;
  private LocalDate pruned = LocalDate.MIN;

  History(Path folder, FileWriter writer, Clock clock, Logger log, WebSettings.History settings) {
    this.folder = folder;
    this.writer = writer;
    this.clock = clock;
    this.log = log;
    this.settings = settings;
  }

  /** web.yml's history, from a reload. */
  void settings(WebSettings.History next) {
    settings = next;
  }

  boolean enabled() {
    return settings.enabled();
  }

  /** Server thread, every half minute: whatever sample is due. */
  synchronized void tick(Optional<SeasonsApi> api, Optional<Routes.Health> health) {
    if (!settings.enabled() || api.isEmpty()) {
      return;
    }
    Instant now = clock.instant();
    if (!now.isBefore(nextOnline)) {
      nextOnline = now.plus(settings.sample().online());
      online(api.get(), health, now);
    }
    if (!now.isBefore(nextPlayers)) {
      nextPlayers = now.plus(settings.sample().players());
      var _ = players(api.get(), now);
    }
    prune(now);
  }

  /**
   * Both samples now, for the scenario hooks: "Sampled: 2 online, 2 players", or "Sampled: off",
   * once both are written. Server thread; never waits on it.
   */
  synchronized CompletableFuture<String> sampleNow(
      Optional<SeasonsApi> api, Optional<Routes.Health> health) {
    if (!settings.enabled() || api.isEmpty()) {
      return CompletableFuture.completedFuture("Sampled: off");
    }
    Instant now = clock.instant();
    int online = online(api.get(), health, now);
    return players(api.get(), now)
        .thenApply(players -> {
          writer.flush();
          return "Sampled: "
              + online
              + " online, "
              + players
              + (players == 1 ? " player" : " players");
        });
  }

  private int online(SeasonsApi api, Optional<Routes.Health> health, Instant now) {
    int count = api.online().size();
    JsonObject line = new JsonObject();
    line.addProperty("t", now.toString());
    line.addProperty("online", count);
    health.ifPresent(h -> {
      line.addProperty("tps", h.tps().isEmpty() ? 20.0 : round(h.tps().getFirst()));
      line.addProperty("tick", round(h.tickMs()));
    });
    writer.append(file(ONLINE, now), line.toString());
    return count;
  }

  /**
   * Each online player's headline stats this season, from their profile, which Seasons reads for
   * itself on the server thread; written once all are in. Resolves with how many were written.
   */
  private CompletableFuture<Integer> players(SeasonsApi api, Instant now) {
    OptionalInt season = api.currentSeason();
    if (season.isEmpty()) {
      return CompletableFuture.completedFuture(0);
    }
    List<CompletableFuture<Optional<JsonObject>>> lines = new ArrayList<>();
    for (OnlinePlayer p : api.online()) {
      lines.add(
          api.profile(p.id())
              .thenApply(found -> found.flatMap(profile -> line(profile, season.getAsInt(), now)))
              .exceptionally(failure -> Optional.empty()));
    }
    return CompletableFuture.allOf(lines.toArray(CompletableFuture[]::new))
        .thenApply(done -> {
          int written = 0;
          for (CompletableFuture<Optional<JsonObject>> f : lines) {
            Optional<JsonObject> line = f.join();
            if (line.isPresent()) {
              writer.append(file(PLAYERS, now), line.get().toString());
              written++;
            }
          }
          return written;
        });
  }

  private static Optional<JsonObject> line(PlayerProfile profile, int season, Instant now) {
    return profile.seasons().stream()
        .filter(s -> s.season() == season)
        .findFirst()
        .map(s -> {
          JsonObject line = new JsonObject();
          line.addProperty("t", now.toString());
          line.addProperty("uuid", profile.id().toString());
          JsonObject stats = new JsonObject();
          headline(s.statistics()).forEach(stats::addProperty);
          line.add("stats", stats);
          return line;
        });
  }

  /** The headline stats from a season's General-tab statistics: seconds, blocks and counts. */
  static Map<String, Long> headline(Map<String, Long> s) {
    Map<String, Long> out = new LinkedHashMap<>();
    out.put("play-time", s.getOrDefault("minecraft:play_time", 0L) / 20);
    out.put("deaths", s.getOrDefault("minecraft:deaths", 0L));
    long cm = 0;
    for (Map.Entry<String, Long> e : s.entrySet()) {
      if (e.getKey().endsWith("_one_cm") && !e.getKey().equals("minecraft:fall_one_cm")) {
        cm += e.getValue();
      }
    }
    out.put("distance", cm / 100);
    out.put("mob-kills", s.getOrDefault("minecraft:mob_kills", 0L));
    out.put("player-kills", s.getOrDefault("minecraft:player_kills", 0L));
    out.put("jumps", s.getOrDefault("minecraft:jump", 0L));
    return out;
  }

  private static double round(double v) {
    return Math.round(v * 100) / 100.0;
  }

  private Path file(String kind, Instant at) {
    return folder.resolve(kind + DAY.format(at) + ".jsonl");
  }

  /** Once a day: deletes the days older than history.keep, on the writer thread's turn. */
  private void prune(Instant now) {
    LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
    if (!today.isAfter(pruned)) {
      return;
    }
    pruned = today;
    LocalDate oldest = LocalDate.ofInstant(now.minus(settings.keep()), ZoneOffset.UTC);
    for (Path file : files()) {
      Optional<LocalDate> day = day(file);
      if (day.isPresent() && day.get().isBefore(oldest)) {
        writer.delete(file);
      }
    }
  }

  // Reading, on the caller's thread: a few small files

  /** The online samples since {@code from}, oldest first. */
  List<Online> online(Instant from) {
    List<Online> out = new ArrayList<>();
    for (JsonObject o : read(ONLINE, from)) {
      Instant at = Instant.parse(o.get("t").getAsString());
      out.add(
          new Online(
              at,
              o.get("online").getAsInt(),
              o.has("tps") ? o.get("tps").getAsDouble() : 20.0,
              o.has("tick") ? o.get("tick").getAsDouble() : 0.0));
    }
    return out;
  }

  /** A player's samples since {@code from}, oldest first. */
  List<Player> player(UUID player, Instant from) {
    List<Player> out = new ArrayList<>();
    String id = player.toString();
    for (JsonObject o : read(PLAYERS, from)) {
      if (!o.get("uuid").getAsString().equals(id)) {
        continue;
      }
      Map<String, Long> stats = new LinkedHashMap<>();
      for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("stats").entrySet()) {
        stats.put(e.getKey(), e.getValue().getAsLong());
      }
      out.add(new Player(Instant.parse(o.get("t").getAsString()), player, stats));
    }
    return out;
  }

  private List<JsonObject> read(String kind, Instant from) {
    LocalDate first = LocalDate.ofInstant(from, ZoneOffset.UTC);
    List<JsonObject> out = new ArrayList<>();
    for (Path file : files()) {
      String name = file.getFileName().toString();
      Optional<LocalDate> day = day(file);
      if (!name.startsWith(kind) || day.isEmpty() || day.get().isBefore(first)) {
        continue;
      }
      try (Stream<String> lines = Files.lines(file)) {
        lines.forEach(text -> {
          try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (!Instant.parse(o.get("t").getAsString()).isBefore(from)) {
              out.add(o);
            }
          } catch (RuntimeException e) {
            // A line cut short by a crash: the rest of the day still reads.
          }
        });
      } catch (IOException | java.io.UncheckedIOException e) {
        log.warn("Can't read the history file {}", file, e);
      }
    }
    out.sort(java.util.Comparator.comparing(o -> o.get("t").getAsString()));
    return out;
  }

  private List<Path> files() {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (Stream<Path> list = Files.list(folder)) {
      return list.filter(p -> p.getFileName().toString().endsWith(".jsonl")).sorted().toList();
    } catch (IOException e) {
      return List.of();
    }
  }

  private static Optional<LocalDate> day(Path file) {
    String name = file.getFileName().toString();
    int dash = name.indexOf('-');
    if (dash < 0 || !name.endsWith(".jsonl")) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          LocalDate.parse(name.substring(dash + 1, name.length() - ".jsonl".length())));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  /** How far back a range reaches: {@code 24h}, {@code 7d} or {@code 30d}. */
  static Optional<Duration> range(String text) {
    return switch (text == null ? "24h" : text) {
      case "24h" -> Optional.of(Duration.ofHours(24));
      case "7d" -> Optional.of(Duration.ofDays(7));
      case "30d" -> Optional.of(Duration.ofDays(30));
      default -> Optional.empty();
    };
  }
}
