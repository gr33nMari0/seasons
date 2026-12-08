// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.scenario.CrashPoint;
import com.petepeterepeat.seasons.core.scenario.CrashPoints;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.Journal;
import com.petepeterepeat.seasons.core.store.JournalKind;
import com.petepeterepeat.seasons.core.store.OpenOperation;
import com.petepeterepeat.seasons.core.store.RecoveryHandler;
import com.petepeterepeat.seasons.core.store.RecoveryOutcome;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * Moving cells' contents (M14): two cells' contents swapped, or one's moved into an empty cell,
 * which is a swap with that cell's emptiness. What moves is a cell's interior, its bounds: blocks
 * with their block entities, decoration entities, and its anchors (but the gate, which belongs to
 * the doorway), owners, card and placeholder. Each swap is one journalled transaction: both cells
 * are snapshotted whole and the snapshots saved, then {@code CELL_MOVE_STARTED}; both cells are
 * written from the snapshots, turned where their doorways face differently, and the destination
 * checked; the cells saved; the world flushed to disk; then {@code CELL_MOVE_DONE}. A swap a crash
 * cut short is rolled back at the next start by writing both cells wholly from their snapshots, so
 * nothing is ever in both cells or in neither, whichever chunks the game had saved. The last move
 * can be undone by swapping again, if neither cell changed since. Files under {@code
 * data/cells/moves/}.
 */
public final class CellMoves {
  private static final Logger LOG = SeasonsLog.get();
  private static final String AIR = "minecraft:air";

  /** How many moves are kept for undo, newest first. */
  static final int KEEP = 64;

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final Journal journal;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final Path dir;
  private final Clock clock;
  private final CellLayouts layouts;
  private final Executor serverThread;
  private final AtomicInteger counter = new AtomicInteger();
  private Consumer<HallService.CellRef> redraw = ref -> {};
  private Optional<Dealer> dealer = Optional.empty();
  private CrashPoints crash = CrashPoints.NONE;

  /** Cells a move is under way in, by key; server thread only. */
  private final Map<String, Bounds> busy = new java.util.concurrent.ConcurrentHashMap<>();

  public CellMoves(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      Journal journal,
      SerialWriter writer,
      AuditLog audit,
      Path dir,
      Clock clock,
      CellLayouts layouts) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.journal = journal;
    this.writer = writer;
    this.audit = audit;
    this.dir = dir;
    this.clock = clock;
    this.layouts = layouts;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  /** What draws a cell's displays again once its contents moved. */
  public void bindRedraw(Consumer<HallService.CellRef> next) {
    redraw = next;
  }

  /** Where a scenario server may stop dead mid-move (docs/adr/0003-scenario-hooks.md). */
  public void bindCrash(CrashPoints next) {
    crash = next;
  }

  /** Where dealt cells are written down, so a dealt cell's record follows its contents. */
  public void bindDealer(Dealer next) {
    dealer = Optional.of(next);
  }

  /** What a swap or move came to. */
  public sealed interface Result {
    /**
     * Done, or for a dry run, what would be done.
     *
     * @param turn the quarter turns clockwise {@code a}'s contents took into {@code b}
     */
    record Done(HallService.CellRef a, HallService.CellRef b, int turn, boolean dryRun)
        implements Result {}

    /** Refused, with a {@code messages.yml} key under {@code hof.move.} and its placeholders. */
    record Refused(String key, List<String> placeholders) implements Result {}
  }

  private static Result refused(String key, String... placeholders) {
    return new Result.Refused(key, List.of(placeholders));
  }

  private static CompletableFuture<Result> done(Result result) {
    return CompletableFuture.completedFuture(result);
  }

  /** Whether the platform can move cells' contents at all. */
  public boolean supported() {
    return platform.capabilities().has(Capability.CELL_MOVES);
  }

  /** Swaps two cells' contents and owners. */
  public CompletableFuture<Result> swap(
      HallService.CellRef a,
      HallService.CellRef b,
      String actor,
      Optional<PlayerId> player,
      boolean dryRun) {
    return run(a, b, false, actor, player, dryRun, Optional.empty());
  }

  /** Moves a cell's contents into an empty cell: no owner and nothing but air inside. */
  public CompletableFuture<Result> move(
      HallService.CellRef from,
      HallService.CellRef to,
      String actor,
      Optional<PlayerId> player,
      boolean dryRun) {
    return run(from, to, true, actor, player, dryRun, Optional.empty());
  }

