// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static com.petepeterepeat.seasons.core.Seasons.PERMISSION_ADMIN_CONFIG;
import static com.petepeterepeat.seasons.core.Seasons.PERMISSION_ADMIN_SEASON;
import static com.petepeterepeat.seasons.core.Seasons.PERMISSION_INFO;

import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.Archiver;
import com.petepeterepeat.seasons.core.archive.Unarchiver;
import com.petepeterepeat.seasons.core.archive.VaultFiles;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandHelp;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Flags;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.config.ConfigProblem;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.config.ZonedTimes;
import com.petepeterepeat.seasons.core.hall.Dealer;
import com.petepeterepeat.seasons.core.hall.HallService;
import com.petepeterepeat.seasons.core.hall.Museum;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.FurthestTracker;
import com.petepeterepeat.seasons.core.player.LoginPlan;
import com.petepeterepeat.seasons.core.player.LoginService;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.Awards;
import com.petepeterepeat.seasons.core.season.FirstsTracker;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonEvent;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonMachine;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.season.Transition;
import com.petepeterepeat.seasons.core.store.Journal;
import com.petepeterepeat.seasons.core.store.JournalHealth;
import com.petepeterepeat.seasons.core.store.JournalRecovery;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** The {@code /season} command tree and what each command does. */
final class SeasonCommands {
  private static final String DRY_RUN = "--dry-run";
  private static final String ALL = "--all";
  private static final String LATE = "--late";
  private static final String NOW = "--now";
  private static final String FORCE = "--force";
  private static final String RESTART = "--restart";
  private static final Logger LOG = SeasonsLog.get();

  private final Platform platform;
  private final String version;
  private final Clock clock;
  private final SeasonService seasons;
  private final Announcer announcer;
  private final ConfigHolder config;
  private final ConfigLoader loader;
  private final SerialWriter writer;
  private final Optional<Journal> journal;
  private final Optional<String> journalError;
  private final List<ConfigProblem> startupProblems;
  private final Services services;
  private CommandHelp help =
      new CommandHelp(Messages::defaults, (source, node) -> true, () -> false);

  /**
   * What the archive commands work with. The archiving services are empty when the journal couldn't
   * be opened, and those commands are then refused.
   */
  record Services(
      Optional<Archiver> archiver,
      Optional<Unarchiver> unarchiver,
      Optional<JournalRecovery> recovery,
      PlayerStore players,
      FurthestTracker furthest,
      Optional<LoginService> login,
      ArchiveFiles archives,
      VaultFiles vaults,
      HallService hall,
      java.util.function.LongSupplier petsWaiting,
      MapPublisher map,
      AuditLog audit,
      Roster roster,
      com.petepeterepeat.seasons.core.dragon.Dragon dragon,
      com.petepeterepeat.seasons.core.zone.Zones zones,
      com.petepeterepeat.seasons.core.hall.Museum museum,
      com.petepeterepeat.seasons.core.hall.Dealer dealer) {}

  SeasonCommands(
      Platform platform,
      String version,
      Clock clock,
      SeasonService seasons,
      Announcer announcer,
      ConfigHolder config,
      ConfigLoader loader,
      SerialWriter writer,
      Optional<Journal> journal,
      Optional<String> journalError,
      List<ConfigProblem> startupProblems,
      Services services) {
    this.platform = platform;
    this.version = version;
    this.clock = clock;
    this.seasons = seasons;
    this.announcer = announcer;
    this.config = config;
    this.loader = loader;
    this.writer = writer;
    this.journal = journal;
    this.journalError = journalError;
    this.startupProblems = List.copyOf(startupProblems);
    this.services = services;
  }

  /** Where next steps come from (questions 268). */
  void bindHelp(CommandHelp next) {
    this.help = next;
  }

  private java.util.function.Supplier<List<Message>> statusNotes = List::of;
  private java.util.function.Supplier<List<Message>> launchNotes = List::of;

  /**
   * More lines for {@code /season status}, such as the picker's and pruning's, and warnings for the
   * launch dry run, such as a preview generated on another game version (M13).
   */
  void bindNotes(
      java.util.function.Supplier<List<Message>> status,
      java.util.function.Supplier<List<Message>> launch) {
    this.statusNotes = status;
    this.launchNotes = launch;
  }

