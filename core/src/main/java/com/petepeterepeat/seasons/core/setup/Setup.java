// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.slf4j.Logger;

/**
 * The Setup phase and its checkpoints (M11 plan, S1 and S2; questions 398 to 400): while a server
 * is being set up nothing is archived or launched and no zone is in force, and Seasons' files, and
 * the blocks Seasons itself changed, can be put back as they were at a checkpoint. Server thread,
 * with files on the writer thread.
 */
public final class Setup {
  private static final Logger LOG = SeasonsLog.get();

  /** How long the last checkpoint is kept once setup is finished. */
  static final Duration KEPT = Duration.ofDays(30);

  /** The most checkpoints kept; the oldest but the first goes. */
  private static final int MAX = 20;

  private final Platform platform;
  private final SerialWriter writer;
  private final Clock clock;
  private final Path file;
  private final Checkpoints checkpoints;
  private final BlockLog blocks;
  private final Executor serverThread;
  private SetupState state = SetupState.already();

  /** What putting a checkpoint back touches beside its files, connected at startup. */
  public interface World {
    /** Why a rollback is refused now, as a message key; empty if it isn't. */
    Optional<String> refusal();

    /** Undoes an import; completes with why it couldn't, if it couldn't. */
    CompletableFuture<Optional<String>> undoImport(String gallery, String actor);

    /** Takes down every display in the Hall, before the files that say what they are go. */
    void clearDisplays();

    /** Reads the files again and draws what they say; completes with what is wrong, if anything. */
    CompletableFuture<Optional<String>> reload();
  }

  private Optional<World> world = Optional.empty();

  /**
   * @param folder {@code <world>/seasons}
   * @param config {@code plugins/Seasons}
   */
  public Setup(Platform platform, SerialWriter writer, Clock clock, Path folder, Path config) {
    this.platform = platform;
    this.writer = writer;
    this.clock = clock;
    this.file = folder.resolve("setup.json");
    this.checkpoints = new Checkpoints(folder, config);
    this.serverThread = platform.scheduler()::runGlobal;
    this.blocks =
        new BlockLog(
            platform,
            writer,
            () -> state.setup() && !state.checkpoints().isEmpty(),
            () -> checkpoints.blocks(state.checkpoints().getLast().name()));
  }

  public void bind(World next) {
    this.world = Optional.of(next);
  }

  /**
   * Reads setup.json; without one, a server that has never recorded a season starts in Setup and
   * any other is set up already.
   *
   * @param offered whether a fresh server starts in Setup at all: not on a scenario server
   */
  public void start(boolean offered, boolean recorded) {
    if (Files.exists(file)) {
      try {
        state = SetupState.decode(Files.readString(file, UTF_8));
      } catch (IOException | RuntimeException e) {
        LOG.error("Can't read setup.json; taking the server as set up", e);
      }
      prune();
      return;
    }
    state = offered && !recorded ? SetupState.fresh() : SetupState.already();
    if (offered) {
      save();
    }
  }

  /** Once the last checkpoint is old and setup long finished, it goes. */
  private void prune() {
    if (state.setup()
        || state.finishedAt().isEmpty()
        || state.checkpoints().isEmpty()
        || clock.instant().isBefore(state.finishedAt().get().plus(KEPT))) {
      return;
    }
    List<SetupState.Checkpoint> gone = state.checkpoints();
    update(state.withCheckpoints(List.of()));
    remove(gone);
  }

  public SetupState state() {
    return state;
  }

  /** Whether the server is in Setup. */
  public boolean active() {
    return state.setup();
  }

  /** Whether no zone is in force because the server is in Setup. */
  public boolean zonesPaused() {
    return state.setup() && !state.enforce();
  }

  /** The blocks Seasons changes, recorded for a rollback. */
  public BlockLog blocks() {
    return blocks;
  }

  void update(SetupState next) {
    state = next;
    save();
  }

  private void save() {
    String json = state.encode();
    var _ =
        writer
            .submit(() -> {
              Files.createDirectories(file.getParent());
              AtomicFiles.write(file, json.getBytes(UTF_8));
              return Boolean.TRUE;
            })
            .exceptionally(failure -> {
              LOG.error("Can't write setup.json", failure);
              return Boolean.FALSE;
            });
  }

