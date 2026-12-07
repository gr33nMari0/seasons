// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.PickerSurvey;
import com.petepeterepeat.seasons.api.PickerVerdict;
import com.petepeterepeat.seasons.api.PickerView;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.Durations;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.zone.ZoneShape;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The season picker (M13): choosing the next season's spawn together. Players pin spots on a
 * seed-safe map and vote; moderators run the rounds; the winner becomes the next spawn only when an
 * admin accepts it in game. Warnings explain and never stop a pin or a vote. Pins and ballots are
 * the players' own choices, kept in {@code data/picker.json}: nothing here changes the world but
 * the previews, small budgeted squares of land generated so BlueMap can show candidates in 3D.
 *
 * <p>Every method here runs on the server thread.
 */
public final class PickerService {
  private static final Logger LOG = SeasonsLog.get();

  /** Pin, vote and list pins, in game and on the dashboard. */
  public static final String PERMISSION_PICK = "seasons.picker";

  /** Run the picker: pinning, rounds, merging, bypasses, suggestions and previews. */
  public static final String PERMISSION_MODERATE = "seasons.picker.moderate";

  /** The longest pin name. */
  static final int NAME_LENGTH = 32;

  /** How soon a player may pin again. */
  static final Duration PIN_EVERY = Duration.ofSeconds(5);

  /** How soon a player may vote again. */
  static final Duration VOTE_EVERY = Duration.ofSeconds(2);

  /** The cell the map's red and green land is drawn in, in blocks. */
  static final int PATCH = 512;

  /** How the winner is made the next spawn, by the commands that already do it. */
  public interface Accepting {
    /** Adds a spawn candidate for the next season, as {@code /season spawn candidate add}. */
    void candidate(CommandSource source, String name, Position at);

    /** Sets the next season's spawn to a candidate, as {@code /season spawn set <candidate>}. */
    void spawn(CommandSource source, String candidate);

    /** Drafts the season's old-world zone from the land explored, as {@code zone suggest}. */
    void zone(CommandSource source, String id);

    /** Records the game version the new season's spawn land was generated on. */
    void generatedOn(int season, String version);
  }

  /** What an action came to: a message, and whether it was done. */
  public record Reply(boolean ok, Message message, Optional<String> id) {
    static Reply done(Message message) {
      return new Reply(true, message, Optional.empty());
    }

