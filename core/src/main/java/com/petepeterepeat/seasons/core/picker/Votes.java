// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.VoteView;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.Durations;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.config.ZonedTimes;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.HumanTime;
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
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Group votes (M13): {@code end} (on dates), {@code homecoming}, {@code spawn} (the season picker)
 * and {@code custom}, each with a quorum, a deadline, and anonymous or open ballots. Players vote
 * in game or on the dashboard. A passed vote offers its command to an admin, one click to run; it
 * never runs it, so the season's end stays manual. Kept in {@code data/votes.json}.
 */
public final class Votes {
  private static final Logger LOG = SeasonsLog.get();

  /** Start, close and cancel votes. */
  public static final String PERMISSION_RUN = "seasons.vote.run";

  /** Vote, in game and on the dashboard. */
  public static final String PERMISSION_VOTE = "seasons.vote";

  /** Closed votes kept to show. */
  static final int KEPT = 10;

  /** When players are told a vote is closing. */
  static final Duration CLOSING = Duration.ofMinutes(10);

  /** The kinds of vote. */
  public enum Kind {
    END,
    HOMECOMING,
    SPAWN,
    CUSTOM;

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    static Optional<Kind> of(String id) {
      for (Kind k : values()) {
        if (k.id().equals(id.toLowerCase(Locale.ROOT))) {
          return Optional.of(k);
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A vote.
   *
   * @param ballots each voter's choice, by voter (alts vote through their main account)
   * @param names each voter's name, for open ballots
   */
  public record Vote(
      String id,
      Kind kind,
      String question,
      List<String> options,
      int quorum,
      Instant deadline,
      boolean anonymous,
      String by,
      Instant opened,
      Map<UUID, String> ballots,
      Map<UUID, String> names,
      Optional<Instant> closed,
      boolean warned) {
    public Vote {
      options = List.copyOf(options);
      ballots = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(ballots));
      names = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(names));
    }

    Vote with(UUID voter, String name, String option) {
      Map<UUID, String> b = new LinkedHashMap<>(ballots);
      Map<UUID, String> n = new LinkedHashMap<>(names);
      b.put(voter, option);
      n.put(voter, name);
      return new Vote(
          id, kind, question, options, quorum, deadline, anonymous, by, opened, b, n, closed,
          warned);
    }

    Vote closedAt(Instant at) {
      return new Vote(
          id,
          kind,
          question,
          options,
          quorum,
          deadline,
          anonymous,
          by,
          opened,
          ballots,
          names,
          Optional.of(at),
          warned);
    }

    Vote asWarned() {
      return new Vote(
          id, kind, question, options, quorum, deadline, anonymous, by, opened, ballots, names,
          closed, true);
    }

    /** The count, as it stands. */
    public Tally.Outcome count() {
      return Tally.count(
          Tally.Method.ONE_VOTE, options, ballots.values().stream().map(List::of).toList());
    }

    /** Whether it passed: enough ballots, and one option ahead of the rest. */
    public boolean passed() {
      return ballots.size() >= quorum && count().winner().isPresent();
    }
  }

  private final Platform platform;
  private final ConfigHolder config;
  private final SerialWriter writer;
  private final Clock clock;
  private final AuditLog audit;
  private final Announcer announcer;
  private final PlayerStore players;
  private final Roster roster;
  private final Supplier<Optional<SeasonState>> season;
  private final Path file;
  private final Consumer<SeasonsEvent> events;
  private final List<Vote> votes = new ArrayList<>();
  private @Nullable PickerService picker;
  private @Nullable ScheduledTask ticker;
  private volatile Optional<String> dashboard = Optional.empty();

  public Votes(
      Platform platform,
      ConfigHolder config,
      SerialWriter writer,
      Clock clock,
      AuditLog audit,
      Announcer announcer,
      PlayerStore players,
      Roster roster,
      Supplier<Optional<SeasonState>> season,
      Path data,
      Consumer<SeasonsEvent> events) {
    this.platform = platform;
    this.config = config;
    this.writer = writer;
    this.clock = clock;
    this.audit = audit;
    this.announcer = announcer;
    this.players = players;
    this.roster = roster;
    this.season = season;
    this.file = data.resolve("votes.json");
    this.events = events;
  }

  /** A {@code spawn} vote is the season picker. */
  public void bindPicker(PickerService next) {
    this.picker = next;
  }

  public void dashboard(Optional<String> url) {
    dashboard = url.map(u -> u.endsWith("/") ? u.substring(0, u.length() - 1) : u);
  }

  private Messages messages() {
    return config.get().messages();
  }

  public void start() {
    if (Files.exists(file)) {
      try {
        JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        for (JsonElement e : o.getAsJsonArray("votes")) {
          votes.add(read(e.getAsJsonObject()));
        }
      } catch (IOException | RuntimeException e) {
        LOG.error("Can't read {}; votes start empty: {}", file, e.getMessage());
      }
    }
    ticker = platform.scheduler().runGlobalRepeating(Duration.ofSeconds(5), this::tick);
  }

  public void stop() {
    if (ticker != null) {
      ticker.cancel();
      ticker = null;
    }
  }

  /** Every open vote and the last few closed ones, newest last. */
  public List<Vote> all() {
    return List.copyOf(votes);
  }

  private void tick() {
    Instant now = clock.instant();
    for (Vote vote : List.copyOf(votes)) {
      if (vote.closed().isPresent()) {
        continue;
      }
      if (!now.isBefore(vote.deadline())) {
        close(vote.id(), messages().text("picker.by-timer"), false);
      } else if (!vote.warned() && !now.isBefore(vote.deadline().minus(CLOSING))) {
        replace(vote.asWarned());
        announcer.broadcast(
            "vote.closing", "id", vote.id(), "question", vote.question(), "left", "10 minutes");
      }
    }
  }

  private void replace(Vote vote) {
    for (int i = 0; i < votes.size(); i++) {
      if (votes.get(i).id().equals(vote.id())) {
        votes.set(i, vote);
      }
    }
    save();
  }

  private Optional<Vote> find(String id) {
    return votes.stream().filter(v -> v.id().equals(id)).findFirst();
  }

  private String nextId() {
    int most = 0;
    for (Vote v : votes) {
      try {
        most = Math.max(most, Integer.parseInt(v.id()));
      } catch (NumberFormatException e) {
        // Not a number.
      }
    }
    return Integer.toString(most + 1);
  }

  // Ballots

  /** A player's ballot, changeable until the vote closes. */
  public PickerService.Reply cast(PlayerId player, String id, String option) {
    Messages m = messages();
    Optional<Vote> found = find(id).filter(v -> v.closed().isEmpty());
    if (found.isEmpty()) {
      return PickerService.Reply.refused(m.get("vote.no-vote", "id", id));
    }
    boolean online = platform.players().find(player).isPresent();
    if (online && !platform.permissions().has(player, PERMISSION_VOTE)) {
      return PickerService.Reply.refused(m.get("picker.not-allowed"));
    }
    Vote vote = found.get();
    Optional<String> chosen =
        vote.options().stream().filter(o -> o.equalsIgnoreCase(option.strip())).findFirst();
    if (chosen.isEmpty()) {
      try {
        int n = Integer.parseInt(option.strip());
        if (n >= 1 && n <= vote.options().size()) {
          chosen = Optional.of(vote.options().get(n - 1));
        }
      } catch (NumberFormatException e) {
        // Not a number either.
      }
    }
    if (chosen.isEmpty()) {
      return PickerService.Reply.refused(
          m.get("vote.no-option", "options", String.join(", ", vote.options())));
    }
    PlayerId as = roster.main(player).orElse(player);
    boolean again = vote.ballots().containsKey(as.uuid());
    String name =
        platform
            .players()
            .find(as)
            .map(PlayerRef::name)
            .or(() -> players.find(as).map(PlayerRecord::lastName))
            .orElse(as.uuid().toString().substring(0, 8));
    Vote next = vote.with(as.uuid(), name, chosen.get());
    replace(next);
    audit.record(
        name,
        "vote",
        "vote " + id,
        again ? "changed" : "cast",
        vote.anonymous() ? "" : chosen.get());
    Map<String, Integer> counts = new LinkedHashMap<>();
    next.count().counts().forEach(c -> counts.put(c.choice(), c.votes()));
    events.accept(
        new SeasonsEvent.VoteCast(clock.instant(), "vote:" + id, counts, next.ballots().size()));
    return PickerService.Reply.done(
        m.get(again ? "vote.changed" : "vote.cast", "option", chosen.get(), "id", id));
  }

  // Starting and closing

  /**
   * Starts a vote. {@code end} takes times; {@code homecoming} takes {@code now} or waits such as
   * {@code 1h}; {@code custom} takes a question and options separated by {@code |}.
   */
  public PickerService.Reply start(Kind kind, String text, String by) {
    Messages m = messages();
    SeasonsConfig.Votes settings = config.get().config().votes();
    List<String> words = new ArrayList<>(Words.of(text));
    int quorum = settings.quorum();
    Duration lasts = settings.deadline();
    boolean anonymous = settings.anonymous();
    try {
      int at = words.indexOf("--quorum");
      if (at >= 0 && at + 1 < words.size()) {
        quorum = Math.max(1, Integer.parseInt(words.get(at + 1)));
        words.remove(at + 1);
        words.remove(at);
      }
      at = words.indexOf("--for");
      if (at >= 0 && at + 1 < words.size()) {
        lasts = Durations.parse(words.get(at + 1));
        words.remove(at + 1);
        words.remove(at);
      }
    } catch (IllegalArgumentException e) {
      return PickerService.Reply.refused(m.get("vote.usage"));
    }
    if (words.remove("--open")) {
      anonymous = false;
    }
    if (words.remove("--anonymous")) {
      anonymous = true;
    }
    int number = season.get().map(SeasonState::season).orElse(0);
    String question;
    List<String> options;
    switch (kind) {
      case SPAWN -> {
        PickerService running = picker;
        if (running == null) {
          return PickerService.Reply.refused(m.get("picker.not-open"));
        }
        return running.open(by, java.util.OptionalInt.empty());
      }
      case END -> {
        options = new ArrayList<>();
        for (String word : words) {
          try {
            options.add(ZonedTimes.format(ZonedTimes.parse(word)));
          } catch (IllegalArgumentException e) {
            return PickerService.Reply.refused(m.get("vote.bad-time", "time", word));
          }
        }
        question = m.text("vote.question.end", "season", Integer.toString(number));
      }
      case HOMECOMING -> {
        options = words.isEmpty() ? List.of("now", "not-yet") : List.copyOf(words);
        question = m.text("vote.question.homecoming", "season", Integer.toString(number));
      }
      case CUSTOM -> {
        String joined = String.join(" ", words);
        String[] parts = joined.split("\\|", -1);
        if (parts.length < 3) {
          return PickerService.Reply.refused(m.get("vote.usage"));
        }
        question = parts[0].strip();
        options = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
          if (!parts[i].isBlank()) {
            options.add(parts[i].strip());
          }
        }
      }
      default -> throw new IllegalStateException();
    }
    if (options.size() < 2 || question.isBlank()) {
      return PickerService.Reply.refused(m.get("vote.usage"));
    }
    Instant at = clock.instant();
    Vote vote =
        new Vote(
            nextId(),
            kind,
            question,
            options,
            quorum,
            at.plus(lasts),
            anonymous,
            by,
            at,
            Map.of(),
            Map.of(),
            Optional.empty(),
            false);
    votes.add(vote);
    trim();
    save();
    audit.record(
        by,
        "vote-start",
        "vote " + vote.id(),
        kind.id(),
        question + ": " + String.join(" | ", options));
    String deadline =
        HumanTime.time(vote.deadline().atZone(ZoneId.systemDefault()), ZoneId.systemDefault());
    announcer.broadcast(
        List.of(
            m.get("vote.started", "id", vote.id(), "question", question, "deadline", deadline)));
    for (int i = 0; i < options.size(); i++) {
      announcer.broadcast(
          List.of(
              m.get(
                  "vote.option-line",
                  "id",
                  vote.id(),
                  "n",
                  Integer.toString(i + 1),
                  "option",
                  options.get(i))));
    }
    announcer.discord(
        List.of(
            dashboard
                .map(url ->
                    m.get(
                        "vote.discord.started",
                        "question",
                        question,
                        "options",
                        String.join(", ", options),
                        "deadline",
                        deadline,
                        "link",
                        url))
                .orElseGet(() ->
                    m.get(
                        "vote.discord.started-no-link",
                        "question",
                        question,
                        "options",
                        String.join(", ", options),
                        "deadline",
                        deadline))));
    events.accept(new SeasonsEvent.PickerChanged(at, number));
    return PickerService.Reply.done(m.get("vote.start-done", "id", vote.id()));
  }

