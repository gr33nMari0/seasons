# Seasons: long-term strategy and roadmap

Status: **approved**, 2026-11-27; **reordered** 2026-12-05 by the owner (see "Renumbered"). Nothing here changes a decision in `docs/spec.md` until the owner approves it. Where a milestone needs a spec change, the plan lists it under "Spec amendments", and the spec changes only once that milestone's plan is approved.

Detailed plans: `docs/plans/m10-rich-dashboard.md` and `docs/plans/m11-setup-and-hall.md` (done); `docs/plans/patch-1.8.1-link-ops.md` and `docs/plans/m12-recaps-and-history.md` (done); `docs/plans/m13-votes-and-season-picker.md` (done), `docs/plans/m14-live-hall.md` (done), `docs/plans/m15-reach.md` (done), `docs/plans/m16-admin-web-console.md` and `docs/plans/m18-worlds.md`. M17 is outlined here and gets a full plan when it is next.

## Renumbered (2026-12-05)

The owner reordered the roadmap and merged milestones that belong together:

- The ops-and-`when` link fix ships at once as **1.8.1**, with every open Dependabot PR.
- The per-player season recap comes next, then in-game votes, then the live Hall.
- The web link manager joins the admin web console.
- Live galleries, cells that move and live displays are one milestone.
- Platforms are a track of their own; other season formats join M18, worlds.

Documents written before this date (the M10 and M11 plans, `docs/progress.md`, `docs/questions.md`) use the old numbers:

| Was | Now | Theme |
| --- | --- | --- |
| (new) | **1.8.1** | Ops pass any link's `when`; Dependabot PRs resolved |
| M13 | **M12** | Season recaps, history and export |
| M12, and the new season picker | **M13** | Votes, events, notifications and the season picker |
| (new) | **M14** | The live Hall: live galleries, cells that move, live displays |
| M14 | M15 | Reach |
| M15, and the new link manager | M16 | Admin web console, with the link manager and drawing zones on the map |
| M16 | M17 | Platforms |
| M17's format research, and moving worlds (new) | M18 | Worlds: moving to a new world, realms, SeasonsMultiverse, a new world each season, networks |

## Where Seasons is today (1.8.0)

Since 1.4.0: M10 (1.5.0) and M11 (1.6.0) shipped as planned; 1.6.1 and 1.6.2 fixed mounts and added alts and returning players; 1.7.0 and 1.8.0, outside this roadmap, added unlock countdowns, Homecoming after the dragon, End events, what's coming in game and on the dashboard, decorating at Homecoming, ranked cells and the Hall map. They also delivered most of the API events planned for M15 (was M14): `ZoneUnlocked`, `CountdownStarted`, `DecoratingOpened` and `EggHeld`, beside `DragonSlain`, `HomecomingStarted`, `SeasonFirst`, `PhaseChanged` and `PlayerArchived`.

As of 1.4.0, the baseline this roadmap was first written from:

- **Plugin (M0 to M8).** Rollover with the journal, the Hall with its hub, galleries, cells, anchors and links, old-world zones and Homecoming, the vault, pets, the dragon egg, the museum, curation, stats, firsts, awards, Discord, BlueMap, the wand and templates.
- **Seasons Web (M7, M9).** A read-only dashboard and API, device-code login, the connect page, finding a dashboard from the game address, customisable layouts kept in the browser, rich previews, and one design system shared with the site.
- **Public site and docs (M9).** Astro and Starlight, generated references, and CI checks that keep the docs in step with the code.

What's missing is mostly what happens **around** the features:

- First-time setup takes a lot of context.
- The dashboard shows data but doesn't yet help players play.
- A few Hall behaviours are stricter or more fragile than real servers need.
- Reach is limited to Paper and BlueMap on the newest drop, in English.

## Vision

> **Seasons is the season format for any survival SMP.** An admin can set it up in an evening without reading the spec. It never loses an item. Players come back to its companion site between sessions to plan what to do next.

