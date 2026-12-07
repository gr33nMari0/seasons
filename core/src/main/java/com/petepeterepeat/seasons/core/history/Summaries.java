// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.ArchiveRecord;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.season.FirstsTracker;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonAwards;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Season summaries (M12): written when a finished season's awards are settled, again whenever a
 * late player is archived into it, and at startup for every finished season with archives but no
 * summary yet, as after an upgrade. Kept in memory for history, recaps and exports, so none of them
 * reads an archive. Seasons are worked out one at a time each, like awards: a request while one is
 * being written writes it again after.
 */
public final class Summaries {
  private static final Logger LOG = SeasonsLog.get();

  private final SummaryFiles files;
  private final ArchiveFiles archives;
  private final PlayerStore players;
  private final SerialWriter writer;
  private final Supplier<Optional<SeasonState>> state;
  private final Supplier<Collection<Gallery>> galleries;
  private final Clock clock;
  private final Executor serverThread;

  private final Map<Integer, SeasonFigures> known = new ConcurrentHashMap<>();
  private final Set<Integer> working = new HashSet<>();
  private final Set<Integer> again = new HashSet<>();
  private Predicate<PlayerId> excluded = player -> false;
  private IntConsumer ready = season -> {};

  /**
   * @param state the season state, read on the server thread
   * @param galleries every gallery, read on the server thread
   */
  public Summaries(
      SummaryFiles files,
      ArchiveFiles archives,
      PlayerStore players,
      SerialWriter writer,
      Supplier<Optional<SeasonState>> state,
      Supplier<Collection<Gallery>> galleries,
      Clock clock,
      Executor serverThread) {
    this.files = files;
    this.archives = archives;
    this.players = players;
    this.writer = writer;
    this.state = state;
    this.galleries = galleries;
    this.clock = clock;
    this.serverThread = serverThread;
  }

  /** Accounts that aren't ranked: alts (questions 407). */
  public void exclude(Predicate<PlayerId> accounts) {
    this.excluded = accounts;
  }

  /**
   * Called on the server thread when a season's summary is written for the first time while it is
   * the season just ended, in its Intermission: its recaps are ready.
   */
  public void onReady(IntConsumer listener) {
    this.ready = listener;
  }

  public SummaryFiles files() {
    return files;
  }

  /**
   * Reads the summaries there are, then writes any finished season's that is missing. On the server
   * thread; the reading happens on the writer.
   */
  public CompletableFuture<Void> start() {
    return writer
        .submit(() -> {
          Map<Integer, SeasonFigures> read = new HashMap<>();
          for (int season : files.seasons()) {
            try {
              files.read(season).ifPresent(f -> read.put(season, f));
            } catch (IOException | RuntimeException e) {
              LOG.error(
                  "Can't read Season {}'s summary; /season summary rebuild {}", season, season, e);
            }
          }
          return read;
        })
        .thenAcceptAsync(
            read -> {
              known.putAll(read);
              for (int season : finished()) {
                if (!known.containsKey(season)) {
                  var _ = rebuild(season);
                }
              }
            },
            serverThread);
  }

  /** Seasons that have ended: every one before the current, and the current in its Intermission. */
  public List<Integer> finished() {
    Optional<SeasonState> now = state.get();
    if (now.isEmpty()) {
      return List.of();
    }
    Set<Integer> seasons = new TreeSet<>();
    for (PlayerRecord record : players.all()) {
      seasons.addAll(record.seasons().keySet());
    }
    for (Gallery gallery : galleries.get()) {
      seasons.add(gallery.season());
    }
    int current = now.get().season();
    boolean ended = now.get().phase() instanceof Phase.Intermission;
    return seasons.stream().filter(s -> s < current || (s == current && ended)).toList();
  }

  /** A season's summary, if it has one. */
  public Optional<SeasonFigures> get(int season) {
    return Optional.ofNullable(known.get(season));
  }

  /** Every summary, oldest first. */
  public List<SeasonFigures> all() {
    return known.values().stream().sorted(Comparator.comparingInt(SeasonFigures::season)).toList();
  }

  /** A player was archived into a season: its summary is written again, if it has ended. */
  public void archived(PlayerId player, int season) {
    if (finished().contains(season)) {
      var _ = rebuild(season);
    }
  }

