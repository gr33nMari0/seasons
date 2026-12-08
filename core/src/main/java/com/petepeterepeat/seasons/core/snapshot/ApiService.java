// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.snapshot;

import com.petepeterepeat.seasons.api.ArchiveView;
import com.petepeterepeat.seasons.api.AuditEntry;
import com.petepeterepeat.seasons.api.GalleryView;
import com.petepeterepeat.seasons.api.Leaderboards;
import com.petepeterepeat.seasons.api.MuseumView;
import com.petepeterepeat.seasons.api.OnlinePlayer;
import com.petepeterepeat.seasons.api.PendingPlayer;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonSummary;
import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.SeasonsApi;
import com.petepeterepeat.seasons.api.WaypointView;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.ArchivePages;
import com.petepeterepeat.seasons.core.archive.ArchiveRecord;
import com.petepeterepeat.seasons.core.archive.ArchiveSlot;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.MuseumFiles;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.map.Waypoint;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Presence;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.DragonState;
import com.petepeterepeat.seasons.core.season.SeasonAwards;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.zone.Zone;
import com.petepeterepeat.seasons.core.zone.Zones;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Seasons API's snapshots and views. The server thread refreshes the season every second and who's
 * online every {@code api.refresh} and at every join and leave, into atomic references; profiles,
 * galleries, archives and leaderboards are read from records and archives on a worker, hopping to
 * the server thread only to read online players' statistics. Nothing here waits on the server
 * thread or changes the world.
 */
public final class ApiService {
  private static final Logger LOG = SeasonsLog.get();

  /** How often the season is looked at, for its view and for events. */
  public static final Duration TICK = Duration.ofSeconds(1);

  /** How long a season's leaderboards are reused before they are worked out again. */
  static final Duration BOARDS_FOR = Duration.ofSeconds(5);

  private final Platform platform;
  private final ConfigHolder config;
  private final Clock clock;
  private final PlayerStore players;
  private final ArchiveFiles archives;
  private final Supplier<Optional<SeasonState>> stateOnServer;
  private final Supplier<List<Zones.InForce>> zonesOnServer;
  private final Executor worker;
  private final ApiEvents events;
  private final MuseumFiles museum;
  private final AuditLog audit;
  private final SerialWriter writer;

  // Written on the server thread, read anywhere.
  private volatile Optional<SeasonState> state = Optional.empty();
  private volatile Optional<SeasonView> season = Optional.empty();
  private volatile List<OnlinePlayer> online = List.of();
  private volatile com.petepeterepeat.seasons.api.AdvancementCatalogue catalogue =
      com.petepeterepeat.seasons.api.AdvancementCatalogue.EMPTY;
  private final Map<Integer, Cached> boards = new ConcurrentHashMap<>();
  private volatile @Nullable CachedProgress everyone;
  private Instant nextCatalogue = Instant.MIN;

  private @Nullable ScheduledTask ticker;
  private Instant nextRefresh = Instant.MIN;
  private boolean refreshSoon;
  private Optional<SeasonState> seen = Optional.empty();

  private record Cached(Instant at, CompletableFuture<Leaderboards> boards) {}

  private record CachedProgress(
      Instant at,
      CompletableFuture<List<com.petepeterepeat.seasons.api.PlayerAdvancements>> progress) {}

  /** How often the advancement catalogue is read again, for a datapack added by /reload. */
  static final Duration CATALOGUE_EVERY = Duration.ofMinutes(1);

  /**
   * Makes the service; {@link #start} takes the first snapshots.
   *
   * @param stateOnServer the season state, read on the server thread
   * @param zonesOnServer the zones in force, read on the server thread
   * @param worker reads records and archives
   * @param museum the museum's trophies, read on the writer thread as the museum writes them
   * @param audit the audit log, read on the writer thread after what it has appended
   */
  public ApiService(
      Platform platform,
      ConfigHolder config,
      Clock clock,
      PlayerStore players,
      ArchiveFiles archives,
      Supplier<Optional<SeasonState>> stateOnServer,
      Supplier<List<Zones.InForce>> zonesOnServer,
      Executor worker,
      ApiEvents events,
      MuseumFiles museum,
      AuditLog audit,
      SerialWriter writer) {
    this.platform = platform;
    this.config = config;
    this.clock = clock;
    this.players = players;
    this.archives = archives;
    this.stateOnServer = stateOnServer;
    this.zonesOnServer = zonesOnServer;
    this.worker = worker;
    this.events = events;
    this.museum = museum;
    this.audit = audit;
    this.writer = writer;
  }

  /** Takes the first snapshots and starts refreshing them. Server thread. */
  public void start() {
    seen = stateOnServer.get();
    tick();
    ticker = platform.scheduler().runGlobalRepeating(TICK, this::tick);
  }

  public void stop() {
    if (ticker != null) {
      ticker.cancel();
      ticker = null;
    }
    events.clear();
  }

