// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Advancements;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Statistics;
import com.petepeterepeat.seasons.core.season.SeasonAwards;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Everyone's numbers for a {@link Measure} (M14), best first, for ranked dealing, ordering,
 * showcases and the Hall's displays. Worked out off the server thread and kept for a while, as the
 * leaderboards are; alts left out; players hidden from the leaderboards marked, never dropped, so a
 * caller that shows names leaves them out and one that only ranks keeps them.
 *
 * <p>This season's typed statistics count from a baseline: taken for each typed statistic the first
 * time any measure uses it in a season, for everyone then, and from then on at each player's season
 * entry. They are kept in {@code data/typed-baselines.json}.
 */
public final class Measures {
  private static final Logger LOG = SeasonsLog.get();
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

  /** One player's number. */
  public record Standing(PlayerName player, PlayerId id, long value, boolean hidden) {}

  /** A measure's standings, and since when they count if not from the season's start. */
  public record Board(List<Standing> standings, Optional<Instant> since) {
    public Board {
      standings = List.copyOf(standings);
    }

    /** The total over everyone, hidden players included: a counter names nobody. */
    public long total() {
      return standings.stream().mapToLong(Standing::value).sum();
    }

    /** The standings a display may name: hidden players left out, the next moving up. */
    public List<Standing> shown() {
      return standings.stream().filter(s -> !s.hidden()).toList();
    }
  }

  private final Platform platform;
  private final PlayerStore players;
  private final ApiService api;
  private final Executor worker;
  private final SerialWriter writer;
  private final Path file;
  private final Clock clock;
  private final Supplier<Optional<SeasonState>> stateOnServer;
  private Predicate<PlayerId> excluded = player -> false;

  /** Typed baselines: season, statistic, then player's UUID, or {@code since}. */
  private final Map<String, Map<String, Map<String, String>>> baselines = new ConcurrentHashMap<>();

  private record Cached(Instant at, CompletableFuture<Board> board) {}

  private final Map<String, Cached> cache = new ConcurrentHashMap<>();

  /**
   * The season the standings were last worked out in, part of the cache's key, so a board cached
   * for one season is never handed out in the next (M14's review, N3).
   */
  private volatile int seasonSeen;

  /** How long standings are reused. */
  private Duration keep = Duration.ofSeconds(30);

  public Measures(
      Platform platform,
      PlayerStore players,
      ApiService api,
      Supplier<Optional<SeasonState>> stateOnServer,
      Executor worker,
      SerialWriter writer,
      Path file,
      Clock clock) {
    this.platform = platform;
    this.players = players;
    this.api = api;
    this.stateOnServer = stateOnServer;
    this.worker = worker;
    this.writer = writer;
    this.file = file;
    this.clock = clock;
    load();
  }

  /** Accounts left out of every measure: alts. */
  public void exclude(Predicate<PlayerId> accounts) {
    excluded = accounts;
  }

  /** How long standings are reused before they're worked out again. */
  public void keepFor(Duration next) {
    keep = next.isNegative() || next.isZero() ? Duration.ofSeconds(1) : next;
  }

  /**
   * Everyone who played a season, best first by a measure as written ({@code cells.rankBy}): the
   * ranking ranked dealing and ordering use. Players hidden from the leaderboards are ranked too;
   * anything that isn't a measure ranks by play time.
   */
  public CompletableFuture<List<PlayerId>> ranking(int season, String by) {
    Measure measure =
        Measure.parse(by).filter(this::available).orElse(Measure.parse("play-time").orElseThrow());
    return onServer(() -> stateOnServer.get().map(SeasonState::season).orElse(0))
        // Worked out afresh, never from the displays' cache: a deal ranks by the numbers now.
        .thenCompose(current ->
            work(
                measure,
                season == current ? new Measure.Span.This() : new Measure.Span.Past(season),
                current))
        .thenApply(board -> board.standings().stream().map(Standing::id).toList());
  }

