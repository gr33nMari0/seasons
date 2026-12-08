// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.archive.ArchivePages;
import com.petepeterepeat.seasons.core.archive.ArchiveRecord;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.event.Intent;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.player.Roster;
import com.petepeterepeat.seasons.core.port.GameMode;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.Decorating;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The Hall of Fame at run time: galleries and cells as the gallery files define them, who owns
 * which cell, the decorating window and its lock, swaps, game modes in the Hall, building rules
 * inside it, and opening archive views from anchors and figures. Everything here runs on the server
 * thread; gallery files are written on the writer thread.
 */
public final class HallService {
  /** Who may build anywhere in the Hall, ops included only if granted. */
  public static final String BYPASS = "seasons.hof.bypass";

  /** How long a swap request waits for the other player. */
  public static final Duration SWAP_WINDOW = Duration.ofSeconds(60);

  private static final Logger LOG = SeasonsLog.get();
  private static final Duration SWEEP = Duration.ofMillis(500);
  private static final Duration TICK = Duration.ofSeconds(1);

  private final Platform platform;
  private final ConfigHolder config;
  private final Function<String, Path> galleryFile;
  private Path hallFile;
  private Path linksFile;
  private final Path backups;
  private final SerialWriter writer;
  private final Clock clock;
  private final PlayerStore players;
  private final ArchiveFiles archives;
  private final Announcer announcer;
  private final AuditLog audit;
  private final RandomGenerator random;
  private final Map<PlayerId, SwapRequest> swaps = new HashMap<>();

  /**
   * Galleries a stamp is placing copies in, or one a crash or failure left open (questions 242).
   */
  private final Set<String> stamping = new HashSet<>();

  /** Players without a record yet (before /season init) whom Seasons switched to adventure. */
  private final Set<PlayerId> switchedWithoutRecord = new HashSet<>();

  private Supplier<Optional<SeasonState>> state = Optional::empty;
  private Consumer<PlayerId> launch = player -> {};

  /** When each admin last pressed a launch button, for the second press that launches. */
  private final Map<PlayerId, Instant> launchPresses = new HashMap<>();

  /** How long after a first press on the launch button a second one launches. */
  public static final Duration LAUNCH_CONFIRM = Duration.ofSeconds(10);

  private Consumer<UnaryOperator<Decorating>> decorating = change -> {};
  private Instant lastTick;

  /** Redraws an owner's displays for a season: their cell's anchors or bounds changed. */
  private java.util.function.BiConsumer<PlayerId, Integer> redraw = (player, season) -> {};

  private final CellWalls walls;
  private @Nullable ScheduledTask sweeper;
  private @Nullable ScheduledTask ticker;

  /** A cell and the gallery it is in. */
  public record CellRef(Gallery gallery, Cell cell) {
    /** Such as {@code season-2:c1}. */
    public String key() {
      return gallery.id() + ":" + cell.id();
    }
  }

  private record SwapRequest(PlayerId with, Instant at) {}

  /**
   * @param galleryFile where a gallery's file lives, by id
   * @param backups where the last copies of each edited gallery file go
   */
  public HallService(
      Platform platform,
      ConfigHolder config,
      Function<String, Path> galleryFile,
      Path backups,
      SerialWriter writer,
      Clock clock,
      PlayerStore players,
      ArchiveFiles archives,
      Announcer announcer,
      AuditLog audit,
      RandomGenerator random) {
    this.platform = platform;
    this.config = config;
    this.galleryFile = galleryFile;
    this.hallFile =
        backups.resolveSibling(com.petepeterepeat.seasons.core.config.ConfigLoader.HALL);
    this.linksFile =
        backups.resolveSibling(com.petepeterepeat.seasons.core.config.ConfigLoader.LINKS);
    this.backups = backups;
    this.writer = writer;
    this.clock = clock;
    this.players = players;
    this.archives = archives;
    this.announcer = announcer;
    this.audit = audit;
    this.random = random;
    this.lastTick = clock.instant();
    this.walls = new CellWalls(platform.world());
  }

  /** How each cell's plaque fitted when last drawn, by cell key; server thread only. */
  private final java.util.Map<String, PlaqueFit.Fit> plaqueFits = new java.util.HashMap<>();

  /** Notes how a cell's plaque fitted as it was drawn (1.4.1, H4). */
  void plaqueFitted(String cell, PlaqueFit.Fit fit) {
    plaqueFits.put(cell, fit);
  }

  /** How a cell's plaque fitted when last drawn, if it has been since the server started. */
  public Optional<PlaqueFit.Fit> plaqueFit(String cell) {
    return Optional.ofNullable(plaqueFits.get(cell));
  }

  /**
   * Writes the facing guessed for a plaque anchor without one into its gallery file, once, so the
   * plaque stands the same way from then on (questions 346). Not while a stamp holds the gallery.
   */
  void keepGuessedFacing(CellRef ref, Anchor anchor, PlaqueFit.Facing facing) {
    Optional<Gallery> current = gallery(ref.gallery().id());
    if (current.isEmpty() || heldForStamp(ref.gallery().id())) {
      return;
    }
    Optional<Cell> cell = current.get().cell(ref.cell().id());
    if (cell.isEmpty() || !cell.get().anchors().contains(anchor)) {
      return;
    }
    List<Anchor> anchors = new ArrayList<>();
    for (Anchor each : cell.get().anchors()) {
      anchors.add(each.equals(anchor) ? each.withFacing(Optional.of(facing)) : each);
    }
    Gallery next = current.get().withCell(cell.get().withAnchors(anchors));
    // Bookkeeping, not an edit: an admin's last edit stays undoable (1.8.2).
    undos.replaceAll((who, undo) ->
        undo instanceof Undo.OfGallery(String id, Optional<Gallery> before, Optional<Gallery> after)
                && after.equals(current)
            ? new Undo.OfGallery(id, before, Optional.of(next))
            : undo);
    unclaimed.replaceAll(pending ->
        pending.undo()
                    instanceof
                    Undo.OfGallery(String id, Optional<Gallery> before, Optional<Gallery> after)
                && after.equals(current)
            ? new Pending(pending.save(), new Undo.OfGallery(id, before, Optional.of(next)))
            : pending);
    var _ = saveWithoutRedraw(next);
  }

  /** Which faces of each cell's bounds are walls (1.4.1, H1). */
  public CellWalls walls() {
    return walls;
  }

  /**
   * Connects the season state, once the season service exists.
   *
   * @param decorating applies a change to the decorating window and saves it
   */
  public void bind(
      Supplier<Optional<SeasonState>> state, Consumer<UnaryOperator<Decorating>> decorating) {
    this.state = state;
    this.decorating = decorating;
  }

  /** The season state, as last bound; empty before {@code /season init}. */
  public Optional<SeasonState> seasonState() {
    return state.get();
  }

  /**
   * Connects the redraw a cell gets when its anchors or bounds change, so displays follow their
   * anchors at once (questions 340).
   */
  public void bindRedraw(java.util.function.BiConsumer<PlayerId, Integer> redraw) {
    this.redraw = redraw;
  }

  /** Connects the launch button to {@code /season launch}, run as the player who pressed it. */
  public void bindLaunch(Consumer<PlayerId> launch) {
    this.launch = launch;
  }

  /** Starts the game-mode sweep and the decorating clock. */
  public void start() {
    lastTick = clock.instant();
    sweeper = platform.scheduler().runGlobalRepeating(SWEEP, this::sweep);
    ticker = platform.scheduler().runGlobalRepeating(TICK, this::tick);
  }

  public void stop() {
    if (sweeper != null) {
      sweeper.cancel();
    }
    if (ticker != null) {
      ticker.cancel();
    }
  }

  /** The seams archiving uses. */
  public Hall hall(DisplayRenderer renderer) {
    return new Hall(this::lockAll, directory(), renderer, this::inHall);
  }

  // Galleries and cells

  public Collection<Gallery> galleries() {
    return config.get().allGalleries();
  }

  public Optional<Gallery> gallery(String id) {
    return config.get().gallery(id);
  }

  /**
   * A season's galleries a visitor can go to with {@code /hof <season>}: its {@code season}
   * galleries, then its legacy ones, each kind by id. Legacy galleries take no part in assignment,
   * locking or shortfalls (questions 281), but they are still somewhere to visit.
   */
  public List<Gallery> visitableGalleries(int season) {
    return galleries().stream()
        .filter(g -> g.kind() != Gallery.Kind.MUSEUM && g.season() == season)
        .sorted(
            java.util.Comparator.comparing((Gallery g) -> g.kind() != Gallery.Kind.SEASON)
                .thenComparing(Gallery::id))
        .toList();
  }

  /** The galleries of one season, in id order. */
  public List<Gallery> seasonGalleries(int season) {
    return galleries().stream()
        .filter(g -> g.kind() == Gallery.Kind.SEASON && g.season() == season)
        .toList();
  }

  /**
   * Holds a gallery for a stamp: until it is released, the gallery's bounds, entry, exits and
   * launch button and its cells' bounds can't change, nor cells be made in it (questions 242).
   */
  public void holdForStamp(String gallery) {
    stamping.add(gallery);
  }

  /** Lets go of a gallery a stamp held, once the stamp is finished or refused. */
  public void releaseStamp(String gallery) {
    stamping.remove(gallery);
  }

  /** Whether a stamp holds a gallery. */
  public boolean heldForStamp(String gallery) {
    return stamping.contains(gallery);
  }

  /** Where hall.yml lives; beside the backups folder unless told otherwise. */
  public void hallFile(Path file) {
    this.hallFile = file;
    this.linksFile = file.resolveSibling(com.petepeterepeat.seasons.core.config.ConfigLoader.LINKS);
  }

  /** Whether {@code links.yml} exists yet (M8): until it does, the upgrade hasn't run. */
  public boolean linksFileExists() {
    return java.nio.file.Files.exists(linksFile);
  }

  /** The Hall's own parts: the hub, the Hall spawn, the Hall's exits and links. */
  public HallLayout layout() {
    return config.get().hall();
  }

  /** Where plain {@code /hof} lands: the Hall spawn, standing in its block (questions 244). */
  public Optional<Position> hallSpawn() {
    return layout().spawn().map(spawn -> land(spawn, layout().areas().entry()));
  }

  /** How close another player may already stand to a spot an arrival is given (questions 279). */
  private static final double APART = 1.5;

