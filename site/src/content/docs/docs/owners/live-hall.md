---
title: The live Hall
description: Cells that show their owners as they are now, podiums, leaderboards and counters in the hub, and galleries that follow the season's leaders.
art: trophy
audience: owners
sidebar:
  order: 6
---

The Hall needn't wait for the end of the season. While a season is played, each owned cell can show its owner as they are now, and the hub (or any part of the Hall you mark) can show the season's podium, leaderboards and counters. Everything shown is displays and figures Seasons draws: nothing is a real item, and nobody can break or take anything.

## Live cells

A live cell shows its owner's figure in their skin and what they wear and hold right now, a plaque saying whether they are online (or when they were last seen), how long they have played this season and their firsts so far. Clicking the figure or the archive chest opens a view-only copy of what they carry, never their ender chest or vault.

Live is the default figure while a season is played. To keep 1.8's figure in the owner's skin with no gear, or to show nothing until they are archived:

```yaml
cells:
  inProgressFigure: live   # live, skin or none
```

A gallery file can set its own with `inProgressFigure: skin`.

When a player leaves, their cell keeps them as they left, gear and all, and says when they were last seen. At the end of the season the archive takes the figure's place in the same cell, as it always has.

### Who sees what

| Setting | Default | |
| --- | --- | --- |
| `hof.live.figure` | `everyone` | The gear on the figure: `everyone`, or `nobody` (the figure wears their skin only) |
| `hof.live.inventory` | `players` | Who may open the view of what they carry: `everyone`, `players` (who played the season), `owner` (and admins) or `nobody` |
| `hof.live.online` | `everyone` | Whether the plaque says online or last seen: `everyone` or `nobody` |

Each player can turn their own down, never up:

```text
/hof privacy
/hof privacy inventory off
/hof privacy figure off
/hof privacy online off
```

Someone standing in locked land, someone a vanish plugin hides, and anyone holding `seasons.hof.live.hide` shows as **Away**: no gear, no view. Nothing ever shows where anyone is.

Live cells redraw only while someone is within `hof.live.radius` (48 blocks), at most every `hof.live.every` (5 seconds), and only when what they show has changed.

### On the dashboard

With [Seasons Web](/docs/owners/seasons-web/), the Hall page shows each live cell's owner as its plaque does: **Online now**, **Away** or **Last seen**, with their head. It never shows more than the game does: what they carry stays a thing you look at in the Hall, a player hidden with `/web privacy` shows no status, and visitors who can't see who's online on your dashboard see none here either. Players change their own three settings on **My season** as well as with `/hof privacy`.

### Cells from the first day

By default cells are still dealt when the [decorating window](/docs/owners/decorating/) opens, so a live gallery fills then. To give everyone a cell the moment they first play the season instead:

```yaml
cells:
  dealAt: first-join   # or window
```

A gallery file can set its own. With `ranked` cells, players are dealt in the order they arrive, then the gallery is put in rank order when the window opens, before anyone has decorated (see [Rearranging the Hall](/docs/guides/rearranging-the-hall/)).

## Displays in the Hall

Stand in the hub, look at the block a display should stand on, and add it:

```text
/hof display add top podium play-time
/hof display add kills leaderboard mob-kills --top 5
/hof display add gems counter diamonds
/hof display add adv race advancements --top 5
/hof display add firsts firsts
/hof display add clock clock
```

| Kind | Shows |
| --- | --- |
| `podium` | The top three as figures in their gear, first in the middle, with their names and numbers |
| `leaderboard` | The top players (5 by default, `--top N`) |
| `counter` | One number: everyone's total, such as diamonds mined this season. It names nobody |
| `race` | A bar for each of the leaders towards a goal: all the advancements, or `--goal N` |
| `firsts` | The season's firsts, newest first |
| `clock` | The day of the season, and how long until the planned end |

A display faces you as you add it; `/hof display turn <id>` turns it a quarter. `/hof display move <id>` moves it to the block you look at, `/hof display remove <id>` takes it away, and `/hof display list` and `/hof display info <id>` show them. `/hof undo` puts back your last display change. From the console or a command block, add `--at x y z`.