  private CompletableFuture<Result> run(
      HallService.CellRef a0,
      HallService.CellRef b0,
      boolean intoEmpty,
      String actor,
      Optional<PlayerId> player,
      boolean dryRun,
      Optional<String> undoing) {
    if (!supported()) {
      return done(refused("unsupported"));
    }
    if (a0.key().equals(b0.key())) {
      return done(refused("same", "cell", a0.key()));
    }
    if (a0.cell().bounds().isEmpty() || b0.cell().bounds().isEmpty()) {
      return done(refused("no-bounds", "cell", a0.cell().bounds().isEmpty() ? a0.key() : b0.key()));
    }
    return loaded(a0)
        .thenCompose(ok -> loaded(b0))
        .thenComposeAsync(
            ok -> {
              HallService.CellRef a = current(a0);
              HallService.CellRef b = current(b0);
              Optional<Result> refusal = refusal(a, b, intoEmpty);
              if (refusal.isPresent()) {
                return done(refusal.get());
              }
              int turn = turn(a, b);
              if (dryRun) {
                return done(new Result.Done(a, b, turn, true));
              }
              return transaction(a, b, turn, intoEmpty, actor, player, undoing);
            },
            serverThread)
        .exceptionally(failure -> {
          LOG.error("Couldn't move cell {} to {}", a0.key(), b0.key(), failure);
          return refused("failed", "cell", a0.key(), "other", b0.key());
        });
  }

  /** Why two cells' contents can't be swapped now, if they can't. Server thread. */
  Optional<Result> refusal(HallService.CellRef a, HallService.CellRef b, boolean intoEmpty) {
    Bounds ab = a.cell().bounds().orElseThrow();
    Bounds bb = b.cell().bounds().orElseThrow();
    if (!ab.dimension().equals(bb.dimension())) {
      return Optional.of(refused("dimension", "cell", a.key(), "other", b.key()));
    }
    if (busy.containsKey(a.key()) || busy.containsKey(b.key())) {
      return Optional.of(refused("busy", "cell", busy.containsKey(a.key()) ? a.key() : b.key()));
    }
    if (hall.heldForStamp(a.gallery().id()) || hall.heldForStamp(b.gallery().id())) {
      return Optional.of(refused("busy", "cell", a.key()));
    }
    if (!fits(ab, bb, turn(a, b))) {
      return Optional.of(
          refused(
              "size",
              "cell",
              a.key(),
              "size",
              ab.size(),
              "other",
              b.key(),
              "other-size",
              bb.size()));
    }
    for (PlayerRef online : platform.players().online()) {
      Position at = platform.players().position(online.id());
      if (ab.contains(at) || bb.contains(at)) {
        return Optional.of(
            refused(
                "occupied", "cell", ab.contains(at) ? a.key() : b.key(), "name", online.name()));
      }
    }
    if (!config.get().config().cells().moveEntities()) {
      for (HallService.CellRef ref : List.of(a, b)) {
        List<String> found = platform.world().decorationIn(min(ref), max(ref));
        if (!found.isEmpty()) {
          return Optional.of(refused("entities", "cell", ref.key(), "what", found.getFirst()));
        }
      }
    }
    if (intoEmpty) {
      Optional<String> why = notEmpty(b);
      if (why.isPresent()) {
        return Optional.of(refused("not-empty", "cell", b.key(), "what", why.get()));
      }
    }
    return Optional.empty();
  }

  /** What makes a cell not empty: an owner, a block or an entity. Server thread. */
  Optional<String> notEmpty(HallService.CellRef ref) {
    if (!ref.cell().owners().isEmpty()) {
      return Optional.of(hall.nameOf(ref.cell().owners().values().iterator().next()));
    }
    Bounds b = ref.cell().bounds().orElseThrow();
    for (Position at : CellLayouts.interior(b)) {
      String type = platform.world().block(at).type();
      if (!type.equals(AIR)) {
        return Optional.of(type + " at " + at.blockX() + " " + at.blockY() + " " + at.blockZ());
      }
    }
    List<String> entities = platform.world().decorationIn(b.min(), b.max());
    return entities.isEmpty() ? Optional.empty() : Optional.of(entities.getFirst());
  }

