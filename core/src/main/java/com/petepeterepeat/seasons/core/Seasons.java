// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import com.petepeterepeat.seasons.api.ArchiveView;
import com.petepeterepeat.seasons.api.GalleryView;
import com.petepeterepeat.seasons.api.Leaderboards;
import com.petepeterepeat.seasons.api.OnlinePlayer;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.SeasonsApi;
import com.petepeterepeat.seasons.api.WaypointView;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import com.petepeterepeat.seasons.core.announce.AdminAlerts;
import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.Archiver;
import com.petepeterepeat.seasons.core.archive.Unarchiver;
import com.petepeterepeat.seasons.core.archive.VaultFiles;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandHelp;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigCommands;
import com.petepeterepeat.seasons.core.config.ConfigEdits;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.config.ConfigProblem;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.ConfigUpgrade;
import com.petepeterepeat.seasons.core.curate.CurateFiles;
import com.petepeterepeat.seasons.core.curate.Curation;
import com.petepeterepeat.seasons.core.dragon.Dragon;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.guard.ArchiveHold;
import com.petepeterepeat.seasons.core.guard.Immunity;
import com.petepeterepeat.seasons.core.guard.IntentRouter;
import com.petepeterepeat.seasons.core.guard.Tripwire;
import com.petepeterepeat.seasons.core.hall.AnchorDrag;
import com.petepeterepeat.seasons.core.hall.BoxEdits;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.CellCards;
import com.petepeterepeat.seasons.core.hall.CellEdits;
import com.petepeterepeat.seasons.core.hall.CellFixes;
import com.petepeterepeat.seasons.core.hall.CellKit;
import com.petepeterepeat.seasons.core.hall.CellLayoutCommands;
import com.petepeterepeat.seasons.core.hall.CellLayouts;
import com.petepeterepeat.seasons.core.hall.CellMoveCommands;
import com.petepeterepeat.seasons.core.hall.CellMoves;
import com.petepeterepeat.seasons.core.hall.CellRows;
import com.petepeterepeat.seasons.core.hall.CellShrink;
import com.petepeterepeat.seasons.core.hall.Dealer;
import com.petepeterepeat.seasons.core.hall.Exchange;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.GalleryOrder;
import com.petepeterepeat.seasons.core.hall.Gates;
import com.petepeterepeat.seasons.core.hall.Hall;
import com.petepeterepeat.seasons.core.hall.HallAudit;
import com.petepeterepeat.seasons.core.hall.HallCheck;
import com.petepeterepeat.seasons.core.hall.HallCommands;
import com.petepeterepeat.seasons.core.hall.HallDisplays;
import com.petepeterepeat.seasons.core.hall.HallImporter;
import com.petepeterepeat.seasons.core.hall.HallLists;
import com.petepeterepeat.seasons.core.hall.HallOutlines;
import com.petepeterepeat.seasons.core.hall.HallRenderer;
import com.petepeterepeat.seasons.core.hall.HallRules;
import com.petepeterepeat.seasons.core.hall.HallService;
import com.petepeterepeat.seasons.core.hall.HallVisits;
import com.petepeterepeat.seasons.core.hall.HallWhy;
import com.petepeterepeat.seasons.core.hall.Interactions;
import com.petepeterepeat.seasons.core.hall.LinkCommands;
import com.petepeterepeat.seasons.core.hall.LinkEditor;
import com.petepeterepeat.seasons.core.hall.LinkService;
import com.petepeterepeat.seasons.core.hall.LinkWorld;
import com.petepeterepeat.seasons.core.hall.LiveHall;
import com.petepeterepeat.seasons.core.hall.Museum;
import com.petepeterepeat.seasons.core.hall.MuseumCommands;
import com.petepeterepeat.seasons.core.hall.MuseumFiles;
import com.petepeterepeat.seasons.core.hall.PlaqueScale;
import com.petepeterepeat.seasons.core.hall.Reconciler;
import com.petepeterepeat.seasons.core.hall.SeasonCard;
import com.petepeterepeat.seasons.core.hall.Stamper;
import com.petepeterepeat.seasons.core.hall.TemplateLibrary;
import com.petepeterepeat.seasons.core.hall.Wand;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.map.MapService;
import com.petepeterepeat.seasons.core.map.MarkerCommands;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.pet.Pets;
import com.petepeterepeat.seasons.core.player.FurthestTracker;
import com.petepeterepeat.seasons.core.player.LoginService;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.player.RosterCommands;
import com.petepeterepeat.seasons.core.player.SeasonEntry;
import com.petepeterepeat.seasons.core.port.Milestones;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.port.Sessions;
import com.petepeterepeat.seasons.core.scenario.CrashPoints;
import com.petepeterepeat.seasons.core.scenario.ScenarioHooks;
import com.petepeterepeat.seasons.core.season.Awards;
import com.petepeterepeat.seasons.core.season.FirstsTracker;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.LaunchSequence;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.RolloverArchiver;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.SeasonStore;
import com.petepeterepeat.seasons.core.setup.Presets;
import com.petepeterepeat.seasons.core.setup.Setup;
import com.petepeterepeat.seasons.core.setup.SetupChecks;
import com.petepeterepeat.seasons.core.setup.SetupCommands;
import com.petepeterepeat.seasons.core.setup.SetupWizard;
import com.petepeterepeat.seasons.core.snapshot.ApiEvents;
import com.petepeterepeat.seasons.core.snapshot.ApiService;
import com.petepeterepeat.seasons.core.snapshot.Measures;
import com.petepeterepeat.seasons.core.store.Journal;
import com.petepeterepeat.seasons.core.store.JournalRecovery;
import com.petepeterepeat.seasons.core.store.Operation;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.vault.Vault;
import com.petepeterepeat.seasons.core.zone.ZoneCommands;
import com.petepeterepeat.seasons.core.zone.ZoneDrafts;
import com.petepeterepeat.seasons.core.zone.Zones;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** The Seasons core. An adapter builds its {@link Platform} and starts one of these. */
public final class Seasons implements SeasonsApi {
  /** Permission for season admin commands such as {@code /season status}. */
  public static final String PERMISSION_ADMIN_SEASON = "seasons.admin.season";

  /** Permission for {@code /season reload} and the other config commands. */
  public static final String PERMISSION_ADMIN_CONFIG = "seasons.admin.config";

  /** Permission for {@code /season info}. */
  public static final String PERMISSION_INFO = "seasons.info";

  private static final Logger LOG = SeasonsLog.get();

  private final Platform platform;
  private final String version;
  private final Clock clock;
  private final Webhooks webhooks;
  private final MapPublisher maps;
  private final Map<String, String> environment;
  private final SerialWriter writer;
  private final Optional<ScenarioHooks> hooks;
  private final ConfigHolder config = new ConfigHolder(ConfigLoader.defaults());

  private @Nullable SeasonService service;
  private @Nullable SeasonCommands commands;
  private @Nullable CommandHelp commandHelp;
  private @Nullable PlayerStore store;
  private @Nullable Tripwire tripwire;
  private @Nullable LoginService loginService;
  private @Nullable FirstsTracker firsts;
  private @Nullable Pets pets;
  private @Nullable Dragon dragon;
  private @Nullable AdminAlerts alerts;
  private @Nullable Curation curation;
  private @Nullable Wand wand;
  private @Nullable HallOutlines outlines;
  private @Nullable PlaqueScale plaqueScale;
  private @Nullable ResetCommand reset;
  private boolean stopped;

  /** How long after an admin joins they hear about galleries left out at startup. */
  private static final java.time.Duration LEFT_OUT_NOTICE_DELAY = java.time.Duration.ofSeconds(3);

  /** A join this soon after a player first played the season is their first (1.8.4). */
  private static final java.time.Duration FIRST_JOIN = java.time.Duration.ofMinutes(2);

  private @Nullable ScheduledTask flusher;

  /** What else happens at launch, once the new season is recorded (M13). */
  private final List<Runnable> afterLaunch = new java.util.concurrent.CopyOnWriteArrayList<>();

  private @Nullable HallService hallService;
  private @Nullable LinkService linkService;
  private @Nullable LinkWorld linkWorld;
  private @Nullable HallVisits visits;
  private @Nullable Reconciler reconciler;
  private Optional<GalleryOrder> galleryOrder = Optional.empty();
  private @Nullable HallRenderer hallRenderer;
  private @Nullable Gates gates;
  private @Nullable HallRules rules;
  private @Nullable Exchange exchange;
  private @Nullable CellKit kit;
  private @Nullable Setup setup;
  private java.util.function.Supplier<List<SetupChecks.Line>> setupChecks = List::of;
  private java.util.function.Consumer<PlayerId> setupLeft = player -> {};
  private @Nullable ZoneDrafts zoneDrafts;
  private @Nullable Vault vaultService;
  private @Nullable Zones zones;
  private @Nullable MapService map;
  private @Nullable ApiService api;
  private @Nullable LiveHall live;
  private @Nullable HallDisplays hallDisplays;
  private com.petepeterepeat.seasons.core.reach.@Nullable Reach reach;
  private @Nullable Measures measures;
  private com.petepeterepeat.seasons.core.history.@Nullable HistoryService history;
  private final com.petepeterepeat.seasons.core.picker.SeedSecret seed =
      new com.petepeterepeat.seasons.core.picker.SeedSecret();
  private com.petepeterepeat.seasons.core.picker.@Nullable PickerService picker;
  private com.petepeterepeat.seasons.core.picker.@Nullable PickerCommands pickerCommands;
  private com.petepeterepeat.seasons.core.picker.@Nullable Votes votes;
  private com.petepeterepeat.seasons.core.picker.@Nullable Pruner pruner;
  private com.petepeterepeat.seasons.core.announce.@Nullable Announcements announcements;
  private final java.util.concurrent.ExecutorService apiWorker =
      java.util.concurrent.Executors.newThreadPerTaskExecutor(
          Thread.ofVirtual().name("seasons-api-", 0).factory());
  private final java.util.concurrent.ExecutorService apiEvents =
      java.util.concurrent.Executors.newSingleThreadExecutor(
          Thread.ofVirtual().name("seasons-api-events").factory());
  private @Nullable RolloverArchiver archiverForTests;
  private LongSupplier nanoTime = System::nanoTime;

  /**
   * @param maps publishes the map to a web map such as BlueMap, or {@link MapPublisher#NONE};
   *     Seasons closes it at {@link #stop}
   * @param environment environment variables, for the webhook overrides
   * @param writer the file writer thread; Seasons closes it at {@link #stop}
   * @param hooks the scenario hooks, only on a scenario server (docs/adr/0003)
   */
  public Seasons(
      Platform platform,
      String version,
      Clock clock,
      Webhooks webhooks,
      MapPublisher maps,
      Map<String, String> environment,
      SerialWriter writer,
      Optional<ScenarioHooks> hooks) {
    this.platform = platform;
    this.version = version;
    this.clock = clock;
    this.webhooks = scrubbing(webhooks, seed);
    this.maps = maps;
    this.environment = Map.copyOf(environment);
    this.writer = writer;
    this.hooks = hooks;
  }

  /** Whether a fresh install starts in Setup, with the Friendly preset (M11 plan, S1 and S6). */
  private boolean offersSetup;

  /** The blocks Seasons changes while it is set up, for tests. */
  com.petepeterepeat.seasons.core.setup.BlockLog blockLog() {
    return java.util.Objects.requireNonNull(setup, "not started").blocks();
  }