  /** Whether a measure can be worked out on this platform. */
  public boolean available(Measure measure) {
    return measure.kind() != Measure.Kind.TYPED
        || platform.capabilities().has(Capability.TYPED_STATISTICS);
  }

  /** Forgets every cached board, as after a privacy change. */
  public void forget() {
    cache.clear();
  }

  /** A season was launched: no board of the season before is handed out again. */
  public void launched(int season) {
    seasonSeen = season;
    cache.clear();
  }

  /**
   * A measure's standings for a season (the one being played, for {@link Measure.Span.This}), best
   * first, ties to whoever played the season first. Completes off the server thread.
   */
  public CompletableFuture<Board> board(Measure measure, Measure.Span span) {
    String key = measure.id() + "@" + span.id() + "@" + seasonSeen;
    Instant now = clock.instant();
    Cached cached = cache.get(key);
    if (cached != null && now.isBefore(cached.at().plus(keep))) {
      return cached.board();
    }
    CompletableFuture<Board> worked =
        onServer(() -> stateOnServer.get().map(SeasonState::season).orElse(0))
            .thenCompose(current -> {
              if (current != seasonSeen) {
                // A launch this cache hasn't heard of yet: nothing cached is this season's.
                seasonSeen = current;
                cache.keySet().removeIf(k -> !k.endsWith("@" + current));
              }
              return work(measure, span, current);
            });
    cache.put(key, new Cached(now, worked));
    return worked;
  }

  private CompletableFuture<Board> work(Measure measure, Measure.Span span, int current) {
    int season =
        switch (span) {
          case Measure.Span.Past past -> past.season();
          default -> current;
        };
    boolean all = span instanceof Measure.Span.All;
    List<PlayerRecord> records =
        players.all().stream()
            .filter(r -> !excluded.test(r.id()))
            .filter(r -> all ? !r.seasons().isEmpty() : r.played(season))
            .toList();
    if (!measure.covers(span) || !available(measure)) {
      return CompletableFuture.completedFuture(new Board(List.of(), Optional.empty()));
    }
    CompletableFuture<Map<PlayerId, Long>> values =
        switch (measure.kind()) {
          case GENERAL -> general(measure, records, season, all);
          case COUNT -> counts(measure, records, season, all, current);
          case TYPED -> typed(measure, records, season, all);
          case FIRSTS -> CompletableFuture.completedFuture(firsts(records, season, all));
          case AWARDS -> CompletableFuture.completedFuture(awards(records, season, all));
          case ADVANCEMENTS -> advancements(records);
          case PLAYERS -> {
            Map<PlayerId, Long> one = new HashMap<>();
            records.forEach(r -> one.put(r.id(), 1L));
            yield CompletableFuture.completedFuture(one);
          }
        };
    Optional<Instant> since =
        measure.kind() == Measure.Kind.TYPED && !all
            ? since(season, measure.stat())
            : Optional.empty();
    return values.thenApplyAsync(v -> new Board(ranked(records, v, season), since), worker);
  }

  /** Records sorted by value, best first, ties to whoever played the season first. */
  private static List<Standing> ranked(
      List<PlayerRecord> records, Map<PlayerId, Long> values, int season) {
    return records.stream()
        .sorted(
            Comparator.<PlayerRecord>comparingLong(r -> -values.getOrDefault(r.id(), 0L))
                .thenComparing(r ->
                    Optional.ofNullable(r.seasons().get(season))
                        .map(PlayerRecord.SeasonPlay::firstSeen)
                        .orElse(Instant.MAX))
                .thenComparing(r -> r.lastName()))
        .map(r ->
            new Standing(
                new PlayerName(r.id().uuid(), r.lastName()),
                r.id(),
                Math.max(0, values.getOrDefault(r.id(), 0L)),
                r.leaderboardHidden()))
        .toList();
  }

  // General tab and counts

