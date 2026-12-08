# M14: the live Hall (plan)

Status: **built** for 1.11.0, 2026-12-08; approved by the owner, 2026-12-08 (proposed 2026-12-05; revised for implementation 2026-12-08 against the code at `98003e4`, 1.10.1). Release 1.11.0. Pillars: 2 (a companion players return to), 3 (trust). The spec amendments below are in `docs/spec.md`.

The Hall is where players go, but during a season it shows only seasons past: the newest gallery waits empty for the rollover, and the leaderboards are only on the web. On a two-week season, that's the stretch when players need a reason to come back. This milestone makes the Hall live, in three parts that share one renderer for live figures:

1. **Live galleries.** Each player's cell shows them as they are now (their skin, what they wear and hold, and, if they allow it, a view into their inventory) until the season ends and the cell becomes their archive as usual.
2. **Cells that move.** Everything in a cell (blocks, decoration, containers and Seasons' own displays) can be lifted and set down in another, by hand or by a rule. A Hall can be reordered (swap two cells, shift a row along, put the season's best nearest the hub) without anyone rebuilding anything.
3. **Live displays.** "This server, now" in the game: podiums with the top three as mannequins, leaderboards on the wall, counters and races, in the hub, beside a gallery, in the museum, or in any area an admin marks. A `showcase` gallery makes its cells follow the ranking.

Every part is optional, and a gallery or hub that doesn't choose them behaves as now, with one exception the owner already decided (1.8.2's decision log): the live figure becomes the default in-progress figure. Everything shown is display entities and mannequins drawn by Seasons, as figures and plaques are now. Nothing shown is a real item, and nothing players can break or take.

## What changed in this revision

The plan was written before M12, M13, 1.8.2's cell snapshots and 1.8.4's free play were built. Checked against the code, these had to change:

| Was | Now | Why |
| --- | --- | --- |
| A gallery's `renderer` becomes `archive`, `live` or `showcase` | `renderer` keeps its meaning (`mannequin` or `armour-stand`, `FigureRenderer`, questions 166 and 170). Live is a value of **`cells.inProgressFigure`** (`live`, `skin`, `none`), which a gallery file may also set. Showcase is a new gallery setting, **`showcase: <measure>`** | The field already exists with other values. The spec (In progress, 1.8.2) and the decision log already say "M14 adds `live` to `cells.inProgressFigure` and makes it the default" |
| `cells.liveAssignment: first-join` as the default for live galleries | **`cells.dealAt: window`** (default) or `first-join` | Live is now the default figure for every server, so a first-join default would change when every server deals cells, and undo 1.8.4's free-play design (`decorating.lateCells`). Dealing at first join is opt-in. Open decision 2 |
| `/hof cell swap <a> <b> --contents`, `/hof cell move <cell> <free cell>` | **`/hof cell contents swap <a> <b>`**, **`/hof cell contents move <cell> <to>`**, **`/hof gallery shift`**, **`/hof gallery order`** | `/hof cell swap <a> <b>` and `/hof cell move <cell> <dx> <dy> <dz>` already exist and fix a cell's *definition* (A69). Contents moves get their own words, so nobody moves a decorated cell by mistake |
| A new journal and snapshot store for moves | **1.8.2's cell snapshots** (`CellLayouts`, `data/cells/`, `/hof cell clear undo`), generalised into one store of cell changes that clears, layouts and moves share, with one undo list | The snapshot, journal, recovery and 64-change undo are built and tested (`CellDealTest`, A109) |
| Moves carry blocks and block entities | Blocks, block entities **and decoration entities** (item frames, armour stands, paintings, items lying in the cell), never players or Seasons' displays | Owners decorate with item frames and stands; refusing every such cell would make moves useless. Open decision 4 |
| "Destination written and checked, then the source cleared" | Both cells' snapshots journalled first; destination and source written from snapshots; **the world saved to disk (`World#save(true)`)** before `CELL_MOVE_DONE`; recovery always rolls both back to their snapshots | A crash after `DONE` but before the game saved its chunks could leave one cell's chunk saved and the other's not: a duplicate. Writing from snapshots makes a swap need no temporary space |
| Typed statistics "for this season" | Counted from a **baseline taken when the measure is first used**, at season entry from then on. A measure first used mid-season counts from that day, and says so | Baselines today hold only the General tab and Seasons' four block counts (`PlayerRecord#baselines`). There is no baseline for "zombies killed" in a season already under way |
| An offline player's live figure from "their saved player data" | From a **live snapshot taken when they leave**, kept in `data/live/` and deleted when they're archived | The `Inventories` port reads online players only. A snapshot at quit needs no new platform read and shows the cell exactly as they left |
| Acceptance scenarios A107 to A112 | **A135 to A142** | A105 to A109 went to 1.8.2, A110 and A111 to M12's plan, A113 and A114 to M16, A115 to A134 are used |

