// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.port.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The {@code auto} default layout (1.8.2): where a cell's anchors go, worked out from its bounds
 * and the side its doorway is on, at any size. Every anchor but the gate. The figure stands on the
 * cell's centre line two-thirds of the way back, facing the doorway; the plaque floats on the same
 * line at the back, above the figure's head where the cell is tall enough, so it is read from the
 * doorway and never hides the figure; the archive (a barrel) and a trophy (on a pedestal) stand
 * either side of the figure, mirrored; the entry is just inside the doorway. There is a clear path
 * from the entry to each of them. Pure: what the world holds comes in as predicates.
 */
public final class DefaultLayout {
  /** The block an archive anchor is placed on in a laid-out cell. */
  public static final String ARCHIVE_BLOCK = "minecraft:barrel[facing=up]";

  /** The block a trophy stands on in a laid-out cell. */
  public static final String PEDESTAL_BLOCK = "minecraft:polished_andesite";

  /** The anchors a layout places, in the order it places them. */
  public static final List<AnchorType> TYPES =
      List.of(
          AnchorType.FIGURE,
          AnchorType.PLAQUE,
          AnchorType.ARCHIVE,
          AnchorType.TROPHY,
          AnchorType.ENTRY);

  /** The least a cell's interior may measure across, from front to back, and up. */
  public static final int MIN_SIZE = 3;

  private DefaultLayout() {}

  /**
   * What laying a cell out does.
   *
   * @param clear whether its interior is cleared to air first
   * @param blocks the blocks set, after any clearing, as block data
   * @param anchors the anchors added
   * @param missed the anchors it couldn't place, such as an archive in an owned cell with no block
   *     where it would go
   */
  public record Plan(
      boolean clear, Map<Position, String> blocks, List<Anchor> anchors, List<AnchorType> missed) {
    public Plan {
      blocks = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
      anchors = List.copyOf(anchors);
      missed = List.copyOf(missed);
    }

    /** Whether laying out changes any block. */
    public boolean changesBlocks() {
      return clear || !blocks.isEmpty();
    }

    /** Whether there is nothing to do. */
    public boolean empty() {
      return !changesBlocks() && anchors.isEmpty();
    }
  }

  /** Why a cell can't be laid out. */
  public sealed interface Outcome {
    record Planned(Plan plan) implements Outcome {}

    /** Narrower, shallower or lower than {@link #MIN_SIZE}. */
    record TooSmall(int across, int deep, int high) implements Outcome {}
  }