  /**
   * Where to land at a point that may be a box (questions 279): in a box, the free floor spot (a
   * solid block under two free ones) nearest its middle with nobody within 1.5 blocks, else the
   * nearest; with none, the point itself. Faces the point's way.
   */
  Position land(Position point, Optional<Bounds> area) {
    if (area.isEmpty()) {
      return standOn(point);
    }
    Bounds box = area.get();
    double cx = (box.minX() + box.maxX() + 1) / 2.0;
    double cy = box.minY();
    double cz = (box.minZ() + box.maxZ() + 1) / 2.0;
    List<Position> others =
        platform.players().online().stream()
            .map(p -> platform.players().position(p.id()))
            .filter(at -> at.dimension().equals(box.dimension()))
            .toList();
    Position best = null;
    double bestDistance = Double.MAX_VALUE;
    Position free = null;
    double freeDistance = Double.MAX_VALUE;
    for (int x = box.minX(); x <= box.maxX(); x++) {
      for (int y = box.minY(); y <= box.maxY(); y++) {
        for (int z = box.minZ(); z <= box.maxZ(); z++) {
          String d = box.dimension();
          if (!platform.world().block(Position.of(d, x, y - 1, z)).solid()
              || !platform.world().block(Position.of(d, x, y, z)).passable()
              || !platform.world().block(Position.of(d, x, y + 1, z)).passable()) {
            continue;
          }
          double mx = x + 0.5;
          double my = y;
          double mz = z + 0.5;
          double distance = Math.hypot(Math.hypot(mx - cx, mz - cz), y - cy);
          Position spot = new Position(d, mx, y, mz, point.yaw(), 0f);
          if (distance < bestDistance) {
            best = spot;
            bestDistance = distance;
          }
          boolean crowded =
              others.stream()
                  .anyMatch(
                      o -> Math.hypot(o.x() - mx, o.z() - mz) < APART && Math.abs(o.y() - my) < 2);
          if (!crowded && distance < freeDistance) {
            free = spot;
            freeDistance = distance;
          }
        }
      }
    }
    if (free != null) {
      return free;
    }
    return best != null ? best : standOn(point);
  }

  /** Whether hall.yml was left out at startup, so it mustn't be written over. */
  public boolean hallLeftOut() {
    return !config.get().hallLeftOut().isEmpty();
  }

  /**
   * Saves hall.yml: the live config has it at once, and the file is written on the writer thread.
   * Refused while hall.yml is left out, since writing it would replace the admin's hub, spawn and
   * links with what little the live config holds.
   */
  public CompletableFuture<Void> saveHall(HallLayout hall) {
    if (hallLeftOut()) {
      return CompletableFuture.failedFuture(
          new IllegalStateException("hall.yml was left out at startup; fix it and /season reload"));
    }
    HallLayout before = layout();
    config.set(config.get().withHall(hall));
    Path file = hallFile;
    Path links = linksFile;
    Path backupDir = backups.resolve("hall");
    Path linksBackupDir = backups.resolve("links");
    // hall.yml and links.yml are written only when their own parts change (M8), so an edit of
    // links never rewrites hall.yml and its frozen 1.1 links stay as they were.
    boolean hallChanged = !before.hallPartsEqual(hall);
    boolean linksChanged = linksChanged(before, hall);
    return pending(
        new Undo.OfHall(before, hall),
        writer
            .submit(() -> {
              if (hallChanged) {
                HallFiles.write(file, backupDir, hall);
              }
              if (linksChanged) {
                LinksFiles.write(links, linksBackupDir, hall);
              }
              return Boolean.TRUE;
            })
            .thenApply(done -> (Void) null)
            .whenComplete((done, failure) -> {
              if (failure != null) {
                LOG.error("Can't write {}", hallChanged ? file : links, failure);
              }
            }));
  }

  /**
   * Saves a gallery: the live config has it at once, and its file is written on the writer thread.
   */
  public CompletableFuture<Void> save(Gallery gallery) {
    return save(gallery, true);
  }

  /**
   * {@link #save(Gallery)}, without redrawing the cells whose anchors changed: for a change the
   * drawing itself makes, such as a plaque's guessed facing.
   */
  CompletableFuture<Void> saveWithoutRedraw(Gallery gallery) {
    return save(gallery, false);
  }

  private CompletableFuture<Void> save(Gallery gallery, boolean redrawMoved) {
    Optional<Gallery> before = gallery(gallery.id());

    config.set(config.get().withGallery(gallery));
    if (redrawMoved && before.isPresent()) {
      redrawMoved(before.get(), gallery);
    }
    Path file = galleryFile.apply(gallery.id());
    Path backupDir = backups.resolve("galleries");
    return pending(
        new Undo.OfGallery(gallery.id(), before, Optional.of(gallery)),
        writer
            .submit(() -> {
              GalleryFiles.write(file, backupDir, gallery);
              return Boolean.TRUE;
            })
            .thenApply(done -> (Void) null)
            .whenComplete((done, failure) -> {
              if (failure != null) {
                LOG.error("Can't write {}", file, failure);
              }
            }));
  }

  /**
   * Redraws each owned cell of a season gallery whose anchors or bounds a save changed. A stamp
   * draws its own cells, so a gallery held for one is left alone.
   */
  private void redrawMoved(Gallery before, Gallery after) {
    if (after.kind() != Gallery.Kind.SEASON || heldForStamp(after.id())) {
      return;
    }
    // Plaques are fitted to their room at their size, so a new size draws them again too.
    boolean resized = !before.settings().plaqueScale().equals(after.settings().plaqueScale());
    for (Cell cell : after.cells()) {
      Optional<PlayerId> owner = cell.owner(after.season());
      Optional<Cell> was = before.cell(cell.id());
      if (owner.isPresent()
          && was.isPresent()
          && (resized || !placed(was.get()).equals(placed(cell)))) {
        redraw.accept(owner.get(), after.season());
      }
    }
  }

  /** What decides where and how a cell's displays stand: its bounds, pose and anchors. */
  private static List<Object> placed(Cell cell) {
    return List.of(cell.bounds(), cell.pose(), cell.anchors(), cell.placeholder(), cell.card());
  }

  /** Removes a gallery and its file, keeping a backup (questions 269). */
  public CompletableFuture<Void> remove(Gallery gallery) {
    Optional<Gallery> before = gallery(gallery.id());
    config.set(config.get().withoutGallery(gallery.id()));
    Path file = galleryFile.apply(gallery.id());
    Path backupDir = backups.resolve("galleries");
    return pending(
        new Undo.OfGallery(gallery.id(), before, Optional.empty()),
        writer
            .submit(() -> {
              com.petepeterepeat.seasons.core.store.AtomicFiles.deleteKeepingBackup(
                  file, backupDir);
              return Boolean.TRUE;
            })
            .thenApply(done -> (Void) null)
            .whenComplete((done, failure) -> {
              if (failure != null) {
                LOG.error("Can't remove {}", file, failure);
              }
            }));
  }

  // Undo (questions 275)

  /** What {@code /hof undo} puts back: a file as it was before an edit, and as the edit left it. */
  private sealed interface Undo {
    record OfGallery(String id, Optional<Gallery> before, Optional<Gallery> after)
        implements Undo {}

    record OfHall(HallLayout before, HallLayout after) implements Undo {}

    /** A cell's blocks laid out or cleared (1.8.2), put back from its snapshot. */
    record OfCell(String cell) implements Undo {}

    /** Two cells' contents swapped or moved (M14), put back by swapping them again. */
    record OfMove(String cell) implements Undo {}

    /** A Hall display added, moved, turned or removed (M14). */
    record OfDisplays() implements Undo {}
  }

  private final Map<String, Undo> undos = new HashMap<>();

  private static String undoKey(com.petepeterepeat.seasons.core.command.CommandSource source) {
    return source.player().map(p -> p.uuid().toString()).orElse("console");
  }

  /** A save and its undo, until the command that made it claims it. */
  private record Pending(CompletableFuture<Void> save, Undo undo) {}

  /** The latest saves' undos, newest last; a save nobody claims soon drops off. */
  private final List<Pending> unclaimed = new ArrayList<>();

  private CompletableFuture<Void> pending(Undo undo, CompletableFuture<Void> save) {
    unclaimed.add(new Pending(save, undo));
    if (unclaimed.size() > 16) {
      unclaimed.removeFirst();
    }
    return save;
  }

  /**
   * Makes a save the source's last Hall edit, which {@code /hof undo} puts back (questions 275).
   * Every command edit goes through {@link CellEdits#saved}, which claims it.
   */
  @SuppressWarnings("ReferenceEquality") // The very save just made, not an equal one.
  public void claimUndo(
      com.petepeterepeat.seasons.core.command.CommandSource source, CompletableFuture<Void> save) {
    for (int i = unclaimed.size() - 1; i >= 0; i--) {
      if (unclaimed.get(i).save() == save) {
        undos.put(undoKey(source), unclaimed.remove(i).undo());
        return;
      }
    }
  }

  /** What an undo came to. */
  public sealed interface UndoResult {
    record Nothing() implements UndoResult {}

    record Changed(String file) implements UndoResult {}

    record Undone(String file, CompletableFuture<Void> saved, Optional<Gallery> gallery)
        implements UndoResult {}

    /** The last edit laid out or cleared a cell (1.8.2): its snapshot puts it back. */
    record Cell(String cell) implements UndoResult {}

    /** The last edit moved cells' contents (M14): swapping them again puts them back. */
    record Move(String cell) implements UndoResult {}

    /** The last edit changed a Hall display (M14). */
    record Displays() implements UndoResult {}
  }

  /** Makes a change to the Hall's displays the source's last Hall edit, for {@code /hof undo}. */
  public void claimDisplayUndo(com.petepeterepeat.seasons.core.command.CommandSource source) {
    undos.put(undoKey(source), new Undo.OfDisplays());
  }

  /**
   * Opens a live cell's view instead of its archive, if the cell is live (M14); false if it isn't.
   */
  private java.util.function.BiPredicate<PlayerId, CellRef> liveView = (viewer, ref) -> false;

  public void bindLiveView(java.util.function.BiPredicate<PlayerId, CellRef> next) {
    liveView = next;
  }

  /** Makes a move of cells' contents the source's last Hall edit, for {@code /hof undo}. */
  public void claimMoveUndo(
      com.petepeterepeat.seasons.core.command.CommandSource source, String cell) {
    undos.put(undoKey(source), new Undo.OfMove(cell));
  }

  /** Makes a cell's layout or clear the source's last Hall edit, for {@code /hof undo}. */
  public void claimCellUndo(
      com.petepeterepeat.seasons.core.command.CommandSource source, String cell) {
    undos.put(undoKey(source), new Undo.OfCell(cell));
  }

  /**
   * {@code /hof undo}: the source's last Hall edit put back, if its file is as the edit left it.
   */
  public UndoResult undo(com.petepeterepeat.seasons.core.command.CommandSource source) {
    Undo undo = undos.get(undoKey(source));
    if (undo == null) {
      return new UndoResult.Nothing();
    }
    return switch (undo) {
      case Undo.OfGallery(String id, Optional<Gallery> before, Optional<Gallery> after) -> {
        if (!gallery(id).equals(after)) {
          yield new UndoResult.Changed("galleries/" + id + ".yml");
        }
        undos.remove(undoKey(source));
        CompletableFuture<Void> saved =
            before.isPresent() ? save(before.get()) : remove(after.orElseThrow());
        // An undo is no edit of its own to undo (one level, questions 275).
        unclaimed.removeLast();
        yield new UndoResult.Undone("galleries/" + id + ".yml", saved, before);
      }
      case Undo.OfCell(String cell) -> {
        undos.remove(undoKey(source));
        yield new UndoResult.Cell(cell);
      }
      case Undo.OfMove(String cell) -> {
        undos.remove(undoKey(source));
        yield new UndoResult.Move(cell);
      }
      case Undo.OfDisplays() -> {
        undos.remove(undoKey(source));
        yield new UndoResult.Displays();
      }
      case Undo.OfHall(HallLayout before, HallLayout after) -> {
        String name = linksChanged(before, after) ? "links.yml" : "hall.yml";
        if (!layout().equals(after)) {
          yield new UndoResult.Changed(name);
        }
        undos.remove(undoKey(source));
        CompletableFuture<Void> saved = saveHall(before);
        unclaimed.removeLast();
        yield new UndoResult.Undone(name, saved, Optional.empty());
      }
    };
  }

