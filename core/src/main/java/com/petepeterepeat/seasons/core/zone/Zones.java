// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.Durations;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.event.Intent;
import com.petepeterepeat.seasons.core.hall.HallAudit;
import com.petepeterepeat.seasons.core.log.DebugArea;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Milestones;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.port.ZoneGuard;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.season.Transition;
import com.petepeterepeat.seasons.core.season.ZoneState;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The zones over the old world while a season is played: what each stops now, players kept out of
 * blocked zones, nothing changed across their edges, no building in no-build zones, entries
 * announced, unlock conditions, and Homecoming. A season's zones come from its season file and lock
 * at its launch; until Homecoming each is locked unless unlocked on its own, and after it each is
 * in its after-unlock mode unless locked again. Server thread only.
 */
public final class Zones implements ZoneGuard, Milestones {
  private static final Logger LOG = SeasonsLog.get();

  /** Exempt from every zone: entering, building, and anything across an edge. */
  public static final String BYPASS = "seasons.zone.bypass";

  /** A refused interaction. */
  static final String BLOCKED = "zone-blocked";

  /** An interaction allowed only by {@link #BYPASS}. */
  static final String BYPASSED = "zone-bypass";

  /** How often the sweep runs: each run checks a tenth of the players, so each every 10 ticks. */
  private static final Duration SWEEP = Duration.ofMillis(50);

  private static final int SWEEP_SLICES = 10;
  private static final Duration CONDITIONS = Duration.ofSeconds(1);
  private static final String THE_END = "minecraft:the_end";

  /** Entities that are building, not using: placing or breaking them is refused in no-build. */
  private static final Set<String> FIXTURES =
      Set.of("item_frame", "glow_item_frame", "painting", "armor_stand", "cushion");

  private final Platform platform;
  private final ConfigHolder config;
  private final Announcer announcer;
  private final HallAudit audit;
  private final AuditLog log;
  private final Clock clock;
  private final Predicate<Position> exempt;
  private final IntFunction<Optional<Position>> seasonSpawn;
  private final Predicate<PlayerId> held;
  private @Nullable SeasonService seasons;

  private @Nullable ConfigSnapshot builtFrom;
  private @Nullable SeasonState builtFor;
  private ZoneMap map = ZoneMap.EMPTY;

  /** Where each player last stood outside every blocked zone, as the sweep and moves saw them. */
  private final Map<PlayerId, Position> lastValid = new HashMap<>();

  /** Players Seasons is sending out of a zone right now. */
  private final Set<PlayerId> sending = new HashSet<>();

  /** The announce zone each player was last seen in, so staying inside isn't entering again. */
  private final Map<PlayerId, String> announcedIn = new HashMap<>();

  /** Which zones each player was announced entering, and on which day. */
  private final Map<PlayerId, Map<String, LocalDate>> announced = new HashMap<>();

  private long sweeps;
  private final List<ScheduledTask> tasks = new ArrayList<>();

  private final FrontierBorder borders;
  private final PlayerStore players;

  /** The zones the sweep last saw, so a change reaches every player's border at once. */
  private @Nullable ZoneMap swept;

  /**
   * @param exempt where no zone ever applies: the Hall
   * @param seasonSpawn the spawn of a season, if it has one
   * @param held players Seasons is archiving or catching up, whom the sweep leaves alone
   * @param players where each player's last valid position is kept between sessions
   */
  public Zones(
      Platform platform,
      ConfigHolder config,
      Announcer announcer,
      AuditLog log,
      Clock clock,
      Predicate<Position> exempt,
      IntFunction<Optional<Position>> seasonSpawn,
      Predicate<PlayerId> held,
      PlayerStore players) {
    this.players = players;
    this.platform = platform;
    this.config = config;
    this.announcer = announcer;
    this.audit = new HallAudit(log, clock, DebugArea.ZONES);
    this.log = log;
    this.clock = clock;
    this.exempt = exempt;
    this.seasonSpawn = seasonSpawn;
    this.held = held;
    this.borders = new FrontierBorder(platform.players());
    this.bars =
        new CountdownBars(
            platform.players(),
            seconds -> message("countdown.second", "seconds", Long.toString(seconds)));
  }

  /** The bars and titles of unlocks counting down. */
  private final CountdownBars bars;

  /** Whether no zone is in force for now: the server is being set up (M11 plan, S1). */
  private java.util.function.BooleanSupplier paused = () -> false;

  private boolean builtPaused;

  public void bindPaused(java.util.function.BooleanSupplier next) {
    this.paused = next;
  }

  /** Connects the season service, once it exists. */
  public void bind(SeasonService seasons) {
    this.seasons = seasons;
  }

  public void start() {
    tasks.add(platform.scheduler().runGlobalRepeating(SWEEP, this::sweep));
    tasks.add(platform.scheduler().runGlobalRepeating(CONDITIONS, this::checkConditions));
    tasks.add(platform.scheduler().runGlobalRepeating(HallAudit.WINDOW, audit::flush));
  }

  public void stop() {
    tasks.forEach(ScheduledTask::cancel);
    tasks.clear();
    lastValid.forEach(this::remember);
    audit.flushAll();
    borders.clear();
    bars.clear();
  }

  // What is in force

  private Optional<SeasonState> state() {
    return seasons == null ? Optional.empty() : seasons.state();
  }