  /** Lets a fresh install start in Setup, before {@link #start}. Not on a scenario server. */
  public void offerSetup() {
    offersSetup = true;
  }

  /** Advisories for other plugins installed beside Seasons (M15), for /season setup check. */
  private List<String> otherPlugins = List.of();

  /** Other plugins installed that need a setting beside Seasons, as advisory ids; before start. */
  public void otherPlugins(List<String> advisories) {
    otherPlugins = List.copyOf(advisories);
  }

  /** What placeholders and permission contexts read (M15); empty until started. */
  public Optional<com.petepeterepeat.seasons.core.reach.Reach> reach() {
    return Optional.ofNullable(reach);
  }

  /** Everyone's numbers by a measure (M14), once started. */
  public Optional<Measures> measures() {
    return Optional.ofNullable(measures);
  }

  /**
   * Loads config, state and player records, replays the journal, registers commands and listeners,
   * and starts the season lifecycle. Runs on the server thread while the plugin enables.
   */
  public void start() {
    long began = nanoTime.getAsLong();
    Path world = platform.storage().worldDataDirectory();
    Executor serverThread = platform.scheduler()::runGlobal;
    // A reset a crash cut short is finished first, so a half-deleted folder never loads as real
    // data (questions 283); its leftover displays go once the server is running.
    try {
      List<com.petepeterepeat.seasons.core.hall.Bounds> leftover =
          ResetCommand.finishInterrupted(world, platform.storage().configDirectory());
      if (!leftover.isEmpty()) {
        serverThread.execute(() -> {
          var _ = ResetCommand.removeDisplays(platform, leftover);
        });
      }
    } catch (IOException | RuntimeException e) {
      LOG.error("Can't finish the interrupted /season reset; remove what is left by hand", e);
    }
    ConfigLoader loader =
        new ConfigLoader(
            platform.storage().configDirectory(),
            world,
            environment,
            platform.world()::dimensionExists,
            platform.world()::isItem,
            platform.world()::isGateBlock);
    List<ConfigProblem> startupProblems = loadConfig(loader);
    // The seed is a secret (M13): what Seasons sends anywhere is checked for it.
    seed.set(config.get().secrets().seed());
    try {
      seed.detected(platform.world().seed());
    } catch (RuntimeException e) {
      LOG.debug("The world's seed can't be read here", e);
    }
    config.onSet(next -> seed.set(next.secrets().seed()));

    Journal journal = null;
    Optional<String> journalError = Optional.empty();
    try {
      journal = Journal.open(world.resolve("data/journal.log"), writer, clock);
    } catch (IOException | RuntimeException e) {
      journalError = Optional.of(String.valueOf(e.getMessage()));
      LOG.error("Can't open the journal; nobody can be archived until it is fixed", e);
    }

    PlayerStore players = new PlayerStore(world.resolve("data/players"), writer);
    store = players;
    try {
      var _ = players.loadAll().join();
    } catch (RuntimeException e) {
      LOG.error("Can't read the player records", e);
    }
    Roster roster = new Roster(world.resolve("data/roster.json"), writer);
    roster.load();
    ArchiveFiles archives = new ArchiveFiles(world.resolve("data/archives"));
    VaultFiles vaults = new VaultFiles(world.resolve("data/vaults"));
    AuditLog audit = new AuditLog(world.resolve("audit"), writer, clock);
    ArchiveHold hold = new ArchiveHold();
    Immunity immunity = new Immunity(clock);
    Announcer announcer =
        new Announcer(platform.players(), platform.permissions(), webhooks, config);
    AdminAlerts adminAlerts = new AdminAlerts(platform.scheduler(), webhooks, config);
    alerts = adminAlerts;
    CrashPoints crash = hooks.<CrashPoints>map(h -> h).orElse(CrashPoints.NONE);
    Pets pets = new Pets(platform, config, players, audit, Optional.ofNullable(journal));
    this.pets = pets;
    SeasonEntry entry =
        new SeasonEntry(
            platform,
            config,
            players,
            immunity,
            clock,
            player -> {
              var _ = pets.travel(player);
            });
    HallService halls =
        new HallService(
            platform,
            config,
            loader::galleryFile,
            world.resolve("backups"),
            writer,
            clock,
            players,
            archives,
            announcer,
            audit,
            RandomGenerator.getDefault());
    hallService = halls;
    halls.bindRoster(roster);
    halls.hallFile(loader.hallFile());
    HallAudit hallAudit = new HallAudit(audit, clock);
    HallVisits visiting =
        new HallVisits(platform, config, halls, hallAudit, players, immunity, clock, entry::spawn);
    visits = visiting;
    LinkService linking = new LinkService(platform, config, halls, players, entry::spawn, clock);
    linkService = linking;
    visiting.bindLinks(linking);
    LinkWorld linkWorld = new LinkWorld(platform, config, halls, visiting);
    this.linkWorld = linkWorld;
    HallRenderer renderer = new HallRenderer(platform, config, writer, archives, halls);
    halls.bindRedraw((player, season) -> {
      var _ = renderer.render(player, season);
    });
    hallRenderer = renderer;
    Hall hall = halls.hall(renderer);
    MuseumFiles museumFiles =
        new MuseumFiles(world.resolve("museum.yml"), world.resolve("data/museum"));
    Museum museum =
        new Museum(
            platform,
            config,
            halls,
            museumFiles,
            writer,
            Optional.ofNullable(journal),
            hold,
            audit,
            crash,
            clock);
    Reconciler reconciling =
        new Reconciler(platform, halls, renderer, writer, audit, museum, nanoTime, adminAlerts);
    reconciler = reconciling;
    Interactions policy = new Interactions(config, halls);
    Exchange trading =
        new Exchange(
            platform,
            config,
            halls,
            this::state,
            hold::isHeld,
            (player, item, why, ref) -> {
              Vault to = vaultService;
              return to == null
                  ? java.util.concurrent.CompletableFuture.failedFuture(
                      new IllegalStateException("there is no vault without the journal"))
                  : to.returnItem(player, item, why, Optional.of(ref));
            },
            audit,
            adminAlerts);
    exchange = trading;
    HallRules hallRules =
        new HallRules(platform, config, halls, hallAudit, reconciling, policy, trading);
    rules = hallRules;
    Optional<HallImporter> importer = Optional.empty();
    CellEdits cellEdits = new CellEdits(platform, config, halls);
    Wand wanding = new Wand(platform, config, halls, cellEdits, this::currentSeason);
    wand = wanding;
    Optional<Stamper> stamper = Optional.empty();
    Optional<CellLayouts> layouts = Optional.empty();
    Optional<CellMoves> cellMoves = Optional.empty();

    Optional<Archiver> archiver = Optional.empty();
    Optional<Unarchiver> unarchiver = Optional.empty();
    Optional<JournalRecovery> recovery = Optional.empty();
    Optional<Vault> vault = Optional.empty();
    int interrupted = 0;
    RolloverArchiver rollover = refusingArchiver();
    if (journal != null) {
      JournalRecovery replay =
          new JournalRecovery(journal, serverThread, recoveryAlerts(adminAlerts));
      Archiver archiving =
          new Archiver(
              platform, config, clock, writer, journal, replay, archives, vaults, players, hall,
              audit, announcer, hold, immunity, crash);
      Unarchiver unarchiving =
          new Unarchiver(
              platform, clock, writer, journal, archives, vaults, players, hall, audit, hold);
      replay.register(Operation.ARCHIVE, archiving.recovery());
      replay.register(Operation.UNARCHIVE, unarchiving.recovery());
      HallImporter importing =
          new HallImporter(
              platform,
              writer,
              journal,
              archives,
              players,
              halls,
              renderer,
              audit,
              crash,
              clock,
              world,
              hold,
              owner -> curation != null && curation.curating(owner));
      replay.register(Operation.IMPORT, importing.recovery());
      replay.register(Operation.IMPORT_UNDO, importing.undoRecovery());
      Vault vaulting =
          new Vault(
              platform, config, this::state, writer, journal, vaults, hold, audit, crash, clock);
      replay.register(Operation.VAULT_WITHDRAW, vaulting.recovery());
      vaulting.bindArchiveOpen((player, season) ->
          replay.open(player).stream()
              .anyMatch(op -> op.operation() == Operation.ARCHIVE && op.season() == season));
      replay.register(Operation.MUSEUM, museum.recovery());
      Curation curating =
          new Curation(
              platform,
              config,
              archives,
              vaults,
              new CurateFiles(world.resolve("data")),
              museum,
              renderer,
              players,
              writer,
              journal,
              replay,
              hold,
              audit,
              announcer,
              adminAlerts,
              crash,
              clock,
              back ->
                  vaulting.returnItem(
                      back.owner(), back.item(), back.why(), Optional.of(back.ref())));
      replay.register(Operation.CURATE, curating.recovery());
      Stamper stamping =
          new Stamper(
              platform,
              config,
              halls,
              new TemplateLibrary(world.resolve("templates"), platform.templates()),
              journal,
              writer,
              audit,
              crash,
              world.resolve("data/stamps"),
              this::currentSeason,
              clock);
      replay.register(Operation.STAMP, stamping.recovery());
      stamper = Optional.of(stamping);
      CellLayouts laying =
          new CellLayouts(
              platform,
              config,
              halls,
              journal,
              writer,
              audit,
              world.resolve("data/cells"),
              clock,
              Optional.of(new TemplateLibrary(world.resolve("templates"), platform.templates())));
      laying.bindNotice((ref, key) -> {
        String why =
            config
                .get()
                .messages()
                .text(
                    key,
                    "cell",
                    ref.key(),
                    "template",
                    config.get().config().cells().defaultLayout());
        announcer.admins(
            HallCommands.PERMISSION_ADMIN, "alerts.layout-template", "cell", ref.key(), "why", why);
      });
      replay.register(Operation.CELL_CLEAR, laying.recovery());
      layouts = Optional.of(laying);
      CellMoves moving =
          new CellMoves(
              platform,
              config,
              halls,
              journal,
              writer,
              audit,
              world.resolve("data/cells/moves"),
              clock,
              laying);
      moving.bindRedraw(ref -> {
        renderer.clear(ref);
        ref.cell()
            .owner(ref.gallery().season())
            .ifPresent(owner -> {
              var _ = renderer.render(owner, ref.gallery().season());
            });
      });
      moving.bindCrash(crash);
      replay.register(Operation.CELL_MOVE, moving.recovery());
      cellMoves = Optional.of(moving);
      curation = curating;
      vault = Optional.of(vaulting);
      vaultService = vaulting;
      importer = Optional.of(importing);
      interrupted = JournalRecovery.openOperations(journal.entries()).size();
      var _ = replay.recoverAll();
      archiver = Optional.of(archiving);
      unarchiver = Optional.of(unarchiving);
      recovery = Optional.of(replay);
      rollover = archiving;
      gates = new Gates(platform, config, halls, journal, audit, crash, announcer);
    }

    Dragon fight =
        new Dragon(
            platform,
            config,
            announcer,
            audit,
            Optional.ofNullable(journal),
            vault,
            vaults,
            writer,
            crash,
            clock);
    dragon = fight;
    LaunchSequence launch =
        new LaunchSequence(
            platform,
            config,
            announcer,
            entry,
            hold::held,
            unsettled(players, recovery),
            Optional.ofNullable(journal),
            () -> {
              fight.launched();
              afterLaunch.forEach(Runnable::run);
            });
    SeasonService seasons =
        new SeasonService(
            platform.players(),
            platform.scheduler(),
            clock,
            new SeasonStore(world.resolve("data/season.json"), writer),
            writer,
            config,
            announcer,
            archiverForTests != null ? archiverForTests : rollover,
            launch,
            world.resolve("seasons"),
            world.resolve("backups"));
    service = seasons;
    Setup settingUp =
        new Setup(platform, writer, clock, world, platform.storage().configDirectory());
    setup = settingUp;
    seasons.bindSetup(settingUp::active);
    seasons.bindWaiting(season -> waitingFor(season, players));
    Zones zoning =
        new Zones(
            platform,
            config,
            announcer,
            audit,
            clock,
            halls::inHall,
            entry::spawn,
            hold::isHeld,
            players);
    zones = zoning;
    zoning.bind(seasons);
    zoning.bindPaused(settingUp::zonesPaused);
    pets.bind(seasons::state, zoning::decide);
    fight.bind(seasons);
    museum.bind(seasons::state, reconciling);
    fight.bindSlain(season -> seasons.afterSave(() -> museum.dragonSlain(season)));
    seasons.onEnding(museum::seasonEnded);
    archiver.ifPresent(a -> a.bind(seasons::state));
    Awards awarding = new Awards(config, archives, writer, seasons, announcer, clock, serverThread);
    awarding.exclude(roster::isAlt);
    awarding.bind((season, winners) -> {
      for (PlayerId player : winners) {
        var _ = renderer.render(player, season);
      }
      museum.seasonEnded(season);
    });
    ApiEvents bus = new ApiEvents(apiEvents);
    ApiService apiService =
        new ApiService(
            platform,
            config,
            clock,
            players,
            archives,
            seasons::state,
            zoning::inForce,
            apiWorker,
            bus,
            museumFiles,
            audit,
            writer);
    apiService.exclude(roster::isAlt);
    Measures measuring =
        new Measures(
            platform,
            players,
            apiService,
            seasons::state,
            apiWorker,
            writer,
            world.resolve("data/typed-baselines.json"),
            clock);
    measuring.exclude(roster::isAlt);
    measuring.keepFor(config.get().config().hof().displays().every());
    measures = measuring;
    entry.bindBaselined(measuring::entered);
    halls.bindRanking(measuring::ranking);
    LiveHall living =
        new LiveHall(
            platform, config, halls, players, renderer, writer, world.resolve("data/live"), clock);
    live = living;
    living.bindBlocked(zoning::blocks);
    renderer.bindLive(living::look);
    halls.bindLiveView((viewer, ref) -> {
      if (!living.live(ref)) {
        return false;
      }
      // A tick later, as the archive view opens: not inside the click that asked for it.
      platform.scheduler().runGlobal(() -> living.openView(viewer, ref));
      return true;
    });
    Dealer dealer =
        new Dealer(
            halls,
            config,
            layouts,
            renderer,
            writer,
            audit,
            world.resolve("data/deals.properties"),
            serverThread);
    dealer.load();
    halls.bindDealt(dealer::dealt);
    cellMoves.ifPresent(m -> m.bindDealer(dealer));
    halls.bindPrepare(dealer::needsPreparing, dealer::prepare);
    HallDisplays showing =
        new HallDisplays(
            platform,
            config,
            halls,
            measuring,
            living,
            renderer,
            writer,
            world.resolve("displays.yml"),
            clock);
    hallDisplays = showing;
    showing.bindSelection(wanding::selection);
    reconciling.bindShowcase(showing::shownIn);
    // Before the end's deal: showcase cells go to the players they show (M14).
    seasons.onEnding(showing::seasonEnding);
    seasons.onEnding(halls::prepareForEnd);
    zoning.bindBeforeHomecoming(() -> {
      for (Map.Entry<String, List<String>> problem : dealer.problems()) {
        announcer.admins(
            HallCommands.PERMISSION_ADMIN,
            "decorate.problem." + problem.getKey(),
            problem.getValue().toArray(String[]::new));
      }
    });
    dealer.bindAlert(no -> {
      String cell = no.ref().map(HallService.CellRef::key).orElse("");
      String why =
          config
              .get()
              .messages()
              .text("hof.layout." + no.key(), no.placeholders().toArray(String[]::new));
      announcer.admins(
          HallCommands.PERMISSION_ADMIN, "alerts.layout-refused", "cell", cell, "why", why);
      adminAlerts.alert("alerts.layout-refused", "cell", cell, "why", why);
    });
    apiService.bindUpcoming(zoning::upcoming);
    zoning.onHomecoming(halls::homecomingCame);
    api = apiService;
    zoning.onEntered(apiService::zoneEntered);
    com.petepeterepeat.seasons.core.history.Summaries summarising =
        new com.petepeterepeat.seasons.core.history.Summaries(
            new com.petepeterepeat.seasons.core.history.SummaryFiles(
                world.resolve("data/summaries")),
            archives,
            players,
            writer,
            seasons::state,
            () -> List.copyOf(config.get().allGalleries()),
            clock,
            serverThread);
    summarising.exclude(roster::isAlt);
    com.petepeterepeat.seasons.core.history.HistoryService historyService =
        new com.petepeterepeat.seasons.core.history.HistoryService(
            platform,
            config,
            summarising,
            players,
            seasons::state,
            announcer,
            audit,
            writer,
            clock,
            version,
            SeasonService.ADMIN_PERMISSION);
    history = historyService;
    summarising.onReady(season -> {
      apiService.recapsReady(season);
      historyService.ready(season);
    });
    awarding.onSettled(season -> {
      var _ = summarising.rebuild(season);
    });
    halls.bindRecapLine(historyService::cardLine);
    archiver.ifPresent(a ->
        a.onArchived((player, season) -> {
          awarding.archived(player, season);
          apiService.archived(player, season);
          summarising.archived(player, season);
          living.archived(player);
        }));
    seasons.onIntermission(awarding::intermission);
    // M14: an absent owner's live figure becomes the bare placeholder as the season ends.
    seasons.onIntermission(living::ended);
    // The season picker, votes, versions, pruning and scheduled announcements (M13).
    com.petepeterepeat.seasons.core.picker.PickerService picking =
        new com.petepeterepeat.seasons.core.picker.PickerService(
            platform,
            config,
            writer,
            clock,
            audit,
            announcer,
            players,
            roster,
            seasons::state,
            seed,
            world.resolve("data"),
            bus::publish);
    picker = picking;
    com.petepeterepeat.seasons.core.picker.Votes voting =
        new com.petepeterepeat.seasons.core.picker.Votes(
            platform,
            config,
            writer,
            clock,
            audit,
            announcer,
            players,
            roster,
            seasons::state,
            world.resolve("data"),
            bus::publish);
    voting.bindPicker(picking);
    votes = voting;
    com.petepeterepeat.seasons.core.picker.Pruner pruning =
        new com.petepeterepeat.seasons.core.picker.Pruner(
            platform,
            config,
            clock,
            audit,
            announcer,
            picking,
            maps,
            world,
            SeasonService.ADMIN_PERMISSION);
    pruner = pruning;
    Runnable redrawPicker = () -> maps.picker(picking.layer(pruning.shown()));
    picking.onChanged(redrawPicker);
    pruning.onChanged(redrawPicker);
    com.petepeterepeat.seasons.core.announce.Announcements announcing =
        new com.petepeterepeat.seasons.core.announce.Announcements(
            platform.scheduler(), config, announcer, writer, clock, world.resolve("data"));
    announcements = announcing;
    config.onSet(next ->
        platform
            .scheduler()
            .runGlobal(() -> {
              picking.reloaded();
              redrawPicker.run();
            }));
    seasons.start();
    settingUp.start(offersSetup, seasons.state().isPresent() || seasons.loadError().isPresent());
    if (gates != null) {
      gates.bindBlocks(settingUp.blocks());
    }
    stamper.ifPresent(s -> s.bindBlocks(settingUp.blocks()));
    fight.start();
    // Cells of players not archived yet get their placeholders once the season is over (M11, H2).
    seasons.onIntermission(season -> {
      for (Gallery gallery : halls.seasonGalleries(season)) {
        for (Cell cell : gallery.cells()) {
          cell.owner(season)
              .filter(
                  owner -> players.find(owner).map(r -> r.archivedThrough() < season).orElse(false))
              .ifPresent(owner -> {
                var _ = renderer.render(owner, season);
              });
        }
      }
    });
    halls.bindLateCell((player, ref) -> {
      audit.record(AuditLog.SEASONS, "late-cell", ref.key(), "assigned", halls.nameOf(player));
      for (PlayerRef online : platform.players().online()) {
        if (platform.permissions().has(online.id(), HallCommands.PERMISSION_ADMIN)) {
          platform
              .players()
              .sendMessage(
                  online.id(),
                  config
                      .get()
                      .messages()
                      .get("hof.late-cell", "name", halls.nameOf(player), "cell", ref.key()));
        }
      }
      adminAlerts.alert("alerts.late-cell", "name", halls.nameOf(player), "cell", ref.key());
    });
    halls.bind(seasons::state, seasons::updateDecorating);
    if (curation != null) {
      halls.bindCuration(curation);
      curation.start();
      // Set below with the reset's, which comes first.
    }
    halls.start();
    if (gates != null) {
      gates.start();
    }
    visiting.bind(seasons::state);
    linking.bind(seasons::state);
    // 1.1's links copied into links.yml, once (M8, Upgrading existing setups).
    var _ =
        linking
            .upgrade()
            .thenAccept(copied ->
                copied.ifPresent(counts ->
                    LOG.info(
                        "Links upgraded: {} copied to links.yml; {} are now click-only (buttons,"
                            + " signs and doors); hall.yml kept as it was. /hof link upgrade report"
                            + " lists them.",
                        counts[0],
                        counts[1])));
    visiting.bindZones(zoning::lockedFor);
    museum.bindVisits(
        new Museum.Visits() {
          @Override
          public void visit(PlayerId player, Gallery gallery) {
            visiting.visitGallery(player, gallery);
          }

          @Override
          public void leave(PlayerId player) {
            visiting.leave(player);
          }
        });
    visiting.bindPolicy(policy, trading);
    visiting.bindHold(hold::isHeld);
    visiting.start();
    reconciling.start();
    hallRules.start();
    trading.start();
    zoning.start();
    // Once the Hall can draw what a crash left undrawn.
    awarding.start();
    var _ = summarising.start();
    MapService mapping = new MapService(platform, config, seasons::state, zoning, maps);
    map = mapping;
    mapping.start();
    apiService.start();
    picking.start();
    voting.start();
    announcing.start();
    pruning.started();
    redrawPicker.run();

    FurthestTracker furthest =
        new FurthestTracker(seasons::state, config, players, hall.bounds(), platform.world());
    Optional<JournalRecovery> replaying = recovery;
    Optional<LoginService> login =
        archiver.map(a ->
            new LoginService(
                seasons::state,
                players,
                replaying.orElseThrow(),
                a,
                hold,
                entry,
                platform.scheduler(),
                clock,
                pets::loggedIn));
    login.ifPresent(l -> l.bind(roster));
    login.ifPresent(LoginService::start);
    loginService = login.orElse(null);
    Tripwire wire =
        new Tripwire(
            platform.players(), platform.inventories(), platform.scheduler(), audit, adminAlerts);
    tripwire = wire;
    wire.start();
    FirstsTracker firstsTracker =
        new FirstsTracker(
            platform.players(),
            platform.inventories(),
            platform.scheduler(),
            seasons::state,
            first -> {
              seasons.addFirst(first);
              museum.redrawBoards(first.season());
            },
            player -> hold.isHeld(player) || roster.isAlt(player),
            config,
            announcer,
            clock);
    firsts = firstsTracker;
    firstsTracker.start();
    platform.events().milestones(both(firstsTracker, zoning));
    flusher =
        platform
            .scheduler()
            .runGlobalRepeating(PlayerStore.COALESCE, () -> logFailure(players.flush()));

    SeasonCommands built =
        new SeasonCommands(
            platform,
            version,
            clock,
            seasons,
            announcer,
            config,
            loader,
            writer,
            Optional.ofNullable(journal),
            journalError,
            startupProblems,
            new SeasonCommands.Services(
                archiver,
                unarchiver,
                recovery,
                players,
                furthest,
                login,
                archives,
                vaults,
                halls,
                pets::waiting,
                maps,
                audit,
                roster,
                fight,
                zoning,
                museum,
                dealer));
    commands = built;
    halls.bindLaunch(player ->
        built.launch(
            new CommandSource() {
              @Override
              public Optional<PlayerId> player() {
                return Optional.of(player);
              }

              @Override
              public void reply(Message message) {
                platform.players().sendMessage(player, message);
              }
            },
            Arguments.NONE));
    // Link signs and link blocks (M8) are placed and broken under the Hall's and the zones' rules:
    // the zones are asked even when the Hall lets a builder through, as locked land is theirs.
    linkWorld.bindRules(intent -> {
      Optional<Decision> ruled =
          visiting.decide(intent).or(() -> halls.decide(intent)).or(() -> hallRules.decide(intent));
      if (ruled.isPresent()
          && (ruled.get() instanceof Decision.Deny || ruled.get() instanceof Decision.Redirect)) {
        return ruled;
      }
      Optional<Decision> zoned = zoning.decide(intent);
      return zoned.isPresent()
              && (zoned.get() instanceof Decision.Deny || zoned.get() instanceof Decision.Redirect)
          ? zoned
          : ruled.or(() -> zoned);
    });
    Optional<CellMoves> movingCells = cellMoves;
    platform
        .events()
        .handle(
            new IntentRouter(
                hold,
                immunity,
                furthest,
                intent ->
                    movingCells
                        .flatMap(m -> m.decide(intent))
                        .or(() -> kit == null ? Optional.<Decision>empty() : kit.decide(intent))
                        .or(() -> wanding.decide(intent))
                        .or(() ->
                            plaqueScale == null ? Optional.empty() : plaqueScale.decide(intent))
                        .or(() -> linkWorld.decide(intent))
                        .or(() -> visiting.decide(intent))
                        .or(() -> museum.decide(intent))
                        .or(() -> halls.decide(intent))
                        .or(() -> hallRules.decide(intent))
                        .or(() -> zoning.decide(intent)),
                visiting::damaged,
                player -> platform.permissions().has(player, SeasonService.ADMIN_PERMISSION),
                () -> config.get().messages()));
    platform.events().sessions(sessions(login));
    platform.events().tripwire(wire);
    platform.events().hall(hallRules);
    platform.events().zones(zoning);
    ConfigEdits edits = new ConfigEdits(platform, config, loader, writer, audit, seasons::reloaded);
    CommandHelp help =
        new CommandHelp(
            () -> config.get().messages(),
            (source, node) ->
                source.player().map(p -> platform.permissions().has(p, node)).orElse(true),
            () -> config.get().config().admin().hints());
    TemplateLibrary library = new TemplateLibrary(world.resolve("templates"), platform.templates());
    CommandSuggestions suggestions =
        new CommandSuggestions(
            platform, config, () -> Optional.of(players), seasons::state, library::names);
    help.choices(suggestions);
    commandHelp = help;
    cellEdits.bindHelp(help);
    Path seasonBackups = world.resolve("backups").resolve("seasons");
    List<CommandNode> nodes = new ArrayList<>();
    SpawnCommands spawnCommands =
        new SpawnCommands(
            platform, config, loader, edits, seasons, seasonBackups, help, visiting::adminGo);
    nodes.add(spawnCommands.node());
    nodes.add(spawnCommands.tpNode());
    ResetCommand resetting =
        new ResetCommand(
            platform,
            config,
            seasons::state,
            Optional.ofNullable(journal),
            hold,
            halls,
            players,
            world,
            platform.storage().configDirectory(),
            clock,
            this::stop);
    reset = resetting;
    nodes.add(resetting.node());
    Curation chatting = curation;
    platform
        .events()
        .chat((player, text) ->
            resetting.typed(player, text) || (chatting != null && chatting.typed(player, text)));
    ZoneDrafts drawing = new ZoneDrafts(platform);
    zoneDrafts = drawing;
    drawing.start();
    mapping.bindDrafts(drawing::all);
    suggestions.bindDrafts(() -> List.copyOf(drawing.ids()));
    ZoneCommands zoneCommands =
        new ZoneCommands(
            platform,
            config,
            loader,
            edits,
            seasons,
            zoning,
            seasonBackups,
            wanding::selection,
            drawing);
    wanding.bindCorners(player -> drawing.walk(player).isPresent(), zoneCommands::addCorner);
    nodes.addAll(zoneCommands.nodes());
    com.petepeterepeat.seasons.core.picker.Versions versioning =
        new com.petepeterepeat.seasons.core.picker.Versions(
            platform,
            config,
            loader,
            edits,
            writer,
            seasons::reloaded,
            seasons::state,
            seasonBackups,
            SeasonService.ADMIN_PERMISSION);
    versioning.started();
    afterLaunch.add(() -> seasons.state().ifPresent(st -> versioning.launched(st.season())));
    afterLaunch.add(picking::launched);
    afterLaunch.add(() -> seasons.state().ifPresent(st -> measuring.launched(st.season())));
    picking.bindAccepting(
        new com.petepeterepeat.seasons.core.picker.PickerService.Accepting() {
          @Override
          public void candidate(
              CommandSource source, String name, com.petepeterepeat.seasons.core.port.Position at) {
            spawnCommands.add(
                source,
                new Arguments(
                    Map.of(
                        "name", name, "at", at.blockX() + " " + at.blockY() + " " + at.blockZ())));
          }

          @Override
          public void spawn(CommandSource source, String candidate) {
            spawnCommands.set(source, new Arguments(Map.of("candidate", candidate)));
          }

          @Override
          public void zone(CommandSource source, String id) {
            zoneCommands.suggest(
                source, new Arguments(Map.of("id", id, "options", "--polygon --inhabited")));
          }

          @Override
          public void generatedOn(int season, String version) {
            versioning.generatedOn(season, version);
          }
        });
    com.petepeterepeat.seasons.core.picker.PickerCommands pickCommands =
        new com.petepeterepeat.seasons.core.picker.PickerCommands(
            platform, config, picking, SeasonService.ADMIN_PERMISSION, visiting::adminGo);
    pickerCommands = pickCommands;
    nodes.add(pickCommands.node());
    nodes.add(voting.node());
    nodes.add(versioning.node());
    nodes.add(pruning.node());
    nodes.add(
        new MarkerCommands(platform, config, loader, edits, world.resolve("backups"), maps::status)
            .node());
    Optional<String> noJournal = journalError;
    ConfigUpgrade upgrading =
        new ConfigUpgrade(
            platform,
            config,
            loader,
            edits,
            writer,
            audit,
            world.resolve("backups"),
            seasons::reloaded);
    int lacking = upgrading.lacking();
    if (lacking > 0) {
      LOG.info(
          "config.yml and messages.yml lack {} {} this version has; /season config upgrade adds"
              + " them",
          lacking,
          lacking == 1 ? "setting" : "settings or messages");
    }
    ConfigCommands configuring =
        new ConfigCommands(config, loader, edits, world.resolve("backups"));
    nodes.add(configuring.node().merge(upgrading.node()));
    HallCommands[] hallOf = new HallCommands[1];
    MuseumCommands[] museumOf = new MuseumCommands[1];
    Optional<HallImporter> undoing = importer;
    settingUp.bind(
        new Setup.World() {
          @Override
          public Optional<String> refusal() {
            Optional<SeasonState> now = seasons.state();
            boolean past =
                now.isPresent()
                    && (!(now.get().phase() instanceof Phase.Active)
                        || now.get().launchedAt().isPresent());
            return past ? Optional.of("setup.too-late") : Optional.empty();
          }

          @Override
          public List<String> imported() {
            List<String> cells = new ArrayList<>();
            for (Gallery gallery : halls.galleries()) {
              for (Cell cell : gallery.cells()) {
                if (cell.imported()) {
                  cells.add(gallery.id() + ":" + cell.id());
                }
              }
            }
            return cells;
          }

          @Override
          public java.util.concurrent.CompletableFuture<Optional<String>> undoImport(
              String key, String actor) {
            if (undoing.isEmpty()
                || !(halls.resolve(key) instanceof HallService.Resolved.Found found)) {
              return java.util.concurrent.CompletableFuture.completedFuture(
                  Optional.of(key + "'s import can't be undone now"));
            }
            return undoing
                .get()
                .undo(found.ref().gallery(), Optional.of(found.ref().cell().id()), actor)
                .thenApply(result ->
                    result instanceof HallImporter.Result.Undone
                        ? Optional.empty()
                        : Optional.of(key + "'s import couldn't be undone: " + result));
          }

          @Override
          public void clearDisplays() {
            for (Gallery gallery : halls.galleries()) {
              for (Cell cell : gallery.cells()) {
                cell.bounds()
                    .ifPresent(b ->
                        platform
                            .displays()
                            .removeTagged(b.min(), b.max(), gallery.id() + "/" + cell.id() + "/"));
              }
            }
          }

          @Override
          public java.util.concurrent.CompletableFuture<Optional<String>> reload() {
            Optional<SeasonState> before = seasons.state();
            return writer
                .submit(loader::load)
                .thenApplyAsync(
                    result -> {
                      seasons.restored();
                      if (before.isPresent() && seasons.state().isEmpty()) {
                        // /season init was taken back: nobody has played the season it recorded.
                        int number = before.get().season();
                        players.all().forEach(r -> players.put(r.withoutSeason(number)));
                      }
                      if (result.snapshot().isEmpty()) {
                        return Optional.of(
                            result.problems().stream()
                                .findFirst()
                                .map(p -> p.describe(config.get().messages()))
                                .orElse("?"));
                      }
                      config.set(result.snapshot().get());
                      seasons.reloaded(result.snapshot().get());
                      halls
                          .galleries()
                          .forEach(g -> {
                            var _ = reconciling.reconcile(g);
                          });
                      return Optional.<String>empty();
                    },
                    serverThread);
          }
        });
    setupChecks =
        () ->
            SetupChecks.run(
                new SetupChecks.Facts(
                    config.get(),
                    seasons.state(),
                    hallOf[0] == null ? List.of() : hallOf[0].checkReport().findings(),
                    noJournal,
                    startupProblems,
                    maps.status() instanceof MapPublisher.Status.Published,
                    java.nio.file.Files.isDirectory(
                        platform.storage().configDirectory().resolveSibling("SeasonsWeb")),
                    upgrading.lacking(),
                    otherPlugins));
    SetupCommands setupCommands =
        new SetupCommands(
            platform,
            config,
            settingUp,
            seasons::state,
            players,
            setupChecks,
            audit,
            clock,
            new SetupCommands.Actions() {
              @Override
              public void init(CommandSource source, int number) {
                built.init(source, new Arguments(Map.of("season", number)));
              }

              @Override
              public void preset(CommandSource source, String name, Runnable done) {
                upgrading.preset(source, name, false, done);
              }

              @Override
              public void set(CommandSource source, String path, String value) {
                configuring.set(source, new Arguments(Map.of("path", path, "value", value)));
              }

              @Override
              public void museum(CommandSource source) {
                museumOf[0].create(source, new Arguments(Map.of("museum", "museum")));
              }

              @Override
              public void suggestZone(CommandSource source, String mode) {
                zoneCommands.suggest(
                    source, new Arguments(Map.of("id", "old-world", "options", "--mode " + mode)));
              }

              @Override
              public void hallCheck(CommandSource source) {
                hallOf[0].hallCheck(source, Arguments.NONE);
              }

              @Override
              public List<Message> integrations() {
                return setupChecks.get().stream()
                    .filter(l -> l.area().equals("integrations"))
                    .map(SetupChecks.Line::message)
                    .toList();
              }
            });
    nodes.add(setupCommands.node());
    nodes.addAll(
        new RosterCommands(
                platform,
                config,
                roster,
                players,
                halls,
                seasons::state,
                audit,
                SeasonService.ADMIN_PERMISSION)
            .nodes());
    if (history != null) {
      nodes.addAll(history.nodes());
    }
    setupLeft = setupCommands::left;
    built.bindHelp(help);
    built.bindNotes(
        () -> {
          List<Message> lines = new ArrayList<>(picking.versionWarnings());
          picking
              .running()
              .ifPresent(p ->
                  lines.add(
                      config
                          .get()
                          .messages()
                          .get(
                              "picker.status-line",
                              "season",
                              Integer.toString(p.season()),
                              "pins",
                              Integer.toString(p.standing().size()))));
          lines.add(pruning.statusLine());
          return lines;
        },
        picking::versionWarnings);
    platform.commands().register(help.decorate(built.root(nodes), suggestions), List.of("seasons"));
    HallCommands hallCommands =
        new HallCommands(
            platform,
            config,
            halls,
            visiting,
            renderer,
            reconciling,
            importer,
            players,
            cellEdits,
            wanding,
            stamper,
            help);
    hallOf[0] = hallCommands;
    hallCommands.bindBeforeImport(() -> settingUp.checkpoint("before-import"));
    CellRows rows = new CellRows(platform, config, halls, cellEdits, wanding, clock, help);
    CellShrink shrinking = new CellShrink(platform, config, halls, cellEdits, clock);
    PlaqueScale plaques = new PlaqueScale(platform, config, halls, cellEdits);
    plaqueScale = plaques;
    HallOutlines outlining = new HallOutlines(platform, config, halls, wanding);
    outlining.bindPreviews(rows::previews);
    outlines = outlining;
    hallCommands.bindOutlines(outlining);
    outlining.start();
    LinkCommands linkCommands =
        new LinkCommands(platform, config, halls, cellEdits, wanding, linking, visiting);
    hallCommands.bindLinks(linkCommands);
    wanding.bindLinks(linkCommands, hallCommands);
    BoxEdits boxEdits = new BoxEdits(platform, config, halls, wanding);
    boxEdits.bindCommands(hallCommands);
    AnchorDrag anchorDrag = new AnchorDrag(platform, config, halls, cellEdits);
    wanding.bindEdits(boxEdits, anchorDrag);
    HallDisplays movableDisplays = hallDisplays;
    Optional<com.petepeterepeat.seasons.core.hall.DisplayDrag> displayDrag =
        movableDisplays == null
            ? Optional.empty()
            : Optional.of(
                new com.petepeterepeat.seasons.core.hall.DisplayDrag(
                    platform, config, movableDisplays));
    displayDrag.ifPresent(wanding::bindDisplays);
    CellKit cellKit = new CellKit(platform, config, halls, cellEdits, anchorDrag, audit, clock);
    kit = cellKit;
    halls.bindLocking(cellKit::lockAll);
    outlining.bindKit(cellKit::outlines);
    cellKit.start();
    CellLayoutCommands layoutCommands =
        new CellLayoutCommands(platform, config, halls, layouts, renderer, clock);
    hallCommands.bindCellUndo((source, cell) ->
        layoutCommands.undoCell(
            source,
            halls.resolve(cell) instanceof HallService.Resolved.Found(HallService.CellRef ref)
                ? Optional.of(ref)
                : Optional.empty(),
            false));
    outlining.bindPreviews(player -> {
      List<com.petepeterepeat.seasons.core.port.Displays.Outline> all =
          new ArrayList<>(rows.previews(player));
      all.addAll(shrinking.previews(player));
      all.addAll(boxEdits.outlines(player));
      all.addAll(anchorDrag.outlines(player));
      displayDrag.ifPresent(d -> all.addAll(d.outlines(player)));
      all.addAll(layoutCommands.previews(player));
      return all;
    });
    LinkEditor linkEditor = new LinkEditor(platform, config, halls, linkCommands, visiting);
    linkCommands.bindEditor(linkEditor::open);
    linkWorld.bindEditor(linkEditor::open);
    hooks.ifPresent(h -> h.bindDialogs(linkEditor::openFor, linkEditor::answerFor));
    linkWorld.start();
    MuseumCommands museumCommands =
        new MuseumCommands(platform, config, halls, cellEdits, reconciling);
    museumOf[0] = museumCommands;
    CommandNode hof =
        hallCommands
            .root()
            .merge(
                new HallLists(platform, config, halls, players, cellEdits)
                    .bindLinks(linkCommands)
                    .root())
            .merge(linkCommands.root())
            .merge(boxEdits.root())
            .merge(anchorDrag.root())
            .merge(cellKit.root())
            .merge(museumCommands.root())
            .merge(layoutCommands.root())
            .merge(
                new CellCards(platform, config, halls, renderer, reconciling, players, cellEdits)
                    .root())
            .merge(new HallWhy(platform, config, halls, renderer, archives, writer, players).root())
            .merge(
                new CellFixes(platform, config, halls, players, cellEdits, wanding, reconciling)
                    .root())
            .merge(rows.root())
            .merge(shrinking.root())
            .merge(plaques.root());
    LiveHall livingCells = live;
    if (livingCells != null) {
      hof = hof.merge(livingCells.root());
      livingCells.start();
    }
    HallDisplays drawingDisplays = hallDisplays;
    if (drawingDisplays != null) {
      hof = hof.merge(drawingDisplays.root());
      hallCommands.bindDisplayUndo(drawingDisplays::undo);
      drawingDisplays.start();
    }
    {
      Zones zoned = zoning;
      PlayerStore records = players;
      com.petepeterepeat.seasons.core.reach.Reach reaching =
          new com.petepeterepeat.seasons.core.reach.Reach(
              platform,
              config,
              measuring,
              new com.petepeterepeat.seasons.core.reach.Reach.Sources(
                  this::season,
                  seasons::state,
                  () ->
                      zoned.inForce().stream()
                          .map(com.petepeterepeat.seasons.core.zone.Zones.InForce::zone)
                          .toList(),
                  (player, season) ->
                      halls
                          .cellOf(player, season)
                          .map(ref -> ref.gallery().id() + " " + ref.cell().id()),
                  player -> records.find(player).map(PlayerRecord::leaderboardHidden).orElse(false),
                  () -> {
                    java.util.Set<String> used = new java.util.HashSet<>();
                    used.add(config.get().config().cells().rankBy());
                    HallDisplays shown = hallDisplays;
                    if (shown != null) {
                      shown.displays().values().forEach(d -> d.measure().ifPresent(used::add));
                    }
                    return used;
                  }),
              clock);
      reach = reaching;
      reaching.start();
    }
    if (cellMoves.isPresent()) {
      GalleryOrder ordering =
          new GalleryOrder(platform, config, halls, players, cellMoves.get(), clock);
      ordering.bindNotice((gallery, done, total, why) ->
          announcer.admins(
              HallCommands.PERMISSION_ADMIN,
              "hof.move.auto",
              "gallery",
              gallery,
              "done",
              Integer.toString(done),
              "count",
              Integer.toString(total)));
      halls.bindWindow(ordering::windowChanged);
      ordering.start();
      galleryOrder = Optional.of(ordering);
      CellMoveCommands moveCommands =
          new CellMoveCommands(platform, config, halls, cellMoves.get(), ordering);
      hallCommands.bindMoveUndo(moveCommands::undoFor);
      hof = hof.merge(moveCommands.root());
    }
    if (curation != null) {
      List<CommandNode> children = new ArrayList<>(hof.children());
      children.add(curation.command());
      hof = new CommandNode(hof.name(), hof.argument(), hof.permission(), children, hof.action());
    }
    platform.commands().register(help.decorate(hof, suggestions), List.of("halloffame"));
    vault.ifPresent(
        v -> platform.commands().register(help.decorate(v.command(), suggestions), List.of()));
    platform.commands().register(help.decorate(pets.command(), suggestions), List.of());
    platform.commands().register(help.decorate(museum.command(), suggestions), List.of());
    platform.events().pets(pets);
    platform.events().dragon(fight);
    login.ifPresent(l -> l.markPlaying(platform.players().online()));

    if (hooks.isPresent() && recovery.isPresent()) {
      hooks
          .get()
          .wire(
              new ScenarioHooks.Wiring(
                  archives,
                  vaults,
                  vault.orElseThrow(),
                  players,
                  recovery.get(),
                  platform.menus(),
                  writer,
                  config,
                  serverThread,
                  (player, season) ->
                      halls
                          .card(player, season)
                          .thenApply(card -> card.map(SeasonCard::plainLines).orElse(List.of())),
                  hold));
    }
    if (config.get().config().logging().startupSummary()) {
      StartupSummary.lines(
              new StartupSummary.Facts(
                  version,
                  platform.name(),
                  Runtime.version().feature(),
                  seasons.state().map(state -> summarySeason(state, zoning)),
                  summaryHall(halls),
                  journalError,
                  interrupted,
                  players.all().size(),
                  waitingToArchive(seasons.state(), players),
                  config.get().secrets().discordWebhook().isPresent(),
                  config.get().secrets().adminWebhook().isPresent(),
                  maps.status(),
                  maps.name(),
                  startupProblems.size(),
                  HallCheck.run(
                          halls.layout(),
                          halls.galleries(),
                          at -> false,
                          visiting::seasonSpawn,
                          config.get().messages())
                      .findings()
                      .size(),
                  (nanoTime.getAsLong() - began) / 1_000_000))
          .forEach(LOG::info);
    }
  }