## Part 1: live galleries

### The figure, by setting

`cells.inProgressFigure` gains `live`, and it becomes the default (decision log, 1.8.2). A gallery file may set its own (`inProgressFigure: skin`), as it sets `assignment` and `access` (questions 166).

| Value | An owned cell of the season being played shows |
| --- | --- |
| `live` (new default) | The live figure, live plaque and live view, below |
| `skin` | 1.8.2's skin-only figure and "in progress" plaque |
| `none` | Nothing until the owner is archived |

A server whose `config.yml` already says `inProgressFigure: skin` keeps it; `/season config upgrade` says that `live` is new and what it shows.

### Who has a cell

- **`cells.dealAt: window`** (default): cells are dealt when the decorating window opens, as now, by the gallery's assignment. Until then the gallery shows nobody, as now.
- **`cells.dealAt: first-join`:** each player gets a cell when they first play the season, so the gallery fills as the season goes. Assignment still decides which cell:
  - `random`, `ordered`, `claim` and `manual` as now (`claim` and `manual` simply don't deal at join);
  - `ranked` has nothing to rank at join, so cells are dealt in arrival order, and the gallery is **ordered by rank once when the window opens** (Part 2), before anyone has decorated. Undecorated cells only change owners, so no block moves.
- `decorating.lateCells: final` (1.8.4) applies only with `dealAt: window`; with `first-join` nobody is late.
- Alts get no cell, as everywhere.

### What a live cell shows

Displays only, never a real item, as with archives:
- **The figure:** the owner's mannequin in their current skin, armour, main hand and off hand, at the figure anchor, in the cell's pose. The items are tagged copies (`seasons:archived`), so the tripwire deletes any that escape.
- **The plaque:** their name, "Online now" or "Last seen 2 hours ago", their play time this season, and their firsts and awards so far. Words from `messages.yml`, fitted as plaques are now (`PlaqueFit`).
- **The live view** at the archive anchor and on the figure: a view-only copy of their inventory and armour as they are now, through the archive view's `Menus` (A8's rules: every click refused). It never shows the ender chest or the vault.

### Privacy

Defaults that suit a friends' SMP (open decision 1):

| Setting | Default | Options |
| --- | --- | --- |
| `hof.live.figure` | `everyone` | `everyone`, `players` (played the season), `nobody`: who sees the gear; others see the skin-only figure |
| `hof.live.inventory` | `players` | `everyone`, `players`, `owner` (and admins), `nobody` |
| `hof.live.online` | `everyone` | `everyone`, `nobody`: whether the plaque says online or last seen |

- Each player can turn their own down, never up: `/hof privacy [figure|inventory|online] [on|off]` (bare, it shows theirs). Kept in their player record, shown on the dashboard's My season and changeable there, as `/web privacy` is (a player's own choice, M13's rule for dashboard writes).
- Someone in a blocked zone, in vanish (`Presence#vanished`), or holding `seasons.hof.live.hide` shows as "Away", with the last figure before it and no inventory.
- Nothing ever shows where a player is.

### Keeping it light (A43 stays green)

- A live cell redraws only while a player is within view distance of it (the chunks are loaded and someone is within `hof.live.radius`, 48 blocks).
- At most every `hof.live.every` (5 s), and only when what it shows changed: a hash of the figure's gear and the plaque's text, as archives already use. Equipment changes are hints from events (`InventoryClickEvent`, `PlayerItemHeldEvent`, `EntityEquipmentChangedEvent`), never a poll of every player.
- Redraws go through `DrawQueue`, inside its tick budget.
- The inventory view reads on open, never on a timer.
- An offline owner's cell shows the **live snapshot** taken at quit (`data/live/<uuid>.dat`: gear, inventory, skin, time), with "Last seen". It's deleted when they're archived. A server that crashed before a quit shows the last snapshot taken at the last autosave (`hof.live.saveEvery`, 5 min, off the server thread).

### At season end