  /**
   * The zones in force now, rebuilt when the files or the season state have changed. Every reload
   * and every change to the state makes a new object, so identity is the cheap test intended.
   */
  @SuppressWarnings("ReferenceEquality")
  ZoneMap map() {
    ConfigSnapshot snapshot = config.get();
    SeasonState current = state().orElse(null);
    boolean none = paused.getAsBoolean();
    if (snapshot != builtFrom || current != builtFor || none != builtPaused) {
      builtPaused = none;
      builtFrom = snapshot;
      builtFor = current;
      map = build(snapshot, current);
    }
    return map;
  }

  private ZoneMap build(ConfigSnapshot snapshot, @Nullable SeasonState current) {
    if (current == null || !playing(current) || builtPaused) {
      return ZoneMap.EMPTY;
    }
    Optional<SeasonFile> file = snapshot.season(current.season());
    if (file.isEmpty() || file.get().zones().isEmpty()) {
      return ZoneMap.EMPTY;
    }
    List<ZoneMap.Live> live = new ArrayList<>();
    for (Zone zone : file.get().zones().values()) {
      boolean locked = locked(zone, current);
      live.add(new ZoneMap.Live(zone, locked ? zone.mode() : zone.afterUnlock(), locked));
    }
    return new ZoneMap(live, exempt);
  }

  /**
   * Whether a zone is locked: as unlocked or locked again on its own, if it was; else until
   * Homecoming. Conditions that come true are recorded as unlocking it on its own.
   */
  private static boolean locked(Zone zone, SeasonState state) {
    Boolean open = state.zones().unlocked().get(zone.id());
    if (open != null) {
      return !open;
    }
    return frontier(state);
  }

  /** Whether a season is being played: its zones are in force. */
  private static boolean playing(SeasonState state) {
    return state.phase() instanceof Phase.Active || state.phase() instanceof Phase.Countdown;
  }

  /** Whether the old world is still locked: before Homecoming. */
  private static boolean frontier(SeasonState state) {
    return switch (state.phase()) {
      case Phase.Active active -> active.stage() == Stage.FRONTIER;
      case Phase.Countdown countdown -> countdown.stageBefore() == Stage.FRONTIER;
      default -> false;
    };
  }

  /**
   * The season whose file zone commands edit: the season being played while its old world is
   * locked, so a zone drawn then locks at once; otherwise the next one, which is being prepared.
   */
  public OptionalInt editingSeason() {
    Optional<SeasonState> current = state();
    if (current.isEmpty()) {
      return OptionalInt.empty();
    }
    SeasonState s = current.get();
    return OptionalInt.of(playing(s) && frontier(s) ? s.season() : s.season() + 1);
  }

  /** Whether a season's zones are in force now. */
  public boolean live(int season) {
    return state().map(s -> s.season() == season && playing(s)).orElse(false);
  }

  /** What a zone of the live season stops now; off for any other. */
  public ZoneMode now(String id) {
    return map().find(id).map(ZoneMap.Live::now).orElse(ZoneMode.OFF);
  }

  /** A zone in force, with what it stops now. */
  public record InForce(Zone zone, ZoneMode now) {}

  /** Every zone in force now, by id, with what it stops: none before launch or between seasons. */
  public List<InForce> inForce() {
    return map().zones().stream()
        .map(live -> new InForce(live.zone(), live.now()))
        .sorted(java.util.Comparator.comparing(z -> z.zone().id()))
        .toList();
  }

  // The world's side

  @Override
  public boolean protects(Position block) {
    return map().at(block).filter(live -> live.now().protects()).isPresent();
  }

  @Override
  public boolean allows(List<Position> blocks) {
    String region = null;
    for (Position block : blocks) {
      String here =
          map().at(block).filter(live -> live.now().protects()).map(l -> l.zone().id()).orElse("");
      if (region != null && !region.equals(here)) {
        return false;
      }
      region = here;
    }
    return true;
  }

  @Override
  public boolean blocks(Position at) {
    return map().blocking(at).isPresent();
  }

  /**
   * Until when a position is locked to a player, as players read it ("Homecoming"), if a zone
   * blocks it now and they don't hold the bypass: where a Hall link may not go (questions 249).
   */
  public Optional<String> lockedFor(PlayerId player, Position at) {
    if (bypasses(player)) {
      return Optional.empty();
    }
    return map().blocking(at).map(live -> until(live.zone()));
  }

  // Players

  /** The zones' say on a player's intent, if a zone has one. */
  public Optional<Decision> decide(Intent intent) {
    ZoneMap zones = map();
    if (zones.zones().isEmpty()) {
      return Optional.empty();
    }
    PlayerId player = intent.player();
    return switch (intent) {
      case Intent.Move move -> moved(player, move.from(), move.to());
      case Intent.Teleport teleport -> teleported(teleport);
      case Intent.CreatePortal portal -> portal(player, portal.at());
      case Intent.PlaceBlock place ->
          change(player, place.block(), "place", place.blockType(), true);
      case Intent.BreakBlock broken ->
          change(player, broken.block(), "break", block(broken.block()), true);
      case Intent.ChangeBlock change ->
          change(player, change.block(), "change", change.how(), true);
      case Intent.Bucket bucket -> change(player, bucket.block(), "empty", bucket.bucket(), true);
      case Intent.UseBlock use -> change(player, use.block(), "use", block(use.block()), false);
      case Intent.OpenContainer open ->
          // Either half of a double chest inside a zone keeps both closed.
          open.blocks().stream()
              .map(at -> change(player, at, "open", block(at), false))
              .flatMap(Optional::stream)
              .findFirst();
      case Intent.JoinContainers join ->
          join.blocks().stream()
              .map(at -> change(player, at, "join", block(at), true))
              .flatMap(Optional::stream)
              .findFirst();
      case Intent.UseEntity use -> change(player, use.at(), "use", use.type(), false);
      case Intent.PlaceEntity place -> change(player, place.at(), "place", place.type(), true);
      case Intent.HurtEntity hurt ->
          change(player, hurt.at(), "hit", hurt.type(), FIXTURES.contains(path(hurt.type())));
      case Intent.PickupItem pickup -> pickup(player, pickup.item());
      default -> Optional.empty();
    };
  }

