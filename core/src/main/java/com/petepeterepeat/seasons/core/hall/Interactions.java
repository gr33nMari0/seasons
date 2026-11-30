// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig.Hof.Place;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The Hall's interaction policy (M11 plan, H3; questions 387): which harmless things visitors may
 * use, where. Deny by default stays the rule; this is its configurable exception, and it never
 * covers anything that moves an item or sets a respawn point. Server thread only.
 */
public final class Interactions {
  /** The kinds of harmless interaction, as {@code hof.interactions} names them. */
  public enum Kind {
    SOUND,
    RIDE,
    READ,
    REDSTONE,
    DOORS,
    SIT,
    CRAFT
  }

  static final String LECTERN = "lectern";
  static final String NOTE_BLOCK = "note_block";
  private static final Set<String> CRAFT = Set.of("crafting_table", "stonecutter", "loom");

  private final ConfigHolder config;
  private final HallService halls;

  public Interactions(ConfigHolder config, HallService halls) {
    this.config = config;
    this.halls = halls;
  }

  /** The kind right-clicking a block is, if it is one a visitor may be let do. */
  static Optional<Kind> ofBlock(String type) {
    String path = path(type);
    if (path.equals("bell")) {
      return Optional.of(Kind.SOUND);
    }
    if (path.equals(LECTERN)) {
      return Optional.of(Kind.READ);
    }
    if (path.equals("lever") || path.endsWith("_button")) {
      return Optional.of(Kind.REDSTONE);
    }
    if (CRAFT.contains(path)) {
      return Optional.of(Kind.CRAFT);
    }
    boolean door =
        path.endsWith("_door") || path.endsWith("_trapdoor") || path.endsWith("_fence_gate");
    // An iron door or trapdoor doesn't open by hand.
    return door && !path.startsWith("iron_") ? Optional.of(Kind.DOORS) : Optional.empty();
  }

  /** Whether an entity is one a visitor may be let ride: an empty boat, raft or minecart. */
  static boolean rideable(String type) {
    String path = path(type);
    boolean boat = path.endsWith("_boat") || path.endsWith("_raft");
    return path.equals("minecart") || (boat && !path.contains("chest"));
  }

  /** Whether a visitor may do a kind of thing where something is. */
  public boolean allows(PlayerId player, Kind kind, Position at) {
    Optional<Place> place = place(player, at);
    return place.isPresent() && places(kind).contains(place.get());
  }

  /** Where in the Hall something is, for a player; empty outside it. */
  Optional<Place> place(PlayerId player, Position at) {
    for (Gallery gallery : halls.galleries()) {
      if (!gallery.contains(at)) {
        continue;
      }
      if (gallery.kind() == Gallery.Kind.MUSEUM) {
        return Optional.of(Place.MUSEUM);
      }
      Optional<Cell> cell = gallery.cellAt(at);
      if (gallery.kind() != Gallery.Kind.SEASON || cell.isEmpty()) {
        return Optional.of(Place.HALLWAYS);
      }
      Optional<PlayerId> owner = cell.get().owner(gallery.season());
      if (owner.equals(Optional.of(player))) {
        return Optional.of(Place.OWN_CELL);
      }
      HallService.CellRef ref = new HallService.CellRef(gallery, cell.get());
      boolean open = owner.map(o -> halls.canDecorate(o, ref)).orElse(false);
      return Optional.of(open ? Place.OTHERS_CELLS : Place.LOCKED_CELLS);
    }
    return halls.inHall(at) ? Optional.of(Place.HUB) : Optional.empty();
  }

  private List<Place> places(Kind kind) {
    var policy = config.get().config().hof().interactions();
    return switch (kind) {
      case SOUND -> policy.sound();
      case RIDE -> policy.ride();
      case READ -> policy.read();
      case REDSTONE -> policy.redstone();
      case DOORS -> policy.doors();
      case SIT -> policy.sit();
      case CRAFT -> policy.craft();
    };
  }

  private static String path(String id) {
    int colon = id.indexOf(':');
    return colon < 0 ? id : id.substring(colon + 1);
  }
}