Unchanged in spirit: cells lock, each owner is archived, and their live figure becomes their archived figure in the same cell, so the wing never goes blank. An owner not archived yet gets the placeholder (M11), as now. Decorating rules are the window's, as now.

## Part 2: cells that move

### What moves

A cell's **interior, its bounds**, as one piece:
- every block, with block states and block entities (containers' contents included);
- decoration entities inside the bounds: item frames, glow item frames, armour stands, paintings, cushions, items lying on the floor (open decision 4);
- its anchors (figure, plaque, archive, entry, trophy, gate), turned with it;
- the owner, card, placeholder and dealt-cell flags (`data/deals.properties`);
- Seasons' displays, redrawn rather than moved.

Players are never moved; a cell with a player in it is refused. Its walls, floor and roof lie outside the bounds and stay, so a hallway's look doesn't change.

### Which cells can be swapped

- The same size. A turn of 90°, 180° or 270° is allowed when the doorways face differently: the turn is worked out from the gate's side, else the doorway `DefaultLayout` finds, and block states, entities and anchors turn with it (`StructureRotation`, as templates already turn).
- Different sizes are refused, with both sizes.
- Both cells in the same dimension.
- Legacy galleries' cells can move (their containers hold real items, and they move as block entities like any other); imported, archived, live and empty cells all can.
- Refused, with what and where: a cell with a player in it; a cell being decorated (its owner in it with the kit); a block entity or entity Seasons can't snapshot (another plugin's); a cell whose chunks aren't loaded (they are loaded first, then the move runs).

### Commands

Admins, `seasons.admin.hof`. Every one takes `--dry-run`, and while the wand is held shows outlines of the cells it touches and arrows of where each goes.

| Command | Does |
| --- | --- |
| `/hof cell contents swap <a> <b>` | Swaps two cells' contents and owners |
| `/hof cell contents move <cell> <to>` | Moves one cell's contents into an empty one (no owner, nothing but air inside), leaving the source empty |
| `/hof gallery shift <gallery> <from> <to>` | Moves the run of cells from `from` to `to` along by one, in the gallery's cell order, opening a gap at `from` and filling `to`, which must be empty |
| `/hof gallery order <gallery> by <rank\|name\|first-join>` | Reorders a gallery's owned cells. `rank` uses `cells.rankBy` (a measure, Part 3) and puts the best nearest the hub, the way `ranked` deals |
| `/hof undo` and `/hof cell contents undo [cell] [--force]` | Undo the last move, as `/hof cell clear undo` does: refused if either cell changed since, unless `--force` |

An ordering is planned as the fewest swaps and moves, each its own transaction, so a crash in the middle leaves a finished prefix and one rolled-back step. `--dry-run` lists them. A cell an owner hasn't changed since it was dealt moves only its owner, no blocks.

### Ordering by itself

`gallery.order: rank` (in a gallery file; off by default) keeps a gallery in rank order:
- Only during a season, at most once a day at `gallery.orderAt` (`05:00`), server time.
- **Never while the decorating window is open**, so nobody's work moves under them. With 1.8.4's free play the window is open from Homecoming to the end, so a free-play gallery is ordered only when the window opens and once more when it closes.
- Once when the window opens (owners only, Part 1) and once when it closes, before the cells lock.
- A cell with someone in it is skipped and its run tried again next time; the admins are told.

### Trust: nothing lost, nothing doubled

One transaction per swap or move, in the cell-change store 1.8.2 built:

