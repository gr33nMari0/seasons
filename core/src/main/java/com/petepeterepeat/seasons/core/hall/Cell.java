// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One player's slot in a gallery.
 *
 * @param bounds the cell's area; owners decorate inside it
 * @param owners the owner for each season, by season number
 * @param imported whether {@code /hof import} filled it from a hand-built cell
 * @param pose the figure's pose, one of {@link #POSES}; empty for standing (questions 171)
 * @param gateShut whether an admin or the owner shut its gate (questions 250)
 * @param placeholder whether an admin asked for a placeholder figure for its owner, who may never
 *     return to be archived (M11 plan, H2)
 * @param card lines an admin wrote for the plaque and card of an imported or placeholder cell
 * @param board in a museum, the season whose firsts and awards its plaque lists (M11 plan, M3)
 */
public record Cell(
    String id,
    Optional<Bounds> bounds,
    List<Anchor> anchors,
    Map<Integer, PlayerId> owners,
    boolean imported,
    Optional<String> pose,
    boolean gateShut,
    boolean placeholder,
    List<String> card,
    OptionalInt board) {
  /** The poses a mannequin keeps. */
  public static final List<String> POSES =
      List.of("standing", "crouching", "swimming", "fall-flying", "sleeping");

  public Cell {
    anchors = List.copyOf(anchors);
    owners = Map.copyOf(owners);
    card = List.copyOf(card);
  }

  public Cell(
      String id,
      Optional<Bounds> bounds,
      List<Anchor> anchors,
      Map<Integer, PlayerId> owners,
      boolean imported,
      Optional<String> pose,
      boolean gateShut) {
    this(
        id,
        bounds,
        anchors,
        owners,
        imported,
        pose,
        gateShut,
        false,
        List.of(),
        OptionalInt.empty());
  }

  public static Cell create(String id) {
    return new Cell(id, Optional.empty(), List.of(), Map.of(), false, Optional.empty(), false);
  }

  public Optional<PlayerId> owner(int season) {
    return Optional.ofNullable(owners.get(season));
  }

  public List<Anchor> anchors(AnchorType type) {
    return anchors.stream().filter(a -> a.type() == type).toList();
  }

  public Optional<Anchor> anchor(AnchorType type) {
    return anchors.stream().filter(a -> a.type() == type).findFirst();
  }

  /**
   * The gate plane between the cell's two gate anchors, for access mode {@code gate}; empty unless
   * it has both.
   */
  public Optional<Bounds> gate() {
    List<Anchor> corners = anchors(AnchorType.GATE);
    if (corners.size() != 2) {
      return Optional.empty();
    }
    Position a = corners.get(0).at();
    Position b = corners.get(1).at();
    return Optional.of(
        Bounds.between(
            a.dimension(), a.blockX(), a.blockY(), a.blockZ(), b.blockX(), b.blockY(), b.blockZ()));
  }

  /** Whether the block a position is in lies inside the cell's bounds. */
  public boolean contains(Position position) {
    return bounds.map(b -> b.contains(position)).orElse(false);
  }

  public Cell withBounds(Bounds next) {
    return new Cell(
        id, Optional.of(next), anchors, owners, imported, pose, gateShut, placeholder, card, board);
  }

  /**
   * Adds an anchor. Types that allow only so many replace the oldest of their kind, so setting a
   * figure again moves it.
   */
  public Cell withAnchor(Anchor anchor) {
    List<Anchor> next = new ArrayList<>(anchors);
    next.removeIf(a -> a.isAt(anchor.at()) && a.type() == anchor.type());
    List<Anchor> same = next.stream().filter(a -> a.type() == anchor.type()).toList();
    if (same.size() >= anchor.type().max()) {
      next.remove(same.getFirst());
    }
    next.add(anchor);
    return new Cell(id, bounds, next, owners, imported, pose, gateShut, placeholder, card, board);
  }

  public Cell withoutAnchors(AnchorType type) {
    List<Anchor> next = new ArrayList<>(anchors);
    next.removeIf(a -> a.type() == type);
    return new Cell(id, bounds, next, owners, imported, pose, gateShut, placeholder, card, board);
  }

  public Cell withAnchors(List<Anchor> next) {
    return new Cell(id, bounds, next, owners, imported, pose, gateShut, placeholder, card, board);
  }

  public Cell withOwner(int season, Optional<PlayerId> owner) {
    Map<Integer, PlayerId> next = new HashMap<>(owners);
    owner.ifPresentOrElse(o -> next.put(season, o), () -> next.remove(season));
    return new Cell(id, bounds, anchors, next, imported, pose, gateShut, placeholder, card, board);
  }

  public Cell withPose(Optional<String> next) {
    return new Cell(
        id, bounds, anchors, owners, imported, next, gateShut, placeholder, card, board);
  }

  public Cell withGateShut(boolean shut) {
    return new Cell(id, bounds, anchors, owners, imported, pose, shut, placeholder, card, board);
  }

  public Cell withImported(boolean value) {
    return new Cell(id, bounds, anchors, owners, value, pose, gateShut, placeholder, card, board);
  }

  public Cell withPlaceholder(boolean value) {
    return new Cell(id, bounds, anchors, owners, imported, pose, gateShut, value, card, board);
  }

  public Cell withCard(List<String> lines) {
    return new Cell(
        id, bounds, anchors, owners, imported, pose, gateShut, placeholder, lines, board);
  }

  public Cell withBoard(OptionalInt season) {
    return new Cell(
        id, bounds, anchors, owners, imported, pose, gateShut, placeholder, card, season);
  }
}