  private Optional<Decision> moved(PlayerId player, Position from, Position to) {
    Optional<ZoneMap.Live> into = map().at(to);
    Optional<ZoneMap.Live> was = map().at(from);
    boolean entering =
        into.isPresent() && !into.get().zone().id().equals(was.map(l -> l.zone().id()).orElse(""));
    if (!entering || bypasses(player)) {
      return Optional.empty();
    }
    ZoneMap.Live zone = into.get();
    if (zone.now() == ZoneMode.BLOCK) {
      platform.players().stopMoving(player);
      refusedEntry(player, zone.zone(), "walk in", to);
      keptOut(player, zone.zone());
      return Optional.of(new Decision.Deny(Optional.empty()));
    }
    if (zone.now() == ZoneMode.ANNOUNCE) {
      entered(player, zone.zone());
    }
    return Optional.empty();
  }

  private Optional<Decision> teleported(Intent.Teleport teleport) {
    PlayerId player = teleport.player();
    if (teleport.kind() == Intent.TeleportKind.SEASONS || bypasses(player)) {
      return Optional.empty();
    }
    Optional<ZoneMap.Live> into = map().blocking(teleport.to());
    if (into.isEmpty()) {
      return Optional.empty();
    }
    String how = "teleport in by " + teleport.kind().name().toLowerCase(Locale.ROOT);
    refusedEntry(player, into.get().zone(), how, teleport.to());
    keptOut(player, into.get().zone());
    return Optional.of(new Decision.Deny(Optional.empty()));
  }

  private Optional<Decision> portal(PlayerId player, Position at) {
    Optional<ZoneMap.Live> into = map().blocking(at);
    if (into.isEmpty() || bypasses(player)) {
      return Optional.empty();
    }
    Zone zone = into.get().zone();
    refusedEntry(player, zone, "make a portal", at);
    return Optional.of(
        Decision.deny(message("zone.portal", "name", zone.displayName(), "when", until(zone))));
  }

  /**
   * Picking up an item lying in a blocked zone, as from just outside its edge, is refused quietly:
   * the game asks every tick while the player stands there.
   */
  private Optional<Decision> pickup(PlayerId player, Position item) {
    Optional<ZoneMap.Live> into = map().blocking(item);
    if (into.isEmpty() || bypasses(player)) {
      return Optional.empty();
    }
    audit.record(name(player), BLOCKED, into.get().zone().id(), "pick up", where(item));
    return Optional.of(new Decision.Deny(Optional.empty()));
  }

  /** A route into a blocked zone refused, in the audit log; repeats are counted. */
  private void refusedEntry(PlayerId player, Zone zone, String how, Position at) {
    audit.record(name(player), BLOCKED, zone.id(), how, where(at));
  }

  /**
   * Anything done to a position inside a zone: refused in a blocked zone, from outside its edge or
   * in, and refused in a no-build zone if it builds.
   *
   * @param builds whether it places, breaks or changes something, rather than using it
   */
  private Optional<Decision> change(
      PlayerId player, Position at, String verb, String what, boolean builds) {
    Optional<ZoneMap.Live> found = map().at(at);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    ZoneMap.Live live = found.get();
    boolean refused = live.now() == ZoneMode.BLOCK || (live.now() == ZoneMode.NO_BUILD && builds);
    if (!refused) {
      return Optional.empty();
    }
    Zone zone = live.zone();
    if (bypasses(player)) {
      audit.record(name(player), BYPASSED, zone.id(), verb + " " + what, where(at));
      return Optional.empty();
    }
    audit.record(name(player), BLOCKED, zone.id(), verb + " " + what, where(at));
    Message why =
        live.now() == ZoneMode.BLOCK
            ? message("zone.edge", "name", zone.displayName(), "when", until(zone))
            : message("zone.no-build", "name", zone.displayName());
    return Optional.of(Decision.deny(why));
  }

  /** Tells a player a route into a zone is refused: a title and the action bar. */
  private void keptOut(PlayerId player, Zone zone) {
    Message bar =
        zone.message()
            .map(text -> new Message(text, Map.of()))
            .orElseGet(
                () -> message("zone.blocked", "name", zone.displayName(), "when", until(zone)));
    platform.players().alert(player, message("zone.blocked-title"), bar);
  }

  // The sweep