  private StartupSummary.Season summarySeason(SeasonState state, Zones zoning) {
    return new StartupSummary.Season(
        state.season(),
        SeasonCommands.phase(config.get().messages(), state.phase()),
        state.plannedEnd().map(end -> HumanTime.time(end, java.time.ZoneId.systemDefault())),
        zoning.inForce().size());
  }

  private static StartupSummary.Hall summaryHall(HallService halls) {
    int cells = 0;
    int free = 0;
    for (Gallery gallery : halls.galleries()) {
      cells += gallery.cells().size();
      for (Cell cell : gallery.cells()) {
        if (cell.owner(gallery.season()).isEmpty()) {
          free++;
        }
      }
    }
    return new StartupSummary.Hall(
        halls.layout().hub().isPresent(), halls.galleries().size(), cells, free);
  }

  /**
   * Players with a record who played the season that last ended but aren't archived into it yet:
   * they are archived when they next log in.
   */
  static int waitingToArchive(Optional<SeasonState> state, PlayerStore players) {
    if (state.isEmpty()) {
      return 0;
    }
    int ended =
        state.get().phase() instanceof Phase.Active
            ? state.get().season() - 1
            : state.get().season();
    return waitingFor(ended, players);
  }

  /** Players with a record who played {@code season} but aren't archived into it. */
  private static int waitingFor(int season, PlayerStore players) {
    int waiting = 0;
    for (PlayerRecord record : players.all()) {
      if (record.seasons().containsKey(season) && record.archivedThrough() < season) {
        waiting++;
      }
    }
    return waiting;
  }