  /**
   * Plans a cell's layout.
   *
   * @param bounds the cell's interior
   * @param door the side of the cell its doorway is on
   * @param existing the anchors it has; any type among {@link #TYPES} it has stays where it is
   * @param mayBuild whether blocks may be placed: only in a cell nobody has ever owned
   * @param clear whether the interior is cleared first: a cell nobody has ever owned, with none of
   *     the layout's anchors
   * @param passable whether a player could stand in a block, as the cell is now
   */
  public static Outcome plan(
      Bounds bounds,
      PlaqueFit.Facing door,
      List<Anchor> existing,
      boolean mayBuild,
      boolean clear,
      Predicate<Position> passable) {
    Frame frame = new Frame(bounds, door);
    if (frame.across < MIN_SIZE || frame.deep < MIN_SIZE || frame.high < MIN_SIZE) {
      return new Outcome.TooSmall(frame.across, frame.deep, frame.high);
    }
    boolean clearing = clear && mayBuild;
    Predicate<Position> open = clearing ? at -> true : passable;
    Set<AnchorType> has = EnumSet.noneOf(AnchorType.class);
    List<Position> taken = new ArrayList<>();
    for (Anchor anchor : existing) {
      has.add(anchor.type());
      taken.add(block(anchor.at()));
    }
    int centre = (frame.across - 1) / 2;
    int figureRow = Math.min(frame.deep - 1, Math.max(1, Math.round((frame.deep - 1) * 2f / 3f)));
    int back = frame.deep - 1;
    int side = frame.across >= 5 ? 2 : 1;
    int plaqueUp = Math.max(0, Math.min(2, frame.high - 4));
    float facingOut = door.yaw();
    float facingIn = wrap(door.yaw() + 180f);

    Map<Position, String> blocks = new LinkedHashMap<>();
    List<Anchor> added = new ArrayList<>();
    List<AnchorType> missed = new ArrayList<>();
    for (AnchorType type : TYPES) {
      if (has.contains(type)) {
        continue;
      }
      switch (type) {
        case FIGURE -> {
          Optional<Position> spot =
              standing(frame, centre, figureRow, 0, open, taken, true)
                  .filter(at -> !blocks.containsKey(at));
          spot.ifPresentOrElse(
              at -> {
                added.add(Anchor.of(AnchorType.FIGURE, withYaw(at, facingOut)));
                taken.add(at);
              },
              () -> missed.add(type));
        }
        case PLAQUE -> {
          Position at = frame.at(centre, back, plaqueUp);
          if (taken.contains(at) || (!clearing && !passable.test(at))) {
            Optional<Position> spot = standing(frame, centre, back, plaqueUp, open, taken, false);
            if (spot.isEmpty()) {
              missed.add(type);
              continue;
            }
            at = spot.get();
          }
          added.add(
              Anchor.of(AnchorType.PLAQUE, withYaw(at, facingOut)).withFacing(Optional.of(door)));
          taken.add(at);
        }
        case ARCHIVE -> {
          Position at = frame.at(centre - side, figureRow, 0);
          if (taken.contains(at)) {
            missed.add(type);
          } else if (clearing || (mayBuild && passable.test(at))) {
            blocks.put(at, ARCHIVE_BLOCK);
            added.add(Anchor.of(AnchorType.ARCHIVE, at));
            taken.add(at);
          } else if (!passable.test(at)) {
            // A block is already there, such as a chest a builder placed: it opens the archive.
            added.add(Anchor.of(AnchorType.ARCHIVE, at));
            taken.add(at);
          } else {
            missed.add(type);
          }
        }
        case TROPHY -> {
          Position pedestal = frame.at(centre + side, figureRow, 0);
          Position at = frame.at(centre + side, figureRow, 1);
          if (taken.contains(at) || taken.contains(pedestal)) {
            missed.add(type);
          } else if (clearing || (mayBuild && passable.test(pedestal) && passable.test(at))) {
            blocks.put(pedestal, PEDESTAL_BLOCK);
            added.add(Anchor.of(AnchorType.TROPHY, withYaw(at, facingOut)));
            taken.add(at);
            taken.add(pedestal);
          } else if (passable.test(at)) {
            // Without a pedestal the trophy floats where it would have stood.
            added.add(Anchor.of(AnchorType.TROPHY, withYaw(at, facingOut)));
            taken.add(at);
          } else {
            missed.add(type);
          }
        }
        case ENTRY -> {
          Optional<Position> spot =
              standing(frame, centre, 0, 0, open, taken, true)
                  .filter(at -> !blocks.containsKey(at));
          spot.ifPresentOrElse(
              at -> {
                added.add(Anchor.of(AnchorType.ENTRY, withYaw(at, facingIn)));
                taken.add(at);
              },
              () -> missed.add(type));
        }
        default -> {}
      }
    }
    return new Outcome.Planned(new Plan(clearing, blocks, added, missed));
  }

  /**
   * The side of a cell its doorway is on: a gate's side if it has one; else the side whose face,
   * just outside the bounds, has the most openings a player could walk through (two blocks high at
   * floor level); else the side facing {@code towards}, such as the gallery's entry.
   */
  public static PlaqueFit.Facing door(
      Bounds bounds,
      Optional<Bounds> gate,
      Optional<Position> towards,
      Predicate<Position> passable) {
    if (gate.isPresent()) {
      Optional<PlaqueFit.Facing> side = sideOf(bounds, gate.get());
      if (side.isPresent()) {
        return side.get();
      }
    }
    PlaqueFit.Facing best = null;
    int most = 0;
    for (PlaqueFit.Facing side : PlaqueFit.Facing.SIDES) {
      int openings = 0;
      for (Position at : face(bounds, side)) {
        Position above = offset(at, 0, 1, 0);
        if (passable.test(at) && passable.test(above)) {
          openings++;
        }
      }
      if (openings > most) {
        most = openings;
        best = side;
      }
    }
    if (best != null) {
      return best;
    }
    if (towards.isPresent()) {
      double cx = (bounds.minX() + bounds.maxX() + 1) / 2.0;
      double cz = (bounds.minZ() + bounds.maxZ() + 1) / 2.0;
      double dx = towards.get().x() - cx;
      double dz = towards.get().z() - cz;
      if (Math.abs(dx) >= Math.abs(dz)) {
        return dx >= 0 ? PlaqueFit.Facing.EAST : PlaqueFit.Facing.WEST;
      }
      return dz >= 0 ? PlaqueFit.Facing.SOUTH : PlaqueFit.Facing.NORTH;
    }
    return PlaqueFit.Facing.NORTH;
  }

  /** The side of a cell a gate plane stands on, if it is in or just outside one of its faces. */
  static Optional<PlaqueFit.Facing> sideOf(Bounds cell, Bounds gate) {
    if (gate.minZ() == gate.maxZ()) {
      if (gate.minZ() <= cell.minZ()) {
        return Optional.of(PlaqueFit.Facing.NORTH);
      }
      if (gate.minZ() >= cell.maxZ()) {
        return Optional.of(PlaqueFit.Facing.SOUTH);
      }
    }
    if (gate.minX() == gate.maxX()) {
      if (gate.minX() <= cell.minX()) {
        return Optional.of(PlaqueFit.Facing.WEST);
      }
      if (gate.minX() >= cell.maxX()) {
        return Optional.of(PlaqueFit.Facing.EAST);
      }
    }
    return Optional.empty();
  }