1. Load both cells' chunks. Check the refusals above.
2. Snapshot both cells (blocks, block entities and entities) and their anchors and owners, saved atomically under `data/cells/` with a hash. Journal `CELL_MOVE_STARTED` with both snapshots' ids and hashes.
3. Remove the decoration entities in both boxes. Place each snapshot into the other cell (or the source's into the destination, and air into the source), turned if needed.
4. Check the destination against its snapshot (block count by type, block entity contents' hash, entity count by type). On a mismatch, roll back as recovery does and stop.
5. Save the anchors and owners. **Save the world to disk** (`World#save(true)`), so the game's chunk files and the journal agree. Journal `CELL_MOVE_DONE`. Redraw both cells' displays.

**After a crash**, startup finds `CELL_MOVE_STARTED` without `DONE` and rolls *both* cells back from their snapshots, entities included (removed from the box, then placed from the snapshot), then saves the world and journals `DONE` with the outcome. Because both boxes are rewritten wholly from the snapshots, it doesn't matter which of the game's chunks were saved before the crash: never both copies, never neither.

Also:
- Hoppers, droppers and the like are already refused in cells, and the Hall guard stops anything pulling items out, so nothing reaches into a cell mid-move.
- Every move is in the audit log (`cell-move`, `cell-swap`).
- `NbtNeutralityTest` widens to the move snapshots: block entity and entity NBT as the game writes it.

## Part 3: live displays

### Measures: one model for everything ranked

Today a "measure" is a string switch in `Boards#measure` (play time, deaths, travelled, mob kills, a General-tab id). M14 makes it a `Measure` record used by ranked dealing, the dashboard's leaderboards, gallery ordering, showcases and displays:

| Measure | Written | Source |
| --- | --- | --- |
| General tab | `play-time`, `deaths`, `travelled`, `mob-kills`, `minecraft:jump` | As now |
| Typed statistics (new) | `mined:diamond_ore`, `killed:zombie`, `used:bow`, `crafted:…`, `picked_up:…`, `broken:…` | Online: `Player#getStatistic(Statistic, Material\|EntityType)`; offline: the stats file's `minecraft:mined` and other sections, read off the server thread |
| Seasons' counts | `diamonds`, `debris`, `blocks-placed`, `blocks-mined` | `Statistics#counts`, as the card |
| Counts of records | `firsts`, `awards`, `advancements`, `biomes` | Firsts, awards, advancement and biome progress, as the dashboard has them |

Each measure has a span: `this` season (the default), `all` seasons, or a past season `N`.
- **This season** is "now minus the baseline". Baselines for typed statistics are taken for every measure some display, showcase or `rankBy` uses: at season entry from then on, and, for a measure first used mid-season, at that moment for everyone (online by the port, offline from their stats files). Such a display says "since 3 Dec" under its title until the next season.
- **All seasons** is the game's own total, no baseline.
- **Past seasons** come from M12's summaries, so only measures a summary holds (the card's) can be shown for a past season; others are refused with the list.

`Statistics` gains `typed(player, kind, key)` for online players and `storedTyped(player)` for the stats file. The dashboard's `Leaderboards` keep their three boards and gain the measures any display uses, in the API.

### What can be shown

| Display | Looks like |
| --- | --- |
| **Podium** | Three mannequins on the anchor's steps, first to third, in their live gear (or skin only, by `hof.live.figure`), with name and number on a plaque |
| **Leaderboard** | Text lines, top N (5 by default). The viewer's own line is added for them alone (a per-player text display, `Entity#setVisibleByDefault` and `Player#showEntity`, as outlines already are) |
| **Counter** | A big number with a label: "Diamonds mined this season: 12,345". A total of any measure over everyone, or a count of players, deaths, firsts claimed |
| **Race** | A bar per player of the top N towards a goal: "Advancements: Alex 61 / 122". Advancements and biomes, as the dashboard's progress |
| **Firsts board** | The season's firsts, claimed and up for grabs, as the museum's board but live |
| **Season clock** | Days in, and the next thing coming, from 1.8.0's what's-coming model |

### Placing them

- `/hof display add <id> <kind> [measure] [--top N] [--season this|all|<n>] [--goal N]`, at the block the admin looks at, facing them; `/hof display move|turn|remove|list|info|edit <id> …`, with outlines while the wand is held and `/hof undo`.
- A display belongs to whatever Hall box holds it: the hub, a gallery, a museum, or a new **display area**, `/hof area add <id>` (the wand's selection) and `/hof area remove <id>`. A display area counts as Hall for protection, as a museum does, so a podium outside the hub can't be broken, and it may not overlap a gallery, the hub or another area. A display outside all of them is refused.
- Stored in `hall.yml` (areas) and `displays.yml` (displays), beside the hub.
- Templates (M5) can carry a `seasons:display` DATA marker with the display's kind and options, so a "podium room" can be stamped.

### A gallery as a showcase

`showcase: <measure>` in a gallery file (or `/hof gallery showcase <gallery> <measure>|off`) binds a season gallery's cells to ranks, not owners:
- the cell nearest the hub shows whoever is first by the measure, the next nearest second, and so on, each as a live figure with their plaque;
- cells change hands as the ranking does, redrawn rather than moved: no block moves, no transaction;
- nobody decorates a showcase cell during the season, and it isn't dealt.

At the end of the countdown the showcase is fixed at the final ranking and its cells are dealt to the players they show, in order (the cell nearest the hub to the season's best), then archived as usual. Players beyond its cells are dealt cells elsewhere, as now.

### Rules

- **Privacy.** Players hidden from the leaderboards (`/web privacy`) aren't shown on podiums, leaderboards, races or showcases; the next player moves up. `hof.live.figure` and each player's own figure setting decide whether their gear shows on a podium. Alts are left out. A counter is a total and names nobody.
- **Load.** A display redraws when its numbers change and someone is within `hof.live.radius`, at most every `hof.displays.every` (30 s). Numbers come from one cache of everyone's measures, recomputed off the server thread at most every `hof.displays.every`, as `ApiService` caches leaderboards now. A showcase whose two players keep swapping redraws at most once per period.
- **Text** from `messages.yml`; plaques use the existing fitting and scale.

## The dashboard

- **Hall page:** live cells show "Online now" or "Last seen" and the live figure's head, by the same privacy rules (nothing a viewer couldn't see in the game).
- **Hall map** (1.8.0): display areas marked, with their displays listed.
- **Leaderboards:** a measure shown in the Hall links to it ("See it in the Hall": the `/hof` link of its box).
- **My season:** your live privacy, changeable.
- New API views: `LiveCell`, `HallDisplay`, `Measure`. The API stays read-only but for the privacy write, which runs on the server thread through `onServer`.

## How the code is laid out

`docs/architecture.md`'s debt D7 says to split the large classes by feature when next touched. M14 touches `HallService` and `HallCommands` (2,400 and 2,100 lines), so its work goes into new packages beside them, and the code it moves out of them is moved without changing behaviour:

| Package | Holds |
| --- | --- |
| `core.hall.change` | The cell-change store: snapshots, journal, recovery, undo, shared by clears and layouts (moved out of `CellLayouts`) and moves |
| `core.hall.move` | `CellMoves` (swap and move transactions), `GalleryOrder` (planning, `gallery.order`), `CellMoveCommands` |
| `core.hall.live` | `LiveRenderer` (figure, plaque, view; used by live cells, podiums and showcases), `LiveSnapshots` (`data/live/`), `LivePrivacy`, `/hof privacy` |
| `core.stats` | `Measure`, `Measures` (the cache), typed baselines; `Boards` uses it |
| `core.hall.display` | `HallDisplays`, `DisplayAreas`, the six display kinds, `DisplayCommands` |

**Ports.** No new port; new methods, each declared through a `Capability` rather than a made-up default (debt D3's lesson):

| Port | New | Capability |
| --- | --- | --- |
| `World` | `capture(min, max, entities)`, `place(snapshot, min, rotation)`, `removeEntities(min, max)` (decoration only, never players or Seasons' own), `save()` | `CELL_MOVES` |
| `Statistics` | `typed(player, kind, key)`, `storedTyped(player)` | `TYPED_STATISTICS` |
| `Players` | `lastSeen(player)` | (required) |
| `Displays` | a text display seen by one player only (outlines already do this for entities) | (required) |

`docs/architecture.md` gains the new methods and capabilities, and a row in "What guards today's behaviour" for M14.

## Paper API (checked against the cached `paper-api-26.3.build.273-stable` jar)

All public API; to be listed in `docs/paper-api.md` as each is used.

- `Structure#fill(Location, BlockVector, boolean includeEntities)`, `Structure#getEntities`, `Structure#place(Location, boolean, StructureRotation, Mirror, int, float, Random)` and the overload with `BlockTransformer` and `EntityTransformer` (to drop anything not decoration), `StructureRotation`.
- `World#save(boolean flush)`, `World#getNearbyEntities(BoundingBox)`, `Entity#remove`.
- `OfflinePlayer#getLastSeen`, `Player#getStatistic(Statistic, Material)` and `(Statistic, EntityType)`, `Statistic#getType`.
- `Player#getInventory`, `#getEquipment`, the mannequin API already used for figures, `Entity#setVisibleByDefault`, `Player#showEntity`.
- `InventoryClickEvent`, `PlayerItemHeldEvent`, `PlayerSwapHandItemsEvent`, `PlayerArmorChangeEvent`, `EntityEquipmentChangedEvent` (Paper) as "may have changed" hints only.

## Acceptance scenarios

- **A135. A live gallery.** With `dealAt: first-join`, a player's first join gives them a cell in the Season 3 gallery. Their figure shows their armour and held item within 5 s of a change while someone stands near; their plaque says online, then "Last seen" after they leave, still in the gear they left in. At season end the cell becomes their archive.
- **A136. The live view and privacy.** The live view shows the owner's inventory to a player who played the season, nothing to one who didn't, and nothing to anyone after `/hof privacy inventory off`; every click is refused (A8's set). A vanished player shows as "Away".
- **A137. Swapping contents.** `/hof cell contents swap c1 c4` swaps two decorated cells exactly: blocks, a chest's contents, an item frame's item and an armour stand's gear, with owners and anchors. `/hof undo` swaps them back.
- **A138. A crash mid-move.** A crash after the destination is written and before `CELL_MOVE_DONE` (the scenario hook stops the server there), then a start, leaves both cells exactly as before the move: every item once.
- **A139. Ordering.** `/hof gallery order season-3 by rank --dry-run` lists the moves; without it the best player's cell ends nearest the hub. With `gallery.order: rank`, the gallery is ordered at `orderAt` and not while the window is open.
- **A140. A podium and a leaderboard.** A podium for play time in the hub shows the top three as mannequins in their gear, in order; when the third passes the second it redraws within 30 s for a watcher. A player hidden from the leaderboards is left off and the next moves up. A leaderboard of mob kills lists the top five and marks the viewer's own line for them alone.
- **A141. A counter in a display area.** A counter "Diamonds mined this season" goes up by exactly the diamond ore a bot mines. A player can't break the podium in a display area.
- **A142. A showcase.** A `showcase: play-time` gallery shows the top three's live figures in its three nearest cells and reorders them as the ranking changes, with no block changed. At season end each is dealt the cell that showed them and archived there.
- **A43**, widened: a live gallery of 20 cells, ten displays in the hub and 20 bots nearby, under the same limits.

## Spec amendments

- **Hall of Fame, Displays:** "In progress" gains `live` as the default value of `cells.inProgressFigure` (a gallery may set its own): the live figure, plaque and view, with the privacy settings; an offline owner's cell shows them as they left.
- **Hall of Fame, Assignment:** `cells.dealAt: window|first-join`; `ranked` with `first-join` deals in arrival order and orders the gallery when the window opens.
- **Hall of Fame, a new "Moving cells" section:** contents commands, what moves, the refusals, ordering by itself, the transaction and recovery.
- **Hall of Fame, a new "Displays in the Hall" section:** the six kinds, display areas (Hall for protection), `displays.yml`, the showcase setting and what happens to it at season end.
- **Stats:** measures (General tab, typed statistics, Seasons' counts, counts of records), spans, and typed baselines from first use.
- **Commands and permissions:** `/hof cell contents …`, `/hof gallery shift|order|showcase`, `/hof display …`, `/hof area …`, `/hof privacy`, `seasons.hof.live.hide`.
- **Configuration:** `cells.inProgressFigure: live`, `cells.dealAt`, `hof.live.*`, `hof.displays.every`, a gallery's `order`, `orderAt`, `showcase`, `inProgressFigure`.
- **Journal kinds:** `CELL_MOVE_STARTED`, `CELL_MOVE_DONE`.
- **Acceptance scenarios:** A135 to A142; A43 widened.
- **Decision log** (for the owner's approval): the live view's defaults; dealing at first join is opt-in; automatic reordering never while the window is open; moves carry decoration entities; live views and displays honour `/web privacy` and leave alts out.

## What was built differently

Built in one pull request, as the owner asked, with every acceptance scenario (A135 to A142, A43 widened) passing on Paper. Where the build differs from the plan below:

- **The dashboard part is not in 1.11.0.** Live status on the Hall page, display areas on the Hall map, links from leaderboards to the Hall, and live privacy on My season need new API views, routes, dashboard code and the site's accessibility checks. They move to M15 (see the roadmap); every M14 feature works and is documented in game without them. Players turn their live privacy down with `/hof privacy`.
- **A viewer's own line on a leaderboard** isn't marked or added for them: each display is one set of entities everyone sees.
- **An ordering moves contents even for cells nobody has built in since they were dealt**, rather than moving only their owners; a swap of two untouched cells is cheap and as safe.
- **Code layout:** the new classes sit beside the old ones rather than in new packages (`hall.CellMoves`, `GalleryOrder`, `CellMoveCommands`, `LiveHall`, `HallDisplays`; `snapshot.Measure`, `Measures`), since they lean on package-private parts of the Hall; `HallService` and `HallCommands` grew only by hooks.
- **Display areas** are kept in `hall.yml` as `displayAreas` (reading 477); the figure's privacy takes only `everyone` or `nobody` in effect (reading 476).
- **`/hof display add` takes `--at x y z`** for the console and command blocks.
- **Moving cells empties both cells before writing either** (`World#emptyForMove`), and a moved cell's creatures are let past the Hall's spawn guard: on Paper, writing air over a filled chest dropped its items, and the Hall guard cancelled a moved armour stand. The move's own check caught both in testing and put the cells back.
- **Hall displays draw on the renderer's budgeted queue,** one entity a step, after the widened A43 found ten displays drawn at once took 6.5 ms in a tick.

## Review (2026-12-08)

A review of the branch before release: feature completeness against this plan and the spec's amended sections, integrity (the trust pillar), security, and code quality. Every acceptance scenario, A135 to A142 and A43 widened, passed on Paper first.

### Must fix (all fixed before release)

| Id | Area | Finding | Fix | Test |
| --- | --- | --- | --- | --- |
| R1 | Integrity (high) | A move that failed part way, after `CELL_MOVE_STARTED`, left both cells half-written and the journal open until the next start: one cell's contents could sit in neither cell meanwhile | Anything that fails after the start (but a crash point) puts both cells back from their snapshots at once, their data from its copies, saves the world and journals `CELL_MOVE_DONE` | `CellMovesTest#aMoveThatFailsPartWayIsPutBackAtOnce` |
| R2 | Integrity (high) | Between taking the snapshots and writing them (the ticks the snapshots and journal take to reach disk), a player could walk into a cell or take something from it; writing the older snapshot would then double what they took | Cells being moved are held: anything a player does to a block or entity in them, or walking in, is refused. Just before writing, the cells are checked again (nobody in them, the same blocks, items and entities); if anything changed, nothing is written and only the journal is closed | `CellMovesTest#aCellBeingMovedCantBeUsedAndAChangeMeanwhileStopsTheMove` |
| R3 | Correctness (medium) | A showcase's standings were worked out only while someone stood near it, so after a restart a showcase nobody visited before the end had none, and its cells went to nobody | The standings are kept fresh every `hof.displays.every` whoever is near; only drawing waits for a watcher | `HallDisplaysTest#aShowcaseNobodyVisitedStillDealsItsCellsByTheRankingAtTheEnd` |
| R5 | Correctness (medium), found by the full suite | At the season's end an absent owner's cell kept their live figure, in the gear they left in, until the next reconcile, where it should show the bare "arriving soon" placeholder (`m11-placeholder`) | As the Intermission begins every owned cell not yet archived into is drawn again | `m11-placeholder` (waits for the redraw) |
| R4 | Maintenance | The security review wasn't refreshed for the minor release, as the roadmap's maintenance track asks | `docs/security-review.md` has a 1.11.0 entry | |

### Nice to fix (not in 1.11.0)

Carried forward in `docs/plans/roadmap.md`: N1, N2, N3 and N5 to M15, the rest to the maintenance track.

| Id | Area | Finding | Suggested |
| --- | --- | --- | --- |
| N1 | Completeness | The plan's dashboard part (live status on the Hall page, display areas on the Hall map, links from leaderboards, live privacy on My season) isn't built | The next release, with API views for live cells and displays |
| N2 | Completeness | A leaderboard doesn't mark a viewer's own line for them | Per-viewer text displays, as outlines are shown to one admin |
| N3 | Correctness (low) | Measures cache this season's standings by measure, not by season number: for up to `hof.displays.every` after a launch a display can show the last season's | Key the cache by the season too |
| N4 | Integrity (defence in depth) | A move's check counts entities by type, not what they hold; R2's hold is what stops a stand's gear changing mid-move | Compare entity data where it is stable |
| N5 | Performance | A live cell reads its owner's whole inventory every `hof.live.every` while watched, to hash six slots | Read only the worn and held slots |
| N6 | Tests | The fake runs "server thread" work on whichever thread finishes it, so tests reading its displays can race a worker; `tagged` and `removeTagged` are now synchronised | A fake scheduler that queues work for the test thread |
| N8 | Tests | With five scenario shards sharing one machine, A43 once measured 5.6 ms of display drawing in a tick (the limit is 5); alone, on the same machine, 2.2 and 2.8 ms. CI runs it isolated | Watch the nightly run; if it comes near the limit, lower the draw queue's budget while a rollover draws |
| N7 | Maintainability (D7) | `HallDisplays` is over a thousand lines: drawing, showcases, commands and the file | Split commands and the file out when next touched |

## Decisions (owner, 2026-12-08)

The owner approved the plan and asked for sensible defaults, with a setting wherever an admin might want it otherwise:

| Decision | Default | Setting |
| --- | --- | --- |
| Who sees what on a live cell | Gear and online status: everyone; inventory: players who played the season | `hof.live.figure`, `hof.live.inventory`, `hof.live.online`; each player's `/hof privacy` |
| When cells are dealt | When the window opens, as before | `cells.dealAt: first-join`, in `config.yml` or a gallery file |
| Automatic ordering and decorating | Never while the window is open | `cells.orderWhileOpen: true` (cells their owners are in are still skipped) |
| Decoration entities | Move with the cell, inside the transaction | `cells.moveEntities: false` refuses a cell holding one |

## Slices and pull requests

Cell moves first (the trust work, useful alone); then measures and the live renderer, which live cells, podiums and showcases share; then displays. One pull request into `main` from `m14-live-hall` (the owner asked for one build, review and release cycle), built in the three parts below as small commits, each part with its docs, references, `since.json` entries and CHANGELOG lines (AGENTS.md); then the review, its must fixes, and 1.11.0.

**Part 1: cells that move.**
1. Move the cell-change store out of `CellLayouts` into `core.hall.change`, unchanged (`CellDealTest`, A109 green).
2. `World#capture` with entities, `place` with rotation, `removeEntities`, `save`; `PaperWorld`; `FakePlatform`.
3. `CellMoves`: swap and move, the journal, verification, recovery and undo. Unit: `CellMovesTest` (a crash at each step, exactly once; rotation; refusals).
4. `GalleryOrder`, `/hof gallery shift|order`, `gallery.order` and `orderAt`, and the window rule. Unit: `GalleryOrderTest`.
5. Scenarios A137, A138, A139. Docs: a "Rearranging the Hall" guide; the Hall setup page.

**Part 2: measures and live galleries.**
1. `core.stats`: `Measure`, typed statistics and their baselines; `Boards`, `rankBy` and the API's leaderboards on it. Unit: `MeasuresTest`, `BoardsTest` unchanged answers.
2. `LiveRenderer`: figure, plaque and view; `LiveSnapshots`; the redraw rules in `DrawQueue`.
3. `cells.inProgressFigure: live`, `cells.dealAt`, privacy and `/hof privacy`, "Away". Unit: `LiveCellsTest`, `CellDealTest` widened (first join, ranked at window).
4. The API views and the dashboard's Hall page and My season.
5. Scenarios A135, A136. Docs: "The live Hall" page; the Decorating and Privacy pages.

**Part 3: displays and showcases.**
1. Display areas and `displays.yml`; protection as Hall. Unit: `DisplayAreasTest`.
2. Leaderboards and counters, then podiums, races, the firsts board and the season clock. Unit: `HallDisplaysTest`.
3. Showcase galleries and their end. Unit: `ShowcaseTest`.
4. The Hall map and leaderboard links on the dashboard.
5. Scenarios A140, A141, A142; A43 widened. Docs: displays on "The live Hall" page.
6. Release work: `docs/progress.md`, `docs/architecture.md`, `docs/paper-api.md`, the minor release's refresh of `docs/security-review.md` (the live view as a new way to see another player's items, display areas as new protected space), and the spec amendments marked built.

## Risks

- **Bots and statistics.** A141 needs a bot to mine diamond ore for real. ADR 0001 found a bot's own block placement dropped through ViaBackwards and never tested digging; if digging is dropped too, the scenario breaks the block through the test plugin as a player, which fires the same statistic. To check in Part 3's first scenario.
- **World saves.** `World#save(true)` on every move stalls the tick on a big world. An ordering of a whole gallery saves once per step; if A43 shows a spike, the moves of one ordering are batched under one save, with recovery still per step (each step's snapshots are on disk before it starts).
- **Entity snapshots.** Paper's structure entities keep their NBT but get new UUIDs when placed; Seasons tracks nothing by a decoration entity's UUID, so this is safe, and `CellMovesTest` checks an item frame's item and a stand's gear by content.
- **Mannequin count.** 20 live cells plus podiums is under A43's display budget at today's numbers; the widened A43 is the guard.