  /**
   * Every 50 ms, a tenth of the players: anyone inside a blocked zone is put back where they last
   * stood outside every blocked zone, or at the season spawn if there is no such place; anyone
   * outside is remembered there; and entering an announce zone is announced. Each player checked is
   * sent the frontier border they should see, and everyone is when the zones in force change.
   */
  @SuppressWarnings("ReferenceEquality")
  void sweep() {
    long slice = sweeps++ % SWEEP_SLICES;
    Set<PlayerId> online = new HashSet<>();
    int index = 0;
    ZoneMap zones = map();
    boolean changed = zones != swept;
    swept = zones;
    boolean border = config.get().config().zones().frontierBorder();
    for (PlayerRef ref : platform.players().online()) {
      PlayerId player = ref.id();
      online.add(player);
      boolean due = index++ % SWEEP_SLICES == slice;
      if (due || changed) {
        borders.update(
            player, platform.players().position(player), zones, border, bypasses(player));
      }
      if (!due || sending.contains(player) || held.test(player)) {
        continue;
      }
      Position at = platform.players().position(player);
      Optional<ZoneMap.Live> here = zones.at(at);
      if (here.isPresent() && here.get().now() == ZoneMode.BLOCK && !bypasses(player)) {
        refusedEntry(player, here.get().zone(), "found inside", at);
        sendOut(player, here.get().zone());
        continue;
      }
      // A bypass holder inside a blocked zone isn't somewhere to send them back to.
      if (zones.blocking(at).isEmpty()) {
        lastValid.put(player, at);
      }
      if (here.isPresent() && here.get().now() == ZoneMode.ANNOUNCE) {
        entered(player, here.get().zone());
      } else {
        announcedIn.remove(player);
      }
    }
    lastValid.forEach((player, at) -> {
      if (!online.contains(player)) {
        remember(player, at);
      }
    });
    lastValid.keySet().retainAll(online);
    announcedIn.keySet().retainAll(online);
    sending.retainAll(online);
    borders.retain(online);
  }

  /**
   * Keeps where a player last stood outside every blocked zone in their record, as they leave and
   * as Seasons stops, so it outlasts the session (questions 177).
   */
  private void remember(PlayerId player, Position at) {
    players
        .find(player)
        .filter(record -> !record.lastValid().equals(Optional.of(at)))
        .ifPresent(record -> players.put(record.withLastValid(Optional.of(at))));
  }

  /**
   * Puts a player inside a blocked zone back where they last stood outside this session, or at the
   * spawn. One who logs in inside has no such place yet and goes to the spawn, as the spec says,
   * whatever their record keeps from an earlier session (questions 177).
   */
  private void sendOut(PlayerId player, Zone zone) {
    ZoneMap zones = map();
    Optional<Position> back =
        Optional.ofNullable(lastValid.get(player)).filter(at -> zones.blocking(at).isEmpty());
    Optional<Position> destination = back.or(this::spawn);
    if (destination.isEmpty()) {
      return;
    }
    sending.add(player);
    var _ =
        platform
            .players()
            .teleportSafely(player, destination.get())
            .whenCompleteAsync(
                (moved, failure) -> {
                  sending.remove(player);
                  if (failure != null || !Boolean.TRUE.equals(moved)) {
                    return;
                  }
                  if (back.isPresent()) {
                    keptOut(player, zone);
                  } else {
                    lastValid.put(player, destination.get());
                    platform
                        .players()
                        .sendMessage(
                            player, message("zone.sent-to-spawn", "name", zone.displayName()));
                  }
                },
                platform.scheduler()::runGlobal);
  }

  /**
   * A player who has just arrived in another dimension, as through a portal, is checked at once
   * rather than at the next sweep: the game picks a portal's exit only after asking whether the
   * trip may go, and may pick an old portal inside a blocked zone. They go back where they last
   * stood outside, which is on the other side of the portal.
   */
  @Override
  public void respawned(PlayerId player) {
    resendBorder(player);
  }

  /**
   * The game has just sent the client its world's border, on a change of dimension or a respawn:
   * the frontier's is sent again at once if it applies, rather than left to a sweep, which sees no
   * change and would never send it.
   */
  private void resendBorder(PlayerId player) {
    borders.forget(player);
    borders.update(
        player,
        platform.players().position(player),
        map(),
        config.get().config().zones().frontierBorder(),
        bypasses(player));
  }

  private void arrived(PlayerId player) {
    if (sending.contains(player) || held.test(player) || bypasses(player)) {
      return;
    }
    Position at = platform.players().position(player);
    Optional<ZoneMap.Live> here = map().blocking(at);
    if (here.isPresent()) {
      refusedEntry(player, here.get().zone(), "arrive by portal", at);
      sendOut(player, here.get().zone());
    }
  }

  private Optional<Position> spawn() {
    return state().flatMap(s -> seasonSpawn.apply(s.season()));
  }

  private java.util.function.BiConsumer<PlayerId, Zone> onEntered = (player, zone) -> {};

  /** Told of every announced zone entry, for Seasons API's events. */
  public void onEntered(java.util.function.BiConsumer<PlayerId, Zone> listener) {
    this.onEntered = listener;
  }

  /** Entering an announce zone: broadcast once per player per zone per day. */
  private void entered(PlayerId player, Zone zone) {
    if (zone.region().equals(announcedIn.put(player, zone.region()))) {
      return;
    }
    LocalDate today = LocalDate.now(clock.withZone(ZoneId.systemDefault()));
    Map<String, LocalDate> seen = announced.computeIfAbsent(player, _ -> new HashMap<>());
    if (today.equals(seen.get(zone.region()))) {
      return;
    }
    seen.put(zone.region(), today);
    String who = name(player);
    String when = opens(zone);
    announcer.broadcast("zone.announce", "player", who, "name", zone.displayName(), "when", when);
    onEntered.accept(player, zone);
    if (config.get().config().zones().announceToDiscord()) {
      announcer.discord(
          "zone.announce-discord", "player", who, "name", zone.displayName(), "when", when);
    }
  }