  // Checkpoints

  /** Takes a checkpoint, replacing one of the same name; completes on the server thread. */
  public CompletableFuture<Void> checkpoint(String name) {
    return writer
        .submit(() -> {
          checkpoints.take(name);
          return Boolean.TRUE;
        })
        .thenAcceptAsync(
            taken -> {
              List<SetupState.Checkpoint> next = new ArrayList<>(state.checkpoints());
              next.removeIf(c -> c.name().equals(name));
              next.add(new SetupState.Checkpoint(name, clock.instant(), List.of()));
              List<SetupState.Checkpoint> gone = new ArrayList<>();
              while (next.size() > MAX) {
                gone.add(next.remove(1));
              }
              update(state.withCheckpoints(next));
              remove(gone);
            },
            serverThread);
  }

  private void remove(List<SetupState.Checkpoint> gone) {
    var _ =
        writer
            .submit(() -> {
              for (SetupState.Checkpoint c : gone) {
                checkpoints.remove(c.name());
              }
              return Boolean.TRUE;
            })
            .exceptionally(failure -> {
              LOG.warn("Can't remove an old setup checkpoint", failure);
              return Boolean.FALSE;
            });
  }

  /** What a rollback would do, or why it can't. */
  public record Plan(
      SetupState.Checkpoint to,
      List<String> files,
      List<BlockLog.Change> blocks,
      List<Position> touched,
      List<String> imports) {
    /** Whether a player changed a block Seasons would put back. */
    public boolean conflicts() {
      return !touched.isEmpty();
    }
  }

  /** Works out what putting a checkpoint back would change; completes on the server thread. */
  public CompletableFuture<Plan> plan(SetupState.Checkpoint to) {
    List<Path> logs = new ArrayList<>();
    boolean since = false;
    for (SetupState.Checkpoint c : state.checkpoints()) {
      since = since || c.name().equals(to.name());
      if (since) {
        logs.add(checkpoints.blocks(c.name()));
      }
    }
    record Read(List<String> files, List<BlockLog.Change> blocks) {}
    return writer
        .submit(() -> new Read(checkpoints.changes(to.name()), BlockLog.read(logs)))
        .thenComposeAsync(
            read ->
                loaded(read.blocks())
                    .thenApplyAsync(
                        done -> {
                          List<Position> touched = new ArrayList<>();
                          for (BlockLog.Change change : read.blocks()) {
                            String now = platform.world().blockData(change.at());
                            boolean ours =
                                now.equals(change.after()) || now.equals(change.before());
                            if (!ours || holds(change.at())) {
                              touched.add(change.at());
                            }
                          }
                          return new Plan(to, read.files(), read.blocks(), touched, to.imports());
                        },
                        serverThread),
            serverThread);
  }

  /** Whether a block has something in it, which putting another block there would lose. */
  private boolean holds(Position at) {
    return platform
        .inventories()
        .container(at)
        .map(items -> items.stream().anyMatch(Optional::isPresent))
        .orElse(false);
  }

  private CompletableFuture<Void> loaded(List<BlockLog.Change> changes) {
    Map<Long, Position> chunks = new LinkedHashMap<>();
    for (BlockLog.Change change : changes) {
      long key =
          ((long) (change.at().blockX() >> 4) << 32) ^ ((change.at().blockZ() >> 4) & 0xffffffffL);
      chunks.putIfAbsent(key, change.at());
    }
    return CompletableFuture.allOf(
        chunks.values().stream()
            .map(at -> platform.world().loadChunk(at))
            .toArray(CompletableFuture[]::new));
  }

