# 1.8.2: the Hall at Homecoming (patch plan)

Status: **approved** 2026-12-06 and **built**, released as 1.8.2. Built as below, with three readings recorded in `docs/questions.md` (430, 428 and 434): the plaque stands behind the figure and above its head rather than in front of it; an undeal holds cells back from going out by themselves until the next deal; in a ranked gallery, players already waiting when the window opened are dealt by rank with the next deal rather than as they come by; and only cells without a figure are laid out by themselves before a deal (436), others by `/hof cell layout`. An ASAP patch before M12, from what went wrong at the end of TheRanch's Season 3. Pillars: 1 (effortless operation), 2 (a companion players return to), 3 (trust).

## What went wrong

At the end of Season 3 the dragon died, Homecoming came and the decorating window opened, all by themselves, as configured (`cells.assignment: ranked`, `decorating.opens: homecoming`). Then:

1. **Nobody got a cell.** The Season 3 cells had bounds but no figure anchor. A cell without a figure is never handed out (`GalleryRules`, `HallService.isFree`), so every cell counted as not free and the deal gave out nothing. Nothing warned beforehand: not `/season status`, not the Homecoming countdown, not the dry run. An admin alert came only once it had already failed.
2. **Figures can't be seen during the season.** An owner placing their figure with `/hof kit` sees it only while they hold the kit and stand in the cell. Nobody else ever sees it. So a finished-looking Hall can only be checked by ending the season.
3. **What ran by itself can't be run again.** Once the window was open, `/season decorate open` refused ("already open"), and there was no command to deal the cells again once fixed. Every step that can run by itself should be easy to see, run again, undo and put right by hand.
4. **Getting to the Hall after Homecoming is fiddly.** After Homecoming the old world is open and there's nothing to protect, yet `/hof` still needs a bed nearby, no monsters and no recent damage.

## Decided (owner, 2026-12-06)

- **In-progress figure:** skin only. It is one option of a figure setting that M14 extends: once M14 ships, `live` becomes the default for the season in progress, and skin only stays an option.
- **Default layout:** every anchor except the gate, with the figure central and everything easy to read and reach.
- **Clearing:** never-owned cells are cleared automatically when the layout is applied. A command also clears a cell, with an undo.
- **`hof.entry.anywhere`:** defaults to `after-homecoming`.
- **Both ways of running a server work:** a server that rolls over by itself needs no admin at any step, and an admin can pick up, rewind, edit and finish any step by hand, from wherever things stand now. TheRanch now has a figure placed in each blank cell with the window open.

## The fix

### 1. Every cell can be dealt, with a default layout

**Dealing no longer needs a figure anchor.** A season cell with bounds and no owner is free. Just before a free cell is dealt, Seasons brings it up to the default layout:

| The cell has | What happens |
| --- | --- |
| No anchors and has never had an owner | **Cleared** and given the full layout |
| Some anchors (an admin placed them, such as a figure) | Its blocks and anchors are kept, and only the missing anchors are added, at the layout's places or the nearest free spot that keeps the rules below |
| Has had an owner in any season | Its blocks are never touched; missing anchors are added as above |

**The layout, `cells.defaultLayout`.** The default is `auto`; it can also be a template name, or `none`.

`auto` works from the cell's bounds and doorway, at any size. The doorway is the gate plane if there is one, else the side facing the gallery's hallway. It places every anchor but the gate:
- **Figure:** on the cell's centre line, from the doorway to the back wall, two-thirds of the way back. It faces the doorway, so it stands central and is seen straight on from the door.
- **Plaque:** on the same centre line at the back, above the figure's head where the cell is tall enough, so it hides nothing. It faces the doorway and can be read from the entry (questions 430).
- **Archive** (a barrel) and **trophy:** one each side of the figure, mirrored. Both face the centre line and are within reach of the entry.
- **Entry:** just inside the doorway on the centre line.

There is a clear one-block path from the entry to the plaque, the archive and the trophy, and nothing stands in front of the figure's face.

- **Narrow cells.** Below 5 blocks wide, the archive and trophy go against the back wall either side of the figure instead. Below 3 wide, or 3 deep, the layout is refused and listed by `/hof hall check`.
- **A template** is stamped as `/hof stamp` does, when it fits the cell's bounds. Otherwise the cell gets `auto`, and admins are told.
- **`none`** keeps today's rule: a cell without a figure isn't dealt, and the warnings in section 4 say so.

**Clearing.** "Cleared" means the cell's interior, its bounds, is set to air. The floor, walls and roof lie outside the bounds and stay. Then the layout's blocks are placed. Trust rules:
- **Saved first.** The interior is snapshotted, hashed and journalled (`CELL_CLEAR_STARTED` and `_DONE`) before anything changes. After a crash, startup finishes or rolls back from the snapshot.
- **No item is ever deleted.** A cell holding a container with items, an item frame, an armour stand or a dropped item is refused; the deal skips it, names it, and alerts admins. Seasons never deletes a real item.
- **Every clear can be undone.** Undo puts the snapshot back, if nobody has changed the cell since; otherwise it shows what changed and asks for `--force`.