  // Unlocking

  /**
   * Once a second: countdowns that have run out unlock their zone or Homecoming; zones whose
   * conditions came true unlock, and so does Homecoming; and every unlock coming soon shows as a
   * bar, its last seconds as titles.
   */
  void checkConditions() {
    Optional<SeasonState> current = state();
    if (current.isEmpty() || !playing(current.get())) {
      bars.show(List.of(), clock.instant());
      return;
    }
    SeasonState s = current.get();
    java.time.Instant now = clock.instant();
    for (Map.Entry<String, ZoneState.Countdown> countdown : s.zones().countdowns().entrySet()) {
      if (!now.isBefore(countdown.getValue().at())) {
        countedDown(countdown.getKey());
        bars.show(state().map(this::commandCountdowns).orElse(List.of()), now);
        return;
      }
    }
    if (!frontier(s)) {
      bars.show(commandCountdowns(s), now);
      return;
    }
    Optional<SeasonFile> file = config.get().season(s.season());
    if (file.isEmpty()) {
      bars.show(commandCountdowns(s), now);
      return;
    }
    UnlockCondition.Facts facts = facts(s);
    if (file.get().homecoming().met(facts)) {
      homecoming(AuditLog.SEASONS);
      bars.show(state().map(this::commandCountdowns).orElse(List.of()), now);
      return;
    }
    Map<String, Zone> all = file.get().zones();
    java.util.Set<String> opened = new java.util.HashSet<>();
    for (Zone zone : all.values()) {
      if (s.zones().unlocked().containsKey(zone.id())
          || !zone.lockedUntil().met(facts)
          || !opened.add(zone.region())) {
        continue;
      }
      // A group opens as one, with one message, when any of it does (M11 plan, Z1).
      for (Zone each : all.values()) {
        if (each.region().equals(zone.region()) && !s.zones().unlocked().containsKey(each.id())) {
          setUnlocked(each, true);
          log.record(AuditLog.SEASONS, "zone-unlock", each.id(), "ok", "its condition came true");
          LOG.info("Zone {} unlocked: its condition came true", each.id());
        }
      }
      announceOpened(zone);
    }
    bars.show(pending(s, file.get(), facts), now);
  }

  /** The countdowns admins started, as bars. */
  private List<CountdownBars.Pending> commandCountdowns(SeasonState s) {
    List<CountdownBars.Pending> pending = new ArrayList<>();
    s.zones()
        .countdowns()
        .forEach((target, countdown) ->
            pending.add(
                new CountdownBars.Pending(
                    target, countdown.from(), countdown.at(), barText(target))));
    return pending;
  }

  /**
   * Every unlock coming: the countdowns admins started, and Homecoming and locked zones whose
   * conditions come true by themselves within {@code zones.countdownBar}.
   */
  private List<CountdownBars.Pending> pending(
      SeasonState s, SeasonFile file, UnlockCondition.Facts facts) {
    List<CountdownBars.Pending> pending = commandCountdowns(s);
    Duration window = config.get().config().zones().countdownBar();
    if (window.isZero()) {
      return pending;
    }
    Set<String> shown = new HashSet<>(s.zones().countdowns().keySet());
    java.util.function.BiConsumer<String, UnlockCondition> due =
        (target, condition) -> {
          if (shown.contains(target)) {
            return;
          }
          Optional<UnlockCondition.Due> when = condition.due(facts);
          if (when.isEmpty() || when.get().at().isAfter(facts.now().plus(window))) {
            return;
          }
          java.time.Instant windowStart = when.get().at().minus(window);
          java.time.Instant from =
              when.get().from().filter(f -> f.isAfter(windowStart)).orElse(windowStart);
          shown.add(target);
          pending.add(new CountdownBars.Pending(target, from, when.get().at(), barText(target)));
        };
    due.accept(Zone.HOMECOMING, file.homecoming());
    for (Zone zone : file.zones().values()) {
      if (!s.zones().unlocked().containsKey(zone.id())) {
        due.accept(zone.region(), zone.lockedUntil());
      }
    }
    return pending;
  }

  private CountdownBars.BarText barText(String target) {
    if (target.equals(Zone.HOMECOMING)) {
      return new CountdownBars.BarText() {
        @Override
        public Message with(String left) {
          return message("homecoming.bar", "time", left);
        }

        @Override
        public Message subtitle() {
          return message("homecoming.coming");
        }
      };
    }
    String name = displayName(target);
    return new CountdownBars.BarText() {
      @Override
      public Message with(String left) {
        return message("zone.countdown.bar", "name", name, "time", left);
      }

      @Override
      public Message subtitle() {
        return message("zone.countdown.subtitle", "name", name);
      }
    };
  }

  /** How players read a zone or group: its id with spaces. */
  private String displayName(String target) {
    return map().zones().stream()
        .map(ZoneMap.Live::zone)
        .filter(z -> z.region().equals(target) || z.id().equals(target))
        .findFirst()
        .map(Zone::displayName)
        .orElse(target.replace('-', ' '));
  }

