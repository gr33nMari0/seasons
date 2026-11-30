// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.announce.AdminAlerts;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.DroppedItems;
import com.petepeterepeat.seasons.core.port.DroppedItems.Dropped;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Trading in the hub (M11 plan, H3; questions 388): while {@code hof.exchange} allows it, players
 * drop and pick up items there, and nowhere else in the Hall. Every item a visitor drops is marked
 * with who dropped it. One nobody took goes back to them: when trading stops (the end countdown
 * starts, above all), when it leaves the hub's floor, after five minutes, when its dropper leaves
 * the server, and when a restart finds it. It goes into their inventory, or, if they're away, held
 * or full, onto their vault's Returned page. Server thread only.
 */
public final class Exchange {
  private static final Logger LOG = SeasonsLog.get();
  private static final Duration SWEEP = Duration.ofSeconds(1);

  /** How long an item lies before it goes back, as long as a dropped item lasts in the game. */
  static final Duration LIES = Duration.ofMinutes(5);

  /** The most hub chunks loaded to look for items left there as trading stops. */
  private static final int MAX_CHUNKS = 1024;

  /** Puts an item on a player's Returned page under a reference, once. */
  @FunctionalInterface
  public interface Returns {
    CompletableFuture<Void> put(PlayerId player, NeutralItem item, String why, String ref);
  }

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService halls;
  private final Supplier<Optional<SeasonState>> state;
  private final Predicate<PlayerId> held;
  private final Returns returns;
  private final AuditLog audit;
  private final AdminAlerts alerts;

  /** Items on their way to a Returned page, which nobody may pick up. */
  private final Set<UUID> returning = new HashSet<>();

  private boolean wasOpen;
  private @Nullable ScheduledTask sweeper;

  public Exchange(
      Platform platform,
      ConfigHolder config,
      HallService halls,
      Supplier<Optional<SeasonState>> state,
      Predicate<PlayerId> held,
      Returns returns,
      AuditLog audit,
      AdminAlerts alerts) {
    this.platform = platform;
    this.config = config;
    this.halls = halls;
    this.state = state;
    this.held = held;
    this.returns = returns;
    this.audit = audit;
    this.alerts = alerts;
  }

  public void start() {
    sweeper = platform.scheduler().runGlobalRepeating(SWEEP, this::sweep);
  }

  public void stop() {
    if (sweeper != null) {
      sweeper.cancel();
      sweeper = null;
    }
  }

  /** Whether players may trade now: by the setting, and only while a season is being played. */
  public boolean open() {
    Optional<SeasonState> now = state.get();
    if (now.isEmpty() || !(now.get().phase() instanceof Phase.Active active)) {
      return false;
    }
    return switch (config.get().config().hof().exchange()) {
      case NEVER -> false;
      case ALWAYS -> true;
      case AFTER_HOMECOMING -> active.stage() == Stage.OPEN;
    };
  }

  /** Whether an item may be dropped or picked up at a position: on the hub's floor, while open. */
  public boolean allows(Position at) {
    return open() && onFloor(at);
  }

  private boolean onFloor(Position at) {
    return halls.layout().inHub(at)
        && halls.galleries().stream().noneMatch(gallery -> gallery.contains(at));
  }

  /** A player is leaving the server: what they dropped and nobody took goes back to them. */
  public void leaving(PlayerId player) {
    for (Dropped item : platform.droppedItems().all()) {
      if (item.by().equals(player)) {
        giveBack(item, "its owner left");
      }
    }
  }

  /** Once a second: whatever may not lie where it is goes back to whoever dropped it. */
  void sweep() {
    boolean open = open();
    if (wasOpen && !open) {
      loadHub();
    }
    wasOpen = open;
    for (Dropped item : platform.droppedItems().all()) {
      if (returning.contains(item.id())) {
        continue;
      }
      if (!open) {
        giveBack(item, "trading in the hub is closed");
      } else if (!onFloor(item.at())) {
        giveBack(item, "it left the hub's floor");
      } else if (!item.fresh()) {
        giveBack(item, "the server restarted or its chunk unloaded");
      } else if (item.lying().compareTo(LIES) >= 0) {
        giveBack(item, "nobody picked it up");
      }
    }
  }

