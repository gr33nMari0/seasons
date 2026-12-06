// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * Laying cells out and clearing them (1.8.2). Every change to a cell's blocks is a journalled
 * operation: the cell is snapshotted (its blocks with their block entities, and its anchors), the
 * snapshot saved and the start journalled, then the blocks change and the anchors are saved, then
 * the finish is journalled. One that didn't finish is rolled back from its snapshot at the next
 * start. A cell holding anything that would be lost (a container's items, an item frame, an armour
 * stand) is never cleared. The last change to each cell can be undone, if nothing has changed in it
 * since; snapshots survive restarts, under {@code data/cells/}.
 */
public final class CellLayouts {
  private static final Logger LOG = SeasonsLog.get();
  private static final String AIR = "minecraft:air";

  /** How many changes' snapshots are kept for undo, newest first. */
  static final int KEEP = 64;

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final Journal journal;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final Path dir;
  private final Clock clock;
  private final Optional<TemplateLibrary> library;
  private final Executor serverThread;
  private final AtomicInteger counter = new AtomicInteger();

  public CellLayouts(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      Journal journal,
      SerialWriter writer,
      AuditLog audit,
      Path dir,
      Clock clock,
      Optional<TemplateLibrary> library) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.journal = journal;
    this.writer = writer;
    this.audit = audit;
    this.dir = dir;
    this.clock = clock;
    this.library = library;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  /** What laying out, clearing or putting a cell back came to. */
  public sealed interface Result {
    /**
     * Done, or for a dry run, what would be done.
     *
     * @param plan what was laid out; empty anchors and blocks for a clear or an undo
     */
    record Done(HallService.CellRef ref, DefaultLayout.Plan plan) implements Result {}

    /** The cell already has every anchor the layout places. */
    record Nothing(HallService.CellRef ref) implements Result {}

    /** Refused, with a {@code messages.yml} key under {@code hof.layout.} and its placeholders. */
    record Refused(Optional<HallService.CellRef> ref, String key, List<String> placeholders)
        implements Result {}
  }

  private static Result refused(HallService.CellRef ref, String key, String... placeholders) {
    return new Result.Refused(Optional.of(ref), key, List.of(placeholders));
  }

  /** Whether laying out is on: {@code cells.defaultLayout} isn't {@code none}. */
  public boolean enabled() {
    return !config.get().config().cells().defaultLayout().equalsIgnoreCase("none");
  }

  /**
   * Whether a cell lacks any anchor the layout places, so dealing it would lay it out. Only for
   * cells with bounds in a season gallery.
   */
  public static boolean needsLayout(Cell cell) {
    // Only a cell that couldn't be dealt without it: one with a figure is left as it was built,
    // and /hof cell layout adds what it lacks (questions 436).
    return cell.bounds().isPresent() && cell.anchor(AnchorType.FIGURE).isEmpty();
  }