**By hand** (admins, `seasons.admin.hof`):

| Command | Does |
| --- | --- |
| `/hof cell layout <cell\|gallery> [auto\|<template>] [--dry-run]` | Brings cells up to the layout by the table above. Shown as outlines first, then `confirm` |
| `/hof cell clear <cell> [--keep-anchors] [--dry-run]` | Clears a cell's interior, owned or not, with the same refusals. On an owned cell it asks the admin to confirm, naming the owner |
| `/hof cell clear undo [<cell>]` | Puts back the last clear, or that cell's last clear. `/hof undo` does the same as an admin's last Hall edit |

### 2. The figure shows during the season: "Season in progress"

- **New setting `cells.inProgressFigure`:** `skin` (default, this patch) or `none`. M14 adds `live` and makes it the default; `skin` stays an option.
- **What `skin` shows.** Once a cell has an owner and a figure anchor, everyone sees the owner's figure there all season. It reuses the late-returner placeholder renderer: the owner's skin, no gear and no items, display entities only.
- **The plaque** reads, from `messages.yml`:
  > **Alex** · Season 3 in progress
  > This cell is finished when the season ends and Alex's things are archived.
- **It follows the kit.** Moving or turning the figure or plaque with `/hof kit` or the wand redraws it for everyone at once.
- **At season end** the archive replaces the in-progress figure in the same step, so the cell never goes blank.

### 3. See, run again, rewind and finish every step

Every step that runs by itself also has a command. Each takes `--dry-run` where it changes anything, goes in the audit log, needs `seasons.admin.hof`, and is undone by its own command:

| Step | By itself | See | Run or run again | Rewind |
| --- | --- | --- | --- | --- |
| The window opens | Homecoming, a date, or before the end | `/season decorate status` | `/season decorate open` | `/season decorate close` |
| Cells get the layout | Just before each deal | `/hof hall check`, `/hof cell info` | `/hof cell layout` | `/hof cell clear undo`, `/hof undo` |
| Cells are dealt | When the window opens; at a late player's login | `/season decorate status` | `/season decorate deal` | `/season decorate undeal` |
| Dealt again in order | (never by itself) | `redeal --dry-run` | `/season decorate redeal` | `/season decorate undeal` |
| One cell's owner | (none) | `/hof cell info` | `/hof cell assign` | `/hof cell unassign` |
| Figures and plaques drawn | On every change | `/hof why <cell\|player>` | `/hof gallery render`, `/hof cell render` | (they are redrawn from the records) |
| Cells lock | At the end, `decorating.afterArchive` | `/season decorate status` | `/season decorate close` | `/season decorate open` |

- **`/season decorate status`** shows:
  - the window: open or shut, opened when and by what (Homecoming, a date, an admin);
  - the deal: its assignment and `rankBy`, and whether the ranking is finished or pending;
  - cells owned, free and short, and cells waiting for a layout or refused, with why;
  - who earned a cell and has none.

  Each line has a click to the command that fixes it.
- **`deal`** gives a cell now to everyone who earned one and has none, by each gallery's assignment, ranked included. It's the same deal the window's opening runs, on its own.
- **`redeal`** takes back every cell that was dealt (by the window, `deal` or a login) and that its owner hasn't touched since, then deals them again in order. Use it after a ranking fix, or when new cells are nearer the hub. Cells an admin assigned, and cells with anything built in them, are kept and listed.
- **`undeal [--all]`** takes back the last deal's untouched cells, or with `--all` every dealt cell nobody has built in. A rewind before trying again.
- **"Touched"** means the interior differs from the snapshot taken when the cell was dealt. The walls are already remembered at that moment (questions 342).
- **`/season decorate open` while the window is open** no longer just refuses. It says since when, and offers **[Deal now]** if anyone is waiting for a cell.

### 4. Warn before it goes wrong

The same check runs:
- in `/season status`, `/hof hall check` and `/season end --dry-run`;
- on `/season reload`;
- in the admin line when a Homecoming or decorating countdown starts;
- on the dashboard's admin page.

It reports:
- cells that will get the default layout. That's information, not a problem.
- cells that can't be dealt: with `none`, too narrow, or holding items. Each comes with a click to the fix.
- fewer cells than players (as now).
- the season having no gallery while the window will open by itself.

### 5. `/hof` from anywhere after Homecoming

- **New setting `hof.entry.anywhere`:** `never`, `after-homecoming` (the default) or `always`. While it applies, everyone skips the entry checks as holders of `seasons.hof.anywhere` do: no bed, no monster or damage check.
- **Still in force:** the rate limit, and the refusal from inside land that is locked for that player. `/hof leave` and return safety are unchanged.
- **This changes behaviour on upgrade.** After Homecoming, `/hof` stops asking for a bed. The CHANGELOG and the upgrade notice say so, and `never` restores the old behaviour.

## Two ways to run it

**A server that rolls over by itself** (`cells.defaultLayout: auto`, the default) needs nobody:
1. Homecoming or the date opens the window.
2. Untouched cells get the layout, and players are dealt cells.
3. Everyone sees in-progress figures.
4. The end archives into them, and the next season repeats this.