  /**
   * Joins and leaves go to login catch-up, if the journal could be opened; admins who join are also
   * told about any gallery, or markers.yml, left out at startup.
   */
  private Sessions sessions(Optional<LoginService> login) {
    return new Sessions() {
      @Override
      public void arriving(PlayerId player) {
        login.ifPresent(l -> l.arriving(player));
      }

      @Override
      public void joined(PlayerRef player, boolean playedBefore) {
        if (kit != null) {
          kit.joined(player.id());
        }
        login.ifPresent(l -> l.joined(player, playedBefore));
        if (api != null) {
          api.joined(player);
        }
        if (history != null) {
          history.joined(player);
        }
        // A moment after the join messages, so it isn't lost among them.
        platform
            .scheduler()
            .runGlobalLater(LEFT_OUT_NOTICE_DELAY, () -> tellAboutLeftOutFiles(player));
        platform.scheduler().runGlobalLater(LEFT_OUT_NOTICE_DELAY, () -> tellWhatsNext(player));
      }

      // What's coming, a moment after joining: Homecoming, the season's end if one is planned, and
      // the decorating window, with the player's own cell while it is open (1.8.0).
      private void tellWhatsNext(PlayerRef player) {
        Zones zoning = zones;
        HallService halls = hallService;
        if (zoning == null || platform.players().find(player.id()).isEmpty()) {
          return;
        }
        ConfigSnapshot snapshot = config.get();
        java.util.Optional<SeasonState> now =
            service == null ? java.util.Optional.empty() : service.state();
        boolean freePlay = halls != null && now.map(halls::freePlay).orElse(false);
        if (freePlay && halls != null) {
          greetFreePlay(player, now.get(), halls, snapshot);
        }
        java.util.List<com.petepeterepeat.seasons.core.message.Message> lines =
            new java.util.ArrayList<>();
        for (com.petepeterepeat.seasons.core.zone.Upcoming.Moment moment : zoning.upcoming()) {
          // In free play the greeting says what decorating means for this player.
          if (freePlay
              && moment.kind() == com.petepeterepeat.seasons.core.zone.Upcoming.Kind.DECORATING) {
            continue;
          }
          // Only what tells a player something: not "when an admin opens it", nor no end yet.
          switch (moment.when()) {
            case MANUAL, NONE, BEFORE_END -> {
              continue;
            }
            default -> {}
          }
          switch (moment.kind()) {
            case ZONE -> {}
            case END -> {
              if (moment.when() != com.petepeterepeat.seasons.core.zone.Upcoming.When.NONE) {
                lines.add(zoning.say(moment));
              }
            }
            case DECORATING -> {
              java.util.Optional<HallService.CellRef> cell =
                  moment.when() == com.petepeterepeat.seasons.core.zone.Upcoming.When.OPEN
                          && halls != null
                          && service != null
                      ? service.state().flatMap(st -> halls.cellOf(player.id(), st.season()))
                      : java.util.Optional.empty();
              lines.add(
                  cell.map(ref -> snapshot.messages().get("coming.your-cell", "cell", ref.key()))
                      .orElseGet(() -> zoning.say(moment)));
            }
            default -> lines.add(zoning.say(moment));
          }
        }
        if (lines.isEmpty()) {
          return;
        }
        platform.players().sendMessage(player.id(), snapshot.messages().get("coming.header"));
        lines.forEach(line -> platform.players().sendMessage(player.id(), line));
      }

      // Free play's greeting (1.8.4): an owner hears of their cell; a player waiting for final
      // decorating is welcomed in full the first time they play the season, and briefly after.
      private void greetFreePlay(
          PlayerRef player, SeasonState now, HallService halls, ConfigSnapshot snapshot) {
        com.petepeterepeat.seasons.core.message.Messages messages = snapshot.messages();
        int season = now.season();
        String number = Integer.toString(season);
        java.util.Optional<HallService.CellRef> cell = halls.cellOf(player.id(), season);
        if (cell.isPresent()) {
          platform
              .players()
              .sendMessage(
                  player.id(),
                  messages.get(
                      "decorate.free-play-owner", "season", number, "cell", cell.get().key()));
          return;
        }
        PlayerStore records = store;
        java.util.Optional<com.petepeterepeat.seasons.core.player.PlayerRecord> record =
            records == null ? java.util.Optional.empty() : records.find(player.id());
        boolean waits = record.map(r -> halls.waitsForFinal(r, now)).orElse(false);
        boolean firstTime =
            record
                .flatMap(r -> java.util.Optional.ofNullable(r.seasons().get(season)))
                .map(p -> !p.firstSeen().isBefore(clock.instant().minus(FIRST_JOIN)))
                .orElse(true);
        if (!waits || !firstTime) {
          platform
              .players()
              .sendMessage(player.id(), messages.get("decorate.free-play", "season", number));
          return;
        }
        com.petepeterepeat.seasons.core.config.SeasonsConfig.Decorating decorating =
            snapshot.config().decorating();
        String cellWhen =
            decorating.finalStarts()
                    == com.petepeterepeat.seasons.core.config.SeasonsConfig.FinalStarts.BEFORE_END
                ? messages.text(
                    "decorate.free-play-cell-final",
                    "before",
                    HumanTime.duration(messages, decorating.finalBefore()))
                : messages.text("decorate.free-play-cell-end");
        java.util.Optional<String> dragon =
            now.firsts(season).stream()
                .filter(f -> f.key().equals(FirstsTracker.DRAGON))
                .findFirst()
                .map(f -> HumanTime.day(f.at().atZone(java.time.ZoneId.systemDefault())));
        platform
            .players()
            .sendMessage(
                player.id(),
                dragon.isPresent()
                    ? messages.get(
                        "decorate.free-play-welcome",
                        "season",
                        number,
                        "dragon",
                        dragon.get(),
                        "cell",
                        cellWhen)
                    : messages.get(
                        "decorate.free-play-welcome-no-dragon",
                        "season",
                        number,
                        "cell",
                        cellWhen));
      }

      // In Setup, the wizard; on a server set up before 1.6, the checklist, once.
      private void tellAboutSetup(PlayerId player, ConfigSnapshot snapshot) {
        if (setup == null
            || !offersSetup
            || platform.players().find(player).isEmpty()
            || !platform.permissions().has(player, SeasonService.ADMIN_PERMISSION)) {
          return;
        }
        if (setup.active()) {
          platform.players().sendMessage(player, snapshot.messages().get("setup.hint"));
        } else if (setup.takeHint(player)) {
          platform.players().sendMessage(player, snapshot.messages().get("setup.hint-existing"));
        }
      }

      private void tellAboutLeftOutFiles(PlayerRef player) {
        ConfigSnapshot snapshot = config.get();
        if (platform.players().find(player.id()).isPresent()
            && platform.permissions().has(player.id(), SeasonService.ADMIN_PERMISSION)
            && service != null
            && service.state().isPresent()
            && store != null) {
          SeasonCommands.recordsAhead(snapshot.messages(), service.state().get(), store)
              .forEach(line -> platform.players().sendMessage(player.id(), line));
        }
        tellAboutSetup(player.id(), snapshot);
        // Links copied from hall.yml and not yet reviewed (M8, Upgrading existing setups).
        if (platform.players().find(player.id()).isPresent()
            && snapshot.hall().upgrade().filter(u -> !u.done() && !u.before().isEmpty()).isPresent()
            && platform.permissions().has(player.id(), LinkService.PERMISSION_ADMIN)) {
          platform
              .players()
              .sendMessage(player.id(), snapshot.messages().get("hof.link.upgrade.reminder"));
        }
        if (platform.players().find(player.id()).isPresent()
            && (snapshot.anyGalleryLeftOut() || !snapshot.markersLeftOut().isEmpty())
            && platform.permissions().has(player.id(), SeasonService.ADMIN_PERMISSION)) {
          snapshot
              .galleriesLeftOut()
              .forEach((gallery, problems) ->
                  problems.forEach(problem ->
                      platform
                          .players()
                          .sendMessage(
                              player.id(),
                              SeasonCommands.galleryLeftOut(
                                  snapshot.messages(), gallery, problem))));
          snapshot
              .markersLeftOut()
              .forEach(problem ->
                  platform
                      .players()
                      .sendMessage(
                          player.id(),
                          SeasonCommands.markersLeftOut(snapshot.messages(), problem)));
          snapshot
              .hallLeftOut()
              .forEach(problem ->
                  platform
                      .players()
                      .sendMessage(
                          player.id(), SeasonCommands.hallLeftOut(snapshot.messages(), problem)));
        }
      }

      @Override
      public void left(PlayerId player) {
        if (exchange != null) {
          exchange.leaving(player);
        }
        if (kit != null) {
          kit.left(player);
        }
        if (zoneDrafts != null) {
          zoneDrafts.left(player);
        }
        setupLeft.accept(player);
        login.ifPresent(l -> l.left(player));
        if (api != null) {
          api.left(player);
        }
        if (live != null) {
          live.left(player);
        }
        if (wand != null) {
          wand.left(player);
        }
        if (outlines != null) {
          outlines.left(player);
        }
        if (reset != null) {
          reset.left(player);
        }
        if (curation != null) {
          curation.left(player);
        }
      }
    };
  }