    static Reply refused(Message message) {
      return new Reply(false, message, Optional.empty());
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
  private final SeedSecret seed;
  private final Survey survey;
  private final Previews previews;
  private final Path file;
  private final Consumer<SeasonsEvent> events;
  private final List<Runnable> changed = new ArrayList<>();
  private final Map<UUID, Instant> lastPin = new ConcurrentHashMap<>();
  private final Map<UUID, Instant> lastVote = new ConcurrentHashMap<>();
  private volatile Optional<String> dashboard = Optional.empty();
  private @Nullable Accepting accepting;
  private @Nullable PickerState state;
  private @Nullable ScheduledTask ticker;
  private @Nullable PickerMap cachedMap;
  private List<PickerView.Patch> cachedPatches = List.of();
  private Optional<java.time.LocalDate> preparedOn = Optional.empty();
  private Optional<String> focus = Optional.empty();
  private String presenterView = "flat";

  public PickerService(
      Platform platform,
      ConfigHolder config,
      SerialWriter writer,
      Clock clock,
      AuditLog audit,
      Announcer announcer,
      PlayerStore players,
      Roster roster,
      Supplier<Optional<SeasonState>> season,
      SeedSecret seed,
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
    this.seed = seed;
    this.file = data.resolve("picker.json");
    this.events = events;
    this.survey = new Survey(platform, data.resolve("picker-map.json"), writer, clock);
    this.previews = new Previews(platform, data.resolve("previews.json"), writer);
  }

  public void bindAccepting(Accepting next) {
    this.accepting = next;
  }

  /** Called on the server thread whenever the picker changes, such as to redraw the map. */
  public void onChanged(Runnable listener) {
    changed.add(listener);
  }

  /** Where players open the dashboard, for links in posts. */
  public void dashboard(Optional<String> url) {
    dashboard = url.map(u -> u.endsWith("/") ? u.substring(0, u.length() - 1) : u);
  }

  public Previews previews() {
    return previews;
  }

  public Survey survey() {
    return survey;
  }

  public SeedSecret seed() {
    return seed;
  }

  private Messages messages() {
    return config.get().messages();
  }

  private SeasonsConfig.Picker settings() {
    return config.get().config().picker();
  }

  // Lifecycle

  public void start() {
    if (Files.exists(file)) {
      try {
        state =
            PickerState.fromJson(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
      } catch (IOException | RuntimeException e) {
        LOG.error("Can't read {}; the season picker starts closed: {}", file, e.getMessage());
      }
    }
    survey.load();
    previews.load();
    previews.bind(
        () -> state == null ? 0 : state.previewBudget(),
        (progress, version) -> previewed(progress, version));
    previews.start();
    PickerState now = state;
    if (now != null && now.running()) {
      for (PickerState.Pin pin : now.standing()) {
        PickerState.PreviewState s = pin.preview().state();
        if (s == PickerState.PreviewState.QUEUED || s == PickerState.PreviewState.RENDERING) {
          previews.queue(job(pin));
        }
      }
      ensureSurvey();
    }
    ticker = platform.scheduler().runGlobalRepeating(Duration.ofSeconds(1), this::tick);
  }

  public void stop() {
    previews.stop();
    if (ticker != null) {
      ticker.cancel();
      ticker = null;
    }
  }

  /** Settings or season files changed: the map is worked out again. */
  public void reloaded() {
    cachedMap = null;
    cachedPatches = List.of();
    PickerState now = state;
    if (now != null && now.running()) {
      ensureSurvey();
    }
  }

  private void ensureSurvey() {
    SeasonsConfig.Picker s = settings();
    survey.ensure(
        s.ringTo() + s.oldSeasonMargin(),
        Math.max(16, s.resolution()),
        s.biomes(),
        s.ringFrom(),
        s.ringTo(),
        made -> {
          cachedMap = null;
          cachedPatches = List.of();
          fire();
        });
  }

  /** Each second: rounds that time out close; suggestions are prepared at {@code prepareAt}. */
  private void tick() {
    PickerState now = state;
    if (now == null || !now.running()) {
      return;
    }
    Optional<PickerState.Round> open = now.voting();
    if (open.isPresent()
        && open.get().endsAt().isPresent()
        && !clock.instant().isBefore(open.get().endsAt().get())) {
      var _ = endRound(messages().text("picker.by-timer"));
    }
    String at = settings().prepareAt().strip();
    if (!at.isEmpty() && now.confirmedVersion().isPresent()) {
      try {
        LocalTime when = LocalTime.parse(at);
        java.time.ZonedDateTime local = clock.instant().atZone(ZoneId.systemDefault());
        if (!local.toLocalTime().isBefore(when)
            && !preparedOn.equals(Optional.of(local.toLocalDate()))) {
          preparedOn = Optional.of(local.toLocalDate());
          queueSuggestions(now);
        }
      } catch (java.time.format.DateTimeParseException e) {
        // A bad time is reported by /season pick status.
      }
    }
  }

  // State

  /** The picker, if one was ever opened. */
  public Optional<PickerState> state() {
    return Optional.ofNullable(state);
  }

  /** The picker, if one is running. */
  public Optional<PickerState> running() {
    return Optional.ofNullable(state).filter(PickerState::running);
  }

  private void save(PickerState next) {
    state = next;
    byte[] bytes = next.toJson().toString().getBytes(StandardCharsets.UTF_8);
    var _ =
        writer.submit(() -> {
          Files.createDirectories(file.getParent());
          AtomicFiles.write(file, bytes);
          return Boolean.TRUE;
        });
  }

  private void fire() {
    for (Runnable listener : changed) {
      try {
        listener.run();
      } catch (RuntimeException e) {
        LOG.warn("A picker listener failed", e);
      }
    }
  }

  private void changedEvent(PickerState now) {
    events.accept(new SeasonsEvent.PickerChanged(clock.instant(), now.season()));
    fire();
  }

  // The map

  /** The map as it stands, with the survey's strongholds once surveyed. */
  public PickerMap map() {
    PickerMap now = cachedMap;
    if (now != null) {
      return now;
    }
    int next = running().map(PickerState::season).orElseGet(this::nextSeason);
    PickerMap made =
        PickerMap.of(
            settings(),
            config.get().seasons(),
            next,
            survey.result().map(Survey.Result::strongholds).orElse(List.of()),
            platform.world().gameVersion());
    cachedMap = made;
    return made;
  }

  private int nextSeason() {
    return season.get().map(s -> s.season() + 1).orElse(1);
  }

  /** A spot's verdict, with the biome from the survey or, failing that, the generator. */
  public PickerMap.Verdict verdict(int x, int z) {
    Optional<String> biome =
        settings().biomes()
            ? survey
                .result()
                .flatMap(r -> r.biome(x, z))
                .or(() -> platform.world().computedBiome(PickerMap.OVERWORLD, x, 96, z))
            : Optional.empty();
    return map().verdict(x, z, biome, messages());
  }

  /** The API's verdict. */
  public PickerVerdict verdictView(int x, int z) {
    PickerMap.Verdict v = verdict(x, z);
    Messages m = messages();
    return new PickerVerdict(
        x,
        z,
        v.biome(),
        v.strongholdDistance(),
        v.nearest().map(PickerMap.Land::season),
        v.nearestDistance(),
        v.fromOrigin(),
        v.kind().id(),
        v.good(),
        seed.scrub(Messages.plain(v.headline(m))),
        v.warnings().stream().map(w -> seed.scrub(Messages.plain(w))).toList(),
        v.notes().stream().map(w -> seed.scrub(Messages.plain(w))).toList());
  }

  /** The biome survey for the dashboard, while a picker is open and biomes are shown. */
  public Optional<PickerSurvey> surveyView() {
    if (running().isEmpty() || !settings().biomes()) {
      return Optional.empty();
    }
    return survey
        .result()
        .filter(Survey.Result::biomes)
        .map(r -> new PickerSurvey(r.bound(), r.resolution(), r.palette(), r.rows(), r.made()));
  }

  /** The picker as a viewer sees it, while one is running. */
  public Optional<PickerView> view(Optional<UUID> viewer) {
    PickerState now = state;
    if (now == null || !now.running()) {
      return Optional.empty();
    }
    PickerMap map = map();
    SeasonsConfig.Picker s = settings();
    List<PickerView.Land> lands =
        map.lands().stream()
            .map(l -> new PickerView.Land(l.season(), l.x(), l.z(), l.radius(), l.versions()))
            .toList();
    List<PickerView.ZoneOutline> zones = new ArrayList<>();
    for (PickerMap.Locked locked : map.zones()) {
      for (List<PickerView.Point> corners : outlines(locked.zone().shape())) {
        zones.add(
            new PickerView.ZoneOutline(locked.zone().id(), locked.zone().displayName(), corners));
      }
    }
    if (cachedPatches.isEmpty()) {
      cachedPatches =
          map
              .patches(
                  PATCH,
                  EnumSet.of(
                      PickerMap.Kind.RED,
                      PickerMap.Kind.NEAR,
                      PickerMap.Kind.FAR,
                      PickerMap.Kind.GOOD))
              .stream()
              .map(p -> new PickerView.Patch(p.kind().id(), p.minX(), p.minZ(), p.maxX(), p.maxZ()))
              .toList();
    }
    List<PickerView.Point> strongholds =
        s.strongholds() == SeasonsConfig.StrongholdsShown.ALL
            ? map.strongholds().stream().map(h -> new PickerView.Point(h.x(), h.z())).toList()
            : List.of();
    Optional<PickerState.Round> last = now.lastRound();
    Map<String, Integer> counts = new HashMap<>();
    last.ifPresent(r -> r.count().counts().forEach(c -> counts.put(c.choice(), c.votes())));
    List<PickerView.Pin> pins = new ArrayList<>();
    for (PickerState.Pin pin : now.standing()) {
      pins.add(pinView(pin, counts.getOrDefault(pin.id(), 0)));
    }
    Optional<PickerView.Round> round = last.map(this::roundView);
    Optional<PickerView.You> you =
        viewer.map(id -> {
          PlayerId player = new PlayerId(id);
          UUID voter = voter(player).uuid();
          int mine = (int) now.standing().stream().filter(p -> owned(p, player)).count();
          List<String> ballot =
              now.voting()
                  .flatMap(r -> Optional.ofNullable(r.ballots().get(voter)))
                  .map(PickerState.Ballot::choices)
                  .orElse(List.of());
          return new PickerView.You(
              mayTakePart(player).isEmpty(),
              Math.max(0, s.pinsPerPlayer() - mine),
              ballot,
              platform.permissions().has(player, PERMISSION_MODERATE));
        });
    return Optional.of(
        new PickerView(
            now.season(),
            true,
            now.pinning(),
            now.opened(),
            List.of(s.ringFrom(), s.ringTo()),
            lands,
            zones,
            cachedPatches,
            strongholds,
            pins,
            round,
            winner(now).map(PickerState.Pin::id),
            now.accepted(),
            you,
            new PickerView.Previews(previews.used(), now.previewBudget(), previews.busy()),
            platform.world().gameVersion(),
            focus.filter(id -> now.pin(id).isPresent()),
            presenterView));
  }

  private PickerView.Pin pinView(PickerState.Pin pin, int votes) {
    return new PickerView.Pin(
        pin.id(),
        seed.scrub(pin.name()),
        pin.x(),
        pin.z(),
        pin.owner(),
        pin.suggested(),
        verdictView(pin.x(), pin.z()),
        pin.bypass().map(b -> seed.scrub(b.reason())),
        pin.preview().state().id(),
        pin.preview().done(),
        pin.preview().total(),
        pin.preview().version(),
        votes);
  }

  private PickerView.Round roundView(PickerState.Round r) {
    Tally.Outcome outcome = r.outcome().orElseGet(r::count);
    Map<String, Integer> counts = new LinkedHashMap<>();
    outcome.counts().forEach(c -> counts.put(c.choice(), c.votes()));
    return new PickerView.Round(
        r.number(),
        r.kind().id(),
        r.method().id(),
        r.candidates(),
        counts,
        r.ballots().values().stream().map(PickerState.Ballot::name).sorted().toList(),
        r.endsAt(),
        r.closed().isPresent(),
        r.closed().isPresent() && r.kind() == PickerState.RoundKind.SHORTLIST
            ? outcome.top(r.through())
            : List.of(),
        r.closed().isPresent() ? outcome.winner() : Optional.empty(),
        r.closed().isPresent() && outcome.tie());
  }

  /** A zone shape's outlines, as corners, for drawing: bounded shapes only. */
  static List<List<PickerView.Point>> outlines(ZoneShape shape) {
    return switch (shape) {
      case ZoneShape.Box b ->
          List.of(
              List.of(
                  new PickerView.Point(b.minX(), b.minZ()),
                  new PickerView.Point(b.maxX() + 1, b.minZ()),
                  new PickerView.Point(b.maxX() + 1, b.maxZ() + 1),
                  new PickerView.Point(b.minX(), b.maxZ() + 1)));
      case ZoneShape.Cylinder c -> {
        List<PickerView.Point> corners = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
          double a = 2 * Math.PI * i / 32;
          corners.add(
              new PickerView.Point(
                  (int) Math.round(c.centerX() + Math.cos(a) * c.radius()),
                  (int) Math.round(c.centerZ() + Math.sin(a) * c.radius())));
        }
        yield List.of(corners);
      }
      case ZoneShape.Polygon p ->
          List.of(
              p.corners().stream()
                  .map(k -> new PickerView.Point((int) Math.round(k.x()), (int) Math.round(k.z())))
                  .toList());
      case ZoneShape.Union u -> {
        List<List<PickerView.Point>> out = new ArrayList<>();
        u.of().forEach(part -> out.addAll(outlines(part)));
        yield out;
      }
      case ZoneShape.Difference d -> {
        List<List<PickerView.Point>> out = new ArrayList<>();
        d.of().forEach(part -> out.addAll(outlines(part)));
        yield out;
      }
      default -> List.of();
    };
  }

  /**
   * The picker's layer on the web map: while a picker runs, its land, strongholds and pins with
   * their verdicts and votes; and a prune's plan while one is shown.
   */
  public Optional<com.petepeterepeat.seasons.core.map.PickerLayer> layer(List<Pruner.Shown> prune) {
    Optional<PickerView> view = view(Optional.empty());
    if (view.isEmpty() && prune.isEmpty()) {
      return Optional.empty();
    }
    Messages m = messages();
    List<com.petepeterepeat.seasons.core.map.PickerLayer.Patch> patches = new ArrayList<>();
    List<com.petepeterepeat.seasons.core.map.PickerLayer.Ring> rings = new ArrayList<>();
    List<com.petepeterepeat.seasons.core.map.PickerLayer.Mark> marks = new ArrayList<>();
    view.ifPresent(v -> {
      for (PickerView.Patch p : v.patches()) {
        patches.add(
            new com.petepeterepeat.seasons.core.map.PickerLayer.Patch(
                com.petepeterepeat.seasons.core.map.PickerLayer.Kind.valueOf(
                    p.kind().toUpperCase(Locale.ROOT)),
                p.minX(),
                p.minZ(),
                p.maxX(),
                p.maxZ()));
      }
      for (PickerView.Land l : v.lands()) {
        rings.add(
            new com.petepeterepeat.seasons.core.map.PickerLayer.Ring(
                "land-" + l.season(),
                m.text(
                    "picker.map.land",
                    "season",
                    Integer.toString(l.season()),
                    "versions",
                    l.versions()),
                l.x(),
                l.z(),
                l.radius()));
      }
      int n = 0;
      for (PickerView.Point s : v.strongholds()) {
        marks.add(
            new com.petepeterepeat.seasons.core.map.PickerLayer.Mark(
                "stronghold-" + n++, m.text("picker.map.stronghold"), s.x(), s.z(), false));
      }
      for (PickerView.Pin pin : v.pins()) {
        marks.add(
            new com.petepeterepeat.seasons.core.map.PickerLayer.Mark(
                "pin-" + pin.id(),
                m.text(
                    "picker.map.pin",
                    "name",
                    pin.name().isBlank() ? pin.id() : pin.name(),
                    "verdict",
                    pin.verdict().headline(),
                    "votes",
                    Integer.toString(pin.votes())),
                pin.x(),
                pin.z(),
                true));
      }
    });
    for (Run run : merge(prune)) {
      patches.add(run.patch());
    }
    return Optional.of(
        new com.petepeterepeat.seasons.core.map.PickerLayer(
            m.text("picker.map.label"), patches, rings, marks));
  }

  /** A prune's chunks merged into runs along x, so the map gets few shapes. */
  private static List<Run> merge(List<Pruner.Shown> chunks) {
    Map<String, List<Pruner.Shown>> rows = new LinkedHashMap<>();
    for (Pruner.Shown c : chunks) {
      rows.computeIfAbsent(c.mark() + "/" + c.z(), k -> new ArrayList<>()).add(c);
    }
    List<Run> out = new ArrayList<>();
    for (List<Pruner.Shown> row : rows.values()) {
      List<Pruner.Shown> sorted =
          row.stream().sorted(Comparator.comparingInt(Pruner.Shown::x)).toList();
      int start = sorted.getFirst().x();
      int last = start;
      for (int i = 1; i <= sorted.size(); i++) {
        if (i < sorted.size() && sorted.get(i).x() == last + 1) {
          last = sorted.get(i).x();
          continue;
        }
        Pruner.Shown first = sorted.getFirst();
        out.add(new Run(first.mark(), start, last, first.z()));
        if (i < sorted.size()) {
          start = sorted.get(i).x();
          last = start;
        }
      }
    }
    return out;
  }

  /** A run of chunks along x. */
  private record Run(Pruner.Mark mark, int fromX, int toX, int z) {
    com.petepeterepeat.seasons.core.map.PickerLayer.Patch patch() {
      return new com.petepeterepeat.seasons.core.map.PickerLayer.Patch(
          mark == Pruner.Mark.GOING
              ? com.petepeterepeat.seasons.core.map.PickerLayer.Kind.PRUNE_GOING
              : com.petepeterepeat.seasons.core.map.PickerLayer.Kind.PRUNE_KEPT,
          fromX * 16.0,
          z * 16.0,
          (toX + 1) * 16.0,
          (z + 1) * 16.0);
    }
  }

  // Who takes part

  /** Why a player may not pin or vote, or empty if they may. */
  Optional<Message> mayTakePart(PlayerId player) {
    String who = settings().who().strip();
    boolean online = platform.players().find(player).isPresent();
    if (online && !platform.permissions().has(player, PERMISSION_PICK)) {
      return Optional.of(messages().get("picker.not-allowed"));
    }
    boolean ok =
        switch (who) {
          case "", "players" -> true;
          case "played" ->
              players.find(voter(player)).map(r -> !r.seasons().isEmpty()).orElse(false)
                  || players.find(player).map(r -> !r.seasons().isEmpty()).orElse(false);
          default -> online && platform.permissions().has(player, who);
        };
    return ok ? Optional.empty() : Optional.of(messages().get("picker.not-allowed"));
  }

  /** The account a player votes and pins through: their main account, for an alt. */
  PlayerId voter(PlayerId player) {
    return roster.main(player).orElse(player);
  }

  private String nameOf(PlayerId player) {
    return platform
        .players()
        .find(player)
        .map(com.petepeterepeat.seasons.core.port.PlayerRef::name)
        .or(() -> players.find(player).map(PlayerRecord::lastName))
        .or(() -> platform.players().knownName(player))
        .orElse(player.uuid().toString().substring(0, 8));
  }

  private static boolean owned(PickerState.Pin pin, PlayerId player) {
    return pin.owner().map(o -> o.id().equals(player.uuid())).orElse(false);
  }

  // Players' actions

  /** Opens the picker for the next season. */
  public Reply open(String by, OptionalInt budget) {
    Messages m = messages();
    Optional<PickerState> already = running();
    if (already.isPresent()) {
      return Reply.refused(
          m.get("picker.already-open", "season", Integer.toString(already.get().season())));
    }
    if (season.get().isEmpty()) {
      return Reply.refused(m.get("season.none"));
    }
    int next = nextSeason();
    PickerState opened =
        PickerState.open(next, clock.instant(), by, budget.orElse(settings().previewBudget()));
    // Suggestions made before the picker night carry over into it, previews and all.
    PickerState before = state;
    if (before != null && before.season() == next && before.accepted().isEmpty()) {
      opened =
          opened.withPins(
              before.pins().stream().filter(p -> p.suggested() && !p.removed()).toList());
      if (before.confirmedVersion().isPresent()) {
        opened = opened.withConfirmedVersion(before.confirmedVersion().get());
      }
    }
    save(opened);
    cachedMap = null;
    cachedPatches = List.of();
    ensureSurvey();
    audit.record(by, "picker-open", "season " + next, "opened", "");
    String season = Integer.toString(next);
    announcer.broadcast("picker.opened", "season", season);
    announcer.discord(
        List.of(
            dashboard
                .map(url -> m.get("picker.discord.open", "season", season, "link", url + "/pick"))
                .orElseGet(() -> m.get("picker.discord.open-no-link", "season", season))));
    events.accept(new SeasonsEvent.PickerOpened(clock.instant(), next));
    fire();
    return Reply.done(m.get("picker.open-done", "season", season));
  }

  /** Closes the picker: no more pins or votes. Its pins and rounds are kept. */
  public Reply close(String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    previews.clear();
    save(now.withClosed(clock.instant()));
    audit.record(by, "picker-close", "season " + now.season(), "closed", "");
    changedEvent(now);
    return Reply.done(m.get("picker.closed", "season", Integer.toString(now.season())));
  }

  /** Pins a spot for a player. */
  public Reply pin(PlayerId player, int x, int z, String typed) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (!now.pinning()) {
      return Reply.refused(m.get("picker.pinning-shut"));
    }
    Optional<Message> refused = mayTakePart(player);
    if (refused.isPresent()) {
      return Reply.refused(refused.get());
    }
    PlayerId as = voter(player);
    Instant at = clock.instant();
    Instant last = lastPin.get(as.uuid());
    if (last != null && at.isBefore(last.plus(PIN_EVERY))) {
      return Reply.refused(m.get("picker.too-fast"));
    }
    int bound = map().bound();
    if (Math.abs(x) > bound || Math.abs(z) > bound) {
      return Reply.refused(m.get("picker.off-map", "bound", PickerMap.blocks(bound)));
    }
    long mine = now.standing().stream().filter(p -> owned(p, as)).count();
    if (mine >= settings().pinsPerPlayer()) {
      return Reply.refused(
          m.get("picker.too-many-pins", "count", Integer.toString(settings().pinsPerPlayer())));
    }
    String name = clean(typed);
    String id = now.nextPinId();
    PickerState.Pin pin =
        new PickerState.Pin(
            id,
            name,
            x,
            z,
            Optional.of(new PlayerName(as.uuid(), nameOf(as))),
            false,
            at,
            Optional.empty(),
            Optional.empty(),
            false,
            PickerState.Preview.NONE);
    lastPin.put(as.uuid(), at);
    save(now.withPin(pin));
    audit.record(nameOf(player), "picker-pin", id, "pinned", pin.label() + " at " + x + " " + z);
    events.accept(new SeasonsEvent.PinAdded(at, now.season(), id, pin.label()));
    fire();
    PickerMap.Verdict verdict = verdict(x, z);
    return new Reply(
        true,
        m.get(
            "picker.pinned",
            "pin",
            id,
            "name",
            pin.label(),
            "verdict",
            Messages.plain(verdict.headline(m))),
        Optional.of(id));
  }