### Who it's for

| Who | What they need | Where they struggle today |
| --- | --- | --- |
| **Owner-admin** of a friends' SMP, often the only technical person | Setup that's guided and reversible. Clear next steps. Upgrades that don't break things. | Zones, cells and anchors take a lot of knowledge. YAML edits are needed for some settings, such as the museum kind. DNS and the tunnel are hard. |
| **Player** | Know what's going on and what to aim for. Show off their season. | The dashboard shows status, but doesn't help them chase goals. |
| **Builder** who decorates the Hall | Freedom to decorate inside clear limits | Cells selected too large let owners break walls. Interaction rules are all-or-nothing. |
| **Power admin** on a larger server or network | Integrations, permissions, scale | No PlaceholderAPI, no maps other than BlueMap, no networks |
| **Contributor** | Clear architecture, fast tests | Mostly fine. The spec is long, but AGENTS.md and the plans help. |

### Strategic pillars

Each milestone should move at least one of these forward and must not set back the third.

1. **Effortless operation.** Guided setup, self-checks, upgrades that fill in new settings themselves, undo everywhere, and diagnostics that say *why*.
2. **A companion players return to.** A dashboard that helps people play: goals, checklists, firsts still up for grabs, history and recaps.
3. **Trust.** No dupes, no lost items, every change journalled and reversible. This pillar has priority: a feature that would weaken it waits until it can be built safely.
4. **Reach.** More map plugins, permission and placeholder integrations, translations, the next game drops, and, on demand, more platforms and season formats.
5. **Sustainable maintenance.** One maintainer, assisted by agents. Generated docs, scenario tests and automated releases keep the cost of each release flat.

### Principles for future work (in addition to the spec's six)

- **Guide, don't require knowledge.** Every admin task is reachable from one place (`/season setup`, the dashboard's admin page), and every error says what to run next.
- **In-game is the authority.** World and archive changes are confirmed in-game, or with an authenticated web write once M16 exists. The web never changes the world on its own.
- **Privacy by default.** No coordinates, no IPs and no tracking. Personal data is opt-out and shown to the person themself first.
- **Generic by default, the server's own flavour in its own files.** This continues the M9 rule.
- **Prefer configuration presets to new modes.** Example: "Friendly Hall" versus "Strict Hall", not two code paths.

## Milestones

| Milestone | Release | Theme | Pillars |
| --- | --- | --- | --- |
| M10 | 1.5.0 | Rich dashboard and web operations (done) | 2, 1 |
| M11 | 1.6.0 | Setup wizard, zone tools, Hall and museum fixes (done) | 1, 3 |
| (none) | 1.7.0, 1.8.0 | Event night, what's coming, decorating at Homecoming, ranked cells, the Hall map (done) | 2, 1 |
| **Patch** | 1.8.1 | Ops pass any link's `when`; every Dependabot PR resolved (ASAP) | 1, 5 |
| **Patch** | 1.8.4 | Free play with a final decorating week; exits and entries from the selection; the named dragon egg (done) | 2, 1 |
| **M12** | 1.9.0 | Season recaps, history and export (done) | 2 |
| **M13** | 1.10.0 | Votes, events, notifications and the season picker (a seed-safe map to choose the next spawn together) (done) | 2, 1, 3 |
| **Patch** | 1.10.1 | Review of M13: prune crash safety, notifications only to push services, BlueMap behind `MapPublisher`, `docs/architecture.md` and `ArchitectureTest` (done) | 3, 4, 5 |
| **M14** | 1.11.0 | The live Hall: live galleries, cells that move, live displays (built; its dashboard part comes next) | 2, 3 |
| **M15** | 1.12.0 | Reach: M14's dashboard part, placeholders, LuckPerms contexts, squaremap and Pl3xMap, languages, `SeasonEnded` (done) | 4, 2 |
| **Patch** | 1.12.1 | Hall displays: fixed facing, sizes, moving with the wand; podium figures without their own name tags (done) | 1, 2 |
| M16 | 2.0.0 | Admin web console, with the link manager (authenticated writes, opt-in) | 1, 3 |
| M17 | ongoing | Platforms: new drops, Folia, Fabric, NeoForge, Geyser | 4 |
| M18 | 3.0.0 (long term) | Worlds: moving to a new world with the Hall and everyone's history, realms, data apart from worlds, SeasonsMultiverse; a new world each season and networks | 3, 4, 1 |
| Track | every release | Maintenance: drops, dependencies, performance, security review | 5, 3 |

