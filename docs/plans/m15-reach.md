# M15: reach (plan)

Status: **built** for 1.12.0, 2026-12-08; **approved** by the owner, 2026-12-08, with every recommended answer to the open decisions (proposed the same day, against the code at `e610c08`, 1.11.0). Release 1.12.0. Pillars: 4 (reach), 2 (a companion players return to); it must not set back 3 (trust). Nothing here changes `docs/spec.md` until the owner approves this plan; the amendments are listed at the end.

1.11.0 made the Hall live in the game, but its dashboard part and four review findings were left over (`docs/plans/m14-live-hall.md`, "What was built differently" and N1 to N8). This milestone finishes that first, then takes Seasons to the servers it can't reach today: servers that run their scoreboards and tab lists on PlaceholderAPI, their permissions on LuckPerms, their maps on squaremap, Pl3xMap or Dynmap, their players in other languages, and their protection beside WorldGuard and CoreProtect.

Eight parts, in the order they're built (grouped into six slices at the end):

1. **The live Hall, finished** (carried from M14: N1, N2, N3, N5, and N7 because N2 touches it; the 100-player scenario the maintenance track wants before M15).
2. **One thread-safe view of the season** that placeholders and contexts share.
3. **PlaceholderAPI.**
4. **LuckPerms contexts.**
5. **`SeasonEnded`,** the last API event.
6. **More maps:** squaremap, Pl3xMap and Dynmap beside BlueMap.
7. **Translations:** per-player language in game and on the dashboard.
8. **WorldGuard and CoreProtect coexistence.**

Every integration is optional, as the spec's Integrations section requires: Seasons runs fully without any of them, and each loads only when its plugin is present.

## What this plan checked in the code

| Finding | Where | Consequence for the plan |
| --- | --- | --- |
| The measures cache is keyed `measure@span`, with no season number | `snapshot.Measures#board` | N3 is real: just after a launch, `this` can return last season's board for up to `hof.displays.every` |
| A live cell hashes its gear from a whole-inventory snapshot | `hall.LiveHall` (`inventories().snapshot(player)`, l. 291) | N5: a six-slot read on the `Inventories` port |
| `Displays` has per-viewer `outline` and `preview`, but no per-viewer text | `core.port.Displays` | N2 needs a new port method; M14's plan listed it but the build skipped it |
| The API has `hallMap`, `hallPlan`, `leaderboards`, but nothing for live cells, displays or measures | `api.SeasonsApi` (API 1.10.0) | New views and a version bump to 1.12.0 |
| API events are a sealed interface delivered by `subscribe` | `api.event.SeasonsEvent` | Adding `SeasonEnded` breaks exhaustive switches in other plugins at compile time; see Part 5 |
| `Messages` holds one map of templates; `Message` carries the resolved template, not its key | `core.message` (1,252 `get` and 211 `text` call sites) | Translations change what a `Message` is: it must carry its key so it can be resolved for each recipient |
| The dashboard's strings already go through `app.t(key)` from Seasons Web's `messages.yml` | `web/.../dashboard/*.mjs` | The dashboard needs a table per language, not new plumbing |
| `PaperMaps` picks BlueMap or `MapPublisher.NONE`; debt D4 says to name the publisher when a second map arrives | `adapters/paper/PaperMaps`, `docs/architecture.md` | Part 6 fixes D4 |
| `ArchitectureTest` fails if the core names a plugin other than Chunky | `docs/architecture.md`, D2 | Every new integration's plugin name stays in `integrations` or the adapter |

## Part 1: the live Hall, finished

### 1a. The dashboard part (N1)

Designed in the M14 plan's "The dashboard"; built here as designed, with the readings below.

**API** (Seasons API 1.12.0; defaults for older Seasons, as every addition since 1.2 has):

