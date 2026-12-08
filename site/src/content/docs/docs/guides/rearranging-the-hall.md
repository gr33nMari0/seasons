---
title: Rearranging the Hall
description: Swap two cells, move one into an empty cell, shift a row along, or put a gallery in rank order, without rebuilding anything and without losing an item.
art: trophy
audience: admins
sidebar:
  order: 10
---

A cell's **contents** can be lifted and set down in another cell: its blocks and containers (with what's in them), its decoration (item frames and their items, armour stands and their gear, paintings, cushions, items lying on the floor), its anchors and its owner. Seasons redraws the figure and plaque where they land. You can reorder a wing, fix a layout, or put the season's best nearest the hub, and nobody has to rebuild a thing.

The walls, floor and roof stay where they are, because they lie outside the cell's bounds. So does the cell's gate, which belongs to the doorway.

:::note
`/hof cell swap` and `/hof cell move <cell> <dx> <dy> <dz>` are different commands: they fix where a cell is **defined**, and move no blocks. This page is about moving what's **inside** cells.
:::

## Swap two cells

```text
/hof cell contents swap season-3:c1 season-3:c4
```

Alex's cell and Sam's change places, everything in them included. Add `--dry-run` to see what would happen first. If the two doorways face different ways, such as cells on opposite sides of a hallway, the contents are turned so they face the doorway as they did before: the figure still faces visitors, and a chest at the back left is still at the back left.

The two cells must be the same size (turned or not) and in the same dimension. Nobody may be standing in either.

## Move a cell into an empty one

```text
/hof cell contents move season-3:c2 season-3:c7
```

The destination must be empty: no owner, and nothing but air inside. The source is empty afterwards.

## Shift a row along

```text
/hof gallery shift season-3 c3 c8
```

Every cell from `c3` up to `c7` moves along by one, in the gallery's cell order, so `c8` (which must be empty) gets `c7`'s contents, and so on back to `c3`, which ends up empty. Use it to open a gap for a new player in the middle of a row. `--dry-run` lists the moves.

## Put a gallery in order

```text
/hof gallery order season-3 by rank --dry-run
/hof gallery order season-3 by rank
```

Owned cells are reordered so the best player by `cells.rankBy` is nearest the hub, the next best next nearest, and so on, as [ranked dealing](/docs/owners/decorating/#ranking-cells-by-the-leaderboard) hands cells out. `by name` puts them in alphabetical order, and `by first-join` in the order players first played the season. Free cells stay where they are.

### Keeping a gallery in rank order by itself

Add `order: rank` to the gallery's file (`galleries/season-3.yml`), then `/season reload`:

```yaml
order: rank
```

Seasons then puts that gallery in rank order once a day at `cells.orderAt` (05:00, server time), and once when the decorating window opens and once when it closes. It never reorders while the window is open, so nobody's work moves under them. With a long season's [free play](/docs/owners/decorating/#long-seasons-free-play-and-final-decorating), that means only when the window opens and closes.

```yaml
cells:
  orderAt: "05:00"
  orderWhileDecorating: false   # true orders while the window is open too, skipping cells owners are in
```

A cell someone is standing in is skipped until next time, and admins hear what was done.

## Putting it back

```text
/hof undo
/hof cell contents undo season-3:c1
```

Either puts the last move back, if neither cell has changed since. Add `--force` to put it back anyway. An ordering or a shift is several moves; each undo puts back one.

## Nothing is lost or doubled

Every swap and move is journalled. Both cells are saved first, then written, checked against what they held, and the world saved to disk before the move is marked done. If the server stops in the middle, the next start puts both cells back exactly as they were before the move. If a move doesn't check out, it's put back at once and nothing changes. Every move is in the audit log.

If you'd rather not move decoration entities at all, turn them off; a cell holding any is then refused:

```yaml
cells:
  moveEntities: false
```

Moving cells needs a platform that can take a box's blocks and entities whole. Paper can; `/season status` lists it if yours can't.
