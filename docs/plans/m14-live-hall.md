# M14: the live Hall (plan)

Status: **proposed**, 2026-12-05. Release 1.11.0. Pillars: 2 (a companion players return to), 3 (trust).

The Hall is where players go, but during a season it shows only seasons past: the newest gallery waits empty for the rollover, and the leaderboards are only on the web. On a two-week season, that's the stretch when players need a reason to come back. This milestone makes the Hall live, in three parts that share one renderer for live figures:

1. **Live galleries.** An optional `live` format for a gallery: each player's cell shows them as they are right now (their skin, what they wear and hold, and, if they allow it, a view into their inventory) until the season ends and the cell becomes their archive as usual.
2. **Cells that move.** Everything in a cell (blocks, decoration, containers and Seasons' own displays) can be lifted and set down in another, by hand or by a rule. A Hall can be reordered (swap two cells, shift a row along, put the season's best nearest the hub) without anyone rebuilding anything.
3. **Live displays.** "This server, now" in the game: podiums with the top three as mannequins, leaderboards on the wall, and counters and races of what the server has done this season, in the hub, beside a gallery, in the museum, or in any area an admin marks. A `showcase` gallery makes its cells follow the ranking.

Every part is optional: a gallery or a hub that doesn't choose them behaves exactly as now. Everything shown is display entities and mannequins drawn by Seasons, as figures and plaques are now. Nothing is a real item, and nothing players can break or take.

## Part 1: live galleries

**Choosing it.** A gallery's renderer becomes `archive` (now, the default) or `live`: `/hof gallery renderer <gallery> live`, or `renderer: live` in its file. Only a gallery of the season being played can be live. At season end it turns back to `archive` by itself, as each owner is archived into it.

**Who has a cell.** A live gallery needs owners during the season, not at the decorating window:
- With `cells.liveAssignment: first-join` (the default for live galleries), each player gets a cell when they first play the season, by the gallery's assignment (`random`, `ordered` or `ranked`).
- With `window`, they get a cell when the window opens, as now, and the cell shows nobody before then.

**What a live cell shows.** Displays only, never a real item, as with archives:
- **The figure:** the player's mannequin in their current skin, armour, main hand and off hand, posed at the figure anchor.
- **The plaque:** their name, "Online now" or "Last seen 2 hours ago", their play time this season, and their firsts and awards so far.
- **The live view** at the archive anchor: clicking it opens a view-only copy of their inventory and armour as they are now, like the archive view. It never shows the ender chest or vault.

**Privacy, with defaults that suit a friends' SMP:**

| Setting | Default | Options |
| --- | --- | --- |
| `hof.live.figure` | `everyone` | `everyone`, `players` (played the season), `nobody` |
| `hof.live.inventory` | `players` | `everyone`, `players`, `owner` (and admins), `nobody` |
| `hof.live.online` | `everyone` | whether the plaque says online or last seen |

- Each player can turn their own down, never up, with `/hof privacy figure|inventory|online off|on`. It's kept in their record and shown on the dashboard's My season.
- Someone in a blocked zone, in vanish (as `Presence` already reads it), or holding `seasons.hof.live.hide` shows as "Away", with no inventory.
- Nothing ever shows where a player is.

**Keeping it light (A43 must stay green):**
- A live cell redraws only while a player is within view distance of it.
- It redraws at most every `hof.live.every` (5 s), and only when what it shows changed: a hash of the figure's gear and the inventory, as archives already use.
- An offline player's cell shows the state from when they left (their saved player data), with "Last seen".
- The inventory view reads on open, never on a timer.

**At season end** (unchanged in spirit): cells lock, each owner is archived, and their live figure becomes their archived figure in the same cell, so the wing never goes blank. A live cell's decoration rules are the decorating window's, as now: owners decorate when it's open.

## Part 2: cells that move