  /** Recovery runs for the admin webhook: each operation finished, and each that failed. */
  private JournalRecovery.Reporter recoveryAlerts(AdminAlerts adminAlerts) {
    return (operation, outcome) -> {
      String name =
          operation
              .player()
              .map(p -> platform.players().knownName(p).orElse(p.toString()))
              .orElse("nobody");
      String kind = operation.operation().name().toLowerCase(java.util.Locale.ROOT);
      String season = Integer.toString(operation.season());
      switch (outcome) {
        case com.petepeterepeat.seasons.core.store.RecoveryOutcome.Finished f ->
            adminAlerts.alert(
                "alerts.recovery-finished", "operation", kind, "name", name, "season", season);
        case com.petepeterepeat.seasons.core.store.RecoveryOutcome.Failed f ->
            adminAlerts.alert(
                "alerts.recovery-failed",
                "operation",
                kind,
                "name",
                name,
                "season",
                season,
                "reason",
                f.reason());
        case com.petepeterepeat.seasons.core.store.RecoveryOutcome.WaitForPlayer w -> {}
      }
    };
  }

  /** Milestones for season firsts and for the zones' unlock conditions. */
  private static Milestones both(Milestones first, Milestones second) {
    return new Milestones() {
      @Override
      public void advancementDone(PlayerId player, String advancement, String title) {
        first.advancementDone(player, advancement, title);
        second.advancementDone(player, advancement, title);
      }

      @Override
      public void enteredDimension(PlayerId player, String dimension) {
        first.enteredDimension(player, dimension);
        second.enteredDimension(player, dimension);
      }

      @Override
      public void respawned(PlayerId player) {
        first.respawned(player);
        second.respawned(player);
      }

      @Override
      public void dragonKilled() {
        first.dragonKilled();
        second.dragonKilled();
      }
    };
  }