  /** The swap itself; on the server thread, every check passed. */
  private CompletableFuture<Result> transaction(
      HallService.CellRef a,
      HallService.CellRef b,
      int turn,
      boolean intoEmpty,
      String actor,
      Optional<PlayerId> player,
      Optional<String> undoing) {
    String id = nextId();
    Bounds ab = a.cell().bounds().orElseThrow();
    Bounds bb = b.cell().bounds().orElseThrow();
    byte[] snapA = platform.world().captureWhole(ab.min(), ab.max());
    byte[] snapB = platform.world().captureWhole(bb.min(), bb.max());
    Census beforeA = census(ab);
    Census beforeB = census(bb);
    String heldA = layouts.fingerprint(a);
    String heldB = layouts.fingerprint(b);
    Properties meta = new Properties();
    meta.setProperty("id", id);
    meta.setProperty("a", a.key());
    meta.setProperty("b", b.key());
    meta.setProperty("turn", Integer.toString(turn));
    meta.setProperty("kind", intoEmpty ? "move" : "swap");
    meta.setProperty("actor", actor);
    meta.setProperty("at", clock.instant().toString());
    meta.setProperty("state", "started");
    int season = hall.seasonState().map(s -> s.season()).orElse(0);
    busy.put(a.key(), ab);
    busy.put(b.key(), bb);
    java.util.concurrent.atomic.AtomicBoolean started =
        new java.util.concurrent.atomic.AtomicBoolean();
    java.util.concurrent.atomic.AtomicBoolean closed =
        new java.util.concurrent.atomic.AtomicBoolean();
    java.util.concurrent.atomic.AtomicBoolean written =
        new java.util.concurrent.atomic.AtomicBoolean();
    Gallery copyA = onlyCell(a);
    Gallery copyB = onlyCell(b);
    return writer
        .submit(() -> {
          Files.createDirectories(dir);
          AtomicFiles.write(dir.resolve(id + "-a.nbt"), snapA);
          AtomicFiles.write(dir.resolve(id + "-b.nbt"), snapB);
          GalleryFiles.write(dir.resolve(id + "-a.yml"), dir.resolve("backups"), copyA);
          GalleryFiles.write(dir.resolve(id + "-b.yml"), dir.resolve("backups"), copyB);
          writeMeta(id, meta);
          return Boolean.TRUE;
        })
        .thenCompose(
            saved -> journal.append(JournalKind.CELL_MOVE_STARTED, player.orElse(null), season, id))
        .thenComposeAsync(
            startedEntry -> {
              started.set(true);
              HallService.CellRef nowA = current(a);
              HallService.CellRef nowB = current(b);
              if (!nowA.cell().bounds().equals(a.cell().bounds())
                  || !nowB.cell().bounds().equals(b.cell().bounds())) {
                throw new IllegalStateException("a cell's bounds changed during its move");
              }
              // Checked again as it is written (review R2): someone may have walked in, or
              // something
              // changed, while the snapshots were saved; writing the older snapshot over it would
              // double what they took.
              for (PlayerRef online : platform.players().online()) {
                Position here = platform.players().position(online.id());
                if (ab.contains(here) || bb.contains(here)) {
                  throw new Changed(
                      "occupied", ab.contains(here) ? a.key() : b.key(), online.name());
                }
              }
              if (!census(ab).equals(beforeA) || !census(bb).equals(beforeB)) {
                throw new Changed("changed-during", a.key(), b.key());
              }
              written.set(true);
              // Both emptied first: nothing drops as blocks are written over containers, and
              // neither cell's entities are still standing when their copies are placed.
              platform.world().emptyForMove(ab.min(), ab.max());
              platform.world().emptyForMove(bb.min(), bb.max());
              platform.world().placeWhole(snapA, bb.min(), bb.max(), turn);
              platform.world().placeWhole(snapB, ab.min(), ab.max(), (4 - turn) % 4);
              Census afterA = census(ab);
              Census afterB = census(bb);
              if (!afterB.equals(beforeA) || !afterA.equals(beforeB)) {
                LOG.error(
                    "Cell move {}: the cells didn't come out as their snapshots ({} into {}: {} for"
                        + " {}; {} into {}: {} for {}); putting both back",
                    id,
                    a.key(),
                    b.key(),
                    afterB,
                    beforeA,
                    b.key(),
                    a.key(),
                    afterA,
                    beforeB);
                putBack(snapA, ab, snapB, bb);
                platform.imports().saveWorld(ab.dimension());
                throw new IllegalStateException("cell move " + id + " didn't check out");
              }
              Cell nextA = carried(nowA.cell(), nowB.cell(), bb, ab, (4 - turn) % 4);
              Cell nextB = carried(nowB.cell(), nowA.cell(), ab, bb, turn);
              return saveBoth(nowA, nextA, nowB, nextB);
            },
            serverThread)
        .thenApplyAsync(
            saved -> {
              player.ifPresent(p -> crash.reached(CrashPoint.CELL_MOVE_WRITTEN, p));
              if (crash.halted()) {
                throw new IllegalStateException("halted at a crash point");
              }
              HallService.CellRef nowA = current(a);
              HallService.CellRef nowB = current(b);
              dealer.ifPresent(d -> d.swapped(nowA, heldA, nowB, heldB));
              platform.imports().saveWorld(ab.dimension());
              meta.setProperty("afterA", layouts.fingerprint(nowA));
              meta.setProperty("afterB", layouts.fingerprint(nowB));
              meta.setProperty("state", "done");
              return Boolean.TRUE;
            },
            serverThread)
        .thenCompose(flushed ->
            writer.submit(() -> {
              if (undoing.isEmpty()) {
                writeMeta(id, meta);
              }
              return Boolean.TRUE;
            }))
        .thenCompose(metaSaved ->
            journal.append(JournalKind.CELL_MOVE_DONE, player.orElse(null), season, id))
        .thenApply(entry -> {
          closed.set(true);
          return entry;
        })
        // Only once the move is journalled as done are its snapshots let go: until then a
        // crash rolls back from them.
        .thenCompose(doneEntry ->
            writer.submit(() -> {
              if (undoing.isPresent()) {
                forget(undoing.get());
                forget(id);
              } else {
                forgetSnapshots(id);
                prune();
              }
              return Boolean.TRUE;
            }))
        .handle((entry, failure) -> Optional.ofNullable(failure))
        .thenComposeAsync(
            failure -> {
              if (failure.isEmpty()) {
                busy.remove(a.key());
                busy.remove(b.key());
                HallService.CellRef nowA = current(a);
                HallService.CellRef nowB = current(b);
                audit.record(
                    actor,
                    undoing.isPresent() ? "cell-move-undo" : intoEmpty ? "cell-move" : "cell-swap",
                    a.key() + " " + b.key(),
                    "ok",
                    "turn " + turn * 90);
                redraw.accept(nowA);
                redraw.accept(nowB);
                return CompletableFuture.completedFuture(
                    (Result) new Result.Done(nowA, nowB, turn, false));
              }
              Throwable cause = unwrap(failure.get());
              if (crash.halted() || !started.get() || closed.get()) {
                // A crash point (the next start recovers), nothing started, or already done.
                busy.remove(a.key());
                busy.remove(b.key());
                return CompletableFuture.<Result>failedFuture(cause);
              }
              if (!(cause instanceof Changed)) {
                LOG.error("Cell move {} failed part way; putting both cells back", id, cause);
              }
              // Started and not done: if anything was written, put back at once from both
              // snapshots (review R1); if nothing was, the world is as it is, and only the journal
              // is closed (review R2: writing the snapshots then would undo what changed).
              CompletableFuture<?> undone =
                  written.get()
                      ? rollBack(id, player, season)
                      : journal
                          .append(JournalKind.CELL_MOVE_DONE, player.orElse(null), season, id)
                          .thenCompose(entry ->
                              writer.submit(() -> {
                                forget(id);
                                return Boolean.TRUE;
                              }));
              return undone.handle((outcome, again) -> {
                busy.remove(a.key());
                busy.remove(b.key());
                if (again != null) {
                  LOG.error("Cell move {} couldn't be put back; the next start will", id, again);
                }
                return cause instanceof Changed changed
                    ? refused(
                        changed.key,
                        "cell",
                        changed.cell,
                        "other",
                        changed.other,
                        "name",
                        changed.other)
                    : refused("failed", "cell", a.key(), "other", b.key());
              });
            },
            serverThread);
  }