  private void trim() {
    List<Vote> closed = votes.stream().filter(v -> v.closed().isPresent()).toList();
    for (int i = 0; i < closed.size() - KEPT; i++) {
      votes.remove(closed.get(i));
    }
  }

  /**
   * Closes a vote and counts it. A passed vote offers admins its command, one click to run; it is
   * never run here. With {@code cancel}, nothing is counted.
   */
  public PickerService.Reply close(String id, String by, boolean cancel) {
    Messages m = messages();
    Optional<Vote> found = find(id).filter(v -> v.closed().isEmpty());
    if (found.isEmpty()) {
      return PickerService.Reply.refused(m.get("vote.no-vote", "id", id));
    }
    Vote vote = found.get().closedAt(clock.instant());
    replace(vote);
    if (cancel) {
      audit.record(by, "vote-cancel", "vote " + id, "cancelled", "");
      announcer.broadcast("vote.cancelled", "id", id, "question", vote.question());
      events.accept(
          new SeasonsEvent.VoteClosed(clock.instant(), "vote:" + id, Optional.empty(), false));
      return PickerService.Reply.done(
          m.get("vote.cancelled", "id", id, "question", vote.question()));
    }
    Tally.Outcome outcome = vote.count();
    String counts =
        String.join(
            ", ", outcome.counts().stream().map(c -> c.choice() + " " + c.votes()).toList());
    audit.record(by, "vote-close", "vote " + id, vote.passed() ? "passed" : "not passed", counts);
    events.accept(
        new SeasonsEvent.VoteClosed(
            clock.instant(), "vote:" + id, outcome.winner(), vote.passed()));
    if (!vote.passed()) {
      String why =
          vote.ballots().size() < vote.quorum()
              ? m.text(
                  "vote.short-of-quorum",
                  "ballots",
                  Integer.toString(vote.ballots().size()),
                  "quorum",
                  Integer.toString(vote.quorum()))
              : m.text("vote.tied");
      announcer.broadcast(
          "vote.not-passed", "question", vote.question(), "why", why, "counts", counts);
      announcer.discord(
          List.of(m.get("vote.discord.not-passed", "question", vote.question(), "why", why)));
      return PickerService.Reply.done(
          m.get("vote.not-passed", "question", vote.question(), "why", why, "counts", counts));
    }
    String winner = outcome.winner().orElseThrow();
    announcer.broadcast(
        "vote.passed", "question", vote.question(), "option", winner, "counts", counts);
    announcer.discord(
        List.of(m.get("vote.discord.passed", "question", vote.question(), "option", winner)));
    command(vote, winner)
        .ifPresent(command -> {
          announcer.admins(Votes.PERMISSION_RUN, "vote.offer", "command", command);
          audit.record("Seasons", "vote-offer", "vote " + id, "offered", command);
        });
    return PickerService.Reply.done(
        m.get("vote.passed", "question", vote.question(), "option", winner, "counts", counts));
  }