  /** The blocks just outside one face of a cell, at its lowest level. */
  private static List<Position> face(Bounds b, PlaqueFit.Facing side) {
    List<Position> out = new ArrayList<>();
    int y = b.minY();
    switch (side) {
      case NORTH -> {
        for (int x = b.minX(); x <= b.maxX(); x++) {
          out.add(Position.of(b.dimension(), x, y, b.minZ() - 1));
        }
      }
      case SOUTH -> {
        for (int x = b.minX(); x <= b.maxX(); x++) {
          out.add(Position.of(b.dimension(), x, y, b.maxZ() + 1));
        }
      }
      case WEST -> {
        for (int z = b.minZ(); z <= b.maxZ(); z++) {
          out.add(Position.of(b.dimension(), b.minX() - 1, y, z));
        }
      }
      case EAST -> {
        for (int z = b.minZ(); z <= b.maxZ(); z++) {
          out.add(Position.of(b.dimension(), b.maxX() + 1, y, z));
        }
      }
      default -> {}
    }
    return out;
  }

  /**
   * The nearest spot to a place in the cell, by rows and columns, that is open (and, for something
   * standing, open above too) and not taken.
   */
  private static Optional<Position> standing(
      Frame frame,
      int across,
      int row,
      int up,
      Predicate<Position> open,
      List<Position> taken,
      boolean twoHigh) {
    List<int[]> spots = new ArrayList<>();
    for (int w = 0; w < frame.across; w++) {
      for (int d = 0; d < frame.deep; d++) {
        spots.add(new int[] {w, d});
      }
    }
    spots.sort(
        Comparator.comparingInt((int[] s) -> Math.abs(s[0] - across) + Math.abs(s[1] - row))
            .thenComparingInt(s -> Math.abs(s[1] - row))
            .thenComparingInt(s -> s[0]));
    for (int[] s : spots) {
      Position at = frame.at(s[0], s[1], up);
      if (taken.contains(at) || !open.test(at)) {
        continue;
      }
      if (twoHigh && (up + 1 >= frame.high || !open.test(offset(at, 0, 1, 0)))) {
        continue;
      }
      return Optional.of(at);
    }
    return Optional.empty();
  }

  /**
   * A cell seen from its doorway: {@code across} from one side to the other, {@code deep} from the
   * doorway (row 0) to the back, {@code high} from the floor up.
   */
  private static final class Frame {
    final Bounds b;
    final PlaqueFit.Facing door;
    final int across;
    final int deep;
    final int high;

    Frame(Bounds b, PlaqueFit.Facing door) {
      this.b = b;
      this.door = door;
      int sizeX = b.maxX() - b.minX() + 1;
      int sizeZ = b.maxZ() - b.minZ() + 1;
      boolean alongZ = door == PlaqueFit.Facing.NORTH || door == PlaqueFit.Facing.SOUTH;
      this.across = alongZ ? sizeX : sizeZ;
      this.deep = alongZ ? sizeZ : sizeX;
      this.high = b.maxY() - b.minY() + 1;
    }

    /**
     * The block {@code w} across, {@code d} back from the doorway and {@code up} above the floor.
     */
    Position at(int w, int d, int up) {
      int y = b.minY() + up;
      return switch (door) {
        case NORTH -> Position.of(b.dimension(), b.maxX() - w, y, b.minZ() + d);
        case SOUTH -> Position.of(b.dimension(), b.minX() + w, y, b.maxZ() - d);
        case WEST -> Position.of(b.dimension(), b.minX() + d, y, b.minZ() + w);
        case EAST -> Position.of(b.dimension(), b.maxX() - d, y, b.maxZ() - w);
        default -> Position.of(b.dimension(), b.minX() + w, y, b.minZ() + d);
      };
    }
  }

  private static Position block(Position at) {
    return Position.of(at.dimension(), at.blockX(), at.blockY(), at.blockZ());
  }

  private static Position offset(Position at, int dx, int dy, int dz) {
    return Position.of(at.dimension(), at.blockX() + dx, at.blockY() + dy, at.blockZ() + dz);
  }

  private static Position withYaw(Position at, float yaw) {
    return new Position(at.dimension(), at.x(), at.y(), at.z(), yaw, 0f);
  }

  private static float wrap(float yaw) {
    float normal = ((yaw % 360f) + 360f) % 360f;
    return normal > 180f ? normal - 360f : normal;
  }
}