  /** A cell changed or was walked into while its move's snapshots were saved (review R2). */
  private static final class Changed extends RuntimeException {
    private static final long serialVersionUID = 1L;
    final String key;
    final String cell;
    final String other;

    Changed(String key, String cell, String other) {
      super(key + " " + cell, null, false, false);
      this.key = key;
      this.cell = cell;
      this.other = other;
    }
  }

  private static Throwable unwrap(Throwable failure) {
    Throwable t = failure;
    while ((t instanceof java.util.concurrent.CompletionException
            || t instanceof java.util.concurrent.ExecutionException)
        && t.getCause() != null) {
      t = t.getCause();
    }
    return t;
  }

  /**
   * Refuses what a player does to a block or entity in a cell being moved, and their walking into
   * one, so nothing changes between its snapshots and their writing (review R2).
   */
  public Optional<com.petepeterepeat.seasons.core.event.Decision> decide(
      com.petepeterepeat.seasons.core.event.Intent intent) {
    if (busy.isEmpty()) {
      return Optional.empty();
    }
    List<Position> at =
        switch (intent) {
          case com.petepeterepeat.seasons.core.event.Intent.BreakBlock i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.PlaceBlock i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.UseBlock i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.OpenContainer i -> i.blocks();
          case com.petepeterepeat.seasons.core.event.Intent.JoinContainers i -> i.blocks();
          case com.petepeterepeat.seasons.core.event.Intent.ChangeBlock i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.Bucket i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.UseEntity i -> List.of(i.at());
          case com.petepeterepeat.seasons.core.event.Intent.PlaceEntity i -> List.of(i.at());
          case com.petepeterepeat.seasons.core.event.Intent.HurtEntity i -> List.of(i.at());
          case com.petepeterepeat.seasons.core.event.Intent.TakeBook i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.EditSign i -> List.of(i.block());
          case com.petepeterepeat.seasons.core.event.Intent.Move i ->
              busyAt(i.from()) ? List.of() : List.of(i.to());
          default -> List.of();
        };
    for (Position p : at) {
      if (busyAt(p)) {
        return Optional.of(
            new com.petepeterepeat.seasons.core.event.Decision.Deny(
                Optional.of(config.get().messages().get("hof.move.busy-here"))));
      }
    }
    return Optional.empty();
  }