  private CompletableFuture<Map<PlayerId, Long>> general(
      Measure measure, List<PlayerRecord> records, int season, boolean all) {
    java.util.function.ToLongFunction<Map<String, Long>> by = Boards.measure(measure.stat());
    if (all) {
      return raw(records, platform.statistics()::general, platform.statistics()::stored)
          .thenApply(map -> apply(map, by));
    }
    return api.seasonStatistics(records, season).thenApply(map -> apply(map, by));
  }

  private CompletableFuture<Map<PlayerId, Long>> counts(
      Measure measure, List<PlayerRecord> records, int season, boolean all, int current) {
    String stat = measure.stat();
    if (!all && season != current) {
      // Once archived, the season's counts are in each archive's statistics.
      return api.seasonStatistics(records, season)
          .thenApply(map -> apply(map, s -> s.getOrDefault(stat, 0L)));
    }
    return raw(records, platform.statistics()::counts, id -> storedCounts(id))
        .thenApply(map -> {
          Map<PlayerId, Long> out = new HashMap<>();
          for (PlayerRecord r : records) {
            Map<String, Long> now = map.get(r.id());
            if (now == null) {
              continue;
            }
            long base = all ? 0 : r.baseline(season).map(b -> b.getOrDefault(stat, 0L)).orElse(0L);
            out.put(r.id(), Math.max(0, now.getOrDefault(stat, 0L) - base));
          }
          return out;
        });
  }

  /**
   * An offline player's counts from their stats file: diamonds, debris and blocks mined; blocks
   * placed can't be told from items used there, so it is left out.
   */
  private Optional<Map<String, Long>> storedCounts(PlayerId id) {
    if (!platform.capabilities().has(Capability.TYPED_STATISTICS)) {
      return Optional.empty();
    }
    return platform
        .statistics()
        .storedTyped(id)
        .map(typed -> {
          Map<String, Long> out = new HashMap<>();
          long diamonds =
              typed.getOrDefault("mined:minecraft:diamond_ore", 0L)
                  + typed.getOrDefault("mined:minecraft:deepslate_diamond_ore", 0L);
          long mined = 0;
          for (Map.Entry<String, Long> e : typed.entrySet()) {
            if (e.getKey().startsWith("mined:")) {
              mined += e.getValue();
            }
          }
          out.put(Statistics.DIAMONDS_MINED, diamonds);
          out.put(
              Statistics.DEBRIS_MINED, typed.getOrDefault("mined:minecraft:ancient_debris", 0L));
          out.put(Statistics.BLOCKS_MINED, mined);
          return out;
        });
  }

  private static Map<PlayerId, Long> apply(
      Map<PlayerId, Map<String, Long>> map,
      java.util.function.ToLongFunction<Map<String, Long>> by) {
    Map<PlayerId, Long> out = new HashMap<>();
    map.forEach((id, stats) -> out.put(id, by.applyAsLong(stats)));
    return out;
  }

  /**
   * Statistics as the game has them now: read on the server thread for online players, from disk
   * for the rest.
   */
  private CompletableFuture<Map<PlayerId, Map<String, Long>>> raw(
      List<PlayerRecord> records,
      java.util.function.Function<PlayerId, Map<String, Long>> online,
      java.util.function.Function<PlayerId, Optional<Map<String, Long>>> stored) {
    return onServer(
            () -> {
              Set<PlayerId> here = onlineIds();
              Map<PlayerId, Map<String, Long>> out = new HashMap<>();
              for (PlayerRecord r : records) {
                if (here.contains(r.id())) {
                  out.put(r.id(), online.apply(r.id()));
                }
              }
              return out;
            })
        .thenApplyAsync(
            out -> {
              for (PlayerRecord r : records) {
                if (!out.containsKey(r.id())) {
                  stored.apply(r.id()).ifPresent(s -> out.put(r.id(), s));
                }
              }
              return out;
            },
            worker);
  }

  // Typed statistics

