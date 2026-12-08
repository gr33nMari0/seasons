// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonObject;
import com.petepeterepeat.seasons.api.SeasonsApi;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import java.io.IOException;
import java.net.BindException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurateException;

/**
 * Seasons Web while its plugin is enabled: its files, sessions, codes, limits and event streams,
 * and the HTTP server, which runs only while web.yml says so and passes its checks. Never touches
 * the game: it reads Seasons API and nothing else.
 */
final class Web implements AutoCloseable {
  private final Path folder;
  private final Path data;
  private final Logger log;
  private final Clock clock;
  private final Supplier<Optional<SeasonsApi>> api;
  private final Supplier<Optional<Routes.Health>> health;
  private final Supplier<String> motd;
  private final String version;

  private final FileWriter writer;
  private final SessionStore sessions;
  private final DeviceCodes codes;
  private final RateLimiter limiter;
  private final RateLimiter wrongCodes;
  private final Audit audit;
  private final EventHub hub;
  private final History history;
  private final Push push;
  private final Calendar calendar = Calendar.create();
  private volatile java.util.function.Consumer<String> broadcast = line -> {};
  private final java.util.concurrent.ScheduledExecutorService ticker =
      java.util.concurrent.Executors.newSingleThreadScheduledExecutor(
          Thread.ofPlatform().name("SeasonsWeb-reminders").daemon(true).factory());
  private final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();

  private final Assets assets;
  private final SelfCheck selfCheck = new SelfCheck();
  private volatile @Nullable WebServer server;
  private volatile @Nullable MapProbe probe;
  private volatile WebConfig config;
  private volatile Messages messages;
  private volatile String name = "Seasons";
  private SeasonsApi.@Nullable Subscription subscription;

  /**
   * Seasons Web's state; nothing listens until {@link #reload}.
   *
   * @param folder {@code plugins/SeasonsWeb}
   * @param data {@code <world>/seasons-web}, for sessions and the audit log
   * @param health server health, sampled on the server thread
   * @param motd the server's MOTD as plain text, for a web.yml without a name
   */
  Web(
      Path folder,
      Path data,
      Logger log,
      Clock clock,
      Supplier<Optional<SeasonsApi>> api,
      Supplier<Optional<Routes.Health>> health,
      Supplier<String> motd,
      String version) {
    this.folder = folder;
    this.data = data;
    this.log = log;
    this.clock = clock;
    this.api = api;
    this.health = health;
    this.motd = motd;
    this.version = version;
    this.writer = new FileWriter(log);
    this.sessions = new SessionStore(data.resolve("sessions.json"), writer, clock, log);
    this.codes = new DeviceCodes(clock);
    this.limiter = new RateLimiter(clock);
    this.wrongCodes = new RateLimiter(clock);
    this.audit = new Audit(data.resolve("audit"), writer, clock);
    WebSettings defaults = SettingsFile.defaults();
    this.history = new History(data.resolve("history"), writer, clock, log, defaults.history());
    this.hub = new EventHub(limits(defaults));
    this.config = ((WebConfig.Ready) WebConfig.check(enabledCopy(defaults))).config();
    this.messages = loadMessages();
    this.assets = Assets.load();
    this.push =
        new Push(folder.resolve("secrets.yml"), data.resolve("push.json"), writer, clock, log);
    push.notes(this::note);
  }

  /**
   * How a reminder or the season's news reaches players in game (M13): a plain line to everyone
   * online. Set by the plugin; nothing in tests.
   */
  void bindBroadcast(java.util.function.Consumer<String> to) {
    this.broadcast = to;
  }

  /** The notification an event makes, if it makes one (M13). */
  private Optional<Push.Note> note(String type) {
    Messages m = messages;
    return switch (type) {
      case "picker-open" ->
          Optional.of(
              new Push.Note(
                  m.get("push.picker-open.title"), m.get("push.picker-open.body"), "/pick"));
      case "homecoming" ->
          Optional.of(
              new Push.Note(m.get("push.homecoming.title"), m.get("push.homecoming.body"), "/"));
      default -> Optional.empty();
    };
  }

