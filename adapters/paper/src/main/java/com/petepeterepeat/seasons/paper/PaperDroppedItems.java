// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.port.DroppedItems;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PlayerId;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Items dropped in the hub to trade, marked {@code seasons:exchange} with who dropped them (M11
 * plan, H3). They never merge, despawn, burn or go into a hopper, so each stays its dropper's until
 * a player picks it up or Seasons gives it back.
 */
final class PaperDroppedItems implements DroppedItems, Listener {
  private static final int TICK_MILLIS = 50;

  private final Server server;
  private final PaperItemCodec codec;
  private final NamespacedKey key;

  /** Every marked item that is loaded, as far as is known. */
  private final Set<UUID> known = new LinkedHashSet<>();

  /** Those dropped since they were last loaded. */
  private final Set<UUID> fresh = new LinkedHashSet<>();

  PaperDroppedItems(Server server, PaperItemCodec codec, NamespacedKey key) {
    this.server = server;
    this.codec = codec;
    this.key = key;
  }

  /** Marks an item a player just dropped. */
  void mark(Item item, Player player) {
    item.getPersistentDataContainer()
        .set(key, PersistentDataType.STRING, player.getUniqueId().toString());
    item.setUnlimitedLifetime(true);
    item.setInvulnerable(true);
    item.setCanMobPickup(false);
    known.add(item.getUniqueId());
    fresh.add(item.getUniqueId());
  }

  /** Finds marked items already loaded, such as after the scenario reset or a reload. */
  void find() {
    for (World world : server.getWorlds()) {
      world.getEntitiesByClass(Item.class).forEach(this::note);
    }
  }

  private void note(Entity entity) {
    if (entity instanceof Item item && by(item).isPresent()) {
      known.add(item.getUniqueId());
    }
  }

  private Optional<PlayerId> by(Item item) {
    String value = item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    if (value == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(new PlayerId(UUID.fromString(value)));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  @Override
  public List<Dropped> all() {
    List<Dropped> found = new ArrayList<>();
    for (UUID id : List.copyOf(known)) {
      if (!(server.getEntity(id) instanceof Item item) || !item.isValid()) {
        known.remove(id);
        fresh.remove(id);
        continue;
      }
      by(item)
          .ifPresent(player ->
              found.add(
                  new Dropped(
                      id,
                      player,
                      codec.encode(item.getItemStack()).orElseThrow(),
                      PaperPositions.toPosition(item.getLocation()),
                      fresh.contains(id),
                      Duration.ofMillis((long) item.getTicksLived() * TICK_MILLIS))));
    }
    return found;
  }

  @Override
  public Optional<NeutralItem> take(UUID id) {
    known.remove(id);
    fresh.remove(id);
    if (!(server.getEntity(id) instanceof Item item) || !item.isValid()) {
      return Optional.empty();
    }
    Optional<NeutralItem> taken = codec.encode(item.getItemStack());
    item.remove();
    return taken;
  }

  @Override
  public void lock(UUID id) {
    if (server.getEntity(id) instanceof Item item) {
      item.setCanPlayerPickup(false);
    }
  }

  /** A marked item never joins another stack, which would lose who dropped which. */
  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void onMerge(ItemMergeEvent event) {
    if (by(event.getEntity()).isPresent() || by(event.getTarget()).isPresent()) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  void onLoad(EntitiesLoadEvent event) {
    event.getEntities().forEach(this::note);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  void onUnload(EntitiesUnloadEvent event) {
    for (Entity entity : event.getEntities()) {
      known.remove(entity.getUniqueId());
      fresh.remove(entity.getUniqueId());
    }
  }
}