  /**
   * Puts a checkpoint back: imports undone, then the blocks, then the files, then everything read
   * and drawn again. A checkpoint of how things are now is taken first. Completes on the server
   * thread with what went wrong, if anything did.
   */
  public CompletableFuture<Optional<String>> rollback(Plan plan, String actor) {
    World around = world.orElseThrow();
    return undoImports(around, plan.imports(), actor)
        .thenComposeAsync(
            stopped -> {
              if (stopped.isPresent()) {
                return CompletableFuture.completedFuture(stopped);
              }
              List<SetupState.Checkpoint> kept = new ArrayList<>();
              for (SetupState.Checkpoint c : state.checkpoints()) {
                kept.add(c);
                if (c.name().equals(plan.to().name())) {
                  break;
                }
              }
              List<SetupState.Checkpoint> later = new ArrayList<>(state.checkpoints());
              later.removeAll(kept);
              return writer
                  .submit(() -> {
                    checkpoints.take(BEFORE);
                    return Boolean.TRUE;
                  })
                  .thenComposeAsync(
                      taken -> {
                        around.clearDisplays();
                        for (BlockLog.Change change : plan.blocks()) {
                          platform.world().setBlockData(change.at(), change.before());
                        }
                        return writer.submit(() -> {
                          checkpoints.restore(plan.to().name());
                          Files.deleteIfExists(checkpoints.blocks(plan.to().name()));
                          return Boolean.TRUE;
                        });
                      },
                      serverThread)
                  .thenComposeAsync(
                      restored -> {
                        update(withoutStepsFrom(plan.to().name()).withCheckpoints(kept));
                        remove(later);
                        return around.reload();
                      },
                      serverThread);
            },
            serverThread)
        .exceptionally(failure -> {
          LOG.error("A setup rollback failed", failure);
          return Optional.of(String.valueOf(failure.getMessage()));
        });
  }

  /** The checkpoint of how things were just before a rollback, kept apart from the rest. */
  static final String BEFORE = "before-rollback";

  private CompletableFuture<Optional<String>> undoImports(
      World around, List<String> galleries, String actor) {
    CompletableFuture<Optional<String>> all = CompletableFuture.completedFuture(Optional.empty());
    for (String gallery : galleries) {
      all =
          all.thenComposeAsync(
              stopped ->
                  stopped.isPresent()
                      ? CompletableFuture.completedFuture(stopped)
                      : around
                          .undoImport(gallery, actor)
                          .thenApplyAsync(
                              why -> {
                                if (why.isEmpty()) {
                                  update(state.withoutImport(gallery));
                                }
                                return why;
                              },
                              serverThread),
              serverThread);
    }
    return all;
  }

  /** The state with the wizard back at the step a checkpoint was taken at, if it was one. */
  private SetupState withoutStepsFrom(String name) {
    Optional<SetupWizard.Step> step = SetupWizard.Step.of(name);
    if (step.isEmpty()) {
      return state;
    }
    SetupState next = state;
    Map<String, String> steps = new LinkedHashMap<>();
    next.steps()
        .forEach((id, how) -> {
          if (SetupWizard.Step.of(id).map(s -> s.number() < step.get().number()).orElse(false)) {
            steps.put(id, how);
          }
        });
    return new SetupState(
        next.setup(),
        next.enforce(),
        steps,
        next.answers(),
        next.finishedAt(),
        next.hinted(),
        next.checkpoints());
  }

  /** Why a rollback is refused now, as a message key. */
  public Optional<String> refusal() {
    return world.flatMap(World::refusal);
  }

  /** An import finished, which a rollback to an earlier checkpoint undoes. */
  public void imported(String gallery) {
    update(state.withImport(gallery));
  }

  /** An import was undone. */
  public void importUndone(String gallery) {
    update(state.withoutImport(gallery));
  }

  /** Setup is finished: only the last checkpoint is kept, for a while. */
  void finish() {
    List<SetupState.Checkpoint> all = state.checkpoints();
    List<SetupState.Checkpoint> last = all.isEmpty() ? List.of() : List.of(all.getLast());
    List<SetupState.Checkpoint> gone = new ArrayList<>(all);
    gone.removeAll(last);
    update(state.finished(clock.instant()).withCheckpoints(last));
    remove(gone);
  }

  void reopen() {
    update(state.reopened());
  }

  /** Whether an admin of a server set up before 1.6 is still to be told of the checklist; once. */
  public boolean takeHint(PlayerId player) {
    if (state.setup() || state.hinted() || state.finishedAt().isPresent()) {
      return false;
    }
    update(state.withHinted());
    return true;
  }
}