  /** Whether links.yml's parts differ between two layouts: links, points or the upgrade note. */
  private static boolean linksChanged(HallLayout before, HallLayout after) {
    return !before.links().equals(after.links())
        || !before.points().equals(after.points())
        || !before.upgrade().equals(after.upgrade());
  }

  /** Records a Hall edit in the audit log. */
  public void audited(String actor, String action, String target, String details) {
    audit.record(actor, action, target, "ok", details);
  }

  /** What a cell argument names. */
  public sealed interface Resolved {
    record Found(CellRef ref) implements Resolved {}

    record NotFound() implements Resolved {}

    record Ambiguous() implements Resolved {}
  }

  /** A cell named as {@code gallery:cell}, or by its id alone when only one gallery has it. */
  public Resolved resolve(String name) {
    int colon = name.indexOf(':');
    if (colon >= 0) {
      Optional<Gallery> gallery = gallery(name.substring(0, colon));
      Optional<Cell> cell = gallery.flatMap(g -> g.cell(name.substring(colon + 1)));
      return cell.isPresent()
          ? new Resolved.Found(new CellRef(gallery.orElseThrow(), cell.get()))
          : new Resolved.NotFound();
    }
    List<CellRef> found = new ArrayList<>();
    for (Gallery gallery : galleries()) {
      gallery.cell(name).ifPresent(cell -> found.add(new CellRef(gallery, cell)));
    }
    return switch (found.size()) {
      case 0 -> new Resolved.NotFound();
      case 1 -> new Resolved.Found(found.getFirst());
      default -> new Resolved.Ambiguous();
    };
  }

  /** The cell a player owns for a season, in that season's galleries. */
  public Optional<CellRef> cellOf(PlayerId player, int season) {
    for (Gallery gallery : seasonGalleries(season)) {
      Optional<Cell> cell = gallery.cellOf(player);
      if (cell.isPresent()) {
        return Optional.of(new CellRef(gallery, cell.get()));
      }
    }
    return Optional.empty();
  }