| Addition | Holds |
| --- | --- |
| `LiveCell` | Season, gallery, cell id, owner's name, `status` (`ONLINE`, `LAST_SEEN` with the instant, `AWAY`, `HIDDEN`), whether a head can be shown. No gear and no inventory |
| `HallDisplay` | Id, kind, measure id, span, the box it's in (hub, gallery, museum or display area, by name), and its place on the Hall map in the same hub-relative frame `HallMap` already uses. Never world coordinates |
| `MeasureView` | A measure's id, its words (from `messages.yml`), its span, and "since" if it counts from first use (reading 479) |
| `liveCells(int season, Optional<UUID> viewer)` | The season's live cells as that viewer may see them |
| `hallDisplays()` | Display areas and displays, for the Hall map |
| `measures()` | Every measure some board, display or showcase uses |
| `livePrivacy(UUID)`, `setLivePrivacy(UUID, Part, boolean)` | A player's own three settings; the write runs on the server thread through `onServer`, as `setLeaderboardHidden` does |

**Privacy on the web is never wider than in game.** A live cell's status is shown to a viewer only if both allow it: `hof.live.online` and the player's own `/hof privacy online`, and web.yml's visibility for who's online (an anonymous visitor sees a status only where web.yml shows anonymous visitors who's online). Players hidden with `/web privacy` show no status. The live view (the inventory) is never on the web: it stays a thing you open in the Hall.

**Routes** (Seasons Web):
- `GET /api/v1/hall/{season}/live` and `GET /api/v1/hall/displays`, cached as `hall/map` is.
- `GET` and `POST /api/v1/me/live-privacy`, logged in, with the CSRF token, audited (`live-privacy`), rate limited as `/web privacy`'s route is.

**Dashboard:**
- **Hall page:** each live cell shows "Online now", "Last seen 2 hours ago" or "Away", with the owner's head, beside the plan's tile.
- **Hall map:** display areas outlined, each display a marker with its kind and title; a list below for screen readers.
- **Leaderboards:** a measure a display shows gets "See it in the Hall", with the `/hof` command of its box to copy (`/hof`, `/hof museum`, `/hof 3`, or the display area's link if it has one).
- **My season:** a "Live Hall" card with the three switches. Each can be turned down and back up to the server's setting, never above it, as in game.
- New strings in Seasons Web's `messages.yml`; the site's axe checks (ADR 0012) on every new view.

### 1b. A viewer's own line on a leaderboard (N2)

- The board everyone sees is unchanged.
- A viewer within `hof.live.radius` who is **in the top N** gets their own copy of the board with their line marked; the shared board is hidden from them alone (`Player#hideEntity`), as outlines are shown to one admin.
- A viewer **below the top N** gets one extra line under the board, for them alone: "12. You: 3 h 20 m".
- A viewer **hidden from the leaderboards** sees "You: 3 h 20 m (hidden from others)", with no rank. It's their own number, shown only to them.
- Per-viewer entities are made on approach and removed when the viewer leaves the radius, quits or changes world; at most one per viewer per board; drawn through the renderer's budgeted queue. A43 is the guard.
- New port method: `Displays#viewerText(PlayerId viewer, Anchor at, Message text)` and `Displays#hideFrom(PlayerId viewer, tag)`, required (every platform can show an entity to one player).

### 1c. Measures cached by season (N3)

The cache key becomes `measure@span@season`, with the season read when the board is asked for, and the cache is cleared at launch (`PhaseChanged` to Active). Unit: `MeasuresTest#aLaunchNeverServesLastSeasonsStandings`.

### 1d. Live gear from six slots (N5)

`Inventories#equipment(PlayerId)` returns head, chest, legs, feet, main hand and off hand (Paper: `EntityEquipment#getItem(EquipmentSlot)`). `LiveHall` hashes and draws from it; the whole inventory is read only when the live view opens, at quit and at the autosave, as before. Unit: `LiveHallTest#aWatchedCellReadsOnlyTheWornAndHeldSlots`.

### 1e. Also from the maintenance track

- **N7:** `HallDisplays` (1,207 lines) is touched by N2, so by the maintenance rule its commands go to `HallDisplayCommands` and its file to `DisplaysFile`, moved without behaviour changes.
- **N6 (recommended here):** a fake scheduler that queues server-thread work for the test thread. N2's tests read per-viewer displays from a worker's results and would race as N6 describes. Cheap, and it makes Part 1's tests trustworthy.
- **100 players before M15** (the roadmap's performance line): `perf-100`, a synthetic scenario of 100 players. Mineflayer can't hold 100 bots on a CI runner, so 20 bots join and the test plugin adds 80 fake records with live cells and placeholder reads (Part 3) each tick; A43's limits apply.
- N4 and N8 stay on the maintenance track.

## Part 2: one view of the season for other plugins

PlaceholderAPI and LuckPerms call Seasons from any thread, often many times a tick, and must never wait. Both read **`SeasonFacts`**, a new immutable record in `core.reach`, swapped in whole (`AtomicReference`) by the server thread whenever something it holds changes, and at least every second:

- season number, phase, stage, days in;
- the planned end, Homecoming, the next thing coming (1.8.0's model) and each zone's unlock time;
- the season's firsts, claimed and not;
- per online player: their cell (gallery and id), the zones they stand in (from the zone guard's tracking for entry announcements), whether they played the season, and whether they're hidden from leaderboards;
- the last finished board for each measure in use (from `Measures`, never asked for on the caller's thread).

Answers are read from the record and nothing else: no port call, no future, no lock. A missing answer is an empty string or no context, never an exception. Unit: `SeasonFactsTest` (a launch, a zone entry, Homecoming each swap a new record; a read from another thread never sees a half-made one).

## Part 3: PlaceholderAPI

An expansion registered from `integrations/placeholderapi` when PlaceholderAPI is installed, identifier `seasons`. Every value is formatted with `messages.yml` (durations, "not yet", "unclaimed"), in the server's language (placeholders don't know their reader).

| Placeholder | Gives |
| --- | --- |
| `%seasons_season%`, `%seasons_phase%`, `%seasons_stage%`, `%seasons_days%` | Season number, phase, stage, days in |
| `%seasons_end_in%`, `%seasons_homecoming_in%` | Time to the planned end and to Homecoming, or empty |
| `%seasons_next%`, `%seasons_next_in%` | The next thing coming and how long until it |
| `%seasons_zone_<id>_opens_in%` | A zone's unlock countdown |
| `%seasons_firsts_claimed%`, `%seasons_firsts_left%`, `%seasons_first_<key>%` | Firsts so far; who holds one |
| `%seasons_cell%` | The player's cell this season, as `season-3 c12`, or empty |
| `%seasons_stat_<measure>%`, `%seasons_rank_<measure>%` | The player's number and rank this season |
| `%seasons_top_<measure>_<n>_name%`, `…_value%` | The nth player by a measure |
| `%seasons_zone%` | The zone the player is in; **off unless `placeholders.playerZone: true`** |

Rules:
- **Privacy.** A player hidden from leaderboards has empty `stat` and `rank` placeholders and is left out of `top`, since a tab list shows one player's placeholders to everyone. Alts are left out of `top`. Nothing gives coordinates. `%seasons_zone%` says roughly where someone is, so it's opt-in (open decision 4).
- **Measures.** Only measures listed in `placeholders.measures` (default `play-time`, `deaths`, `mob-kills`, `diamonds`, `advancements`) or already used by a display, showcase or `rankBy`. Anything else answers empty and is logged once, so a typo in a scoreboard config can't start typed baselines (reading 479) for every player.
- **Cost.** The expansion keeps no state of its own; `perf-100` reads every placeholder for every player each tick.

Unit: `SeasonPlaceholdersTest` against `SeasonFacts`. Scenario A144.

## Part 4: LuckPerms contexts

A `ContextCalculator` registered from `integrations/luckperms` when LuckPerms is installed:

| Context | Values |
| --- | --- |
| `seasons-phase` | `setup`, `active`, `ending`, `intermission` |
| `seasons-stage` | `frontier`, `open`, or none outside Active |
| `seasons-zone` | Every zone the player stands in (several at once), or `none` |

- Read from `SeasonFacts` only, as LuckPerms requires (fast, any thread).
- Seasons calls `ContextManager#signalContextUpdate` for a player when their zones change, and for everyone when the phase or stage does, so a permission granted "in `seasons-stage=open`" applies at Homecoming without a relog.
- `estimatePotentialContexts` lists the phases, stages and every zone id, so LuckPerms' editor offers them.
- Contexts apply to Seasons' own nodes too (e.g. `seasons.hof.roam` only in `seasons-phase=intermission`). That's the admin's choice; the Hall's protection is decided in `core.hall` as now and contexts can't loosen it beyond what the node already grants.
- The spec's "LuckPerms needs no declaration" changes: Seasons declares LuckPerms as an optional dependency (`required: false`) to see its API.

Unit: `SeasonContextsTest`. Scenario A145.

## Part 5: `SeasonEnded`

`SeasonsEvent.SeasonEnded(Instant at, int season, List<AwardView> awards, int players)`, sent when the countdown ends and the Intermission begins, after awards are decided. `AwardView` is the award's key, its words, the winner's `PlayerName` and the figure as text. Never coordinates.

`SeasonsEvent` is sealed, so a new record breaks another plugin's exhaustive `switch` when it next compiles against 1.12.0 (code already compiled keeps working: an unknown record falls through at run time only if the switch had a default). The API's package docs gain: "New events are added in minor versions; switch with a `default` branch." Seasons Web's own switches are checked. Unit: `SeasonsApiEventsTest#theEndCarriesTheAwards`. Scenario A148.

## Part 6: more maps

**squaremap, Pl3xMap and Dynmap** behind the existing `MapPublisher` seam, each in `integrations/<map>/`, following `docs/architecture.md`'s "Adding a map integration":

- The `Seasons` marker set as BlueMap has it: season spawns, spawn candidates before launch, the Hall, the museum, locked zones as areas (no-build areas after Homecoming), shared waypoints (`/season marker`). Everything shown is HTML-escaped.
- **The season picker** is drawn as markers on these maps (past land, good land, strongholds and pins), refreshed as BlueMap's set is. BlueMap's web addon, flat and 3D, stays BlueMap's; on other maps the dashboard's own picker map is the one players use, which already works without any map plugin.
- **Redraw after pruning** (`MapPublisher#redraw`) through each map's API where it has one; where it doesn't, the admin is told which command to run. No console command is issued (D1's lesson).
- **Several maps at once:** Seasons publishes to every supported map installed (open decision 3), through a `MapPublishers` composite.
- **D4, fixed:** `MapPublisher#name()`; the startup summary and `map-none`, `map-waiting` and `map-published` say the map's name.
- **On the dashboard:** the map card frames any map web.yml links with `embed: frame`, and `MapProbe` checks its headers, as now. The hosting guide gains each map's web server, port and framing headers; `/web check` names the map it found.
- `paper-plugin.yml` declares each as an optional dependency, loaded before Seasons.

A spike starts this part: for each map, confirm a build for Minecraft 26.3, the API calls for marker sets, areas, points and a render trigger, and its licence. A map without a 26.3 build is left for a later release and the plan says so; nothing is shipped untested.

Unit: `SquaremapPublisherTest`, `Pl3xMapPublisherTest`, `DynmapPublisherTest` against fakes of each API, as `BlueMapPublisherTest` does. Scenario A146 on a server with each map installed (one shard per map, as ADR 0004 put BlueMap on a scenario server).

## Part 7: translations

### In game

- **Each player sees Seasons in their client's language.** `Players#locale(PlayerId)` (Paper: `Player#locale()`), refreshed on `PlayerLocaleChangeEvent`.
- **Files.** English stays in `messages.yml`. Translations are `lang/<locale>.yml` (`de_de.yml`, `es_es.yml`, …) with the same keys: bundled in the jar, and a server's own copies in `plugins/Seasons/lang/`, which win.
- **Choosing the text,** for a player whose language is `de_at`: the server's `lang/de_at.yml`, the bundled one, then `de_de` (same language), then `messages.yml`. **A key the server changed in its own `messages.yml` is shown as written to everyone**, since a translation of the old wording would be wrong (open decision 2). Missing keys fall back to English.
- **`messages.locale`:** `client` (default) or `server` (everyone sees `messages.yml`, as before 1.12.0).
- **What a `Message` is:** it carries its key and placeholders and is resolved when sent, for each recipient. A broadcast is resolved once per language present. Placeholders that are themselves `Messages#text(...)` resolve in the server's language in this release (reading to record); the most visible ones (phase and stage names, durations) are passed as nested messages so they translate.
- **What stays in the server's language:** text in the world everyone sees (plaques, displays, link signs, floating text), Discord, logs and the console. Books (the recap) and menus are per player, so they translate.
- **Checks in CI** (`./gradlew translationCheck`): every key in a translation exists in English; each key's placeholders and MiniMessage tags match English's; coverage per language is printed. A missing key is a warning, an extra or broken one a failure.
- **`/season config upgrade`** lists translations that gained or lost keys.

### On the dashboard

- Seasons Web's `messages.yml` dashboard keys get the same `lang/<locale>.yml` files and checks.
- The dashboard asks for the table matching the browser's languages (`navigator.languages`), served as JSON with an ETag, and sets `<html lang>`. A language menu in the dashboard's settings overrides it, kept in the browser (a per-viewer convenience).
- Previews, the yearbook and Discord stay in the server's language.

### Which languages

The machinery ships with English and a **pseudo-locale** (`en_xa`, every string accented and lengthened by a third) for tests and for spotting clipped plaques and buttons. Real languages come from the community through `CONTRIBUTING.md`'s new "Translating" section (open decision 1). The docs stay in English.

Unit: `MessagesLocaleTest` (the fallback chain, a changed key wins), `TranslationCheckTest`. Scenario A147.

## Part 8: WorldGuard and CoreProtect beside Seasons

A spike first, on a scenario server with both installed, against what the Hall and zones do. What's already known to check:

| With | Risk | What Seasons does |
| --- | --- | --- |
| WorldGuard | Region flags (`entry`, `exit`, `enderpearl`, `chorus-fruit-teleport`, `build`) stopping `/hof`, links or the return home; a `passthrough` or `build allow` region over the Hall | Seasons cancels at its own priority whatever WorldGuard says; guide: leave the Hall unregioned or give it `passthrough`; the check warns of regions covering the Hall if WorldGuard's API is used (see licence, open decision 5) |
| CoreProtect | A rollback over the Hall restoring blocks a cell move or a clear has moved: real items in legacy galleries' containers could be doubled | Guide: never roll back inside the Hall; exclude it with `#hall` excludes. The check warns that CoreProtect is installed. If its API exposes rollbacks, `HallGuard` refuses or audits them in the Hall; the spike finds out |
| Both | Seasons' cancelled events logged as changes | Confirm both ignore cancelled events; nothing to do if so |

- **`/season setup check`** and the startup summary gain "Other plugins": each known plugin found, and what to set. The list of names lives in `integrations/coexistence` (not the core, D2's rule), passed to the core as advisories.
- **Guides:** "Running beside WorldGuard" and "Running beside CoreProtect", under the site's owners' guides.
- **Scenario A149:** with both installed, Hall protection, a link, `/hof` and a cell move behave as without them, and the check lists both.

## How the code is laid out

| Where | Holds |
| --- | --- |
| `core.reach` | `SeasonFacts` and the code that keeps it fresh; `Advisories` (other plugins found, for the setup check) |
| `core.message` | `Message` with its key, `Messages` with languages, `Locales` (the fallback chain) |
| `core.hall` | N2's per-viewer lines; `HallDisplayCommands` and `DisplaysFile` split out (N7) |
| `integrations/placeholderapi`, `luckperms`, `squaremap`, `pl3xmap`, `dynmap`, `coexistence` | One package each; each plugin's API `compileOnly`, behind a nested class in the adapter so nothing loads when the plugin is missing, as `PaperMaps.WithBlueMap` does |
| `api` | `LiveCell`, `HallDisplay`, `MeasureView`, `AwardView`, `SeasonEnded`; `API_VERSION` 1.12.0 |
| `web` | The live Hall routes, `live-privacy`, language tables |

**Ports:** `Inventories#equipment`, `Displays#viewerText` and `#hideFrom`, `Players#locale`; all required. `docs/architecture.md` gains them, the new seams (placeholders, contexts, advisories), D4 marked fixed, and a "What guards" row for M15. `ArchitectureTest`'s allowance of plugin names stays Chunky only for the core.

## Dependencies (ADRs)

Each is `compileOnly`, never shipped in the jar, pinned in `libs.versions.toml`, with an ADR recording its licence and why: PlaceholderAPI (0014), LuckPerms API (0015), squaremap API (0016), Pl3xMap API (0017), Dynmap API (0018); WorldGuard's and CoreProtect's APIs only if the spike shows they're needed (0019). Test servers download each plugin's pinned jar, as BlueMap's (`bluemap-plugin`).

## Paper API (to be checked against the cached 26.3 jar and listed in `docs/paper-api.md`)

`Player#locale()`, `PlayerLocaleChangeEvent`, `Player#hideEntity(Plugin, Entity)`, `Player#showEntity` (already used), `Entity#setVisibleByDefault` (already used), `EntityEquipment#getItem(EquipmentSlot)`, `PluginManager#getPlugin` (adapter only), `ServicesManager#load` for LuckPerms.

## Acceptance scenarios

- **A140, widened** (N2): a mob-kills leaderboard marks the viewer's own line for them alone; a viewer below the top five sees their own line added; a second bot sees neither.
- **A143. The live Hall on the dashboard.** The Hall page shows a live cell's "Online now", then "Last seen" after the owner leaves, and "Away" while vanished; after `/hof privacy online off` it shows no status, in game or on the web. A display area and its podium are on the Hall map. A leaderboard a display shows has "See it in the Hall". A player turns their inventory off on My season, and the live view in game then shows nothing to others. axe passes on each view.
- **A144. Placeholders.** With PlaceholderAPI, `/papi parse` gives the season, phase, the end countdown, a player's play-time rank and the top player's name; a player hidden with `/web privacy` gets empty `stat` and `rank` and isn't in `top`.
- **A145. Contexts.** A node granted in `seasons-stage=open` applies at Homecoming without a relog; one in `seasons-zone=season-2-land` applies on entering the zone and not after leaving.
- **A146. Other maps.** On a server with squaremap (and, in its own shard, Pl3xMap and Dynmap), the `Seasons` marker set shows the spawn, the Hall and a locked zone; the startup summary names the map.
- **A147. Languages.** A bot whose client says `en_xa` gets the pseudo-locale's status and Hall lines; another gets English; a key the server changed in `messages.yml` reaches both as written. The dashboard with `Accept-Language: en-XA` shows its navigation in the pseudo-locale with `<html lang="en-XA">`.
- **A148. The end, as an event.** The test plugin's subscriber receives `SeasonEnded` with the season's awards and winners at the Intermission.
- **A149. Beside WorldGuard and CoreProtect.** With both installed, Hall protection, a link, `/hof` and a cell move work as without them, and `/season setup check` lists both with what to set.
- **A43,** widened by `perf-100`: 100 players (20 bots and 80 synthetic), placeholders read each tick, under A43's limits.

## Spec amendments

- **Integrations:** rows for PlaceholderAPI, LuckPerms contexts, squaremap, Pl3xMap, Dynmap, WorldGuard and CoreProtect.
- **Paper implementation, Plugin setup:** the new optional dependencies; "LuckPerms needs no declaration" becomes an optional dependency for contexts.
- **Web companion:** the live Hall on the Hall page, the Hall map and leaderboards; the player's live privacy as a second write of a player's own choice, beside `/web privacy`; the dashboard in the browser's language.
- **Hall of Fame, Displays in the Hall:** a viewer's own line on a leaderboard.
- **Configuration:** `messages.locale`, `lang/`, `placeholders.measures`, `placeholders.playerZone`.
- **Seasons API:** `SeasonEnded`, the new views, and the rule that events are added in minor versions.
- **Acceptance scenarios:** A143 to A149; A140 and A43 widened.
- **Decision log:** the open decisions below, as the owner settles them.

## What was built differently

Built in one pull request, as M14 was, with every acceptance scenario (A140 widened, A143 to A149) passing on Paper. Where the build differs from the plan above:

- **The spike** (2026-12-08): PlaceholderAPI 2.12.3, LuckPerms 5.5.71, squaremap 1.4.4, Pl3xMap 26.3-557 and WorldGuard 7.0.21 (with WorldEdit 7.4.6) have 26.3 builds. **Dynmap has no Paper build for any 26.x drop, so it isn't in 1.12.0**; **CoreProtect's builds stop at 26.2**, so it gets the setup check's advice and the guide but no scenario (reading 491). ADR 0016 covers squaremap and Pl3xMap together; no ADR was needed for WorldGuard or CoreProtect, since Seasons calls neither's API.
- **A viewer's own leaderboard line is added under the board** for every viewer on it, rather than the shared board hidden from them and redrawn (reading 484), so `Displays` gained one method, `spawnTextFor`, not two.
- **No `MeasureView` in the API**: the dashboard links a leaderboard to the Hall from `hallDisplays()`, whose displays carry their measure, so no list of measures was needed. Live statuses ride on the Hall plan's cells (`/api/v1/hall/{n}/plan`) and displays on the Hall map (`/api/v1/hall/map`) rather than new routes; the live-privacy write is `/api/v1/me/live-privacy`.
- **No `Players#locale` port method**: the adapter resolves each message for its reader as it sends (`Message#in`, `PaperText#render(Message, CommandSender)`), so the core never needs a player's language. Text placed inside another line stays in the server's language this release (reading 486). The pseudo-locale is made as Seasons loads, not shipped as a file (reading 487); the check that a translation keeps English's placeholders and links runs as lines load and in `MessagesLocaleTest`, not as a separate Gradle task.
- **Contexts and placeholders use the API's phase names** (`setup`, `active`, `countdown`, `archiving`, `intermission`; reading 483). There is no `%seasons_firsts_left%` (reading 489).
- **`SeasonEnded`** carries the season, when, and each award's id, measure, value and winners; not a player count.
- **squaremap and Pl3xMap aren't asked to redraw after a prune** (reading 490).
- **Viewers' lines are drawn at most three a tick** (`ViewerLines.PER_TICK`), after the full suite's A43 measured 10.6 ms of drawing in one tick with twenty bots arriving at a leaderboard; 3.6 ms after.
- **Placeholders' boards are worked out only while PlaceholderAPI is installed** (`Reach#wantBoards`), after A140 showed that working them out ahead of time made a new display start from standings up to `hof.displays.every` old.
- **Not built, back to the maintenance track:** the 100-player synthetic scenario (`perf-100`) and N6's fake scheduler; the tests that needed it wait for their text instead. N7 moved `HallDisplays`' command tree and file out (`HallDisplayCommands`, `DisplaysFile`); its command handlers are still in it.

## Decisions (owner, 2026-12-08)

The owner approved the plan as written, so each recommendation below is the decision.

| # | Decision | Recommended | Why |
| --- | --- | --- | --- |
| 1 | Which languages ship in 1.12.0 | The machinery, English and the pseudo-locale; real languages from community contributors, reviewed by a speaker | A machine-drafted translation nobody checked reads badly to exactly the players it's for |
| 2 | A key the server changed in `messages.yml` | Shown as written to everyone, over any translation | The server's own flavour ("Welcome to Season 3 free play!") must not vanish for players in other languages |
| 3 | Several map plugins installed | Publish to every one | Cheap, and an admin moving from one map to another runs both for a while |
| 4 | `%seasons_zone%` | Off by default (`placeholders.playerZone`) | A tab list would show everyone roughly where each player is; "nothing ever shows where a player is" |
| 5 | PlaceholderAPI (and WorldGuard, if needed) are GPL-licensed; Seasons is PolyForm Noncommercial | Link `compileOnly`, ship nothing of theirs, as most closed and source-available plugins do; the owner gets a quick legal check alongside the FAQ's licence wording (roadmap, "Licence position") | The expansion extends a PlaceholderAPI class; the doubt is worth settling once, before release |
| 6 | Map scenarios in pull-request CI or nightly | squaremap in every pull request; Pl3xMap and Dynmap nightly | Three extra servers per pull request is slow; nightly still gates the release |

## Slices and pull requests

One branch, `m15-reach`, and one pull request into `main`, as M14 was built: small conventional commits, each part with its docs, generated references (`./gradlew commandReference permissionReference configReference`), `since.json` entries and CHANGELOG lines (AGENTS.md). The carry-over comes first, so if the reach parts slip, Part 1 can go out on its own.

**Part 1: the live Hall, finished.**
1. N6's fake scheduler; N7's split of `HallDisplays` (no behaviour change; `HallDisplaysTest` green).
2. N3 (measures by season), N5 (`Inventories#equipment`). Unit tests above.
3. N2: `Displays#viewerText`, `#hideFrom`, `PaperDisplays`, the fake; per-viewer lines. A140 widened.
4. API views and methods, `API_VERSION` 1.12.0; Seasons Web's routes; dashboard Hall page, Hall map, leaderboard links, My season. `ApiServiceTest`, `DataRoutesTest`; A143.
5. `perf-100`. Docs: "The live Hall" page gains the dashboard; the Privacy page gains the web switches.

**Part 2: placeholders and contexts.**
1. `core.reach.SeasonFacts`. Unit.
2. PlaceholderAPI expansion, ADR 0014. A144. Docs: "Placeholders" page with every placeholder.
3. LuckPerms contexts, ADR 0015. A145. Docs: the Permissions page gains contexts.

**Part 3: `SeasonEnded`.** The event, package docs, Seasons Web's switches. A148. Docs: the API page.

**Part 4: maps.**
1. The spike, written up in this plan's "What was built differently".
2. `MapPublisher#name`, `MapPublishers` (D4). Then squaremap, Pl3xMap, Dynmap, each with its ADR and unit tests.
3. A146. Docs: the Maps guide covers all four; the hosting guide each one's address and framing.

**Part 5: translations.**
1. `Message` keeps its key; `Messages` with languages; `Players#locale`. Every send site unchanged in meaning (the whole core suite green).
2. `lang/` files, the pseudo-locale, `translationCheck` in CI.
3. Seasons Web's tables and the dashboard's language menu.
4. A147. Docs: "Languages" (owners: turning it off, overriding a translation), "Translating" in `CONTRIBUTING.md`.

**Part 6: WorldGuard and CoreProtect.** The spike, the advisories, the guides, A149.

**Release work.** `docs/progress.md`, `docs/architecture.md`, `docs/paper-api.md`, `docs/questions.md` readings, the minor release's refresh of `docs/security-review.md` (the live-privacy write, other plugins reading Seasons' data through placeholders, map plugins as a new place Seasons' data is published), the spec amendments marked built, the roadmap and plans index updated, and a review of the branch before 1.12.0 as M14 had.

## Risks

- **Translations are the widest change.** Every one of 1,252 message sites passes through the new `Message`; nested plain-text placeholders (211 sites) stay in the server's language at first. If Part 5 grows past its estimate, it is the part to move to 1.13.0, with the owner's say; Parts 1 to 4 don't depend on it.
- **Map plugins on 26.3.** One of the three may have no 26.3 build when Part 4 starts. It waits rather than ships untested.
- **CoreProtect rollbacks** are a real way to double items in legacy galleries' containers, today, with or without this milestone. If the spike shows Seasons can't see a rollback, the guide's warning and the setup check are the defence, and the spec's trust pillar says so plainly in the docs.
- **Placeholder load.** A scoreboard plugin may read dozens of placeholders for every player every tick. `SeasonFacts` makes each a map lookup; `perf-100` is the guard.
- **Per-viewer leaderboard lines** add up to one entity per nearby viewer per board. Capped by the radius and drawn on the budgeted queue; the widened A43 is the guard.