  private CompletableFuture<Map<PlayerId, Long>> typed(
      Measure measure, List<PlayerRecord> records, int season, boolean all) {
    String stat = measure.stat();
    return onServer(
            () -> {
              Set<PlayerId> here = onlineIds();
              Map<PlayerId, Long> out = new HashMap<>();
              for (PlayerRecord r : records) {
                if (here.contains(r.id())) {
                  out.put(
                      r.id(),
                      platform.statistics().typed(r.id(), measure.typedKind(), measure.typedKey()));
                }
              }
              return out;
            })
        .thenApplyAsync(
            out -> {
              for (PlayerRecord r : records) {
                if (!out.containsKey(r.id())) {
                  platform
                      .statistics()
                      .storedTyped(r.id())
                      .ifPresent(s -> out.put(r.id(), s.getOrDefault(stat, 0L)));
                }
              }
              if (all) {
                return out;
              }
              Map<PlayerId, Long> since = new HashMap<>();
              boolean changed = false;
              Map<String, String> base = baselinesFor(season, stat);
              for (Map.Entry<PlayerId, Long> e : out.entrySet()) {
                String uuid = e.getKey().uuid().toString();
                String had = base.get(uuid);
                if (had == null) {
                  // First seen: their numbers count from now.
                  base.put(uuid, Long.toString(e.getValue()));
                  changed = true;
                  since.put(e.getKey(), 0L);
                } else {
                  since.put(e.getKey(), Math.max(0, e.getValue() - Long.parseLong(had)));
                }
              }
              if (changed) {
                save();
              }
              return since;
            },
            worker);
  }

  /** A season's baselines of one typed statistic, made (with its {@code since}) if new. */
  private Map<String, String> baselinesFor(int season, String stat) {
    Map<String, Map<String, String>> bySeason =
        baselines.computeIfAbsent(Integer.toString(season), s -> new ConcurrentHashMap<>());
    return bySeason.computeIfAbsent(
        stat,
        s -> {
          Map<String, String> made = new ConcurrentHashMap<>();
          made.put("since", clock.instant().toString());
          return made;
        });
  }

  /**
   * Since when a typed statistic counts in a season, if it was first used after the season began
   * (the first player's entry); empty if it counts from the start.
   */
  public Optional<Instant> since(int season, String stat) {
    Map<String, Map<String, String>> bySeason = baselines.get(Integer.toString(season));
    if (bySeason == null || !bySeason.containsKey(stat)) {
      return Optional.empty();
    }
    Instant at = Instant.parse(bySeason.get(stat).get("since"));
    Optional<Instant> began =
        stateOnServer.get().flatMap(s -> s.season() == season ? s.launchedAt() : Optional.empty());
    return began.isPresent() && !at.isAfter(began.get().plusSeconds(60))
        ? Optional.empty()
        : Optional.of(at);
  }

  /**
   * A player's baseline is taken at their season entry: so are the typed statistics in use, for
   * that season. Server thread.
   */
  public void entered(PlayerId player, int season) {
    if (!platform.capabilities().has(Capability.TYPED_STATISTICS)) {
      return;
    }
    Set<String> inUse = new HashSet<>();
    for (Map<String, Map<String, String>> bySeason : baselines.values()) {
      inUse.addAll(bySeason.keySet());
    }
    if (inUse.isEmpty()) {
      return;
    }
    Map<String, Long> now = new LinkedHashMap<>();
    for (String stat : inUse) {
      int colon = stat.indexOf(':');
      now.put(
          stat,
          platform.statistics().typed(player, stat.substring(0, colon), stat.substring(colon + 1)));
    }
    for (Map.Entry<String, Long> e : now.entrySet()) {
      Map<String, String> base = baselinesFor(season, e.getKey());
      base.put(player.uuid().toString(), Long.toString(e.getValue()));
    }
    save();
  }

  // Firsts, awards and advancements

