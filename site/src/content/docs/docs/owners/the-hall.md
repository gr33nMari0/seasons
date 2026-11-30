---
title: The Hall of Fame
description: The hub, galleries and cells, how cells are given out, how visitors get in, decorating, and how Seasons protects it all.
art: trophy
audience: owners
sidebar:
  order: 5
---

The Hall is a **hub** with **galleries** leading off it; galleries hold **cells**, and cells hold typed [anchors](/docs/owners/anchors/). Seasons draws each player's displays at those anchors from their archive, so it works with any build: a hub with wings, a castle, a row of plinths in a field.

## Build it, then mark it

Build the Hall however you like, anywhere in the world. Then tell Seasons where things are, with the wand (`/hof wand`): sneak-click two corners to select a box, then run the command that uses it.

| Part | Command | Notes |
| --- | --- | --- |
| **Hub** | `/hof hall hub` | One box. It may not overlap a gallery. |
| **Hall spawn** | `/hof hall spawn` | Where plain `/hof` lands. Must be inside the hub. May be a small box, so a crowd spreads over its floor. |
| **Exits** | `/hof hall exit` | A block or area that sends visitors back where they came from. |
| **Gallery** | `/hof gallery create <id> <season>`, then `/hof gallery bounds <id>` | One per season: a wing, a room or a building. |
| **Gallery entry** | `/hof gallery entry <id>` | Where `/hof <season>` lands. |
| **Cell** | `/hof cell new <gallery>`, then two wand corners | One player's slot. Ids run `c1`, `c2`, … unless you name them. Select the space **inside** the cell, not its walls (below). |

`/hof hall check` reports anything that doesn't fit together: a gallery that doesn't touch the hub, odd-sized cells, a gallery without an entry, cells without a figure, links leading nowhere. After each setup step, Seasons suggests the next one in chat.

A gallery that doesn't touch the hub (a museum in another building, say) is allowed; `/hof hall check` warns, because walking across the gap means leaving the Hall. Connect it, or reach it by a [link](/docs/owners/links/).

### Select the inside of a cell, not its walls

A cell's bounds are the space inside it: the air above its floor, up to its ceiling, between its walls. Owners may build and break anything in their bounds while decorating, so bounds selected from the outside let them break through the walls, floor and roof. Blocks they place against a wall still land inside, so selecting the inside costs them nothing.

When a cell's bounds look like they take in its walls, Seasons says so as you set them, and `/hof hall check` lists it:

```text
Cell season-2:c1's bounds look like they include its walls (floor, roof, north, south, west, east). A cell's bounds are the space inside: run /hof cell shrink season-2:c1.
```

To fix it, shrink the cell by its walls. The new bounds are shown as outlines first:

```text
/hof cell shrink season-2:c1
/hof cell shrink confirm
```

`/hof gallery shrink season-2` does every such cell of a gallery at once, then `/hof gallery shrink confirm`. Either takes a number of blocks (1 to 4, 1 by default) and `--all` to move every face in, walls or not. A shrink that would leave an anchor outside the cell is refused, `/hof cell shrink cancel` or `/hof gallery shrink cancel` drops the preview, and `/hof undo` puts the old bounds back.

Until you fix them, `cells.protectShell` (on by default) keeps owners off any wall, floor or roof inside their bounds: they can't break it, but they can still break whatever they placed themselves.

## Many cells at once

