// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.Figure;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.snapshot.Measure;
import com.petepeterepeat.seasons.core.snapshot.Measures;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.slf4j.Logger;

/**
 * Live displays in the Hall (M14): podiums of the top three as mannequins, leaderboards, counters,
 * races, a firsts board and a season clock, each at a block of the hub, a gallery, a museum or a
 * display area ({@code /hof area}), which counts as Hall. Kept in {@code displays.yml}. A display
 * redraws only while someone is near, at most every {@code hof.displays.every}, and only when what
 * it shows changed; its numbers come from {@link Measures}, worked out off the server thread.
 * Players hidden from the leaderboards aren't named; alts aren't counted.
 *
 * <p>Showcase galleries ({@code showcase: <measure>}) are drawn here too: the cell nearest the Hall
 * shows whoever leads by the measure as a live figure, the next nearest the runner-up, and so on.
 * Nobody owns or decorates those cells during the season; at its end each is dealt to the player it
 * shows, and the gallery becomes an archive gallery.
 */
public final class HallDisplays {
  private static final Logger LOG = SeasonsLog.get();

  /** Every display's tag starts with this, then its id. */
  public static final String TAG = "hall-display/";

  /** The kinds of display. */
  public enum Kind {
    PODIUM,
    LEADERBOARD,
    COUNTER,
    RACE,
    FIRSTS,
    CLOCK;

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Kind> of(String word) {
      for (Kind kind : values()) {
        if (kind.id().equals(word.toLowerCase(Locale.ROOT))) {
          return Optional.of(kind);
        }
      }
      return Optional.empty();
    }

    /** Whether it shows a measure. */
    boolean measured() {
      return this == PODIUM || this == LEADERBOARD || this == COUNTER || this == RACE;
    }
  }

  /**
   * One display.
   *
   * @param at the block it stands on, its yaw the way it faces
   * @param measure what it shows, for a podium, leaderboard, counter or race
   * @param top how many it names
   * @param span this season, all seasons or a season's number
   * @param goal a race's finish line; empty for the measure's own (advancements: all of them)
   * @param fixed whether its text keeps the way it faces, like a sign, rather than turning to its
   *     reader (1.12.1)
   * @param scale its text's size, {@link #MIN_SCALE} to {@link #MAX_SCALE} (1.12.1)
   */
  public record Display(
      String id,
      Kind kind,
      Position at,
      Optional<String> measure,
      int top,
      String span,
      OptionalLong goal,
      boolean fixed,
      double scale) {
    public Display(
        String id,
        Kind kind,
        Position at,
        Optional<String> measure,
        int top,
        String span,
        OptionalLong goal) {
      this(id, kind, at, measure, top, span, goal, false, 1.0);
    }

    /** The same display standing elsewhere, or facing another way. */
    public Display at(Position where) {
      return new Display(id, kind, where, measure, top, span, goal, fixed, scale);
    }

    /** The same display with another facing and size. */
    public Display look(boolean nextFixed, double nextScale) {
      return new Display(id, kind, at, measure, top, span, goal, nextFixed, nextScale);
    }

    /** {@code viewer} or {@code fixed}. */
    public String facing() {
      return fixed ? FIXED : VIEWER;
    }
  }

  /** Text that turns to its reader: the default. */
  public static final String VIEWER = "viewer";

  /** Text that keeps the way the display faces, like a sign. */
  public static final String FIXED = "fixed";

  public static final double MIN_SCALE = 0.25;
  public static final double MAX_SCALE = 4.0;