  private Map<PlayerId, Long> firsts(List<PlayerRecord> records, int season, boolean all) {
    Map<PlayerId, Long> out = new HashMap<>();
    Optional<SeasonState> state = api.stateNow();
    for (PlayerRecord r : records) {
      long count = 0;
      for (int s : all ? r.seasons().keySet() : Set.of(season)) {
        int n = s;
        count +=
            state.map(st -> st.firsts(n)).orElse(List.of()).stream()
                .map(SeasonFirst::player)
                .filter(r.id()::equals)
                .count();
      }
      out.put(r.id(), count);
    }
    return out;
  }

  private Map<PlayerId, Long> awards(List<PlayerRecord> records, int season, boolean all) {
    Map<PlayerId, Long> out = new HashMap<>();
    Optional<SeasonState> state = api.stateNow();
    for (PlayerRecord r : records) {
      long count = 0;
      for (int s : all ? r.seasons().keySet() : Set.of(season)) {
        int n = s;
        count +=
            state.flatMap(st -> st.awards(n)).map(SeasonAwards::awards).orElse(List.of()).stream()
                .filter(a -> a.wonBy(r.id()))
                .count();
      }
      out.put(r.id(), count);
    }
    return out;
  }

  private CompletableFuture<Map<PlayerId, Long>> advancements(List<PlayerRecord> records) {
    return onServer(
            () -> {
              Set<PlayerId> here = onlineIds();
              Map<PlayerId, Long> out = new HashMap<>();
              for (PlayerRecord r : records) {
                if (here.contains(r.id())) {
                  out.put(r.id(), (long) platform.advancements().progress(r.id()).done().size());
                }
              }
              return out;
            })
        .thenApplyAsync(
            out -> {
              for (PlayerRecord r : records) {
                if (!out.containsKey(r.id())) {
                  platform
                      .advancements()
                      .stored(r.id())
                      .map(Advancements.Progress::done)
                      .ifPresent(done -> out.put(r.id(), (long) done.size()));
                }
              }
              return out;
            },
            worker);
  }

  /** How many advancements there are to complete, for a race's goal. Server thread. */
  public int advancementCount() {
    return platform.advancements().catalogue().size();
  }

  // Helpers

  private Set<PlayerId> onlineIds() {
    Set<PlayerId> out = new HashSet<>();
    for (PlayerRef ref : platform.players().online()) {
      out.add(ref.id());
    }
    return out;
  }

  private <T> CompletableFuture<T> onServer(Supplier<T> work) {
    CompletableFuture<T> done = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          try {
            done.complete(work.get());
          } catch (RuntimeException e) {
            done.completeExceptionally(e);
          }
        });
    return done;
  }

  private void load() {
    if (!Files.exists(file)) {
      return;
    }
    try {
      Map<String, Map<String, Map<String, String>>> read =
          GSON.fromJson(
              Files.readString(file, StandardCharsets.UTF_8),
              new TypeToken<Map<String, Map<String, Map<String, String>>>>() {}.getType());
      if (read != null) {
        read.forEach((season, stats) -> {
          Map<String, Map<String, String>> copy = new ConcurrentHashMap<>();
          stats.forEach((stat, values) -> copy.put(stat, new ConcurrentHashMap<>(values)));
          baselines.put(season, copy);
        });
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("Can't read {}; typed measures count from now", file, e);
    }
  }

  private void save() {
    Map<String, Map<String, Map<String, String>>> copy = new java.util.TreeMap<>();
    baselines.forEach((season, stats) -> {
      Map<String, Map<String, String>> s = new java.util.TreeMap<>();
      stats.forEach((stat, values) -> s.put(stat, new java.util.TreeMap<>(values)));
      copy.put(season, s);
    });
    String json = GSON.toJson(copy);
    var _ =
        writer.submit(() -> {
          Files.createDirectories(file.getParent());
          AtomicFiles.write(file, json.getBytes(StandardCharsets.UTF_8));
          return Boolean.TRUE;
        });
  }

  /** For tests and status: the typed statistics with baselines in a season. */
  List<String> tracked(int season) {
    return new ArrayList<>(baselines.getOrDefault(Integer.toString(season), Map.of()).keySet());
  }
}