  /**
   * Every 30 seconds (M13): reminders of the calendar's events, in game and by notification, and a
   * notification as a vote or a round of the picker is about to close.
   */
  private void remind() {
    try {
      java.time.Instant now = clock.instant();
      Messages m = messages;
      for (Calendar.Reminder r : calendar.due(Calendar.events(config.settings().events()), now)) {
        // The title as plain text in a MiniMessage line: no tag can start in it.
        String title = r.event().title().replace("<", "‹").replace(">", "›");
        String line =
            r.before().isZero()
                ? m.text("calendar.now", "title", title)
                : m.text("calendar.soon", "title", title, "left", DurationText.format(r.before()));
        broadcast.accept(line);
        push.send(
            new Push.Note(
                r.event().title(),
                r.before().isZero()
                    ? m.text("push.event-now.body", "title", r.event().title())
                    : m.text(
                        "push.event-soon.body",
                        "title",
                        r.event().title(),
                        "left",
                        DurationText.format(r.before())),
                "/"));
      }
      if (!push.enabled()) {
        return;
      }
      Optional<SeasonsApi> seasons = api.get();
      if (seasons.isEmpty() || !ApiVersions.atLeast(seasons.get(), "1.10")) {
        return;
      }
      java.time.Instant soon = now.plus(java.time.Duration.ofMinutes(10));
      for (com.petepeterepeat.seasons.api.VoteView v :
          Routes.await(seasons.get().votes(Optional.empty())).orElse(List.of())) {
        if (!v.closed()
            && v.deadline().isAfter(now)
            && !v.deadline().isAfter(soon)
            && warned.add("vote:" + v.id())) {
          push.send(
              new Push.Note(
                  m.get("push.vote-closing.title"),
                  m.text("push.vote-closing.body", "question", v.question()),
                  "/"));
        }
      }
      Routes.await(seasons.get().picker(Optional.empty()))
          .flatMap(p -> p)
          .flatMap(com.petepeterepeat.seasons.api.PickerView::round)
          .filter(r -> !r.closed())
          .ifPresent(r ->
              r.endsAt()
                  .filter(at -> at.isAfter(now) && !at.isAfter(soon))
                  .filter(at -> warned.add("round:" + r.number() + ":" + at))
                  .ifPresent(at ->
                      push.send(
                          new Push.Note(
                              m.get("push.vote-closing.title"),
                              m.get("push.round-closing.body"),
                              "/pick"))));
    } catch (RuntimeException e) {
      log.warn("Seasons Web's reminders failed", e);
    }
  }

  /** Writes the default files and reads the sessions; then {@link #reload}. */
  void start() {
    try {
      SettingsFile.writeDefault(folder, SettingsFile.WEB);
      SettingsFile.writeDefault(folder, SettingsFile.MESSAGES);
    } catch (IOException e) {
      log.error("Can't write Seasons Web's default files", e);
    }
    messages = loadMessages();
    sessions.load();
    push.load();
    var _ = ticker.scheduleAtFixedRate(this::remind, 30, 30, java.util.concurrent.TimeUnit.SECONDS);
    int missing = missingSettings();
    if (missing > 0) {
      log.info(
          "web.yml lacks {} {} this version has; run /web upgrade to add them",
          missing,
          missing == 1 ? "setting" : "settings");
    }
  }

  /** How many settings web.yml lacks that this version has; 0 if it doesn't read. */
  int missingSettings() {
    try {
      return SettingsFile.missing(folder, SettingsFile.WEB).size();
    } catch (ConfigurateException e) {
      return 0;
    }
  }