  private boolean busyAt(Position p) {
    return busy.values().stream().anyMatch(b -> b.contains(p));
  }

  /** Writes both cells wholly from their snapshots, as they were before a move. */
  private void putBack(byte[] snapA, Bounds ab, byte[] snapB, Bounds bb) {
    platform.world().emptyForMove(ab.min(), ab.max());
    platform.world().emptyForMove(bb.min(), bb.max());
    platform.world().placeWhole(snapA, ab.min(), ab.max(), 0);
    platform.world().placeWhole(snapB, bb.min(), bb.max(), 0);
  }

  /** Saves both cells' new data, in one save if they share a gallery. */
  private CompletableFuture<Void> saveBoth(
      HallService.CellRef a, Cell nextA, HallService.CellRef b, Cell nextB) {
    if (a.gallery().id().equals(b.gallery().id())) {
      return hall.save(a.gallery().withCell(nextA).withCell(nextB));
    }
    return hall.save(a.gallery().withCell(nextA))
        .thenCompose(
            one -> hall.save(hall.gallery(b.gallery().id()).orElse(b.gallery()).withCell(nextB)));
  }

  /**
   * The cell {@code into} once it holds {@code from}'s contents: {@code from}'s anchors (but its
   * gate) carried from {@code fromBounds} to {@code intoBounds} and turned, its owners, card,
   * placeholder and pose; {@code into}'s id, bounds, gate and gate state kept.
   */
  static Cell carried(Cell into, Cell from, Bounds fromBounds, Bounds intoBounds, int turn) {
    List<Anchor> anchors = new ArrayList<>(into.anchors(AnchorType.GATE));
    for (Anchor anchor : from.anchors()) {
      if (anchor.type() != AnchorType.GATE) {
        anchors.add(carried(anchor, fromBounds, intoBounds, turn));
      }
    }
    return new Cell(
        into.id(),
        into.bounds(),
        anchors,
        from.owners(),
        from.imported(),
        from.pose(),
        into.gateShut(),
        from.placeholder(),
        from.card(),
        from.board());
  }

  /** An anchor carried from one box to another of the same size, turned clockwise. */
  static Anchor carried(Anchor anchor, Bounds from, Bounds into, int turn) {
    Position at = carried(anchor.at(), from, into, turn);
    Optional<Bounds> area =
        anchor
            .area()
            .map(box -> {
              Position one = carried(box.min(), from, into, turn);
              Position two = carried(box.max(), from, into, turn);
              return Bounds.between(
                  into.dimension(),
                  one.blockX(),
                  one.blockY(),
                  one.blockZ(),
                  two.blockX(),
                  two.blockY(),
                  two.blockZ());
            });
    Optional<PlaqueFit.Facing> facing = anchor.facing().map(f -> turned(f, turn));
    return new Anchor(anchor.type(), at, anchor.page(), anchor.egg(), area, anchor.scale(), facing);
  }