  /** What a passed vote offers an admin to run, if its kind has a command. */
  static Optional<String> command(Vote vote, String winner) {
    return switch (vote.kind()) {
      case END -> {
        // In UTC, so the click carries no '+', which a click may not hold.
        try {
          yield Optional.of(
              "/season schedule end "
                  + ZonedTimes.format(
                      ZonedTimes.parse(winner).withZoneSameInstant(java.time.ZoneOffset.UTC)));
        } catch (IllegalArgumentException e) {
          yield Optional.of("/season schedule end " + winner);
        }
      }
      case HOMECOMING -> {
        if (winner.equalsIgnoreCase("now")) {
          yield Optional.of("/season unlock homecoming --now");
        }
        try {
          Durations.parse(winner);
          yield Optional.of("/season unlock homecoming --countdown " + winner);
        } catch (IllegalArgumentException e) {
          yield Optional.empty();
        }
      }
      case SPAWN, CUSTOM -> Optional.empty();
    };
  }

  // Views

  /** The votes as a viewer sees them: open ballots name who voted, never anonymous ones. */
  public List<VoteView> views(Optional<UUID> viewer) {
    List<VoteView> out = new ArrayList<>();
    for (Vote vote : votes) {
      Tally.Outcome outcome = vote.count();
      Map<String, Integer> counts = new LinkedHashMap<>();
      outcome.counts().forEach(c -> counts.put(c.choice(), c.votes()));
      Optional<UUID> as =
          viewer.map(id -> roster.main(new PlayerId(id)).orElse(new PlayerId(id)).uuid());
      out.add(
          new VoteView(
              vote.id(),
              vote.kind().id(),
              vote.question(),
              vote.options(),
              counts,
              vote.ballots().size(),
              vote.quorum(),
              vote.deadline(),
              vote.anonymous(),
              vote.anonymous() ? List.of() : vote.names().values().stream().sorted().toList(),
              vote.closed().isPresent(),
              vote.closed().isPresent() ? outcome.winner() : Optional.empty(),
              vote.closed().isPresent() && vote.passed(),
              vote.closed().isPresent() && vote.passed()
                  ? command(vote, outcome.winner().orElseThrow())
                  : Optional.empty(),
              as.flatMap(id -> Optional.ofNullable(vote.ballots().get(id)))));
    }
    return out;
  }