  /** A pin name as plain text: no control characters, no seed, at most 32 characters. */
  String clean(String typed) {
    String name = typed.replaceAll("\\p{Cntrl}", "").replaceAll("[<>]", "").strip();
    name = seed.scrub(name);
    return name.length() > NAME_LENGTH ? name.substring(0, NAME_LENGTH).strip() : name;
  }

  /** Takes back a pin: the player's own, or any by a moderator. */
  public Reply unpin(PlayerId player, String id, boolean moderator) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    Optional<PickerState.Pin> pin = now.pin(id).filter(p -> !p.removed());
    if (pin.isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", id));
    }
    if (!moderator && !owned(pin.get(), voter(player))) {
      return Reply.refused(m.get("picker.not-yours", "pin", id));
    }
    if (now.voting().map(r -> r.candidates().contains(id)).orElse(false)) {
      return Reply.refused(m.get("picker.on-ballot", "pin", id));
    }
    save(now.mapPin(id, PickerState.Pin::asRemoved));
    audit.record(nameOf(player), "picker-unpin", id, "removed", pin.get().label());
    changedEvent(now);
    return Reply.done(m.get("picker.unpinned", "pin", id, "name", pin.get().label()));
  }

  /** A player's ballot in the open round, best first. */
  public Reply vote(PlayerId player, List<String> choices) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    Optional<PickerState.Round> round = now.voting();
    if (round.isEmpty()) {
      return Reply.refused(m.get("picker.no-round"));
    }
    Optional<Message> refused = mayTakePart(player);
    if (refused.isPresent()) {
      return Reply.refused(refused.get());
    }
    List<String> picked = new ArrayList<>();
    for (String choice : choices) {
      String id = choice.strip().toLowerCase(Locale.ROOT);
      if (!round.get().candidates().contains(id)) {
        return Reply.refused(m.get("picker.not-on-ballot", "pin", choice));
      }
      if (!picked.contains(id)) {
        picked.add(id);
      }
    }
    if (picked.isEmpty()) {
      return Reply.refused(m.get("picker.vote-usage"));
    }
    if (round.get().method() == Tally.Method.ONE_VOTE && picked.size() > 1) {
      return Reply.refused(m.get("picker.one-choice"));
    }
    PlayerId as = voter(player);
    Instant at = clock.instant();
    Instant last = lastVote.get(as.uuid());
    if (last != null && at.isBefore(last.plus(VOTE_EVERY))) {
      return Reply.refused(m.get("picker.too-fast"));
    }
    lastVote.put(as.uuid(), at);
    boolean changedMind = round.get().ballots().containsKey(as.uuid());
    PickerState.Round next =
        round
            .get()
            .withBallot(
                new PickerState.Ballot(as.uuid(), nameOf(as), picked, Optional.empty(), at));
    save(now.withRound(next));
    audit.record(
        nameOf(player),
        "picker-vote",
        "round " + next.number(),
        changedMind ? "changed" : "cast",
        "");
    castEvent(next);
    fire();
    String label =
        String.join(
            ", ",
            picked.stream().map(id -> now.pin(id).map(PickerState.Pin::label).orElse(id)).toList());
    return Reply.done(
        m.get(changedMind ? "picker.vote-changed" : "picker.voted", "choice", seed.scrub(label)));
  }

  private void castEvent(PickerState.Round round) {
    Map<String, Integer> counts = new LinkedHashMap<>();
    round.count().counts().forEach(c -> counts.put(c.choice(), c.votes()));
    events.accept(
        new SeasonsEvent.VoteCast(
            clock.instant(), "picker:" + round.number(), counts, round.ballots().size()));
  }

  // Moderators' actions

  public Reply pinning(boolean open, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    save(now.withPinning(open));
    audit.record(by, "picker-pinning", "season " + now.season(), open ? "open" : "shut", "");
    changedEvent(now);
    return Reply.done(m.get(open ? "picker.pinning-opened" : "picker.pinning-closed"));
  }

  public Reply rename(String id, String name, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (now.pin(id).filter(p -> !p.removed()).isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", id));
    }
    String clean = clean(name);
    save(now.mapPin(id, p -> p.withName(clean)));
    audit.record(by, "picker-rename", id, "renamed", clean);
    changedEvent(now);
    return Reply.done(m.get("picker.renamed", "pin", id, "name", clean));
  }

  public Reply merge(String id, String into, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (id.equals(into)
        || now.pin(id).filter(p -> !p.removed() && p.mergedInto().isEmpty()).isEmpty()
        || now.pin(into).filter(p -> !p.removed() && p.mergedInto().isEmpty()).isEmpty()) {
      return Reply.refused(m.get("picker.no-merge", "pin", id, "into", into));
    }
    if (now.voting().map(r -> r.candidates().contains(id)).orElse(false)) {
      return Reply.refused(m.get("picker.on-ballot", "pin", id));
    }
    save(now.mapPin(id, p -> p.mergedInto(into)));
    audit.record(by, "picker-merge", id, "merged", "into " + into);
    changedEvent(now);
    return Reply.done(m.get("picker.merged", "pin", id, "into", into));
  }

  /** Marks a pin "bypass warnings", with a reason, audited; {@code off} takes it back. */
  public Reply bypass(String id, String reason, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (now.pin(id).filter(p -> !p.removed()).isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", id));
    }
    String why = clean(reason);
    if (why.isEmpty()) {
      return Reply.refused(m.get("picker.bypass-reason"));
    }
    if (why.equalsIgnoreCase("off")) {
      save(now.mapPin(id, p -> p.withBypass(Optional.empty())));
      audit.record(by, "picker-bypass", id, "taken back", "");
      changedEvent(now);
      return Reply.done(m.get("picker.bypass-off", "pin", id));
    }
    PickerMap.Verdict verdict = now.pin(id).map(p -> verdict(p.x(), p.z())).orElseThrow();
    save(
        now.mapPin(
            id, p -> p.withBypass(Optional.of(new PickerState.Bypass(why, by, clock.instant())))));
    audit.record(
        by,
        "picker-bypass",
        id,
        "bypassed",
        why
            + " (warnings: "
            + String.join("; ", verdict.warnings().stream().map(Messages::plain).toList())
            + ")");
    changedEvent(now);
    return Reply.done(m.get("picker.bypassed", "pin", id, "reason", why));
  }

  /**
   * Starts a round: {@code single}, {@code shortlist} or {@code final}, one vote or ranked, timed.
   * A final waits for its candidates' previews unless started anyway.
   */
  public Reply startRound(
      PickerState.RoundKind kind,
      Optional<Tally.Method> method,
      Optional<Duration> time,
      OptionalInt through,
      boolean anyway,
      String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (now.voting().isPresent()) {
      return Reply.refused(m.get("picker.round-open"));
    }
    List<String> candidates;
    if (kind == PickerState.RoundKind.FINAL) {
      Optional<PickerState.Round> last = now.lastRound();
      if (last.isEmpty() || last.get().outcome().isEmpty()) {
        return Reply.refused(m.get("picker.no-shortlist"));
      }
      Tally.Outcome outcome = last.get().outcome().get();
      candidates =
          last.get().kind() == PickerState.RoundKind.SHORTLIST
              ? outcome.top(last.get().through())
              : outcome.leaders();
      if (candidates.size() < 2) {
        return Reply.refused(m.get("picker.no-shortlist"));
      }
      List<String> rendering =
          candidates.stream()
              .filter(id ->
                  now.pin(id)
                      .map(p ->
                          p.preview().state() == PickerState.PreviewState.QUEUED
                              || p.preview().state() == PickerState.PreviewState.RENDERING)
                      .orElse(false))
              .toList();
      if (!rendering.isEmpty() && !anyway) {
        return Reply.refused(
            m.get("picker.previews-rendering", "pins", String.join(", ", rendering)));
      }
    } else {
      candidates = now.standing().stream().map(PickerState.Pin::id).toList();
      if (candidates.size() < 2) {
        return Reply.refused(m.get("picker.too-few-pins"));
      }
    }
    Duration lasts = time.orElse(settings().round());
    Instant at = clock.instant();
    PickerState.Round round =
        new PickerState.Round(
            now.rounds().size() + 1,
            kind,
            method.orElse(Tally.Method.ONE_VOTE),
            candidates,
            through.orElse(settings().shortlist()),
            at,
            lasts.isZero() ? Optional.empty() : Optional.of(at.plus(lasts)),
            Optional.empty(),
            Map.of(),
            Optional.empty());
    save(now.withRound(round).withWinner(Optional.empty()));
    audit.record(
        by,
        "picker-round",
        "round " + round.number(),
        "started",
        kind.id() + ", " + round.method().id());
    String names =
        String.join(
            ", ",
            candidates.stream()
                .map(id -> now.pin(id).map(PickerState.Pin::label).orElse(id))
                .toList());
    announcer.broadcast(
        List.of(
            m.get(
                "picker.round-started",
                "round",
                Integer.toString(round.number()),
                "kind",
                m.text("picker.kind." + kind.id()),
                "pins",
                seed.scrub(names),
                "time",
                lasts.isZero() ? m.text("picker.untimed") : Durations.format(lasts))));
    if (kind == PickerState.RoundKind.FINAL) {
      announcer.discord(
          List.of(
              dashboard
                  .map(url ->
                      m.get(
                          "picker.discord.final", "pins", seed.scrub(names), "link", url + "/pick"))
                  .orElseGet(
                      () -> m.get("picker.discord.final-no-link", "pins", seed.scrub(names)))));
    }
    changedEvent(now);
    return Reply.done(m.get("picker.round-done", "round", Integer.toString(round.number())));
  }

  /** The presenter's view follows a pin, or none (a moderator's cue). */
  public Reply focus(Optional<String> pin, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (pin.isPresent() && now.pin(pin.get()).filter(p -> !p.removed()).isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", pin.get()));
    }
    focus = pin;
    changedEvent(now);
    return Reply.done(
        pin.map(id -> m.get("picker.focused", "pin", id))
            .orElseGet(() -> m.get("picker.unfocused")));
  }

  /** The presenter's map: flat or in 3D (a moderator's cue). */
  public Reply present(String view, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (!view.equals("flat") && !view.equals("perspective")) {
      return Reply.refused(m.get("picker.present-usage"));
    }
    presenterView = view;
    changedEvent(now);
    return Reply.done(m.get("picker.presenting", "view", m.text("picker.view." + view)));
  }

  /** Gives the open round more time. */
  public Reply extend(Duration more, String by) {
    Messages m = messages();
    PickerState now = state;
    Optional<PickerState.Round> round = now == null ? Optional.empty() : now.voting();
    if (now == null || round.isEmpty()) {
      return Reply.refused(m.get("picker.no-round"));
    }
    Instant from = round.get().endsAt().orElse(clock.instant());
    save(now.withRound(round.get().withEndsAt(Optional.of(from.plus(more)))));
    audit.record(
        by, "picker-extend", "round " + round.get().number(), "extended", Durations.format(more));
    changedEvent(now);
    return Reply.done(m.get("picker.extended", "time", Durations.format(more)));
  }

  /** Ends the open round and counts it. */
  public Reply endRound(String by) {
    Messages m = messages();
    PickerState now = state;
    Optional<PickerState.Round> open = now == null ? Optional.empty() : now.voting();
    if (now == null || open.isEmpty()) {
      return Reply.refused(m.get("picker.no-round"));
    }
    PickerState.Round round = open.get();
    Tally.Outcome outcome = round.count();
    PickerState.Round closed = round.closedAt(clock.instant(), outcome);
    PickerState next = now.withRound(closed);
    Optional<String> winner = Optional.empty();
    Message said;
    if (round.kind() == PickerState.RoundKind.SHORTLIST) {
      List<String> through = outcome.top(round.through());
      String names = labels(now, through);
      said = m.get("picker.shortlisted", "pins", names);
      announcer.discord(
          List.of(
              dashboard
                  .map(url ->
                      m.get("picker.discord.shortlist", "pins", names, "link", url + "/pick"))
                  .orElseGet(() -> m.get("picker.discord.shortlist-no-link", "pins", names))));
      for (String id : through) {
        next = queuePreview(next, id);
      }
    } else if (outcome.winner().isPresent()) {
      winner = outcome.winner();
      next =
          next.withWinner(
              Optional.of(new PickerState.Decision(winner.get(), "vote", by, clock.instant())));
      said = m.get("picker.round-won", "name", labels(now, List.of(winner.get())));
    } else if (outcome.tie()) {
      said = m.get("picker.round-tie", "pins", labels(now, outcome.leaders()));
    } else {
      said = m.get("picker.round-empty");
    }
    save(next);
    audit.record(
        by,
        "picker-round",
        "round " + round.number(),
        "closed",
        outcome.counts().stream()
            .map(c -> c.choice() + "=" + c.votes())
            .reduce((a, b) -> a + " " + b)
            .orElse(""));
    announcer.broadcast(List.of(said));
    events.accept(
        new SeasonsEvent.VoteClosed(
            clock.instant(), "picker:" + round.number(), winner, winner.isPresent()));
    if (winner.isPresent()) {
      announceWinner(next, winner.get());
    }
    fire();
    return Reply.done(said);
  }

  private String labels(PickerState now, List<String> ids) {
    return seed.scrub(
        String.join(
            ", ",
            ids.stream().map(id -> now.pin(id).map(PickerState.Pin::label).orElse(id)).toList()));
  }

  /** Breaks a tie in the last round: a moderator's choice among the tied, audited. */
  public Reply breakTie(String id, String by) {
    Messages m = messages();
    PickerState now = state;
    Optional<PickerState.Round> last = now == null ? Optional.empty() : now.lastRound();
    if (now == null
        || last.isEmpty()
        || last.get().outcome().isEmpty()
        || !last.get().outcome().get().tie()) {
      return Reply.refused(m.get("picker.no-tie"));
    }
    if (!last.get().outcome().get().leaders().contains(id)) {
      return Reply.refused(m.get("picker.not-tied", "pin", id));
    }
    PickerState next =
        now.withWinner(Optional.of(new PickerState.Decision(id, "tie-break", by, clock.instant())));
    save(next);
    audit.record(
        by,
        "picker-tie",
        id,
        "chosen",
        "tie between " + String.join(", ", last.get().outcome().get().leaders()));
    announceWinner(next, id);
    changedEvent(now);
    return Reply.done(m.get("picker.round-won", "name", labels(now, List.of(id))));
  }

  /** A moderator picks the winner outright, audited. */
  public Reply pickWinner(String id, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    if (now.pin(id).filter(p -> !p.removed()).isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", id));
    }
    if (now.voting().isPresent()) {
      return Reply.refused(m.get("picker.round-open"));
    }
    PickerState next =
        now.withWinner(Optional.of(new PickerState.Decision(id, "moderator", by, clock.instant())));
    save(next);
    audit.record(by, "picker-winner", id, "picked", "");
    announceWinner(next, id);
    changedEvent(now);
    return Reply.done(m.get("picker.round-won", "name", labels(now, List.of(id))));
  }

  private void announceWinner(PickerState now, String id) {
    Messages m = messages();
    String name = labels(now, List.of(id));
    String season = Integer.toString(now.season());
    announcer.broadcast("picker.winner", "season", season, "name", name);
    announcer.discord(List.of(m.get("picker.discord.result", "season", season, "name", name)));
    announcer.admins(SeasonsConfigNodes.ADMIN, "picker.accept-offer", "name", name);
  }

  /**
   * Enters a Discord-chat tally as votes "by moderator", marked and audited, for players who voted
   * there instead.
   */
  public Reply tally(String id, int count, String by) {
    Messages m = messages();
    PickerState now = state;
    Optional<PickerState.Round> round = now == null ? Optional.empty() : now.voting();
    if (now == null || round.isEmpty()) {
      return Reply.refused(m.get("picker.no-round"));
    }
    if (!round.get().candidates().contains(id)) {
      return Reply.refused(m.get("picker.not-on-ballot", "pin", id));
    }
    PickerState.Round next = round.get();
    int already =
        (int) next.ballots().values().stream().filter(b -> b.byModerator().isPresent()).count();
    for (int i = 0; i < count; i++) {
      int n = already + i + 1;
      UUID synthetic =
          UUID.nameUUIDFromBytes(
              ("seasons:picker:" + now.season() + ":" + next.number() + ":tally:" + n)
                  .getBytes(StandardCharsets.UTF_8));
      next =
          next.withBallot(
              new PickerState.Ballot(
                  synthetic,
                  m.text("picker.tally-name", "n", Integer.toString(n)),
                  List.of(id),
                  Optional.of(by),
                  clock.instant()));
    }
    save(now.withRound(next));
    audit.record(
        by, "picker-tally", id, "entered", count + " votes by moderator in round " + next.number());
    castEvent(next);
    fire();
    return Reply.done(m.get("picker.tallied", "count", Integer.toString(count), "pin", id));
  }

  /** Raises or lowers the previews' budget. */
  public Reply budget(int chunks, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || !now.running()) {
      return Reply.refused(m.get("picker.not-open"));
    }
    save(now.withBudget(Math.max(0, chunks)));
    audit.record(by, "picker-budget", "season " + now.season(), "set", Integer.toString(chunks));
    changedEvent(now);
    return Reply.done(
        m.get(
            "picker.budget-set",
            "budget",
            Integer.toString(chunks),
            "used",
            Integer.toString(previews.used())));
  }

  // Suggestions and previews

  /**
   * Suggests good starts: spread around the ring, each in good land near a stronghold, with
   * different biomes, scored by how varied the land around them is. Before the picker night they
   * wait in a closed picker, and come with it when it opens.
   */
  public Reply suggest(String by) {
    Messages m = messages();
    Optional<Survey.Result> surveyed = survey.result();
    PickerState now = state;
    if (now == null || (now.season() != nextSeason() && !now.running())) {
      now =
          PickerState.open(nextSeason(), clock.instant(), by, settings().previewBudget())
              .withClosed(clock.instant());
    }
    if (surveyed.isEmpty()) {
      if (running().isEmpty()) {
        SeasonsConfig.Picker s = settings();
        survey.ensure(
            s.ringTo() + s.oldSeasonMargin(),
            Math.max(16, s.resolution()),
            s.biomes(),
            s.ringFrom(),
            s.ringTo(),
            made -> {
              cachedMap = null;
              cachedPatches = List.of();
            });
      }
      return Reply.refused(m.get("picker.surveying", "progress", percent(survey.progress())));
    }
    PickerMap map = map();
    List<int[]> picked = Suggestions.pick(map, surveyed.get(), settings().suggestions());
    PickerState next =
        now.withPins(now.pins().stream().filter(p -> !p.suggested() || p.removed()).toList());
    for (int[] spot : picked) {
      String id = next.nextSuggestionId();
      String biome =
          surveyed.get().biome(spot[0], spot[1]).map(PickerService::biomeName).orElse("");
      next =
          next.withPin(
              new PickerState.Pin(
                  id,
                  m.text("picker.suggested-name", "biome", biome),
                  spot[0],
                  spot[1],
                  Optional.empty(),
                  true,
                  clock.instant(),
                  Optional.empty(),
                  Optional.empty(),
                  false,
                  PickerState.Preview.NONE));
    }
    save(next);
    audit.record(
        by,
        "picker-suggest",
        "season " + next.season(),
        "suggested",
        Integer.toString(picked.size()));
    changedEvent(next);
    return Reply.done(m.get("picker.suggested", "count", Integer.toString(picked.size())));
  }

  /** {@code minecraft:cherry_grove} as "Cherry grove". */
  static String biomeName(String id) {
    String bare = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
    String words = bare.replace('_', ' ');
    return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
  }

  private static String percent(double progress) {
    return Math.round(progress * 100) + "%";
  }

  /** Drops a suggestion, or any pin, before preparing. */
  public Reply dropSuggestion(String id, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null || now.pin(id).filter(p -> p.suggested() && !p.removed()).isEmpty()) {
      return Reply.refused(m.get("picker.no-pin", "pin", id));
    }
    save(now.mapPin(id, PickerState.Pin::asRemoved));
    audit.record(by, "picker-suggest", id, "dropped", "");
    changedEvent(now);
    return Reply.done(m.get("picker.suggestion-dropped", "pin", id));
  }

  /** Adds a suggestion of an admin's own. */
  public Reply addSuggestion(int x, int z, String name, String by) {
    Messages m = messages();
    PickerState now = state;
    if (now == null) {
      now =
          PickerState.open(nextSeason(), clock.instant(), by, settings().previewBudget())
              .withClosed(clock.instant());
    }
    String id = now.nextSuggestionId();
    PickerState next =
        now.withPin(
            new PickerState.Pin(
                id,
                clean(name),
                x,
                z,
                Optional.empty(),
                true,
                clock.instant(),
                Optional.empty(),
                Optional.empty(),
                false,
                PickerState.Preview.NONE));
    save(next);
    audit.record(by, "picker-suggest", id, "added", x + " " + z);
    changedEvent(next);
    return Reply.done(m.get("picker.suggestion-added", "pin", id));
  }

  /**
   * Prepares previews of the suggestions. The first time, it shows the server's game version and
   * asks the moderator to confirm it is the one the new season will run on.
   */
  public Reply prepare(boolean confirm, String by) {
    Messages m = messages();
    PickerState now = state;
    String version = platform.world().gameVersion();
    if (now == null || now.pins().stream().noneMatch(p -> p.suggested() && !p.removed())) {
      return Reply.refused(m.get("picker.no-suggestions"));
    }
    if (!confirm && !now.confirmedVersion().equals(Optional.of(version))) {
      return Reply.refused(m.get("picker.confirm-version", "version", version));
    }
    PickerState next = now.withConfirmedVersion(version);
    int queued = 0;
    for (PickerState.Pin pin : now.pins()) {
      if (pin.suggested()
          && !pin.removed()
          && pin.preview().state() != PickerState.PreviewState.READY) {
        next = queuePreview(next, pin.id());
        queued++;
      }
    }
    save(next);
    audit.record(
        by, "picker-prepare", "season " + next.season(), "queued", queued + " on " + version);
    changedEvent(next);
    return Reply.done(
        m.get(
            "picker.preparing",
            "count",
            Integer.toString(queued),
            "used",
            Integer.toString(previews.used()),
            "budget",
            Integer.toString(next.previewBudget())));
  }

  private void queueSuggestions(PickerState now) {
    PickerState next = now;
    for (PickerState.Pin pin : now.pins()) {
      if (pin.suggested()
          && !pin.removed()
          && pin.preview().state() == PickerState.PreviewState.NONE) {
        next = queuePreview(next, pin.id());
      }
    }
    save(next);
    fire();
  }

  /**
   * Queues a pin's preview within the budget; past it, the pin is marked so and stays on the
   * overview. A shortlisted pin's preview waits for the version to be confirmed once.
   */
  private PickerState queuePreview(PickerState now, String id) {
    Optional<PickerState.Pin> pin = now.pin(id);
    if (pin.isEmpty() || pin.get().preview().state() == PickerState.PreviewState.READY) {
      return now;
    }
    if (now.confirmedVersion().isEmpty()) {
      announcer.admins(
          PERMISSION_MODERATE, "picker.confirm-version", "version", platform.world().gameVersion());
      return now;
    }
    if (previews.used() >= now.previewBudget()) {
      return now.mapPin(
          id,
          p ->
              p.withPreview(
                  new PickerState.Preview(
                      PickerState.PreviewState.NO_BUDGET, 0, 0, Optional.empty())));
    }
    previews.queue(job(pin.get()));
    return now.mapPin(
        id,
        p ->
            p.withPreview(
                new PickerState.Preview(PickerState.PreviewState.QUEUED, 0, 0, Optional.empty())));
  }

  private Previews.Job job(PickerState.Pin pin) {
    return new Previews.Job(pin.id(), pin.x(), pin.z(), Math.max(16, settings().preview()));
  }

  private void previewed(Previews.Progress progress, String version) {
    PickerState now = state;
    if (now == null) {
      return;
    }
    PickerState.PreviewState s =
        progress.outOfBudget()
            ? PickerState.PreviewState.NO_BUDGET
            : progress.finished()
                ? PickerState.PreviewState.READY
                : PickerState.PreviewState.RENDERING;
    PickerState next =
        now.mapPin(
            progress.pin(),
            p ->
                p.withPreview(
                    new PickerState.Preview(
                        s, progress.done(), progress.total(), Optional.of(version))));
    save(next);
    if (progress.finished()) {
      changedEvent(next);
      if (progress.outOfBudget()) {
        announcer.admins(PERMISSION_MODERATE, "picker.budget-spent", "pin", progress.pin());
      }
    } else if (progress.done() % 32 == 0) {
      fire();
    }
  }

  // Accepting the winner

  /** The winning pin, once there is one. */
  public Optional<PickerState.Pin> winner(PickerState now) {
    return now.winner().flatMap(d -> now.pin(d.pin()));
  }

  /** The spawn candidate a winning pin becomes: {@code pick-<name>}. */
  static String candidateName(PickerState.Pin pin) {
    String slug =
        pin.label()
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");
    if (slug.isEmpty() || !Character.isLetter(slug.charAt(0))) {
      slug = pin.id();
    }
    String name = "pick-" + slug;
    return name.length() > 32 ? name.substring(0, 32).replaceAll("-+$", "") : name;
  }

  /**
   * {@code /season pick accept}: the winner becomes the next season's spawn candidate; with {@code
   * --confirm}, its spawn, with the stronghold recorded and the old world's zone drafted.
   */
  public void accept(CommandSource source, boolean confirm, Optional<String> bypassReason) {
    Messages m = messages();
    PickerState now = state;
    Accepting hooks = accepting;
    if (now == null || hooks == null) {
      source.reply(m.get("picker.not-open"));
      return;
    }
    Optional<PickerState.Pin> won = winner(now);
    if (won.isEmpty()) {
      source.reply(m.get("picker.no-winner"));
      return;
    }
    PickerState.Pin pin = won.get();
    PickerMap.Verdict verdict = verdict(pin.x(), pin.z());
    String by = source.player().map(this::nameOf).orElse("console");
    if (!verdict.good() && pin.bypass().isEmpty()) {
      if (bypassReason.isEmpty() || clean(bypassReason.get()).isEmpty()) {
        source.reply(
            m.get(
                "picker.accept-warned",
                "warnings",
                String.join("; ", verdict.warnings().stream().map(Messages::plain).toList())));
        return;
      }
      String why = clean(bypassReason.get());
      now =
          now.mapPin(
              pin.id(),
              p -> p.withBypass(Optional.of(new PickerState.Bypass(why, by, clock.instant()))));
      save(now);
      audit.record(by, "picker-bypass", pin.id(), "bypassed at accept", why);
    }
    String name = candidateName(pin);
    int next = now.season();
    if (!confirm) {
      PickerState was = now;
      var _ =
          platform
              .world()
              .surface(PickerMap.OVERWORLD, pin.x(), pin.z())
              .thenAccept(y ->
                  platform
                      .scheduler()
                      .runGlobal(() -> {
                        hooks.candidate(
                            source,
                            name,
                            new Position(
                                PickerMap.OVERWORLD, pin.x() + 0.5, y, pin.z() + 0.5, 0, 0));
                        source.reply(m.get("picker.accept-candidate", "name", name));
                        audit.record(by, "picker-accept", pin.id(), "candidate", name);
                        changedEvent(was);
                      }));
      return;
    }
    boolean isCandidate =
        config.get().season(next).map(f -> f.spawnCandidates().containsKey(name)).orElse(false);
    if (!isCandidate) {
      source.reply(m.get("picker.accept-first"));
      return;
    }
    hooks.spawn(source, name);
    pin.preview().version().ifPresent(v -> hooks.generatedOn(next, v));
    Optional<PickerMap.Stronghold> stronghold = map().nearestStronghold(pin.x(), pin.z());
    stronghold.ifPresent(s -> {
      long distance = Math.round(Math.hypot(s.x() - pin.x(), s.z() - pin.z()));
      String direction = compass(s.x() - pin.x(), s.z() - pin.z());
      source.reply(
          m.get(
              "picker.stronghold", "distance", PickerMap.blocks(distance), "direction", direction));
      audit.record(by, "picker-stronghold", name, "recorded", distance + " blocks " + direction);
    });
    int ending = next - 1;
    hooks.zone(source, "season-" + ending + "-land");
    PickerState done = now.withAccepted(clock.instant());
    save(done);
    audit.record(by, "picker-accept", pin.id(), "spawn", name);
    String label = labels(done, List.of(pin.id()));
    announcer.broadcast("picker.accepted", "season", Integer.toString(next), "name", label);
    announcer.discord(
        List.of(m.get("picker.discord.accepted", "season", Integer.toString(next), "name", label)));
    if (platform.world().pluginEnabled("Chunky")) {
      source.reply(m.get("picker.pregen-offer"));
    }
    if (settings().prune()) {
      source.reply(m.get("picker.prune-offer"));
    }
    changedEvent(done);
  }

  /** Runs Chunky around the accepted spawn, as the runbook's pre-generation step. */
  public Reply pregenerate(int radius, String by) {
    Messages m = messages();
    PickerState now = state;
    Optional<PickerState.Pin> won = now == null ? Optional.empty() : winner(now);
    if (now == null || won.isEmpty() || now.accepted().isEmpty()) {
      return Reply.refused(m.get("picker.accept-first"));
    }
    if (!platform.world().pluginEnabled("Chunky")) {
      return Reply.refused(m.get("picker.no-chunky"));
    }
    platform
        .world()
        .console("chunky world " + platform.world().worldName(PickerMap.OVERWORLD).orElse("world"));
    platform.world().console("chunky center " + won.get().x() + " " + won.get().z());
    platform.world().console("chunky radius " + radius);
    platform.world().console("chunky start");
    audit.record(by, "picker-pregen", won.get().id(), "started", "radius " + radius);
    return Reply.done(m.get("picker.pregen-started", "radius", PickerMap.blocks(radius)));
  }

  static String compass(int dx, int dz) {
    double angle = Math.toDegrees(Math.atan2(dx, -dz));
    String[] names = {
      "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"
    };
    int index = (int) Math.round(((angle % 360) + 360) % 360 / 45.0) % 8;
    return names[index];
  }

  /**
   * Warnings for launch and status: the winning preview was generated on another game version than
   * the one running now. Only its small patch is older; the rest generates fresh.
   */
  public List<Message> versionWarnings() {
    PickerState now = state;
    if (now == null || now.accepted().isEmpty()) {
      return List.of();
    }
    String running = platform.world().gameVersion();
    return winner(now)
        .flatMap(p -> p.preview().version())
        .filter(v -> !v.equals(running))
        .map(v ->
            List.of(messages().get("picker.version-changed", "preview", v, "running", running)))
        .orElse(List.of());
  }

  /** The pins of the next season's winner, and every other pin, for pruning. */
  public Set<String> losingPins() {
    PickerState now = state;
    if (now == null) {
      return Set.of();
    }
    Optional<String> won = winner(now).map(PickerState.Pin::id);
    Set<String> out = new HashSet<>();
    for (PickerState.Pin pin : now.pins()) {
      if (won.isEmpty() || !won.get().equals(pin.id())) {
        out.add(pin.id());
      }
    }
    return out;
  }

  /** The winning pin's place, for pruning to keep. */
  public Optional<int[]> winningSpot() {
    PickerState now = state;
    return now == null ? Optional.empty() : winner(now).map(p -> new int[] {p.x(), p.z()});
  }

  /** The season was launched: the picker closes. */
  public void launched() {
    PickerState now = state;
    if (now != null && now.running()) {
      previews.clear();
      save(now.withClosed(clock.instant()));
      fire();
    }
  }

  /** Who ran a command, by name. */
  public String by(CommandSource source) {
    return source.player().map(this::nameOf).orElse("console");
  }

  /** A command's typed time, such as {@code 10m}. */
  static Optional<Duration> time(String text) {
    try {
      return Optional.of(Durations.parse(text));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** The arguments a command got, or none. */
  static Arguments none() {
    return Arguments.NONE;
  }

  /** The names of the permission nodes the picker uses beyond its own. */
  static final class SeasonsConfigNodes {
    static final String ADMIN = "seasons.admin.season";

    private SeasonsConfigNodes() {}
  }

  /** The pins sorted for lists: suggestions first, then by id. */
  static List<PickerState.Pin> sorted(List<PickerState.Pin> pins) {
    return pins.stream()
        .sorted(
            Comparator.comparing((PickerState.Pin p) -> !p.suggested())
                .thenComparingInt(p -> Integer.parseInt(p.id().substring(1))))
        .toList();
  }

  /** For the season files' versions. */
  static String describe(SeasonFile.Game game) {
    return game.describe();
  }
}
