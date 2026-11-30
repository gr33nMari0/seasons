// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.player;

import com.petepeterepeat.seasons.core.archive.Archiver;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.guard.ArchiveHold;
import com.petepeterepeat.seasons.core.log.DebugArea;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.port.Scheduler;
import com.petepeterepeat.seasons.core.port.Sessions;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.JournalRecovery;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Joins and leaves: finishes anything a crash left open for the player, then follows their {@link
 * LoginPlan} (archive, the new spawn, their cell), and keeps their record's play time.
 */
public final class LoginService implements Sessions {
  private static final Logger LOG = SeasonsLog.get();

  private final Supplier<Optional<SeasonState>> state;
  private final PlayerStore store;
  private final JournalRecovery recovery;
  private final Archiver archiver;
  private final ArchiveHold hold;
  private final SeasonEntry entry;
  private final Clock clock;
  private final java.util.function.Consumer<PlayerId> settled;
  private final Executor serverThread;
  private final Scheduler scheduler;
  private final java.util.Set<PlayerId> retrying = ConcurrentHashMap.newKeySet();
  private final java.util.Set<PlayerId> waiting = ConcurrentHashMap.newKeySet();
  private @org.jspecify.annotations.Nullable ScheduledTask sweep;
  private @org.jspecify.annotations.Nullable Roster roster;

  /** How long a pending player waits before their archive is tried again (security review H2). */
  public static final Duration RETRY = Duration.ofSeconds(10);

  private final Map<PlayerId, Instant> joinedAt = new ConcurrentHashMap<>();

  public LoginService(
      Supplier<Optional<SeasonState>> state,
      PlayerStore store,
      JournalRecovery recovery,
      Archiver archiver,
      ArchiveHold hold,
      SeasonEntry entry,
      Scheduler scheduler,
      Clock clock,
      java.util.function.Consumer<PlayerId> settled) {
    this.state = state;
    this.settled = settled;
    this.store = store;
    this.recovery = recovery;
    this.archiver = archiver;
    this.hold = hold;
    this.entry = entry;
    this.clock = clock;
    this.serverThread = scheduler::runGlobal;
    this.scheduler = scheduler;
    archiver.onPending(this::retryLater);
  }

  /**
   * A player whose archive didn't go through stays held, and their login plan runs again on the
   * next sweep, until it goes through or they leave (security review H2).
   */
  private void retryLater(PlayerId player) {
    waiting.add(player);
  }

  /** Where the seasons of players without a record come from (questions 408). */
  public void bind(Roster next) {
    this.roster = next;
  }

  /** Every {@link #RETRY}: runs again the login plan of each pending player not already running. */
  public void start() {
    sweep = scheduler.runGlobalRepeating(RETRY, this::retryPending);
  }

  public void stop() {
    ScheduledTask running = sweep;
    if (running != null) {
      running.cancel();
      sweep = null;
    }
  }

  /** Runs again the login plan of each pending player, once each. */
  public void retryPending() {
    for (PlayerId player : List.copyOf(waiting)) {
      waiting.remove(player);
      Optional<PlayerRecord> record = store.find(player);
      if (!hold.isPending(player) || record.isEmpty() || !retrying.add(player)) {
        continue;
      }
      var _ =
          follow(new PlayerRef(player, record.get().lastName()), true)
              .exceptionally(e -> {
                LOG.error("Archiving {} again stopped", player, e);
                return null;
              })
              .whenComplete((done, failure) -> retrying.remove(player));
    }
  }

  /**
   * Holds the player as they join, so they can't drop, hand over or use anything before recovery
   * and catch-up have checked what they carry. {@link #joined} releases them.
   */
  @Override
  public void arriving(PlayerId player) {
    if (state.get().isPresent()) {
      hold.holdArriving(player);
    }
  }

  @Override
  public void joined(PlayerRef player, boolean playedBefore) {
    joinedAt.put(player.id(), clock.instant());
    if (state.get().isEmpty()) {
      // Seasons isn't in use until /season init: nobody gets a record before then.
      hold.releaseArriving(player.id());
      return;
    }
    var _ =
        recovery
            .retry(player.id())
            .exceptionally(e -> 0)
            .thenComposeAsync(finished -> follow(player, playedBefore), serverThread)
            .exceptionally(e -> {
              LOG.error("Login catch-up for {} stopped", player.name(), e);
              return null;
            })
            .whenComplete((done, failure) -> {
              hold.releaseArriving(player.id());
              serverThread.execute(() -> settled.accept(player.id()));
            });
  }

  @Override
  public void left(PlayerId player) {
    hold.releaseArriving(player);
    // Gone: their next login tries again, and holds them meanwhile.
    hold.clearPending(player);
    waiting.remove(player);
    Instant joined = joinedAt.remove(player);
    Optional<SeasonState> current = state.get();
    if (joined == null || current.isEmpty() || !isPlaying(current.get().phase())) {
      return;
    }
    store
        .find(player)
        .ifPresent(record ->
            store.put(
                record.withPlay(
                    current.get().season(),
                    clock.instant(),
                    Duration.between(joined, clock.instant()))));
  }