The order puts **player value (M10)** and **setup pain (M11)** first. Those are what decide whether a new server keeps Seasons. M16 is late on purpose: web writes are the biggest security change since v1, and M11's wizard works without them.

**The order from 1.8.1 on (owner, 2026-12-05).**

- **1.8.1** is a patch, not a milestone: it fixes what hurts now (ops refused a link's `when`) and clears the Dependabot backlog, so each milestone after starts clean.
- **The recap (M12)** comes first because a season's end is the moment players are most engaged, and a recap they can share is the best word-of-mouth for a server.
- **Votes and the season picker (M13)** next: the format runs on group votes, which still happen on Discord, and picking the next spawn should be a social event that sets up the new season by itself.
- **The live Hall (M14)** makes the Hall worth visiting during a season. Its parts share one renderer, so they're one milestone.
- **The larger architectural changes come last:**
  - reach (M15), which touches many integrations;
  - the admin console (M16), the first web writes and a major version;
  - platforms (M17), which change what Seasons runs on;
  - worlds (M18), the longest-term: moving to a new world with the Hall and everyone's history, which changes what Seasons assumes.

The link manager lives in M16. Its paste-a-code mode needs no web writes and could come forward on its own if wanted, but it belongs with the rest of the console.

### 1.8.4: free play with a final decorating week (built, 2026-12-07)

See `docs/plans/patch-1.8.4-free-play.md`. For long, casual seasons such as the rest of TheRanch's Season 3:
- The window stays open from Homecoming to the end, so the season's players keep decorating their cells as a work in progress.
- Players who first play after the cells were dealt get none until final decorating, `decorating.finalBefore` (7 days) before the planned end, which deals them by rank (`decorating.lateCells: final`, `decorating.final: before-end`).
- The Open stage is named free play: "Welcome to Season 3 free play!"
- Bare `/hof hall exit`, `spawn`, and a gallery's `entry` and `exit` take the wand's selection, so an exit can be a plane, such as an opening in the hub's roof.
- The dragon egg is named for its season and slayer, the museum shows its copy from the kill, and `/season egg give` gives a season's egg again.

### 1.8.2: the Hall at Homecoming (built, 2026-12-06)

See `docs/plans/patch-1.8.2-hall-at-homecoming.md`. From Season 3's end at TheRanch:
- Cells without a figure are dealt, with a default layout.
- Owners' figures show during the season with an "in progress" plaque.
- `/season decorate status|deal|redeal` run again what ran by itself.
- Status warns before Homecoming.
- `hof.entry.anywhere` optionally lets `/hof` skip the entry checks after Homecoming.

### 1.8.1: ops pass any link's `when`, and dependencies (ASAP)

See `docs/plans/patch-1.8.1-link-ops.md`.
- Ops, and a new `seasons.link.anytime`, take any link whatever its `when` (`hof.links.opsSkipWhen`, on by default), unless the link is `--strict`.
- Every open Dependabot PR (#62 to #65: Error Prone, the Gradle wrapper, Spotless, MockBukkit) is applied, fixed and tested on the patch's branch, then closed.

### Decided: a 1.4.1 Hall patch before M10 (owner, 2026-11-26)

Three of M11's fixes hurt a live server now. They're small enough to ship as **1.4.1** before M10:

- Late returners with no cell or figure (M11 §H2): first diagnose it, then add placeholder figures.
- Owners breaking through walls, floor and roof (M11 §H1)
- Plaque text clipping into blocks (M11 §H4)

The next rollover's date isn't fixed, so the patch is treated as urgent: it's the next thing built, before any M10 work.

### M12: Season recaps, history and export (1.9.0, built 2026-12-07)

See `docs/plans/m12-recaps-and-history.md`. Recaps are shared unless a player opts out, open in game as a book, and yearbooks show everyone's figures but those who keep theirs private.


- **Season recap** ("Wrapped"). A per-player page at season end with highlights, firsts, records, a comparison with last season, and a preview image to share. Each player sees theirs first, and can make it public or keep it private. In game, too: a written book of their recap at the Intermission, and a line in their cell's card. It uses 1.8.0's history and leaderboards, and the archive's season card.
- **Server yearbook.** A static HTML export of a finished season (Hall, cards, firsts, awards) that can be hosted anywhere, even after the server is gone.
- **History views.** Every past season side by side, records across seasons, and a player's career across seasons.
- **Data export.** A player can download their own archive as JSON or text; admins can export the whole season. This is also a backup of record.

### M13: Votes, events and the season picker (1.10.0, built 2026-12-08)

See `docs/plans/m13-votes-and-season-picker.md`; what was built is in `docs/progress.md`. Discord login moved to M16 (questions 465).

- **The season picker** is its centrepiece: choosing the next season's spawn as a social event. A seed-safe map like Chunkbase, drawn on the server:
  - past seasons' land in red, good land in green, and the strongholds marked;
  - a verdict for any spot ("Good start", "Too close to Season 2", "Stronghold 7,200 blocks away"), warnings only, never blocks.
  Players pin and vote from their own phones while a moderator streams the presenter view on Discord, Jackbox-style; in-game commands and Discord posts work too. The winner becomes the spawn on an admin's confirmation in game, with the season's old-world zones drafted for them.
- **The map is BlueMap,** framed in the dashboard. BlueMap renders the world in 2D and 3D from its chunks, so no seed is needed. Seasons draws the red and green areas, strongholds and live pins on it as markers, and adds a **BlueMap web addon**, a script it registers in BlueMap's web app, that sends clicks to the dashboard. 3D where it's cheap and never a wait, in three layers:
  - an instant overview of the whole ring that generates nothing;
  - suggested spots Seasons proposes and previews before the night;
  - automatic previews for shortlisted pins, all within a chunk budget.
  Seasons never upgrades the game. It records each preview's version and warns if the version changes before launch, and the checklist says to upgrade first.
- **Candidates that weren't chosen are pruned** after the winner is accepted: Seasons' own previews, past candidates' areas on record, or an area an admin names. Only untouched chunks go, with a dry run on BlueMap, an admin's confirmation, and a backup; it's done at the next start, before worlds load, and BlueMap is updated. This is the one exception to "no chunk trimming", made at the owner's request.
- **Game versions** are recorded per season (at launch and on each new version), and backdated by command or file for seasons before Seasons: `/season version set 1 1.21.6 --last`.
- **The seed is a secret:** detected from the world or set in `secrets.yml` (which detection never overwrites), and never sent to a browser, a log or Discord. That's why Chunkbase, which needs the seed in the browser, isn't used.
- **Votes:** `/season vote` with kinds `end`, `homecoming`, `spawn` (the picker) and `custom`, with a quorum, a deadline and anonymous or open ballots. A passed vote offers its command to the admin, never runs it.
- **Events and notifications:** an events calendar with an `.ics` feed, scheduled announcements, Web Push from an installable dashboard (an ADR is needed), and Discord vote posts and login.
- **Pins and ballots are the dashboard's first writes,** limited to a player's own choices. World changes stay in game until M16.

### M14: The live Hall (1.11.0, built 2026-12-08)

See `docs/plans/m14-live-hall.md`.

- **Live galleries:** during the season, each player's cell shows their current figure and plaque, and a view-only look at their inventory, with privacy settings and per-player opt-outs. At season end it becomes their archive.
- **Cells that move:** a cell's contents move whole (swap, move, shift, order by rank), in journalled transactions with crash recovery and undo, by hand or by a rule that never runs while decorating is open.
- **Live displays:** podiums of the top three as mannequins, leaderboards, server-wide counters ("diamonds mined this season"), races, a live firsts board and a season clock, in the hub, a gallery, the museum or a display area. A `showcase` gallery follows the ranking.
- **Typed statistics** (mined, killed, used) become measures everywhere.

### M15: Reach (1.12.0)

See `docs/plans/m15-reach.md` (built for 1.12.0, 2026-12-08). Dynmap waits for a build on the supported drops.


- **PlaceholderAPI** expansion: phase, countdowns, firsts, cell and stats. This is one of the most common plugin integrations.
- **LuckPerms contexts**: `seasons-phase`, `seasons-stage` and `seasons-zone`, so permissions can depend on the season.
- **Map ports**: squaremap, Pl3xMap and Dynmap beside BlueMap (behind the existing map port), and on the dashboard.
- **Translations**: per-player locale from the client and community translation files for `messages.yml` and the dashboard. The docs stay English at first.
- **seasons-api events**: largely done by 1.8.0 (`PhaseChanged`, `HomecomingStarted`, `DragonSlain`, `SeasonFirst`, `PlayerArchived`, `ZoneUnlocked`, `CountdownStarted`, `DecoratingOpened`, `EggHeld`). What's left: a `SeasonEnded` carrying the season's awards.
- **WorldGuard and CoreProtect coexistence**: guides and tests, plus a startup check that warns about known conflicts.
- **Carried from M14** (its review, N1 to N3 and N5 in `docs/plans/m14-live-hall.md`; built first, as they finish 1.11.0's live Hall):
  - **The dashboard part** (N1), designed in the M14 plan's "The dashboard": live status (online or last seen, the live figure's head) on the Hall page, by the same privacy as in game; display areas and their displays on the Hall map; a "See it in the Hall" link from a leaderboard a display shows; live privacy (`/hof privacy`'s three parts) on My season, a player's own choice written through `onServer` as `/web privacy` is. New API views `LiveCell`, `HallDisplay` and `Measure`; the in-game side (`LiveHall`, `HallDisplays`, `Measures`) already holds the data.
  - **A viewer's own line on a leaderboard** (N2): marked, or added below the top, for that viewer alone, with per-viewer text displays as outlines are shown.
  - **Measures' cache keyed by season** (N3), so a display never shows the last season's standings just after a launch.
  - **Live gear read from the six worn and held slots** (N5), not the whole inventory.

### M16: Admin web console, with the link manager (2.0.0)

See `docs/plans/m16-admin-web-console.md`.

- **Two modes:**
  - commands to paste, always available: the page builds a command and an admin confirms it in game;
  - opt-in authenticated writes (`console.writes`), off by default. Each write has its own permission, CSRF protection, a fresh in-game confirmation for dangerous actions, and an audit entry.
- **The link manager:** every link on one page, edited singly or in bulk, handed back as a checksummed link code or a short access number (like Unix permission digits). `/hof link paste` previews it and applies it with undo.
- **Also:**
  - drawing zones on the map (deferred from M11), on BlueMap in 2D or 3D through M13's web addon, along with boxes, points, waypoints and the picker's areas;
  - the setup checklist with fixes;
  - the `web.yml` editor;
  - Hall and live-Hall controls.
- **A major version,** because the spec's "read-only in v1" decision ends here. It needs its own threat model in `docs/security-review.md`.

### M17: Platforms (ongoing)

- **Every drop**: a version bump, the full scenario suite, and a release within a week of Paper. Automate the drop check with nightly runs against Paper's newest builds.
- **Folia**, if servers ask: the region-thread model touches every world change.
- **Fabric, then NeoForge** adapters, per the spec, when a real server asks.
- **Geyser**, after checking how mannequins and the archive view look to Bedrock players.

### M18: Worlds (3.0.0, long term)

See `docs/plans/m18-worlds.md`. When the world grows too big or the group wants a fresh map, move on to a new world without starting Seasons over.

- **Seasons' data moves out of the world folder** (`plugins/Seasons/data/`), with a one-time migration.
- **Seasons are played in realms:** an overworld with its Nether and End. Zones, spawns and the dragon belong to a realm.
- **The Hall can live in any world.**
- **`/season world move`, at a rollover:**
  - the old realm is kept visitable read-only, reachable by link only, or archived;
  - the Hall stays and is bridged by links, or is copied block for block (M14's journalled moves);
  - new galleries go to the new world or the Hall;
  - records, archives, cards, firsts, awards, the museum and vaults all come along.
- **Seasons bundles** export and import the same between servers.
- **SeasonsMultiverse,** an optional add-on, fits it all to Multiverse: worlds, destinations for portals, and Multiverse-Inventories groups, so archiving takes the right inventory.
- **The former M17 research moves here,** as presets on the same model: a new world every season, and networks.
- **A research spike first,** ending in a written proposal, because it changes the spec's core premise: one persistent world becomes one persistent world at a time, with the Hall and everyone's history forever.

### Continuous maintenance track

- **Each drop**: see M17.
- **Dependencies**: Dependabot, monthly.
- **From M14's review** (`docs/plans/m14-live-hall.md`): compare entity data, not only types, in a cell move's check (N4); a fake scheduler that queues server-thread work for the test thread (N6); split `HallDisplays`' commands and file out when next touched (N7, debt D7); watch A43's display drawing in the nightly runs, and lower the draw queue's budget while a rollover draws if it nears 5 ms (N8).
- **Performance**: keep A43 green, widened by M14's live galleries and displays. Add a 100-player synthetic scenario (planned in M15, not built there), with placeholders read every tick.
- **From M15**: N6's fake scheduler; `HallDisplays`' command handlers (D7); Dynmap and a CoreProtect scenario once they have builds for the supported drops.
- **Security**: refresh `docs/security-review.md` at every minor release, and in full for M16.
- **Docs**: the M9 rules (generated references, coverage and since entries).
- **Support load**: track the most common questions in the FAQ. Every repeated question becomes a check in `/season setup check` or `/web check`.

## Gaps found (beyond M10 and M11)

What would make Seasons easier to use, more useful, or fit more servers. Each one is placed in a milestone above or marked as needing a decision.

| Gap | Why it matters | Where |
| --- | --- | --- |
| Links are slow to review and change in bulk, and ops are refused a link's `when` | A daily admin chore; admins can't test their own links | 1.8.1 (the op fix), M16 (the link manager) |
| The season's own gallery is empty until the rollover | Nothing to look at in the Hall during a season | M14 |
| Cells can't be rearranged without rebuilding them | Reordering by rank, or fixing a layout, means hand work | M14 |
| No leaderboards or podiums in the game itself | The Hall is where players go; the numbers are only on the web | M14 |
| No in-game voting, though the format runs on group votes | Saves a Discord poll every time and keeps the record | M13 |
| Choosing the next spawn means an admin flying out to candidates and a Discord poll | The season's start should be an event, not a chore, and the seed must stay secret | M13 (the season picker) |
| No notifications | Players miss Homecoming and the end countdown | M13 (the dashboard's banner and toasts arrived in 1.8.0) |
| No season recap or shareable history | Recaps are the best word-of-mouth for a server and for Seasons | M12 |
| No PlaceholderAPI or LuckPerms contexts | Common on SMPs. Scoreboards and tab lists want the countdown | M15 |
| BlueMap only | Many servers run squaremap, Pl3xMap or Dynmap | M15 |
| English only | Excludes many communities | M15 |
| No API events | Other plugins can't react to Seasons | Largely done in 1.8.0; the rest in M15 |
| Dashboard can't change anything | Fine for players. Admins juggle chat commands | M16 (commands to paste, then opt-in writes) |
| A fresh world each season isn't supported | Probably the most common "season" style | M18 (decision) |
| No way to move on from a world that has grown too big | Seasons would have to start over, losing the Hall and everyone's history | M18 |
| **Licence vs. "commercial"** | Many SMPs take donations or sell ranks. It's unclear whether that's "commercial use" under PolyForm Noncommercial, and the doubt may stop adoption | **Decision for the owner**: state a position in the FAQ, for example "donations that cover hosting are fine". Get legal advice if needed |
| No demo | People can't try the dashboard before installing | M10 (a demo dashboard on the site with sample data) |
| No practice world | Admins learn on their live world | M11 (sandbox) |
| No config presets | Admins have to choose every setting | M11 (presets: Friendly, Strict, Minimal) |
| No "why didn't this happen?" diagnostics | The largest source of confusion (anchors, renders) | M11 (`/hof why`), M10 (`/web check`) |
| Upgrades don't show new settings | Admins never learn about new features | M10 (`/web upgrade`), M11 (`/season config upgrade`) |

## How we'll know it's working

No tracking of players. The signals are:

- bStats: server count and versions, plus new opt-in setup charts, such as "setup finished" and "wizard used", as booleans.
- Fewer setup questions in issues and Discord after each release.
- How long the wizard takes on the sandbox world, measured during development: **under 30 minutes from install to a first season that's ready to end**.
- The owner's own server: players using the dashboard between sessions. This is anecdotal, and that's fine.

## Decisions taken

The owner made the first four decisions on 2026-11-26. On 2026-11-27 the owner delegated the rest to Claude, to decide "in the spirit of the mod". Each of those has its reason beside it, and the owner can still overturn any of them.

| Topic | Decision |
| --- | --- |
| Hall patch | 1.4.1 ships before M10, with H1, the H2 diagnosis and fix, and H4 from the M11 plan |
| Web writes | In game is the authority until M16. The M11 wizard uses in-game dialogs, and map-drawn zones become paste codes |
| Default Hall preset | Friendly for new installs |
| Sandbox | Built from the owner's Hall, exported as structure templates with names, skins and signs removed |
| Vision and principles | As written: trust before features, in game as the authority until M16, privacy by default. These follow the spec's design principles 2 to 4 |
| Order | Replaced 2026-12-05 by the owner: 1.8.1 (the op fix and Dependabot) at once, then recaps (M12), votes (M13), the live Hall (M14), reach (M15), the admin console with the link manager (M16), platforms (M17), and, long term, worlds (M18). Cheap reach items from M15 (PlaceholderAPI, translations of `messages.yml`) may still come forward into any release that has room, since they touch no spec decision. M16 stays late, because web writes are the largest security change since v1 |
| Formats (M18) | A research spike only, after M17, ending in a written proposal. Nothing is built for it without the owner's go-ahead, since a new world each season changes the spec's core premise (one persistent world) |
| Licence position | Proposed FAQ wording: "Running Seasons on your server is noncommercial use even if players donate or buy cosmetic ranks to cover costs. Selling Seasons, selling access to its features, or bundling it in a paid product or hosting plan needs a commercial licence." Peter is the licensor, so he can grant this reading in writing. Before it is published, a quick legal check is worth having. Until then it stays in this plan and isn't on the site |
| Next rollover | No date, so 1.4.1 is treated as urgent and comes first |