  /**
   * A size typed for a display, if it is one: a number from {@link #MIN_SCALE} to {@link
   * #MAX_SCALE}.
   */
  static Optional<Double> scaleOf(String word) {
    try {
      double scale = Double.parseDouble(word);
      return scale >= MIN_SCALE && scale <= MAX_SCALE
          ? Optional.of(Math.round(scale * 100) / 100.0)
          : Optional.empty();
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  /** Whether a facing typed for a display is fixed, if it is a facing at all. */
  static Optional<Boolean> fixedOf(String word) {
    return switch (word.toLowerCase(Locale.ROOT)) {
      case FIXED -> Optional.of(true);
      case VIEWER -> Optional.of(false);
      default -> Optional.empty();
    };
  }

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final Measures measures;
  private final LiveHall live;
  private final HallRenderer renderer;
  private final SerialWriter writer;
  private final Path file;
  private final Clock clock;
  private final Executor serverThread;
  private final Map<String, Display> displays = new LinkedHashMap<>();
  private final Map<String, String> drawn = new HashMap<>();
  private final Map<String, Instant> next = new HashMap<>();
  private final Map<String, List<PlayerId>> shown = new HashMap<>();
  private final Map<String, Map<String, Display>> undos = new HashMap<>();
  private Optional<ScheduledTask> timer = Optional.empty();
  private final ViewerLines viewers;

  public HallDisplays(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      Measures measures,
      LiveHall live,
      HallRenderer renderer,
      SerialWriter writer,
      Path file,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.measures = measures;
    this.live = live;
    this.renderer = renderer;
    this.writer = writer;
    this.file = file;
    this.clock = clock;
    this.serverThread = platform.scheduler()::runGlobal;
    this.viewers = new ViewerLines(platform);
    load();
  }

  public void start() {
    timer = Optional.of(platform.scheduler().runGlobalRepeating(Duration.ofSeconds(1), this::tick));
  }

  public void stop() {
    timer.ifPresent(ScheduledTask::cancel);
    timer = Optional.empty();
    viewers.clear();
  }

  /** The displays, by id. */
  public Map<String, Display> displays() {
    return Map.copyOf(displays);
  }

  // Drawing

  /** Each second: displays and showcases due, near someone, worked out and drawn if changed. */
  void tick() {
    Instant now = clock.instant();
    Duration every = config.get().config().hof().displays().every();
    List<Position> watchers = new ArrayList<>();
    for (PlayerRef online : platform.players().online()) {
      watchers.add(platform.players().position(online.id()));
    }
    for (Display display : List.copyOf(displays.values())) {
      String key = "display:" + display.id();
      if (now.isBefore(next.getOrDefault(key, Instant.MIN)) || !near(display.at(), watchers)) {
        continue;
      }
      next.put(key, now.plus(every));
      var _ =
          planned(display)
              .thenAcceptAsync(
                  plan -> {
                    if (display.equals(displays.get(display.id()))
                        && !plan.key().equals(drawn.get(key))) {
                      drawn.put(key, plan.key());
                      draw(display, plan.parts());
                    }
                  },
                  serverThread)
              .exceptionally(failure -> {
                LOG.warn("Couldn't draw the Hall display {}", display.id(), failure);
                return null;
              });
    }
    hall.seasonState()
        .ifPresent(state -> {
          for (Gallery gallery : hall.seasonGalleries(state.season())) {
            if (gallery.showcase().isPresent()) {
              showcase(gallery, now, every, watchers);
            }
          }
        });
    viewers.tick(config.get().messages(), config.get().config().hof().live().radius());
  }

  private boolean near(Position at, List<Position> watchers) {
    int r = config.get().config().hof().live().radius();
    for (Position w : watchers) {
      if (w.dimension().equals(at.dimension())
          && Math.hypot(Math.hypot(w.x() - at.x(), w.z() - at.z()), w.y() - at.y()) <= r) {
        return true;
      }
    }
    return false;
  }

  /** Forgets what everything drew, so the next ticks draw it again. */
  public void redrawAll() {
    drawn.clear();
    next.clear();
  }

  /** How high above a podium figure's feet its place text stands, over its head. */
  static final double PODIUM_TEXT = 2.1;

  /** How tall a place's two lines are at size 1, with room to spare. */
  static final double PODIUM_LINES = 0.75;

  /** One display's parts and a key of what it shows. */
  record Plan(List<Part> parts, String key) {}

  /** A text line block or a figure, relative to the display's block. */
  sealed interface Part {
    record Text(double right, double up, Message text) implements Part {}

    record Standing(
        double right, double up, PlayerId player, String name, List<Optional<NeutralItem>> gear)
        implements Part {}
  }

  private CompletableFuture<Plan> planned(Display display) {
    Messages messages = config.get().messages();
    if (display.kind() == Kind.FIRSTS) {
      return CompletableFuture.completedFuture(firstsPlan(display, messages));
    }
    if (display.kind() == Kind.CLOCK) {
      return CompletableFuture.completedFuture(clockPlan(messages));
    }
    Optional<Measure> measure = display.measure().flatMap(Measure::parse);
    Optional<Measure.Span> span = Measure.Span.of(display.span());
    if (measure.isEmpty() || span.isEmpty()) {
      return CompletableFuture.completedFuture(
          new Plan(
              List.of(
                  new Part.Text(0, 1.5, messages.get("hof.display.broken", "id", display.id()))),
              "broken"));
    }
    return measures
        .board(measure.get(), span.get())
        .thenApplyAsync(
            board -> measuredPlan(display, measure.get(), board, messages), serverThread);
  }

  private Plan measuredPlan(
      Display display, Measure measure, Measures.Board board, Messages messages) {
    String label = label(measure, messages);
    String spanText = spanText(display.span(), messages);
    List<Message> header = new ArrayList<>();
    header.add(messages.get("hof.display.title", "measure", label, "span", spanText));
    board
        .since()
        .ifPresent(at ->
            header.add(
                messages.get(
                    "hof.display.since",
                    "day",
                    HumanTime.day(at.atZone(java.time.ZoneId.systemDefault())))));
    List<Measures.Standing> named = board.shown();
    List<Part> parts = new ArrayList<>();
    StringBuilder key = new StringBuilder(display.kind().id()).append('|').append(label);
    switch (display.kind()) {
      case COUNTER -> {
        String total = number(measure, board.total(), messages);
        List<Message> lines = new ArrayList<>(header);
        lines.add(messages.get("hof.display.counter", "value", total));
        parts.add(new Part.Text(0, 1.5, Message.lines(lines)));
        key.append(total);
      }
      case LEADERBOARD -> {
        if (display.equals(displays.get(display.id()))) {
          viewers.standings(
              display.id(),
              display.at(),
              display.top(),
              board,
              (v, m) -> number(measure, v, m),
              display.scale(),
              display.fixed());
        }
        List<Message> lines = new ArrayList<>(header);
        int n = Math.min(display.top(), named.size());
        for (int i = 0; i < n; i++) {
          Measures.Standing s = named.get(i);
          String value = number(measure, s.value(), messages);
          lines.add(
              messages.get(
                  "hof.display.line",
                  "rank",
                  Integer.toString(i + 1),
                  "name",
                  s.player().name(),
                  "value",
                  value));
          key.append('|').append(s.player().name()).append('=').append(value);
        }
        if (n == 0) {
          lines.add(messages.get("hof.display.nobody"));
        }
        parts.add(new Part.Text(0, 1.5, Message.lines(lines)));
      }
      case RACE -> {
        long goal =
            display.goal().isPresent()
                ? display.goal().getAsLong()
                : measure.kind() == Measure.Kind.ADVANCEMENTS
                    ? Math.max(1, measures.advancementCount())
                    : Math.max(1, named.isEmpty() ? 1 : named.getFirst().value());
        List<Message> lines = new ArrayList<>(header);
        int n = Math.min(display.top(), named.size());
        for (int i = 0; i < n; i++) {
          Measures.Standing s = named.get(i);
          int filled = (int) Math.min(10, Math.round(10.0 * s.value() / goal));
          lines.add(
              messages.get(
                  "hof.display.race",
                  "name",
                  s.player().name(),
                  "bar",
                  "▮".repeat(filled) + "▯".repeat(10 - filled),
                  "value",
                  Long.toString(s.value()),
                  "goal",
                  Long.toString(goal)));
          key.append('|').append(s.player().name()).append('=').append(s.value());
        }
        if (n == 0) {
          lines.add(messages.get("hof.display.nobody"));
        }
        parts.add(new Part.Text(0, 1.5, Message.lines(lines)));
      }
      case PODIUM -> {
        // The title stands above the first place's text, however big the text is (1.12.1).
        parts.add(
            new Part.Text(
                0, 1.0 + PODIUM_TEXT + PODIUM_LINES * display.scale(), Message.lines(header)));
        double[][] places = {{0, 1.0}, {-1.5, 0.5}, {1.5, 0}};
        for (int i = 0; i < Math.min(3, named.size()); i++) {
          Measures.Standing s = named.get(i);
          List<Optional<NeutralItem>> gear = live.gearShown(s.id());
          String value = number(measure, s.value(), messages);
          parts.add(new Part.Standing(places[i][0], places[i][1], s.id(), s.player().name(), gear));
          parts.add(
              new Part.Text(
                  places[i][0],
                  places[i][1] + PODIUM_TEXT,
                  messages.get(
                      "hof.display.place",
                      "rank",
                      Integer.toString(i + 1),
                      "name",
                      s.player().name(),
                      "value",
                      value)));
          key.append('|').append(s.player().name()).append('=').append(value).append('/');
          gear.forEach(
              g -> key.append(g.map(item -> Integer.toString(item.hashCode())).orElse("-")));
        }
      }
      default -> {}
    }
    return new Plan(parts, key.toString());
  }

  private Plan firstsPlan(Display display, Messages messages) {
    Optional<SeasonState> state = hall.seasonState();
    int season = state.map(SeasonState::season).orElse(0);
    List<SeasonFirst> firsts = new ArrayList<>(state.map(s -> s.firsts(season)).orElse(List.of()));
    firsts.sort(java.util.Comparator.comparing(SeasonFirst::at).reversed());
    List<Message> lines = new ArrayList<>();
    lines.add(
        messages.get(
            "hof.display.firsts",
            "season",
            Integer.toString(season),
            "count",
            Integer.toString(firsts.size())));
    StringBuilder key = new StringBuilder("firsts");
    for (SeasonFirst first : firsts.subList(0, Math.min(display.top(), firsts.size()))) {
      lines.add(messages.get("hof.display.first", "first", first.label(), "name", first.name()));
      key.append('|').append(first.key());
    }
    if (firsts.isEmpty()) {
      lines.add(messages.get("hof.display.no-firsts"));
    }
    return new Plan(List.of(new Part.Text(0, 1.5, Message.lines(lines))), key.toString());
  }

  private Plan clockPlan(Messages messages) {
    Optional<SeasonState> state = hall.seasonState();
    if (state.isEmpty()) {
      return new Plan(List.of(), "none");
    }
    SeasonState s = state.get();
    Instant now = clock.instant();
    long day = s.launchedAt().map(at -> Duration.between(at, now).toDays() + 1).orElse(1L);
    List<Message> lines = new ArrayList<>();
    lines.add(
        messages.get(
            "hof.display.clock",
            "season",
            Integer.toString(s.season()),
            "day",
            Long.toString(day)));
    String coming = "";
    if (s.plannedEnd().isPresent()) {
      Duration left = Duration.between(now, s.plannedEnd().get().toInstant());
      if (!left.isNegative()) {
        coming = HumanTime.roughly(messages, left);
        lines.add(messages.get("hof.display.ends-in", "time", coming));
      }
    }
    return new Plan(
        List.of(new Part.Text(0, 1.5, Message.lines(lines))),
        s.season() + "|" + day + "|" + coming);
  }

  /**
   * Clears a display's entities and spawns its parts, one a step on the renderer's budgeted queue,
   * so a podium's figures never take a tick together (A43). Server thread.
   */
  private void draw(Display display, List<Part> parts) {
    var _ = renderer.submit(() -> steps(display, parts));
  }

  private List<Runnable> steps(Display display, List<Part> parts) {
    Position at = display.at();
    String tag = TAG + display.id();
    platform
        .displays()
        .removeTagged(
            Position.of(at.dimension(), at.blockX() - 4, at.blockY() - 1, at.blockZ() - 4),
            Position.of(at.dimension(), at.blockX() + 4, at.blockY() + 12, at.blockZ() + 4),
            tag);
    boolean stand = !platform.capabilities().has(Capability.MANNEQUINS);
    double yaw = Math.toRadians(at.yaw());
    // To the display's right, as seen by someone it faces.
    double rx = -Math.cos(yaw);
    double rz = -Math.sin(yaw);
    List<Runnable> steps = new ArrayList<>();
    for (Part part : parts) {
      switch (part) {
        case Part.Text text -> {
          Position where =
              new Position(
                  at.dimension(),
                  at.blockX() + 0.5 + rx * text.right(),
                  at.blockY() + 1 + text.up(),
                  at.blockZ() + 0.5 + rz * text.right(),
                  at.yaw(),
                  0);
          steps.add(() -> {
            var _ =
                platform
                    .displays()
                    .spawnText(where, text.text(), tag, display.scale(), display.fixed());
          });
        }
        case Part.Standing figure -> {
          Position where =
              new Position(
                  at.dimension(),
                  at.blockX() + 0.5 + rx * figure.right(),
                  at.blockY() + 1 + figure.up(),
                  at.blockZ() + 0.5 + rz * figure.right(),
                  at.yaw(),
                  0);
          List<Optional<NeutralItem>> gear = new ArrayList<>(figure.gear());
          if (stand && !gear.isEmpty()) {
            gear.set(0, Optional.empty());
          }
          Figure drawnAs =
              new Figure(
                  where,
                  // Nameless: the podium's own text names each place (1.12.1).
                  Figure.NAMELESS,
                  Optional.empty(),
                  gear,
                  tag,
                  stand ? Figure.Kind.ARMOUR_STAND : Figure.Kind.MANNEQUIN,
                  Optional.empty(),
                  Optional.of(figure.player()));
          steps.add(() -> {
            var _ = platform.displays().spawnFigure(drawnAs);
          });
        }
      }
    }
    return steps;
  }

  private void clear(Display display) {
    Position at = display.at();
    platform
        .displays()
        .removeTagged(
            Position.of(at.dimension(), at.blockX() - 4, at.blockY() - 1, at.blockZ() - 4),
            Position.of(at.dimension(), at.blockX() + 4, at.blockY() + 12, at.blockZ() + 4),
            TAG + display.id());
    drawn.remove("display:" + display.id());
    viewers.forget(display.id());
  }

  // Showcases

  private void showcase(Gallery gallery, Instant now, Duration every, List<Position> watchers) {
    String key = "showcase:" + gallery.id();
    if (now.isBefore(next.getOrDefault(key, Instant.MIN))) {
      return;
    }
    List<HallService.CellRef> cells = new ArrayList<>();
    for (Cell cell : gallery.cells()) {
      if (cell.bounds().isPresent()) {
        cells.add(new HallService.CellRef(gallery, cell));
      }
    }
    if (cells.isEmpty()) {
      return;
    }
    // The standings are kept fresh whether or not anyone watches, so the season's end deals the
    // cells by them even if nobody came by since a restart (review R3); drawing waits for a
    // watcher.
    boolean watched =
        watchers.stream().anyMatch(w -> cells.stream().anyMatch(c -> near(middle(c), List.of(w))));
    next.put(key, now.plus(every));
    Optional<Measure> measure = gallery.showcase().flatMap(Measure::parse);
    if (measure.isEmpty()) {
      return;
    }
    var _ =
        measures
            .board(measure.get(), new Measure.Span.This())
            .thenAcceptAsync(
                board -> {
                  List<HallService.CellRef> places = hall.nearestFirst(cells);
                  List<PlayerId> leaders = new ArrayList<>();
                  for (Measures.Standing s : board.shown()) {
                    if (leaders.size() < places.size()) {
                      leaders.add(s.id());
                    }
                  }
                  shown.put(gallery.id(), leaders);
                  if (!watched) {
                    return;
                  }
                  for (int i = 0; i < places.size(); i++) {
                    HallService.CellRef place = places.get(i);
                    Optional<PlayerId> who =
                        i < leaders.size() ? Optional.of(leaders.get(i)) : Optional.empty();
                    String look =
                        who.flatMap(p -> live.look(showing(place, p)).map(LiveHall.Look::key))
                            .orElse("");
                    String cellKey = key + "/" + place.cell().id();
                    String now2 = who.map(p -> p.uuid() + "|" + look).orElse("empty");
                    if (!now2.equals(drawn.get(cellKey))) {
                      drawn.put(cellKey, now2);
                      if (who.isPresent()) {
                        var _ = renderer.renderAs(place, who.get());
                      } else {
                        renderer.clear(place);
                      }
                    }
                  }
                },
                serverThread);
  }

  private static Position middle(HallService.CellRef ref) {
    Bounds b = ref.cell().bounds().orElseThrow();
    return Position.of(
        b.dimension(), (b.minX() + b.maxX()) / 2.0, b.minY(), (b.minZ() + b.maxZ()) / 2.0);
  }

  /** A showcase cell as if the player it shows owned it, for drawing; never saved. */
  static HallService.CellRef showing(HallService.CellRef ref, PlayerId player) {
    return new HallService.CellRef(
        ref.gallery(), ref.cell().withOwner(ref.gallery().season(), Optional.of(player)));
  }

  /** Who a showcase cell shows now, if anyone: for the reconciler. */
  public Optional<PlayerId> shownIn(HallService.CellRef ref) {
    List<PlayerId> leaders = shown.getOrDefault(ref.gallery().id(), List.of());
    List<HallService.CellRef> places = new ArrayList<>();
    for (Cell cell : ref.gallery().cells()) {
      if (cell.bounds().isPresent()) {
        places.add(new HallService.CellRef(ref.gallery(), cell));
      }
    }
    places = hall.nearestFirst(places);
    for (int i = 0; i < places.size() && i < leaders.size(); i++) {
      if (places.get(i).cell().id().equals(ref.cell().id())) {
        return Optional.of(leaders.get(i));
      }
    }
    return Optional.empty();
  }

  /**
   * The season is ending: each showcase cell is dealt to the player it shows (unless they have a
   * cell already), and the gallery stops being a showcase, so they are archived there.
   */
  public void seasonEnding(int season) {
    for (Gallery gallery : hall.seasonGalleries(season)) {
      if (gallery.showcase().isEmpty()) {
        continue;
      }
      List<HallService.CellRef> places = new ArrayList<>();
      for (Cell cell : gallery.cells()) {
        if (cell.bounds().isPresent()) {
          places.add(new HallService.CellRef(gallery, cell));
        }
      }
      places = hall.nearestFirst(places);
      List<PlayerId> leaders = shown.getOrDefault(gallery.id(), List.of());
      Gallery next = gallery.withSettings(gallery.settings().withShowcase(Optional.empty()));
      int place = 0;
      for (PlayerId leader : leaders) {
        if (place >= places.size()) {
          break;
        }
        if (hall.cellOf(leader, season).isPresent()) {
          continue;
        }
        Cell cell = places.get(place++).cell();
        next = next.withCell(cell.withOwner(season, Optional.of(leader)));
      }
      LOG.info("Showcase {} fixed at the season's end: dealt to {}", gallery.id(), leaders);
      var _ = hall.save(next);
    }
  }

  // Commands

  /** {@code /hof display|area|gallery showcase} ({@link HallDisplayCommands}). */
  public CommandNode root() {
    return HallDisplayCommands.root(this);
  }

  void add(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String id = arguments.string("id");
    if (!GalleryFiles.ID.matcher(id).matches()) {
      source.reply(messages.get("hof.bad-id"));
      return;
    }
    if (displays.containsKey(id)) {
      source.reply(messages.get("hof.display.exists", "id", id));
      return;
    }
    Optional<Kind> kind = Kind.of(arguments.string("kind"));
    if (kind.isEmpty()) {
      source.reply(messages.get("hof.display.bad-kind", "kind", arguments.string("kind")));
      return;
    }
    List<String> words =
        com.petepeterepeat.seasons.core.command.Words.of(
            arguments.optionalString("options").orElse(""));
    Optional<String> measure = Optional.empty();
    int top = kind.get() == Kind.PODIUM ? 3 : 5;
    String span = "this";
    OptionalLong goal = OptionalLong.empty();
    boolean fixed = false;
    double scale = 1.0;
    Optional<String> typedAt = Optional.empty();
    for (int i = 0; i < words.size(); i++) {
      String word = words.get(i);
      String value = i + 1 < words.size() ? words.get(i + 1) : "";
      try {
        switch (word) {
          case "--top" -> {
            top = Math.max(1, Math.min(10, Integer.parseInt(value)));
            i++;
          }
          case "--season" -> {
            if (Measure.Span.of(value).isEmpty()) {
              source.reply(messages.get("hof.display.bad-span", "span", value));
              return;
            }
            span = value;
            i++;
          }
          case "--at" -> {
            if (i + 3 >= words.size()) {
              source.reply(messages.get("hof.display.bad-position"));
              return;
            }
            typedAt =
                Optional.of(words.get(i + 1) + " " + words.get(i + 2) + " " + words.get(i + 3));
            i += 3;
          }
          case "--goal" -> {
            goal = OptionalLong.of(Math.max(1, Long.parseLong(value)));
            i++;
          }
          case "--facing" -> {
            Optional<Boolean> typed = fixedOf(value);
            if (typed.isEmpty()) {
              source.reply(messages.get("hof.display.bad-facing", "facing", value));
              return;
            }
            fixed = typed.get();
            i++;
          }
          case "--scale" -> {
            Optional<Double> typed = scaleOf(value);
            if (typed.isEmpty()) {
              source.reply(messages.get("hof.display.bad-scale", "scale", value));
              return;
            }
            scale = typed.get();
            i++;
          }
          default -> {
            if (word.startsWith("--") || measure.isPresent()) {
              source.reply(messages.get("hof.display.bad-option", "option", word));
              return;
            }
            measure = Optional.of(word);
          }
        }
      } catch (NumberFormatException e) {
        source.reply(messages.get("hof.display.bad-option", "option", word + " " + value));
        return;
      }
    }
    if (kind.get().measured()) {
      if (measure.isEmpty()) {
        measure = Optional.of("play-time");
      }
      Optional<Measure> parsed = Measure.parse(measure.get());
      if (parsed.isEmpty() || !measures.available(parsed.get())) {
        source.reply(messages.get("hof.display.bad-measure", "measure", measure.get()));
        return;
      }
      Optional<Measure.Span> spanned = Measure.Span.of(span);
      if (spanned.isPresent() && !parsed.get().covers(spanned.get())) {
        source.reply(messages.get("hof.display.not-past", "measure", measure.get()));
        return;
      }
    } else if (measure.isPresent()) {
      source.reply(messages.get("hof.display.bad-option", "option", measure.get()));
      return;
    }
    Optional<Position> at = placeFor(source, typedAt);
    if (at.isEmpty()) {
      return;
    }
    Display made = new Display(id, kind.get(), at.get(), measure, top, span, goal, fixed, scale);
    change(source, () -> displays.put(id, made));
    source.reply(messages.get("hof.display.added", "id", id, "kind", kind.get().id()));
  }

  /**
   * Where a display goes: a typed block, else the block the admin looks at; facing them. It must be
   * in the Hall and not in a cell. Replies why not and returns empty.
   */
  private Optional<Position> placeFor(CommandSource source, Optional<String> typed) {
    Messages messages = messages();
    Optional<PlayerId> admin = source.player();
    Optional<Position> block;
    if (typed.isPresent() && !typed.get().isBlank()) {
      String[] xyz = typed.get().strip().split("\\s+", -1);
      if (xyz.length != 3) {
        source.reply(messages.get("hof.display.bad-position"));
        return Optional.empty();
      }
      try {
        String dimension =
            admin.map(p -> platform.players().position(p).dimension()).orElse(HallLayout.OVERWORLD);
        block =
            Optional.of(
                Position.of(
                    dimension,
                    Integer.parseInt(xyz[0]),
                    Integer.parseInt(xyz[1]),
                    Integer.parseInt(xyz[2])));
      } catch (NumberFormatException e) {
        source.reply(messages.get("hof.display.bad-position"));
        return Optional.empty();
      }
    } else if (admin.isPresent()) {
      block = platform.players().targetBlock(admin.get(), 8);
    } else {
      source.reply(messages.get("hof.player-only"));
      return Optional.empty();
    }
    if (block.isEmpty()) {
      source.reply(messages.get("hof.display.look-at"));
      return Optional.empty();
    }
    Optional<String> refused = refused(block.get());
    if (refused.isPresent()) {
      source.reply(messages.get(refused.get()));
      return Optional.empty();
    }
    Position b = block.get();
    float yaw = admin.map(p -> quarter(platform.players().position(p).yaw() + 180f)).orElse(0f);
    return Optional.of(new Position(b.dimension(), b.blockX(), b.blockY(), b.blockZ(), yaw, 0));
  }

  /**
   * Why a display may not stand on a block, as a message key: the block above it must be Hall and
   * not in a cell. Empty when it may.
   */
  Optional<String> refused(Position block) {
    Position above =
        Position.of(block.dimension(), block.blockX(), block.blockY() + 1, block.blockZ());
    if (!hall.inHall(above)) {
      return Optional.of("hof.display.not-in-hall");
    }
    if (hall.cellAt(above).isPresent()) {
      return Optional.of("hof.display.in-cell");
    }
    return Optional.empty();
  }

  /** A yaw rounded to a quarter turn, from 0 to 270. */
  static float quarter(float yaw) {
    return (float) (Math.round(((yaw % 360) + 360) % 360 / 90.0) * 90 % 360);
  }

  /** A display by id, if there is one. */
  Optional<Display> find(String id) {
    return Optional.ofNullable(displays.get(id));
  }

  /**
   * Stands a display on a block, facing a yaw, as one change {@code /hof undo} takes back (the
   * wand's move, 1.12.1). False, having said why, if it can't stand there.
   */
  boolean relocate(CommandSource source, String id, Position block, float yaw) {
    Display d = displays.get(id);
    if (d == null) {
      source.reply(messages().get("hof.display.no-such", "id", id));
      return true;
    }
    Optional<String> refused = refused(block);
    if (refused.isPresent()) {
      source.reply(messages().get(refused.get()));
      return false;
    }
    Position at =
        new Position(
            block.dimension(), block.blockX(), block.blockY(), block.blockZ(), quarter(yaw), 0);
    clear(d);
    change(source, () -> displays.put(id, d.at(at)));
    source.reply(
        messages()
            .get(
                "hof.display.moved-to",
                "id",
                id,
                "x",
                Integer.toString(at.blockX()),
                "y",
                Integer.toString(at.blockY()),
                "z",
                Integer.toString(at.blockZ())));
    return true;
  }

  /** Turns a display a quarter, as {@code /hof display turn} does. */
  void turn(CommandSource source, String id) {
    Optional<Display> found = display(source, id);
    if (found.isEmpty()) {
      return;
    }
    Display d = found.get();
    Position at = d.at();
    Position turned =
        new Position(at.dimension(), at.x(), at.y(), at.z(), (at.yaw() + 90) % 360, 0);
    clear(d);
    change(source, () -> displays.put(d.id(), d.at(turned)));
    next.remove("display:" + d.id());
    source.reply(messages().get("hof.display.turned", "id", d.id()));
  }

  /**
   * The display standing on a block or within a block of it, nearest first: what the wand's menu on
   * that block offers to move.
   */
  Optional<Display> standingNear(Position block) {
    @org.jspecify.annotations.Nullable Display best = null;
    double nearest = Double.MAX_VALUE;
    for (Display d : displays.values()) {
      Position at = d.at();
      if (!at.dimension().equals(block.dimension())
          || Math.abs(at.blockX() - block.blockX()) > 1
          || Math.abs(at.blockY() - block.blockY()) > 1
          || Math.abs(at.blockZ() - block.blockZ()) > 1) {
        continue;
      }
      double distance =
          Math.hypot(
              Math.hypot(at.blockX() - block.blockX(), at.blockZ() - block.blockZ()),
              at.blockY() - block.blockY());
      if (distance < nearest) {
        nearest = distance;
        best = d;
      }
    }
    return Optional.ofNullable(best);
  }

  void move(CommandSource source, Arguments arguments) {
    Optional<Display> found = display(source, arguments.string("id"));
    if (found.isEmpty()) {
      return;
    }
    Optional<Position> at = placeFor(source, arguments.optionalString("position"));
    if (at.isEmpty()) {
      return;
    }
    Display d = found.get();
    clear(d);
    change(source, () -> displays.put(d.id(), d.at(at.get())));
    source.reply(messages().get("hof.display.moved", "id", d.id()));
  }

  void turn(CommandSource source, Arguments arguments) {
    turn(source, arguments.string("id"));
  }

  /** {@code /hof display set <id> facing viewer|fixed} and {@code set <id> scale <n>} (1.12.1). */
  void set(CommandSource source, Arguments arguments) {
    Optional<Display> found = display(source, arguments.string("id"));
    if (found.isEmpty()) {
      return;
    }
    Display d = found.get();
    String what = arguments.string("what");
    String value = arguments.string("value");
    Display changed;
    if (what.equalsIgnoreCase("facing")) {
      Optional<Boolean> fixed = fixedOf(value);
      if (fixed.isEmpty()) {
        source.reply(messages().get("hof.display.bad-facing", "facing", value));
        return;
      }
      changed = d.look(fixed.get(), d.scale());
    } else if (what.equalsIgnoreCase("scale")) {
      Optional<Double> scale = scaleOf(value);
      if (scale.isEmpty()) {
        source.reply(messages().get("hof.display.bad-scale", "scale", value));
        return;
      }
      changed = d.look(d.fixed(), scale.get());
    } else {
      source.reply(messages().get("hof.display.bad-setting", "setting", what));
      return;
    }
    clear(d);
    change(source, () -> displays.put(d.id(), changed));
    next.remove("display:" + d.id());
    source.reply(
        messages()
            .get(
                "hof.display.set",
                "id",
                d.id(),
                "facing",
                changed.facing(),
                "scale",
                scaleText(changed.scale())));
  }

  static String scaleText(double scale) {
    return scale == Math.rint(scale)
        ? Long.toString(Math.round(scale))
        : String.format(Locale.ROOT, "%s", scale);
  }

  void remove(CommandSource source, Arguments arguments) {
    Optional<Display> found = display(source, arguments.string("id"));
    if (found.isEmpty()) {
      return;
    }
    clear(found.get());
    change(source, () -> displays.remove(found.get().id()));
    source.reply(messages().get("hof.display.removed", "id", found.get().id()));
  }

  void list(CommandSource source, Arguments arguments) {
    if (displays.isEmpty()) {
      source.reply(messages().get("hof.display.none"));
      return;
    }
    displays.values().forEach(d -> source.reply(describe(d)));
  }

  void info(CommandSource source, Arguments arguments) {
    display(source, arguments.string("id")).ifPresent(d -> source.reply(describe(d)));
  }

  private Message describe(Display d) {
    return messages()
        .get(
            "hof.display.info",
            "id",
            d.id(),
            "kind",
            d.kind().id(),
            "measure",
            d.measure().orElse("-"),
            "span",
            d.span(),
            "top",
            Integer.toString(d.top()),
            "at",
            d.at().blockX() + " " + d.at().blockY() + " " + d.at().blockZ(),
            "facing",
            d.facing(),
            "scale",
            scaleText(d.scale()));
  }

  private Optional<Display> display(CommandSource source, String id) {
    Display found = displays.get(id);
    if (found == null) {
      source.reply(messages().get("hof.display.no-such", "id", id));
    }
    return Optional.ofNullable(found);
  }

  /** Makes a change to the displays, remembers the source's undo, and saves. */
  private void change(CommandSource source, Runnable edit) {
    Map<String, Display> before = new LinkedHashMap<>(displays);
    edit.run();
    undos.put(undoKey(source), before);
    hall.claimDisplayUndo(source);
    save();
  }

  /** {@code /hof undo} after a display change: the displays as they were before it. */
  public void undo(CommandSource source) {
    Map<String, Display> before = undos.remove(undoKey(source));
    if (before == null) {
      source.reply(messages().get("hof.undo.nothing"));
      return;
    }
    displays.values().forEach(this::clear);
    displays.clear();
    displays.putAll(before);
    redrawAll();
    save();
    source.reply(messages().get("hof.display.undone"));
  }

  private static String undoKey(CommandSource source) {
    return source.player().map(p -> p.uuid().toString()).orElse("console");
  }

  void areaAdd(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String id = arguments.string("id");
    if (!GalleryFiles.ID.matcher(id).matches()) {
      source.reply(messages.get("hof.bad-id"));
      return;
    }
    if (source.player().isEmpty()) {
      source.reply(messages.get("hof.player-only"));
      return;
    }
    Optional<Bounds> box = selection.apply(source.player().get());
    if (box.isEmpty()) {
      source.reply(messages.get("hof.display-area.select"));
      return;
    }
    HallLayout layout = hall.layout();
    Bounds area = box.get();
    if (layout.hub().filter(h -> h.overlaps(area)).isPresent()) {
      source.reply(messages.get("hof.display-area.overlaps", "what", "the hub"));
      return;
    }
    for (Gallery gallery : hall.galleries()) {
      if (gallery.bounds().filter(b -> b.overlaps(area)).isPresent()) {
        source.reply(messages.get("hof.display-area.overlaps", "what", gallery.id()));
        return;
      }
    }
    for (Map.Entry<String, Bounds> other : layout.displayAreas().entrySet()) {
      if (!other.getKey().equals(id) && other.getValue().overlaps(area)) {
        source.reply(messages.get("hof.display-area.overlaps", "what", other.getKey()));
        return;
      }
    }
    var _ =
        hall.saveHall(layout.withDisplayArea(id, area))
            .thenRun(() ->
                source.reply(
                    messages.get("hof.display-area.added", "id", id, "size", area.size())));
  }

  void areaRemove(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    HallLayout layout = hall.layout();
    if (!layout.displayAreas().containsKey(id)) {
      source.reply(messages().get("hof.display-area.no-such", "id", id));
      return;
    }
    Bounds area = layout.displayAreas().get(id);
    for (Display d : displays.values()) {
      Position above =
          Position.of(d.at().dimension(), d.at().blockX(), d.at().blockY() + 1, d.at().blockZ());
      if (area.contains(above)) {
        source.reply(messages().get("hof.display-area.has-displays", "id", id, "display", d.id()));
        return;
      }
    }
    var _ =
        hall.saveHall(layout.withoutDisplayArea(id))
            .thenRun(() -> source.reply(messages().get("hof.display-area.removed", "id", id)));
  }

  void areaList(CommandSource source, Arguments arguments) {
    Map<String, Bounds> areas = hall.layout().displayAreas();
    if (areas.isEmpty()) {
      source.reply(messages().get("hof.display-area.none"));
      return;
    }
    areas.forEach((id, b) ->
        source.reply(messages().get("hof.display-area.line", "id", id, "box", b.describe())));
  }

  void showcaseSet(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    String id = arguments.string("gallery");
    Optional<Gallery> gallery = hall.gallery(id);
    if (gallery.isEmpty()) {
      source.reply(messages.get("hof.no-gallery", "gallery", id));
      return;
    }
    String word = arguments.string("measure");
    Optional<String> showcase = word.equalsIgnoreCase("off") ? Optional.empty() : Optional.of(word);
    if (showcase.isPresent()) {
      Optional<Measure> parsed = Measure.parse(word);
      if (parsed.isEmpty() || !measures.available(parsed.get())) {
        source.reply(messages.get("hof.display.bad-measure", "measure", word));
        return;
      }
      if (gallery.get().kind() != Gallery.Kind.SEASON) {
        source.reply(messages.get("hof.showcase.not-season", "gallery", id));
        return;
      }
      int season = gallery.get().season();
      if (gallery.get().cells().stream().anyMatch(c -> c.owner(season).isPresent())) {
        source.reply(messages.get("hof.showcase.owned", "gallery", id));
        return;
      }
    }
    Gallery changed = gallery.get().withSettings(gallery.get().settings().withShowcase(showcase));
    var _ =
        hall.save(changed)
            .thenRunAsync(
                () -> {
                  drawn.keySet().removeIf(k -> k.startsWith("showcase:" + id));
                  next.remove("showcase:" + id);
                  if (showcase.isEmpty()) {
                    for (Cell cell : changed.cells()) {
                      renderer.clear(new HallService.CellRef(changed, cell));
                    }
                  }
                  source.reply(
                      showcase.isPresent()
                          ? messages.get("hof.showcase.made", "gallery", id, "measure", word)
                          : messages.get("hof.showcase.unmade", "gallery", id));
                },
                serverThread);
  }

  private java.util.function.Function<PlayerId, Optional<Bounds>> selection =
      player -> Optional.empty();

  /** Where an admin's wand selection is read from. */
  public void bindSelection(java.util.function.Function<PlayerId, Optional<Bounds>> next) {
    selection = next;
  }

  // Labels

  private static String label(Measure measure, Messages messages) {
    String key = "hof.display.measure." + measure.id().replace(':', '.');
    if (messages.has(key)) {
      return messages.text(key);
    }
    String text = measure.id();
    if (measure.kind() == Measure.Kind.TYPED) {
      String what = measure.typedKey().replace("minecraft:", "").replace('_', ' ');
      return messages.text("hof.display.typed." + measure.typedKind(), "what", what);
    }
    return text.replace("minecraft:", "").replace('_', ' ').replace('-', ' ');
  }

  private static String spanText(String span, Messages messages) {
    return switch (span) {
      case "this" -> messages.text("hof.display.span-this");
      case "all" -> messages.text("hof.display.span-all");
      default -> messages.text("hof.display.span-season", "season", span);
    };
  }

  private static String number(Measure measure, long value, Messages messages) {
    if (measure.id().equals("play-time")) {
      return HumanTime.roughly(messages, Duration.ofSeconds(value));
    }
    return String.format(Locale.ROOT, "%,d", value);
  }

  // The file (DisplaysFile)

  private void load() {
    displays.putAll(DisplaysFile.read(file));
  }

  private void save() {
    try {
      byte[] bytes = DisplaysFile.encode(displays.values());
      var _ =
          writer.submit(() -> {
            AtomicFiles.write(file, bytes);
            return Boolean.TRUE;
          });
    } catch (IOException e) {
      LOG.error("Can't write {}", file, e);
    }
  }

  private Messages messages() {
    return config.get().messages();
  }
}