  /** Every second on the server thread: the season, its events, and who's online when due. */
  void tick() {
    Optional<SeasonState> now = stateOnServer.get();
    state = now;
    season =
        now.map(s ->
            SeasonViews.of(
                s,
                zonesOnServer.get(),
                config.get().season(s.season()).map(SeasonFile::homecoming),
                upcomingOnServer.get(),
                Optional.of(config.get().config().decorating())));
    Map<String, String> names = new HashMap<>();
    for (Zones.InForce zone : zonesOnServer.get()) {
      names.put(zone.zone().id(), zone.zone().displayName());
      zone.zone().group().ifPresent(g -> names.put(g, zone.zone().displayName()));
    }
    changes(seen, now, clock.instant(), id -> names.getOrDefault(id, id.replace('-', ' ')))
        .forEach(events::publish);
    // Seasons whose awards were worked out since the last look: those seasons ended (M15). The
    // first look only learns which were already there.
    Set<Integer> known = endedKnown;
    if (known == null) {
      Set<Integer> first = new HashSet<>();
      now.ifPresent(st -> st.awards().forEach(x -> first.add(x.season())));
      endedKnown = first;
    } else {
      ended(known, now).forEach(events::publish);
    }
    seen = now;
    Instant at = clock.instant();
    if (!at.isBefore(nextCatalogue)) {
      nextCatalogue = at.plus(CATALOGUE_EVERY);
      refreshCatalogue();
    }
    if (refreshSoon || !at.isBefore(nextRefresh)) {
      refreshSoon = false;
      nextRefresh = at.plus(config.get().config().api().refresh());
      refreshOnline();
    }
  }

  /** The advancements, biomes and first items, from the server now. Server thread. */
  void refreshCatalogue() {
    List<com.petepeterepeat.seasons.api.AdvancementCatalogue.Advancement> list = new ArrayList<>();
    for (com.petepeterepeat.seasons.core.port.Advancements.Spec spec :
        platform.advancements().catalogue()) {
      list.add(
          new com.petepeterepeat.seasons.api.AdvancementCatalogue.Advancement(
              spec.id(), spec.title(), spec.parent(), spec.criteria(), spec.hidden()));
    }
    catalogue =
        new com.petepeterepeat.seasons.api.AdvancementCatalogue(
            list,
            platform.advancements().biomes(),
            List.copyOf(
                com.petepeterepeat.seasons.core.season.FirstsTracker.items(config.get().config())));
  }

  /** Who's online, from each player's presence now. Server thread. */
  void refreshOnline() {
    Duration afk = config.get().config().api().afkAfter();
    Map<String, List<Waypoint>> waypoints = config.get().waypoints().sets();
    List<Zone> zones = zonesOnServer.get().stream().map(Zones.InForce::zone).toList();
    List<OnlinePlayer> list = new ArrayList<>();
    for (PlayerRef player : platform.players().online()) {
      Optional<Presence> presence = platform.players().presence(player.id());
      if (presence.isEmpty() || presence.get().vanished()) {
        continue;
      }
      Presence p = presence.get();
      list.add(
          new OnlinePlayer(
              player.id().uuid(),
              player.name(),
              platform.players().skin(player.id()).flatMap(SkinUrl::of),
              p.at().dimension(),
              Regions.of(p.at(), p.biome(), waypoints, zones),
              p.idle().compareTo(afk) >= 0));
    }
    list.sort(java.util.Comparator.comparing(OnlinePlayer::name, String.CASE_INSENSITIVE_ORDER));
    online = List.copyOf(list);
  }

  /** Seasons whose end was already told, once the first look has been taken (M15). */
  private @Nullable Set<Integer> endedKnown;

  /**
   * {@code SeasonEnded} for each season whose awards are in the state but not yet in {@code known},
   * which it adds them to (M15). Compared by season, whatever season the state names by then.
   */
  static List<SeasonsEvent> ended(Set<Integer> known, Optional<SeasonState> now) {
    List<SeasonsEvent> out = new ArrayList<>();
    for (com.petepeterepeat.seasons.core.season.SeasonAwards given :
        now.map(SeasonState::awards).orElse(List.of())) {
      if (!known.add(given.season())) {
        continue;
      }
      out.add(
          new SeasonsEvent.SeasonEnded(
              given.at(),
              given.season(),
              given.given().stream()
                  .map(award ->
                      new SeasonsEvent.Award(
                          award.id(),
                          award.measure(),
                          award.value(),
                          award.winners().stream()
                              .map(w -> new PlayerName(w.player().uuid(), w.name()))
                              .toList()))
                  .toList()));
    }
    return out;
  }

  /**
   * The events between two looks at the season state. A season recorded since the last look (none
   * before, one now) counts as everything in it being new: /season init, end and launch can all
   * land between two looks. At startup the first look is the state already there, so nothing is
   * announced then.
   */
  static List<SeasonsEvent> changes(
      Optional<SeasonState> before, Optional<SeasonState> after, Instant at) {
    return changes(before, after, at, id -> id.replace('-', ' '));
  }