  /**
   * As trading stops, the hub's chunks are loaded, so what lies in one far from anyone is found.
   */
  private void loadHub() {
    Optional<Bounds> hub = halls.layout().hub();
    if (hub.isEmpty()) {
      return;
    }
    Bounds box = hub.get();
    int across = (box.maxX() >> 4) - (box.minX() >> 4) + 1;
    int along = (box.maxZ() >> 4) - (box.minZ() >> 4) + 1;
    if ((long) across * along > MAX_CHUNKS) {
      return;
    }
    for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
      for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
        var _ =
            platform
                .world()
                .loadChunk(Position.of(box.dimension(), x * 16.0, box.minY(), z * 16.0));
      }
    }
  }

  /**
   * Gives an item back to whoever dropped it. Into their inventory, the item leaves the floor in
   * the same tick. Onto their Returned page, it is written there first, under the item's own id so
   * a second time adds nothing, and leaves the floor once it is.
   */
  private void giveBack(Dropped item, String why) {
    PlayerId by = item.by();
    DroppedItems floor = platform.droppedItems();
    boolean here = platform.players().find(by).isPresent() && !held.test(by);
    // One read back from the world may be on the Returned page already, from before a crash: only
    // that way, under its own id, does it go back no more than once.
    if (item.fresh() && here && playing() && platform.inventories().fits(by, item.item())) {
      Optional<NeutralItem> taken = floor.take(item.id());
      if (taken.isEmpty()) {
        return;
      }
      if (platform.inventories().give(by, taken.get())) {
        record(by, "given back", why);
        platform.players().sendMessage(by, config.get().messages().get("hof.exchange.back"));
        return;
      }
      // It fitted a moment ago, in this tick; on the Returned page rather than nowhere.
      put(by, taken.get(), item.id(), why);
      return;
    }
    if (!returning.add(item.id())) {
      return;
    }
    floor.lock(item.id());
    if (platform.players().find(by).isPresent()) {
      // What they carry on disk no longer has it, so a crash after this can't give it twice.
      platform.players().saveData(by);
    }
    var _ =
        returns
            .put(by, item.item(), "left on the hub's floor: " + why, ref(item.id()))
            .whenCompleteAsync(
                (done, failure) -> {
                  returning.remove(item.id());
                  if (failure != null) {
                    LOG.error(
                        "Can't put an item left in the hub on {}'s Returned page", by, failure);
                    return;
                  }
                  var _ = floor.take(item.id());
                  returned(by, why);
                },
                platform.scheduler()::runGlobal);
  }

  /**
   * An item a closing menu had no room for, which may not fall in the Hall: onto the Returned page.
   *
   * @param settled told whether it got there; until it is, the item lies locked where it fell
   * @return false if Seasons doesn't take it
   */
  public boolean overflow(PlayerId by, NeutralItem item, Consumer<Boolean> settled) {
    // Never during an archive, which has the item already, nor outside play, which would skip one.
    if (held.test(by) || !playing() || platform.inventories().isArchived(item)) {
      return false;
    }
    platform.players().saveData(by);
    var _ =
        returns
            .put(by, item, "in the Hall: a closing menu had no room for it", ref(UUID.randomUUID()))
            .whenCompleteAsync(
                (done, failure) -> {
                  if (failure != null) {
                    LOG.error(
                        "Can't put an item on {}'s Returned page; it lies there", by, failure);
                  } else {
                    returned(by, "a closing menu had no room for it");
                  }
                  settled.accept(failure == null);
                },
                platform.scheduler()::runGlobal);
    return true;
  }

  private void put(PlayerId by, NeutralItem item, UUID id, String why) {
    platform.players().saveData(by);
    var _ =
        returns
            .put(by, item, "in the Hall: " + why, ref(id))
            .whenCompleteAsync(
                (done, failure) -> {
                  if (failure != null) {
                    LOG.error(
                        "Can't put an item left in the hub on {}'s Returned page", by, failure);
                    return;
                  }
                  returned(by, why);
                },
                platform.scheduler()::runGlobal);
  }

  private void returned(PlayerId by, String why) {
    record(by, "put on the Returned page", why);
    alerts.alert(
        "alerts.exchange-returned",
        "name",
        platform.players().knownName(by).orElse(by.toString()),
        "why",
        why);
    if (platform.players().find(by).isPresent()) {
      platform.players().sendMessage(by, config.get().messages().get("hof.exchange.returned"));
    }
  }

  /**
   * While archiving or between seasons nothing goes into an inventory: it would skip the archive.
   */
  private boolean playing() {
    return state
        .get()
        .map(s -> s.phase() instanceof Phase.Active || s.phase() instanceof Phase.Countdown)
        .orElse(false);
  }

  private void record(PlayerId by, String outcome, String why) {
    audit.record(AuditLog.SEASONS, "exchange", by.toString(), outcome, why);
  }

  private static String ref(UUID item) {
    return "exchange-" + item;
  }
}