  /**
   * Writes a season's summary from its archives, the players' records and the season state. On the
   * server thread; the future completes there once it is written, with it.
   */
  public CompletableFuture<SeasonFigures> rebuild(int season) {
    CompletableFuture<SeasonFigures> done = new CompletableFuture<>();
    if (!working.add(season)) {
      again.add(season);
      done.completeExceptionally(new IllegalStateException("already being written"));
      return done;
    }
    Optional<SeasonState> now = state.get();
    List<SeasonFirst> firsts = now.map(s -> s.firsts(season)).orElse(List.of());
    Optional<SeasonAwards> awards = now.flatMap(s -> s.awards(season));
    Map<PlayerId, PlayerRecord> records = new HashMap<>();
    players.all().forEach(r -> records.put(r.id(), r));
    Map<PlayerId, String> cells = cells(season);
    Set<PlayerId> alts = new HashSet<>();
    records.keySet().stream().filter(excluded).forEach(alts::add);
    boolean fresh = !known.containsKey(season);
    boolean announce =
        fresh
            && now.map(s -> s.season() == season && s.phase() instanceof Phase.Intermission)
                .orElse(false);
    Instant at = clock.instant();
    var _ =
        writer
            .submit(() -> {
              ArchiveFiles.SeasonArchives found = archives.all(season);
              SeasonFigures figures =
                  compute(season, found.records(), records, firsts, awards, cells, alts, at);
              boolean existed = files.exists(season);
              files.write(figures);
              return new Written(figures, existed);
            })
            .whenCompleteAsync(
                (written, failure) -> {
                  working.remove(season);
                  if (failure != null) {
                    LOG.error("Can't write Season {}'s summary", season, failure);
                    done.completeExceptionally(failure);
                  } else {
                    known.put(season, written.figures());
                    done.complete(written.figures());
                    if (announce && !written.existed() && !written.figures().players().isEmpty()) {
                      ready.accept(season);
                    }
                  }
                  if (again.remove(season)) {
                    var _ = rebuild(season);
                  }
                },
                serverThread);
    return done;
  }

  private record Written(SeasonFigures figures, boolean existed) {}