  // Commands

  /** {@code /season vote}. */
  public CommandNode node() {
    return CommandNode.literal("vote")
        .permission(PERMISSION_VOTE)
        .executes(this::list)
        .then(
            CommandNode.literal("start")
                .permission(PERMISSION_RUN)
                .then(
                    CommandNode.argument("kind", ArgumentType.word())
                        .suggests((s, t) -> List.of("end", "homecoming", "spawn", "custom"))
                        .executes(this::startCommand)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .executes(this::startCommand))))
        .then(
            CommandNode.literal("close")
                .permission(PERMISSION_RUN)
                .then(
                    CommandNode.argument("id", ArgumentType.word())
                        .suggests(this::openIds)
                        .executes(this::closeCommand)))
        .then(
            CommandNode.literal("cancel")
                .permission(PERMISSION_RUN)
                .then(
                    CommandNode.argument("id", ArgumentType.word())
                        .suggests(this::openIds)
                        .executes(this::cancelCommand)))
        .then(
            CommandNode.argument("id", ArgumentType.word())
                .suggests(this::openIds)
                .then(
                    CommandNode.argument("option", ArgumentType.greedy())
                        .executes(this::castCommand)))
        .build();
  }

  private List<String> openIds(CommandSource source, String typed) {
    return votes.stream().filter(v -> v.closed().isEmpty()).map(Vote::id).toList();
  }