  /**
   * A position carried from one box to another: the block it is in turned within the box (as the
   * game turns a structure), the part of a block it sits at turned the same way, its yaw turned.
   */
  static Position carried(Position p, Bounds from, Bounds into, int turn) {
    int sx = from.maxX() - from.minX() + 1;
    int sz = from.maxZ() - from.minZ() + 1;
    int rx = p.blockX() - from.minX();
    int rz = p.blockZ() - from.minZ();
    double fx = p.x() - Math.floor(p.x());
    double fz = p.z() - Math.floor(p.z());
    int nx;
    int nz;
    double gx;
    double gz;
    switch (Math.floorMod(turn, 4)) {
      case 1 -> {
        nx = sz - 1 - rz;
        nz = rx;
        gx = (1 - fz) % 1.0;
        gz = fx;
      }
      case 2 -> {
        nx = sx - 1 - rx;
        nz = sz - 1 - rz;
        gx = (1 - fx) % 1.0;
        gz = (1 - fz) % 1.0;
      }
      case 3 -> {
        nx = rz;
        nz = sx - 1 - rx;
        gx = fz;
        gz = (1 - fx) % 1.0;
      }
      default -> {
        nx = rx;
        nz = rz;
        gx = fx;
        gz = fz;
      }
    }
    double y = p.y() - from.minY() + into.minY();
    float yaw = (float) (((p.yaw() + 90.0 * Math.floorMod(turn, 4)) % 360 + 540) % 360 - 180);
    return new Position(
        into.dimension(), into.minX() + nx + gx, y, into.minZ() + nz + gz, yaw, p.pitch());
  }

  /** A side turned clockwise by quarter turns; up stays up. */
  static PlaqueFit.Facing turned(PlaqueFit.Facing facing, int turn) {
    List<PlaqueFit.Facing> round =
        List.of(
            PlaqueFit.Facing.NORTH,
            PlaqueFit.Facing.EAST,
            PlaqueFit.Facing.SOUTH,
            PlaqueFit.Facing.WEST);
    int at = round.indexOf(facing);
    return at < 0 ? facing : round.get(Math.floorMod(at + turn, 4));
  }

  /** Whether a box turned by quarter turns is another box's size. */
  static boolean fits(Bounds from, Bounds into, int turn) {
    int sx = from.maxX() - from.minX();
    int sy = from.maxY() - from.minY();
    int sz = from.maxZ() - from.minZ();
    int tx = into.maxX() - into.minX();
    int ty = into.maxY() - into.minY();
    int tz = into.maxZ() - into.minZ();
    if (sy != ty) {
      return false;
    }
    return turn % 2 == 0 ? sx == tx && sz == tz : sx == tz && sz == tx;
  }

  /**
   * The quarter turns clockwise that bring {@code a}'s doorway to {@code b}'s: 0 when their
   * doorways face the same way. Where only a turn makes the sizes fit, that turn.
   */
  int turn(HallService.CellRef a, HallService.CellRef b) {
    Bounds ab = a.cell().bounds().orElseThrow();
    Bounds bb = b.cell().bounds().orElseThrow();
    PlaqueFit.Facing doorA = door(a);
    PlaqueFit.Facing doorB = door(b);
    int turn = Math.floorMod(index(doorB) - index(doorA), 4);
    if (!fits(ab, bb, turn) && fits(ab, bb, (turn + 1) % 4)) {
      return (turn + 1) % 4;
    }
    return turn;
  }

  private static int index(PlaqueFit.Facing facing) {
    return switch (facing) {
      case NORTH -> 0;
      case EAST -> 1;
      case SOUTH -> 2;
      case WEST -> 3;
      case UP -> 0;
    };
  }

  private PlaqueFit.Facing door(HallService.CellRef ref) {
    Bounds b = ref.cell().bounds().orElseThrow();
    Optional<Position> towards =
        hall.galleryEntry(ref.gallery())
            .or(() -> hall.hubCentre().map(c -> Position.of(b.dimension(), c[0], 0, c[1])));
    return DefaultLayout.door(
        b, ref.cell().gate(), towards, at -> platform.world().block(at).passable());
  }

  /**
   * What a box holds, to check a move: its blocks by type, every container's items (as a count of
   * each item), and its decoration entities by type. Positions are left out, since a turn changes
   * them. Server thread.
   */
  record Census(
      Map<String, Integer> blocks,
      Map<NeutralItem, Integer> items,
      Map<String, Integer> entities,
      List<String> where) {
    @Override
    public boolean equals(Object o) {
      return o instanceof Census other
          && blocks.equals(other.blocks)
          && items.equals(other.items)
          && entities.equals(other.entities);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(blocks, items, entities);
    }

    @Override
    public String toString() {
      int count = items.values().stream().mapToInt(Integer::intValue).sum();
      return blocks + ", " + count + " stacks, " + where;
    }
  }

  private Census census(Bounds b) {
    Map<String, Integer> blocks = new TreeMap<>();
    Map<NeutralItem, Integer> items = new HashMap<>();
    for (Position at : CellLayouts.interior(b)) {
      blocks.merge(platform.world().block(at).type(), 1, Integer::sum);
      platform
          .inventories()
          .container(at)
          .ifPresent(slots ->
              slots.forEach(slot -> slot.ifPresent(item -> items.merge(item, 1, Integer::sum))));
    }
    Map<String, Integer> entities = new TreeMap<>();
    List<String> where = platform.world().decorationIn(b.min(), b.max());
    for (String found : where) {
      entities.merge(found.split(" ", 2)[0], 1, Integer::sum);
    }
    return new Census(blocks, items, entities, where);
  }

