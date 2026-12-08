// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigLoader;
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
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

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
   */
  public record Display(
      String id,
      Kind kind,
      Position at,
      Optional<String> measure,
      int top,
      String span,
      OptionalLong goal) {}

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
              display.id(), display.at(), display.top(), board, (v, m) -> number(measure, v, m));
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
        parts.add(new Part.Text(0, 3.6, Message.lines(header)));
        double[][] places = {{0, 1.0}, {-1.5, 0.5}, {1.5, 0}};
        for (int i = 0; i < Math.min(3, named.size()); i++) {
          Measures.Standing s = named.get(i);
          List<Optional<NeutralItem>> gear = live.gearShown(s.id());
          String value = number(measure, s.value(), messages);
          parts.add(new Part.Standing(places[i][0], places[i][1], s.id(), s.player().name(), gear));
          parts.add(
              new Part.Text(
                  places[i][0],
                  places[i][1] + 2.1,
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
            Position.of(at.dimension(), at.blockX() + 4, at.blockY() + 6, at.blockZ() + 4),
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
            var _ = platform.displays().spawnText(where, text.text(), tag);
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
                  Message.of(figure.name()),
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
            Position.of(at.dimension(), at.blockX() + 4, at.blockY() + 6, at.blockZ() + 4),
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

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("display")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .then(
                                    CommandNode.argument("kind", ArgumentType.word())
                                        .suggests((s, t) ->
                                            java.util.Arrays.stream(Kind.values())
                                                .map(Kind::id)
                                                .toList())
                                        .executes(this::add)
                                        .then(
                                            CommandNode.argument("options", ArgumentType.greedy())
                                                .executes(this::add)))))
                .then(
                    CommandNode.literal("move")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(this::move)
                                .then(
                                    CommandNode.argument("position", ArgumentType.greedy())
                                        .executes(this::move))))
                .then(
                    CommandNode.literal("turn")
                        .then(CommandNode.argument("id", ArgumentType.id()).executes(this::turn)))
                .then(
                    CommandNode.literal("remove")
                        .then(CommandNode.argument("id", ArgumentType.id()).executes(this::remove)))
                .then(CommandNode.literal("list").executes(this::list))
                .then(
                    CommandNode.literal("info")
                        .then(CommandNode.argument("id", ArgumentType.id()).executes(this::info))))
        .then(
            CommandNode.literal("area")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument("id", ArgumentType.id()).executes(this::areaAdd)))
                .then(
                    CommandNode.literal("remove")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(this::areaRemove)))
                .then(CommandNode.literal("list").executes(this::areaList)))
        .then(
            CommandNode.literal("gallery")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("showcase")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.id())
                                .then(
                                    CommandNode.argument("measure", ArgumentType.word())
                                        .suggests((s, t) ->
                                            List.of("off", "play-time", "deaths", "travelled"))
                                        .executes(this::showcaseSet)))))
        .build();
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
    Display made = new Display(id, kind.get(), at.get(), measure, top, span, goal);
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
    Position b = block.get();
    Position above = Position.of(b.dimension(), b.blockX(), b.blockY() + 1, b.blockZ());
    if (!hall.inHall(above)) {
      source.reply(messages.get("hof.display.not-in-hall"));
      return Optional.empty();
    }
    if (hall.cellAt(above).isPresent()) {
      source.reply(messages.get("hof.display.in-cell"));
      return Optional.empty();
    }
    float yaw =
        admin
            .map(p -> platform.players().position(p).yaw() + 180f)
            .map(y -> (float) (Math.round(((y % 360) + 360) % 360 / 90.0) * 90 % 360))
            .orElse(0f);
    return Optional.of(new Position(b.dimension(), b.blockX(), b.blockY(), b.blockZ(), yaw, 0));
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
    change(
        source,
        () ->
            displays.put(
                d.id(),
                new Display(d.id(), d.kind(), at.get(), d.measure(), d.top(), d.span(), d.goal())));
    source.reply(messages().get("hof.display.moved", "id", d.id()));
  }

  void turn(CommandSource source, Arguments arguments) {
    Optional<Display> found = display(source, arguments.string("id"));
    if (found.isEmpty()) {
      return;
    }
    Display d = found.get();
    Position at = d.at();
    Position turned =
        new Position(at.dimension(), at.x(), at.y(), at.z(), (at.yaw() + 90) % 360, 0);
    change(
        source,
        () ->
            displays.put(
                d.id(),
                new Display(d.id(), d.kind(), turned, d.measure(), d.top(), d.span(), d.goal())));
    drawn.remove("display:" + d.id());
    next.remove("display:" + d.id());
    source.reply(messages().get("hof.display.turned", "id", d.id()));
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
            d.at().blockX() + " " + d.at().blockY() + " " + d.at().blockZ());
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

  // The file

  private void load() {
    if (!Files.exists(file)) {
      return;
    }
    try {
      ConfigurationNode root = YamlConfigurationLoader.builder().path(file).build().load();
      for (Map.Entry<Object, ? extends ConfigurationNode> entry :
          root.node("displays").childrenMap().entrySet()) {
        String id = String.valueOf(entry.getKey());
        ConfigurationNode n = entry.getValue();
        Optional<Kind> kind = Kind.of(n.node("kind").getString(""));
        List<Integer> pos = n.node("pos").getList(Integer.class, List.of());
        if (kind.isEmpty() || pos.size() != 3) {
          LOG.warn("{}: display {} has no kind or position; left out", file, id);
          continue;
        }
        Position at =
            new Position(
                n.node("dimension").getString(HallLayout.OVERWORLD),
                pos.get(0),
                pos.get(1),
                pos.get(2),
                (float) n.node("yaw").getDouble(0),
                0);
        String measure = n.node("measure").getString("");
        long goal = n.node("goal").getLong(0);
        displays.put(
            id,
            new Display(
                id,
                kind.get(),
                at,
                measure.isEmpty() ? Optional.empty() : Optional.of(measure),
                n.node("top").getInt(kind.get() == Kind.PODIUM ? 3 : 5),
                n.node("season").getString("this"),
                goal > 0 ? OptionalLong.of(goal) : OptionalLong.empty()));
      }
    } catch (IOException e) {
      LOG.warn("Can't read {}; no Hall displays are drawn", file, e);
    }
  }

  private void save() {
    ConfigurationNode root = YamlConfigurationLoader.builder().build().createNode();
    try {
      root.node("schema-version").set(ConfigLoader.SCHEMA_VERSION);
      for (Display d : displays.values()) {
        ConfigurationNode n = root.node("displays", d.id());
        n.node("kind").set(d.kind().id());
        n.node("dimension").set(d.at().dimension());
        n.node("pos")
            .setList(Integer.class, List.of(d.at().blockX(), d.at().blockY(), d.at().blockZ()));
        n.node("yaw").set((double) d.at().yaw());
        if (d.measure().isPresent()) {
          n.node("measure").set(d.measure().get());
        }
        n.node("top").set(d.top());
        n.node("season").set(d.span());
        if (d.goal().isPresent()) {
          n.node("goal").set(d.goal().getAsLong());
        }
      }
      StringWriter out = new StringWriter();
      YamlConfigurationLoader.builder()
          .nodeStyle(NodeStyle.BLOCK)
          .sink(() -> new BufferedWriter(out))
          .build()
          .save(root);
      byte[] bytes = out.toString().getBytes(StandardCharsets.UTF_8);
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