  void list(CommandSource source, Arguments arguments) {
    Messages m = messages();
    List<Vote> open = votes.stream().filter(v -> v.closed().isEmpty()).toList();
    if (open.isEmpty()) {
      source.reply(m.get("vote.none"));
      return;
    }
    for (Vote vote : open) {
      source.reply(
          m.get(
              "vote.list-line",
              "id",
              vote.id(),
              "question",
              vote.question(),
              "ballots",
              Integer.toString(vote.ballots().size()),
              "quorum",
              Integer.toString(vote.quorum()),
              "deadline",
              HumanTime.time(
                  vote.deadline().atZone(ZoneId.systemDefault()), ZoneId.systemDefault())));
      Tally.Outcome outcome = vote.count();
      for (int i = 0; i < vote.options().size(); i++) {
        String option = vote.options().get(i);
        source.reply(
            m.get(
                "vote.option-count",
                "id",
                vote.id(),
                "n",
                Integer.toString(i + 1),
                "option",
                option,
                "votes",
                Integer.toString(outcome.votes(option))));
      }
    }
  }

  void startCommand(CommandSource source, Arguments arguments) {
    Optional<Kind> kind = Kind.of(arguments.string("kind"));
    if (kind.isEmpty()) {
      source.reply(messages().get("vote.usage"));
      return;
    }
    source.reply(
        start(kind.get(), arguments.optionalString("options").orElse(""), by(source)).message());
  }