  /**
   * Reads web.yml and listens as it says, closing whatever listened before. Server thread.
   *
   * @return "listening on host:port", or "off (why)"
   */
  synchronized String reload() {
    stopServer();
    messages = loadMessages();
    appliedMessages = text(folder.resolve(SettingsFile.MESSAGES));
    try {
      applied = SettingsFile.flatten(SettingsFile.loadMerged(folder, SettingsFile.WEB));
    } catch (ConfigurateException e) {
      applied = Map.of();
    }
    WebSettings settings;
    try {
      settings = SettingsFile.load(folder);
    } catch (ConfigurateException e) {
      String reason = "web.yml doesn't read: " + e.getMessage();
      log.error("Seasons Web is off: {}", reason);
      return "off (" + reason + ")";
    }
    WebConfig.Result result = WebConfig.check(settings);
    result.warnings().forEach(w -> log.warn("web.yml {}", w));
    return switch (result) {
      case WebConfig.Off off -> {
        if (settings.enabled()) {
          log.error("Seasons Web is off: {}", off.reason());
        } else {
          log.info(
              "Seasons Web is off; set enabled: true in plugins/SeasonsWeb/web.yml to start it");
        }
        yield "off (" + off.reason() + ")";
      }
      case WebConfig.Ready ready -> listen(ready.config());
    };
  }

  /**
   * What {@code /web reload} did.
   *
   * @param state as {@link #reload} says it, such as "listening on 127.0.0.1:8019"
   * @param changed web.yml's top-level settings that changed, and messages.yml if it did
   * @param problems why web.yml wasn't applied: empty when it was
   * @param kept whether the dashboard kept running as it was, rather than staying off
   */
  record Reloaded(
      String state,
      List<String> changed,
      List<String> problems,
      List<String> warnings,
      boolean kept) {
    Reloaded {
      changed = List.copyOf(changed);
      problems = List.copyOf(problems);
      warnings = List.copyOf(warnings);
    }

    boolean applied() {
      return problems.isEmpty();
    }
  }

  private Map<String, String> applied = Map.of();
  private String appliedMessages = "";

  /**
   * {@code /web reload} (M10 plan, O1): reads web.yml and messages.yml and checks them first. A
   * web.yml that checks out (or turns the dashboard off on purpose) is applied: the listener starts
   * again on it, sessions kept. One that doesn't is not applied: the dashboard goes on as it was,
   * and the problems are listed. Server thread.
   */
  synchronized Reloaded reloadChecked() {
    String messagesNow = text(folder.resolve(SettingsFile.MESSAGES));
    WebSettings settings;
    Map<String, String> flat;
    try {
      settings = SettingsFile.load(folder);
      flat = SettingsFile.flatten(SettingsFile.loadMerged(folder, SettingsFile.WEB));
    } catch (ConfigurateException e) {
      return notApplied(List.of("web.yml doesn't read: " + firstLine(e.getMessage())), List.of());
    }
    WebConfig.Result result = WebConfig.check(settings);
    if (result instanceof WebConfig.Off off && settings.enabled()) {
      return notApplied(List.of(off.reason()), result.warnings());
    }
    List<String> changed = new ArrayList<>(changedTop(applied, flat));
    if (!messagesNow.equals(appliedMessages)) {
      changed.add("messages.yml");
    }
    Map<String, String> before = applied;
    String messagesBefore = appliedMessages;
    String state = reload();
    if (state.startsWith("off (") && settings.enabled() && !serving()) {
      // It checked out but couldn't listen (a port in use): back to what ran before.
      applied = before;
      appliedMessages = messagesBefore;
      String reason = state.substring("off (".length(), state.length() - 1);
      String again = restoreFrom(before);
      return new Reloaded(
          again, List.of(), List.of(reason), result.warnings(), again.startsWith("listening"));
    }
    return new Reloaded(state, changed, List.of(), result.warnings(), false);
  }

  private Reloaded notApplied(List<String> problems, List<String> warnings) {
    log.warn("web.yml isn't applied: {}", String.join("; ", problems));
    return new Reloaded(
        serving() ? "listening on " + config.where() : "off",
        List.of(),
        problems,
        warnings,
        serving());
  }

  /** Listens again as last applied, after a reload that couldn't. */
  private String restoreFrom(Map<String, String> before) {
    if (before.isEmpty() || lastReady == null) {
      return "off";
    }
    return listen(lastReady);
  }

  private @Nullable WebConfig lastReady;