  /** A countdown ran out: its zone, group or Homecoming unlocks. */
  private void countedDown(String target) {
    SeasonService service = Objects.requireNonNull(seasons, "not bound");
    service.updateZones(z -> z.withoutCountdown(target));
    if (target.equals(Zone.HOMECOMING)) {
      homecoming(AuditLog.SEASONS);
      return;
    }
    if (set(target, true, AuditLog.SEASONS) == Switch.DONE) {
      String name = displayName(target);
      service.afterSave(() -> {
        Message title = message("zone.countdown.go-title", "name", name);
        Message subtitle = message("zone.countdown.go-subtitle", "name", name);
        for (PlayerRef player : platform.players().online()) {
          platform.players().celebrate(player.id(), title, subtitle);
        }
      });
    }
  }

  /** What {@code /season unlock <target> --countdown} found. */
  public enum CountdownStart {
    STARTED,
    RUNNING,
    ALREADY,
    UNKNOWN,
    NOT_LIVE,
    REFUSED
  }

  /**
   * Starts a countdown to unlocking a zone, a group, or Homecoming: everyone sees a bar, the last
   * seconds as titles, and it unlocks when it runs out, after a restart too.
   */
  public CountdownStart startCountdown(String target, Duration length, String actor) {
    SeasonService service = Objects.requireNonNull(seasons, "not bound");
    Optional<SeasonState> current = state();
    if (current.isEmpty() || !playing(current.get())) {
      return CountdownStart.REFUSED;
    }
    SeasonState s = current.get();
    if (s.zones().countdowns().containsKey(target)) {
      return CountdownStart.RUNNING;
    }
    String name;
    if (target.equals(Zone.HOMECOMING)) {
      if (!frontier(s)) {
        return CountdownStart.REFUSED;
      }
      name = null;
    } else {
      List<ZoneMap.Live> live =
          map().zones().stream()
              .filter(
                  z -> z.zone().id().equals(target) || z.zone().group().equals(Optional.of(target)))
              .toList();
      if (live.isEmpty()) {
        return editingZone(target).isPresent() ? CountdownStart.NOT_LIVE : CountdownStart.UNKNOWN;
      }
      if (live.stream().noneMatch(ZoneMap.Live::locked)) {
        return CountdownStart.ALREADY;
      }
      name = live.getFirst().zone().displayName();
    }
    java.time.Instant now = clock.instant();
    service.updateZones(
        z -> z.withCountdown(target, new ZoneState.Countdown(now, now.plus(length))));
    log.record(actor, "unlock-countdown", target, "ok", Durations.format(length));
    LOG.info("Countdown to unlocking {} started by {}: {}", target, actor, length);
    String when = HumanTime.duration(config.get().messages(), length);
    if (name == null) {
      announcer.broadcast("homecoming.countdown", "when", when);
      announcer.discord("homecoming.countdown-discord", "when", when);
      beforeHomecoming.run();
    } else {
      announcer.broadcast("zone.countdown.started", "name", name, "when", when);
      announcer.discord("zone.countdown.started-discord", "name", name, "when", when);
    }
    return CountdownStart.STARTED;
  }

  /** Stops a countdown an admin started; false if none was running. */
  public boolean cancelCountdown(String target, String actor) {
    SeasonService service = Objects.requireNonNull(seasons, "not bound");
    if (state().map(s -> !s.zones().countdowns().containsKey(target)).orElse(true)) {
      return false;
    }
    service.updateZones(z -> z.withoutCountdown(target));
    log.record(actor, "unlock-countdown", target, "stopped", "");
    LOG.info("Countdown to unlocking {} stopped by {}", target, actor);
    if (target.equals(Zone.HOMECOMING)) {
      announcer.broadcast("homecoming.countdown-stopped");
    } else {
      announcer.broadcast("zone.countdown.stopped", "name", displayName(target));
    }
    return true;
  }

  /** How long is left of each countdown an admin started, by target, for status. */
  public Map<String, Duration> countdowns() {
    java.time.Instant now = clock.instant();
    Map<String, Duration> left = new java.util.TreeMap<>();
    state()
        .ifPresent(s ->
            s.zones()
                .countdowns()
                .forEach((target, c) -> left.put(target, Duration.between(now, c.at()))));
    return left;
  }

  private UnlockCondition.Facts facts(SeasonState s) {
    return new UnlockCondition.Facts(
        clock.instant(),
        s.launchedAt(),
        s.homecomingAt().isPresent(),
        s.zones().dragonKilled(),
        s.zones().dragonKilledAt(),
        s.zones().reachedEnd().size());
  }

  /**
   * Homecoming, for everyone at once: every zone switches to its after-unlock mode in this tick, as
   * the state that decides them changes; once that state is on disk, a title and a sound for
   * everyone online, a broadcast, a Discord post and fireworks at the spawn.
   */
  public Transition homecoming(String actor) {
    SeasonService service = Objects.requireNonNull(seasons, "not bound");
    Transition transition = service.homecoming();
    if (transition instanceof Transition.Changed) {
      LOG.info(
          "Homecoming, {}: every zone is now in its after-unlock mode",
          actor.equals(AuditLog.SEASONS) ? "as its condition came true" : "by " + actor);
      log.record(
          actor,
          "homecoming",
          "season " + state().map(SeasonState::season).orElse(0),
          "ok",
          "every zone to its after-unlock mode");
      service.afterSave(() -> {
        celebrate();
        onHomecoming.run();
      });
    }
    return transition;
  }