**What moves.** A cell's interior, its bounds, as one piece:
- every block, with block states and block entities (containers' contents included);
- its anchors (figure, plaque, archive, entry, trophy, gate);
- Seasons' displays, redrawn rather than moved;
- the owner, card and placeholder flags.

Its walls and shell outside the bounds stay, so a hallway's look doesn't change.

**When cells can be swapped.** The two cells must be the same size and shape. A turn of 90°, 180° or 270° is allowed when the doorways face differently; anchors and block states turn with it. The wand's existing rotation handles block states. Cells of different sizes can't be swapped, and are refused with their sizes.

**Operations** (admins, `seasons.admin.hof`):

| Command | Does |
| --- | --- |
| `/hof cell swap <a> <b> --contents` | Swaps two cells' contents and owners. Today's `swap` moves only the tag, so `--contents` is new |
| `/hof cell move <cell> <free cell>` | Moves one cell's contents into an empty one, leaving the source empty |
| `/hof cell shift <gallery> <from> <to>` | Moves a run of cells along by one, opening a gap at `from` and filling `to`, like inserting into a row |
| `/hof cell order <gallery> by <rank\|name\|season\|tagged> [--dry-run]` | Reorders a gallery's owned cells. `rank` uses `cells.rankBy` and puts the best nearest the hub |

- Every operation has `--dry-run` and an outline preview while the wand is held.
- Every operation works for any kind of cell: legacy (hand-built, imported), archived and live.

**Ordering by itself.** `gallery.order: rank` (off by default) keeps a gallery in rank order:
- During a live season, at most once a day, at `gallery.orderAt` (such as 05:00), and only cells nobody is standing in or decorating.
- Never while the decorating window is open, so nobody's work moves under them.
- Once more when the window closes, before the cells lock.

**Trust: nothing is lost or duplicated.**
- A move is a journalled transaction. `CELL_MOVE_STARTED` records both cells' contents as structure snapshots, hashed. The destination is written, checked against the snapshot, and only then is the source cleared, then `CELL_MOVE_DONE`.
- After a crash, startup finishes or rolls back from the snapshots: never both copies, never neither.
- Containers move as block entities, inside the transaction, not as items in anyone's hands.
- Hoppers, droppers and the like are already refused in cells. A cell whose block entities Seasons can't snapshot (another plugin's) is refused, with the blocks named.
- Every move is in the audit log, and `/hof undo` undoes the last one.
- A cell with a player in it, or one being decorated, is refused or waits.
- A swap never crosses dimensions.

## Part 3: live displays

### What can be shown

| Display | Looks like | Data |
| --- | --- | --- |
| **Podium** | Three mannequins on steps, first to third, each in their current gear (or skin only), with name and number on a plaque | Any leaderboard measure: play time, deaths, distance, mob kills, a statistic, a first count, an award |
| **Leaderboard** | A wall of text lines, top N (5 by default), the viewer's own line marked for them | As podium |
| **Counter** | A big number with a label: "Diamonds mined this season: 12,345", "Dragons slain: 3" | A server-wide total of any statistic, or a count of firsts claimed, players, deaths |
| **Race** | A bar for each of the top N towards a goal: "Advancements: Alex 61 / 122" | Advancement and biome counts, as the dashboard's progress |
| **Firsts board** | The season's firsts, claimed and up for grabs | As the museum board, live |
| **Season clock** | Days in, and the next thing coming, from 1.8's what's-coming model | Season state |

A measure can be **this season** (the default), **all seasons**, or a **past season**, so a museum can hold "Season 2's top three" forever.

### Placing them

- `/hof display add <id> <kind> [measure] [--top N] [--season this|all|N]` at the block an admin is looking at. The wand's menu offers the same, and `/hof display` has `move`, `turn`, `remove`, `list`, `info` and `edit`, with the outlines and undo of any Hall edit.
- A display belongs to the Hall's hub, a gallery, the museum, or a new **display area**: `/hof area add <id>` with two wand corners, anywhere near the Hall. A display area counts as Hall for protection, as a museum does, so a podium outside the hub can't be broken.
- Templates (M5) can carry display anchors, so a "podium room" can be stamped.

### A gallery as a showcase