  /** The top-level settings whose values differ, in web.yml's order. */
  static List<String> changedTop(Map<String, String> before, Map<String, String> after) {
    if (before.isEmpty()) {
      return List.of();
    }
    java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
    java.util.Set<String> paths = new java.util.LinkedHashSet<>(after.keySet());
    paths.addAll(before.keySet());
    for (String path : paths) {
      if (!java.util.Objects.equals(before.get(path), after.get(path))) {
        int dot = path.indexOf('.');
        out.add(dot < 0 ? path : path.substring(0, dot));
      }
    }
    return List.copyOf(out);
  }

  private static String text(Path file) {
    try {
      return Files.exists(file) ? Files.readString(file) : "";
    } catch (IOException e) {
      return "";
    }
  }

  private static String firstLine(@Nullable String message) {
    if (message == null) {
      return "unreadable";
    }
    int cut = message.indexOf('\n');
    return (cut < 0 ? message : message.substring(0, cut)).strip();
  }

  private String listen(WebConfig next) {
    config = next;
    push.configure(
        next.settings().push().enabled(), next.publicUrl(), next.settings().push().contact());
    tellSeasons(next.publicUrl().map(java.net.URI::toString));
    history.settings(next.settings().history());
    hub.limits(limits(next.settings()));
    String configured = next.settings().name().strip();
    name = configured.isEmpty() ? motd.get() : configured;
    MapProbe looking =
        next.map()
            .map(m -> new MapProbe(m.url(), next.publicUrl().map(WebConfig::origin), version, log))
            .orElse(null);
    Routes routes =
        new Routes(
            next,
            api,
            sessions,
            codes,
            limiter,
            health,
            () -> name,
            this::messages,
            version,
            clock,
            assets,
            () -> looking == null ? Framing.State.UNKNOWN : looking.state(),
            next.rulesFile().flatMap(this::rules),
            history,
            new Previews(
                next,
                api,
                () -> name,
                this::messages,
                key -> next.visibility().allows(key, Viewer.ANONYMOUS),
                clock,
                cards(),
                previewHttp),
            audit,
            folder.resolve("yearbooks"),
            push);
    try {
      WebServer started = new WebServer(next, routes, sessions, limiter, hub, log, selfCheck);
      started.start();
      server = started;
      lastReady = next;
      if (looking != null) {
        looking.start();
        probe = looking;
      }
    } catch (BindException e) {
      String reason = "port " + next.bind().getPort() + " is in use on " + next.where();
      log.error("Seasons Web is off: {}", reason);
      return "off (" + reason + ")";
    } catch (IOException | RuntimeException e) {
      String reason = "can't listen on " + next.where() + ": " + e.getMessage();
      log.error("Seasons Web is off: {}", reason, e);
      return "off (" + reason + ")";
    }
    log.info(
        "Seasons Web listening on {}{}",
        next.where(),
        next.publicUrl().map(u -> " for " + u).orElse(""));
    return "listening on " + next.where();
  }

  private @org.jspecify.annotations.Nullable PreviewCards cards;
  private final java.net.http.HttpClient previewHttp =
      java.net.http.HttpClient.newBuilder()
          .connectTimeout(java.time.Duration.ofSeconds(3))
          .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
          .build();

  /** The preview drawer, its fonts read once. */
  private synchronized PreviewCards cards() {
    if (cards == null) {
      cards = new PreviewCards();
    }
    return cards;
  }

  /** The Help page's rules, from a Markdown file in plugins/SeasonsWeb/, up to 64 KiB. */
  private Optional<String> rules(String file) {
    java.nio.file.Path path = folder.resolve(file);
    try {
      if (java.nio.file.Files.size(path) > 64 * 1024) {
        log.warn("web.yml help.rules: {} is over 64 KiB, so it is left out", file);
        return Optional.empty();
      }
      return Optional.of(java.nio.file.Files.readString(path));
    } catch (IOException e) {
      log.warn(
          "web.yml help.rules: {} can't be read ({}), so it is left out", file, e.getMessage());
      return Optional.empty();
    }
  }

  private void stopServer() {
    MapProbe looking = probe;
    probe = null;
    if (looking != null) {
      looking.close();
    }
    WebServer running = server;
    server = null;
    if (running != null) {
      running.close();
    }
  }