  /**
   * @param more further nodes under {@code /season}, such as the spawn and zone commands
   */
  CommandNode root(List<CommandNode> more) {
    CommandNode.Builder root = CommandNode.literal("season");
    more.forEach(root::then);
    return root.then(
            CommandNode.literal("status")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::status))
        .then(CommandNode.literal("info").permission(PERMISSION_INFO).executes(this::info))
        .then(
            CommandNode.literal("init")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(
                    CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                        .executes(this::init)))
        .then(
            CommandNode.literal("schedule")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(
                    CommandNode.literal("end")
                        .then(
                            CommandNode.argument("time", ArgumentType.greedy())
                                .executes(this::scheduleEnd)))
                .then(CommandNode.literal("show").executes(this::scheduleShow))
                .then(CommandNode.literal("clear").executes(this::scheduleClear)))
        .then(
            CommandNode.literal("players")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::players)
                .then(
                    CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                        .executes(this::players)
                        .then(
                            CommandNode.argument("which", ArgumentType.word())
                                .suggests(
                                    (source, typed) -> List.of("online", "archived", "pending"))
                                .executes(this::players)))
                .then(
                    CommandNode.argument("which", ArgumentType.word())
                        .suggests((source, typed) -> List.of("online", "archived", "pending"))
                        .executes(this::players)))
        .then(CommandNode.literal("list").permission(PERMISSION_ADMIN_SEASON).executes(this::list))
        .then(
            CommandNode.literal("end")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::end)
                .then(CommandNode.argument("options", ArgumentType.greedy()).executes(this::end)))
        .then(
            CommandNode.literal("launch")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::launch)
                .then(
                    CommandNode.argument("options", ArgumentType.greedy()).executes(this::launch)))
        .then(
            CommandNode.literal("audit")
                .permission(PERMISSION_ADMIN_CONFIG)
                .executes(this::audit)
                .then(CommandNode.argument("player", ArgumentType.word()).executes(this::audit)))
        .then(
            CommandNode.literal("firsts")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::firsts)
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument(
                                    "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                .then(
                                    CommandNode.argument("key", ArgumentType.word())
                                        .suggests((s, t) -> PAST_FIRSTS)
                                        .then(
                                            CommandNode.argument("player", ArgumentType.word())
                                                .executes(this::firstAdd)
                                                .then(
                                                    CommandNode.argument(
                                                            "time", ArgumentType.greedy())
                                                        .executes(this::firstAdd))))))
                .then(
                    CommandNode.literal("remove")
                        .then(
                            CommandNode.argument(
                                    "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                .then(
                                    CommandNode.argument("key", ArgumentType.word())
                                        .suggests((s, t) -> PAST_FIRSTS)
                                        .executes(this::firstRemove))))
                .then(
                    CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                        .executes(this::firsts)))
        .then(
            CommandNode.literal("egg")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(
                    CommandNode.literal("give")
                        .then(
                            CommandNode.argument(
                                    "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                .executes(this::eggGive)
                                .then(
                                    CommandNode.argument("player", ArgumentType.word())
                                        .executes(this::eggGive)))))
        .then(
            CommandNode.literal("archive")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(CommandNode.argument("player", ArgumentType.word()).executes(this::archive)))
        .then(
            CommandNode.literal("unarchive")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(
                    CommandNode.argument("player", ArgumentType.word())
                        .then(
                            CommandNode.argument(
                                    "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                .executes(this::unarchive)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .executes(this::unarchive)))))
        .then(
            CommandNode.literal("reprocess")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(
                    CommandNode.argument("player", ArgumentType.word())
                        .executes(this::reprocess)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .executes(this::reprocess))))
        .then(
            CommandNode.literal("decorate")
                .permission(PERMISSION_ADMIN_SEASON)
                .then(CommandNode.literal("open").executes(this::decorateOpen))
                .then(CommandNode.literal("close").executes(this::decorateClose))
                .then(CommandNode.literal("status").executes(this::decorateStatus))
                .then(
                    CommandNode.literal("deal")
                        .executes(this::decorateDeal)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .executes(this::decorateDeal)))
                .then(
                    CommandNode.literal("final")
                        .executes(this::decorateFinal)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .suggests((s, t) -> List.of(DRY_RUN))
                                .executes(this::decorateFinal)))
                .then(
                    CommandNode.literal("redeal")
                        .executes(this::decorateRedeal)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .executes(this::decorateRedeal)))
                .then(
                    CommandNode.literal("undeal")
                        .executes(this::decorateUndeal)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .executes(this::decorateUndeal))))
        .then(
            CommandNode.literal("cancel")
                .permission(PERMISSION_ADMIN_SEASON)
                .executes(this::cancel))
        .then(
            CommandNode.literal("reload")
                .permission(PERMISSION_ADMIN_CONFIG)
                .executes(this::reload))
        .then(
            CommandNode.literal("validate")
                .permission(PERMISSION_ADMIN_CONFIG)
                .executes(this::validate))
        .build();
  }

  void status(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String name = platform.name();
    source.reply(messages.get("status.header", "version", version, "platform", name));
    seasons
        .loadError()
        .ifPresent(error -> source.reply(messages.get("status.unreadable", "error", error)));
    Optional<SeasonState> state = seasons.state();
    if (state.isEmpty()) {
      source.reply(messages.get("status.no-season"));
    } else {
      SeasonState current = state.get();
      source.reply(messages.get("status.season", "season", Integer.toString(current.season())));
      source.reply(messages.get("status.phase", "phase", phase(messages, current)));
      plannedEnd(source, "status", current);
      if (current.phase() instanceof Phase.Countdown countdown) {
        Duration left = Duration.between(clock.instant(), countdown.endsAt());
        source.reply(messages.get("status.countdown", "time", HumanTime.clock(left)));
      }
      current
          .countdownInterrupted()
          .ifPresent(at ->
              source.reply(
                  messages.get(
                      "status.interrupted",
                      "time",
                      HumanTime.time(at.atZone(ZoneId.systemDefault())))));
    }
    state.ifPresent(current -> playerStatus(source, messages, current));
    if (state.isPresent()) {
      services.dragon().status().forEach(source::reply);
      int shortOf = services.hall().cellsShort(state.get().season());
      if (shortOf > 0 && !state.get().decorating().open()) {
        source.reply(messages.get("status.cells-short", "count", Integer.toString(shortOf)));
      }
      for (Map.Entry<String, List<String>> problem : services.dealer().problems()) {
        if (!problem.getKey().equals("short")) {
          source.reply(
              messages.get(
                  "decorate.problem." + problem.getKey(),
                  problem.getValue().toArray(String[]::new)));
        }
      }
      services
          .zones()
          .countdowns()
          .forEach((target, left) ->
              source.reply(
                  messages.get(
                      "status.unlock-countdown", "target", target, "time", HumanTime.clock(left))));
    }
    state.ifPresent(
        current -> recordsAhead(messages, current, services.players()).forEach(source::reply));
    journalStatus(source, messages);
    for (Map.Entry<String, List<ConfigProblem>> gallery :
        config.get().galleriesLeftOut().entrySet()) {
      for (ConfigProblem problem : gallery.getValue()) {
        source.reply(galleryLeftOut(messages, gallery.getKey(), problem));
      }
    }
    for (ConfigProblem problem : config.get().markersLeftOut()) {
      source.reply(markersLeftOut(messages, problem));
    }
    for (ConfigProblem problem : config.get().hallLeftOut()) {
      source.reply(hallLeftOut(messages, problem));
    }
    for (ConfigProblem problem : startupProblems) {
      source.reply(messages.get("status.config-problem", "problem", problem.describe(messages)));
    }
    statusNotes.get().forEach(source::reply);
    var gaps = platform.capabilities().gaps();
    if (gaps.isEmpty()) {
      source.reply(messages.get("status.capabilities-ok", "platform", name));
    }
    for (Capability gap : gaps) {
      source.reply(
          messages.get("status.capability-gap", "platform", name, "capability", gap.name()));
    }
    source.reply(
        switch (services.map().status()) {
          case MapPublisher.Status.NotInstalled _ -> messages.get("status.map-none");
          case MapPublisher.Status.Waiting _ ->
              messages.get("status.map-waiting", "map", services.map().name());
          case MapPublisher.Status.Published published ->
              messages.get(
                  "status.map-published",
                  "map",
                  services.map().name(),
                  "markers",
                  Integer.toString(published.markers()),
                  "maps",
                  Integer.toString(published.maps()));
        });
  }

  void info(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<SeasonState> state = seasons.state();
    if (state.isEmpty()) {
      source.reply(messages.get("info.no-season"));
      source.reply(messages.get("info.idle", "usage", "<season>"));
      return;
    }
    SeasonState current = state.get();
    source.reply(messages.get("info.season", "season", Integer.toString(current.season())));
    source.reply(messages.get("info.phase", "phase", phase(messages, current)));
    plannedEnd(source, "info", current);
    if (source.player().isPresent()) {
      Optional<HallService.CellRef> cell =
          services.hall().cellOf(source.player().get(), current.season());
      source.reply(
          cell.map(ref ->
                  messages.get("info.cell", "cell", ref.cell().id(), "gallery", ref.gallery().id()))
              .orElseGet(() -> messages.get("info.no-cell")));
      archiveStatus(source.player().get(), current).ifPresent(source::reply);
    }
    // What's coming, as the join message and the dashboard say it (1.8.0).
    List<com.petepeterepeat.seasons.core.zone.Upcoming.Moment> coming =
        services.zones().upcoming().stream()
            .filter(m -> m.kind() != com.petepeterepeat.seasons.core.zone.Upcoming.Kind.END)
            .toList();
    if (!coming.isEmpty()) {
      source.reply(messages.get("coming.header"));
      coming.forEach(m -> source.reply(services.zones().say(m)));
    }
  }

  /**
   * "Your archive status" (questions 174): waiting to be archived into a season that ended, or the
   * last season they are archived into; nothing if they never were.
   */
  private Optional<Message> archiveStatus(PlayerId player, SeasonState current) {
    Optional<PlayerRecord> record = services.players().find(player);
    if (LoginPlan.decide(record, true, current, services.roster().returning(player))
        instanceof LoginPlan.Plan.Archive waiting) {
      return Optional.of(
          messages().get("info.archive-waiting", "season", Integer.toString(waiting.season())));
    }
    return record
        .filter(r -> r.archivedThrough() > 0)
        .map(r -> messages().get("info.archived", "season", Integer.toString(r.archivedThrough())));
  }

  /** How many entries {@code /season audit} shows. */
  static final int AUDIT_LINES = 10;

  private static final java.time.format.DateTimeFormatter AUDIT_TIME =
      java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");

  /** {@code /season audit [player]}: the last entries of the audit log (questions 173). */
  void audit(CommandSource source, Arguments arguments) {
    Optional<String> player = arguments.optionalString("player");
    var _ =
        services
            .audit()
            .recent(player, AUDIT_LINES)
            .whenComplete((entries, failure) ->
                platform.scheduler().runGlobal(() -> showAudit(source, player, entries, failure)));
  }

  private void showAudit(
      CommandSource source,
      Optional<String> player,
      java.util.@org.jspecify.annotations.Nullable List<AuditLog.Entry> entries,
      @org.jspecify.annotations.Nullable Throwable failure) {
    Messages messages = messages();
    if (failure != null || entries == null) {
      LOG.error("Can't read the audit log", failure);
      source.reply(messages.get("audit.failed", "error", String.valueOf(failure)));
      return;
    }
    if (entries.isEmpty()) {
      source.reply(
          player
              .map(name -> messages.get("audit.none-player", "name", name))
              .orElseGet(() -> messages.get("audit.none")));
      return;
    }
    String count = Integer.toString(entries.size());
    source.reply(
        player
            .map(name -> messages.get("audit.header-player", "count", count, "name", name))
            .orElseGet(() -> messages.get("audit.header", "count", count)));
    for (AuditLog.Entry entry : entries) {
      source.reply(
          messages.get(
              "audit.line",
              "time",
              AUDIT_TIME.format(entry.time().atZone(ZoneId.systemDefault())),
              "actor",
              entry.actor(),
              "action",
              entry.action(),
              "target",
              entry.target(),
              "result",
              entry.result(),
              "details",
              entry.details()));
    }
  }

  /** The firsts an admin may record for a past season, such as the dragon slayer for its plinth. */
  static final List<String> PAST_FIRSTS =
      List.of(FirstsTracker.DRAGON, FirstsTracker.NETHER, FirstsTracker.END);

  /** {@code /season firsts [season]}: a season's firsts, oldest first; this one's by default. */
  void firsts(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<SeasonState> current = seasons.state();
    int number =
        arguments.values().containsKey("season")
            ? arguments.integer("season")
            : current.map(SeasonState::season).orElse(0);
    List<SeasonFirst> firsts = current.map(s -> s.firsts(number)).orElse(List.of());
    String which = Integer.toString(number);
    if (firsts.isEmpty()) {
      source.reply(messages.get("firsts.none", "season", which));
    } else {
      source.reply(messages.get("firsts.header", "season", which));
    }
    for (SeasonFirst first : firsts) {
      source.reply(
          messages.get(
              "firsts.line",
              "name",
              first.name(),
              "what",
              Messages.plain(FirstsTracker.what(messages, first)),
              "time",
              HumanTime.time(first.at().atZone(ZoneId.systemDefault()))));
    }
    // Once the Intermission has worked them out, the season's awards.
    current
        .flatMap(s -> s.awards(number))
        .ifPresent(awards -> Awards.lines(messages, awards).forEach(source::reply));
  }

  /**
   * {@code /season egg give <season> [player]} (1.8.4): a new dragon egg named for the season, to
   * its recorded slayer or another player.
   */
  void eggGive(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    int season = arguments.integer("season");
    String number = Integer.toString(season);
    Optional<String> typed = arguments.optionalString("player").map(String::strip);
    Optional<PlayerId> to = Optional.empty();
    Optional<String> toName = Optional.empty();
    if (typed.isPresent()) {
      to = playerNamed(typed.get());
      if (to.isEmpty()) {
        source.reply(messages.get("dragon.give.unknown-player", "name", typed.get()));
        return;
      }
      PlayerId id = to.get();
      toName =
          Optional.of(
              platform
                  .players()
                  .find(id)
                  .map(PlayerRef::name)
                  .or(() -> platform.players().knownName(id))
                  .orElse(typed.get()));
    }
    var _ =
        services
            .dragon()
            .giveAgain(season, to, toName, actor(source))
            .thenAcceptAsync(
                result -> {
                  switch (result) {
                    case com.petepeterepeat.seasons.core.dragon.Dragon.GiveResult.Refused r ->
                        source.reply(messages.get("dragon.give." + r.key(), "season", number));
                    case com.petepeterepeat.seasons.core.dragon.Dragon.GiveResult.Given g ->
                        source.reply(
                            messages.get(
                                g.inHand() ? "dragon.give.given" : "dragon.give.returned",
                                "name",
                                g.name(),
                                "season",
                                number,
                                "slayer",
                                g.slayer()));
                  }
                },
                serverThread())
            .exceptionally(failure -> {
              source.reply(messages.get("dragon.give.failed", "error", String.valueOf(failure)));
              return null;
            });
  }

  /**
   * {@code /season firsts add <season> <dragon|nether|end> <player> [time]}: records a first of a
   * season played before Seasons saw it, such as its dragon slayer, so its museum egg plinth shows
   * the egg. Refused for the season in progress, which records its own.
   */
  void firstAdd(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<SeasonState> current = seasons.state();
    int season = arguments.integer("season");
    String key = arguments.string("key");
    if (current.isEmpty()) {
      source.reply(messages.get("season.none"));
      return;
    }
    if (season >= current.get().season()) {
      source.reply(
          messages.get("firsts.past-only", "season", Integer.toString(current.get().season())));
      return;
    }
    if (!PAST_FIRSTS.contains(key)) {
      source.reply(messages.get("firsts.bad-key", "keys", String.join(", ", PAST_FIRSTS)));
      return;
    }
    String typed = arguments.string("player");
    Optional<PlayerId> player = playerNamed(typed);
    if (player.isEmpty()) {
      source.reply(messages.get("firsts.unknown-player", "name", typed));
      return;
    }
    java.time.Instant at = clock.instant();
    Optional<String> time = arguments.optionalString("time").map(String::strip);
    if (time.isPresent() && !time.get().isEmpty()) {
      try {
        at = parseWhen(time.get());
      } catch (java.time.DateTimeException | IllegalArgumentException e) {
        source.reply(messages.get("firsts.bad-time", "time", time.get()));
        return;
      }
    }
    String name =
        platform
            .players()
            .find(player.get())
            .map(PlayerRef::name)
            .or(() -> platform.players().knownName(player.get()))
            .orElse(typed);
    seasons.removeFirst(season, key);
    seasons.addFirst(new SeasonFirst(season, key, "", player.get(), name, at));
    services.audit().record(actor(source), "first-add", "season-" + season, "ok", key + " " + name);
    LOG.info("Season {}'s first {} recorded as {} by {}", season, key, name, actor(source));
    String what =
        Messages.plain(
            FirstsTracker.what(messages, new SeasonFirst(season, key, "", player.get(), name, at)));
    source.reply(
        messages.get(
            "firsts.added", "season", Integer.toString(season), "name", name, "what", what));
    // The season's egg plinth and board show it.
    seasons.afterSave(() -> services.museum().seasonEnded(season));
  }

  /** {@code /season firsts remove <season> <key>}: forgets a past season's first. */
  void firstRemove(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<SeasonState> current = seasons.state();
    int season = arguments.integer("season");
    String key = arguments.string("key");
    if (current.isEmpty()) {
      source.reply(messages.get("season.none"));
      return;
    }
    if (season >= current.get().season()) {
      source.reply(
          messages.get("firsts.past-only", "season", Integer.toString(current.get().season())));
      return;
    }
    if (current.get().firsts(season).stream().noneMatch(f -> f.key().equals(key))) {
      source.reply(messages.get("firsts.no-first", "season", Integer.toString(season), "key", key));
      return;
    }
    seasons.removeFirst(season, key);
    services.audit().record(actor(source), "first-remove", "season-" + season, "ok", key);
    source.reply(messages.get("firsts.removed", "season", Integer.toString(season), "key", key));
    seasons.afterSave(() -> services.museum().seasonEnded(season));
  }

  /** A player by name, online or remembered, or by UUID. */
  private Optional<PlayerId> playerNamed(String typed) {
    try {
      return Optional.of(new PlayerId(java.util.UUID.fromString(typed)));
    } catch (IllegalArgumentException notUuid) {
      return platform
          .players()
          .findByName(typed)
          .map(PlayerRef::id)
          .or(() -> platform.players().knownByName(typed));
    }
  }

  /** A date ({@code 2025-06-01}) or an ISO time with its zone. */
  private static java.time.Instant parseWhen(String text) {
    if (text.length() == 10) {
      return java.time.LocalDate.parse(text).atStartOfDay(ZoneId.systemDefault()).toInstant();
    }
    return com.petepeterepeat.seasons.core.config.ZonedTimes.parse(text).toInstant();
  }

  /** A gallery left out at startup, for /season status and admins as they join. */
  static Message galleryLeftOut(Messages messages, String gallery, ConfigProblem problem) {
    return messages.get(
        "status.gallery-left-out", "gallery", gallery, "problem", problem.describe(messages));
  }

  /** hall.yml left out at startup, for /season status and admins as they join. */
  static Message hallLeftOut(Messages messages, ConfigProblem problem) {
    return messages.get("status.hall-left-out", "problem", problem.describe(messages));
  }

  /** markers.yml left out at startup, for /season status and admins as they join. */
  static Message markersLeftOut(Messages messages, ConfigProblem problem) {
    return messages.get("status.markers-left-out", "problem", problem.describe(messages));
  }

  void decorateOpen(CommandSource source, Arguments arguments) {
    switch (services.hall().open()) {
      case HallService.OpenResult.Opened opened ->
          source.reply(
              opened.owners() == 1
                  ? messages().get("decorate.opened-one", "season", season())
                  : messages()
                      .get(
                          "decorate.opened",
                          "season",
                          season(),
                          "count",
                          Integer.toString(opened.owners())));
      case HallService.OpenResult.Ranking ranking ->
          source.reply(
              messages().get("decorate.opened-ranking", "season", season(), "by", ranking.by()));
      case HallService.OpenResult.Dealing dealing ->
          source.reply(messages().get("decorate.opened-dealing", "season", season()));
      case HallService.OpenResult.Refused refused -> {
        source.reply(messages().get(refused.messageKey(), "season", season()));
        if (refused.messageKey().equals("decorate.already-open")) {
          offerDeal(source);
        }
      }
    }
  }

  /** Offers a deal when anyone is waiting for a cell and the window is open (1.8.2). */
  private void offerDeal(CommandSource source) {
    services
        .dealer()
        .status()
        .filter(s -> s.open() && !s.waiting().isEmpty() && !s.dealing())
        .ifPresent(s ->
            source.reply(
                messages()
                    .get(
                        "decorate.deal-offer",
                        "since",
                        s.openedAt()
                            .map(at -> HumanTime.time(at.atZone(ZoneId.systemDefault())))
                            .orElse("?"),
                        "count",
                        Integer.toString(s.waiting().size()))));
  }

  /** {@code /season decorate status} (1.8.2). */
  void decorateStatus(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<Dealer.Status> found = services.dealer().status();
    if (found.isEmpty()) {
      source.reply(messages.get("decorate.refused", "season", season()));
      return;
    }
    Dealer.Status s = found.get();
    String season = Integer.toString(s.season());
    source.reply(messages.get("decorate.status.header", "season", season));
    if (s.open()) {
      source.reply(
          messages.get(
              "decorate.status.open",
              "since",
              s.openedAt()
                  .map(at -> HumanTime.time(at.atZone(ZoneId.systemDefault())))
                  .orElse("?")));
    } else {
      source.reply(
          messages.get(
              "decorate.status.shut",
              "how",
              messages.text("decorate.opens." + dashed(s.opens().name()))));
    }
    String assignment = dashed(s.assignment().name());
    source.reply(
        messages.get(
            s.assignment() == SeasonsConfig.CellAssignment.RANKED
                ? "decorate.status.cells-ranked"
                : "decorate.status.cells",
            "assignment",
            assignment,
            "by",
            s.rankBy(),
            "owned",
            Integer.toString(s.owned()),
            "free",
            Integer.toString(s.free())));
    if (s.toLayOut() > 0) {
      source.reply(
          messages.get("decorate.status.lay-out", "count", Integer.toString(s.toLayOut())));
    }
    if (s.tooSmall() > 0) {
      source.reply(
          messages.get("decorate.status.too-small", "count", Integer.toString(s.tooSmall())));
    }
    if (s.dealing()) {
      source.reply(messages.get("decorate.status.dealing"));
    }
    if (s.dealtByItself() > 0) {
      source.reply(
          messages.get("decorate.status.dealt", "count", Integer.toString(s.dealtByItself())));
    }
    if (s.finalStarted()) {
      source.reply(messages.get("decorate.status.final-started"));
    } else if (s.finalAt().isPresent()) {
      Duration left = Duration.between(clock.instant(), s.finalAt().get());
      source.reply(
          messages.get(
              "decorate.status.final-at",
              "time",
              HumanTime.time(s.finalAt().get().atZone(ZoneId.systemDefault())),
              "left",
              HumanTime.roughly(messages, left)));
    } else if (!s.late().isEmpty()
        || config.get().config().decorating().finalStarts()
            == SeasonsConfig.FinalStarts.BEFORE_END) {
      source.reply(messages.get("decorate.status.final-unplanned"));
    }
    if (!s.late().isEmpty()) {
      source.reply(
          messages.get(
              "decorate.status.late",
              "count",
              Integer.toString(s.late().size()),
              "names",
              String.join(", ", s.late())));
    }
    if (s.waiting().isEmpty()) {
      source.reply(messages.get("decorate.status.all-placed"));
    } else {
      source.reply(
          messages.get(
              s.open() ? "decorate.status.waiting" : "decorate.status.waiting-shut",
              "count",
              Integer.toString(s.waiting().size()),
              "names",
              String.join(", ", s.waiting())));
    }
    for (Map.Entry<String, List<String>> problem : services.dealer().problems()) {
      if (!problem.getKey().equals("will-lay-out")) {
        source.reply(
            messages.get(
                "decorate.problem." + problem.getKey(), problem.getValue().toArray(String[]::new)));
      }
    }
  }

  private static String dashed(String constant) {
    return constant.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
  }

  /** The flags of a decorate command, or empty having said which one isn't known. */
  private Optional<Flags.Parsed.Ok> decorateFlags(
      CommandSource source, Arguments arguments, Set<String> known) {
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), known);
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages().get("decorate.unknown-flag", "flag", unknown.word()));
      return Optional.empty();
    }
    return Optional.of((Flags.Parsed.Ok) parsed);
  }

  /** {@code /season decorate deal [--dry-run]} (1.8.2). */
  void decorateDeal(CommandSource source, Arguments arguments) {
    Optional<Flags.Parsed.Ok> flags = decorateFlags(source, arguments, Set.of(DRY_RUN, LATE));
    if (flags.isEmpty()) {
      return;
    }
    boolean dryRun = flags.get().has(DRY_RUN);
    boolean late = flags.get().has(LATE);
    if (!dryRun
        && services.dealer().needsPreparing(seasons.state().map(SeasonState::season).orElse(0))) {
      source.reply(messages().get("decorate.deal.laying-out"));
    }
    var _ =
        services
            .dealer()
            .deal(actor(source), dryRun, late)
            .thenAcceptAsync(outcome -> replyDeal(source, outcome), serverThread());
  }

  /** {@code /season decorate final [--dry-run]} (1.8.4). */
  void decorateFinal(CommandSource source, Arguments arguments) {
    Optional<Flags.Parsed.Ok> flags = decorateFlags(source, arguments, Set.of(DRY_RUN));
    if (flags.isEmpty()) {
      return;
    }
    var _ =
        services
            .dealer()
            .startFinal(actor(source), flags.get().has(DRY_RUN))
            .thenAcceptAsync(outcome -> replyDeal(source, outcome), serverThread());
  }

  /** {@code /season decorate undeal [--all] [--dry-run]} (1.8.2). */
  void decorateUndeal(CommandSource source, Arguments arguments) {
    Optional<Flags.Parsed.Ok> flags = decorateFlags(source, arguments, Set.of(DRY_RUN, ALL));
    if (flags.isEmpty()) {
      return;
    }
    var _ =
        services
            .dealer()
            .undeal(actor(source), flags.get().has(ALL), flags.get().has(DRY_RUN))
            .thenAcceptAsync(outcome -> replyDeal(source, outcome), serverThread());
  }

  /** {@code /season decorate redeal [--dry-run]} (1.8.2). */
  void decorateRedeal(CommandSource source, Arguments arguments) {
    Optional<Flags.Parsed.Ok> flags = decorateFlags(source, arguments, Set.of(DRY_RUN));
    if (flags.isEmpty()) {
      return;
    }
    boolean dryRun = flags.get().has(DRY_RUN);
    var _ =
        services
            .dealer()
            .redeal(actor(source), dryRun)
            .thenAcceptAsync(
                outcomes -> {
                  outcomes.forEach(outcome -> replyDeal(source, outcome));
                  if (dryRun && !(outcomes.getFirst() instanceof Dealer.Outcome.Refused)) {
                    source.reply(messages().get("decorate.redeal.then"));
                  }
                },
                serverThread());
  }

  private java.util.concurrent.Executor serverThread() {
    return platform.scheduler()::runGlobal;
  }

  private void replyDeal(CommandSource source, Dealer.Outcome outcome) {
    Messages messages = messages();
    switch (outcome) {
      case Dealer.Outcome.Refused refused ->
          source.reply(messages.get("decorate." + refused.key(), "season", season()));
      case Dealer.Outcome.Said said ->
          source.reply(messages.get("decorate." + said.key(), "season", season()));
      case Dealer.Outcome.Dealt dealt -> {
        if (dealt.cells().isEmpty()) {
          source.reply(messages.get("decorate.deal.none"));
          return;
        }
        source.reply(
            messages.get(
                dealt.dryRun() ? "decorate.deal.would" : "decorate.deal.done",
                "count",
                Integer.toString(dealt.cells().size())));
        for (Map.Entry<PlayerId, HallService.CellRef> each : dealt.cells()) {
          source.reply(
              messages.get(
                  "decorate.deal.line",
                  "name",
                  services.hall().nameOf(each.getKey()),
                  "cell",
                  each.getValue().key()));
        }
        if (dealt.dryRun()
            && services.hall().assignment(seasons.state().map(SeasonState::season).orElse(0))
                == SeasonsConfig.CellAssignment.RANDOM) {
          source.reply(messages.get("decorate.deal.random"));
        }
      }
      case Dealer.Outcome.TakenBack back -> {
        source.reply(
            messages.get(
                back.dryRun() ? "decorate.undeal.would" : "decorate.undeal.done",
                "count",
                Integer.toString(back.taken().size())));
        for (Dealer.Dealt d : back.taken()) {
          source.reply(
              messages.get(
                  "decorate.undeal.line",
                  "cell",
                  d.cell(),
                  "name",
                  services.hall().nameOf(d.player())));
        }
        back.kept()
            .forEach((cell, why) ->
                source.reply(
                    messages.get(
                        "decorate.undeal.kept",
                        "cell",
                        cell,
                        "why",
                        messages.text("decorate.kept." + why))));
      }
    }
  }

  void decorateClose(CommandSource source, Arguments arguments) {
    source.reply(
        messages()
            .get(
                services.hall().close() ? "decorate.closed" : "decorate.not-open",
                "season",
                season()));
  }

  void init(CommandSource source, Arguments arguments) {
    int season = arguments.integer("season");
    Transition transition = seasons.init(season);
    reply(source, transition, "init.done");
    if (transition instanceof Transition.Changed) {
      LOG.info("Season {} recorded as the season in progress by {}", season, actor(source));
      help.after(source, "season.init");
      // Everyone online now is playing the season init recorded.
      services.login().ifPresent(login -> login.markPlaying(platform.players().online()));
    }
  }

  void scheduleEnd(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    ZonedDateTime at;
    try {
      at = ZonedTimes.parse(arguments.string("time"));
    } catch (IllegalArgumentException e) {
      source.reply(messages.get("schedule.invalid-time", "error", String.valueOf(e.getMessage())));
      return;
    }
    if (!at.toInstant().isAfter(clock.instant())) {
      source.reply(messages.get("schedule.past"));
      return;
    }
    Transition transition = seasons.scheduleEnd(at);
    if (transition instanceof Transition.Refused refused) {
      refuse(source, refused);
      return;
    }
    // Every change is audited (A65).
    services
        .audit()
        .record(actor(source), "schedule-set", "season-" + season(), "ok", at.toString());
    String key =
        config.get().config().schedule().autoEnd() ? "schedule.done-auto" : "schedule.done";
    source.reply(
        messages.get(
            key,
            "season",
            season(),
            "time",
            HumanTime.time(at),
            "utc",
            HumanTime.time(at, ZoneOffset.UTC)));
    if (Duration.between(clock.instant(), at.toInstant()).compareTo(Duration.ofDays(7)) < 0) {
      source.reply(messages.get("schedule.soon"));
    }
  }

  void scheduleShow(CommandSource source, Arguments arguments) {
    Optional<SeasonState> state = seasons.state();
    if (state.isEmpty()) {
      source.reply(messages().get("season.none"));
      return;
    }
    plannedEnd(source, "status", state.get());
  }

  void scheduleClear(CommandSource source, Arguments arguments) {
    Transition transition = seasons.clearPlannedEnd();
    if (transition instanceof Transition.Refused refused) {
      refuse(source, refused);
      return;
    }
    services.audit().record(actor(source), "schedule-clear", "season-" + season(), "ok", "");
    source.reply(messages().get("schedule.cleared", "season", season()));
  }

  /**
   * {@code /season players [season] [online|archived|pending]}: each player's record for a season,
   * the one on record by default (questions 269).
   */
  void players(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<SeasonState> state = seasons.state();
    if (state.isEmpty()) {
      source.reply(messages.get("season.none"));
      return;
    }
    int season =
        arguments.values().containsKey("season")
            ? arguments.integer("season")
            : state.get().season();
    Optional<String> which = arguments.optionalString("which");
    if (which.isPresent() && !List.of("online", "archived", "pending").contains(which.get())) {
      source.reply(messages.get("players.which"));
      return;
    }
    java.util.Set<PlayerId> online = new java.util.HashSet<>();
    platform.players().online().forEach(p -> online.add(p.id()));
    List<PlayerRecord> records =
        services.players().all().stream()
            .sorted(java.util.Comparator.comparing(PlayerRecord::lastName))
            .toList();
    int shown = 0;
    for (PlayerRecord record : records) {
      boolean played = record.seasons().containsKey(season);
      boolean archived = record.archivedThrough() >= season;
      boolean keep =
          switch (which.orElse("")) {
            case "online" -> online.contains(record.id());
            case "archived" -> archived;
            case "pending" -> played && !archived;
            default -> true;
          };
      if (!keep) {
        continue;
      }
      shown++;
      String playedText =
          record.seasons().isEmpty()
              ? messages.text("players.none-played")
              : messages.text(
                  record.seasons().size() == 1 ? "players.played-one" : "players.played",
                  "seasons",
                  String.join(
                      ", ",
                      record.seasons().keySet().stream().sorted().map(String::valueOf).toList()));
      String status =
          archived
              ? messages.text("players.archived", "season", Integer.toString(season))
              : played
                  ? messages.text("players.pending")
                  : messages.text("players.not-played", "season", Integer.toString(season));
      String cell =
          services
              .hall()
              .cellOf(record.id(), season)
              .map(ref -> messages.text("players.cell", "cell", ref.key()))
              .orElseGet(() -> messages.text("players.no-cell"));
      source.reply(
          messages.get(
              "players.line",
              "name",
              record.lastName(),
              "played",
              playedText,
              "status",
              status,
              "cell",
              cell));
    }
    if (shown == 0) {
      source.reply(messages.get("players.none"));
    }
  }

  /** {@code /season list}: every season with a file or a gallery. */
  void list(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    java.util.TreeSet<Integer> numbers = new java.util.TreeSet<>(config.get().seasons().keySet());
    seasons.state().ifPresent(s -> numbers.add(s.season()));
    config.get().allGalleries().forEach(g -> numbers.add(g.season()));
    if (numbers.isEmpty()) {
      source.reply(messages.get("season.none"));
      return;
    }
    for (int number : numbers) {
      String record =
          seasons
              .state()
              .filter(s -> s.season() == number)
              .map(s -> messages.text("seasons.on-record", "phase", phase(messages, s.phase())))
              .orElse("");
      String spawn =
          config
              .get()
              .season(number)
              .flatMap(f -> f.spawn())
              .map(at ->
                  messages.text(
                      "seasons.spawn", "at", at.blockX() + ", " + at.blockY() + ", " + at.blockZ()))
              .orElseGet(() -> messages.text("seasons.no-spawn"));
      List<String> galleries =
          config.get().allGalleries().stream()
              .filter(g -> g.season() == number)
              .map(g -> g.id())
              .toList();
      String galleryText =
          galleries.isEmpty()
              ? messages.text("seasons.no-galleries")
              : messages.text("seasons.galleries", "galleries", String.join(", ", galleries));
      long archived =
          services.players().all().stream()
              .filter(r -> r.archivedThrough() >= number && r.seasons().containsKey(number))
              .count();
      source.reply(
          messages.get(
              "seasons.line",
              "season",
              Integer.toString(number),
              "record",
              record,
              "spawn",
              spawn,
              "galleries",
              galleryText,
              "archived",
              Long.toString(archived)));
    }
  }

  void end(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), Set.of(DRY_RUN, NOW));
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages.get("end.unknown-flag", "flag", unknown.word()));
      return;
    }
    Flags.Parsed.Ok flags = (Flags.Parsed.Ok) parsed;
    if (flags.has(DRY_RUN)) {
      dryRun(source, flags.has(NOW));
      return;
    }
    int online = platform.players().online().size();
    Transition transition = seasons.end(flags.has(NOW));
    if (transition instanceof Transition.Refused refused) {
      refuse(source, refused);
      return;
    } else if (flags.has(NOW)) {
      source.reply(messages.get("end.now", "season", season(), "count", Integer.toString(online)));
      LOG.info(
          "Season {} ending now, started by {}: archiving {} online {}",
          season(),
          actor(source),
          online,
          online == 1 ? "player" : "players");
    } else {
      LOG.info(
          "Season {} end countdown started by {}: it ends in {}",
          season(),
          actor(source),
          HumanTime.duration(messages, config.get().config().schedule().endCountdown()));
    }
    help.after(source, "season.end");
  }

  void launch(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), Set.of(DRY_RUN));
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages.get("launch.unknown-flag", "flag", unknown.word()));
      return;
    }
    if (((Flags.Parsed.Ok) parsed).has(DRY_RUN)) {
      launchDryRun(source);
      return;
    }
    if (seasons.launch() instanceof Transition.Refused refused) {
      refuse(source, refused);
    }
  }

  void archive(CommandSource source, Arguments arguments) {
    archiveNow(source, arguments.string("player"));
  }

  private void archiveNow(CommandSource source, String name) {
    Messages messages = messages();
    if (services.login().isEmpty() || seasons.state().isEmpty()) {
      source.reply(messages.get("archive.unavailable"));
      return;
    }
    Optional<PlayerRef> player = platform.players().findByName(name);
    if (player.isEmpty()) {
      source.reply(messages.get("archive.offline", "name", name));
      return;
    }
    PlayerRef online = player.get();
    LoginPlan.Plan plan =
        LoginPlan.decide(
            services.players().find(online.id()),
            true,
            seasons.state().get(),
            services.roster().returning(online.id()));
    if (!(plan instanceof LoginPlan.Plan.Archive target)) {
      source.reply(messages.get("archive.nothing", "name", online.name()));
      return;
    }
    String season = Integer.toString(target.season());
    var _ =
        services
            .login()
            .get()
            .archiveAndMove(online.id(), target)
            .whenComplete((outcome, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      Messages now = messages();
                      if (failure != null) {
                        source.reply(
                            now.get(
                                "archive.failed",
                                "name",
                                online.name(),
                                "season",
                                season,
                                "reason",
                                String.valueOf(failure.getMessage())));
                        return;
                      }
                      source.reply(
                          switch (outcome) {
                            case Archiver.Outcome.Archived a ->
                                now.get(
                                    "archive.archived", "name", online.name(), "season", season);
                            case Archiver.Outcome.AlreadyArchived a ->
                                now.get("archive.nothing", "name", online.name());
                            case Archiver.Outcome.Offline o ->
                                now.get("archive.offline", "name", online.name());
                            case Archiver.Outcome.Busy b ->
                                now.get("archive.busy", "name", online.name());
                            case Archiver.Outcome.Failed f ->
                                now.get(
                                    "archive.failed",
                                    "name",
                                    online.name(),
                                    "season",
                                    season,
                                    "reason",
                                    f.reason());
                          });
                    }));
  }

  void unarchive(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String name = arguments.string("player");
    int season = arguments.integer("season");
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), Set.of(FORCE));
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages.get("unarchive.unknown-flag", "flag", unknown.word()));
      return;
    }
    boolean force = ((Flags.Parsed.Ok) parsed).has(FORCE);
    if (services.unarchiver().isEmpty()) {
      source.reply(messages.get("archive.unavailable"));
      return;
    }
    Optional<PlayerRef> player = platform.players().findByName(name);
    if (player.isEmpty()) {
      source.reply(messages.get("unarchive.offline", "name", name));
      return;
    }
    PlayerRef online = player.get();
    String number = Integer.toString(season);
    String actor = actor(source);
    var _ =
        services
            .unarchiver()
            .get()
            .unarchive(online, season, force, actor)
            .whenComplete((outcome, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      Messages now = messages();
                      if (failure != null) {
                        source.reply(
                            now.get(
                                "unarchive.failed",
                                "name",
                                online.name(),
                                "season",
                                number,
                                "reason",
                                String.valueOf(failure.getMessage())));
                        return;
                      }
                      source.reply(
                          switch (outcome) {
                            case Unarchiver.Outcome.Restored r ->
                                r.displacedFile().isEmpty()
                                    ? now.get(
                                        "unarchive.done", "name", online.name(), "season", number)
                                    : now.get(
                                        "unarchive.done-displaced",
                                        "name",
                                        online.name(),
                                        "season",
                                        number,
                                        "count",
                                        Integer.toString(r.displacedItems()),
                                        "file",
                                        r.displacedFile().get().getFileName().toString());
                            case Unarchiver.Outcome.Offline o ->
                                now.get("unarchive.offline", "name", online.name());
                            case Unarchiver.Outcome.NoArchive n ->
                                now.get(
                                    "unarchive.no-archive",
                                    "name",
                                    online.name(),
                                    "season",
                                    number);
                            case Unarchiver.Outcome.NotEmpty n ->
                                now.get("unarchive.not-empty", "name", online.name());
                            case Unarchiver.Outcome.Imported i ->
                                now.get(
                                    "unarchive.imported", "name", online.name(), "season", number);
                            case Unarchiver.Outcome.Busy b ->
                                now.get("archive.busy", "name", online.name());
                            case Unarchiver.Outcome.Failed f ->
                                now.get(
                                    "unarchive.failed",
                                    "name",
                                    online.name(),
                                    "season",
                                    number,
                                    "reason",
                                    f.reason());
                          });
                    }));
  }

  void reprocess(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String name = arguments.string("player");
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), Set.of(RESTART));
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages.get("reprocess.unknown-flag", "flag", unknown.word()));
      return;
    }
    if (services.recovery().isEmpty()) {
      source.reply(messages.get("archive.unavailable"));
      return;
    }
    Optional<PlayerId> id =
        platform
            .players()
            .findByName(name)
            .map(PlayerRef::id)
            .or(() ->
                services.players().all().stream()
                    .filter(record -> record.lastName().equalsIgnoreCase(name))
                    .map(PlayerRecord::id)
                    .findFirst());
    JournalRecovery recovery = services.recovery().get();
    if (id.isEmpty() || recovery.open(id.get()).isEmpty()) {
      source.reply(messages.get("reprocess.nothing", "name", name));
      return;
    }
    if (platform.players().find(id.get()).isEmpty()) {
      source.reply(
          messages.get(
              "reprocess.offline",
              "name",
              name,
              "count",
              Integer.toString(recovery.open(id.get()).size())));
      return;
    }
    if (((Flags.Parsed.Ok) parsed).has(RESTART) && services.archiver().isPresent()) {
      restart(source, name, id.get());
      return;
    }
    var _ =
        recovery
            .retry(id.get())
            .whenComplete((finished, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      int left = recovery.open(id.get()).size();
                      if (failure != null || left > 0) {
                        String reason =
                            failure != null
                                ? String.valueOf(failure.getMessage())
                                : recovery.failures().entrySet().stream()
                                    .filter(e -> e.getKey().player().equals(id))
                                    .map(Map.Entry::getValue)
                                    .findFirst()
                                    .orElse("see the server log");
                        source.reply(
                            messages()
                                .get(
                                    "reprocess.failed",
                                    "name",
                                    name,
                                    "count",
                                    Integer.toString(left),
                                    "reason",
                                    reason));
                      } else {
                        source.reply(
                            messages()
                                .get(
                                    "reprocess.done",
                                    "name",
                                    name,
                                    "count",
                                    Integer.toString(finished)));
                      }
                    }));
  }

  /**
   * {@code /season reprocess <player> --restart}: puts back a stuck archive, then archives the
   * player afresh (security review H2).
   */
  private void restart(CommandSource source, String name, PlayerId player) {
    var _ =
        services
            .archiver()
            .orElseThrow()
            .restart(player)
            .whenComplete((seasons, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      Messages now = messages();
                      if (failure != null) {
                        source.reply(
                            now.get(
                                "reprocess.failed",
                                "name",
                                name,
                                "count",
                                "1",
                                "reason",
                                String.valueOf(failure.getMessage())));
                        return;
                      }
                      if (seasons.isEmpty()) {
                        source.reply(now.get("reprocess.restart-empty", "name", name));
                        return;
                      }
                      services
                          .audit()
                          .record(
                              actor(source),
                              "reprocess",
                              name,
                              "restarted",
                              "Season(s) " + seasons.get() + " put back; archiving afresh");
                      source.reply(
                          now.get(
                              "reprocess.restarted",
                              "name",
                              name,
                              "seasons",
                              seasons.get().stream()
                                  .map(String::valueOf)
                                  .collect(java.util.stream.Collectors.joining(", "))));
                      archiveNow(source, name);
                    }));
  }

  void cancel(CommandSource source, Arguments arguments) {
    if (seasons.cancel() instanceof Transition.Refused refused) {
      refuse(source, refused);
    } else {
      LOG.info("Season {}'s end countdown cancelled by {}", season(), actor(source));
    }
  }

  void reload(CommandSource source, Arguments arguments) {
    var _ =
        writer
            .submit(loader::load)
            .whenComplete((result, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      if (failure != null || result.snapshot().isEmpty()) {
                        reloadFailed(source, failure, result);
                        return;
                      }
                      ConfigSnapshot snapshot = result.snapshot().get();
                      config.set(snapshot);
                      seasons.reloaded(snapshot);
                      LOG.info("Config reloaded by {}", actor(source));
                      result.warnings().forEach(warning -> LOG.warn("{}", warning));
                      source.reply(messages().get("config.reloaded"));
                      for (String warning : result.warnings()) {
                        source.reply(messages().get("config.warning", "warning", warning));
                      }
                      for (Map.Entry<String, List<String>> problem : services.dealer().problems()) {
                        if (!problem.getKey().equals("will-lay-out")) {
                          source.reply(
                              messages()
                                  .get(
                                      "decorate.problem." + problem.getKey(),
                                      problem.getValue().toArray(String[]::new)));
                        }
                      }
                    }));
  }

  void validate(CommandSource source, Arguments arguments) {
    var _ =
        writer
            .submit(loader::load)
            .whenComplete((result, failure) ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      if (failure != null) {
                        LOG.error("/season validate failed", failure);
                      }
                      if (failure == null && result.snapshot().isPresent()) {
                        source.reply(messages().get("config.valid"));
                      } else {
                        source.reply(messages().get("config.invalid"));
                        if (result != null) {
                          problems(source, result.problems());
                        }
                      }
                    }));
  }

  /**
   * A failed reload goes to whoever ran it, to the other online config admins and to the server
   * log, each problem with its file, line or path, and message.
   */
  private void reloadFailed(
      CommandSource source, @Nullable Throwable failure, ConfigLoader.@Nullable Result result) {
    Messages messages = messages();
    List<Message> details = new ArrayList<>();
    if (failure != null) {
      LOG.error("/season reload failed", failure);
      details.add(
          messages.get("config.reload-error", "error", String.valueOf(failure.getMessage())));
    } else if (result != null) {
      for (ConfigProblem problem : result.problems()) {
        details.add(messages.get(problem.messageKey(), problem.placeholders()));
      }
    }
    source.reply(messages.get("config.reload-failed"));
    details.forEach(source::reply);

    String name =
        source
            .player()
            .flatMap(id -> platform.players().find(id))
            .map(PlayerRef::name)
            .orElse(messages.text("config.console-name"));
    List<Message> lines = new ArrayList<>();
    lines.add(messages.get("config.reload-failed-by", "name", name));
    lines.addAll(details);
    announcer.admins(PERMISSION_ADMIN_CONFIG, source.player(), lines);
  }

  private void dryRun(CommandSource source, boolean now) {
    Messages messages = messages();
    Duration countdown = now ? Duration.ZERO : config.get().config().schedule().endCountdown();
    Transition would =
        SeasonMachine.apply(seasons.state(), new SeasonEvent.End(countdown), clock.instant());
    if (would instanceof Transition.Refused refused) {
      source.reply(
          messages.get(
              "end.dry-run.refused",
              "reason",
              messages.text(refused.messageKey(), "season", season())));
      return;
    }
    if (config.get().anyGalleryLeftOut()) {
      source.reply(
          messages.get(
              "end.dry-run.refused",
              "reason",
              messages.text("end.galleries-left-out", "season", season())));
    }
    source.reply(messages.get("end.dry-run.header", "season", season()));
    if (now) {
      source.reply(messages.get("end.dry-run.now"));
    } else {
      source.reply(
          messages.get("end.dry-run.countdown", "when", HumanTime.duration(messages, countdown)));
    }
    List<String> names =
        platform.players().online().stream().map(PlayerRef::name).sorted().toList();
    if (names.isEmpty()) {
      source.reply(messages.get("end.dry-run.no-players"));
    } else {
      source.reply(
          messages.get(
              "end.dry-run.players",
              "count",
              Integer.toString(names.size()),
              "names",
              String.join(", ", names)));
    }
    hallDryRun(source, messages);
    if (!Museum.hasEggPlinth(
        services.hall().galleries(), seasons.state().map(SeasonState::season).orElse(0))) {
      source.reply(messages.get("end.dry-run.no-egg-plinth", "season", season()));
    }
    spawnDryRun(source, messages);
    source.reply(messages.get("end.dry-run.next", "season", season()));
  }

  /** How many cells are left for the players who earned one and have none. */
  private void hallDryRun(CommandSource source, Messages messages) {
    int current = seasons.state().map(SeasonState::season).orElse(0);
    int free = services.hall().dealable(current, services.hall().layoutOn()).size();
    int without = services.hall().withoutCell(current).size();
    for (Map.Entry<String, List<String>> problem : services.dealer().problems()) {
      if (!problem.getKey().equals("short")) {
        source.reply(
            messages.get(
                "decorate.problem." + problem.getKey(), problem.getValue().toArray(String[]::new)));
      }
    }
    if (free >= without) {
      source.reply(
          messages.get(
              "hof.dry-run.cells",
              "free",
              Integer.toString(free),
              "season",
              season(),
              "players",
              Integer.toString(without)));
    } else {
      source.reply(
          messages.get(
              "hof.dry-run.shortfall",
              "free",
              Integer.toString(free),
              "season",
              season(),
              "players",
              Integer.toString(without),
              "short",
              Integer.toString(without - free)));
    }
  }

  /**
   * A next spawn inside one of the next season's zones, which launch would refuse, or beyond the
   * strongholds' reach, which it wouldn't.
   */
  private void spawnDryRun(CommandSource source, Messages messages) {
    int next = seasons.state().map(SeasonState::season).orElse(0) + 1;
    Optional<SeasonFile> file = config.get().season(next);
    Optional<Position> far = file.flatMap(SeasonFile::spawn).filter(SeasonFile::beyondStrongholds);
    if (far.isPresent()) {
      Position spawn = far.get();
      source.reply(
          messages.get(
              "end.dry-run.spawn-far",
              "next",
              Integer.toString(next),
              "x",
              Integer.toString(spawn.blockX()),
              "y",
              Integer.toString(spawn.blockY()),
              "z",
              Integer.toString(spawn.blockZ()),
              "distance",
              Long.toString(SeasonFile.distanceFromOrigin(spawn))));
    }
    Optional<Position> inHall = file.flatMap(SeasonFile::spawn).filter(config.get()::inHall);
    if (inHall.isPresent()) {
      Position spawn = inHall.get();
      source.reply(
          messages.get(
              "end.dry-run.spawn-in-hall",
              "next",
              Integer.toString(next),
              "x",
              Integer.toString(spawn.blockX()),
              "y",
              Integer.toString(spawn.blockY()),
              "z",
              Integer.toString(spawn.blockZ())));
    }
    Optional<Zone> holding = file.flatMap(SeasonFile::zoneHoldingSpawn);
    if (holding.isEmpty()) {
      return;
    }
    Position spawn = file.get().spawn().orElseThrow();
    source.reply(
        messages.get(
            "end.dry-run.spawn-in-zone",
            "next",
            Integer.toString(next),
            "x",
            Integer.toString(spawn.blockX()),
            "y",
            Integer.toString(spawn.blockY()),
            "z",
            Integer.toString(spawn.blockZ()),
            "zone",
            holding.get().id()));
  }

  private void launchDryRun(CommandSource source) {
    Messages messages = messages();
    Optional<String> refusal = seasons.launchRefusal();
    String next = seasons.state().map(s -> Integer.toString(s.season() + 1)).orElse("?");
    if (refusal.isPresent()) {
      source.reply(
          messages.get(
              "launch.dry-run.refused",
              "reason",
              messages.text(refusal.get(), "season", season(), "next", next)));
      return;
    }
    Position spawn =
        config.get().season(Integer.parseInt(next)).flatMap(file -> file.spawn()).orElseThrow();
    source.reply(messages.get("launch.dry-run.header", "season", next));
    source.reply(
        messages.get(
            "launch.dry-run.players",
            "count",
            Integer.toString(platform.players().online().size()),
            "x",
            Integer.toString(spawn.blockX()),
            "y",
            Integer.toString(spawn.blockY()),
            "z",
            Integer.toString(spawn.blockZ()),
            "dimension",
            spawn.dimension()));
    launchNotes.get().forEach(source::reply);
    help.after(source, "season.launch.dry-run");
  }

  /**
   * Records archived beyond the season on record, which archiving would skip, as after season.json
   * alone was reset by hand (questions 284).
   */
  static List<com.petepeterepeat.seasons.core.message.Message> recordsAhead(
      Messages messages, SeasonState state, PlayerStore players) {
    int done = LoginPlan.isBetweenSeasons(state.phase()) ? state.season() : state.season() - 1;
    return players.all().stream()
        .filter(r -> r.archivedThrough() > done)
        .map(r ->
            messages.get(
                "records.ahead",
                "name",
                r.lastName(),
                "through",
                Integer.toString(r.archivedThrough()),
                "season",
                Integer.toString(state.season())))
        .toList();
  }

  /** The players line for the last finished season, and the season's furthest block. */
  private void playerStatus(CommandSource source, Messages messages, SeasonState state) {
    int finished = LoginPlan.isBetweenSeasons(state.phase()) ? state.season() : state.season() - 1;
    if (finished >= 1
        && (state.launchedAt().isPresent() || LoginPlan.isBetweenSeasons(state.phase()))) {
      long archived =
          services.players().all().stream().filter(r -> r.archivedThrough() >= finished).count();
      long waiting =
          services.players().all().stream()
              .filter(r -> r.archivedThrough() < finished && r.played(finished))
              .count();
      source.reply(
          messages.get(
              "status.players",
              "archived",
              Long.toString(archived),
              "season",
              Integer.toString(finished),
              "waiting",
              Long.toString(waiting)));
    }
    if (state.launchedAt().isPresent() && !LoginPlan.isBetweenSeasons(state.phase())) {
      source.reply(
          messages.get("status.pets", "count", Long.toString(services.petsWaiting().getAsLong())));
    }
    if (!LoginPlan.isBetweenSeasons(state.phase())) {
      Optional<FurthestTracker.SeasonBest> best = services.furthest().seasonBest(state.season());
      if (best.isEmpty()) {
        source.reply(messages.get("status.no-furthest"));
      } else {
        Position at = best.get().best().at();
        source.reply(
            messages.get(
                "status.furthest",
                "distance",
                Long.toString(best.get().best().distance()),
                "name",
                best.get().name(),
                "x",
                Integer.toString(at.blockX()),
                "z",
                Integer.toString(at.blockZ())));
      }
    }
    services
        .recovery()
        .ifPresent(recovery ->
            recovery
                .failures()
                .forEach((operation, reason) ->
                    source.reply(
                        messages.get(
                            "status.recovery-failed",
                            "name",
                            operation
                                .player()
                                .flatMap(id -> services.players().find(id))
                                .map(PlayerRecord::lastName)
                                .orElse("?"),
                            "season",
                            Integer.toString(operation.season()),
                            "reason",
                            reason))));
  }

  private String actor(CommandSource source) {
    return source
        .player()
        .flatMap(id -> platform.players().find(id))
        .map(PlayerRef::name)
        .orElse(messages().text("config.console-name"));
  }

  private void plannedEnd(CommandSource source, String prefix, SeasonState state) {
    Messages messages = messages();
    if (state.plannedEnd().isEmpty()) {
      source.reply(messages.get(prefix + ".no-planned-end"));
      return;
    }
    ZonedDateTime end = state.plannedEnd().get();
    source.reply(
        messages.get(
            prefix + ".planned-end",
            "time",
            HumanTime.time(end, ZoneId.systemDefault()),
            "utc",
            HumanTime.time(end, ZoneOffset.UTC)));
  }

  private void journalStatus(CommandSource source, Messages messages) {
    if (journal.isEmpty()) {
      source.reply(
          messages.get("status.journal-unavailable", "error", journalError.orElse("not opened")));
      return;
    }
    JournalHealth health = journal.get().health();
    int pending = JournalRecovery.openOperations(journal.get().entries()).size();
    source.reply(
        messages.get(
            "status.journal",
            "entries",
            Integer.toString(health.entries()),
            "sequence",
            Long.toString(health.lastSequence()),
            "pending",
            Integer.toString(pending)));
    if (health.damagedLines() > 0) {
      source.reply(
          messages.get("status.journal-damaged", "count", Integer.toString(health.damagedLines())));
    }
    health
        .lastError()
        .ifPresent(error -> source.reply(messages.get("status.journal-error", "error", error)));
  }

  private void problems(CommandSource source, List<ConfigProblem> problems) {
    Messages messages = messages();
    for (ConfigProblem problem : problems) {
      source.reply(messages.get(problem.messageKey(), problem.placeholders()));
    }
  }

  private void reply(CommandSource source, Transition transition, String doneKey) {
    if (transition instanceof Transition.Refused refused) {
      refuse(source, refused);
    } else {
      source.reply(messages().get(doneKey, "season", season()));
    }
  }

  private void refuse(CommandSource source, Transition.Refused refused) {
    String next = seasons.state().map(s -> Integer.toString(s.season() + 1)).orElse("?");
    source.reply(messages().get(refused.messageKey(), "season", season(), "next", next));
  }

  /**
   * The phase as {@code /season status} and {@code /season info} say it, with free play or final
   * decorating after the Open stage (1.8.4).
   */
  private String phase(Messages messages, SeasonState current) {
    String said = phase(messages, current.phase());
    if (config.get().config().decorating().lateCells() == SeasonsConfig.LateCells.FINAL
        && current.phase() instanceof Phase.Active active
        && active.stage() == Stage.OPEN) {
      return said
          + messages.text(
              current.decorating().finalStarted() ? "phase.final-decorating" : "phase.free-play");
    }
    return said;
  }

  static String phase(Messages messages, Phase phase) {
    String key =
        switch (phase) {
          case Phase.Active active ->
              active.stage() == Stage.FRONTIER ? "phase.active-frontier" : "phase.active-open";
          case Phase.Countdown countdown -> "phase.ending-countdown";
          case Phase.Archiving archiving -> "phase.ending-archiving";
          case Phase.Intermission intermission -> "phase.intermission";
        };
    return messages.text(key);
  }

  private String season() {
    return seasons.state().map(s -> Integer.toString(s.season())).orElse("?");
  }

  private Messages messages() {
    return config.get().messages();
  }
}