  /** A move that can be undone: its id, its cells, and what they held after it. */
  public record Moved(
      String id, String a, String b, String kind, String actor, String afterA, String afterB) {}

  /** The moves that can be undone, newest first; one cell's if named. Reads disk. */
  public List<Moved> moves(Optional<String> cell) {
    List<Moved> out = new ArrayList<>();
    if (!Files.isDirectory(dir)) {
      return out;
    }
    try (Stream<Path> files = Files.list(dir)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".properties")).toList()) {
        Optional<Properties> meta = meta(file);
        if (meta.isEmpty() || !"done".equals(meta.get().getProperty("state"))) {
          continue;
        }
        Properties p = meta.get();
        Moved moved =
            new Moved(
                p.getProperty("id"),
                p.getProperty("a"),
                p.getProperty("b"),
                p.getProperty("kind"),
                p.getProperty("actor"),
                p.getProperty("afterA", ""),
                p.getProperty("afterB", ""));
        if (cell.isEmpty() || cell.get().equals(moved.a()) || cell.get().equals(moved.b())) {
          out.add(moved);
        }
      }
    } catch (IOException e) {
      LOG.warn("Can't list the cell moves in {}", dir, e);
    }
    out.sort(Comparator.comparing(Moved::id).reversed());
    return out;
  }

  /**
   * Puts the last move back (one cell's last, if named) by swapping its cells again. Refused if
   * either cell changed since, unless forced.
   */
  public CompletableFuture<Result> undo(
      Optional<String> cell, String actor, Optional<PlayerId> player, boolean force) {
    List<Moved> moves = moves(cell);
    if (moves.isEmpty()) {
      return done(refused("nothing-to-undo"));
    }
    Moved last = moves.getFirst();
    if (!(hall.resolve(last.a()) instanceof HallService.Resolved.Found(HallService.CellRef a))
        || !(hall.resolve(last.b()) instanceof HallService.Resolved.Found(HallService.CellRef b))) {
      return done(refused("gone", "cell", last.a() + " " + last.b()));
    }
    return loaded(a)
        .thenCompose(ok -> loaded(b))
        .thenComposeAsync(
            ok -> {
              HallService.CellRef nowA = current(a);
              HallService.CellRef nowB = current(b);
              if (!force
                  && (!layouts.fingerprint(nowA).equals(last.afterA())
                      || !layouts.fingerprint(nowB).equals(last.afterB()))) {
                return done(refused("changed-since", "cell", a.key(), "other", b.key()));
              }
              return run(nowA, nowB, false, actor, player, false, Optional.of(last.id()));
            },
            serverThread);
  }

  /** Crash recovery: a move that didn't finish is rolled back from both snapshots. */
  public RecoveryHandler recovery() {
    return this::recover;
  }

  private CompletableFuture<RecoveryOutcome> recover(OpenOperation operation) {
    return rollBack(
        operation.steps().getFirst().payloadHash(), operation.player(), operation.season());
  }

  /**
   * Puts a started move's cells back wholly from their snapshots, their data from its copies, saves
   * the world and journals {@code CELL_MOVE_DONE}: at the next start after a crash, or at once when
   * the move failed part way (review R1).
   */
  private CompletableFuture<RecoveryOutcome> rollBack(
      String id, Optional<PlayerId> player, int season) {
    Optional<Properties> meta = meta(dir.resolve(id + ".properties"));
    if (meta.isEmpty()) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("cell move " + id + "'s record can't be read"));
    }
    String keyA = meta.get().getProperty("a", "");
    String keyB = meta.get().getProperty("b", "");
    if (!(hall.resolve(keyA) instanceof HallService.Resolved.Found(HallService.CellRef a))
        || !(hall.resolve(keyB) instanceof HallService.Resolved.Found(HallService.CellRef b))) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed(
              "cell move " + id + "'s cells " + keyA + ", " + keyB + " are gone"));
    }
    byte[] snapA;
    byte[] snapB;
    try {
      snapA = Files.readAllBytes(dir.resolve(id + "-a.nbt"));
      snapB = Files.readAllBytes(dir.resolve(id + "-b.nbt"));
    } catch (IOException e) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("cell move " + id + "'s snapshots can't be read"));
    }
    return loaded(a)
        .thenCompose(ok -> loaded(b))
        .thenComposeAsync(
            ok -> {
              HallService.CellRef nowA = current(a);
              HallService.CellRef nowB = current(b);
              Bounds ab = nowA.cell().bounds().orElseThrow();
              Bounds bb = nowB.cell().bounds().orElseThrow();
              // Both written wholly from their snapshots: as they were before the move began.
              putBack(snapA, ab, snapB, bb);
              Cell backA = cellIn(id + "-a.yml", nowA).orElse(nowA.cell());
              Cell backB = cellIn(id + "-b.yml", nowB).orElse(nowB.cell());
              return saveBoth(nowA, backA.withBounds(ab), nowB, backB.withBounds(bb))
                  .thenApplyAsync(
                      saved -> {
                        platform.imports().saveWorld(ab.dimension());
                        redraw.accept(current(a));
                        redraw.accept(current(b));
                        return Boolean.TRUE;
                      },
                      serverThread);
            },
            serverThread)
        .thenCompose(put ->
            writer.submit(() -> {
              forget(id);
              return Boolean.TRUE;
            }))
        .thenCompose(forgotten ->
            journal.append(JournalKind.CELL_MOVE_DONE, player.orElse(null), season, id))
        .thenApply(closed -> {
          LOG.warn(
              "Cell move {} of {} and {} didn't finish, and both were put back", id, keyA, keyB);
          return RecoveryOutcome.finished();
        });
  }

  /** The cell a move's copy kept, if the copy can be read. */
  private Optional<Cell> cellIn(String file, HallService.CellRef ref) {
    Path path = dir.resolve(file);
    if (!Files.exists(path)) {
      return Optional.empty();
    }
    try {
      ConfigurationNode node = YamlConfigurationLoader.builder().path(path).build().load();
      return GalleryFiles.read(ref.gallery().id(), node).cell(ref.cell().id());
    } catch (IOException | GalleryFiles.Invalid e) {
      LOG.warn("Can't read {}; the cell keeps what it has now", path, e);
      return Optional.empty();
    }
  }

  /** Loads the chunks of a cell's bounds, and a block around them for its doorway. */
  private CompletableFuture<Void> loaded(HallService.CellRef ref) {
    return layouts.loaded(ref);
  }

  private HallService.CellRef current(HallService.CellRef ref) {
    return hall.gallery(ref.gallery().id())
        .flatMap(g -> g.cell(ref.cell().id()).map(c -> new HallService.CellRef(g, c)))
        .orElse(ref);
  }

  private static Position min(HallService.CellRef ref) {
    return ref.cell().bounds().orElseThrow().min();
  }

  private static Position max(HallService.CellRef ref) {
    return ref.cell().bounds().orElseThrow().max();
  }

  private static Gallery onlyCell(HallService.CellRef ref) {
    Gallery g = ref.gallery();
    return new Gallery(
        g.id(),
        g.kind(),
        g.season(),
        g.dimension(),
        Optional.empty(),
        Optional.empty(),
        List.of(),
        List.of(ref.cell()),
        Gallery.Settings.NONE,
        Optional.empty());
  }

  private void writeMeta(String id, Properties meta) throws IOException {
    java.io.StringWriter out = new java.io.StringWriter();
    meta.store(out, null);
    AtomicFiles.write(
        dir.resolve(id + ".properties"), out.toString().getBytes(StandardCharsets.UTF_8));
  }

  private static Optional<Properties> meta(Path file) {
    try {
      Properties p = new Properties();
      p.load(new StringReader(Files.readString(file, StandardCharsets.UTF_8)));
      return Optional.of(p);
    } catch (IOException e) {
      return Optional.empty();
    }
  }

  /**
   * Deletes a finished move's snapshots: an undo swaps the cells again from the world, so only the
   * record of what they held after it is kept. Writer thread.
   */
  private void forgetSnapshots(String id) throws IOException {
    for (String suffix : List.of("-a.nbt", "-b.nbt", "-a.yml", "-b.yml")) {
      Files.deleteIfExists(dir.resolve(id + suffix));
    }
  }

  /** Deletes a move's files. Writer thread. */
  private void forget(String id) throws IOException {
    forgetSnapshots(id);
    Files.deleteIfExists(dir.resolve(id + ".properties"));
  }

  /** Keeps the newest {@link #KEEP} moves. Writer thread. */
  private void prune() throws IOException {
    List<Moved> all = moves(Optional.empty());
    for (Moved old : all.subList(Math.min(KEEP, all.size()), all.size())) {
      forget(old.id());
    }
  }

  private String nextId() {
    return String.format(
        java.util.Locale.ROOT, "%013d-%03d", clock.millis(), counter.getAndIncrement() % 1000);
  }
}