  /**
   * Brings a cell up to the default layout: cleared and laid out if nobody has ever owned it and it
   * has none of the layout's anchors; otherwise only its missing anchors are added, its blocks kept
   * (blocks are only ever placed into air, and only in a cell nobody has ever owned).
   */
  public CompletableFuture<Result> layout(
      HallService.CellRef ref, String actor, Optional<PlayerId> player, boolean dryRun) {
    return loaded(ref)
        .thenComposeAsync(
            ok -> {
              HallService.CellRef now = current(ref);
              if (now.cell().bounds().isEmpty()) {
                return done(refused(now, "no-bounds", "cell", now.key()));
              }
              Bounds bounds = now.cell().bounds().get();
              if (!platform.world().isLoaded(min(bounds))
                  || !platform.world().isLoaded(max(bounds))) {
                return done(refused(now, "not-loaded", "cell", now.key()));
              }
              Cell cell = now.cell();
              boolean neverOwned = cell.owners().isEmpty();
              boolean clear =
                  neverOwned
                      && DefaultLayout.TYPES.stream().allMatch(t -> cell.anchor(t).isEmpty());
              PlaqueFit.Facing door =
                  DefaultLayout.door(bounds, cell.gate(), towards(now), this::passable);
              Optional<Stamped> stamped = clear ? template(now, bounds, door) : Optional.empty();
              DefaultLayout.Outcome outcome =
                  stamped.isPresent()
                      ? new DefaultLayout.Outcome.Planned(stamped.get().plan())
                      : DefaultLayout.plan(
                          bounds, door, cell.anchors(), neverOwned, clear, this::passable);
              if (outcome instanceof DefaultLayout.Outcome.TooSmall small) {
                return done(
                    refused(
                        now,
                        "too-small",
                        "cell",
                        now.key(),
                        "size",
                        small.across() + " × " + small.deep() + " × " + small.high()));
              }
              DefaultLayout.Plan plan = ((DefaultLayout.Outcome.Planned) outcome).plan();
              if (plan.empty()) {
                return done(new Result.Nothing(now));
              }
              if (plan.clear()) {
                List<String> keeps = platform.world().keepsIn(min(bounds), max(bounds));
                if (!keeps.isEmpty()) {
                  return done(refused(now, "keeps", "cell", now.key(), "what", keeps.getFirst()));
                }
              }
              if (dryRun) {
                return done(new Result.Done(now, plan));
              }
              List<Anchor> anchors = new ArrayList<>(cell.anchors());
              anchors.addAll(plan.anchors());
              if (!plan.changesBlocks()) {
                return hall.save(now.gallery().withCell(cell.withAnchors(anchors)))
                    .thenApply(saved -> {
                      audited(actor, "cell-layout", now, plan);
                      return (Result) new Result.Done(current(now), plan);
                    });
              }
              return change(
                      now,
                      "layout",
                      actor,
                      player,
                      id -> {
                        if (plan.clear()) {
                          platform.world().setBlocks(interior(bounds), AIR);
                        }
                        plan.blocks().forEach(platform.world()::setBlockData);
                        if (stamped.isEmpty()) {
                          return CompletableFuture.completedFuture(null);
                        }
                        Stamped template = stamped.get();
                        return platform
                            .templates()
                            .place(
                                template.data(),
                                min(bounds),
                                0,
                                min(bounds),
                                max(bounds),
                                "cell-layout/" + id)
                            .thenRunAsync(
                                () -> platform.world().setBlocks(template.markers(), AIR),
                                serverThread);
                      },
                      anchors)
                  .thenApply(changed -> {
                    audited(actor, "cell-layout", changed, plan);
                    return (Result) new Result.Done(changed, plan);
                  });
            },
            serverThread)
        .exceptionally(failure -> {
          LOG.error("Couldn't lay out cell {}", ref.key(), failure);
          return refused(ref, "failed", "cell", ref.key());
        });
  }

  /**
   * A template to stamp into a cell: its bytes, its anchors as a plan, and its marker blocks. The
   * bytes are handed straight to the adapter and never compared, so an array is fine here.
   */
  @SuppressWarnings("ArrayRecordComponent")
  private record Stamped(byte[] data, DefaultLayout.Plan plan, List<Position> markers) {}

  /**
   * The template {@code cells.defaultLayout} names, planned into a cell, if it names one that fits
   * the cell's inside exactly and could be stamped; else empty, admins told why, and the cell gets
   * {@code auto}.
   */
  private Optional<Stamped> template(
      HallService.CellRef ref, Bounds bounds, PlaqueFit.Facing door) {
    String name = config.get().config().cells().defaultLayout();
    if (name.equalsIgnoreCase("auto") || name.equalsIgnoreCase("none") || library.isEmpty()) {
      return Optional.empty();
    }
    Optional<TemplateLibrary.Found> found = library.get().find(name);
    if (found.isEmpty()) {
      notice.accept(ref, "hof.layout.no-template");
      return Optional.empty();
    }
    Template template;
    try {
      byte[] data = found.get().data();
      template = new Template(name, found.get().source(), data, platform.templates().scan(data));
    } catch (RuntimeException e) {
      LOG.warn("Template {} can't be read for cell {}", name, ref.key(), e);
      notice.accept(ref, "hof.layout.no-template");
      return Optional.empty();
    }
    if (template.problem(Gallery.Kind.SEASON, config.get().messages()).isPresent()
        || template.scan().sizeX() != bounds.maxX() - bounds.minX() + 1
        || template.scan().sizeY() != bounds.maxY() - bounds.minY() + 1
        || template.scan().sizeZ() != bounds.maxZ() - bounds.minZ() + 1) {
      notice.accept(ref, "hof.layout.template-misfit");
      return Optional.empty();
    }
    List<Anchor> anchors = new ArrayList<>();
    List<Position> markers = new ArrayList<>();
    float out = door.yaw();
    float in = door.yaw() > 0 ? door.yaw() - 180f : door.yaw() + 180f;
    for (Template.Marker marker : template.markers()) {
      markers.add(
          Position.of(
              bounds.dimension(),
              bounds.minX() + marker.markerX(),
              bounds.minY() + marker.markerY(),
              bounds.minZ() + marker.markerZ()));
      if (marker.type() == AnchorType.GATE) {
        continue;
      }
      float yaw = marker.type() == AnchorType.ENTRY ? in : out;
      Position at =
          new Position(
              bounds.dimension(),
              bounds.minX() + marker.x(),
              bounds.minY() + marker.y(),
              bounds.minZ() + marker.z(),
              yaw,
              0f);
      Anchor anchor = Anchor.of(marker.type(), at);
      anchors.add(
          marker.type() == AnchorType.PLAQUE ? anchor.withFacing(Optional.of(door)) : anchor);
    }
    List<AnchorType> missed =
        DefaultLayout.TYPES.stream()
            .filter(type -> anchors.stream().noneMatch(a -> a.type() == type))
            .toList();
    return Optional.of(
        new Stamped(
            found.get().data(),
            new DefaultLayout.Plan(true, java.util.Map.of(), anchors, missed),
            markers));
  }