  private Runnable onHomecoming = () -> {};

  /** Told once Homecoming is on disk, after the celebration: the decorating window may open. */
  public void onHomecoming(Runnable listener) {
    this.onHomecoming = listener;
  }

  // What's coming (1.8.0)

  /** Everything coming this season, soonest first: none between seasons. */
  public List<Upcoming.Moment> upcoming() {
    Optional<SeasonState> current = state();
    if (current.isEmpty()) {
      return List.of();
    }
    SeasonState s = current.get();
    return Upcoming.soonestFirst(
        Upcoming.of(
            s, config.get().season(s.season()), config.get().config(), map().zones(), facts(s)));
  }

  /**
   * What's coming, as lines a player reads: the season's end, Homecoming and the decorating window,
   * and with {@code zones} every locked zone too.
   */
  public List<Message> nextLines(boolean zones) {
    List<Message> lines = new ArrayList<>();
    for (Upcoming.Moment moment : upcoming()) {
      if (moment.kind() == Upcoming.Kind.ZONE && !zones) {
        continue;
      }
      lines.add(say(moment));
    }
    return lines;
  }

  /** One moment, as a player reads it. */
  public Message say(Upcoming.Moment moment) {
    Messages messages = config.get().messages();
    String key =
        "coming."
            + moment.kind().name().toLowerCase(Locale.ROOT)
            + "."
            + moment.when().name().toLowerCase(Locale.ROOT).replace('_', '-');
    String time =
        moment.at().map(at -> HumanTime.time(at.atZone(ZoneId.systemDefault()))).orElse("");
    String left =
        moment.at().map(at -> HumanTime.clock(Duration.between(clock.instant(), at))).orElse("");
    String after =
        moment.after().map(d -> d.isZero() ? "" : HumanTime.duration(messages, d)).orElse("");
    if (moment.when() == Upcoming.When.DRAGON && after.isEmpty()) {
      key = key + "-now";
    }
    return messages.get(
        key,
        "name",
        moment.name(),
        "time",
        time,
        "left",
        left,
        "after",
        after,
        "players",
        Integer.toString(moment.players()));
  }

  private void celebrate() {
    Message title = message("homecoming.title");
    Message subtitle = message("homecoming.subtitle");
    for (PlayerRef player : platform.players().online()) {
      platform.players().celebrate(player.id(), title, subtitle);
    }
    spawn().ifPresent(at -> platform.players().fireworks(at));
    announcer.broadcast("homecoming.broadcast");
    announcer.discord("homecoming.discord");
  }

  /** What {@code /season unlock <zone>} and {@code /season lock <zone>} found. */
  public enum Switch {
    DONE,
    ALREADY,
    UNKNOWN,
    NOT_LIVE
  }

  /** Unlocks or locks one zone of the live season on its own, whatever its condition says. */
  public Switch set(String id, boolean open, String actor) {
    List<ZoneMap.Live> grouped =
        map().zones().stream().filter(z -> z.zone().group().equals(Optional.of(id))).toList();
    if (!grouped.isEmpty()) {
      return setGroup(id, grouped, open, actor);
    }
    Optional<ZoneMap.Live> live = map().find(id);
    if (live.isEmpty()) {
      return editingZone(id).isPresent() ? Switch.NOT_LIVE : Switch.UNKNOWN;
    }
    if (live.get().locked() != open) {
      return Switch.ALREADY;
    }
    dropCountdown(id);
    setUnlocked(live.get().zone(), open);
    log.record(actor, open ? "zone-unlock" : "zone-lock", id, "ok", "by command");
    LOG.info("Zone {} {} by {}", id, open ? "unlocked" : "locked again", actor);
    if (open) {
      announceOpened(live.get().zone());
    }
    return Switch.DONE;
  }

  /** Every zone of a group, as one: one message, however many change (M11 plan, Z1). */
  private Switch setGroup(String group, List<ZoneMap.Live> zones, boolean open, String actor) {
    List<ZoneMap.Live> changing = zones.stream().filter(z -> z.locked() == open).toList();
    if (changing.isEmpty()) {
      return Switch.ALREADY;
    }
    dropCountdown(group);
    for (ZoneMap.Live zone : changing) {
      setUnlocked(zone.zone(), open);
      log.record(
          actor, open ? "zone-unlock" : "zone-lock", zone.zone().id(), "ok", "group " + group);
    }
    LOG.info("Zones of group {} {} by {}", group, open ? "unlocked" : "locked again", actor);
    if (open) {
      announceOpened(changing.getFirst().zone());
    }
    return Switch.DONE;
  }

  /** What a zone, or the first of a group, stops now. */
  public ZoneMode nowIn(String id) {
    return map().zones().stream()
        .filter(z -> z.zone().group().equals(Optional.of(id)))
        .findFirst()
        .map(ZoneMap.Live::now)
        .orElseGet(() -> now(id));
  }

  /** A zone in the file zone commands edit, if it has one by that id. */
  public Optional<Zone> editingZone(String id) {
    OptionalInt season = editingSeason();
    if (season.isEmpty()) {
      return Optional.empty();
    }
    return config
        .get()
        .season(season.getAsInt())
        .flatMap(file -> Optional.ofNullable(file.zones().get(id)));
  }

  /** A countdown made moot: its target unlocked, or locked again, by other means. */
  private void dropCountdown(String target) {
    if (state().map(s -> s.zones().countdowns().containsKey(target)).orElse(false)) {
      Objects.requireNonNull(seasons, "not bound").updateZones(z -> z.withoutCountdown(target));
    }
  }

