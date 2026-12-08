// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.announce.AdminAlerts;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.log.DebugArea;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Displays;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Reconciliation: each cell's displays compared with its record and put right. A missing display is
 * drawn, one nobody expects is removed, and a figure whose gear was changed is drawn again; each
 * repair is audited. Cells are queued when their chunk's entities load and every {@link #EVERY}
 * while loaded, and worked through on the server thread within about {@link #BUDGET_NANOS} a tick.
 * Only {@code /hof reconcile} loads chunks. Records are read on the writer thread.
 */
public final class Reconciler {
  /** How often every loaded cell is checked. */
  public static final Duration EVERY = Duration.ofMinutes(5);

  /** Repairs in the pass under way, by gallery id, for the log's summary line. */
  private final java.util.Map<String, Integer> repairedSince = new java.util.TreeMap<>();

  /** The work a tick may take, in nanoseconds. */
  static final long BUDGET_NANOS = 1_000_000;

  private static final Logger LOG = SeasonsLog.get();
  private static final Duration TICK = Duration.ofMillis(50);

  /** How far a display may stand from where it was drawn and still count as that display. */
  private static final double NEAR = 0.25;

  /** Below and above any world's build height, for whole chunk columns. */
  private static final int MIN_Y = -2048;

  private static final int MAX_Y = 2047;

  private final Platform platform;
  private final HallService halls;
  private final HallRenderer renderer;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final AdminAlerts alerts;
  private final LongSupplier nanoTime;
  private final Executor serverThread;
  private final Museum museum;

  /** Cell keys queued, waiting for their record or to be compared. */
  private final Set<String> queued = new HashSet<>();

  private final ArrayDeque<String> waiting = new ArrayDeque<>();
  private final ArrayDeque<Read> ready = new ArrayDeque<>();
  private final List<ScheduledTask> tasks = new ArrayList<>();

  /**
   * What a cell should show, worked out from its record, or a museum plinth's from the museum.
   *
   * @param expected empty when the cell has no owner or the owner no record
   */
  private record Read(String key, List<HallRenderer.Planned> expected) {}

  /**
   * @param nanoTime a monotonic clock in nanoseconds, for the budget
   */
  public Reconciler(
      Platform platform,
      HallService halls,
      HallRenderer renderer,
      SerialWriter writer,
      AuditLog audit,
      Museum museum,
      LongSupplier nanoTime,
      AdminAlerts alerts) {
    this.alerts = alerts;
    this.platform = platform;
    this.museum = museum;
    this.halls = halls;
    this.renderer = renderer;
    this.writer = writer;
    this.audit = audit;
    this.nanoTime = nanoTime;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  /** Who each showcase cell shows now (M14). */
  private java.util.function.Function<HallService.CellRef, Optional<PlayerId>> showcase =
      ref -> Optional.empty();

  public void bindShowcase(
      java.util.function.Function<HallService.CellRef, Optional<PlayerId>> next) {
    showcase = next;
  }

  public void start() {
    tasks.add(platform.scheduler().runGlobalRepeating(TICK, this::work));
    tasks.add(platform.scheduler().runGlobalRepeating(EVERY, this::sweep));
  }

  public void stop() {
    tasks.forEach(ScheduledTask::cancel);
    tasks.clear();
    logRepairs();
  }

  /**
   * A chunk's entities loaded: queues every cell that touches it, and next tick removes any display
   * there that belongs to a cell somewhere else, such as a figure pushed out of the Hall.
   */
  public void chunkLoaded(String dimension, int chunkX, int chunkZ) {
    platform.scheduler().runGlobal(() -> strays(dimension, chunkX, chunkZ));
    for (Gallery gallery : halls.galleries()) {
      if (!gallery.dimension().equals(dimension)
          || gallery.bounds().isEmpty()
          || !touches(gallery.bounds().get(), chunkX, chunkZ)) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        if (cell.bounds().isPresent() && touches(cell.bounds().get(), chunkX, chunkZ)) {
          enqueue(new HallService.CellRef(gallery, cell).key());
        }
      }
    }
  }

  /**
   * One line in the server log for a pass's repairs, by gallery, rather than one a display
   * (questions 295); each repair is in the audit log.
   */
  private void logRepairs() {
    if (repairedSince.isEmpty()) {
      return;
    }
    List<String> parts = new ArrayList<>();
    repairedSince.forEach((gallery, count) ->
        parts.add((count == 1 ? "1 display" : count + " displays") + " in " + gallery));
    repairedSince.clear();
    LOG.info("Hall of Fame repaired {} (the audit log has each one)", String.join(", ", parts));
  }

  /** Queues every cell whose chunks are all loaded. */
  void sweep() {
    logRepairs();
    for (Gallery gallery : halls.galleries()) {
      for (Cell cell : gallery.cells()) {
        if (cell.bounds().isPresent() && loaded(cell.bounds().get())) {
          enqueue(new HallService.CellRef(gallery, cell).key());
        }
      }
    }
  }

  private void enqueue(String key) {
    if (queued.add(key)) {
      waiting.add(key);
    }
  }

  /** One tick's work: read records and compare cells until the budget is spent. */
  void work() {
    long start = nanoTime.getAsLong();
    while ((!ready.isEmpty() || !waiting.isEmpty())
        && nanoTime.getAsLong() - start < BUDGET_NANOS) {
      Read read = ready.poll();
      if (read != null) {
        queued.remove(read.key());
        Optional<HallService.CellRef> ref = find(read.key());
        if (ref.isPresent()
            && ref.get().cell().bounds().isPresent()
            && loaded(ref.get().cell().bounds().get())) {
          reconcile(ref.get(), read.expected());
        }
        continue;
      }
      String key = waiting.poll();
      if (key != null) {
        startReading(key);
      }
    }
    // A pass is over once nothing is queued or being read.
    if (queued.isEmpty()) {
      logRepairs();
    }
  }

  private void startReading(String key) {
    Optional<HallService.CellRef> ref = find(key);
    if (ref.isEmpty()) {
      queued.remove(key);
      return;
    }
    var _ =
        planned(ref.get())
            .whenCompleteAsync(
                (expected, failure) -> {
                  if (failure != null) {
                    // Without its record nothing in the cell can be judged, so nothing is touched.
                    LOG.warn("Can't read the record for cell {}; not reconciled", key, failure);
                    queued.remove(key);
                  } else {
                    ready.add(new Read(key, expected));
                  }
                },
                serverThread);
  }

  /**
   * {@code /hof reconcile}: loads every cell's chunks, then reconciles it. Completes with repairs.
   */
  public CompletableFuture<Integer> reconcile(Gallery gallery) {
    List<CompletableFuture<Integer>> cells = new ArrayList<>();
    for (Cell cell : gallery.cells()) {
      Optional<Bounds> bounds = cell.bounds();
      if (bounds.isEmpty()) {
        continue;
      }
      cells.add(reconcile(new HallService.CellRef(gallery, cell)));
    }
    return CompletableFuture.allOf(cells.toArray(CompletableFuture[]::new))
        .thenApply(done -> cells.stream().mapToInt(CompletableFuture::join).sum());
  }

  /**
   * Loads one cell's chunks, waits for a draw of it under way, then reconciles it. Completes with
   * its repairs.
   */
  public CompletableFuture<Integer> reconcile(HallService.CellRef ref) {
    Optional<Bounds> bounds = ref.cell().bounds();
    if (bounds.isEmpty()) {
      return CompletableFuture.completedFuture(0);
    }
    // A draw of the cell under way is let finish first, so the command judges a whole cell.
    return renderer
        .loaded(bounds.get())
        .thenComposeAsync(loaded -> renderer.settled(ref), serverThread)
        .thenCompose(settled -> planned(ref))
        .thenApplyAsync(expected -> reconcile(ref, expected), serverThread);
  }

  /**
   * Draws a loaded cell afresh, for a change of text that comparing can't see: what it shows goes
   * and what it should show is drawn in one step, so it never stands empty. No repair to tell of.
   */
  void redraw(HallService.CellRef ref) {
    Optional<Bounds> bounds = ref.cell().bounds();
    if (bounds.isEmpty() || !loaded(bounds.get())) {
      return;
    }
    var _ =
        planned(ref)
            .whenCompleteAsync(
                (expected, failure) -> {
                  if (failure != null) {
                    LOG.warn("Can't read what cell {} shows; not drawn again", ref.key(), failure);
                    return;
                  }
                  if (!loaded(bounds.get())) {
                    return;
                  }
                  platform
                      .displays()
                      .removeTagged(
                          bounds.get().min(),
                          bounds.get().max(),
                          ref.gallery().id() + "/" + ref.cell().id() + "/");
                  expected.forEach(renderer::spawn);
                },
                serverThread);
  }

  /** What a cell should show: from its record, or a museum plinth's from the museum. */
  private CompletableFuture<List<HallRenderer.Planned>> planned(HallService.CellRef ref) {
    if (ref.gallery().kind() == Gallery.Kind.MUSEUM) {
      return museum.plan(ref);
    }
    int season = ref.gallery().season();
    if (ref.gallery().showcase().isPresent()) {
      // A showcase cell shows whoever leads now (M14), drawn as if they owned it.
      Optional<PlayerId> leader = showcase.apply(ref);
      return CompletableFuture.completedFuture(
          leader
              .map(p ->
                  renderer.planPlaceholder(
                      new HallService.CellRef(
                          ref.gallery(), ref.cell().withOwner(season, Optional.of(p))),
                      Optional.empty()))
              .orElse(List.of()));
    }
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isEmpty()) {
      return CompletableFuture.completedFuture(List.of());
    }
    return writer
        .submit(() -> renderer.read(owner.get(), season))
        .thenApplyAsync(
            read ->
                read.archive()
                    .map(record -> renderer.plan(ref, record))
                    .orElseGet(() -> renderer.planPlaceholder(ref, read.skin())),
            serverThread);
  }

  /**
   * Compares a cell's displays with what it should show and repairs the difference. Its chunks are
   * loaded. A cell the renderer is drawing is queued to be looked at again once it is done.
   *
   * @return how many repairs it made
   */
  int reconcile(HallService.CellRef ref, List<HallRenderer.Planned> expected) {
    if (renderer.drawing(ref)) {
      // Half drawn, a display at a time, from a plan that may be out of date by now: looked at
      // again once the draw is done.
      enqueue(ref.key());
      return 0;
    }
    Bounds bounds = ref.cell().bounds().orElseThrow();
    Displays displays = platform.displays();
    // Every display in the cell, and every one of the cell's own anywhere in its chunks, so one
    // moved out of the cell is found and removed rather than left beside the one drawn again.
    List<Displays.Shown> shown = new ArrayList<>(displays.tagged(bounds.min(), bounds.max()));
    Set<UUID> seen = new HashSet<>();
    shown.forEach(display -> seen.add(display.id()));
    for (Displays.Shown display : displays.tagged(columnsMin(bounds), columnsMax(bounds))) {
      if (belongsTo(display, ref) && seen.add(display.id())) {
        shown.add(display);
      }
    }
    int repairs = 0;
    for (HallRenderer.Planned planned : expected) {
      Displays.Shown match = take(shown, planned);
      if (match == null) {
        renderer.spawn(planned);
        if (!DisplayTag.isPlaceholder(planned.tag())) {
          repaired(ref, "drew the missing " + kind(planned.tag()));
        }
        repairs++;
      } else if (planned instanceof HallRenderer.Planned.Shape shape
          && !displays.drawnAs(match.id(), shape.figure().kind(), shape.figure().pose())) {
        displays.remove(match.id());
        renderer.spawn(planned);
        repaired(ref, "drew the figure again as its gallery and cell now say");
        repairs++;
      } else if (planned instanceof HallRenderer.Planned.Shape shape
          && !displays.wears(match.id(), shape.figure().equipment())) {
        displays.remove(match.id());
        renderer.spawn(planned);
        repaired(ref, "fixed the figure's gear");
        repairs++;
      }
    }
    for (Displays.Shown stray : shown) {
      displays.remove(stray.id());
      if (!DisplayTag.isPlaceholder(stray.tag())) {
        // A placeholder comes and goes by itself; it is no repair to tell admins of.
        repaired(ref, "removed a stray display " + stray.tag());
      }
      repairs++;
    }
    return repairs;
  }

  /** Takes the display that stands for a planned one out of the list, if one does. */
  private static Displays.@Nullable Shown take(
      List<Displays.Shown> shown, HallRenderer.Planned planned) {
    for (int i = 0; i < shown.size(); i++) {
      Displays.Shown candidate = shown.get(i);
      if (candidate.tag().equals(planned.tag()) && near(candidate.at(), planned.at())) {
        return shown.remove(i);
      }
    }
    return null;
  }

  private void repaired(HallService.CellRef ref, String what) {
    SeasonsLog.debug(DebugArea.HALL, "Reconciled cell {}: {}", ref.key(), what);
    repairedSince.merge(ref.gallery().id(), 1, Integer::sum);
    audit.record(AuditLog.SEASONS, "reconcile", ref.key(), "repaired", what);
    alerts.alert("alerts.reconcile", "cell", ref.key(), "what", what);
  }

  private static String kind(String tag) {
    return DisplayTag.parse(tag).map(DisplayTag::kind).orElse("display");
  }

  private static boolean near(Position a, Position b) {
    return a.dimension().equals(b.dimension())
        && Math.abs(a.x() - b.x()) <= NEAR
        && Math.abs(a.y() - b.y()) <= NEAR
        && Math.abs(a.z() - b.z()) <= NEAR;
  }

  private Optional<HallService.CellRef> find(String key) {
    for (Gallery gallery : halls.galleries()) {
      for (Cell cell : gallery.cells()) {
        HallService.CellRef ref = new HallService.CellRef(gallery, cell);
        if (ref.key().equals(key)) {
          return Optional.of(ref);
        }
      }
    }
    return Optional.empty();
  }

  /** Removes the displays in a loaded chunk whose cell's chunks are elsewhere. */
  private void strays(String dimension, int chunkX, int chunkZ) {
    if (!platform.world().isLoaded(Position.of(dimension, chunkX * 16.0, 0, chunkZ * 16.0))) {
      return;
    }
    Position min = Position.of(dimension, chunkX * 16.0, MIN_Y, chunkZ * 16.0);
    Position max = Position.of(dimension, chunkX * 16.0 + 15, MAX_Y, chunkZ * 16.0 + 15);
    for (Displays.Shown display : platform.displays().tagged(min, max)) {
      Optional<HallService.CellRef> ref =
          DisplayTag.parse(display.tag()).flatMap(tag -> find(tag.gallery() + ":" + tag.cell()));
      // A display of a cell that isn't known (a gallery file left out) is kept until it is.
      if (ref.isEmpty()) {
        continue;
      }
      Optional<Bounds> bounds = ref.get().cell().bounds();
      boolean home =
          bounds.isPresent()
              && ref.get().gallery().dimension().equals(dimension)
              && touches(bounds.get(), chunkX, chunkZ);
      if (!home) {
        platform.displays().remove(display.id());
        repaired(ref.get(), "removed a stray display " + display.tag());
      }
    }
  }

  private static boolean belongsTo(Displays.Shown display, HallService.CellRef ref) {
    return DisplayTag.parse(display.tag())
        .filter(
            tag -> tag.gallery().equals(ref.gallery().id()) && tag.cell().equals(ref.cell().id()))
        .isPresent();
  }

  /** The lowest corner of the whole chunk columns a box touches. */
  private static Position columnsMin(Bounds bounds) {
    return Position.of(
        bounds.dimension(), (bounds.minX() >> 4) * 16.0, MIN_Y, (bounds.minZ() >> 4) * 16.0);
  }

  /** The highest corner of the whole chunk columns a box touches. */
  private static Position columnsMax(Bounds bounds) {
    return Position.of(
        bounds.dimension(),
        (bounds.maxX() >> 4) * 16.0 + 15,
        MAX_Y,
        (bounds.maxZ() >> 4) * 16.0 + 15);
  }

  /** Whether every chunk a box touches is loaded. */
  private boolean loaded(Bounds bounds) {
    for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
      for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
        if (!platform
            .world()
            .isLoaded(Position.of(bounds.dimension(), x * 16.0, bounds.minY(), z * 16.0))) {
          return false;
        }
      }
    }
    return true;
  }

  private static boolean touches(Bounds bounds, int chunkX, int chunkZ) {
    return bounds.minX() >> 4 <= chunkX
        && chunkX <= bounds.maxX() >> 4
        && bounds.minZ() >> 4 <= chunkZ
        && chunkZ <= bounds.maxZ() >> 4;
  }
}