  /**
   * Marks everyone online as playing the current season, such as right after {@code /season init},
   * when they joined before Seasons was in use.
   */
  public void markPlaying(Collection<PlayerRef> online) {
    Optional<SeasonState> current = state.get();
    if (current.isEmpty() || !isPlaying(current.get().phase())) {
      return;
    }
    for (PlayerRef player : online) {
      store.put(
          store
              .getOrCreate(player.id(), player.name())
              .withName(player.name())
              .withPlay(current.get().season(), clock.instant(), Duration.ZERO));
    }
  }

  /** What a login leads to, once any recovery has run. */
  CompletableFuture<Void> follow(PlayerRef player, boolean playedBefore) {
    Optional<SeasonState> found = state.get();
    if (found.isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }
    SeasonState current = found.get();
    PlayerId id = player.id();
    LoginPlan.Plan plan =
        LoginPlan.decide(
            store.find(id),
            playedBefore,
            current,
            roster == null ? java.util.OptionalInt.empty() : roster.returning(id));
    if (plan instanceof LoginPlan.Plan.Archive archive
        && store.find(id).isEmpty()
        && roster != null
        && roster.returning(id).isEmpty()) {
      // Kept until it goes through: their record, made below, doesn't say they played it.
      var _ =
          roster
              .setReturning(id, archive.season())
              .exceptionally(e -> {
                LOG.error(
                    "Can't note that {} is archived into Season {}",
                    player.name(),
                    archive.season(),
                    e);
                return null;
              });
    }
    SeasonsLog.debug(DebugArea.ARCHIVE, "{} logged in: {}", player.name(), plan);
    PlayerRecord record = store.getOrCreate(id, player.name()).withName(player.name());
    if (isPlaying(current.phase()) && !(plan instanceof LoginPlan.Plan.Archive)) {
      record = record.withPlay(current.season(), clock.instant(), Duration.ZERO);
    }
    store.put(record);
    return switch (plan) {
      case LoginPlan.Plan.Archive archive ->
          archiveAndMove(player.id(), archive)
              .thenApply(outcome -> {
                if (outcome instanceof Archiver.Outcome.Archived) {
                  LOG.info("Archived {} into Season {} at login", player.name(), archive.season());
                }
                return null;
              });
      case LoginPlan.Plan.EnterSeason enter ->
          archiver
              .followUp(id, Archiver.Destination.STAY)
              .thenCompose(done -> entry.enter(id, enter.season()))
              .thenApply(done -> null);
      case LoginPlan.Plan.ToCell cell -> archiver.followUp(id, Archiver.Destination.CELL);
      case LoginPlan.Plan.NewPlayer newPlayer -> {
        if (isPlaying(current.phase()) && current.launchedAt().isPresent()) {
          yield entry.welcome(id, newPlayer.season()).thenApply(done -> null);
        }
        if (isPlaying(current.phase())) {
          entry.takeBaseline(id, newPlayer.season());
        }
        yield CompletableFuture.completedFuture(null);
      }
      case LoginPlan.Plan.Play play -> archiver.followUp(id, Archiver.Destination.STAY);
    };
  }

  /**
   * Archives a player into the season their plan names, then sends them on: to the new spawn if the
   * next season has launched, otherwise to their cell. For logins and {@code /season archive}.
   */
  public CompletableFuture<Archiver.Outcome> archiveAndMove(
      PlayerId id, LoginPlan.Plan.Archive archive) {
    int current = state.get().map(SeasonState::season).orElse(archive.season());
    return archiver
        .archive(id, archive.season(), AuditLog.SEASONS)
        .thenComposeAsync(
            outcome -> {
              boolean archived =
                  outcome instanceof Archiver.Outcome.Archived
                      || outcome instanceof Archiver.Outcome.AlreadyArchived;
              if (!archived) {
                return CompletableFuture.completedFuture(outcome);
              }
              if (roster != null && roster.returning(id).isPresent()) {
                var _ =
                    roster
                        .clearReturning(id)
                        .exceptionally(e -> {
                          LOG.error("Can't clear {}'s season in the roster", id, e);
                          return null;
                        });
              }
              CompletableFuture<?> moved =
                  archive.thenEnter()
                      ? archiver
                          .followUp(id, Archiver.Destination.STAY)
                          .thenCompose(done -> entry.enter(id, current))
                      : archiver.followUp(id, Archiver.Destination.CELL);
              return moved.thenApply(done -> outcome);
            },
            serverThread);
  }

  /** Active, or counting down to the end: the season is still being played. */
  static boolean isPlaying(Phase phase) {
    return phase instanceof Phase.Active || phase instanceof Phase.Countdown;
  }
}