  /** Tells admins why a cell didn't get the template it was to have: a message key. */
  private java.util.function.BiConsumer<HallService.CellRef, String> notice = (ref, key) -> {};

  public void bindNotice(java.util.function.BiConsumer<HallService.CellRef, String> next) {
    this.notice = next;
  }

  /**
   * {@code /hof cell clear}: a cell's interior to air, its anchors (but the gate) taken off unless
   * kept. Refused if anything in it would be lost.
   */
  public CompletableFuture<Result> clear(
      HallService.CellRef ref,
      String actor,
      Optional<PlayerId> player,
      boolean keepAnchors,
      boolean dryRun) {
    return loaded(ref)
        .thenComposeAsync(
            ok -> {
              HallService.CellRef now = current(ref);
              if (now.cell().bounds().isEmpty()) {
                return done(refused(now, "no-bounds", "cell", now.key()));
              }
              Bounds bounds = now.cell().bounds().get();
              if (!platform.world().isLoaded(min(bounds))
                  || !platform.world().isLoaded(max(bounds))) {
                return done(refused(now, "not-loaded", "cell", now.key()));
              }
              List<String> keeps = platform.world().keepsIn(min(bounds), max(bounds));
              if (!keeps.isEmpty()) {
                return done(refused(now, "keeps", "cell", now.key(), "what", keeps.getFirst()));
              }
              DefaultLayout.Plan nothing =
                  new DefaultLayout.Plan(true, java.util.Map.of(), List.of(), List.of());
              if (dryRun) {
                return done(new Result.Done(now, nothing));
              }
              List<Anchor> anchors =
                  keepAnchors
                      ? now.cell().anchors()
                      : now.cell().anchors().stream()
                          .filter(a -> a.type() == AnchorType.GATE)
                          .toList();
              return change(
                      now,
                      "clear",
                      actor,
                      player,
                      id -> {
                        platform.world().setBlocks(interior(bounds), AIR);
                        return CompletableFuture.completedFuture(null);
                      },
                      anchors)
                  .thenApply(changed -> {
                    audit.record(
                        actor,
                        "cell-clear",
                        changed.key(),
                        "ok",
                        keepAnchors ? "anchors kept" : "anchors taken off");
                    return (Result) new Result.Done(changed, nothing);
                  });
            },
            serverThread)
        .exceptionally(failure -> {
          LOG.error("Couldn't clear cell {}", ref.key(), failure);
          return refused(ref, "failed", "cell", ref.key());
        });
  }

  /** A change that can be undone: its id, the cell, and when. */
  public record Change(String id, String cell, String kind, String actor, String after) {}