  /** Times reconciliation's budget with this clock; for tests, before {@link #start}. */
  void useNanoTime(LongSupplier clock) {
    this.nanoTime = clock;
  }

  /** Ends seasons with this archiver instead of the real one; for tests, before {@link #start}. */
  void useArchiver(RolloverArchiver archiver) {
    this.archiverForTests = archiver;
  }

  /** Stops the lifecycle and finishes queued writes and posts. */
  public void stop() {
    // Once: a reset stops Seasons itself before the platform does (questions 283).
    if (stopped) {
      return;
    }
    stopped = true;
    if (service != null) {
      service.stop();
    }
    if (hallService != null) {
      hallService.stop();
      if (linkWorld != null) {
        linkWorld.stop();
      }
    }
    if (visits != null) {
      visits.stop();
    }
    if (reconciler != null) {
      reconciler.stop();
    }
    galleryOrder.ifPresent(GalleryOrder::stop);
    if (live != null) {
      live.stop();
    }
    if (hallDisplays != null) {
      hallDisplays.stop();
    }
    if (reach != null) {
      reach.stop();
    }
    // Cells still queued to be drawn would otherwise go on being drawn by a stopped Seasons.
    if (hallRenderer != null) {
      hallRenderer.stop();
    }
    if (outlines != null) {
      outlines.stop();
    }
    if (gates != null) {
      gates.stop();
    }
    if (rules != null) {
      rules.stop();
    }
    if (exchange != null) {
      exchange.stop();
    }
    if (kit != null) {
      kit.stop();
    }
    if (zoneDrafts != null) {
      zoneDrafts.stop();
    }
    if (tripwire != null) {
      tripwire.stop();
    }
    if (loginService != null) {
      loginService.stop();
    }
    if (zones != null) {
      zones.stop();
    }
    if (map != null) {
      map.stop();
    }
    if (picker != null) {
      picker.stop();
    }
    if (votes != null) {
      votes.stop();
    }
    if (announcements != null) {
      announcements.stop();
    }
    if (api != null) {
      api.stop();
    }
    apiWorker.shutdown();
    apiEvents.shutdown();
    if (firsts != null) {
      firsts.stop();
    }
    if (pets != null) {
      pets.stop();
    }
    if (dragon != null) {
      dragon.stop();
    }
    if (curation != null) {
      curation.stop();
    }
    if (flusher != null) {
      flusher.cancel();
    }
    if (store != null) {
      logFailure(store.flush());
    }
    writer.close();
    if (store != null) {
      LOG.info("Stopped; {} saved", StartupSummary.count(store.all().size(), "player record"));
    }
    if (alerts != null) {
      alerts.flush();
    }
    webhooks.close();
    maps.close();
  }

