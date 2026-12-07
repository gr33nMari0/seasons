// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.petepeterepeat.seasons.api.RecapView;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.SeasonCard;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.season.Awards;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * History in game (M12): recaps opened as books at the Intermission and by {@code /season recap},
 * {@code /season history} and {@code /season records}, rebuilding a summary, and Seasons bundles.
 * Recaps are visible to everyone unless their player keeps them private ({@code /web recap
 * private}); admins see every one.
 */
public final class HistoryService {
  private static final Logger LOG = SeasonsLog.get();

  /** Who may run {@code /season recap}, history and records. */
  public static final String PERMISSION_RECAP = "seasons.recap";

  /** Who may write and check Seasons bundles. */
  public static final String PERMISSION_EXPORT = "seasons.admin.export";

  /** A recap opens a moment after joining, so it isn't lost among the join messages. */
  static final Duration OPEN_DELAY = Duration.ofSeconds(4);

  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ROOT);

  private final Platform platform;
  private final ConfigHolder config;
  private final Summaries summaries;
  private final PlayerStore players;
  private final Supplier<Optional<SeasonState>> state;
  private final Announcer announcer;
  private final AuditLog audit;
  private final SerialWriter writer;
  private final Clock clock;
  private final String version;
  private final String adminPermission;

  public HistoryService(
      Platform platform,
      ConfigHolder config,
      Summaries summaries,
      PlayerStore players,
      Supplier<Optional<SeasonState>> state,
      Announcer announcer,
      AuditLog audit,
      SerialWriter writer,
      Clock clock,
      String version,
      String adminPermission) {
    this.platform = platform;
    this.config = config;
    this.summaries = summaries;
    this.players = players;
    this.state = state;
    this.announcer = announcer;
    this.audit = audit;
    this.writer = writer;
    this.clock = clock;
    this.version = version;
    this.adminPermission = adminPermission;
  }

  private Messages messages() {
    return config.get().messages();
  }

  // Recaps

  /** Every summary, with each player's privacy as it is now. */
  public List<SeasonFigures> figures() {
    Map<PlayerId, PlayerRecord> records = new HashMap<>();
    players.all().forEach(r -> records.put(r.id(), r));
    List<SeasonFigures> out = new ArrayList<>();
    for (SeasonFigures season : summaries.all()) {
      out.add(withPrivacy(season, records));
    }
    return out;
  }

  private static SeasonFigures withPrivacy(
      SeasonFigures season, Map<PlayerId, PlayerRecord> records) {
    return new SeasonFigures(
        season.season(),
        season.firstSeen(),
        season.lastSeen(),
        season.slayer(),
        season.dragonAt(),
        season.firsts(),
        season.awards(),
        season.totals(),
        season.ranked(),
        season.players().stream()
            .map(p -> {
              Optional<PlayerRecord> r =
                  Optional.ofNullable(records.get(new PlayerId(p.player().id())));
              return p.withPrivacy(
                  r.map(PlayerRecord::leaderboardHidden).orElse(false),
                  r.map(PlayerRecord::recapHidden).orElse(false));
            })
            .toList(),
        season.written());
  }

  /** A player's recap of a season, with their privacy now. */
  public Optional<Recaps.Recap> recap(UUID player, int season) {
    List<SeasonFigures> all = figures();
    return all.stream()
        .filter(s -> s.season() == season)
        .findFirst()
        .flatMap(s -> Recaps.of(s, all, player, messages()));
  }

  /** The API's view of a recap. */
  public Optional<RecapView> recapView(UUID player, int season) {
    return recap(player, season).map(Recaps.Recap::view);
  }

  /** The line a season card gets from its owner's recap, if there's anything to say. */
  public Optional<Message> cardLine(PlayerId player, int season) {
    return recap(player.uuid(), season).flatMap(r -> Recaps.cardLine(r, messages()));
  }

  /**
   * A season's recaps are ready: told in chat and on Discord, and each online player's opened.
   * Server thread.
   */
  public void ready(int season) {
    Messages messages = messages();
    String number = Integer.toString(season);
    if (config.get().config().recaps().announce()) {
      announcer.broadcast("recap.ready", "season", number);
      announcer.discord(List.of(messages.get("recap.ready-discord", "season", number)));
    }
    if (!config.get().config().recaps().openBook()) {
      return;
    }
    Set<UUID> opened = new HashSet<>();
    for (PlayerRef online : platform.players().online()) {
      if (open(online.id(), season)) {
        opened.add(online.id().uuid());
      }
    }
    if (!opened.isEmpty()) {
      var _ = summaries.markOpened(season, opened);
    }
  }

  /**
   * A player joined: during the Intermission, their recap of the season just ended opens once, if
   * it didn't for them already. Server thread.
   */
  public void joined(PlayerRef player) {
    Optional<SeasonState> now = state.get();
    if (now.isEmpty()
        || !(now.get().phase() instanceof Phase.Intermission)
        || !config.get().config().recaps().openBook()) {
      return;
    }
    int season = now.get().season();
    if (summaries.get(season).flatMap(s -> s.player(player.id().uuid())).isEmpty()) {
      return;
    }
    var _ =
        summaries
            .opened(season)
            .thenAccept(opened -> {
              if (opened.contains(player.id().uuid())) {
                return;
              }
              platform
                  .scheduler()
                  .runGlobalLater(
                      OPEN_DELAY,
                      () -> {
                        if (platform.players().find(player.id()).isPresent()
                            && open(player.id(), season)) {
                          var _ = summaries.markOpened(season, Set.of(player.id().uuid()));
                        }
                      });
            });
  }

  /** Opens a player's own recap as a book; false if they have none. */
  private boolean open(PlayerId player, int season) {
    Optional<Recaps.Recap> recap = recap(player.uuid(), season);
    if (recap.isEmpty()) {
      return false;
    }
    book(player, recap.get());
    return true;
  }

  private void book(PlayerId viewer, Recaps.Recap recap) {
    Messages messages = messages();
    platform
        .players()
        .openBook(
            viewer,
            messages.get(
                "card.title",
                "name",
                recap.view().player().name(),
                "season",
                Integer.toString(recap.view().season())),
            messages.get("card.author"),
            Recaps.pages(recap, messages));
  }

  // Commands

  /** The nodes under {@code /season}. */
  public List<CommandNode> nodes() {
    return List.of(
        CommandNode.literal("recap")
            .permission(PERMISSION_RECAP)
            .executes(this::recapCommand)
            .then(
                CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                    .executes(this::recapCommand)
                    .then(
                        CommandNode.argument("player", ArgumentType.word())
                            .executes(this::recapCommand)))
            .build(),
        CommandNode.literal("history").permission(PERMISSION_RECAP).executes(this::history).build(),
        CommandNode.literal("records").permission(PERMISSION_RECAP).executes(this::records).build(),
        CommandNode.literal("summary")
            .permission(adminPermission)
            .then(
                CommandNode.literal("rebuild")
                    .then(
                        CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                            .executes(this::rebuild)))
            .build(),
        CommandNode.literal("export")
            .permission(PERMISSION_EXPORT)
            .then(
                CommandNode.literal("verify")
                    .then(CommandNode.argument("name", ArgumentType.word()).executes(this::verify)))
            .then(
                CommandNode.argument("which", ArgumentType.word())
                    .suggests((source, typed) -> {
                      List<String> out = new ArrayList<>();
                      out.add("all");
                      summaries.all().forEach(s -> out.add(Integer.toString(s.season())));
                      return out;
                    })
                    .executes(this::export))
            .build());
  }

  void recapCommand(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    Optional<String> named = arguments.optionalString("player");
    OptionalInt season =
        arguments.values().containsKey("season")
            ? OptionalInt.of(arguments.integer("season"))
            : OptionalInt.empty();
    Optional<PlayerId> who;
    String name;
    if (named.isPresent()) {
      Optional<PlayerRecord> record =
          players.all().stream()
              .filter(r ->
                  r.lastName().equalsIgnoreCase(named.get())
                      || r.id().uuid().toString().equalsIgnoreCase(named.get()))
              .findFirst();
      who = record.map(PlayerRecord::id);
      name = record.map(PlayerRecord::lastName).orElse(named.get());
    } else {
      who = source.player();
      name = who.flatMap(id -> platform.players().find(id)).map(PlayerRef::name).orElse("");
    }
    if (who.isEmpty()) {
      source.reply(
          named.isPresent()
              ? messages.get(
                  "recap.no-player",
                  "season",
                  season.isPresent() ? Integer.toString(season.getAsInt()) : "?",
                  "name",
                  name)
              : messages.get("recap.console"));
      return;
    }
    PlayerId player = who.get();
    int which;
    if (season.isPresent()) {
      which = season.getAsInt();
    } else {
      Optional<SeasonFigures> latest =
          summaries.all().stream()
              .filter(s -> s.player(player.uuid()).isPresent())
              .reduce((a, b) -> b);
      if (latest.isEmpty()) {
        source.reply(messages.get("recap.none-yet"));
        return;
      }
      which = latest.get().season();
    }
    Optional<Recaps.Recap> recap = recap(player.uuid(), which);
    String number = Integer.toString(which);
    if (recap.isEmpty()) {
      source.reply(
          source.player().equals(Optional.of(player))
              ? messages.get("recap.none", "season", number)
              : messages.get("recap.no-player", "season", number, "name", name));
      return;
    }
    boolean own = source.player().equals(Optional.of(player));
    boolean admin =
        source.player().map(id -> platform.permissions().has(id, adminPermission)).orElse(true);
    if (!own && !admin && recap.get().view().hidden()) {
      source.reply(messages.get("recap.private", "name", recap.get().view().player().name()));
      return;
    }
    if (source.player().isPresent()) {
      book(source.player().get(), recap.get());
    } else {
      for (RecapView.Card card : recap.get().view().cards()) {
        source.reply(new Message("<text>", Map.of("text", card.text())));
      }
    }
  }

  void history(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    List<SeasonFigures> all = figures();
    if (all.isEmpty()) {
      source.reply(messages.get("history.none"));
      return;
    }
    source.reply(messages.get("history.header"));
    for (SeasonFigures season : all) {
      String dragon =
          season
              .slayer()
              .flatMap(s ->
                  season
                      .dragonAt()
                      .map(at ->
                          messages.text(
                              "history.dragon",
                              "day",
                              Long.toString(
                                  Math.max(
                                      1, Duration.between(season.firstSeen(), at).toDays() + 1)),
                              "name",
                              s.name())))
              .orElse("");
      source.reply(
          messages.get(
              "history.line",
              "season",
              Integer.toString(season.season()),
              "from",
              day(season.firstSeen()),
              "to",
              day(season.lastSeen()),
              "players",
              Integer.toString(season.players().size()),
              "firsts",
              Integer.toString(season.firsts().size()),
              "dragon",
              dragon));
      List<String> awards = new ArrayList<>();
      for (SeasonFigures.Award award : season.awards()) {
        awards.add(
            Awards.name(messages, award.id())
                + ": "
                + String.join(
                    ", ",
                    award.winners().stream()
                        .map(com.petepeterepeat.seasons.api.PlayerName::name)
                        .toList()));
      }
      if (!awards.isEmpty()) {
        source.reply(messages.get("history.awards", "awards", String.join(" · ", awards)));
      }
    }
  }

  void records(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    List<SeasonFigures> all = figures();
    List<Message> lines = new ArrayList<>();
    for (String figure : Recaps.PLACINGS) {
      long best = 0;
      String who = "";
      int when = 0;
      for (SeasonFigures season : all) {
        for (SeasonFigures.PlayerFigures p : season.players()) {
          if (p.imported() || p.leaderboardHidden()) {
            continue;
          }
          if (p.figure(figure) > best) {
            best = p.figure(figure);
            who = p.player().name();
            when = season.season();
          }
        }
      }
      if (best > 0) {
        lines.add(
            messages.get(
                "history.record",
                "figure",
                capital(Recaps.figureName(messages, figure)),
                "value",
                Recaps.value(messages, figure, best),
                "name",
                who,
                "season",
                Integer.toString(when)));
      }
    }
    if (lines.isEmpty()) {
      source.reply(messages.get("history.records-none"));
      return;
    }
    source.reply(messages.get("history.records-header"));
    lines.forEach(source::reply);
  }

  void rebuild(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    int season = arguments.integer("season");
    String number = Integer.toString(season);
    if (!summaries.finished().contains(season)) {
      source.reply(messages.get("summary.not-finished", "season", number));
      return;
    }
    var _ =
        summaries
            .rebuild(season)
            .whenComplete((figures, failure) -> {
              if (failure instanceof IllegalStateException) {
                source.reply(messages.get("summary.busy", "season", number));
              } else if (failure != null) {
                source.reply(
                    messages.get(
                        "summary.failed",
                        "season",
                        number,
                        "error",
                        String.valueOf(failure.getMessage())));
              } else {
                audit.record(actor(source), "summary-rebuild", "season-" + number, "ok", "");
                source.reply(
                    messages.get(
                        "summary.rebuilt",
                        "season",
                        number,
                        "players",
                        Integer.toString(figures.players().size())));
              }
            });
  }

  /** Where bundles are written: {@code plugins/Seasons/exports}. */
  public Path exports() {
    return platform.storage().configDirectory().resolve("exports");
  }

  void export(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String which = arguments.string("which").toLowerCase(Locale.ROOT);
    OptionalInt season;
    if (which.equals("all")) {
      season = OptionalInt.empty();
    } else {
      try {
        season = OptionalInt.of(Integer.parseInt(which));
      } catch (NumberFormatException e) {
        source.reply(messages.get("export.unknown-season", "season", which));
        return;
      }
      if (summaries.finished().stream().noneMatch(s -> s == season.getAsInt())
          && summaries.get(season.getAsInt()).isEmpty()) {
        source.reply(messages.get("export.unknown-season", "season", which));
        return;
      }
    }
    Map<String, Integer> galleries = new HashMap<>();
    for (Gallery gallery : config.get().allGalleries()) {
      galleries.put("galleries/" + gallery.id() + ".yml", gallery.season());
    }
    java.time.Instant now = clock.instant();
    String stamp =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
            .format(now.atZone(ZoneId.systemDefault()));
    String file =
        "seasons-" + (season.isPresent() ? "s" + season.getAsInt() : "all") + "-" + stamp + ".zip";
    Path out = exports().resolve(file);
    Path root = platform.storage().worldDataDirectory();
    source.reply(
        messages.get(
            "export.started",
            "which",
            season.isPresent()
                ? messages.text("export.season", "season", Integer.toString(season.getAsInt()))
                : messages.text("export.all")));
    String actor = actor(source);
    var _ =
        writer
            .submit(() -> Bundles.write(root, out, season, galleries, version, now))
            .whenCompleteAsync(
                (written, failure) -> {
                  if (failure != null) {
                    LOG.error("Can't write the Seasons bundle {}", file, failure);
                    source.reply(
                        messages.get(
                            "export.failed", "error", String.valueOf(failure.getMessage())));
                    return;
                  }
                  audit.record(actor, "export", file, "ok", written.files() + " files");
                  source.reply(
                      messages.get(
                          "export.done",
                          "file",
                          "plugins/Seasons/exports/" + file,
                          "name",
                          file,
                          "files",
                          Integer.toString(written.files()),
                          "size",
                          size(written.bytes())));
                },
                platform.scheduler()::runGlobal);
  }

  void verify(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String name = arguments.string("name");
    Optional<Path> bundle = Bundles.named(exports(), name);
    if (bundle.isEmpty()) {
      source.reply(messages.get("export.missing", "name", name, "dir", "plugins/Seasons/exports"));
      return;
    }
    var _ =
        writer
            .submit(() -> {
              try {
                return Bundles.verify(bundle.get());
              } catch (java.io.IOException e) {
                return new Bundles.Check(0, List.of(String.valueOf(e.getMessage())));
              }
            })
            .whenCompleteAsync(
                (check, failure) -> {
                  String shown = bundle.get().getFileName().toString();
                  if (failure != null || !check.whole()) {
                    List<String> problems =
                        failure != null
                            ? List.of(String.valueOf(failure.getMessage()))
                            : check.problems();
                    source.reply(
                        messages.get(
                            "export.broken",
                            "name",
                            shown,
                            "problems",
                            String.join("; ", problems.subList(0, Math.min(5, problems.size())))));
                    return;
                  }
                  source.reply(
                      messages.get(
                          "export.verified",
                          "name",
                          shown,
                          "files",
                          Integer.toString(check.files())));
                },
                platform.scheduler()::runGlobal);
  }

  private String actor(CommandSource source) {
    return source
        .player()
        .flatMap(id -> platform.players().find(id))
        .map(PlayerRef::name)
        .orElse(messages().text("config.console-name"));
  }

  private static String day(java.time.Instant at) {
    return DAY.format(LocalDate.ofInstant(at, ZoneId.systemDefault()));
  }

  private static String capital(String text) {
    return text.isEmpty()
        ? text
        : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
  }

  private static String size(long bytes) {
    if (bytes < 1024 * 1024) {
      return SeasonCard.group(Math.max(1, bytes / 1024)) + " KB";
    }
    return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
  }
}
