---
title: Decorating and cells
description: When the decorating window opens, who gets which cell, ranking cells by the leaderboard, and what owners can do in their cell until it locks.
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
- Anyone who first plays while the window is open gets a free cell at their next login: in a `ranked` gallery, the free one nearest the hub.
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

## Make sure there are cells enough

`/season status` warns while more players have played the season than there are free cells, and so does `/season end --dry-run`. Add cells to the gallery (see [The Hall of Fame](/docs/owners/the-hall/)) before the window opens. If someone is left without a cell when it opens, admins are told how many; they get a cell at their next login once there is one, or by `/hof cell assign`.

## Decorating

- During the window, owners are in survival inside their own cell and decorate with their own blocks.
- An owner can't break a wall, floor or roof that their cell's bounds take in (`cells.protectShell`); see [Select the inside of a cell](/docs/owners/the-hall/#select-the-inside-of-a-cell-not-its-walls).
- Containers are allowed as decoration: chests, barrels, shulker boxes and decorated pots (`cells.containers`). Only the owner opens them while decorating; anyone else sees a view-only copy. Owners can't place hoppers, droppers, dispensers, crafters or ender chests.
- **The cell kit.** An owner standing in their cell runs `/hof kit` for a wand that works in that cell alone. Right-click a block to put the figure, plaque, archive or entry there; left-click one to pick it up, sneak and scroll to turn it. They see their figure as it will stand, in what they wear now, and nobody else does. They can't remove an anchor, put one outside the cell or touch its gate, and no item ever moves. The kit is taken back when they leave the cell or it locks.
- **What every cell needs.** `cells.requiredAnchors` (figure, archive, plaque and entry) lists what owners are reminded of: when the window opens, on the action bar while something is missing, and 5 minutes before the cell locks. An owner with an award or a first needs a trophy anchor too. Whatever a template or an admin placed already counts.

## When cells lock

- Cells lock when the season ends, before anyone is archived. Whatever was placed becomes protected Hall, and every container opens as a view-only copy from then on, so items left in one are on display forever. A stash gains nothing.
- After archiving, owners get `decorating.afterArchive` (15 minutes) to arrange their cell around their new figure. Then the cell locks, at `/season decorate close`, or at launch, whichever comes first.