  @Override
  public String version() {
    return version;
  }

  /** The season state, once started. */
  private Optional<SeasonState> state() {
    return service == null ? Optional.empty() : service.state();
  }

  @Override
  public OptionalInt currentSeason() {
    Optional<SeasonState> state = service == null ? Optional.empty() : service.state();
    return state.map(s -> OptionalInt.of(s.season())).orElse(OptionalInt.empty());
  }

  @Override
  public Optional<SeasonView> season() {
    return api == null ? Optional.empty() : api.season();
  }

  @Override
  public List<OnlinePlayer> online() {
    return api == null ? List.of() : api.online();
  }

  @Override
  public CompletableFuture<Optional<PlayerProfile>> profile(java.util.UUID player) {
    return api == null ? CompletableFuture.completedFuture(Optional.empty()) : api.profile(player);
  }

  @Override
  public CompletableFuture<Optional<java.util.UUID>> playerId(String name) {
    return api == null ? CompletableFuture.completedFuture(Optional.empty()) : api.playerId(name);
  }

  @Override
  public CompletableFuture<Optional<GalleryView>> gallery(int season) {
    return api == null ? CompletableFuture.completedFuture(Optional.empty()) : api.gallery(season);
  }

  @Override
  public CompletableFuture<Optional<ArchiveView>> archive(int season, java.util.UUID player) {
    return api == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : api.archive(season, player);
  }