  private void setUnlocked(Zone zone, boolean open) {
    Objects.requireNonNull(seasons, "not bound").updateZones(z -> z.with(zone.id(), open));
  }

  private void announceOpened(Zone zone) {
    announcer.broadcast("zone.opened", "name", zone.displayName());
    announcer.discord("zone.opened-discord", "name", zone.displayName());
  }

  // Milestones

  @Override
  public void advancementDone(PlayerId player, String advancement, String title) {}

  @Override
  public void enteredDimension(PlayerId player, String dimension) {
    resendBorder(player);
    arrived(player);
    if (!dimension.equals(THE_END) || seasons == null) {
      return;
    }
    Optional<SeasonState> current = state();
    if (current.isPresent()
        && playing(current.get())
        && !current.get().zones().reachedEnd().contains(player)) {
      seasons.updateZones(z -> z.withReachedEnd(player));
    }
  }

  @Override
  public void dragonKilled() {
    Optional<SeasonState> current = state();
    if (seasons != null
        && current.isPresent()
        && playing(current.get())
        && !current.get().zones().dragonKilled()) {
      java.time.Instant at = clock.instant();
      seasons.updateZones(z -> z.withDragonKilled(at));
      homecomingAfterDragon();
    }
  }

  /**
   * The dragon has just died: if Homecoming now waits a while for it, everyone hears how long, and
   * admins how to have it at once.
   */
  private void homecomingAfterDragon() {
    Optional<SeasonState> current = state();
    if (current.isEmpty() || !frontier(current.get())) {
      return;
    }
    Optional<SeasonFile> file = config.get().season(current.get().season());
    if (file.isEmpty()) {
      return;
    }
    UnlockCondition.Facts facts = facts(current.get());
    Optional<UnlockCondition.Due> due = file.get().homecoming().due(facts);
    if (due.isEmpty()) {
      return;
    }
    // Whole seconds, rounded up: the kill was recorded a moment ago.
    long millis = Duration.between(facts.now(), due.get().at()).toMillis();
    String when =
        HumanTime.duration(config.get().messages(), Duration.ofSeconds((millis + 999) / 1000));
    announcer.broadcast("homecoming.countdown", "when", when);
    announcer.discord("homecoming.countdown-discord", "when", when);
    announcer.admins(SeasonService.ADMIN_PERMISSION, "homecoming.skip-hint", "when", when);
    beforeHomecoming.run();
  }

  /** Tells admins what will go wrong at Homecoming, as a countdown to it starts (1.8.2). */
  private Runnable beforeHomecoming = () -> {};

  public void bindBeforeHomecoming(Runnable next) {
    this.beforeHomecoming = next;
  }

  // Text

  /** Until when a zone is locked, as players read it: "Homecoming", or a date. */
  public String until(Zone zone) {
    return when(zone, "zone.until.");
  }

  /** When a zone opens, as players read it: "at Homecoming", or "on" a date. */
  public String opens(Zone zone) {
    return when(zone, "zone.opens.");
  }

  /** When a condition opens something, as admins and players read it: "at Homecoming". */
  public String describe(UnlockCondition condition) {
    return when(condition, "zone.opens.");
  }

  private String when(Zone zone, String prefix) {
    return when(zone.lockedUntil(), prefix);
  }

  private String when(UnlockCondition condition, String prefix) {
    Messages messages = config.get().messages();
    Optional<UnlockCondition.Facts> facts = state().map(this::facts);
    Optional<ZonedDateTime> date =
        switch (condition) {
          case UnlockCondition.After after ->
              state()
                  .flatMap(SeasonState::launchedAt)
                  .map(at -> at.plus(after.after()).atZone(ZoneId.systemDefault()));
          case UnlockCondition.DragonKilled dragon ->
              facts.flatMap(dragon::due).map(due -> due.at().atZone(ZoneId.systemDefault()));
          default -> condition.firstDate();
        };
    return switch (condition) {
      case UnlockCondition.Homecoming h -> messages.text(prefix + "homecoming");
      case UnlockCondition.Manual m -> messages.text(prefix + "manual");
      case UnlockCondition.DragonKilled dragon when date.isEmpty() ->
          dragon.after().isZero()
              ? messages.text(prefix + "dragon")
              : messages.text(
                  prefix + "dragon-after", "after", HumanTime.duration(messages, dragon.after()));
      default ->
          date.map(d -> messages.text(prefix + "date", "time", HumanTime.time(d)))
              .orElseGet(() -> messages.text(prefix + "later"));
    };
  }

  // Helpers

  private boolean bypasses(PlayerId player) {
    return platform.permissions().has(player, BYPASS);
  }

  private String block(Position at) {
    return platform.world().block(at).type();
  }

  private String name(PlayerId player) {
    return platform.players().knownName(player).orElse(player.toString());
  }

  private static String where(Position at) {
    return at.blockX() + ", " + at.blockY() + ", " + at.blockZ();
  }

  /** A namespaced id without its namespace: {@code minecraft:painting} is {@code painting}. */
  private static String path(String id) {
    int colon = id.indexOf(':');
    return colon < 0 ? id : id.substring(colon + 1);
  }

  private Message message(String key, String... placeholders) {
    return config.get().messages().get(key, placeholders);
  }
}