Anything that can't be done (a cell with items in it, too few cells) never stops the rollover. It's skipped, listed in status, and sent to admins in game and on Discord.

**TheRanch now** (window open, a figure placed by hand in each blank cell, nobody dealt). After upgrading to 1.8.2:
1. `/season decorate status` shows each cell has a figure but is missing other anchors, and that everyone is waiting.
2. Run `/hof cell layout <gallery> --dry-run`, then without `--dry-run` and `confirm`. Each cell keeps its blocks and the hand-placed figure, and gains the plaque, archive, trophy and entry around it. This step is optional: `deal` does the same.
3. Run `/season decorate deal --dry-run` to see who goes where by rank, then `/season decorate deal`.
4. To correct it:
   - `undeal` and deal again;
   - `redeal` after adding cells nearer the hub;
   - `/hof cell assign` to move one player;
   - `/hof cell clear undo` to put a cell back.
5. Finish with `/season decorate close`, or carry on to the end as usual.

## Tests

- **Unit:**
  - **`HallServiceTest`:**
    - a figureless cell is free;
    - dealing a cell with no anchors that was never owned clears it and gives the full layout;
    - a cell with a hand-placed figure keeps its blocks and figure and gains the rest;
    - a cell owned in an earlier season is never cleared;
    - a cell with items is refused and the deal moves on.
  - **`DefaultLayoutTest`:**
    - `auto` across cell sizes and doorway sides, including 7 × 7 × 6 with a gate;
    - the figure on the centre line facing the doorway;
    - the plaque readable from the entry and not hiding the figure;
    - the archive and trophy mirrored and reachable;
    - the narrow fallback, and the refusal under 3 wide;
    - a template that doesn't fit falls back to `auto`.
  - **Deals:**
    - `deal`, `redeal` and `undeal` keep assigned and touched cells;
    - `--dry-run` changes nothing;
    - each one's undo restores the owners exactly.
  - **Clear:** clear and undo restore the snapshot. Undo after a change needs `--force`. A crash between the start and done journal entries rolls back.
  - **In-progress figure:** `skin` redraws after a kit move and becomes the archive at the end; `none` draws nothing.
  - **`hof.entry.anywhere`:** each value, before and after Homecoming. Locked land still refuses.
- **Scenarios:**
  - **A105.** Untouched cells with no anchors, `ranked`, `decorating.opens: homecoming`, and no admin. The dragon dies and Homecoming comes. Every player who played is dealt a cell by rank, each laid out by `auto`, and `/season decorate status` shows it.
  - **A106.** An owner moves their figure with the kit and walks out. Another player sees the figure in the owner's skin and the "in progress" plaque. At season end the archive replaces it.
  - **A107.** With the window open and nobody dealt, an admin places a figure in each blank cell and then deals. Figures stay where placed and the other anchors appear. `undeal`, then `redeal` after adding a cell nearer the hub, puts the best player there. A decorated cell stays put.
  - **A108.** With the default `hof.entry.anywhere`, `/hof` with monsters nearby is refused before Homecoming and works after it; `never` refuses both.
  - **A109.**
    - `/hof cell clear` on a cell with a filled chest is refused and names the chest.
    - Clearing an empty one and running `/hof cell clear undo` puts it back block for block.
    - An automatic clear at a deal is undone the same way.

## Docs and spec

**Spec amendments** (once approved):
- **Validation rules.** "Every cell of a `season` gallery has a figure anchor" becomes: "a season cell is brought up to `cells.defaultLayout` when it is dealt; with `none`, a cell without a figure isn't dealt, and status and the dry run warn."
- **Assignment.** Free cells, the default layout and its placement rules, clearing never-owned cells, and `deal`, `redeal` and `undeal`.
- **Cells.** `cells.inProgressFigure`, beside the placeholder, and M14's `live` as a future value.
- **Entry conditions.** `hof.entry.anywhere`, default `after-homecoming`.
- **Commands.**
  - `/season decorate status|deal|redeal|undeal`
  - `/hof gallery render`
  - `/hof cell layout`
  - `/hof cell clear` and `clear undo`
- **Config.** `cells.defaultLayout`, `cells.inProgressFigure` and `hof.entry.anywhere`.
- **Journal.** `CELL_CLEAR_STARTED` and `CELL_CLEAR_DONE`.
- **Acceptance.** A105 to A109.
- **The decision log.** This plan's decisions.

**M14 plan:** the live figure becomes a value of `cells.inProgressFigure` and its default once shipped; `skin` stays an option.

**Docs:**
- *Decorating and cells*: the default layout, the in-progress figure, and fixing a deal (the table in section 3).
- *The Hall of Fame*: `/hof cell layout`, `clear` and `/hof gallery render`.
- *Running an event night*: a "before the dragon" check with `/season decorate status`.
- *The Hall*, entry: `hof.entry.anywhere`.
- *Upgrading*: `/hof` no longer needs a bed after Homecoming.
- Generated references, `since.json` entries for 1.8.2, the CHANGELOG, and `messages.yml` lines for the plaque, status, warnings and refusals.