  /** The cell whose bounds hold a position, in any gallery. */
  public Optional<CellRef> cellAt(Position position) {
    for (Gallery gallery : galleries()) {
      if (gallery.contains(position)) {
        Optional<Cell> cell = gallery.cellAt(position);
        if (cell.isPresent()) {
          return Optional.of(new CellRef(gallery, cell.get()));
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Whether a block is Seasons' to protect: in the Hall, or a link's block anywhere (questions
   * 248).
   */
  public boolean guarded(Position block) {
    return inHall(block) || layout().linkAt(block).isPresent();
  }

  /** Whether a position is in the Hall: inside the hub or any gallery's bounds. */
  public boolean inHall(Position position) {
    return config.get().inHall(position);
  }

  /**
   * Whether a player may be inside a cell now: anyone may, unless its gallery's access is {@code
   * bounds}, where only its owner may while they may decorate it, and bypass holders (questions
   * 168).
   */
  public boolean mayBeIn(PlayerId player, CellRef ref) {
    return ref.gallery().access(config.get().config()) != SeasonsConfig.CellAccess.BOUNDS
        || canDecorate(player, ref)
        || platform.permissions().has(player, BYPASS);
  }

  /**
   * Whether a position is in the gate plane of a cell in a {@code gate} gallery, inside the cell or
   * in its doorway (questions 250).
   */
  public boolean inGate(Position position) {
    SeasonsConfig settings = config.get().config();
    for (Gallery gallery : galleries()) {
      if (gallery.access(settings) != SeasonsConfig.CellAccess.GATE
          || !gallery.contains(position)) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        if (cell.gate().map(plane -> plane.contains(position)).orElse(false)) {
          return true;
        }
      }
    }
    return false;
  }

  /** Where a player stands in a gallery outside its cells: its entry, else the Hall spawn. */
  public Optional<Position> galleryEntry(Gallery gallery) {
    return gallery.entry().map(entry -> land(entry, gallery.areas().entry())).or(this::hallSpawn);
  }

  /** Where to send a player to their cell: its entry anchor, else in front of its figure. */
  public Optional<Position> arrival(CellRef ref) {
    Optional<Anchor> entry = ref.cell().anchor(AnchorType.ENTRY);
    if (entry.isPresent()) {
      return Optional.of(land(entry.get().at(), entry.get().area()));
    }
    Optional<Anchor> figure = ref.cell().anchor(AnchorType.FIGURE);
    if (figure.isPresent()) {
      Position at = figure.get().at();
      double radians = Math.toRadians(at.yaw());
      // Two blocks in front of the figure, facing it.
      Position front =
          new Position(
              at.dimension(),
              at.blockX() + 0.5 - 2 * Math.sin(radians),
              at.y(),
              at.blockZ() + 0.5 + 2 * Math.cos(radians),
              at.yaw() + 180f,
              0f);
      return Optional.of(front);
    }
    return ref.gallery().entry().map(HallService::standOn);
  }

  /** The middle of a block, where a player stands, keeping the yaw. */
  static Position standOn(Position block) {
    return new Position(
        block.dimension(),
        block.blockX() + 0.5,
        block.blockY(),
        block.blockZ() + 0.5,
        block.yaw(),
        0f);
  }

  // Assignment

  /** Whether a cell can be handed out for a season: it has a figure anchor and no owner. */
  static boolean isFree(Cell cell, int season) {
    return cell.owner(season).isEmpty() && cell.anchor(AnchorType.FIGURE).isPresent();
  }

  /** The free cells of a season's galleries. */
  public List<CellRef> freeCells(int season) {
    List<CellRef> free = new ArrayList<>();
    for (Gallery gallery : seasonGalleries(season)) {
      for (Cell cell : gallery.cells()) {
        if (isFree(cell, season)) {
          free.add(new CellRef(gallery, cell));
        }
      }
    }
    return free;
  }

  /**
   * Whether a cell shows a placeholder while its owner isn't archived (M11 plan, H2; questions
   * 389): one an admin asked for, or, with {@code cells.placeholder}, once its season has ended,
   * one whose owner played it and isn't archived into it.
   */
  public boolean placeholderShown(CellRef ref) {
    int season = ref.gallery().season();
    return ref.gallery().kind() == Gallery.Kind.SEASON
        && ref.cell().owner(season).isPresent()
        && (ref.cell().placeholder()
            || inProgressShown(ref)
            || (config.get().config().cells().placeholder()
                && ended(season)
                && ref.cell()
                    .owner(season)
                    .flatMap(players::find)
                    .map(r -> r.played(season) && r.archivedThrough() < season)
                    .orElse(false)));
  }

  /**
   * Whether a cell shows its owner's figure while its season is played (1.8.2): with {@code
   * cells.inProgressFigure: skin}, an owned cell of the season being played, its owner not yet
   * archived into it.
   */
  public boolean inProgressShown(CellRef ref) {
    int season = ref.gallery().season();
    return ref.gallery().kind() == Gallery.Kind.SEASON
        && ref.gallery().inProgressFigure(config.get().config())
            != SeasonsConfig.InProgressFigure.NONE
        && !ref.cell().placeholder()
        && state.get().map(s -> s.season() == season && playing(s)).orElse(false)
        && ref.cell()
            .owner(season)
            .map(owner -> players.find(owner).map(r -> r.archivedThrough() < season).orElse(true))
            .orElse(false);
  }

  /** Whether a season is over: a later one is recorded, or its Intermission has begun. */
  boolean ended(int season) {
    return state
        .get()
        .map(s ->
            s.season() > season
                || (s.season() == season && s.phase() instanceof Phase.Intermission))
        .orElse(false);
  }

  /** The name Seasons or the server knows a player by, else their id. */
  public String nameOf(PlayerId player) {
    return players
        .find(player)
        .map(PlayerRecord::lastName)
        .or(() -> platform.players().knownName(player))
        .orElse(player.toString());
  }

  private @Nullable Roster roster;

  /** Which accounts are whose alts (questions 407). */
  public void bindRoster(Roster next) {
    this.roster = next;
  }

  /** Whether an account is linked as someone's alt. */
  boolean isAlt(PlayerId player) {
    return roster != null && roster.isAlt(player);
  }

  /** Whose alt an account is, if it is one. */
  Optional<PlayerId> mainOf(PlayerId player) {
    return roster == null ? Optional.empty() : roster.main(player);
  }

  /** Whether an archive of a player's exists for a season. */
  CompletableFuture<Boolean> hasArchive(PlayerId player, int season) {
    return writer.submit(() -> archives.exists(player, season));
  }

  /**
   * Whether the only reason a season has no free cell is that its unowned cells have no figure
   * anchor, so none can be handed out.
   */
  boolean lacksFigures(int season) {
    return freeCells(season).isEmpty()
        && seasonGalleries(season).stream()
            .flatMap(g -> g.cells().stream())
            .anyMatch(c -> c.owner(season).isEmpty() && c.anchor(AnchorType.FIGURE).isEmpty());
  }

  /**
   * Whether a player has played enough of a season to earn a cell. An alt never earns one: its
   * archive opens from its main account's.
   */
  boolean earnsCell(PlayerRecord record, int season) {
    if (isAlt(record.id())) {
      return false;
    }
    Duration needed = config.get().config().cells().minPlaytime();
    return Optional.ofNullable(record.seasons().get(season))
        .map(play -> play.playTime().compareTo(needed) >= 0)
        .orElse(false);
  }

  /** Players who earned a cell in a season and have none. */
  public List<PlayerRecord> withoutCell(int season) {
    return players.all().stream()
        .filter(r -> earnsCell(r, season))
        .filter(r -> cellOf(r.id(), season).isEmpty())
        .sorted(Comparator.comparing(PlayerRecord::lastName))
        .toList();
  }

  /**
   * The player's cell for a season, handing them a free one first if they earned one and the
   * assignment strategy hands cells out. Tells them which, if they are online.
   */
  public Optional<CellRef> ensureCell(PlayerId player, int season) {
    return ensureCell(player, season, false);
  }

  /**
   * {@link #ensureCell(PlayerId, int)} for a player archived into the season. One Seasons never saw
   * play it, because they played it before {@code /season init} and were away from then until its
   * end, earns a cell too: their play time is unknown, not short (questions 339).
   */
  public Optional<CellRef> ensureArchivedCell(PlayerId player, int season) {
    return ensureCell(player, season, true);
  }

  private Optional<CellRef> ensureCell(PlayerId player, int season, boolean archived) {
    Optional<CellRef> owned = cellOf(player, season);
    if (owned.isPresent()) {
      return owned;
    }
    Optional<PlayerRecord> record = players.find(player);
    if (record.isEmpty()
        || isAlt(player)
        || !(earnsCell(record.get(), season) || (archived && !record.get().played(season)))) {
      return Optional.empty();
    }
    List<CellRef> free = freeCells(season).stream().filter(ref -> handsOut(ref.gallery())).toList();
    if (free.isEmpty()) {
      return Optional.empty();
    }
    CellRef chosen = pick(free);
    CellRef assigned = assign(chosen, season, Optional.of(player));
    tell(player, season, assigned);
    dealt.dealt(player, assigned, batch);
    if (archived && ended(season)) {
      lateCell.accept(player, assigned);
    } else if (inProgressShown(assigned)) {
      redraw.accept(player, season);
    }
    return Optional.of(assigned);
  }

  /** Hears of a cell handed out by itself (a deal or a login), not by an admin (1.8.2). */
  @FunctionalInterface
  public interface DealtListener {
    /**
     * A cell was dealt.
     *
     * @param batch the same for every cell of one deal; 0 for a cell dealt on its own, at a login
     */
    void dealt(PlayerId player, CellRef ref, long batch);
  }

  private DealtListener dealt = (player, ref, batch) -> {};

  /** The deal under way, or 0. */
  private long batch;

  public void bindDealt(DealtListener next) {
    this.dealt = next;
  }

  /**
   * Lays out a season's cells before they are dealt (1.8.2): completes once every cell that can be
   * has been brought up to the default layout.
   */
  private java.util.function.IntFunction<CompletableFuture<?>> prepare =
      season -> CompletableFuture.completedFuture(null);

  /** Whether a season's cells need laying out before a deal. */
  private java.util.function.IntPredicate needsPreparing = season -> false;

  public void bindPrepare(
      java.util.function.IntPredicate needs,
      java.util.function.IntFunction<CompletableFuture<?>> next) {
    this.needsPreparing = needs;
    this.prepare = next;
  }

  /**
   * Deals cells now to everyone who earned one and has none (1.8.2): the season's cells laid out
   * first, and players ranked first for ranked galleries, both off the server thread; then the
   * cells go out on it, if {@code wanted} still holds. Nobody gets a cell any other way meanwhile.
   * Completes with the cells dealt.
   */
  public CompletableFuture<List<CellRef>> deal(
      int season, java.util.function.BooleanSupplier wanted) {
    return deal(season, wanted, false);
  }

  /**
   * {@link #deal(int, java.util.function.BooleanSupplier)}; with {@code includeLate}, players who
   * wait for final decorating are dealt too (1.8.4, {@code /season decorate deal --late}).
   */
  public CompletableFuture<List<CellRef>> deal(
      int season, java.util.function.BooleanSupplier wanted, boolean includeLate) {
    holdDeals(season, false);
    boolean ranked = seasonGalleries(season).stream().anyMatch(this::ranks);
    boolean preparing = needsPreparing.test(season);
    if (!ranked && !preparing) {
      return CompletableFuture.completedFuture(
          wanted.getAsBoolean() ? assignDealt(season, List.of(), includeLate) : List.of());
    }
    if (rankingFor == season) {
      return CompletableFuture.failedFuture(new IllegalStateException("already dealing"));
    }
    String by = config.get().config().cells().rankBy();
    rankingFor = season;
    CompletableFuture<List<PlayerId>> rank =
        ranked
            ? ranking
                .apply(season, by)
                .exceptionally(failure -> {
                  LOG.warn("Couldn't rank Season {}'s players by {}", season, by, failure);
                  return List.of();
                })
            : CompletableFuture.completedFuture(List.of());
    CompletableFuture<?> laid =
        preparing
            ? prepare
                .apply(season)
                .exceptionally(failure -> {
                  LOG.warn("Couldn't lay out Season {}'s cells", season, failure);
                  return null;
                })
            : CompletableFuture.completedFuture(null);
    CompletableFuture<List<CellRef>> out = new CompletableFuture<>();
    var _ =
        laid.thenCombine(rank, (l, r) -> r)
            .whenCompleteAsync(
                (order, failure) -> {
                  try {
                    out.complete(
                        failure == null && wanted.getAsBoolean()
                            ? assignDealt(season, order, includeLate)
                            : List.of());
                  } catch (RuntimeException e) {
                    out.completeExceptionally(e);
                  } finally {
                    rankingFor = -1;
                  }
                },
                platform.scheduler()::runGlobal);
    return out;
  }

  /**
   * The season whose cells an admin took back (1.8.2): until they deal again, nobody online is
   * handed a cell by themselves, so the deal can be put right first. -1 for none.
   */
  private int heldFor = -1;

  /** Holds a season's cells back from going out by themselves, or lets them go again. */
  public void holdDeals(int season, boolean held) {
    if (held) {
      heldFor = season;
    } else if (heldFor == season) {
      heldFor = -1;
    }
  }

  /** Whether a season's cells are held back from going out by themselves. */
  public boolean dealsHeld(int season) {
    return heldFor == season;
  }

  /** Whether a deal of a season's cells is under way, waiting for the layout or the ranking. */
  public boolean dealing(int season) {
    return rankingFor == season;
  }

  /** {@link #assignAll(int, List)}, saying which cells it dealt. */
  private List<CellRef> assignDealt(int season, List<PlayerId> rank) {
    return assignDealt(season, rank, false);
  }

  private List<CellRef> assignDealt(int season, List<PlayerId> rank, boolean includeLate) {
    List<CellRef> out = new ArrayList<>();
    DealtListener before = dealt;
    dealt =
        (player, ref, deal) -> {
          out.add(ref);
          before.dealt(player, ref, deal);
        };
    batch = Math.max(clock.millis(), lastBatch + 1);
    long started = batch;
    try {
      assignAll(season, rank, includeLate);
    } finally {
      dealt = before;
      batch = 0;
    }
    lastBatch = started;
    return out;
  }

  /** The last deal's batch, so ids keep increasing. */
  private long lastBatch;

  /** Hears of a cell handed out after the season ended, to a player back late (M11 plan, H2). */
  private java.util.function.BiConsumer<PlayerId, CellRef> lateCell = (player, ref) -> {};

  public void bindLateCell(java.util.function.BiConsumer<PlayerId, CellRef> next) {
    this.lateCell = next;
  }

  /** Hands everyone who played a season and has no cell a free one. Returns how many own one. */
  public int assignAll(int season) {
    return assignAll(season, List.of());
  }

  /**
   * Hands everyone who played a season and has no cell a free one, those ranked first in {@code
   * rank}'s order, each taking the free cell nearest the Hall in a ranked gallery; the rest after,
   * by who played the season first. Returns how many own one.
   */
  int assignAll(int season, List<PlayerId> rank) {
    return assignAll(season, rank, false);
  }

  private int assignAll(int season, List<PlayerId> rank, boolean includeLate) {
    if (seasonGalleries(season).stream().anyMatch(this::handsOut)) {
      for (PlayerRecord record : waiting(season, rank, includeLate)) {
        ensureCell(record.id(), season);
      }
    }
    return (int)
        seasonGalleries(season).stream()
            .flatMap(g -> g.cells().stream())
            .filter(c -> c.owner(season).isPresent())
            .count();
  }

  /**
   * Everyone who earned a cell in a season and has none, in the order a deal hands them out: by
   * {@code rank} first in a ranked season, then by who played the season first; else by name.
   */
  List<PlayerRecord> waiting(int season, List<PlayerId> rank) {
    return waiting(season, rank, false);
  }

  /**
   * {@link #waiting(int, List)}: without {@code includeLate}, leaving out the players who wait for
   * final decorating (1.8.4).
   */
  List<PlayerRecord> waiting(int season, List<PlayerId> rank, boolean includeLate) {
    Optional<SeasonState> current = state.get();
    List<PlayerRecord> waiting = new ArrayList<>(withoutCell(season));
    if (!includeLate && current.isPresent()) {
      waiting.removeIf(r -> waitsForFinal(r, current.get()));
    }
    if (seasonGalleries(season).stream().anyMatch(this::ranks)) {
      Map<PlayerId, Integer> place = new HashMap<>();
      for (int i = 0; i < rank.size(); i++) {
        place.putIfAbsent(rank.get(i), i);
      }
      waiting.sort(
          Comparator.<PlayerRecord>comparingInt(r -> place.getOrDefault(r.id(), Integer.MAX_VALUE))
              .thenComparing(r ->
                  java.util.Optional.ofNullable(r.seasons().get(season))
                      .map(PlayerRecord.SeasonPlay::firstSeen)
                      .orElse(Instant.MAX))
              .thenComparing(PlayerRecord::lastName));
    }
    return waiting;
  }

  /** A season's players ranked for its ranked galleries; empty if none ranks. */
  public CompletableFuture<List<PlayerId>> rankFor(int season) {
    return seasonGalleries(season).stream().anyMatch(this::ranks)
        ? ranking.apply(season, config.get().config().cells().rankBy())
        : CompletableFuture.completedFuture(List.of());
  }

  /**
   * The cells a deal could hand out (1.8.2): the free ones, and with {@code withLayout} the unowned
   * ones with bounds that laying out would give a figure.
   */
  public List<CellRef> dealable(int season, boolean withLayout) {
    List<CellRef> out = new ArrayList<>();
    for (Gallery gallery : seasonGalleries(season)) {
      if (!handsOut(gallery)) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        if (cell.owner(season).isPresent()) {
          continue;
        }
        if (cell.anchor(AnchorType.FIGURE).isPresent()
            || (withLayout && cell.bounds().isPresent() && layoutFits(cell.bounds().get()))) {
          out.add(new CellRef(gallery, cell));
        }
      }
    }
    return out;
  }

  /** Whether a cell is big enough to lay out, whichever side its doorway is on. */
  static boolean layoutFits(Bounds b) {
    return b.maxX() - b.minX() + 1 >= DefaultLayout.MIN_SIZE
        && b.maxZ() - b.minZ() + 1 >= DefaultLayout.MIN_SIZE
        && b.maxY() - b.minY() + 1 >= DefaultLayout.MIN_SIZE;
  }

  /**
   * Who a deal would give which cell, giving none (a dry run, 1.8.2). In a random gallery the real
   * deal draws again.
   */
  public List<Map.Entry<PlayerId, CellRef>> preview(
      int season, List<PlayerId> rank, boolean withLayout) {
    return preview(season, rank, withLayout, false);
  }

  /** {@link #preview(int, List, boolean)}, with the late players too if asked (1.8.4). */
  public List<Map.Entry<PlayerId, CellRef>> preview(
      int season, List<PlayerId> rank, boolean withLayout, boolean includeLate) {
    List<Map.Entry<PlayerId, CellRef>> out = new ArrayList<>();
    List<CellRef> free = new ArrayList<>(dealable(season, withLayout));
    for (PlayerRecord record : waiting(season, rank, includeLate)) {
      if (free.isEmpty()) {
        break;
      }
      CellRef chosen = pick(free);
      free.removeIf(ref -> ref.key().equals(chosen.key()));
      out.add(Map.entry(record.id(), chosen));
    }
    return out;
  }

  /** Whether a season's galleries hand cells out by themselves: random, ordered or ranked. */
  public boolean dealsCells(int season) {
    return seasonGalleries(season).stream().anyMatch(this::handsOut);
  }

  /** The assignment a season's galleries use, as written in the config: the first's. */
  public SeasonsConfig.CellAssignment assignment(int season) {
    return seasonGalleries(season).stream()
        .findFirst()
        .map(g -> g.assignment(config.get().config()))
        .orElse(config.get().config().cells().assignment());
  }

  /** Whether a gallery's cells are claimed with {@code /hof claim}. */
  private boolean claims(Gallery gallery) {
    return gallery.assignment(config.get().config()) == SeasonsConfig.CellAssignment.CLAIM;
  }

  /** The free cells of a season's {@code claim} galleries. */
  private List<CellRef> claimable(int season) {
    return freeCells(season).stream().filter(ref -> claims(ref.gallery())).toList();
  }

  /**
   * A player archived without a cell who could have claimed one gets a free one at random, so
   * nobody who played goes without displays while a cell is free (questions 167).
   */
  private Optional<CellRef> unclaimed(PlayerId player, int season, boolean archived) {
    List<CellRef> free = claimable(season);
    if (free.isEmpty()
        || isAlt(player)
        || !players
            .find(player)
            .map(r -> earnsCell(r, season) || (archived && !r.played(season)))
            .orElse(false)) {
      return Optional.empty();
    }
    CellRef assigned = assign(free.get(random.nextInt(free.size())), season, Optional.of(player));
    tell(player, season, assigned);
    return Optional.of(assigned);
  }

  /** What {@code /hof claim} came to. */
  public sealed interface ClaimResult {
    record Refused(String messageKey, List<String> placeholders) implements ClaimResult {}

    record Claimed(CellRef cell) implements ClaimResult {}

    /** No cell named and none where they stand: the free cells to choose from. */
    record Free(List<CellRef> cells) implements ClaimResult {}
  }

  private static ClaimResult refusedClaim(String key, String... placeholders) {
    return new ClaimResult.Refused(key, List.of(placeholders));
  }

  /**
   * {@code /hof claim [cell]}: a free cell of a {@code claim} gallery, during the window, for a
   * player who played the season and has none. Without a cell, the one they stand in.
   */
  public ClaimResult claim(PlayerId player, Optional<String> name) {
    Optional<SeasonState> found = state.get();
    if (found.isEmpty() || !playing(found.get()) || !found.get().decorating().open()) {
      return refusedClaim("hof.claim.closed");
    }
    int season = found.get().season();
    Optional<CellRef> mine = cellOf(player, season);
    if (mine.isPresent()) {
      return refusedClaim("hof.claim.already", "cell", mine.get().cell().id());
    }
    if (!players.find(player).map(r -> earnsCell(r, season)).orElse(false)) {
      return refusedClaim("hof.claim.not-played", "season", Integer.toString(season));
    }
    List<CellRef> free = claimable(season);
    CellRef chosen;
    if (name.isEmpty()) {
      Optional<CellRef> here =
          cellAt(platform.players().position(player))
              .filter(ref -> free.stream().anyMatch(f -> f.key().equals(ref.key())));
      if (here.isEmpty()) {
        return free.isEmpty() ? refusedClaim("hof.claim.none-free") : new ClaimResult.Free(free);
      }
      chosen = here.get();
    } else {
      String cell = name.get();
      CellRef ref;
      switch (resolve(cell)) {
        case Resolved.Found(CellRef named) -> ref = named;
        case Resolved.Ambiguous() -> {
          return refusedClaim("hof.ambiguous-cell", "cell", cell);
        }
        case Resolved.NotFound() -> {
          return refusedClaim("hof.no-cell", "cell", cell);
        }
      }
      if (ref.gallery().kind() != Gallery.Kind.SEASON || ref.gallery().season() != season) {
        return refusedClaim(
            "hof.claim.other-season", "cell", cell, "season", Integer.toString(season));
      }
      if (!claims(ref.gallery())) {
        return refusedClaim("hof.claim.not-claimed", "gallery", ref.gallery().id());
      }
      if (!isFree(ref.cell(), season)) {
        return refusedClaim("hof.claim.taken", "cell", ref.cell().id());
      }
      chosen = ref;
    }
    CellRef claimed = assign(chosen, season, Optional.of(player));
    audit.record(
        platform.players().knownName(player).orElse(player.toString()),
        "claim",
        claimed.key(),
        "claimed",
        "Season " + season);
    return new ClaimResult.Claimed(claimed);
  }

  /** Whether a gallery hands its cells out by itself: random, ordered or ranked assignment. */
  private boolean handsOut(Gallery gallery) {
    if (gallery.showcase().isPresent()) {
      // A showcase's cells follow the ranking until the season ends (M14).
      return false;
    }
    SeasonsConfig.CellAssignment strategy = gallery.assignment(config.get().config());
    return strategy == SeasonsConfig.CellAssignment.RANDOM
        || strategy == SeasonsConfig.CellAssignment.ORDERED
        || strategy == SeasonsConfig.CellAssignment.RANKED;
  }

  private boolean ranks(Gallery gallery) {
    return gallery.assignment(config.get().config()) == SeasonsConfig.CellAssignment.RANKED;
  }

  /**
   * The first free cell if its gallery hands cells out in order, the one nearest the Hall spawn if
   * it ranks them, else one at random.
   */
  private CellRef pick(List<CellRef> free) {
    CellRef first = free.getFirst();
    SeasonsConfig.CellAssignment strategy = first.gallery().assignment(config.get().config());
    if (strategy == SeasonsConfig.CellAssignment.ORDERED) {
      return first;
    }
    if (strategy == SeasonsConfig.CellAssignment.RANKED) {
      return nearestHub(free.stream().filter(ref -> ranks(ref.gallery())).toList()).orElse(first);
    }
    return free.get(random.nextInt(free.size()));
  }

  /**
   * Of some cells, the one nearest the Hall: straight-line distance from the hub's centre, or the
   * Hall spawn without a hub, to the middle of the cell (its figure without bounds). Ties go to the
   * gallery and cell tagged first.
   */
  Optional<CellRef> nearestHub(List<CellRef> cells) {
    Optional<double[]> origin = hubCentre();
    if (cells.isEmpty() || origin.isEmpty()) {
      return cells.stream().findFirst();
    }
    double[] o = origin.get();
    CellRef best = null;
    double bestDistance = Double.MAX_VALUE;
    for (CellRef ref : cells) {
      Optional<double[]> at = middle(ref.cell());
      double distance =
          at.map(m -> Math.hypot(m[0] - o[0], m[1] - o[1])).orElse(Double.MAX_VALUE / 2);
      if (distance < bestDistance) {
        best = ref;
        bestDistance = distance;
      }
    }
    return Optional.ofNullable(best);
  }

  /**
   * Cells nearest the Hall first (M14), by the distance {@link #nearestHub} uses; ties keep the
   * order given.
   */
  public List<CellRef> nearestFirst(List<CellRef> cells) {
    Optional<double[]> origin = hubCentre();
    if (origin.isEmpty()) {
      return List.copyOf(cells);
    }
    double[] o = origin.get();
    return cells.stream()
        .sorted(
            java.util.Comparator.comparingDouble(ref ->
                middle(ref.cell())
                    .map(m -> Math.hypot(m[0] - o[0], m[1] - o[1]))
                    .orElse(Double.MAX_VALUE / 2)))
        .toList();
  }

  /**
   * Everyone who played a season, best first by a measure such as {@code play-time} (M14): the
   * ranking {@code ranked} dealing uses, worked out off the server thread.
   */
  public CompletableFuture<List<PlayerId>> rankedBy(int season, String by) {
    return ranking.apply(season, by);
  }

  /** The hub's centre, or the Hall spawn without a hub, as x and z. */
  public Optional<double[]> hubCentre() {
    HallLayout hall = layout();
    if (hall.hub().isPresent()) {
      Bounds b = hall.hub().get();
      return Optional.of(
          new double[] {(b.minX() + b.maxX() + 1) / 2.0, (b.minZ() + b.maxZ() + 1) / 2.0});
    }
    return hall.spawn().map(p -> new double[] {p.x(), p.z()});
  }

  private static Optional<double[]> middle(Cell cell) {
    if (cell.bounds().isPresent()) {
      Bounds b = cell.bounds().get();
      return Optional.of(
          new double[] {(b.minX() + b.maxX() + 1) / 2.0, (b.minZ() + b.maxZ() + 1) / 2.0});
    }
    return cell.anchor(AnchorType.FIGURE).map(a -> new double[] {a.at().x(), a.at().z()});
  }

  /**
   * Players by rank for a season's {@code ranked} galleries, best first, from {@code cells.rankBy}:
   * worked out off the server thread, as leaderboards are.
   */
  private java.util.function.BiFunction<Integer, String, CompletableFuture<List<PlayerId>>>
      ranking = (season, by) -> CompletableFuture.completedFuture(List.of());

  /** The season whose players are being ranked for their cells, or -1. */
  private int rankingFor = -1;

  public void bindRanking(
      java.util.function.BiFunction<Integer, String, CompletableFuture<List<PlayerId>>> next) {
    this.ranking = next;
  }

  /** Sets or clears a cell's owner for a season, and saves the gallery. */
  public CellRef assign(CellRef ref, int season, Optional<PlayerId> owner) {
    Gallery current = gallery(ref.gallery().id()).orElse(ref.gallery());
    Cell was = current.cell(ref.cell().id()).orElse(ref.cell());
    Cell cell = was.withOwner(season, owner);
    if (season == current.season() && !was.owner(season).equals(owner)) {
      // What an admin wrote for the owner before goes with them.
      cell = cell.withPlaceholder(false).withCard(List.of());
    }
    Gallery next = current.withCell(cell);
    var _ = save(next);
    return new CellRef(next, cell);
  }

  private void tell(PlayerId player, int season, CellRef ref) {
    if (platform.players().find(player).isPresent()) {
      platform
          .players()
          .sendMessage(
              player,
              messages()
                  .get(
                      "hof.assigned",
                      "season",
                      Integer.toString(season),
                      "cell",
                      ref.cell().id(),
                      "gallery",
                      ref.gallery().id()));
    }
  }

  // The decorating window

  /** Whether the season is being played, so its window can be open. */
  private static boolean playing(SeasonState state) {
    return state.phase() instanceof Phase.Active || state.phase() instanceof Phase.Countdown;
  }

  /** {@code /season decorate open}, or the window opening by itself. */
  public OpenResult open() {
    Optional<SeasonState> current = state.get();
    if (current.isEmpty() || !playing(current.get())) {
      return new OpenResult.Refused("decorate.refused");
    }
    if (current.get().decorating().open()) {
      return new OpenResult.Refused("decorate.already-open");
    }
    holdDeals(current.get().season(), false);
    Instant now = clock.instant();
    walls.forget();
    decorating.accept(d -> d.opened(now));
    int season = current.get().season();
    announcer.broadcast("decorate.broadcast", "season", Integer.toString(season));
    announcer.discord("decorate.discord", "season", Integer.toString(season));
    boolean ranked = seasonGalleries(season).stream().anyMatch(this::ranks);
    if (ranked || needsPreparing.test(season)) {
      // Cells wait for the layout and the ranking, which run off the server thread.
      String by = config.get().config().cells().rankBy();
      java.util.function.BooleanSupplier stillOpen =
          () -> state.get().map(s -> s.season() == season && s.decorating().open()).orElse(false);
      var _ =
          deal(season, stillOpen)
              .whenCompleteAsync(
                  (dealt, failure) -> {
                    if (failure != null) {
                      LOG.warn("Couldn't deal Season {}'s cells", season, failure);
                    }
                    if (stillOpen.getAsBoolean()) {
                      afterAssigning(season);
                      windowChange.accept("opened");
                    }
                  },
                  platform.scheduler()::runGlobal);
      rememberWalls(season);
      return ranked ? new OpenResult.Ranking(by) : new OpenResult.Dealing();
    }
    var _ = assignDealt(season, List.of());
    int owners =
        (int)
            seasonGalleries(season).stream()
                .flatMap(g -> g.cells().stream())
                .filter(c -> c.owner(season).isPresent())
                .count();
    rememberWalls(season);
    afterAssigning(season);
    windowChange.accept("opened");
    return new OpenResult.Opened(owners);
  }

  /** Each cell's walls as they are now, before its owner builds against them (questions 342). */
  private void rememberWalls(int season) {
    for (Gallery gallery : seasonGalleries(season)) {
      for (Cell cell : gallery.cells()) {
        var _ = walls.remember(new CellRef(gallery, cell));
      }
    }
  }

  /**
   * Once cells are handed out: players who can still claim one are told how, and admins hear of
   * anyone who earned a cell and has none, so the gallery can be made bigger.
   */
  private void afterAssigning(int season) {
    List<PlayerRecord> without = withoutCell(season);
    if (!without.isEmpty()
        && seasonGalleries(season).stream().anyMatch(this::handsOut)
        && freeCells(season).isEmpty()) {
      announcer.admins(
          HallCommands.PERMISSION_ADMIN,
          "decorate.short",
          "season",
          Integer.toString(season),
          "count",
          Integer.toString(without.size()));
    }
    if (seasonGalleries(season).stream().anyMatch(this::claims)) {
      for (PlayerRecord record : withoutCell(season)) {
        if (platform.players().find(record.id()).isPresent()) {
          platform
              .players()
              .sendMessage(
                  record.id(),
                  messages().get("hof.claim.open", "season", Integer.toString(season)));
        }
      }
    }
  }

  /** What opening the window came to. */
  public sealed interface OpenResult {
    /**
     * The window opened.
     *
     * @param owners how many players own a cell in the season's galleries now
     */
    record Opened(int owners) implements OpenResult {}

    record Refused(String messageKey) implements OpenResult {}

    /** The window opened, and cells go out once players are ranked by {@code by}. */
    record Ranking(String by) implements OpenResult {}

    /** The window opened, and cells go out once they are laid out (1.8.2). */
    record Dealing() implements OpenResult {}
  }

  /**
   * Homecoming has come: the window opens with it, with {@code decorating.opens: homecoming}, if
   * the season is being played and it isn't open yet.
   */
  public void homecomingCame() {
    if (config.get().config().decorating().opens() != SeasonsConfig.DecoratingOpens.HOMECOMING) {
      return;
    }
    Optional<SeasonState> current = state.get();
    if (current.isPresent() && playing(current.get()) && !current.get().decorating().open()) {
      LOG.info("The decorating window for Season {} opens with Homecoming", current.get().season());
      var _ = open();
    }
  }

  /**
   * How many players who earned a cell this season have none, beyond the free cells there are to
   * give them, for status and the end's dry run: 0 when there are cells enough.
   */
  public int cellsShort(int season) {
    if (seasonGalleries(season).stream().noneMatch(this::handsOut)) {
      return 0;
    }
    int free = dealable(season, layoutOn()).size();
    return Math.max(0, withoutCell(season).size() - free);
  }

  /** Whether cells are laid out before they are dealt: {@code cells.defaultLayout} isn't none. */
  public boolean layoutOn() {
    return !config.get().config().cells().defaultLayout().equalsIgnoreCase("none");
  }

  /** The season whose cells were laid out for its end, so it happens once. */
  private int preparedForEnd = -1;

  /**
   * Lays out a season's cells for its end (1.8.2), once: during the end countdown, so a player
   * archived without a cell yet is dealt a laid-out one.
   */
  public void prepareForEnd(int season) {
    if (preparedForEnd == season || !needsPreparing.test(season)) {
      return;
    }
    preparedForEnd = season;
    LOG.info("Laying out Season {}'s cells before its end", season);
    var _ =
        prepare
            .apply(season)
            .exceptionally(failure -> {
              LOG.warn("Couldn't lay out Season {}'s cells", season, failure);
              return null;
            });
  }

  /** What starting final decorating came to (1.8.4). */
  public sealed interface FinalResult {
    record Refused(String messageKey) implements FinalResult {}

    /** Started: the window opened with it, or the cells are being dealt. */
    record Started(boolean opened) implements FinalResult {}
  }

  /**
   * Final decorating (1.8.4), by itself {@code decorating.finalBefore} before the planned end or by
   * {@code /season decorate final}: once a season, it deals a cell to everyone still without one,
   * late players too, opening the window if it is shut. Announced, and owners are reminded that
   * what is left in their cell's containers at the end stays there on display.
   */
  public FinalResult startFinal() {
    Optional<SeasonState> found = state.get();
    if (found.isEmpty() || !(found.get().phase() instanceof Phase.Active)) {
      return new FinalResult.Refused("decorate.final-refused");
    }
    SeasonState current = found.get();
    if (current.decorating().finalStarted()) {
      return new FinalResult.Refused("decorate.final-already");
    }
    int season = current.season();
    Instant now = clock.instant();
    decorating.accept(d -> d.finalStarted(now));
    String number = Integer.toString(season);
    Optional<String> left =
        current
            .plannedEnd()
            .map(end -> Duration.between(now, end.toInstant()))
            .filter(Duration::isPositive)
            .map(d -> HumanTime.roughly(messages(), d));
    if (left.isPresent()) {
      announcer.broadcast("decorate.final-broadcast", "season", number, "when", left.get());
      announcer.discord("decorate.final-discord", "season", number, "when", left.get());
    } else {
      announcer.broadcast("decorate.final-broadcast-open", "season", number);
      announcer.discord("decorate.final-discord-open", "season", number);
    }
    for (PlayerRef online : platform.players().online()) {
      if (cellOf(online.id(), season).isPresent()) {
        platform.players().sendMessage(online.id(), messages().get("decorate.final-owner"));
      }
    }
    if (!current.decorating().open()) {
      var _ = open();
      return new FinalResult.Started(true);
    }
    java.util.function.BooleanSupplier stillOpen =
        () -> state.get().map(st -> st.season() == season && st.decorating().open()).orElse(false);
    var _ =
        deal(season, stillOpen)
            .whenCompleteAsync(
                (dealt, failure) -> {
                  if (failure != null) {
                    LOG.warn(
                        "Couldn't deal Season {}'s cells for final decorating", season, failure);
                  }
                  if (stillOpen.getAsBoolean()) {
                    afterAssigning(season);
                  }
                },
                platform.scheduler()::runGlobal);
    return new FinalResult.Started(false);
  }

  /**
   * When final decorating starts by itself (1.8.4): {@code decorating.finalBefore} before the
   * planned end, with {@code decorating.finalStarts: before-end}; empty with no end planned or once
   * it has started.
   */
  public Optional<Instant> finalAt(SeasonState current) {
    SeasonsConfig.Decorating settings = config.get().config().decorating();
    if (settings.finalStarts() != SeasonsConfig.FinalStarts.BEFORE_END
        || current.decorating().finalStarted()
        || current.plannedEnd().isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(current.plannedEnd().get().toInstant().minus(settings.finalBefore()));
  }

  /** {@code /season decorate close}: the window closes and every cell locks, now. */
  public boolean close() {
    Optional<SeasonState> current = state.get();
    if (current.isEmpty()) {
      return false;
    }
    Decorating window = current.get().decorating();
    Instant now = clock.instant();
    boolean anyOpen =
        window.open() || window.lockAt().values().stream().anyMatch(at -> at.isAfter(now));
    if (!anyOpen) {
      return false;
    }
    decorating.accept(Decorating::closed);
    lockOwnersStandingInCells();
    windowChange.accept("closed");
    return true;
  }

  /** Told when the decorating window opens (once its cells are dealt) or closes (M14). */
  private Consumer<String> windowChange = why -> {};

  public void bindWindow(Consumer<String> next) {
    windowChange = next;
  }

  /** Runs as the season's cells lock, before anyone is archived. */
  private Runnable locking = () -> {};

  public void bindLocking(Runnable next) {
    this.locking = next;
  }

  /**
   * At the end of the countdown, before anyone is archived: the window closes and owners standing
   * in their cell switch to adventure mode first.
   */
  public CompletableFuture<Void> lockAll(int season) {
    locking.run();
    SeasonsConfig settings = config.get().config();
    List<Gallery> galleries = seasonGalleries(season);
    boolean any =
        galleries.isEmpty()
            ? settings.decorating().lockAtEnd()
            : galleries.stream().anyMatch(g -> g.lockAtEnd(settings));
    if (!any) {
      return CompletableFuture.completedFuture(null);
    }
    // A gallery that doesn't lock at the end keeps the window open for its own cells.
    if (galleries.stream().allMatch(g -> g.lockAtEnd(settings))) {
      decorating.accept(Decorating::lockedAtEnd);
    }
    lockOwnersStandingInCells();
    if (!seasonGalleries(season).isEmpty()) {
      announcer.broadcast("hof.locked", "season", Integer.toString(season));
    }
    return CompletableFuture.completedFuture(null);
  }

  /**
   * An owner archived at the end, or during the Intermission, gets decorating.afterArchive to
   * arrange their cell around their figure. Once only.
   */
  public void archived(PlayerId player, int season) {
    Optional<SeasonState> current = state.get();
    SeasonsConfig settings = config.get().config();
    Optional<CellRef> cell = cellOf(player, season);
    if (current.isEmpty()
        || current.get().season() != season
        || playing(current.get())
        || cell.isEmpty()
        || !cell.get().gallery().lockAtEnd(settings)
        || !cell.get().gallery().afterArchive(settings).isPositive()
        || current.get().decorating().lockAt().containsKey(player)) {
      return;
    }
    Duration afterArchive = cell.get().gallery().afterArchive(settings);
    Instant until = clock.instant().plus(afterArchive);
    decorating.accept(d -> d.withLockAt(player, until));
    platform
        .players()
        .sendMessage(
            player,
            messages()
                .get(
                    "decorate.after-archive",
                    "when",
                    HumanTime.duration(messages(), afterArchive)));
  }

  /**
   * Whether a player may take things out of a cell now: open its containers for real, pick up and
   * keep what they break. Only while decorating before the season ends; in the time after their
   * archive an owner arranges their cell but takes nothing into the next season.
   */
  public boolean canTakeOut(PlayerId player, CellRef ref) {
    return canDecorate(player, ref) && state.get().map(HallService::playing).orElse(false);
  }

  /** Whether a player may build in a cell now. */
  public boolean canDecorate(PlayerId player, CellRef ref) {
    Optional<SeasonState> found = state.get();
    if (found.isEmpty()) {
      return false;
    }
    SeasonState current = found.get();
    int season = ref.gallery().season();
    if (ref.gallery().kind() != Gallery.Kind.SEASON
        || season != current.season()
        || !ref.cell().owner(season).equals(Optional.of(player))) {
      return false;
    }
    Decorating window = current.decorating();
    if (playing(current)) {
      return window.open();
    }
    if (current.phase() instanceof Phase.Intermission
        || current.phase() instanceof Phase.Archiving) {
      return window.afterArchive(player, clock.instant())
          || (!ref.gallery().lockAtEnd(config.get().config()) && window.open());
    }
    return false;
  }

  /** Once a second: opens the window when it is due, and locks cells whose time ran out. */
  void tick() {
    Instant now = clock.instant();
    Instant since = lastTick;
    lastTick = now;
    Optional<SeasonState> found = state.get();
    if (found.isEmpty()) {
      return;
    }
    SeasonState current = found.get();
    Decorating window = current.decorating();
    if (current.phase() instanceof Phase.Countdown) {
      prepareForEnd(current.season());
    }
    if (playing(current)
        && !window.open()
        && window.openedAt().isEmpty()
        && config.get().config().decorating().opens() == SeasonsConfig.DecoratingOpens.BEFORE_END
        && current.plannedEnd().isPresent()) {
      Instant opens =
          current
              .plannedEnd()
              .get()
              .toInstant()
              .minus(config.get().config().decorating().opensBefore());
      if (!now.isBefore(opens)) {
        LOG.info("The decorating window for Season {} opens", current.season());
        open();
      }
    }
    if (current.phase() instanceof Phase.Active) {
      Optional<Instant> finalDue = finalAt(current);
      if (finalDue.isPresent() && !now.isBefore(finalDue.get())) {
        LOG.info("Final decorating for Season {} starts", current.season());
        var _ = startFinal();
      }
    }
    for (Map.Entry<PlayerId, Instant> lock : window.lockAt().entrySet()) {
      Instant at = lock.getValue();
      if (at.isAfter(since) && !at.isAfter(now)) {
        PlayerId player = lock.getKey();
        if (platform.players().find(player).isPresent()) {
          platform.players().sendMessage(player, messages().get("decorate.locked"));
          lockIfInCell(player);
        }
      }
    }
  }

  private void lockOwnersStandingInCells() {
    for (PlayerRef online : platform.players().online()) {
      lockIfInCell(online.id());
    }
  }

  /** Switches a player standing in a cell they can no longer decorate to adventure. */
  private void lockIfInCell(PlayerId player) {
    Optional<CellRef> in = cellAt(platform.players().position(player));
    if (in.isPresent()
        && !canDecorate(player, in.get())
        && platform.players().gameMode(player) == GameMode.SURVIVAL
        && !platform.permissions().has(player, BYPASS)) {
      platform.players().setGameMode(player, GameMode.ADVENTURE);
      markSwitched(player, true);
    }
  }

  // Swaps

  /** What {@code /hof swap} came to, as a message key for the player who ran it. */
  public sealed interface SwapResult {
    record Refused(String messageKey) implements SwapResult {}

    record Asked() implements SwapResult {}

    /**
     * Both asked, so the cells changed hands.
     *
     * @param cell the asker's cell now
     */
    record Swapped(CellRef cell, CellRef theirs) implements SwapResult {}
  }

  /** {@code /hof swap}: both players must ask within {@link #SWAP_WINDOW}. */
  public SwapResult swap(PlayerId asker, PlayerId other) {
    Optional<SeasonState> found = state.get();
    if (found.isEmpty() || !playing(found.get()) || !found.get().decorating().open()) {
      return new SwapResult.Refused("hof.swap.closed");
    }
    if (asker.equals(other)) {
      return new SwapResult.Refused("hof.swap.self");
    }
    int season = found.get().season();
    Optional<CellRef> mine = cellOf(asker, season);
    Optional<CellRef> theirs = cellOf(other, season);
    if (mine.isEmpty()) {
      return new SwapResult.Refused("hof.swap.no-cell");
    }
    if (theirs.isEmpty()) {
      return new SwapResult.Refused("hof.swap.other-no-cell");
    }
    Instant now = clock.instant();
    SwapRequest waiting = swaps.get(other);
    if (waiting != null
        && waiting.with().equals(asker)
        && now.isBefore(waiting.at().plus(SWAP_WINDOW))) {
      swaps.remove(other);
      swaps.remove(asker);
      // assign() reads each gallery afresh, so both cells may share one.
      CellRef theirsNow = assign(mine.get(), season, Optional.of(other));
      CellRef mineNow = assign(theirs.get(), season, Optional.of(asker));
      return new SwapResult.Swapped(mineNow, theirsNow);
    }
    swaps.put(asker, new SwapRequest(other, now));
    return new SwapResult.Asked();
  }

  // Game modes and building

  /**
   * Twice a second: inside the Hall, owners decorating their own cell are in survival and everyone
   * else in adventure; leaving the Hall puts back survival for players Seasons switched from it,
   * and only for them. Creative and spectator players, and holders of the bypass permission, are
   * left alone.
   */
  void sweep() {
    Optional<SeasonState> current = state.get();
    for (PlayerRef online : platform.players().online()) {
      PlayerId player = online.id();
      if (current.isPresent()) {
        handOutLate(player, current.get());
        handOutAtFirstJoin(player, current.get());
      }
      GameMode mode = platform.players().gameMode(player);
      if (mode == GameMode.CREATIVE
          || mode == GameMode.SPECTATOR
          || platform.permissions().has(player, BYPASS)) {
        continue;
      }
      Position at = platform.players().position(player);
      if (!inHall(at)) {
        if (switched(player)) {
          forgetSwitched(player);
          if (mode == GameMode.ADVENTURE) {
            platform.players().setGameMode(player, GameMode.SURVIVAL);
          }
        }
        continue;
      }
      boolean decorating = cellAt(at).map(ref -> canDecorate(player, ref)).orElse(false);
      if (decorating) {
        // Only an owner Seasons put in adventure goes back to survival: anyone in adventure for
        // another reason stays in it.
        if (mode == GameMode.ADVENTURE && switched(player)) {
          platform.players().setGameMode(player, GameMode.SURVIVAL);
        }
      } else if (mode == GameMode.SURVIVAL) {
        platform.players().setGameMode(player, GameMode.ADVENTURE);
        markSwitched(player, true);
      }
    }
    switchedWithoutRecord.removeIf(player -> platform.players().find(player).isEmpty());
  }

  /**
   * Whether Seasons switched a player from survival to adventure in the Hall: by their record, or,
   * for a player switched before their record was made (a first join in the hub), in memory.
   */
  public boolean switched(PlayerId player) {
    return players.find(player).map(PlayerRecord::hallAdventure).orElse(false)
        || switchedWithoutRecord.contains(player);
  }

  /** Forgets that Seasons switched a player, once they have their game mode back. */
  public void forgetSwitched(PlayerId player) {
    markSwitched(player, false);
    switchedWithoutRecord.remove(player);
  }

  /** Remembers, in the player record so it survives a restart, whether Seasons switched them. */
  private void markSwitched(PlayerId player, boolean switched) {
    Optional<PlayerRecord> record = players.find(player);
    if (record.isPresent()) {
      if (record.get().hallAdventure() != switched) {
        players.put(record.get().withHallAdventure(switched));
      }
    } else if (switched) {
      switchedWithoutRecord.add(player);
    } else {
      switchedWithoutRecord.remove(player);
    }
  }

  /**
   * A player who first plays while the window is open gets a cell straight away. Where cells are
   * ranked, only one who first played after it opened: anyone left waiting before (no cell was free
   * then) is dealt by rank with the next deal, not in the order they come by (1.8.2).
   */
  private void handOutLate(PlayerId player, SeasonState current) {
    int season = current.season();
    if (playing(current)
        && current.decorating().open()
        && rankingFor != season
        && heldFor != season
        && seasonGalleries(season).stream().anyMatch(this::handsOut)
        && cellOf(player, season).isEmpty()
        && players
            .find(player)
            .map(r -> earnsCell(r, season) && late(r, current) && !waitsForFinal(r, current))
            .orElse(false)) {
      ensureCell(player, season);
    }
  }

  /**
   * With {@code cells.dealAt: first-join} (M14), a player who has played the season and has no cell
   * is dealt one in a gallery that deals at first join, whether or not the window is open: at
   * random, in order, or (ranked) the free cell nearest the Hall, as they come.
   */
  private void handOutAtFirstJoin(PlayerId player, SeasonState current) {
    int season = current.season();
    if (!playing(current)
        || rankingFor == season
        || heldFor == season
        || cellOf(player, season).isPresent()) {
      return;
    }
    List<CellRef> free =
        freeCells(season).stream()
            .filter(ref -> handsOut(ref.gallery()))
            .filter(ref -> ref.gallery().showcase().isEmpty())
            .filter(ref ->
                ref.gallery().dealAt(config.get().config()) == SeasonsConfig.DealAt.FIRST_JOIN)
            .toList();
    if (free.isEmpty()
        || isAlt(player)
        || !players.find(player).map(r -> earnsCell(r, season)).orElse(false)) {
      return;
    }
    CellRef assigned = assign(pick(free), season, Optional.of(player));
    tell(player, season, assigned);
    dealt.dealt(player, assigned, 0);
    if (inProgressShown(assigned)) {
      redraw.accept(player, season);
    }
  }

  /**
   * Whether a player waits for final decorating for a cell (1.8.4): with {@code
   * decorating.lateCells: final}, one who first played this season after the window first opened,
   * while the season is played in its Active phase and final decorating hasn't started.
   */
  public boolean waitsForFinal(PlayerRecord record, SeasonState current) {
    int season = current.season();
    if (config.get().config().decorating().lateCells() != SeasonsConfig.LateCells.FINAL
        || !(current.phase() instanceof Phase.Active)
        || current.decorating().finalStarted()) {
      return false;
    }
    Optional<Instant> opened = current.decorating().firstOpenedAt();
    Optional<Instant> first =
        Optional.ofNullable(record.seasons().get(season)).map(PlayerRecord.SeasonPlay::firstSeen);
    return opened.isPresent() && first.isPresent() && first.get().isAfter(opened.get());
  }

  /**
   * Whether the season is in free play (1.8.4): with {@code decorating.lateCells: final}, the Open
   * stage until final decorating starts.
   */
  public boolean freePlay(SeasonState current) {
    return config.get().config().decorating().lateCells() == SeasonsConfig.LateCells.FINAL
        && current.phase() instanceof Phase.Active active
        && active.stage() == com.petepeterepeat.seasons.core.season.Stage.OPEN
        && !current.decorating().finalStarted();
  }

  /** The players who earned a cell and wait for final decorating for it (1.8.4), by name. */
  public List<PlayerRecord> waitingForFinal(int season) {
    Optional<SeasonState> current = state.get();
    if (current.isEmpty() || current.get().season() != season) {
      return List.of();
    }
    return withoutCell(season).stream().filter(r -> waitsForFinal(r, current.get())).toList();
  }

  /** Whether a player counts as late for a ranked deal: they first played after it opened. */
  private boolean late(PlayerRecord record, SeasonState current) {
    int season = current.season();
    if (seasonGalleries(season).stream().noneMatch(this::ranks)) {
      return true;
    }
    Optional<Instant> opened = current.decorating().openedAt();
    Optional<Instant> first =
        Optional.ofNullable(record.seasons().get(season)).map(PlayerRecord.SeasonPlay::firstSeen);
    return opened.isEmpty() || first.isEmpty() || first.get().isAfter(opened.get());
  }

  /**
   * The Hall's say on an intent, if it has one: archive anchors and figures open the archive view,
   * plaques the season card. Everything else in the Hall is {@link HallRules}'.
   */
  public Optional<Decision> decide(Intent intent) {
    return switch (intent) {
      case Intent.UseBlock use -> useBlock(use);
      case Intent.UseDisplay display -> useDisplay(display);
      default -> Optional.empty();
    };
  }

  private Optional<Decision> useBlock(Intent.UseBlock use) {
    for (Gallery gallery : galleries()) {
      if (gallery.launch().filter(at -> sameBlock(at, use.block())).isPresent()) {
        if (use.mainHand()) {
          pressLaunch(use.player(), use.block());
        }
        // Whatever it is, Seasons decides what it does: no redstone signal.
        return Optional.of(new Decision.Deny(Optional.empty()));
      }
    }
    for (Gallery gallery : galleries()) {
      if (!gallery.contains(use.block()) && gallery.bounds().isPresent()) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        for (Anchor anchor : cell.anchors(AnchorType.PLAQUE)) {
          if (anchor.isAt(use.block())) {
            if (use.mainHand()) {
              openCard(use.player(), new CellRef(gallery, cell));
            }
            return Optional.of(new Decision.Deny(Optional.empty()));
          }
        }
        for (Anchor anchor : cell.anchors(AnchorType.ARCHIVE)) {
          if (anchor.isAt(use.block())) {
            if (use.mainHand()
                && !(use.sneaking() && curate(use.player(), new CellRef(gallery, cell)))) {
              openArchive(use.player(), new CellRef(gallery, cell), anchor.page().orElse(0));
            }
            return Optional.of(new Decision.Deny(Optional.empty()));
          }
        }
      }
    }
    return Optional.empty();
  }

  private static boolean sameBlock(Position a, Position b) {
    return a.dimension().equals(b.dimension())
        && a.blockX() == b.blockX()
        && a.blockY() == b.blockY()
        && a.blockZ() == b.blockZ();
  }

  /**
   * The launch button (questions 172): only for {@code seasons.admin.season}; during the
   * Intermission the first press asks, and a second within {@link #LAUNCH_CONFIRM} launches.
   * Otherwise it runs {@code /season launch}, which says why it can't.
   */
  private void pressLaunch(PlayerId player, Position at) {
    if (!platform.permissions().has(player, SeasonService.ADMIN_PERMISSION)) {
      audit.record(
          platform.players().knownName(player).orElse(player.toString()),
          HallAudit.BLOCKED,
          "hall",
          "denied",
          "launch at " + at.blockX() + ", " + at.blockY() + ", " + at.blockZ());
      platform.players().sendMessage(player, messages().get("hof.launch.admins-only"));
      return;
    }
    Optional<SeasonState> current = state.get();
    if (current.isEmpty() || !(current.get().phase() instanceof Phase.Intermission)) {
      launch.accept(player);
      return;
    }
    Instant now = clock.instant();
    Instant first = launchPresses.remove(player);
    if (first != null && now.isBefore(first.plus(LAUNCH_CONFIRM))) {
      launch.accept(player);
      return;
    }
    launchPresses.put(player, now);
    platform
        .players()
        .sendMessage(
            player,
            messages()
                .get("hof.launch.again", "season", Integer.toString(current.get().season() + 1)));
  }

  private Optional<Decision> useDisplay(Intent.UseDisplay use) {
    Optional<DisplayTag> tag = DisplayTag.parse(use.tag());
    if (tag.isPresent() && tag.get().kind().equals(DisplayTag.PLACEHOLDER)) {
      Optional<Gallery> gallery = gallery(tag.get().gallery());
      Optional<CellRef> clicked =
          gallery.flatMap(g -> g.cell(tag.get().cell()).map(c -> new CellRef(g, c)));
      if (clicked.isPresent() && liveView.test(use.player(), clicked.get())) {
        return Optional.of(new Decision.Deny(Optional.empty()));
      }
      gallery
          .flatMap(g -> g.cell(tag.get().cell()))
          .flatMap(c -> c.owner(gallery.orElseThrow().season()))
          .ifPresent(owner ->
              platform
                  .players()
                  .sendMessage(
                      use.player(),
                      messages().get("hof.placeholder.clicked", "name", nameOf(owner))));
    }
    if (tag.isPresent() && tag.get().kind().equals(DisplayTag.FIGURE)) {
      Optional<Gallery> gallery = gallery(tag.get().gallery());
      Optional<Cell> cell = gallery.flatMap(g -> g.cell(tag.get().cell()));
      if (cell.isPresent()) {
        CellRef ref = new CellRef(gallery.get(), cell.get());
        if (!(use.sneaking() && curate(use.player(), ref))) {
          openArchive(use.player(), ref, 0);
        }
      }
    }
    return Optional.of(new Decision.Deny(Optional.empty()));
  }

  /**
   * Hands a cell to the curator view instead of the archive view, for a curator who sneak-clicks
   * its archive anchor or figure.
   */
  public interface CuratorView {
    /** Whether a player may open the curator view. */
    boolean mayView(PlayerId player);

    /** Opens the curator view of one archive. */
    void openFor(PlayerId viewer, PlayerId owner, int season);
  }

  private @Nullable CuratorView curator;

  /** The curator view, once curation is ready; before any intent arrives. */
  public void bindCuration(CuratorView view) {
    this.curator = view;
  }

  /** Opens the curator view if the player may, and says whether it did. */
  private boolean curate(PlayerId player, CellRef ref) {
    CuratorView view = curator;
    if (view == null || !view.mayView(player)) {
      return false;
    }
    int season = ref.gallery().season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isEmpty()) {
      platform.players().sendMessage(player, messages().get("hof.nothing-archived"));
      return true;
    }
    view.openFor(player, owner.get(), season);
    return true;
  }

  /** Opens the archive view of a cell's owner for its gallery's season, at a page. */
  public void openArchive(PlayerId viewer, CellRef ref, int page) {
    if (liveView.test(viewer, ref)) {
      return;
    }
    int season = ref.gallery().season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isEmpty()) {
      platform.players().sendMessage(viewer, messages().get("hof.nothing-archived"));
      return;
    }
    List<PlayerId> others = roster == null ? List.of() : roster.alts(owner.get());
    var _ =
        writer
            .submit(() -> {
              List<ArchiveRecord> all = new ArrayList<>();
              archives.read(owner.get(), season).ifPresent(all::add);
              for (PlayerId alt : others) {
                try {
                  archives.read(alt, season).ifPresent(all::add);
                } catch (java.io.IOException e) {
                  // The owner's own still opens.
                  LOG.error("Can't read an alt's archive for the archive view", e);
                }
              }
              return all;
            })
            .whenComplete((found, failure) -> {
              if (failure != null) {
                LOG.error("Can't read an archive for the archive view", failure);
              }
              List<ArchiveRecord> read = failure == null ? found : List.of();
              platform.scheduler().runGlobal(() -> show(viewer, read, page));
            });
  }