  private Map<PlayerId, String> cells(int season) {
    Map<PlayerId, String> out = new HashMap<>();
    for (Gallery gallery : galleries.get()) {
      if (gallery.season() != season) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        cell.owner(season)
            .ifPresent(owner -> out.putIfAbsent(owner, gallery.id() + "/" + cell.id()));
      }
    }
    return out;
  }

  /** Who has had their recap of a season opened for them; on the writer. */
  public CompletableFuture<Set<UUID>> opened(int season) {
    return writer.submit(() -> files.opened(season));
  }

  /** Remembers that these players have had their recap opened for them. */
  public CompletableFuture<Boolean> markOpened(int season, Set<UUID> more) {
    return writer.submit(() -> {
      Set<UUID> all = new HashSet<>(files.opened(season));
      all.addAll(more);
      files.markOpened(season, all);
      return true;
    });
  }

  /**
   * A season's summary from its archives. Ranks count everyone but alts and imported cells, 1 for
   * the most, ties sharing a rank.
   *
   * @param cells each player's cell, as {@code gallery/cell}
   * @param alts accounts left out of ranks
   */
  public static SeasonFigures compute(
      int season,
      List<ArchiveRecord> found,
      Map<PlayerId, PlayerRecord> records,
      List<SeasonFirst> firsts,
      Optional<SeasonAwards> awards,
      Map<PlayerId, String> cells,
      Set<PlayerId> alts,
      Instant now) {
    List<ArchiveRecord> archived =
        found.stream()
            .sorted(Comparator.comparing(a -> a.name().toLowerCase(Locale.ROOT)))
            .toList();
    Map<PlayerId, Map<String, Long>> figures = new LinkedHashMap<>();
    for (ArchiveRecord archive : archived) {
      figures.put(archive.player(), Figures.of(archive));
    }
    List<PlayerId> rankedPlayers =
        archived.stream()
            .filter(a -> a.imported().isEmpty() && !alts.contains(a.player()))
            .map(ArchiveRecord::player)
            .toList();
    Map<PlayerId, Map<String, Integer>> ranks = new HashMap<>();
    for (String key : SeasonFigures.FIGURES) {
      for (PlayerId player : rankedPlayers) {
        long value = figures.getOrDefault(player, Map.of()).getOrDefault(key, 0L);
        int rank = 1;
        for (PlayerId other : rankedPlayers) {
          if (figures.getOrDefault(other, Map.of()).getOrDefault(key, 0L) > value) {
            rank++;
          }
        }
        ranks.computeIfAbsent(player, p -> new LinkedHashMap<>()).put(key, rank);
      }
    }
    Map<String, Long> totals = new LinkedHashMap<>();
    for (String key : SeasonFigures.FIGURES) {
      long sum = 0;
      for (ArchiveRecord archive : archived) {
        if (key.equals("furthest") || key.equals("advancements")) {
          sum =
              Math.max(sum, figures.getOrDefault(archive.player(), Map.of()).getOrDefault(key, 0L));
        } else {
          sum += figures.getOrDefault(archive.player(), Map.of()).getOrDefault(key, 0L);
        }
      }
      totals.put(key, sum);
    }
    Instant first = Instant.MAX;
    Instant last = Instant.MIN;
    List<SeasonFigures.PlayerFigures> entries = new ArrayList<>();
    for (ArchiveRecord archive : archived) {
      Optional<PlayerRecord.SeasonPlay> play =
          Optional.ofNullable(records.get(archive.player()))
              .flatMap(r -> Optional.ofNullable(r.seasons().get(season)));
      Instant from = play.map(PlayerRecord.SeasonPlay::firstSeen).orElse(archive.created());
      Instant to = play.map(PlayerRecord.SeasonPlay::lastSeen).orElse(archive.created());
      if (play.isPresent()) {
        first = from.isBefore(first) ? from : first;
        last = to.isAfter(last) ? to : last;
      }
      List<PlayerProfile.First> theirs =
          firsts.stream()
              .filter(f -> f.player().equals(archive.player()))
              .map(f -> new PlayerProfile.First(f.key(), f.label(), f.at()))
              .toList();
      if (theirs.isEmpty()) {
        theirs =
            archive.honours().firsts().stream()
                .map(f -> new PlayerProfile.First(f.key(), f.label(), f.at()))
                .toList();
      }
      List<String> won =
          awards
              .map(a -> a.wonBy(archive.player()).stream().map(SeasonAwards.Award::id).toList())
              .filter(l -> !l.isEmpty())
              .orElse(archive.honours().awards());
      entries.add(
          new SeasonFigures.PlayerFigures(
              new PlayerName(archive.player().uuid(), archive.name()),
              from,
              to,
              play.map(p -> p.playTime().toSeconds())
                  .orElse(
                      figures
                          .getOrDefault(archive.player(), Map.of())
                          .getOrDefault("play-time", 0L)),
              figures.getOrDefault(archive.player(), Map.of()),
              ranks.getOrDefault(archive.player(), Map.of()),
              Optional.ofNullable(cells.get(archive.player())),
              theirs,
              won,
              archive.imported().isPresent(),
              false,
              false));
    }
    if (first.equals(Instant.MAX)) {
      first =
          archived.stream().map(ArchiveRecord::created).min(Comparator.naturalOrder()).orElse(now);
      last =
          archived.stream().map(ArchiveRecord::created).max(Comparator.naturalOrder()).orElse(now);
    }
    Optional<SeasonFirst> slayer =
        firsts.stream().filter(f -> f.key().equals(FirstsTracker.DRAGON)).findFirst();
    List<SeasonFigures.Award> given = new ArrayList<>();
    awards.ifPresent(a ->
        a.awards().stream()
            .filter(award -> !award.winners().isEmpty())
            .forEach(award ->
                given.add(
                    new SeasonFigures.Award(
                        award.id(),
                        award.measure(),
                        award.value(),
                        award.winners().stream()
                            .map(w -> new PlayerName(w.player().uuid(), w.name()))
                            .toList()))));
    return new SeasonFigures(
        season,
        first,
        last,
        slayer.map(s -> new PlayerName(s.player().uuid(), s.name())),
        slayer.map(SeasonFirst::at),
        firsts.stream()
            .map(f ->
                new FirstClaim(
                    f.key(), f.label(), new PlayerName(f.player().uuid(), f.name()), f.at()))
            .toList(),
        given,
        totals,
        rankedPlayers.size(),
        entries,
        now);
  }
}