A podium's text names each figure, so the figures show no name tag of their own.

### Facing and size

By default a display's text turns to face whoever reads it. To make it face one way like a sign, the way the display faces, add `--facing fixed`. To draw it bigger or smaller, add `--scale` with a size from 0.25 to 4:

```text
/hof display add kills leaderboard mob-kills --facing fixed --scale 1.5
/hof display add clock clock --scale 2.5
```

To change a display you already have:

```text
/hof display set kills facing fixed
/hof display set kills facing viewer
/hof display set clock scale 0.75
```

Text grows upwards from where it stands, so a bigger board keeps its bottom line where it was. This applies to a podium's names and title too, but its figures stay life size. A player's own line under a leaderboard takes the board's facing and size. With a fixed display, use `/hof display turn` to point it the right way.

### Moving displays with the wand

Hold the wand (`/hof wand`) and right-click the block a display stands on, or a block next to it. The menu offers:

- **Move display**: picks it up. An outline shows where it would stand: white where it can go, red where it can't (outside the Hall, or in a cell). Sneak and scroll to turn it a quarter at a time, right-click a block to stand it there, or left-click to put it back.
- **Turn display**: turns it a quarter where it stands.

Each move or turn is one change that `/hof undo` takes back.

`--season all` shows all seasons together (the game's own totals), and `--season 2` a finished season, from what each player's archive recorded, such as a museum's "Season 2's top three". Typed statistics and advancements are counted for this season and all seasons only.

### Your own line

A leaderboard shows the same top to everyone. Each player standing near it also sees one line of their own under it, which nobody else sees: *You're number 2* when they're in the top, *12. You · 3 hours* when they aren't, and their number with *hidden from others* when they hide from the leaderboards.

On the dashboard's leaderboards, a board that a Hall display shows says **See it in the Hall**, with the command that takes you there.

### What a display can measure

| Measure | Counts |
| --- | --- |
| `play-time`, `deaths`, `travelled`, `mob-kills` | As the dashboard's leaderboards |
| A statistic id, such as `minecraft:jump` | Anything on the game's General tab |
| `diamonds`, `debris`, `blocks-placed`, `blocks-mined` | As the season card counts them |
| `<kind>:<thing>`, such as `mined:diamond_ore`, `killed:zombie`, `used:bow` | Any of the game's typed statistics: `mined`, `crafted`, `used`, `broken`, `picked_up`, `dropped`, `killed`, `killed_by` |
| `firsts`, `awards`, `advancements`, `players` | Season firsts, awards won, advancements completed, and players (for a counter) |

`cells.rankBy` takes the same measures, for ranked cells and ordering.

A typed statistic counts this season from the first time anything uses it. Used from the start of a season, it counts the whole season; added halfway through, it counts from then on, and its displays say since when.

Players who hide from the leaderboards with `/web privacy` aren't shown on podiums, leaderboards, races or showcases; the next player moves up. Alts aren't counted. Displays redraw only while someone is near, at most every `hof.displays.every` (30 seconds).

### Display areas

Displays go in the hub, a gallery or a museum, outside cells. To put one somewhere else near the Hall, a plaza or a tower, select it with the wand and make it a display area:

```text
/hof area add plaza
```

A display area counts as Hall: nobody can break or build in it, as in the hub. It may not overlap the hub, a gallery or another area. `/hof area list` lists them, and `/hof area remove plaza` removes one with no display left in it.

## Showcase galleries

A showcase is a gallery whose cells show the season's leaders instead of their owners: the cell nearest the hub shows whoever leads by a measure as a live figure, the next nearest the runner-up, and so on. When the ranking changes, the figures change places; no block moves.

```text
/hof gallery showcase season-3 play-time
/hof gallery showcase season-3 off
```

Nobody owns or decorates a showcase's cells during the season, and they aren't dealt. When the season ends, the ranking is fixed and each cell is dealt to the player it shows, who is archived there as usual; anyone else gets a cell in another gallery. A gallery with owned cells can't become a showcase.