  /**
   * Whether a player sees the ender chest sealed with an archive, as it was when it was archived
   * ({@code cells.showVault}, questions 410).
   */
  private boolean seesVault(PlayerId viewer, PlayerId owner) {
    return switch (config.get().config().cells().showVault()) {
      case EVERYONE -> true;
      case OWNER ->
          viewer.equals(owner)
              || (roster != null && roster.samePerson(viewer, owner))
              || (curator != null && curator.mayView(viewer));
      case NEVER -> false;
    };
  }

  /** Opens the season card of a cell's owner for its gallery's season, as a book. */
  public void openCard(PlayerId viewer, CellRef ref) {
    int season = ref.gallery().season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isEmpty()) {
      platform.players().sendMessage(viewer, messages().get("hof.nothing-archived"));
      return;
    }
    var _ =
        card(owner.get(), season)
            .whenComplete((card, failure) -> {
              if (failure != null) {
                LOG.error("Can't read an archive for the season card", failure);
              }
              Optional<SeasonCard> found =
                  (failure == null ? card : Optional.<SeasonCard>empty())
                      .or(() ->
                          placeholderShown(ref)
                              ? Optional.of(
                                  SeasonCard.placeholder(
                                      nameOf(owner.get()), season, ref.cell().card(), messages()))
                              : Optional.empty());
              platform
                  .scheduler()
                  .runGlobal(() -> {
                    if (platform.players().find(viewer).isEmpty()) {
                      return;
                    }
                    if (found.isEmpty()) {
                      platform
                          .players()
                          .sendMessage(viewer, messages().get("hof.nothing-archived"));
                      return;
                    }
                    platform
                        .players()
                        .openBook(
                            viewer,
                            found.get().title(),
                            messages().get("card.author"),
                            found.get().messages());
                  });
            });
  }

  /**
   * A player's season card, from their archive, their record and the season's firsts; empty if they
   * have no archive for that season.
   */
  public CompletableFuture<Optional<SeasonCard>> card(PlayerId player, int season) {
    return writer
        .submit(() -> archives.read(player, season))
        .thenApplyAsync(
            found ->
                found.map(archive ->
                    SeasonCard.of(
                        archive,
                        players.find(player),
                        state.get().map(s -> s.firsts(season)).orElse(List.of()).stream()
                            .filter(first -> first.player().equals(player))
                            .toList(),
                        state.get().flatMap(s -> s.awards(season)),
                        cellOf(player, season).map(ref -> ref.cell().card()).orElse(List.of()),
                        messages())),
            platform.scheduler()::runGlobal)
        .thenApply(
            card -> card.map(c -> recapLine.apply(player, season).map(c::withRecap).orElse(c)));
  }

  private java.util.function.BiFunction<
          PlayerId, Integer, Optional<com.petepeterepeat.seasons.core.message.Message>>
      recapLine = (player, season) -> Optional.empty();

  /** The line a season card gets from its owner's recap (M12). Server thread. */
  public void bindRecapLine(
      java.util.function.BiFunction<
              PlayerId, Integer, Optional<com.petepeterepeat.seasons.core.message.Message>>
          line) {
    this.recapLine = line;
  }

  private void show(PlayerId viewer, List<ArchiveRecord> found, int page) {
    if (platform.players().find(viewer).isEmpty()) {
      return;
    }
    if (found.isEmpty()) {
      platform.players().sendMessage(viewer, messages().get("hof.nothing-archived"));
      return;
    }
    var view = ArchivePages.view(found, archive -> seesVault(viewer, archive.player()), messages());
    platform.menus().openPaged(viewer, view, Math.min(page, view.pages().size() - 1));
  }

  private CellDirectory directory() {
    return new CellDirectory() {
      @Override
      public Optional<Position> cell(PlayerId player, int season) {
        Optional<CellRef> cell =
            ensureArchivedCell(player, season)
                .or(() -> unclaimed(player, season, true))
                .or(() -> mainOf(player).flatMap(main -> cellOf(main, season)));
        Optional<Position> arrival = cell.flatMap(HallService.this::arrival);
        if (arrival.isEmpty()) {
          return arrival;
        }
        archived(player, season);
        if (config.get().config().archive().arrival() == SeasonsConfig.Arrival.HUB) {
          // Everyone wakes at the Hall spawn instead of their cell (questions 257).
          Optional<Position> spawn = hallSpawn();
          if (spawn.isPresent()) {
            return spawn;
          }
        }
        // In a bounds gallery an owner whose cell is locked waits outside it.
        CellRef ref = cell.get();
        return mayBeIn(player, ref) ? arrival : galleryEntry(ref.gallery()).or(() -> arrival);
      }
    };
  }

  private Messages messages() {
    return config.get().messages();
  }
}