  void closeCommand(CommandSource source, Arguments arguments) {
    source.reply(close(arguments.string("id"), by(source), false).message());
  }

  void cancelCommand(CommandSource source, Arguments arguments) {
    source.reply(close(arguments.string("id"), by(source), true).message());
  }

  void castCommand(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = source.player();
    if (player.isEmpty()) {
      source.reply(messages().get("picker.player-only"));
      return;
    }
    source.reply(cast(player.get(), arguments.string("id"), arguments.string("option")).message());
  }

  private String by(CommandSource source) {
    return source
        .player()
        .flatMap(p -> platform.players().find(p))
        .map(PlayerRef::name)
        .orElse("console");
  }

  // Files

  private void save() {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    JsonArray list = new JsonArray();
    for (Vote v : votes) {
      list.add(write(v));
    }
    o.add("votes", list);
    byte[] bytes = o.toString().getBytes(StandardCharsets.UTF_8);
    var _ =
        writer.submit(() -> {
          Files.createDirectories(file.getParent());
          AtomicFiles.write(file, bytes);
          return Boolean.TRUE;
        });
  }

  private static JsonObject write(Vote v) {
    JsonObject o = new JsonObject();
    o.addProperty("id", v.id());
    o.addProperty("kind", v.kind().id());
    o.addProperty("question", v.question());
    JsonArray options = new JsonArray();
    v.options().forEach(options::add);
    o.add("options", options);
    o.addProperty("quorum", v.quorum());
    o.addProperty("deadline", v.deadline().toString());
    o.addProperty("anonymous", v.anonymous());
    o.addProperty("by", v.by());
    o.addProperty("opened", v.opened().toString());
    JsonArray ballots = new JsonArray();
    v.ballots()
        .forEach((voter, option) -> {
          JsonObject b = new JsonObject();
          b.addProperty("voter", voter.toString());
          b.addProperty("name", v.names().getOrDefault(voter, ""));
          b.addProperty("option", option);
          ballots.add(b);
        });
    o.add("ballots", ballots);
    v.closed().ifPresent(c -> o.addProperty("closed", c.toString()));
    o.addProperty("warned", v.warned());
    return o;
  }

  private static Vote read(JsonObject o) {
    List<String> options = new ArrayList<>();
    o.getAsJsonArray("options").forEach(e -> options.add(e.getAsString()));
    Map<UUID, String> ballots = new LinkedHashMap<>();
    Map<UUID, String> names = new LinkedHashMap<>();
    for (JsonElement e : o.getAsJsonArray("ballots")) {
      JsonObject b = e.getAsJsonObject();
      UUID voter = UUID.fromString(b.get("voter").getAsString());
      ballots.put(voter, b.get("option").getAsString());
      names.put(voter, b.has("name") ? b.get("name").getAsString() : "");
    }
    return new Vote(
        o.get("id").getAsString(),
        Kind.of(o.get("kind").getAsString()).orElse(Kind.CUSTOM),
        o.get("question").getAsString(),
        options,
        o.get("quorum").getAsInt(),
        Instant.parse(o.get("deadline").getAsString()),
        o.get("anonymous").getAsBoolean(),
        o.has("by") ? o.get("by").getAsString() : "",
        Instant.parse(o.get("opened").getAsString()),
        ballots,
        names,
        o.has("closed")
            ? Optional.of(Instant.parse(o.get("closed").getAsString()))
            : Optional.empty(),
        o.has("warned") && o.get("warned").getAsBoolean());
  }

  /** For tests: a time a person can read. */
  static String when(ZonedDateTime at) {
    return HumanTime.time(at, at.getZone());
  }
}