  /**
   * The events between two looks at the season state.
   *
   * @param zoneName a zone's or group's name as players read it, by id
   */
  static List<SeasonsEvent> changes(
      Optional<SeasonState> before,
      Optional<SeasonState> after,
      Instant at,
      java.util.function.Function<String, String> zoneName) {
    if (after.isEmpty()) {
      return List.of();
    }
    SeasonState is = after.get();
    // No season before: a different season from this one, with nothing in it.
    boolean sameSeason = before.map(was -> was.season() == is.season()).orElse(false);
    List<SeasonsEvent> out = new ArrayList<>();
    Optional<String> wasPhase = before.map(was -> SeasonViews.phase(was.phase()));
    String isPhase = SeasonViews.phase(is.phase());
    Optional<String> wasStage =
        before.flatMap(was -> SeasonViews.stage(was.phase())).map(SeasonViews::text);
    Optional<String> isStage = SeasonViews.stage(is.phase()).map(SeasonViews::text);
    if (!sameSeason || !wasPhase.equals(Optional.of(isPhase)) || !wasStage.equals(isStage)) {
      out.add(new SeasonsEvent.PhaseChanged(at, is.season(), isPhase, isStage));
    }
    if (is.homecomingAt().isPresent()
        && (!sameSeason || before.flatMap(SeasonState::homecomingAt).isEmpty())) {
      out.add(new SeasonsEvent.HomecomingStarted(is.homecomingAt().get(), is.season()));
    }
    Set<String> known = new HashSet<>();
    for (SeasonFirst first : before.map(SeasonState::firsts).orElse(List.of())) {
      known.add(first.season() + " " + first.key());
    }
    for (SeasonFirst first : is.firsts()) {
      if (!known.contains(first.season() + " " + first.key())) {
        out.add(
            new SeasonsEvent.SeasonFirst(
                first.at(),
                first.season(),
                first.key(),
                first.label(),
                new PlayerName(first.player().uuid(), first.name())));
      }
    }
    Optional<DragonState.Kill> kill = is.dragon().kill();
    if (kill.isPresent() && (!sameSeason || before.flatMap(was -> was.dragon().kill()).isEmpty())) {
      DragonState.Kill k = kill.get();
      out.add(
          new SeasonsEvent.DragonSlain(
              k.at(), is.season(), k.slayer().map(p -> new PlayerName(p.uuid(), k.name()))));
    }
    if (!sameSeason || before.isEmpty()) {
      return out;
    }
    SeasonState was = before.get();
    // Zones unlocked on their own, a group once (1.8).
    Set<String> opened = new HashSet<>();
    for (Map.Entry<String, Boolean> zone : is.zones().unlocked().entrySet()) {
      if (zone.getValue()
          && !Boolean.TRUE.equals(was.zones().unlocked().get(zone.getKey()))
          && opened.add(zoneName.apply(zone.getKey()))) {
        out.add(new SeasonsEvent.ZoneUnlocked(at, is.season(), zoneName.apply(zone.getKey())));
      }
    }
    for (Map.Entry<String, com.petepeterepeat.seasons.core.season.ZoneState.Countdown> countdown :
        is.zones().countdowns().entrySet()) {
      if (!was.zones().countdowns().containsKey(countdown.getKey())) {
        String target =
            countdown.getKey().equals("homecoming")
                ? "homecoming"
                : zoneName.apply(countdown.getKey());
        out.add(
            new SeasonsEvent.CountdownStarted(
                countdown.getValue().from(), is.season(), target, countdown.getValue().at()));
      }
    }
    if (is.decorating().open() && !was.decorating().open()) {
      out.add(
          new SeasonsEvent.DecoratingOpened(is.decorating().openedAt().orElse(at), is.season()));
    }
    Optional<DragonState.Kill> wasKill = was.dragon().kill();
    if (kill.isPresent()
        && kill.get().slayer().isPresent()
        && held(kill.get().egg())
        && !wasKill.map(k -> held(k.egg())).orElse(false)) {
      DragonState.Kill k = kill.get();
      out.add(
          new SeasonsEvent.EggHeld(
              at, is.season(), new PlayerName(k.slayer().get().uuid(), k.name())));
    }
    return out;
  }

  private static boolean held(DragonState.Egg egg) {
    return egg == DragonState.Egg.RETURNED || egg == DragonState.Egg.GIVEN;
  }

  // What's coming (1.8.0)

  private Supplier<List<com.petepeterepeat.seasons.core.zone.Upcoming.Moment>> upcomingOnServer =
      List::of;

  /** What is coming this season, read on the server thread with the rest of the snapshot. */
  public void bindUpcoming(
      Supplier<List<com.petepeterepeat.seasons.core.zone.Upcoming.Moment>> upcoming) {
    this.upcomingOnServer = upcoming;
  }

  // Events from elsewhere in Seasons

  private java.util.function.Predicate<PlayerId> excluded = player -> false;

  /** Accounts left off the leaderboards: alts (questions 407). */
  public void exclude(java.util.function.Predicate<PlayerId> accounts) {
    this.excluded = accounts;
  }