  @Override
  public CompletableFuture<Leaderboards> leaderboards(int season) {
    return api == null
        ? CompletableFuture.completedFuture(
            new Leaderboards(season, List.of(), List.of(), List.of()))
        : api.leaderboards(season);
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.SeasonSummary>> seasons() {
    ApiService running = api;
    return running == null ? CompletableFuture.completedFuture(List.of()) : running.seasons();
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.SetupView> setup() {
    Setup now = setup;
    if (now == null) {
      return CompletableFuture.completedFuture(com.petepeterepeat.seasons.api.SetupView.NONE);
    }
    CompletableFuture<com.petepeterepeat.seasons.api.SetupView> view = new CompletableFuture<>();
    platform
        .scheduler()
        .runGlobal(() -> {
          try {
            view.complete(setupView(now));
          } catch (RuntimeException e) {
            view.completeExceptionally(e);
          }
        });
    return view;
  }

  private com.petepeterepeat.seasons.api.SetupView setupView(Setup now) {
    com.petepeterepeat.seasons.core.message.Messages m = config.get().messages();
    List<com.petepeterepeat.seasons.api.SetupView.Step> steps = new ArrayList<>();
    for (SetupWizard.Step step : SetupWizard.Step.values()) {
      steps.add(
          new com.petepeterepeat.seasons.api.SetupView.Step(
              step.id(),
              m.text("setup.step." + step.id() + ".title"),
              now.state().steps().getOrDefault(step.id(), "to-do")));
    }
    List<com.petepeterepeat.seasons.api.SetupView.Check> checks = new ArrayList<>();
    for (SetupChecks.Line line : setupChecks.get()) {
      checks.add(
          new com.petepeterepeat.seasons.api.SetupView.Check(
              line.level().name().toLowerCase(java.util.Locale.ROOT),
              line.area(),
              com.petepeterepeat.seasons.core.message.Messages.plain(line.message())));
    }
    return new com.petepeterepeat.seasons.api.SetupView(now.active(), steps, checks);
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.MuseumView> museum() {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(
            new com.petepeterepeat.seasons.api.MuseumView(List.of(), List.of()))
        : running.museum();
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.PendingPlayer>> pending() {
    ApiService running = api;
    return running == null ? CompletableFuture.completedFuture(List.of()) : running.pending();
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.AuditEntry>> audit(int count) {
    ApiService running = api;
    return running == null ? CompletableFuture.completedFuture(List.of()) : running.audit(count);
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.AuditPage> audit(
      com.petepeterepeat.seasons.api.AuditQuery query) {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(
            new com.petepeterepeat.seasons.api.AuditPage(List.of(), Optional.empty()))
        : running.audit(query);
  }

  @Override
  public com.petepeterepeat.seasons.api.AdvancementCatalogue catalogue() {
    ApiService running = api;
    return running == null
        ? com.petepeterepeat.seasons.api.AdvancementCatalogue.EMPTY
        : running.catalogue();
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.PlayerAdvancements>>
      advancements(java.util.UUID player) {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : running.advancements(player);
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.PlayerAdvancements>>
      allAdvancements() {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(List.of())
        : running.allAdvancements();
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.FirstClaim>> firsts(int season) {
    ApiService running = api;
    return running == null ? CompletableFuture.completedFuture(List.of()) : running.firsts(season);
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.HallPlan>> hallPlan(int season) {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : running.hallPlan(season);
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.HallMap> hallMap() {
    ApiService running = api;
    return running == null
        ? CompletableFuture.completedFuture(
            new com.petepeterepeat.seasons.api.HallMap(Optional.empty(), List.of()))
        : running.hallMap();
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.LiveCell>> liveCells(int season) {
    ApiService running = api;
    LiveHall living = live;
    HallService halls = hallService;
    PlayerStore records = store;
    if (running == null || living == null || halls == null || records == null) {
      return CompletableFuture.completedFuture(List.of());
    }
    return onServer(() -> {
      List<com.petepeterepeat.seasons.api.LiveCell> out = new ArrayList<>();
      for (com.petepeterepeat.seasons.core.hall.Gallery gallery : halls.seasonGalleries(season)) {
        for (com.petepeterepeat.seasons.core.hall.Cell cell : gallery.cells()) {
          Optional<PlayerId> owner = cell.owner(season);
          if (owner.isEmpty()) {
            continue;
          }
          Optional<LiveHall.Status> status = living.status(new HallService.CellRef(gallery, cell));
          if (status.isEmpty()) {
            continue;
          }
          // Hidden from the leaderboards (/web privacy): the dashboard names no status for them.
          boolean hidden =
              records.find(owner.get()).map(PlayerRecord::leaderboardHidden).orElse(false);
          out.add(
              new com.petepeterepeat.seasons.api.LiveCell(
                  season,
                  gallery.id(),
                  cell.id(),
                  running.playerName(owner.get()),
                  hidden ? "none" : status.get().status(),
                  hidden ? Optional.empty() : status.get().lastSeen()));
        }
      }
      return List.copyOf(out);
    });
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.HallDisplayView> hallDisplays() {
    ApiService running = api;
    HallDisplays showing = hallDisplays;
    if (running == null || showing == null) {
      return CompletableFuture.completedFuture(com.petepeterepeat.seasons.api.HallDisplayView.NONE);
    }
    return onServer(() -> running.hallDisplays(showing.displays().values()));
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.LivePrivacy>> livePrivacy(
      java.util.UUID player) {
    LiveHall living = live;
    if (living == null) {
      return CompletableFuture.completedFuture(Optional.empty());
    }
    return onServer(() -> Optional.of(living.privacy(new PlayerId(player))));
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.LivePrivacy> setLivePrivacy(
      java.util.UUID player, String part, boolean shown) {
    LiveHall living = live;
    Optional<LiveHall.Part> which = LiveHall.Part.of(part);
    if (living == null || which.isEmpty()) {
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("No live-cell part " + part));
    }
    return onServer(() -> {
      PlayerId id = new PlayerId(player);
      living.set(id, which.get(), shown);
      return living.privacy(id);
    });
  }

  @Override
  public List<WaypointView> waypoints() {
    return api == null ? List.of() : api.waypoints();
  }

  @Override
  public Subscription subscribe(java.util.function.Consumer<SeasonsEvent> listener) {
    ApiService running = api;
    return running == null ? () -> {} : running.subscribe(listener);
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.SeasonFigures>> figures() {
    com.petepeterepeat.seasons.core.history.HistoryService running = history;
    if (running == null) {
      return CompletableFuture.completedFuture(List.of());
    }
    CompletableFuture<List<com.petepeterepeat.seasons.api.SeasonFigures>> out =
        new CompletableFuture<>();
    platform.scheduler().runGlobal(() -> complete(out, running::figures));
    return out;
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.RecapView>> recap(
      java.util.UUID player, int season) {
    com.petepeterepeat.seasons.core.history.HistoryService running = history;
    if (running == null) {
      return CompletableFuture.completedFuture(Optional.empty());
    }
    CompletableFuture<Optional<com.petepeterepeat.seasons.api.RecapView>> out =
        new CompletableFuture<>();
    platform.scheduler().runGlobal(() -> complete(out, () -> running.recapView(player, season)));
    return out;
  }

  @Override
  public CompletableFuture<Void> setRecapHidden(java.util.UUID player, boolean hidden) {
    return api == null
        ? CompletableFuture.failedFuture(new IllegalStateException("Seasons isn't running"))
        : api.setRecapHidden(player, hidden);
  }

  private static <T> void complete(CompletableFuture<T> out, java.util.function.Supplier<T> work) {
    try {
      out.complete(work.get());
    } catch (RuntimeException e) {
      out.completeExceptionally(e);
    }
  }

  /** Webhooks that never post the seed, in any of its forms (M13). */
  private static com.petepeterepeat.seasons.core.announce.Webhooks scrubbing(
      com.petepeterepeat.seasons.core.announce.Webhooks inner,
      com.petepeterepeat.seasons.core.picker.SeedSecret seed) {
    return new com.petepeterepeat.seasons.core.announce.Webhooks() {
      @Override
      public void post(java.net.URI webhook, String content) {
        inner.post(webhook, seed.scrub(content));
      }

      @Override
      public void close() {
        inner.close();
      }
    };
  }

  /** The picker, its pruning and votes, once started; for tests. */
  Optional<com.petepeterepeat.seasons.core.picker.PickerService> pickerService() {
    return Optional.ofNullable(picker);
  }

  Optional<com.petepeterepeat.seasons.core.picker.Pruner> prunerService() {
    return Optional.ofNullable(pruner);
  }

  Optional<com.petepeterepeat.seasons.core.picker.Votes> voteService() {
    return Optional.ofNullable(votes);
  }

  /** The messages in force (M15: for placeholders, which a platform's integration answers). */
  public com.petepeterepeat.seasons.core.message.Messages messages() {
    return config.get().messages();
  }

  /** What placeholders may show (M15). */
  public com.petepeterepeat.seasons.core.config.SeasonsConfig.Placeholders placeholderSettings() {
    return config.get().config().placeholders();
  }

  /** The files in force, for tests. */
  ConfigSnapshot configSnapshot() {
    return config.get();
  }

  /** The seed guard, for tests. */
  com.petepeterepeat.seasons.core.picker.SeedSecret seedSecret() {
    return seed;
  }

  /** Runs work on the server thread and completes with its result. */
  private <T> CompletableFuture<T> onServer(java.util.function.Supplier<T> work) {
    CompletableFuture<T> out = new CompletableFuture<>();
    platform.scheduler().runGlobal(() -> complete(out, work));
    return out;
  }

  private static com.petepeterepeat.seasons.api.PickerReply reply(
      com.petepeterepeat.seasons.core.picker.PickerService.Reply reply,
      com.petepeterepeat.seasons.core.picker.SeedSecret seed) {
    return new com.petepeterepeat.seasons.api.PickerReply(
        reply.ok(),
        seed.scrub(com.petepeterepeat.seasons.core.message.Messages.plain(reply.message())),
        reply.id());
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.PickerView>> picker(
      Optional<java.util.UUID> viewer) {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : onServer(() -> running.view(viewer));
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.PickerVerdict>> pickerVerdict(
      int x, int z) {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : onServer(() ->
            running.running().isPresent()
                ? Optional.of(running.verdictView(x, z))
                : Optional.<com.petepeterepeat.seasons.api.PickerVerdict>empty());
  }

  @Override
  public CompletableFuture<Optional<com.petepeterepeat.seasons.api.PickerSurvey>> pickerSurvey() {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(Optional.empty())
        : onServer(running::surveyView);
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.PickerReply> pickerPin(
      java.util.UUID player, int x, int z, String name) {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(
            com.petepeterepeat.seasons.api.PickerReply.refused("Seasons isn't running"))
        : onServer(() -> reply(running.pin(new PlayerId(player), x, z, name), seed));
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.PickerReply> pickerUnpin(
      java.util.UUID player, String pin) {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(
            com.petepeterepeat.seasons.api.PickerReply.refused("Seasons isn't running"))
        : onServer(() -> reply(running.unpin(new PlayerId(player), pin, false), seed));
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.PickerReply> pickerVote(
      java.util.UUID player, List<String> choices) {
    com.petepeterepeat.seasons.core.picker.PickerService running = picker;
    return running == null
        ? CompletableFuture.completedFuture(
            com.petepeterepeat.seasons.api.PickerReply.refused("Seasons isn't running"))
        : onServer(() -> reply(running.vote(new PlayerId(player), choices), seed));
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.PickerReply> pickerModerate(
      java.util.UUID moderator, String action, List<String> arguments) {
    com.petepeterepeat.seasons.core.picker.PickerCommands running = pickerCommands;
    if (running == null) {
      return CompletableFuture.completedFuture(
          com.petepeterepeat.seasons.api.PickerReply.refused("Seasons isn't running"));
    }
    return onServer(() -> {
      List<Message> said = new ArrayList<>();
      PlayerId who = new PlayerId(moderator);
      CommandSource source =
          new CommandSource() {
            @Override
            public Optional<PlayerId> player() {
              return Optional.of(who);
            }

            @Override
            public void reply(Message message) {
              said.add(message);
            }
          };
      Optional<Message> refused = running.moderate(source, action, arguments);
      String text =
          seed.scrub(
              String.join(
                  "\n",
                  (refused.isPresent() ? List.of(refused.get()) : said)
                      .stream()
                          .map(com.petepeterepeat.seasons.core.message.Messages::plain)
                          .toList()));
      return new com.petepeterepeat.seasons.api.PickerReply(
          refused.isEmpty(), text, Optional.empty());
    });
  }

  @Override
  public CompletableFuture<List<com.petepeterepeat.seasons.api.VoteView>> votes(
      Optional<java.util.UUID> viewer) {
    com.petepeterepeat.seasons.core.picker.Votes running = votes;
    return running == null
        ? CompletableFuture.completedFuture(List.of())
        : onServer(() -> running.views(viewer));
  }

  @Override
  public CompletableFuture<com.petepeterepeat.seasons.api.PickerReply> vote(
      java.util.UUID player, String vote, String option) {
    com.petepeterepeat.seasons.core.picker.Votes running = votes;
    return running == null
        ? CompletableFuture.completedFuture(
            com.petepeterepeat.seasons.api.PickerReply.refused("Seasons isn't running"))
        : onServer(() -> reply(running.cast(new PlayerId(player), vote, option), seed));
  }

  @Override
  public void dashboard(Optional<String> url) {
    Optional<String> clean = url.filter(u -> u.startsWith("https://") || u.startsWith("http://"));
    platform
        .scheduler()
        .runGlobal(() -> {
          if (picker != null) {
            picker.dashboard(clean);
          }
          if (votes != null) {
            votes.dashboard(clean);
          }
          maps.addon(clean);
        });
  }

  @Override
  public CompletableFuture<Void> setLeaderboardHidden(java.util.UUID player, boolean hidden) {
    return api == null
        ? CompletableFuture.failedFuture(new IllegalStateException("Seasons isn't running"))
        : api.setLeaderboardHidden(player, hidden);
  }

  /**
   * Seasons' anonymous usage charts for bStats, each chart's id with its value now (see {@link
   * com.petepeterepeat.seasons.core.usage.UsageCharts}).
   */
  public java.util.Map<String, String> usage(boolean webInstalled) {
    return com.petepeterepeat.seasons.core.usage.UsageCharts.values(
        config.get().config(), currentSeason(), webInstalled);
  }

  /** The command handlers, once started. */
  Optional<SeasonCommands> commands() {
    return Optional.ofNullable(commands);
  }

  /** Help and hints over every registered command, for tests. */
  Optional<CommandHelp> commandHelp() {
    return Optional.ofNullable(commandHelp);
  }

  /** The link rules, once started, for tests. */
  Optional<LinkService> links() {
    return Optional.ofNullable(linkService);
  }

  /** The Hall, once started, for tests. */
  Optional<HallService> hall() {
    return Optional.ofNullable(hallService);
  }

  /** Player records, once started. */
  Optional<PlayerStore> players() {
    return Optional.ofNullable(store);
  }

  /** With no journal, nothing may move: the end sequence stops and admins are told why. */
  private static RolloverArchiver refusingArchiver() {
    return new RolloverArchiver() {
      @Override
      public CompletableFuture<Void> lockGalleries(int season) {
        return CompletableFuture.failedFuture(
            new IllegalStateException("the journal is unavailable, so nobody can be archived"));
      }

      @Override
      public CompletableFuture<java.util.OptionalInt> archive(PlayerId player, int season) {
        return CompletableFuture.failedFuture(
            new IllegalStateException("the journal is unavailable, so nobody can be archived"));
      }
    };
  }

  /**
   * For launch: whether a player who played the season that ended isn't archived into it, or has an
   * archive or unarchive still open in the journal.
   */
  private static BiPredicate<PlayerId, Integer> unsettled(
      PlayerStore players, Optional<JournalRecovery> recovery) {
    return (player, ended) ->
        recovery.map(r -> !r.open(player).isEmpty()).orElse(false)
            || players
                .find(player)
                .map(r -> r.played(ended) && r.archivedThrough() < ended)
                .orElse(false);
  }

  private static void logFailure(CompletableFuture<?> future) {
    var _ =
        future.exceptionally(e -> {
          LOG.error("Saving player records failed", e);
          return null;
        });
  }

  private List<ConfigProblem> loadConfig(ConfigLoader loader) {
    boolean fresh = java.nio.file.Files.notExists(loader.configFile());
    try {
      loader.writeDefaults();
      if (fresh && offersSetup) {
        // A new install is Friendly until the wizard asks (M11 plan, S6).
        java.nio.file.Files.writeString(
            loader.configFile(),
            Presets.apply(
                java.nio.file.Files.readString(loader.configFile()),
                Presets.settings(Presets.FRIENDLY)));
      }
    } catch (IOException e) {
      LOG.error("Can't write the default config files", e);
    }
    ConfigLoader.Result result = loader.loadAtStartup();
    result.warnings().forEach(warning -> LOG.warn("{}", warning));
    if (result.snapshot().isPresent()) {
      config.set(result.snapshot().get());
      result
          .snapshot()
          .get()
          .galleriesLeftOut()
          .forEach((gallery, problems) ->
              problems.forEach(problem ->
                  LOG.error(
                      "Gallery {} is left out until it is fixed and /season reload succeeds;"
                          + " /season end and /season launch are refused until then: {}",
                      gallery,
                      problem)));
      result
          .snapshot()
          .get()
          .markersLeftOut()
          .forEach(problem ->
              LOG.error(
                  "markers.yml is left out, so no shared waypoints are shown, until it is fixed"
                      + " and /season reload succeeds: {}",
                  problem));
      result
          .snapshot()
          .get()
          .hallLeftOut()
          .forEach(problem ->
              LOG.error(
                  "hall.yml is left out, so the Hall has no hub, spawn or links, until it is"
                      + " fixed and /season reload succeeds; /season end and /season launch are"
                      + " refused until then: {}",
                  problem));
      return List.of();
    }
    for (ConfigProblem problem : result.problems()) {
      LOG.error("Config problem, using the bundled defaults: {}", problem);
    }
    return result.problems();
  }
}