  /** Follows Seasons API: the events of whichever Seasons is registered now. */
  synchronized void follow(Optional<SeasonsApi> seasons) {
    if (subscription != null) {
      subscription.close();
      subscription = null;
    }
    seasons.ifPresent(s -> subscription = s.subscribe(this::event));
    tellSeasons(config.publicUrl().map(java.net.URI::toString));
  }

  /** Tells Seasons where players open the dashboard, for its posts' links (M13). */
  private void tellSeasons(Optional<String> url) {
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty() || !ApiVersions.atLeast(seasons.get(), "1.10")) {
      return;
    }
    try {
      seasons.get().dashboard(url);
    } catch (LinkageError e) {
      // A Seasons whose API lacks the call.
    }
  }

  private void event(SeasonsEvent event) {
    JsonObject o = new JsonObject();
    o.addProperty("at", event.at().toString());
    String type =
        switch (event) {
          case SeasonsEvent.PlayerJoined e -> {
            o.add("player", Routes.player(e.player()));
            yield "join";
          }
          case SeasonsEvent.SeasonFirst e -> {
            o.addProperty("season", e.season());
            o.addProperty("key", e.key());
            o.addProperty("label", e.label());
            o.add("player", Routes.player(e.player()));
            yield "first";
          }
          case SeasonsEvent.DragonSlain e -> {
            o.addProperty("season", e.season());
            e.slayer().ifPresent(p -> o.add("slayer", Routes.player(p)));
            yield "dragon";
          }
          case SeasonsEvent.ZoneEntered e -> {
            o.add("player", Routes.player(e.player()));
            o.addProperty("zone", e.zone());
            yield "zone";
          }
          case SeasonsEvent.PhaseChanged e -> {
            o.addProperty("season", e.season());
            o.addProperty("phase", e.phase());
            e.stage().ifPresent(s -> o.addProperty("stage", s));
            yield "phase";
          }
          case SeasonsEvent.HomecomingStarted e -> {
            o.addProperty("season", e.season());
            yield "homecoming";
          }
          case SeasonsEvent.PlayerArchived e -> {
            o.addProperty("season", e.season());
            o.add("player", Routes.player(e.player()));
            yield "archived";
          }
          case SeasonsEvent.ZoneUnlocked e -> {
            o.addProperty("season", e.season());
            o.addProperty("zone", e.zone());
            yield "zone-open";
          }
          case SeasonsEvent.CountdownStarted e -> {
            o.addProperty("season", e.season());
            o.addProperty("target", e.target());
            o.addProperty("endsAt", e.endsAt().toString());
            yield "countdown";
          }
          case SeasonsEvent.DecoratingOpened e -> {
            o.addProperty("season", e.season());
            yield "decorating";
          }
          case SeasonsEvent.EggHeld e -> {
            o.addProperty("season", e.season());
            o.add("player", Routes.player(e.player()));
            yield "egg";
          }
          case SeasonsEvent.SeasonEnded e -> {
            o.addProperty("season", e.season());
            com.google.gson.JsonArray awards = new com.google.gson.JsonArray();
            for (SeasonsEvent.Award award : e.awards()) {
              JsonObject one = new JsonObject();
              one.addProperty("id", award.id());
              com.google.gson.JsonArray winners = new com.google.gson.JsonArray();
              award.winners().forEach(w -> winners.add(Routes.player(w)));
              one.add("winners", winners);
              awards.add(one);
            }
            o.add("awards", awards);
            yield "season-ended";
          }
          case SeasonsEvent.RecapsReady e -> {
            o.addProperty("season", e.season());
            yield "recaps";
          }
          case SeasonsEvent.PickerOpened e -> {
            o.addProperty("season", e.season());
            yield "picker-open";
          }
          case SeasonsEvent.PinAdded e -> {
            o.addProperty("season", e.season());
            o.addProperty("pin", e.pin());
            o.addProperty("name", e.name());
            yield "pin";
          }
          case SeasonsEvent.VoteCast e -> {
            o.addProperty("vote", e.vote());
            JsonObject counts = new JsonObject();
            e.counts().forEach(counts::addProperty);
            o.add("counts", counts);
            o.addProperty("ballots", e.ballots());
            yield "vote";
          }
          case SeasonsEvent.VoteClosed e -> {
            o.addProperty("vote", e.vote());
            e.winner().ifPresent(w -> o.addProperty("winner", w));
            o.addProperty("passed", e.passed());
            yield "vote-closed";
          }
          case SeasonsEvent.PickerChanged e -> {
            o.addProperty("season", e.season());
            yield "picker";
          }
        };
    o.addProperty("type", type);
    String key =
        switch (type) {
          case "picker-open", "pin", "picker" -> "picker";
          case "vote", "vote-closed" ->
              o.get("vote").getAsString().startsWith("picker:") ? "picker" : "votes";
          default -> "event-feed";
        };
    hub.publish(key, type, o);
    push.event(type, o);
  }

  /** Back to a fresh install, for the scenario reset: nothing listens and every file is gone. */
  synchronized void reset() {
    stopServer();
    writer.flush();
    codes.clear();
    limiter.clear();
    wrongCodes.clear();
    sessions.clear();
    deleteTree(data);
    deleteTree(folder);
    start();
    var _ = reload();
  }

  private void deleteTree(Path root) {
    if (!Files.exists(root)) {
      return;
    }
    try (Stream<Path> files = Files.walk(root)) {
      for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    } catch (IOException e) {
      log.error("Can't delete {}", root, e);
    }
  }

  @Override
  public synchronized void close() {
    ticker.shutdownNow();
    push.close();
    stopServer();
    if (subscription != null) {
      subscription.close();
      subscription = null;
    }
    sessions.save();
    writer.close();
  }

  private Messages loadMessages() {
    try {
      return Messages.load(folder);
    } catch (ConfigurateException e) {
      log.error("Can't read Seasons Web's messages.yml; using the bundled lines", e);
      try {
        return Messages.load(folder.resolve("missing"));
      } catch (ConfigurateException bundled) {
        throw new IllegalStateException("The bundled messages.yml doesn't read", bundled);
      }
    }
  }

  private static EventHub.Limits limits(WebSettings settings) {
    WebSettings.Stream s = settings.stream();
    return new EventHub.Limits(s.maxPerIp(), s.maxPerAccount(), s.maxTotal(), s.queue());
  }

  /** The defaults as a checked config, for the commands before anything listens. */
  private static WebSettings enabledCopy(WebSettings d) {
    return new WebSettings(
        d.schemaVersion(),
        true,
        d.bind(),
        d.publicUrl(),
        d.name(),
        d.gameAddresses(),
        d.open(),
        d.proxy(),
        d.links(),
        d.visibility(),
        d.sessions(),
        d.rateLimits(),
        d.stream(),
        d.cache(),
        d.screens(),
        d.help(),
        d.previews(),
        d.history(),
        d.notices(),
        d.events(),
        d.push());
  }

  boolean serving() {
    return server != null;
  }

  WebConfig config() {
    return config;
  }

  Messages messages() {
    return messages;
  }

  Logger log() {
    return log;
  }

  SessionStore sessions() {
    return sessions;
  }

  DeviceCodes codes() {
    return codes;
  }

  RateLimiter wrongCodes() {
    return wrongCodes;
  }

  Audit audit() {
    return audit;
  }

  EventHub hub() {
    return hub;
  }

  History history() {
    return history;
  }

  Push push() {
    return push;
  }

  SelfCheck selfCheck() {
    return selfCheck;
  }

  Path folder() {
    return folder;
  }

  Assets assets() {
    return assets;
  }

  /** The server's name as the dashboard shows it. */
  String serverName() {
    return name;
  }

  String version() {
    return version;
  }

  /** How the map's headers look, as the probe last saw them; unknown with no map. */
  Framing.State mapState() {
    MapProbe looking = probe;
    return looking == null ? Framing.State.UNKNOWN : looking.state();
  }

  /** The port listened on, for tests. */
  int port() {
    WebServer running = server;
    return running == null ? -1 : running.port();
  }
}