`renderer: showcase` (beside `archive` and Part 1's `live`) turns a gallery's cells into displays bound to ranks, not owners:
- cell 1 shows whoever is first by the gallery's measure, cell 2 second, and so on, each as a live figure with their plaque;
- cells change hands as the ranking does, redrawn rather than moved, so no blocks move.

This gives a "hall of the current leaders" with no decorating. A gallery can be `showcase` during the season and become `archive` at the end, as live galleries do.

### Rules

- **Privacy.** Players hidden from the leaderboards with `/web privacy` aren't shown on podiums, leaderboards or races; the next player moves up. Alts are left out, as everywhere. A counter is a total and names nobody.
- **Load.** A display redraws when its numbers change and someone is within view distance, at most every `hof.displays.every` (30 s). Totals come from the same statistics the leaderboards use, read off the server thread and cached, as `ApiService` does now. Offline players' statistics come from their stats files, already read for leaderboards.
- **Statistics beyond the General tab.** Paper's `Player#getStatistic(Statistic, Material|EntityType)` for online players, and the stats files for offline ones, give "diamond ore mined", "zombies killed" and so on. The Statistics port gains `typed(player, statistic, key)`.
- **Text** from `messages.yml`, plaques with the existing fitting and scale.

### Dashboard

The Hall map (1.8.0) marks display areas and lists their displays. A podium or counter can be linked from the dashboard's matching leaderboard ("See it in the Hall").

## Paper API (to check against the cached jar)

- `Player#getInventory`, `#getEquipment`, `PlayerProfile`, the mannequin API already used for figures
- `PlayerInventory` events (`InventoryClickEvent` and similar) as "may have changed" hints only
- `StructureManager` / `Structure#fill` and `#place` with rotation for cell contents, which `Stamper` already uses for templates
- `BlockState#copy`, `TileState`. To be listed in `docs/paper-api.md` as used.

## Acceptance scenarios

- **A107.** A live Season 3 gallery: a player's first join gives them a cell. Their figure shows their armour and held item within 5 s of a change while someone stands near; their plaque says online, then "Last seen" after they leave.
  - The inventory view shows their inventory to a player, nothing to an anonymous viewer, and nothing to anyone after `/hof privacy inventory off`.
  - At season end the cell becomes their archive.
- **A108.** `/hof cell swap c1 c4 --contents` swaps two decorated cells, a chest's contents included, exactly. A crash after the destination is written and before the source is cleared leaves exactly one of each after recovery. `/hof undo` swaps them back.
- **A109.** `/hof cell order season-3 by rank --dry-run` lists the moves; without `--dry-run` the best player's cell ends nearest the hub. `gallery.order: rank` reorders once at `orderAt` and never while the window is open.
- **A110.** A podium for play time in the hub shows the top three as mannequins in their gear, in order. When the third player passes the second, the podium redraws within 30 s for a watcher. A player who hides from the leaderboards is left off.
- **A111.** A counter "Diamonds mined this season" goes up by exactly the diamonds two bots mine; a leaderboard of mob kills lists the top five; a display area protects its podium from a player breaking it.
- **A112.** A `showcase` gallery shows the top three players' live figures in cells 1 to 3, and reorders them as the ranking changes, with no block moved. At season end it becomes an archive gallery.
- **A43** is widened with a live gallery of 20 cells, ten displays in the hub, and 20 bots nearby.

## Spec amendments

- Hall of Fame: galleries have a renderer, `archive` or `live`. Live cells are display-only views of a player's current state, with privacy settings. At season end they become archives.
- Cells: contents can be moved, swapped, shifted and ordered, in journalled transactions. `gallery.order` keeps a gallery ordered.
- Journal kinds: `CELL_MOVE_STARTED`, `CELL_MOVE_DONE`.
- The decision log, for the owner's approval: live views of inventories (who sees what by default), and automatic reordering (when, and never during decorating).
- Hall of Fame: displays (podium, leaderboard, counter, race, firsts board, season clock), display areas that count as Hall, and the `showcase` renderer.
- Stats: server-wide totals and typed statistics (mined, killed, used) as measures.
- Decision log: live views and displays honour `/web privacy` and leave alts out.

## Slices

Cell moves first (the trust work, useful alone), then the live renderer, which both live galleries and displays use.

1. Cell content moves (swap, move, shift) with the journal, recovery and undo.
2. Ordering, by command and then by itself.
3. The live renderer: live figures and plaques, shared by live cells, podiums and showcases.
4. Live galleries: the inventory view, privacy, and assignment at first join.
5. Typed statistics and server totals, with one measure model shared by awards, ranking, leaderboards and displays.
6. Displays: leaderboards and counters, then podiums, races, the firsts board and the season clock, then display areas.
7. Showcase galleries.
8. The dashboard: live cells on the Hall page, display areas on the Hall map, and links from leaderboards.
9. Docs: "The live Hall" page, a "Rearranging the Hall" guide, and the Hall and Decorating pages.