  /** The changes that can be undone, newest first; one cell's if named. Writer-free: reads disk. */
  public List<Change> changes(Optional<String> cell) {
    List<Change> out = new ArrayList<>();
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
        if (p.getProperty("kind", "").equals("undo")) {
          continue;
        }
        Change change =
            new Change(
                p.getProperty("id"),
                p.getProperty("cell"),
                p.getProperty("kind"),
                p.getProperty("actor"),
                p.getProperty("after", ""));
        if (cell.isEmpty() || cell.get().equals(change.cell())) {
          out.add(change);
        }
      }
    } catch (IOException e) {
      LOG.warn("Can't list the cell changes in {}", dir, e);
    }
    out.sort(Comparator.comparing(Change::id).reversed());
    return out;
  }

  /**
   * Puts back a cell's last change (or the last change of all): its blocks from the snapshot and
   * its anchors as they were. Refused if the cell changed since, unless forced.
   */
  public CompletableFuture<Result> undo(
      Optional<HallService.CellRef> ref, String actor, Optional<PlayerId> player, boolean force) {
    List<Change> changes = changes(ref.map(HallService.CellRef::key));
    if (changes.isEmpty()) {
      return CompletableFuture.completedFuture(
          new Result.Refused(
              ref, "nothing-to-undo", List.of("cell", ref.map(r -> r.key()).orElse(""))));
    }
    Change last = changes.getFirst();
    HallService.Resolved resolved = hall.resolve(last.cell());
    if (!(resolved instanceof HallService.Resolved.Found(HallService.CellRef found))) {
      return CompletableFuture.completedFuture(
          new Result.Refused(ref, "gone", List.of("cell", last.cell())));
    }
    return loaded(found)
        .thenComposeAsync(
            ok -> {
              HallService.CellRef now = current(found);
              Bounds bounds = now.cell().bounds().orElseThrow();
              if (!force && !fingerprint(now).equals(last.after())) {
                return done(refused(now, "changed-since", "cell", now.key()));
              }
              byte[] snapshot;
              Optional<List<Anchor>> anchors;
              try {
                snapshot = Files.readAllBytes(dir.resolve(last.id() + ".nbt"));
                anchors = anchorsIn(last.id(), now);
              } catch (IOException e) {
                return done(refused(now, "failed", "cell", now.key()));
              }
              return change(
                      now,
                      "undo",
                      actor,
                      player,
                      id -> {
                        platform.world().restore(snapshot, min(bounds));
                        return CompletableFuture.completedFuture(null);
                      },
                      anchors.orElse(now.cell().anchors()))
                  .thenCompose(changed ->
                      writer
                          .submit(() -> {
                            forget(last.id());
                            return Boolean.TRUE;
                          })
                          .thenApply(forgotten -> {
                            audit.record(actor, "cell-undo", changed.key(), "ok", last.kind());
                            return (Result)
                                new Result.Done(
                                    changed,
                                    new DefaultLayout.Plan(
                                        false, java.util.Map.of(), List.of(), List.of()));
                          }));
            },
            serverThread)
        .exceptionally(failure -> {
          LOG.error("Couldn't put back cell {}", last.cell(), failure);
          return refused(found, "failed", "cell", found.key());
        });
  }

  /**
   * One change to a cell's blocks and anchors, journalled: the snapshot and the cell's anchors as
   * they are now saved and the start journalled, then {@code blocks} run and the anchors saved,
   * then the finish journalled. On the server thread.
   */
  private CompletableFuture<HallService.CellRef> change(
      HallService.CellRef ref,
      String kind,
      String actor,
      Optional<PlayerId> player,
      java.util.function.Function<String, CompletableFuture<Void>> blocks,
      List<Anchor> anchors) {
    Bounds bounds = ref.cell().bounds().orElseThrow();
    String id = nextId();
    byte[] snapshot = platform.world().capture(min(bounds), max(bounds));
    Gallery copy = onlyCell(ref);
    Properties meta = new Properties();
    meta.setProperty("id", id);
    meta.setProperty("cell", ref.key());
    meta.setProperty("kind", kind);
    meta.setProperty("actor", actor);
    meta.setProperty("at", clock.instant().toString());
    meta.setProperty("state", "started");
    int season = hall.seasonState().map(s -> s.season()).orElse(0);
    return writer
        .submit(() -> {
          Files.createDirectories(dir);
          AtomicFiles.write(dir.resolve(id + ".nbt"), snapshot);
          GalleryFiles.write(dir.resolve(id + ".yml"), dir.resolve("backups"), copy);
          writeMeta(id, meta);
          return Boolean.TRUE;
        })
        .thenCompose(saved ->
            journal.append(JournalKind.CELL_CLEAR_STARTED, player.orElse(null), season, id))
        .thenComposeAsync(
            started -> {
              Bounds now = current(ref).cell().bounds().orElseThrow();
              if (!now.equals(bounds)
                  || !platform.world().isLoaded(min(bounds))
                  || !platform.world().isLoaded(max(bounds))) {
                throw new IllegalStateException("cell " + ref.key() + " moved or unloaded");
              }
              return blocks
                  .apply(id)
                  .thenComposeAsync(
                      placed -> {
                        HallService.CellRef latest = current(ref);
                        Gallery next =
                            latest.gallery().withCell(latest.cell().withAnchors(anchors));
                        return hall.save(next);
                      },
                      serverThread)
                  .thenApplyAsync(
                      saved -> {
                        HallService.CellRef changed = current(ref);
                        meta.setProperty("after", fingerprint(changed));
                        meta.setProperty("state", "done");
                        return changed;
                      },
                      serverThread);
            },
            serverThread)
        .thenCompose(changed ->
            writer
                .submit(() -> {
                  if (kind.equals("undo")) {
                    // An undo is no change of its own to undo (one level, as /hof undo).
                    forget(id);
                  } else {
                    writeMeta(id, meta);
                    prune();
                  }
                  return Boolean.TRUE;
                })
                .thenCompose(written ->
                    journal.append(JournalKind.CELL_CLEAR_DONE, player.orElse(null), season, id))
                .thenApply(closed -> changed));
  }

  /** Crash recovery: a change that didn't finish is rolled back from its snapshot. */
  public RecoveryHandler recovery() {
    return this::recover;
  }

  private CompletableFuture<RecoveryOutcome> recover(OpenOperation operation) {
    String id = operation.steps().getFirst().payloadHash();
    Optional<Properties> meta = meta(dir.resolve(id + ".properties"));
    if (meta.isEmpty()) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("cell change " + id + "'s record can't be read"));
    }
    String cell = meta.get().getProperty("cell", "");
    if (!(hall.resolve(cell) instanceof HallService.Resolved.Found(HallService.CellRef found))) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("cell change " + id + "'s cell " + cell + " is gone"));
    }
    byte[] snapshot;
    try {
      snapshot = Files.readAllBytes(dir.resolve(id + ".nbt"));
    } catch (IOException e) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("cell change " + id + "'s snapshot can't be read"));
    }
    return loaded(found)
        .thenComposeAsync(
            ok -> {
              HallService.CellRef now = current(found);
              Bounds bounds = now.cell().bounds().orElseThrow();
              Optional<List<Anchor>> anchors;
              try {
                anchors = anchorsIn(id, now);
              } catch (IOException e) {
                anchors = Optional.empty();
              }
              // Whatever didn't finish, an undo included, is put back as it was before it began.
              platform.world().restore(snapshot, min(bounds));
              List<Anchor> back = anchors.orElse(now.cell().anchors());
              return hall.save(now.gallery().withCell(now.cell().withAnchors(back)));
            },
            serverThread)
        .thenCompose(saved ->
            writer.submit(() -> {
              forget(id);
              return Boolean.TRUE;
            }))
        .thenCompose(forgotten ->
            journal.append(
                JournalKind.CELL_CLEAR_DONE,
                operation.player().orElse(null),
                operation.season(),
                id))
        .thenApply(closed -> {
          LOG.warn("Cell change {} to {} didn't finish, and was put back", id, cell);
          return RecoveryOutcome.finished();
        });
  }

  /**
   * What a cell holds now, for telling whether it changed: its blocks with their states and its
   * anchors. Empty if its chunks aren't loaded. On the server thread.
   */
  public String fingerprint(HallService.CellRef ref) {
    Optional<Bounds> found = ref.cell().bounds();
    if (found.isEmpty()) {
      return "";
    }
    Bounds b = found.get();
    if (!platform.world().isLoaded(min(b)) || !platform.world().isLoaded(max(b))) {
      return "";
    }
    MessageDigest digest = sha256();
    for (Position at : interior(b)) {
      digest.update(platform.world().blockData(at).getBytes(StandardCharsets.UTF_8));
      digest.update((byte) '\n');
    }
    ref.cell().anchors().stream()
        .map(CellLayouts::describe)
        .sorted()
        .forEach(line -> digest.update(line.getBytes(StandardCharsets.UTF_8)));
    return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
  }

  private static String describe(Anchor a) {
    return a.type().id()
        + " "
        + a.at().blockX()
        + " "
        + a.at().blockY()
        + " "
        + a.at().blockZ()
        + " "
        + a.at().yaw()
        + "\n";
  }

  /** Loads the chunks of a cell's bounds, and a block around them for its doorway. */
  CompletableFuture<Void> loaded(HallService.CellRef ref) {
    Optional<Bounds> found = ref.cell().bounds();
    if (found.isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }
    Bounds b = found.get();
    List<CompletableFuture<Void>> chunks = new ArrayList<>();
    for (int x = (b.minX() - 1) >> 4; x <= (b.maxX() + 1) >> 4; x++) {
      for (int z = (b.minZ() - 1) >> 4; z <= (b.maxZ() + 1) >> 4; z++) {
        chunks.add(
            platform.world().loadChunk(Position.of(b.dimension(), x * 16.0, b.minY(), z * 16.0)));
      }
    }
    return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new));
  }

  /** The cell as it is now in the Hall, or as given if it is gone. */
  private HallService.CellRef current(HallService.CellRef ref) {
    return hall.gallery(ref.gallery().id())
        .flatMap(g -> g.cell(ref.cell().id()).map(c -> new HallService.CellRef(g, c)))
        .orElse(ref);
  }

  /** Where a cell's doorway most likely faces when its walls don't say: the gallery's entry. */
  private Optional<Position> towards(HallService.CellRef ref) {
    return hall.galleryEntry(ref.gallery())
        .or(() ->
            hall.hubCentre()
                .map(c ->
                    Position.of(ref.cell().bounds().orElseThrow().dimension(), c[0], 0, c[1])));
  }

  private boolean passable(Position at) {
    return platform.world().block(at).passable();
  }

  private static Position min(Bounds b) {
    return Position.of(b.dimension(), b.minX(), b.minY(), b.minZ());
  }

  private static Position max(Bounds b) {
    return Position.of(b.dimension(), b.maxX(), b.maxY(), b.maxZ());
  }

  /** Every block of a box. */
  static List<Position> interior(Bounds b) {
    List<Position> out = new ArrayList<>();
    for (int x = b.minX(); x <= b.maxX(); x++) {
      for (int y = b.minY(); y <= b.maxY(); y++) {
        for (int z = b.minZ(); z <= b.maxZ(); z++) {
          out.add(Position.of(b.dimension(), x, y, z));
        }
      }
    }
    return out;
  }

  /** A copy of a cell's gallery holding only that cell, to keep its anchors as they were. */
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

  /** The anchors a change's copy of its cell kept, if the copy can be read. */
  private Optional<List<Anchor>> anchorsIn(String id, HallService.CellRef ref) throws IOException {
    Path file = dir.resolve(id + ".yml");
    if (!Files.exists(file)) {
      return Optional.empty();
    }
    ConfigurationNode node = YamlConfigurationLoader.builder().path(file).build().load();
    try {
      return GalleryFiles.read(ref.gallery().id(), node).cell(ref.cell().id()).map(Cell::anchors);
    } catch (GalleryFiles.Invalid e) {
      throw new IOException(e.getMessage(), e);
    }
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

  /** Deletes a change's files. Writer thread. */
  private void forget(String id) throws IOException {
    for (String suffix : List.of(".nbt", ".yml", ".properties")) {
      Files.deleteIfExists(dir.resolve(id + suffix));
    }
  }

  /** Keeps the newest {@link #KEEP} changes. Writer thread. */
  private void prune() throws IOException {
    List<Change> all = changes(Optional.empty());
    for (Change old : all.subList(Math.min(KEEP, all.size()), all.size())) {
      forget(old.id());
    }
  }

  /** Ids that sort by time: the clock's milliseconds, then a counter. */
  private String nextId() {
    return String.format(
        java.util.Locale.ROOT, "%013d-%03d", clock.millis(), counter.getAndIncrement() % 1000);
  }

  private void audited(
      String actor, String action, HallService.CellRef ref, DefaultLayout.Plan plan) {
    audit.record(
        actor,
        action,
        ref.key(),
        "ok",
        (plan.clear() ? "cleared, " : "")
            + plan.anchors().stream().map(a -> a.type().id()).toList()
            + (plan.missed().isEmpty()
                ? ""
                : " missed " + plan.missed().stream().map(AnchorType::id).toList()));
  }

  private static CompletableFuture<Result> done(Result result) {
    return CompletableFuture.completedFuture(result);
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
