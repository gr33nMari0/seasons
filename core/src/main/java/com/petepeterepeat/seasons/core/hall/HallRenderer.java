// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.ArchiveRecord;
import com.petepeterepeat.seasons.core.archive.ImportedCell;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.Figure;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.Skin;
import com.petepeterepeat.seasons.core.season.Awards;
import com.petepeterepeat.seasons.core.season.SeasonAwards;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Draws a player's displays in their cell from their archive: the figure in their skin and gear at
 * the figure anchor, the plaque, and an imported cell's trophies. Every redraw first removes what
 * the last one drew, so drawing twice leaves one set. Only copies of items are ever shown. Cells
 * are drawn a few displays a tick, within {@link #DRAW_BUDGET_NANOS}, so a rollover causes no lag
 * spike.
 */
public final class HallRenderer implements DisplayRenderer {
  /** The drawing a tick may take, so a rollover draws a few cells a tick (A43). */
  static final long DRAW_BUDGET_NANOS = 2_000_000;

  private final Platform platform;
  private final ConfigHolder config;
  private final SerialWriter writer;
  private final ArchiveFiles archives;
  private final HallService hall;
  private final Executor serverThread;
  private final DrawQueue drawing;

  /** Each cell with a draw under way, by key, with that draw; server thread only. */
  private final java.util.Map<String, CompletableFuture<Void>> underWay = new java.util.HashMap<>();

  public HallRenderer(
      Platform platform,
      ConfigHolder config,
      SerialWriter writer,
      ArchiveFiles archives,
      HallService hall) {
    this.platform = platform;
    this.config = config;
    this.writer = writer;
    this.archives = archives;
    this.hall = hall;
    this.serverThread = platform.scheduler()::runGlobal;
    this.drawing =
        new DrawQueue(platform.scheduler()::runGlobal, System::nanoTime, DRAW_BUDGET_NANOS);
  }

  @Override
  public CompletableFuture<Void> render(PlayerId player, int season) {
    return writer
        .submit(() -> read(player, season))
        .thenComposeAsync(
            read -> {
              Optional<ArchiveRecord> found = read.archive();
              if (found.isEmpty()) {
                return renderPlaceholder(player, season, read.skin());
              }
              Optional<HallService.CellRef> ref = hall.ensureArchivedCell(player, season);
              if (ref.isEmpty() || ref.get().cell().bounds().isEmpty()) {
                return CompletableFuture.completedFuture(null);
              }
              return loaded(ref.get().cell().bounds().get())
                  .thenComposeAsync(_ -> queue(ref.get(), found.get()), serverThread);
            },
            serverThread);
  }

  /**
   * A player's archive, or without one the skin they were last archived in, for a placeholder.
   *
   * @param skin the latest skin archived, when there is no archive for the season
   */
  record Read(Optional<ArchiveRecord> archive, Optional<Skin> skin) {}

  /** Reads what a cell is drawn from. Writer thread only. */
  Read read(PlayerId player, int season) throws java.io.IOException {
    Optional<ArchiveRecord> archive = archives.read(player, season);
    if (archive.isPresent()) {
      return new Read(archive, Optional.empty());
    }
    for (int earlier = season - 1; earlier >= 1; earlier--) {
      Optional<Skin> skin = archives.read(player, earlier).flatMap(ArchiveRecord::skin);
      if (skin.isPresent()) {
        return new Read(archive, skin);
      }
    }
    return new Read(archive, Optional.empty());
  }

  /**
   * Queues other displays' drawing (M14's Hall displays) on the same budgeted queue as cells, so
   * together they never take more than a tick's share. Each step one display.
   */
  CompletableFuture<Void> submit(java.util.function.Supplier<List<Runnable>> steps) {
    return drawing.submitSteps(steps);
  }

  /**
   * Draws a showcase cell (M14) as if a player owned it: their live figure and plaque. The cell is
   * never saved with them as its owner.
   */
  public CompletableFuture<Void> renderAs(HallService.CellRef ref, PlayerId player) {
    if (ref.cell().bounds().isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }
    int season = ref.gallery().season();
    return loaded(ref.cell().bounds().get())
        .thenComposeAsync(
            _ ->
                queue(
                    ref,
                    () ->
                        draw(
                            ref,
                            season,
                            now ->
                                planPlaceholder(
                                    new HallService.CellRef(
                                        now.gallery(),
                                        now.cell().withOwner(season, Optional.of(player))),
                                    Optional.empty()))),
            serverThread);
  }

  /** Draws an owner's placeholder, if their cell shows one now (M11 plan, H2). */
  private CompletableFuture<Void> renderPlaceholder(
      PlayerId player, int season, Optional<Skin> skin) {
    Optional<HallService.CellRef> owned = hall.cellOf(player, season);
    Optional<HallService.CellRef> ref = owned.filter(hall::placeholderShown);
    if (owned.isPresent() && ref.isEmpty()) {
      // What it showed while the season was played (1.8.2) goes once it shows nothing.
      clear(owned.get());
    }
    if (ref.isEmpty() || ref.get().cell().bounds().isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }
    HallService.CellRef cell = ref.get();
    return loaded(cell.cell().bounds().get())
        .thenComposeAsync(
            _ ->
                queue(
                    cell,
                    () ->
                        // Archived while this waited its turn: the real figure stays.
                        hall.placeholderShown(cell)
                            ? draw(cell, season, now -> planPlaceholder(now, skin))
                            : List.of()),
            serverThread);
  }

  /** What a live cell shows (M14), from {@link LiveHall#look}; empty for any other cell. */
  private java.util.function.Function<HallService.CellRef, Optional<LiveHall.Look>> live =
      ref -> Optional.empty();

  public void bindLive(
      java.util.function.Function<HallService.CellRef, Optional<LiveHall.Look>> next) {
    live = next;
  }

  /** What a cell shows while its owner isn't archived: their figure, bare, and a plaque. */
  List<Planned> planPlaceholder(HallService.CellRef ref, Optional<Skin> skin) {
    int season = ref.gallery().season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isEmpty() || !hall.placeholderShown(ref)) {
      return List.of();
    }
    Messages messages = config.get().messages();
    String name = hall.nameOf(owner.get());
    String seasonText = Integer.toString(season);
    boolean inProgress = hall.inProgressShown(ref);
    // While the season is played, the skin they wear now if they are online; else the game looks
    // it up from their profile.
    Optional<Skin> wearing =
        inProgress && platform.players().find(owner.get()).isPresent()
            ? platform.players().skin(owner.get()).or(() -> skin)
            : skin;
    boolean stand =
        ref.gallery().renderer() == FigureRenderer.ARMOUR_STAND
            || !platform.capabilities().has(Capability.MANNEQUINS);
    Optional<LiveHall.Look> look = inProgress ? live.apply(ref) : Optional.empty();
    List<Optional<NeutralItem>> wears =
        new ArrayList<>(look.map(LiveHall.Look::equipment).orElse(List.of()));
    if (stand && !wears.isEmpty()) {
      // An armour stand wears the owner's head.
      wears.set(0, Optional.empty());
    }
    List<Planned> planned = new ArrayList<>();
    ref.cell()
        .anchor(AnchorType.FIGURE)
        .ifPresent(anchor ->
            planned.add(
                new Planned.Shape(
                    new Figure(
                        HallService.standOn(anchor.at()),
                        messages.get("hof.figure-name", "name", name, "season", seasonText),
                        wearing,
                        wears,
                        tag(ref, season, DisplayTag.PLACEHOLDER),
                        stand ? Figure.Kind.ARMOUR_STAND : Figure.Kind.MANNEQUIN,
                        stand ? Optional.empty() : ref.cell().pose(),
                        owner))));
    Message plaque =
        look.map(LiveHall.Look::plaque)
            .orElseGet(() ->
                messages.get(
                    ref.cell().placeholder()
                        ? "hof.placeholder.kept"
                        : inProgress ? "hof.placeholder.in-progress" : "hof.placeholder.soon",
                    "name",
                    name,
                    "season",
                    seasonText));
    ref.cell()
        .anchor(AnchorType.PLAQUE)
        .ifPresent(anchor ->
            planned.add(
                plaqueText(
                    ref,
                    anchor,
                    written(plaque, ref.cell(), messages),
                    tag(ref, season, DisplayTag.PLACEHOLDER_PLAQUE))));
    return planned;
  }

  private static String tag(HallService.CellRef ref, int season, String kind) {
    return new DisplayTag(ref.gallery().id(), ref.cell().id(), season, kind).toString();
  }

  /** A plaque with the lines an admin wrote under it, if any. */
  private static Message written(Message plaque, Cell cell, Messages messages) {
    if (cell.card().isEmpty()) {
      return plaque;
    }
    List<Message> lines = new ArrayList<>(List.of(plaque));
    cell.card().forEach(text -> lines.add(messages.get("hof.plaque-written", "text", text)));
    return Message.lines(lines);
  }

  private CompletableFuture<Void> queue(HallService.CellRef ref, ArchiveRecord archive) {
    return queue(ref, () -> draw(ref, archive));
  }

  /**
   * Queues a cell's drawing, noted as under way from its first step, the clearing, until its last
   * display is drawn. A cell's draws run one after another, so at most one is under way. On the
   * server thread.
   */
  private CompletableFuture<Void> queue(
      HallService.CellRef ref, java.util.function.Supplier<List<Runnable>> steps) {
    String key = ref.key();
    CompletableFuture<Void> done = new CompletableFuture<>();
    var _ =
        drawing
            .submitSteps(() -> {
              underWay.put(key, done);
              return steps.get();
            })
            .whenComplete((drawn, failure) -> {
              underWay.remove(key, done);
              if (failure != null) {
                done.completeExceptionally(failure);
              } else {
                done.complete(null);
              }
            });
    return done;
  }

  /**
   * Whether a cell's drawing is under way, its displays half drawn, so reconciliation leaves it to
   * the draw. A draw still waiting its turn will clear the cell first, whatever is there by then.
   * On the server thread.
   */
  boolean drawing(HallService.CellRef ref) {
    return underWay.containsKey(ref.key());
  }

  /**
   * Completes once a draw of the cell under way now, if any, is done, failed or not. On the server
   * thread.
   */
  CompletableFuture<Void> settled(HallService.CellRef ref) {
    CompletableFuture<Void> current = underWay.get(ref.key());
    return current == null
        ? CompletableFuture.completedFuture(null)
        : current.handle((drawn, failure) -> null);
  }

  /** Stops drawing, as Seasons stops: nothing queued is drawn after it. On the server thread. */
  public void stop() {
    drawing.stop();
    underWay.clear();
  }

  @Override
  public void remove(PlayerId player, int season) {
    hall.cellOf(player, season).ifPresent(this::clear);
  }

  /** Removes everything drawn in a cell for its gallery's season. */
  public void clear(HallService.CellRef ref) {
    Optional<Bounds> bounds = ref.cell().bounds();
    if (bounds.isEmpty()) {
      return;
    }
    String prefix = DisplayTag.prefix(ref.gallery().id(), ref.cell().id(), ref.gallery().season());
    var _ =
        loaded(bounds.get())
            .thenRunAsync(
                () ->
                    platform
                        .displays()
                        .removeTagged(bounds.get().min(), bounds.get().max(), prefix),
                serverThread);
  }

  /**
   * Clears a cell and plans its displays; its chunks are loaded. Returns the steps that spawn them,
   * one display each, which the draw queue spreads over ticks.
   */
  List<Runnable> draw(HallService.CellRef queued, ArchiveRecord archive) {
    return draw(queued, archive.season(), ref -> plan(ref, archive));
  }

  private List<Runnable> draw(
      HallService.CellRef queued,
      int season,
      java.util.function.Function<HallService.CellRef, List<Planned>> planning) {
    // The cell as it is now: its gallery may have changed while the draw waited its turn.
    HallService.CellRef ref =
        hall.gallery(queued.gallery().id())
            .flatMap(g -> g.cell(queued.cell().id()).map(c -> new HallService.CellRef(g, c)))
            .orElse(queued);
    if (ref.cell().bounds().isEmpty()) {
      return List.of();
    }
    Bounds bounds = ref.cell().bounds().get();
    platform
        .displays()
        .removeTagged(
            bounds.min(),
            bounds.max(),
            DisplayTag.prefix(ref.gallery().id(), ref.cell().id(), season));
    List<Planned> planned = planning.apply(ref);
    if (planned.isEmpty()) {
      return List.of();
    }
    // The first display, the figure, goes up in the same step as the clearing, so a cell being
    // drawn again never stands empty.
    spawn(planned.getFirst());
    return planned.subList(1, planned.size()).stream()
        .<Runnable>map(next -> () -> spawn(next))
        .toList();
  }

  /** One display a cell shows for an archive. */
  sealed interface Planned {
    String tag();

    Position at();

    /**
     * A text display.
     *
     * @param fixed whether it keeps {@code at}'s yaw rather than turning to the viewer (1.4.1)
     */
    record Text(Position at, Message text, String tag, double scale, boolean fixed)
        implements Planned {
      public Text(Position at, Message text, String tag) {
        this(at, text, tag, 1.0, false);
      }

      public Text(Position at, Message text, String tag, double scale) {
        this(at, text, tag, scale, false);
      }
    }

    record Shape(Figure figure) implements Planned {
      @Override
      public String tag() {
        return figure.tag();
      }

      @Override
      public Position at() {
        return figure.at();
      }
    }

    record Item(Position at, NeutralItem item, String tag) implements Planned {}
  }

  /** The displays a cell shows for an archive: its figure, plaque and an import's trophies. */
  List<Planned> plan(HallService.CellRef ref, ArchiveRecord archive) {
    String gallery = ref.gallery().id();
    String cell = ref.cell().id();
    int season = archive.season();
    Messages messages = config.get().messages();
    String seasonText = Integer.toString(season);
    List<Planned> planned = new ArrayList<>();
    boolean stand =
        ref.gallery().renderer() == FigureRenderer.ARMOUR_STAND
            || !platform.capabilities().has(Capability.MANNEQUINS);
    List<Optional<NeutralItem>> equipment = new ArrayList<>(archive.figureEquipment());
    // An armour stand wears the player's head; its helmet goes on a trophy anchor (questions 170).
    Optional<NeutralItem> helmet = Optional.empty();
    if (stand && !equipment.isEmpty()) {
      helmet = equipment.getFirst();
      equipment.set(0, Optional.empty());
    }
    ref.cell()
        .anchor(AnchorType.FIGURE)
        .ifPresent(anchor ->
            planned.add(
                new Planned.Shape(
                    new Figure(
                        HallService.standOn(anchor.at()),
                        messages.get(
                            "hof.figure-name", "name", archive.name(), "season", seasonText),
                        archive.skin(),
                        equipment,
                        new DisplayTag(gallery, cell, season, DisplayTag.FIGURE).toString(),
                        stand ? Figure.Kind.ARMOUR_STAND : Figure.Kind.MANNEQUIN,
                        stand ? Optional.empty() : ref.cell().pose()))));
    List<Position> framed =
        archive
            .imported()
            .map(i -> i.frames().stream().map(ImportedCell.Frame::at).toList())
            .orElse(List.of());
    // Trophy anchors an import's frames don't hold: the helmet first, then the awards.
    List<Anchor> free =
        new ArrayList<>(
            ref.cell().anchors(AnchorType.TROPHY).stream()
                .filter(trophy -> framed.stream().noneMatch(trophy::isAt))
                .toList());
    if (helmet.isPresent() && !free.isEmpty()) {
      planned.add(
          new Planned.Item(
              above(free.removeFirst().at(), 0.5),
              helmet.get(),
              new DisplayTag(gallery, cell, season, DisplayTag.TROPHY).toString()));
    }
    List<SeasonAwards.Award> won =
        hall.seasonState()
            .flatMap(s -> s.awards(season))
            .map(a -> a.wonBy(archive.player()))
            .orElse(List.of());
    // One trophy per award, while free anchors last (questions 202).
    for (int i = 0; i < Math.min(won.size(), free.size()); i++) {
      Optional<NeutralItem> trophy = trophyItem(won.get(i).id());
      if (trophy.isPresent()) {
        planned.add(
            new Planned.Item(
                above(free.get(i).at(), 0.5),
                trophy.get(),
                new DisplayTag(gallery, cell, season, DisplayTag.TROPHY).toString()));
      }
    }
    ref.cell()
        .anchor(AnchorType.PLAQUE)
        .ifPresent(anchor ->
            planned.add(
                plaqueText(
                    ref,
                    anchor,
                    archive.imported().isPresent()
                        ? written(plaque(messages, archive, won), ref.cell(), messages)
                        : plaque(messages, archive, won),
                    tag(ref, season, DisplayTag.PLAQUE))));
    if (archive.imported().isPresent()) {
      List<ImportedCell.Frame> frames = new ArrayList<>(archive.imported().get().frames());
      for (Anchor trophy : ref.cell().anchors(AnchorType.TROPHY)) {
        frames.stream()
            .filter(frame -> trophy.isAt(frame.at()))
            .findFirst()
            .flatMap(ImportedCell.Frame::item)
            .ifPresent(item ->
                planned.add(
                    new Planned.Item(
                        above(trophy.at(), 0.5),
                        item,
                        new DisplayTag(gallery, cell, season, DisplayTag.TROPHY).toString())));
      }
    }
    return planned;
  }

  /**
   * A cell's plaque, placed so it doesn't clip into blocks (1.4.1, H4). How it fitted is kept for
   * {@code /hof hall check}, and a facing guessed for an anchor without one is written to the
   * gallery file, once.
   */
  private Planned.Text plaqueText(
      HallService.CellRef ref, Anchor anchor, Message text, String tag) {
    PlaqueFit.Placed placed =
        PlaqueFit.place(
            anchor.at(),
            anchor.facing(),
            ref.cell().bounds(),
            text,
            ref.gallery().plaqueScale(anchor),
            at -> platform.world().block(at).solid());
    hall.plaqueFitted(ref.key(), placed.fit());
    placed.guessed().ifPresent(facing -> hall.keepGuessedFacing(ref, anchor, facing));
    return new Planned.Text(placed.at(), text, tag, placed.fit().shown(), placed.fixed());
  }

  /** Spawns one planned display. */
  UUID spawn(Planned planned) {
    return switch (planned) {
      case Planned.Shape shape -> platform.displays().spawnFigure(shape.figure());
      case Planned.Text text ->
          platform
              .displays()
              .spawnText(text.at(), text.text(), text.tag(), text.scale(), text.fixed());
      case Planned.Item item -> platform.displays().spawnItem(item.at(), item.item(), item.tag());
    };
  }

  /** An award's trophy: the item config.yml names for it now. */
  private Optional<NeutralItem> trophyItem(String award) {
    return Optional.ofNullable(config.get().config().awards().get(award))
        .flatMap(a -> Optional.ofNullable(a.item()))
        .flatMap(id -> platform.world().item(id.indexOf(':') < 0 ? "minecraft:" + id : id));
  }

  private static Message plaque(
      Messages messages, ArchiveRecord archive, List<SeasonAwards.Award> won) {
    Message plaque = plaque(messages, archive);
    if (won.isEmpty()) {
      return plaque;
    }
    String names =
        String.join(
            messages.text("hof.award-separator"),
            won.stream().map(a -> Awards.name(messages, a.id())).toList());
    return Message.lines(List.of(plaque, messages.get("hof.plaque-awards", "awards", names)));
  }

  private static Message plaque(Messages messages, ArchiveRecord archive) {
    String season = Integer.toString(archive.season());
    if (archive.imported().isPresent()) {
      return messages.get("hof.plaque-imported", "name", archive.name(), "season", season);
    }
    return messages.get(
        "hof.plaque",
        "name",
        archive.name(),
        "season",
        season,
        "completed",
        Integer.toString(archive.advancements().completed()),
        "visible",
        Integer.toString(archive.advancements().visible()));
  }

  private static Position above(Position block, double height) {
    return new Position(
        block.dimension(),
        block.blockX() + 0.5,
        block.blockY() + height,
        block.blockZ() + 0.5,
        block.yaw(),
        0f);
  }

  /** Loads every chunk a box touches. */
  CompletableFuture<Void> loaded(Bounds bounds) {
    List<CompletableFuture<Void>> chunks = new ArrayList<>();
    for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
      for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
        chunks.add(
            platform
                .world()
                .loadChunk(Position.of(bounds.dimension(), x * 16.0, bounds.minY(), z * 16.0)));
      }
    }
    return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new));
  }
}