- **Tag existing builds:** `/hof cell new <gallery>`, two corners, then anchors, for each cell. Tag them from the hub outwards: that order is used by `ordered` assignment.
- **A row:** select one cell, then `/hof cell row <gallery> <count>` repeats it along the hallway, sharing one-block walls. `--across <direction> <width>` mirrors it on the other side, and `--like <cell>` copies that cell's anchors into each. The row is shown as outlines first; `/hof cell row confirm` writes it.
- **Templates:** build one cell, mark its anchors with structure blocks, save it into `templates/`, and `/hof stamp <template> <gallery> <count>` pastes copies. `alcove` and `plinth` ship with Seasons. See [Anchors](/docs/owners/anchors/#templates).
- **By hand:** edit `galleries/<id>.yml`, then `/season reload`.

Mistakes are fixed in place: `/hof cell swap`, `move`, `rename`, `redefine` and `remove`, and `/hof undo` puts back your last Hall edit.

## Who gets which cell

`cells.assignment` decides, when the decorating window opens:

| Mode | How |
| --- | --- |
| `random` (default) | Everyone who played gets a random free cell, and is told which. Anyone who first plays later gets one at their next login. |
| `claim` | Players pick a free cell with `/hof claim` during the window. |
| `ordered` | The free cells in the order they were tagged, by name or first join. |
| `manual` | Admins assign every cell with `/hof cell assign <cell> <player>`. |

- Any play time earns a cell (`cells.minPlaytime`, default 0).
- `/hof cell assign` before the window opens keeps those cells out of the draw, such as cells near the hub for your leaders.
- Two players swap cells by agreement: both run `/hof swap <player>` within 60 seconds.
- With no free cell left, a player is archived without displays and admins are alerted. `/season end --dry-run` warns about a shortfall in advance.

## Getting into cells

`cells.access`:

| Mode | Behaviour |
| --- | --- |
| `open` (default) | Anyone walks in, in adventure mode, and can look at everything and open view-only containers, changing nothing. |
| `bounds` | Non-owners can't enter a cell; owners only while decorating. Entry is refused at the edge like a wall. |
| `gate` | A gate plane in the doorway is filled with `cells.gateBlock` when shut and cleared when open. Gates are open unless shut on purpose: an admin shuts one (`/hof cell gate`) or a gallery's (`/hof gallery gate`), and an owner their own (`/hof gate shut`). With `cells.gates: auto`, gates shut whenever a cell is locked. |

Nobody is ever teleported out of a cell: a gate waits until its cell and doorway are empty before it shuts. With `cells.moveOut: true`, people are moved to the gallery's entry instead.

## Decorating

- During the window, owners are in survival inside their own cell and decorate with their own blocks.
- An owner can't break a wall, floor or roof that their cell's bounds take in (`cells.protectShell`); see [Select the inside of a cell](#select-the-inside-of-a-cell-not-its-walls).
- Containers are allowed as decoration: chests, barrels, shulker boxes and decorated pots (`cells.containers`). Only the owner opens them while decorating; anyone else sees a view-only copy. Owners can't place hoppers, droppers, dispensers, crafters or ender chests.
- Cells lock when the season ends, before anyone is archived. Whatever was placed becomes protected Hall, and every container opens as a view-only copy from then on, so items left in one are on display forever. A stash gains nothing.
- After archiving, owners get `decorating.afterArchive` (15 minutes) to arrange their cell around their new figure.
- **The cell kit.** An owner standing in their cell runs `/hof kit` for a wand that works in that cell alone. Right-click a block to put the figure, plaque, archive or entry there; left-click one to pick it up, sneak and scroll to turn it. They see their figure as it will stand, in what they wear now, and nobody else does. They can't remove an anchor, put one outside the cell or touch its gate, and no item ever moves. The kit is taken back when they leave the cell or it locks.
- **What every cell needs.** `cells.requiredAnchors` (figure, archive, plaque and entry) lists what owners are reminded of: when the window opens, on the action bar while something is missing, and 5 minutes before the cell locks. An owner with an award or a first needs a trophy anchor too. Whatever a template or an admin placed already counts.

## Protection

Inside the Hall: adventure mode, no item dropping or pickup, no ender pearls or chorus fruit, no riding entities in. Displays can't be hit, moved or taken. Players in creative mode and holders of `seasons.hof.bypass` are **builders**: they can change the hub, hallways and archways and place anything, crafting tables and ender chests included. Seasons never removes or changes decoration; it only touches its own figures, displays, gate planes and stamped markers.

### What visitors may use

Nothing, as installed, but doors, trapdoors, fence gates and cushions. `hof.interactions` in `config.yml` lists the places each harmless kind is allowed in:

| Kind | What it allows |
| --- | --- |
| `sound` | Ring bells; hit note blocks to play them, never tune them |
| `ride` | Sit in a boat or minecart a builder placed; it can't be broken, ridden or pushed out of the Hall |
| `read` | Read the book on a lectern, never take it |
| `redstone` | Press buttons and pull levers |
| `doors` | Open doors, trapdoors and fence gates |
| `sit` | Sit on cushions |
| `craft` | Use a crafting table, stonecutter or loom with their own items |

The places are `hub`, `hallways` (a wing outside its cells), `own-cell`, `others-cells` (someone else's, while they can decorate it), `locked-cells` (someone else's, locked or with no owner) and `museum`. To let players ring bells everywhere and pull levers in the hub:

```
/season config set hof.interactions.sound [hub, hallways, own-cell, others-cells, locked-cells, museum]
/season config set hof.interactions.redstone [hub]
```

Whatever would move an item (jukeboxes, bookshelves, flower pots, armour stands, item frames) and whatever sets a respawn point (beds) is never allowed, whatever the setting says.

### Trading in the hub

With `hof.exchange: after-homecoming`, players drop and pick up items in the hub once Homecoming has opened the old world; `always` allows it all season and `never` (as installed) doesn't. It works on the hub's floor only, never in a gallery or a cell, and never from the end countdown to launch. What nobody picks up goes back to whoever dropped it: when the countdown starts, when they leave the server, after 5 minutes, or when it leaves the hub. If they have no room, it waits on the Returned page of their [vault](/docs/players/your-vault/).

### Keeping displays right

Seasons keeps the displays right by itself: every display is checked against the archives and redrawn if anything breaks or goes missing. When you move, add or remove a cell's anchors or change its bounds, that cell is drawn again at once. `/hof reconcile <gallery>` runs that check now, and `/hof restore <player> <season>` redraws one player's displays.

## Players who are away when the season ends

They are archived when they next log in, and until then their cell shows a **placeholder**: a figure in their skin with no gear, and a plaque saying they are arriving soon (`cells.placeholder`). Their login swaps it for the real one. For someone who will never return:

```
/hof cell placeholder season-2:c4 Alex
/hof cell card season-2:c4 edit Founder of the village|Built the first farm
```

`/hof cell card <cell>` shows what is written there; `/hof cell card <cell> edit` with no text opens a form in game, and `/hof cell card <cell> clear` clears it. The lines go on the plaque and the season card, and only imported and placeholder cells have them: everyone else's come from their archive. `/hof cell placeholder <cell> none` takes the placeholder off. A player first archived after the season ended still gets a free cell, and admins are told which.

The player doesn't need a Seasons record: anyone the server remembers can have a placeholder, by name or UUID, even if they last played before you installed Seasons. If their name isn't found, use their UUID.

### A player who last played an earlier season

Someone away since before you installed Seasons is archived into the season you recorded with `/season init` when they next log in. If what they carry is from an earlier one, say so first:

```
/season returning set Alex 1
```

`/season returning list` shows who is set, and `/season returning clear Alex` forgets it. It only works before they come back. A season without a gallery keeps the archive and draws nothing; `/hof curate Alex 1` opens it.

## Alts

Link a person's other accounts to their main one:

```
/season alt add AlexAlt Alex
```

An alt keeps its own items, archive, vault and pets, and follows the same rules as everyone. It gets no cell, awards, firsts or place on the leaderboards. Its archives open from the main account's cells, on the pages after the main's. If it already owns a cell, the command says which; `/hof cell unassign <cell>` frees it. `/season alt list` shows the links and `/season alt remove AlexAlt` undoes one. Seasons never guesses who is an alt.

## Why does a cell look like that?

`/hof why <cell or player>` goes through everything drawing a cell needs and says which step is missing and what to run: no owner, not archived yet, no figure anchor, a block in the way, a chunk nobody has loaded. `/hof player <name>` lists a player's cells, archives and figures across seasons. `/hof cell render <cell>` draws one cell now.

## Keeping a hand-built Hall

If your server already has a hand-built Hall of Fame, you can keep it exactly as it is as a **legacy** gallery, or convert it into Seasons' archives. See [Importing a hand-built Hall](/docs/guides/import-a-hall/).

## Finding your way and fixing mistakes

| Command | Does |
| --- | --- |
| `/hof list` | The hub, the Hall spawn and every gallery with its cells |
| `/hof locate [what]` | Where a gallery, cell, link or player's cell is; with nothing, where you are |
| `/hof hall info` | The hub, the Hall spawn, and how many exits and links |
| `/hof hall exit list` | The Hall's exits; `/hof hall exit none` removes them |
| `/hof gallery exit <gallery>` | Add an exit to a gallery |
| `/hof gallery list` | Every gallery with its cells |
| `/hof gallery remove <gallery>` | Remove a gallery none of whose cells is owned |
| `/hof cell info <cell>` | A cell's owner and anchors |
| `/hof cell list <gallery> [free\|owned]` | A gallery's cells |
| `/hof cell bounds <cell>` | Set a cell's bounds from the selection or two corners |
| `/hof cell redefine <cell>` | Set them again with the wand's next selection |
| `/hof cell rename <cell> <id>` | Give a cell another id |
| `/hof cell move <cell> <dx dy dz>` | Move a cell and its anchors |
| `/hof cell swap <cell> <other>` | Swap two cells' places, keeping ids and owners |
| `/hof cell unassign <cell> [season]` | Free a cell |
| `/hof cell remove <cell>` | Remove a cell with no owner |
| `/hof cell row cancel` | Drop a row you previewed |
| `/hof cell shrink <cell> [n] [--all]` | Move a cell's walls out of its bounds; `confirm` writes it, `cancel` drops it |
| `/hof gallery shrink <gallery> [n] [--all]` | The same for every cell of a gallery; `confirm` or `cancel` |

To get around: `/hof tp hub`, `/hof tp gallery <gallery>`, `/hof tp cell <cell>`, `/hof tp player <player>` and `/hof tp link <link>` go there with no entry checks.