  /** A player joined: an event, and who's online is refreshed at the next tick. */
  public void joined(PlayerRef player) {
    refreshSoon = true;
    events.publish(
        new SeasonsEvent.PlayerJoined(
            clock.instant(), new PlayerName(player.id().uuid(), player.name())));
  }

  /** A player left: who's online is refreshed at the next tick. */
  public void left(PlayerId player) {
    refreshSoon = true;
  }

  /** A player walked into an announce-mode zone. */
  public void zoneEntered(PlayerId player, Zone zone) {
    events.publish(new SeasonsEvent.ZoneEntered(clock.instant(), name(player), zone.displayName()));
  }

  /** A finished season's recaps are ready (M12). */
  public void recapsReady(int season) {
    events.publish(new SeasonsEvent.RecapsReady(clock.instant(), season));
  }

  /**
   * {@code /web recap private|public}: saved in the player's record on the server thread, which
   * alone changes records.
   */
  public CompletableFuture<Void> setRecapHidden(UUID uuid, boolean hidden) {
    CompletableFuture<Void> done = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          Optional<PlayerRecord> record = players.find(new PlayerId(uuid));
          if (record.isEmpty()) {
            done.completeExceptionally(
                new IllegalArgumentException("Seasons has no record of " + uuid));
            return;
          }
          var _ =
              players
                  .putNow(record.get().withRecapHidden(hidden))
                  .whenComplete((ok, failure) -> {
                    if (failure != null) {
                      done.completeExceptionally(failure);
                    } else {
                      done.complete(null);
                    }
                  });
        });
    return done;
  }

  /** A player was archived into a season. */
  public void archived(PlayerId player, int season) {
    events.publish(new SeasonsEvent.PlayerArchived(clock.instant(), season, name(player)));
  }

  /** A player's name as the API gives it. */
  public PlayerName playerName(PlayerId player) {
    return name(player);
  }

  private PlayerName name(PlayerId player) {
    return new PlayerName(
        player.uuid(),
        players
            .find(player)
            .map(PlayerRecord::lastName)
            // Someone Seasons hasn't recorded, such as a cell assigned by UUID: the server's name.
            .or(() -> platform.players().knownName(player))
            .orElse(player.uuid().toString()));
  }

  // The API

  public Optional<SeasonView> season() {
    return season;
  }

  public List<OnlinePlayer> online() {
    return online;
  }

  public List<WaypointView> waypoints() {
    List<WaypointView> list = new ArrayList<>();
    config
        .get()
        .waypoints()
        .sets()
        .forEach((set, points) -> {
          for (Waypoint point : points) {
            list.add(
                new WaypointView(
                    set,
                    point.name(),
                    point.at().dimension(),
                    point.at().blockX(),
                    point.at().blockY(),
                    point.at().blockZ()));
          }
        });
    return List.copyOf(list);
  }

  public SeasonsApi.Subscription subscribe(Consumer<SeasonsEvent> listener) {
    return events.subscribe(listener);
  }

  public CompletableFuture<Optional<GalleryView>> gallery(int seasonNumber) {
    return CompletableFuture.supplyAsync(
        () -> {
          List<Gallery> galleries = galleries(seasonNumber);
          if (galleries.isEmpty()) {
            return Optional.empty();
          }
          Optional<SeasonAwards> awards = state.flatMap(s -> s.awards(seasonNumber));
          List<GalleryView.CellView> cells = new ArrayList<>();
          for (Gallery gallery : galleries) {
            for (Cell cell : gallery.cells()) {
              Optional<PlayerId> owner = cell.owner(seasonNumber);
              cells.add(
                  new GalleryView.CellView(
                      gallery.id(),
                      cell.id(),
                      owner.map(this::name),
                      owner.map(o -> awardIds(awards, o)).orElse(List.of())));
            }
          }
          return Optional.of(new GalleryView(seasonNumber, cells));
        },
        worker);
  }

  public CompletableFuture<Optional<ArchiveView>> archive(int seasonNumber, UUID uuid) {
    PlayerId player = new PlayerId(uuid);
    return CompletableFuture.supplyAsync(
        () -> {
          Optional<ArchiveRecord> read = read(player, seasonNumber);
          if (read.isEmpty()) {
            return Optional.empty();
          }
          ArchiveRecord archive = read.get();
          List<ArchiveView.ItemView> items = new ArrayList<>();
          for (List<Optional<ArchiveSlot>> page : ArchivePages.slots(archive)) {
            for (Optional<ArchiveSlot> slot : page) {
              slot.ifPresent(at ->
                  archive
                      .item(at)
                      .flatMap(item -> ItemText.describe(at.section(), item))
                      .ifPresent(items::add));
            }
          }
          Optional<SeasonAwards> awards = state.flatMap(s -> s.awards(seasonNumber));
          List<String> won =
              archive.honours().awards().isEmpty()
                  ? awardIds(awards, player)
                  : archive.honours().awards();
          return Optional.of(
              new ArchiveView(
                  new PlayerName(uuid, archive.name()),
                  seasonNumber,
                  archive.created(),
                  cellOf(player, seasonNumber),
                  won,
                  firsts(player, seasonNumber, archive.honours().firsts()),
                  items));
        },
        worker);
  }

  /** The player last seen with a name, ignoring case. */
  public CompletableFuture<Optional<UUID>> playerId(String name) {
    return CompletableFuture.supplyAsync(
        () ->
            players.all().stream()
                .filter(r -> r.lastName().equalsIgnoreCase(name.strip()))
                .findFirst()
                .map(r -> r.id().uuid()),
        worker);
  }

  public CompletableFuture<Optional<PlayerProfile>> profile(UUID uuid) {
    PlayerId player = new PlayerId(uuid);
    Optional<PlayerRecord> found = players.find(player);
    if (found.isEmpty()) {
      return CompletableFuture.completedFuture(Optional.empty());
    }
    PlayerRecord record = found.get();
    Map<Integer, PlayerRecord.SeasonPlay> plays = new java.util.TreeMap<>(record.seasons());
    List<Integer> seasons = List.copyOf(plays.keySet());
    return statistics(List.of(record), seasons)
        .thenApply(stats -> {
          Optional<SeasonState> now = state;
          List<PlayerProfile.PlayedSeason> played = new ArrayList<>();
          for (Map.Entry<Integer, PlayerRecord.SeasonPlay> entry : plays.entrySet()) {
            int s = entry.getKey();
            PlayerRecord.SeasonPlay play = entry.getValue();
            Optional<SeasonAwards> awards = now.flatMap(st -> st.awards(s));
            played.add(
                new PlayerProfile.PlayedSeason(
                    s,
                    play.firstSeen(),
                    play.lastSeen(),
                    play.playTime(),
                    cellOf(player, s),
                    awardIds(awards, player),
                    firsts(player, s, List.of()),
                    stats.getOrDefault(new Key(player, s), Map.of())));
          }
          return Optional.of(
              new PlayerProfile(
                  uuid,
                  record.lastName(),
                  online.stream()
                      .filter(p -> p.id().equals(uuid))
                      .findFirst()
                      .flatMap(OnlinePlayer::skin),
                  played,
                  record.leaderboardHidden()));
        });
  }

  public CompletableFuture<Leaderboards> leaderboards(int seasonNumber) {
    Instant now = clock.instant();
    Cached cached = boards.get(seasonNumber);
    if (cached != null && now.isBefore(cached.at().plus(BOARDS_FOR))) {
      return cached.boards();
    }
    List<PlayerRecord> played =
        players.all().stream()
            .filter(r -> r.played(seasonNumber) && !excluded.test(r.id()))
            .toList();
    CompletableFuture<Leaderboards> worked =
        statistics(played, List.of(seasonNumber))
            .thenApply(stats -> {
              Map<PlayerName, Map<String, Long>> byName = new LinkedHashMap<>();
              Set<UUID> hidden = new HashSet<>();
              for (PlayerRecord record : played) {
                byName.put(
                    new PlayerName(record.id().uuid(), record.lastName()),
                    stats.getOrDefault(new Key(record.id(), seasonNumber), Map.of()));
                if (record.leaderboardHidden()) {
                  hidden.add(record.id().uuid());
                }
              }
              return Boards.of(seasonNumber, byName, hidden);
            });
    boards.put(seasonNumber, new Cached(now, worked));
    return worked;
  }

  /**
   * Everyone who played a season, alts left out, best first by {@code cells.rankBy}: {@code
   * play-time}, {@code deaths}, {@code travelled}, {@code mob-kills} or a General-tab statistic id.
   * Anything else ranks by play time. Players hidden from the leaderboards are ranked too; nothing
   * shows the number behind their place.
   */
  public CompletableFuture<List<PlayerId>> ranking(int seasonNumber, String by) {
    List<PlayerRecord> played =
        players.all().stream()
            .filter(r -> r.played(seasonNumber) && !excluded.test(r.id()))
            .toList();
    java.util.function.ToLongFunction<Map<String, Long>> measure = Boards.measure(by);
    return statistics(played, List.of(seasonNumber))
        .thenApply(stats ->
            played.stream()
                .sorted(
                    java.util.Comparator.<PlayerRecord>comparingLong(r ->
                            -measure.applyAsLong(
                                stats.getOrDefault(new Key(r.id(), seasonNumber), Map.of())))
                        .thenComparing(r ->
                            java.util.Optional.ofNullable(r.seasons().get(seasonNumber))
                                .map(PlayerRecord.SeasonPlay::firstSeen)
                                .orElse(Instant.MAX)))
                .map(PlayerRecord::id)
                .toList());
  }

  /**
   * {@code /web privacy}: saved in the player's record on the server thread, which alone changes
   * records.
   */
  public CompletableFuture<Void> setLeaderboardHidden(UUID uuid, boolean hidden) {
    CompletableFuture<Void> done = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          Optional<PlayerRecord> record = players.find(new PlayerId(uuid));
          if (record.isEmpty()) {
            done.completeExceptionally(
                new IllegalArgumentException("Seasons has no record of " + uuid));
            return;
          }
          boards.clear();
          var _ =
              players
                  .putNow(record.get().withLeaderboardHidden(hidden))
                  .whenComplete((ok, failure) -> {
                    if (failure != null) {
                      done.completeExceptionally(failure);
                    } else {
                      done.complete(null);
                    }
                  });
        });
    return done;
  }

  // Advancements, firsts and the floor plan (Seasons API 1.5)

  public com.petepeterepeat.seasons.api.AdvancementCatalogue catalogue() {
    return catalogue;
  }

  /**
   * A player's progress this season: read on the server thread while they're online, else from the
   * game's file on a worker. Only advancements in the catalogue count.
   */
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.PlayerAdvancements>>
      advancements(UUID uuid) {
    Optional<PlayerRecord> record = players.find(new PlayerId(uuid));
    if (record.isEmpty()) {
      return CompletableFuture.completedFuture(Optional.empty());
    }
    return progress(List.of(record.get())).thenApply(list -> list.stream().findFirst());
  }

  /** Everyone who has played this season, reused for {@link #BOARDS_FOR}. */
  public CompletableFuture<List<com.petepeterepeat.seasons.api.PlayerAdvancements>>
      allAdvancements() {
    Instant now = clock.instant();
    CachedProgress cached = everyone;
    if (cached != null && now.isBefore(cached.at().plus(BOARDS_FOR))) {
      return cached.progress();
    }
    CompletableFuture<List<com.petepeterepeat.seasons.api.PlayerAdvancements>> worked =
        progress(players.all());
    everyone = new CachedProgress(now, worked);
    return worked;
  }

  /**
   * The progress of those of {@code records} who played the season now: online players' on the
   * server thread, the rest from the game's files on a worker.
   */
  private CompletableFuture<List<com.petepeterepeat.seasons.api.PlayerAdvancements>> progress(
      Collection<PlayerRecord> records) {
    CompletableFuture<Map<PlayerId, com.petepeterepeat.seasons.core.port.Advancements.Progress>>
        live = new CompletableFuture<>();
    CompletableFuture<Integer> current = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          try {
            int season = stateOnServer.get().map(SeasonState::season).orElse(-1);
            Map<PlayerId, com.petepeterepeat.seasons.core.port.Advancements.Progress> now =
                new HashMap<>();
            for (PlayerRef ref : platform.players().online()) {
              for (PlayerRecord record : records) {
                if (record.id().equals(ref.id()) && record.played(season)) {
                  now.put(ref.id(), platform.advancements().progress(ref.id()));
                }
              }
            }
            current.complete(season);
            live.complete(now);
          } catch (RuntimeException e) {
            current.completeExceptionally(e);
            live.completeExceptionally(e);
          }
        });
    Set<String> known = new HashSet<>();
    for (com.petepeterepeat.seasons.api.AdvancementCatalogue.Advancement a :
        catalogue.advancements()) {
      known.add(a.id());
    }
    return live.thenCombineAsync(
        current,
        (now, season) -> {
          List<com.petepeterepeat.seasons.api.PlayerAdvancements> out = new ArrayList<>();
          for (PlayerRecord record : records) {
            if (!record.played(season)) {
              continue;
            }
            Optional<com.petepeterepeat.seasons.core.port.Advancements.Progress> progress =
                Optional.ofNullable(now.get(record.id()))
                    .or(() -> platform.advancements().stored(record.id()));
            if (progress.isEmpty()) {
              continue;
            }
            Map<String, List<String>> awarded = new java.util.TreeMap<>();
            progress
                .get()
                .awarded()
                .forEach((id, criteria) -> {
                  if (known.isEmpty() || known.contains(id)) {
                    awarded.put(id, criteria.stream().sorted().toList());
                  }
                });
            List<String> done =
                progress.get().done().stream()
                    .filter(id -> known.isEmpty() || known.contains(id))
                    .sorted()
                    .toList();
            out.add(
                new com.petepeterepeat.seasons.api.PlayerAdvancements(
                    new PlayerName(record.id().uuid(), record.lastName()),
                    awarded,
                    done,
                    record.leaderboardHidden()));
          }
          out.sort(
              java.util.Comparator.comparing(
                  (com.petepeterepeat.seasons.api.PlayerAdvancements p) -> p.player().name(),
                  String.CASE_INSENSITIVE_ORDER));
          return List.copyOf(out);
        },
        worker);
  }

  /** A season's firsts, oldest first, from the season state. */
  public CompletableFuture<List<com.petepeterepeat.seasons.api.FirstClaim>> firsts(
      int seasonNumber) {
    List<SeasonFirst> all = state.map(s -> s.firsts(seasonNumber)).orElse(List.of());
    return CompletableFuture.completedFuture(
        all.stream()
            .map(f ->
                new com.petepeterepeat.seasons.api.FirstClaim(
                    f.key(), f.label(), new PlayerName(f.player().uuid(), f.name()), f.at()))
            .toList());
  }

  /** A season's galleries as a floor plan: in blocks from each gallery's own corner. */
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.HallPlan>> hallPlan(
      int seasonNumber) {
    com.petepeterepeat.seasons.core.hall.HallLayout hall = config.get().hall();
    return CompletableFuture.supplyAsync(
        () -> {
          List<Gallery> galleries = galleries(seasonNumber);
          if (galleries.isEmpty()) {
            return Optional.empty();
          }
          return Optional.of(Plans.of(seasonNumber, galleries, this::name, hall));
        },
        worker);
  }

  /** The whole Hall seen from above (since 1.8). */
  public CompletableFuture<com.petepeterepeat.seasons.api.HallMap> hallMap() {
    com.petepeterepeat.seasons.core.hall.HallLayout hall = config.get().hall();
    List<Gallery> all = List.copyOf(config.get().allGalleries());
    return CompletableFuture.supplyAsync(() -> Plans.map(all, this::name, hall), worker);
  }

  /**
   * The Hall's displays and display areas (M15), placed relative to the hub as {@link #hallMap}
   * places galleries, each with what holds it and the command that takes a player there.
   */
  public com.petepeterepeat.seasons.api.HallDisplayView hallDisplays(
      java.util.Collection<com.petepeterepeat.seasons.core.hall.HallDisplays.Display> displays) {
    com.petepeterepeat.seasons.core.hall.HallLayout hall = config.get().hall();
    List<Gallery> galleries = List.copyOf(config.get().allGalleries());
    List<com.petepeterepeat.seasons.api.HallDisplayView.Area> areas = new ArrayList<>();
    hall.displayAreas()
        .forEach((id, box) ->
            areas.add(
                new com.petepeterepeat.seasons.api.HallDisplayView.Area(
                    id, Plans.place(hall, box))));
    List<com.petepeterepeat.seasons.api.HallDisplayView.Display> out = new ArrayList<>();
    for (com.petepeterepeat.seasons.core.hall.HallDisplays.Display d : displays) {
      com.petepeterepeat.seasons.core.port.Position at = d.at();
      String box = "hub";
      String visit = "/hof";
      for (Gallery g : galleries) {
        if (g.bounds().map(b -> b.contains(at)).orElse(false)) {
          box = g.id();
          visit = g.kind() == Gallery.Kind.MUSEUM ? "/museum " + g.id() : "/hof " + g.season();
        }
      }
      for (Map.Entry<String, com.petepeterepeat.seasons.core.hall.Bounds> area :
          hall.displayAreas().entrySet()) {
        if (area.getValue().contains(at)) {
          box = area.getKey();
        }
      }
      com.petepeterepeat.seasons.core.hall.Bounds block =
          com.petepeterepeat.seasons.core.hall.Bounds.between(
              at.dimension(),
              at.blockX(),
              at.blockY(),
              at.blockZ(),
              at.blockX(),
              at.blockY(),
              at.blockZ());
      out.add(
          new com.petepeterepeat.seasons.api.HallDisplayView.Display(
              d.id(), d.kind().id(), d.measure(), d.span(), box, Plans.place(hall, block), visit));
    }
    return new com.petepeterepeat.seasons.api.HallDisplayView(areas, out);
  }

  // Reference (Seasons API 1.3)

  public CompletableFuture<List<SeasonSummary>> seasons() {
    Optional<SeasonState> now = state;
    List<Gallery> galleries = List.copyOf(config.get().allGalleries());
    return CompletableFuture.supplyAsync(
        () -> ApiReference.seasons(players.all(), now, galleries), worker);
  }

  public CompletableFuture<MuseumView> museum() {
    Optional<SeasonState> now = state;
    List<Gallery> galleries = List.copyOf(config.get().allGalleries());
    return writer.submit(() -> {
      Map<String, MuseumFiles.Trophy> trophies = museum.trophies();
      Map<String, Optional<com.petepeterepeat.seasons.core.port.NeutralItem>> items =
          new HashMap<>();
      for (String anchor : trophies.keySet()) {
        items.put(anchor, museum.item(anchor));
      }
      return ApiReference.museum(
          trophies, a -> items.getOrDefault(a, Optional.empty()), museum.stories(), galleries, now);
    });
  }

  public CompletableFuture<List<PendingPlayer>> pending() {
    Optional<SeasonState> now = state;
    return CompletableFuture.supplyAsync(() -> ApiReference.pending(players.all(), now), worker);
  }

  public CompletableFuture<com.petepeterepeat.seasons.api.AuditPage> audit(
      com.petepeterepeat.seasons.api.AuditQuery query) {
    return audit
        .page(
            query.before().flatMap(AuditLog.Cursor::parse),
            query.kind().filter(k -> !k.isBlank()),
            query.player().filter(p -> !p.isBlank()),
            Math.max(0, Math.min(query.count(), 500)))
        .thenApply(page ->
            new com.petepeterepeat.seasons.api.AuditPage(
                page.entries().stream().map(ApiReference::audit).toList(),
                page.next().map(AuditLog.Cursor::toString)));
  }

  public CompletableFuture<List<AuditEntry>> audit(int count) {
    return audit
        .recent(Optional.empty(), Math.max(0, Math.min(count, 500)))
        .thenApply(entries -> entries.stream().map(ApiReference::audit).toList());
  }

  // Statistics

  private record Key(PlayerId player, int season) {}

  /**
   * Each player's season difference of the General-tab statistics for each season asked: from their
   * archive once archived, otherwise for the season in progress the game's statistics now less the
   * season's baseline (read on the server thread for online players, from disk for the rest).
   */
  private CompletableFuture<Map<Key, Map<String, Long>>> statistics(
      Collection<PlayerRecord> records, List<Integer> seasons) {
    // First on the server thread, which alone knows the season now (the snapshot can be a second
    // behind) and can read online players' statistics; then the disk on a worker.
    CompletableFuture<Live> live = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          try {
            int current = stateOnServer.get().map(SeasonState::season).orElse(-1);
            Set<UUID> onlineNow = new HashSet<>();
            for (PlayerRef ref : platform.players().online()) {
              onlineNow.add(ref.id().uuid());
            }
            Map<PlayerId, Map<String, Long>> general = new HashMap<>();
            if (seasons.contains(current)) {
              for (PlayerRecord record : records) {
                if (record.played(current) && onlineNow.contains(record.id().uuid())) {
                  Map<String, Long> now = platform.statistics().general(record.id());
                  if (!now.isEmpty()) {
                    general.put(record.id(), now);
                  }
                }
              }
            }
            live.complete(new Live(current, general));
          } catch (RuntimeException e) {
            live.completeExceptionally(e);
          }
        });
    return live.thenApplyAsync(
        now -> {
          Map<Key, Map<String, Long>> out = new HashMap<>();
          for (PlayerRecord record : records) {
            for (int s : seasons) {
              Optional<ArchiveRecord> archive = read(record.id(), s);
              if (archive.isPresent()) {
                out.put(new Key(record.id(), s), archive.get().statistics());
              } else if (s == now.season() && record.played(s)) {
                Optional<Map<String, Long>> stats =
                    Optional.ofNullable(now.general().get(record.id()))
                        .or(() -> platform.statistics().stored(record.id()));
                stats.ifPresent(st -> out.put(new Key(record.id(), s), difference(st, record, s)));
              }
            }
          }
          return out;
        },
        worker);
  }

  /**
   * Each player's season difference of the General-tab statistics (and Seasons' counts, once
   * archived) for one season, by player (M14): as the leaderboards have them.
   */
  CompletableFuture<Map<PlayerId, Map<String, Long>>> seasonStatistics(
      Collection<PlayerRecord> records, int seasonNumber) {
    return statistics(records, List.of(seasonNumber))
        .thenApply(stats -> {
          Map<PlayerId, Map<String, Long>> out = new HashMap<>();
          stats.forEach((key, value) -> out.put(key.player(), value));
          return out;
        });
  }

  /** The season state as the snapshot has it (M14). */
  Optional<SeasonState> stateNow() {
    return state;
  }

  /** The season now and online players' statistics, as the server thread read them. */
  private record Live(int season, Map<PlayerId, Map<String, Long>> general) {}

  private static Map<String, Long> difference(
      Map<String, Long> now, PlayerRecord record, int seasonNumber) {
    Map<String, Long> baseline = record.baseline(seasonNumber).orElse(Map.of());
    Map<String, Long> out = new HashMap<>();
    now.forEach((id, value) -> out.put(id, Math.max(0, value - baseline.getOrDefault(id, 0L))));
    return out;
  }

  // Helpers

  private List<Gallery> galleries(int seasonNumber) {
    return config.get().allGalleries().stream()
        .filter(g -> g.season() == seasonNumber)
        .sorted(java.util.Comparator.comparing(Gallery::id))
        .toList();
  }

  private Optional<String> cellOf(PlayerId player, int seasonNumber) {
    for (Gallery gallery : galleries(seasonNumber)) {
      Optional<Cell> cell = gallery.cellOf(player);
      if (cell.isPresent()) {
        return Optional.of(gallery.id() + "/" + cell.get().id());
      }
    }
    return Optional.empty();
  }

  private static List<String> awardIds(Optional<SeasonAwards> awards, PlayerId player) {
    return awards
        .map(a -> a.wonBy(player).stream().map(SeasonAwards.Award::id).toList())
        .orElse(List.of());
  }

  private List<PlayerProfile.First> firsts(
      PlayerId player, int seasonNumber, List<SeasonFirst> fallback) {
    List<SeasonFirst> all =
        state.map(s -> s.firsts(seasonNumber)).filter(l -> !l.isEmpty()).orElse(fallback);
    return all.stream()
        .filter(f -> f.player().equals(player))
        .map(f -> new PlayerProfile.First(f.key(), f.label(), f.at()))
        .toList();
  }

  private Optional<ArchiveRecord> read(PlayerId player, int seasonNumber) {
    try {
      return archives.read(player, seasonNumber);
    } catch (IOException e) {
      LOG.warn("Can't read {}'s Season {} archive for Seasons API", player, seasonNumber, e);
      return Optional.empty();
    } catch (UncheckedIOException e) {
      return Optional.empty();
    }
  }
}
