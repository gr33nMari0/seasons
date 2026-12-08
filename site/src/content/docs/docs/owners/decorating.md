---
title: Decorating and cells
description: When the decorating window opens, who gets which cell, cells laid out for you, checking and fixing a deal, and what owners can do in their cell until it locks.
art: house
audience: owners
sidebar:
  order: 5
---

Every player who played a season gets a cell in its gallery to make their own. The **decorating window** is when that happens: cells are handed out, and owners decorate them in survival with their own blocks until the season ends and the cells lock.

## When the window opens

`decorating.opens` decides:

| Setting | The window opens |
| --- | --- |
| `before-end` (default) | `decorating.opensBefore` (7 days) before the planned end, once one is set with `/season schedule end` |
| `homecoming` | The moment Homecoming happens |
| `manual` | Only by command |

`/season decorate open` opens it at any time, whatever the setting, and `/season decorate close` closes it early, locking every cell.

On a short season, opening with Homecoming means nobody has to wait for an end date: the moment the old world opens, everyone hears that decorating is open and which cell is theirs.

```yaml
decorating:
  opens: homecoming
```

With [Homecoming after the dragon](/docs/owners/homecoming/#homecoming-after-the-dragon), the end of the dragon fight brings Homecoming and decorating together.

When the window opens, everyone online hears it in chat and on Discord, and each owner is told their cell. Players who log in later are told when they join. `/season info` shows when it opens, or that it's open.

## Long seasons: free play and final decorating

A season can run on casually for months after Homecoming. With these settings, decorating opens at Homecoming and stays open until the end, so everyone who played up to then keeps their cell as a work in progress. Players who join later wait for **final decorating**, a week before the end, when everyone still without a cell is dealt one.

```yaml
decorating:
  opens: homecoming
  lateCells: final           # login (default): dealt at their next login
  finalStarts: before-end    # none (default): no final decorating
  finalBefore: 7d
```

- **Free play.** After Homecoming, `/season info`, `/season status` and the dashboard call the season "free play". A player who first joins during free play is welcomed: "Welcome to Season 3 free play! … You'll get a cell in the Hall of Fame for final decorating, 7 days before the season ends." Owners are reminded of their cell each time they join.
- **Who waits.** A player waits if their first play this season came after decorating opened. Anyone who played before then, and was left without a cell because none was free, is dealt one by the next deal, as usual.
- **Final decorating** starts `finalBefore` before the planned end, once you plan one with `/season schedule end`. Until then nothing is scheduled, and the dashboard says it comes 7 days before the end. When it starts, everyone hears it in chat and on Discord, everyone still without a cell is dealt one by rank, and owners are reminded that what they leave in their cell's chests stays there on display for good. It starts once: moving the end later doesn't start it again. If the end you plan is closer than `finalBefore`, it starts at once.
- **By hand.** `/season decorate final` starts it now. `/season decorate deal --late` deals the waiting players without starting it, and `/season decorate undeal` takes that deal back. `/season decorate status` lists who is waiting and when final decorating starts.
- With `lateCells: final` and `finalStarts: none`, late players get a cell when they are archived at the end, or when you deal them.

Cells go out by rank when they are dealt, so the season's early players keep the cells nearest the hub, and players dealt in final decorating get the cells left.

## Who gets which cell

`cells.assignment` decides, when the window opens:

| Mode | How |
| --- | --- |
| `random` (default) | Everyone who played gets a random free cell, and is told which. |
| `ranked` | The best on the leaderboard gets the cell nearest the hub, the next best the next nearest, and so on. |
| `claim` | Players pick a free cell with `/hof claim` while the window is open. |
| `ordered` | The free cells in the order they were tagged, by name or first join. |
| `manual` | Admins assign every cell with `/hof cell assign <cell> <player>`. |

- Any play time earns a cell (`cells.minPlaytime`, default 0).
- Anyone who first plays while the window is open gets a free cell at their next login (unless they [wait for final decorating](#long-seasons-free-play-and-final-decorating)): in a `ranked` gallery, the free one nearest the hub. In a `ranked` gallery, someone who was already waiting when the window opened (because no cell was free then) gets one with the next deal, by rank, rather than as they come by.
- `/hof cell assign` before the window opens keeps those cells out of the draw.
- Two players swap cells by agreement: both run `/hof swap <player>` within 60 seconds.
- With no free cell left, a player is archived without displays and admins are alerted.

### Ranking cells by the leaderboard

```yaml
cells:
  assignment: ranked
  rankBy: play-time
```

`cells.rankBy` is what players are ranked by in the season, highest first: `play-time` (the default), `deaths`, `travelled`, `mob-kills`, or any statistic id from the game's General tab, such as `minecraft:jump`. They are the same numbers as the dashboard's leaderboards. Ties go to whoever played the season first. A player who hid themselves from the leaderboards with `/web privacy` is still ranked, but nothing shows the number behind their cell.

"Nearest the hub" is the straight-line distance from the middle of the hub (or the Hall spawn, if no hub is marked) to the middle of each cell, across every gallery of the season. So in a hallway that starts at the hub, the top player has the first cell, whichever way the hallway runs.

Ranking reads every player's statistics, so the cells go out a moment after the window opens. Admins who open it by hand are told so.

## Cells laid out for you

You don't have to place a figure in every cell before the window opens. Just before cells are dealt, Seasons brings each free cell that has no figure up to the **default layout**. A cell with a figure is dealt as you built it; `/hof cell layout` adds what it lacks.

```yaml
cells:
  defaultLayout: auto
```

- **A cell nobody has ever owned, with no anchors,** is cleared (everything inside its bounds; the floor, walls and roof are outside them and stay) and laid out from scratch.
- **Any other cell** keeps its blocks and its anchors, and only gets the anchors it is missing.
- `auto` places every anchor but the gate, worked out from the cell's size and which side its doorway is on:
  - the **figure** in the middle, two-thirds of the way back, facing the doorway;
  - the **plaque** behind it on the same line, above its head when the cell is tall enough, so you read it from the doorway;
  - a barrel for the **archive** and a pedestal for a **trophy**, one either side of the figure;
  - the **entry** just inside the doorway, with a clear path to everything.
- Set `defaultLayout` to a template's name, such as `alcove`, to stamp that template instead. It's used only when the template is exactly the size of the cell's inside; any other cell gets `auto`, and you're told which.
- `none` turns it off: a cell without a figure anchor isn't dealt.

A cell that holds anything clearing would lose (a chest with items in it, an item frame, an armour stand) is never cleared. It isn't dealt, and admins are told which cell and what is in it. A cell under 3 × 3 × 3 inside is too small to lay out.

Lay cells out yourself, ahead of time, with:

```text
/hof cell layout season-3 --dry-run
/hof cell layout season-3
/hof cell layout confirm
```

Name one cell (`season-3:c4`) or a gallery for all its free cells. The cells and where each anchor goes are shown as outlines until you confirm, or drop them with `/hof cell layout cancel`.

### Clearing a cell, and putting it back

```text
/hof cell clear season-3:c4
/hof cell clear undo season-3:c4
```

`clear` empties a cell's inside and takes its anchors off (add `--keep-anchors` to keep them). It asks for `--owned` before clearing a cell someone owns. Every clear and every layout, including the ones a deal makes by itself, is saved first, so `/hof cell clear undo` (or `/hof undo` right after) puts the cell back block for block. If something in the cell changed since, add `--force` to put it back anyway.

## The figure while the season is played

From the moment a cell is dealt, it shows its owner while the season is played: by default as they are now, in their current gear, with a plaque saying whether they're online and a view of what they carry (see [The live Hall](/docs/owners/live-hall/)). The figure moves with its anchor as the owner arranges it with `/hof kit`. At the end the archive takes its place in the same cell.

```yaml
cells:
  inProgressFigure: live   # skin for their skin only, with an "in progress" plaque; none to show nothing until they are archived
```

## Checking and fixing a deal

`/season decorate status` shows whether the window is open, how cells go out, how many are owned and free, who earned a cell and has none, and anything that will go wrong, each with a click to the command that fixes it.

| Command | Does |
| --- | --- |
| `/season decorate deal` | Deal a cell now to everyone who earned one and has none, laying cells out first, exactly as the window's opening does; `--late` deals the players waiting for final decorating too |
| `/season decorate final` | Start [final decorating](#long-seasons-free-play-and-final-decorating) now |
| `/season decorate undeal` | Take back the last deal's cells that nobody has touched since; `--all` for every cell Seasons dealt |
| `/season decorate redeal` | Take back every untouched cell, then deal them all again in order, such as after adding cells nearer the hub |
| `/hof cell assign <cell> <player>` | Give one cell to one player |
| `/hof gallery render <gallery>` | Draw every owned cell of a gallery again |

Each takes `--dry-run` to see what it would do. A cell you assigned by hand, and a cell its owner has built in, are never taken back. After an undeal, nobody online is handed a cell by themselves until you deal again. The window must be open; if it opened before you fixed things, open it again with `/season decorate open` and it offers to deal.

For example, if decorating opened before your cells were ready:

```text
/season decorate status
/hof cell layout season-3
/hof cell layout confirm
/season decorate deal --dry-run
/season decorate deal
```

## Make sure there are cells enough

`/season status` warns while more players have played the season than there are free cells, and so does `/season end --dry-run`. Both also say which cells will be laid out, and which can't be dealt and why. Add cells to the gallery (see [The Hall of Fame](/docs/owners/the-hall/)) before the window opens. If someone is left without a cell when it opens, admins are told how many; they get a cell at their next login once there is one, or by `/hof cell assign`.

## Decorating

- During the window, owners are in survival inside their own cell and decorate with their own blocks.
- An owner can't break a wall, floor or roof that their cell's bounds take in (`cells.protectShell`); see [Select the inside of a cell](/docs/owners/the-hall/#select-the-inside-of-a-cell-not-its-walls).
- Containers are allowed as decoration: chests, barrels, shulker boxes and decorated pots (`cells.containers`). Only the owner opens them while decorating; anyone else sees a view-only copy. Owners can't place hoppers, droppers, dispensers, crafters or ender chests.
- **The cell kit.** An owner standing in their cell runs `/hof kit` for a wand that works in that cell alone. Right-click a block to put the figure, plaque, archive or entry there; left-click one to pick it up, sneak and scroll to turn it. They see their figure as it will stand, in what they wear now, and nobody else does. They can't remove an anchor, put one outside the cell or touch its gate, and no item ever moves. The kit is taken back when they leave the cell or it locks.
- **What every cell needs.** `cells.requiredAnchors` (figure, archive, plaque and entry) lists what owners are reminded of: when the window opens, on the action bar while something is missing, and 5 minutes before the cell locks. An owner with an award or a first needs a trophy anchor too. Whatever a template or an admin placed already counts.

## When cells lock

- Cells lock when the season ends, before anyone is archived. Whatever was placed becomes protected Hall, and every container opens as a view-only copy from then on, so items left in one are on display forever. A stash gains nothing.
- After archiving, owners get `decorating.afterArchive` (15 minutes) to arrange their cell around their new figure. Then the cell locks, at `/season decorate close`, or at launch, whichever comes first.
