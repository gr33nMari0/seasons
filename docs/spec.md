# Seasons — specification

Nov 17, 2026 · @Peter Woodhead · updated Dec 8, 2026, for 1.12.0

This is the design, and the source of truth for every rule, setting and command. What's built is in `docs/progress.md`, what comes next in `docs/plans/roadmap.md`, and the user docs in `site/`.

## Summary

**Seasons** is a server-side Paper plugin that runs a season format on one persistent Minecraft world, and players install nothing. When the group votes to end a season, an admin sets a date at least a week out and ends it by hand at a live event. Seasons then archives everything each player carries into their own Hall of Fame cell: a mannequin wearing their gear in that season's skin, a view-only chest of the rest, and a season card with their stats, advancement count, firsts and awards. It resets XP, advancements and beds, seals ender chests into a vault, and at launch moves everyone, with their registered pets, to a fresh spawn 16,000 to 23,000 blocks out in land nobody has explored.

Nothing in the old world is wiped. Until Homecoming (at TheRanch, 15 minutes after the season's dragon is killed), the old world is locked: nobody can enter old seasons' land, change it or take anything from it, and ender chests stay sealed. Homecoming unlocks the whole world at once, so old bases, chests and items are all playable again and megaprojects carry on. Everywhere else there is no distance limit on exploring. Along the way Seasons gives each season's dragon slayer a new egg with a fanfare, keeps a museum, announces season firsts, posts to Discord, publishes markers to a public BlueMap, and lets players visit the Hall from any bed and come back safely. Settings are YAML, editable by hand or in-game. Every item move is journalled, so crashes and game updates lose nothing.

**Products**

- **Seasons**: the plugin. Paper first.
- **Seasons Web**: an optional add-on plugin serving a read-only live dashboard for phones, iPads and second screens: a public season clock, who's online, event feed, Hall of Fame and embedded BlueMap, plus leaderboards and full profiles for logged-in players.
- **Seasons API**: the public API (`seasons-api`) that Seasons Web and other plugins build on.
- **Seasons Adapter**: the layer that connects the shared core to one server platform. `seasons-adapter-paper` ships now. Adapters for Fabric and NeoForge can follow on the same core (see Multi-platform design).

## Overview

**Seasons** is a server-side Paper plugin that runs a season format. The world persists, every player's gear is archived into a Hall of Fame at season end, everyone restarts at a fresh spawn, and the old world stays locked, ender chests included, until a mid-season Homecoming unlocks everything. This spec covers the plugin in general and TheRanch's settings for Season 3; TheRanch's choices are named as such.

**Goals**

- Remove the manual rollover work: moving gear into chests, setting up armour stands, placing player heads.
- Give every season a level playing field and a fresh-world feel, including new terrain from game updates.
- Never destroy anyone's builds: nothing in the old world is wiped.
- Keep megaprojects in the same world, reachable later in each season.
- Work on any server and with any Hall of Fame design, not only TheRanch's.
- Stay maintainable across game versions, secure against theft and dupes, and readable by humans.

**Design principles**

1. Server-side only. Vanilla clients join with nothing extra installed.
2. The plugin's data store is the source of truth. The world only shows displays of it.
3. Deny by default inside protected areas.
4. Every step that moves items is journalled, atomic and safe to rerun.
5. Hard-enforce only what is tempting, easy to do quietly and spoils the season for everyone. Announce the rest.
6. Spatial setup happens in-game by standing in the spot. Everything else lives in readable files.

**Out of scope**

- Client-side features or a client mod.
- General land claims or protection outside the Hall and season zones.
- Bedrock players through Geyser. TheRanch has none; it may come later.
- Trimming or regenerating chunks. TheRanch only regenerates untouched End outer islands, with MCA Selector (see the runbook). The one exception (M13, the owner's request): Seasons prunes candidate land nobody chose, its own previews, past candidates on record and areas an admin names, only untouched chunks, only on an admin's confirmation, only at startup before worlds load, journalled and with a backup (see Season picker).
- Economy, ranks or chat formatting.

**Platform**

| Item | Target |
| --- | --- |
| Server | Paper (TheRanch runs Paper). Forks that run Paper plugins, such as Purpur and Pufferfish, work too |
| Game | Minecraft 26.3 |
| Java | 25 |
| Support policy | v1: Minecraft 26.3 only. From the next drop: the latest drop and the one before it |
| Later | Seasons Adapters for Fabric and NeoForge, Folia support, and Bedrock players through Geyser (none in v1) |

**Names.** Seasons is the plugin. Seasons Web is an optional add-on plugin that needs Seasons and reads only through Seasons API. A Seasons Adapter connects the core to one platform; the Paper adapter ships inside the Seasons jar.

**Licence.** Seasons, Seasons Web and seasons-api are source-available under the [PolyForm Noncommercial License 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0). Anyone may use, change and share them for noncommercial purposes, such as a friends' server. Selling them, or any commercial use, needs written permission from Peter Woodhead, who keeps the copyright and can grant commercial licences. Every source file starts with `// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0`, and `LICENSE` starts with `Required Notice: Copyright 2026 Peter Woodhead`. Contributions are accepted only if the contributor agrees, in CONTRIBUTING, that Peter may license them on any terms. Bundled libraries keep their own licences, listed in `THIRD_PARTY_NOTICES.md` (Configurate: Apache-2.0; bStats: MIT).

## Platform decision

Seasons is a **Paper plugin**. Earlier drafts targeted Fabric. This section records why that changed and how the choice rates on compatibility, upkeep and reach.

**Why Paper**

- TheRanch already runs on the Bukkit plugin family: DiscordSRV only runs there. Moving the server to Fabric for one mod would mean replacing DiscordSRV and re-checking every other plugin.
- Players still install nothing. Paper plugins are server-side only, just like the Fabric server mod would have been.
- Paper's API already covers everything that needed mixins on Fabric: mannequin figures, item storage that upgrades with the game, the dragon fight's "previously killed" flag, per-player world borders, Brigadier commands, and persistent data on items and entities. The plugin never touches server internals.
- It can reach the most servers (see below).

**Judgement**

| Question | Verdict | Why |
| --- | --- | --- |
| Backwards compatibility (older game versions) | Limited on purpose: Minecraft 26.3 only in v1, then the latest drop and the one before | 26.1 changed the world format and requires Java 25, mannequins only exist from 1.21.9, and Paper 26.2 moved to Adventure 5. Supporting 1.21.x would need a second build with armour-stand figures and older APIs, for servers that are unlikely to run a new season plugin. |
| Backwards compatibility (data) | Good, forwards only | Seasons' own files carry schema versions and migrate forward. Archived items record their DataVersion and are upgraded when a newer server loads them. Nothing downgrades: Paper refuses newer world and item data, so a rollback means restoring a backup. |
| Forwards compatibility and upkeep | Good | With no server internals, most game drops need only a version bump and a test run. Paper removes deprecated API in announced batches, and compiling against the newest API with deprecation warnings as errors flags each removal before it lands. Since its hard fork from Spigot, Paper starts updating at the pre-releases, so builds usually arrive within days of a drop. The newest API Seasons relies on is mannequins; it sits behind the figure port with an armour-stand fallback. |
| Reach | Most of the plugin-server world | In a bStats snapshot of about 147,000 Bukkit-family servers, 62% ran Paper, and Purpur (10%) and Pufferfish (1%) run Paper plugins too: about 73% in total. Spigot (17%) is not supported, because Seasons uses Paper-only API. Folia is not supported in v1. Fabric servers are not in bStats at all. |

**What reach means in practice.** Roughly 107,000 servers in that sample run software that can load Seasons. Two filters shrink that. Only servers on the newest drop qualify (26.3 at first), which starts as a minority after each big version change and grows with every drop; the same snapshot shows a long tail on 1.8.8, 1.12.2 and 1.16.5. And the season format suits a particular kind of server: survival SMPs, usually friend groups, that reset or prestige on a schedule. Installing is the easy part (drop a jar into `plugins/`); setup asks for an admin who can edit YAML and mark out a Hall, which the wand and templates turn into a building job rather than a coding one. A fair guess is a niche of hundreds of active servers if it is well documented and listed on Hangar and Modrinth, not tens of thousands. bStats will show the real number.

**Compared with the Fabric plan.** Fabric gets builds faster after a drop and doesn't depend on Paper's schedule, but the mod needed mixins into game code, which break more often per drop, and TheRanch would have had to leave DiscordSRV behind. The core stays plain Java either way, so a Fabric adapter remains possible later.

## Core concepts

Every rule in this spec follows from four scopes. What you carry becomes a trophy, the old world waits for Homecoming, one-offs live in the museum, and everything else is open frontier from day one.

| Scope | Contents | Access during a season | Mechanism |
| --- | --- | --- | --- |
| Season gear | Everything on a player at rollover, plus their advancements | View-only in their cell, forever | Archive |
| Old world | Bases, farms, megaprojects and their storage; ender chest contents | Locked until Homecoming: no entering, building or taking. After it, everything is unlocked and playable | Old-world zones and the ender vault |
| Server collectibles | The original dragon egg, each season's egg plinth, awards, one-off items | Display-only, forever | Museum |
| Frontier | Everything outside the old-world zones, including the new spawn | Open from launch, with no distance limit | None needed |

**Glossary**

| Term | Meaning |
| --- | --- |
| Season | A numbered play period, such as Season 3. One is active at a time. |
| Setup | Before the first season: the wizard, with nothing archived or enforced (M11). |
| Checkpoint | Seasons' files, and the blocks it changes, as they were at a moment of Setup (M11). |
| Preset | A set of settings for a kind of server: Friendly, Strict or Minimal (M11). |
| Phase | Where the server is in the lifecycle: Active, Ending or Intermission. Launch is the instant switch back to Active. |
| Stage | Within Active: Frontier (old world locked, ender chests sealed), then Open (after Homecoming). |
| Planned end | The time reminders count down to. The season ends when an admin runs `/season end`. |
| Homecoming | The moment the old world opens for everyone: vaults unseal and every zone switches to its after-Homecoming mode. At TheRanch, 15 minutes after the season's dragon is killed, or earlier by command. |
| Rollover | Season end, then Intermission, then Launch. |
| Archive | The stored record of a player's gear, advancements and stats for one season. It can never be withdrawn. |
| Display | What the world shows of an archive: figure, trophies, plaque, archive view. Rebuilt from the archive at any time. |
| Hall | The protected Hall of Fame area: the hub plus every gallery. |
| Hub | The Hall's shared centre, one box marked with two corners. It holds the Hall spawn, and wings lead off it. |
| Hall spawn | The spot in the hub where plain `/hof` lands. It may also be the world spawn. |
| Gallery | The part of the Hall for one season: a wing, a room or a row of plinths. |
| Wing | A gallery whose box touches the hub: a hallway with cells on either side. |
| Link | A block (a button, sign, pressure plate or anything else) that takes whoever clicks or steps on it to the Hall spawn, a season's spawn or a set spot. |
| Cell | One player's slot in a gallery. |
| Anchor | A typed point in a cell: figure, archive, plaque, trophy, entry or gate. |
| Zone | A named area with a mode (off, announce, block or no-build), an unlock condition and a mode for after it unlocks. |
| Old-world zone | A zone drawn around old land: one base, one farm, or the whole old world. It can be left open, announced, no-build or blocked until Homecoming. |
| Registered pet | A tamed animal its owner has registered to travel with them to the next season's spawn. |
| Ender vault | A sealed copy of a player's ender chest from rollover. Withdraw-only after Homecoming, for everything. |
| Museum | A gallery with no owners, for one-off trophies and each season's dragon egg plinth. |
| Journal | An append-only log written before any item moves, used for crash recovery. |

## Season lifecycle

A season runs Frontier, Open, Ending, Intermission, then Launch starts the next one. Anyone offline at season end catches up on their next login, so nobody is skipped or archived twice.

&#91;embedded content: season lifecycle · 5 phases, plus login catch-up\]

The top row is server-wide and moves only on an admin's command. The bottom row runs per player.

**Setup** (M11). A fresh install, or any server that has never run `/season init`, starts in Setup: nothing is archived, ends or launches, and no zone is in force unless an admin tries them. `/season setup` is a wizard of eleven steps, each choice tagged as changing nothing, undoable or permanent, as a dialog in game and numbered lines in the console. Checkpoints hold Seasons' files (never secrets, items or players) and the blocks Seasons itself changes; a rollback puts them back, undoing imports first, and is refused where a player changed such a block since. `/season setup finish` is refused while a check fails. Existing servers count as set up. A new install gets the Friendly preset; upgrading changes no setting.

**Phases**

| Phase | What happens | Ends when |
| --- | --- | --- |
| Active: Frontier stage | Play from the new spawn anywhere outside the old world, which is locked; ender chests are sealed | Homecoming's condition comes true (TheRanch: 15 minutes after the dragon dies), or an admin runs `/season unlock homecoming` |
| Active: Open stage | The whole world unlocks: old bases, chests and items are playable again; the decorating window opens 7 days before the planned end | An admin runs `/season end` at the live event |
| Ending | Boss-bar countdown (default 10 minutes; `--now` skips it), then every online player is archived and sent to their cell. Owners get decorating.afterArchive (TheRanch: 15 minutes) to arrange their cell, then every gallery locks | The last online player is archived |
| Intermission | Everyone is in the Hall, awards and season firsts are announced, late joiners are archived on login. Once the awards are worked out the season's summary is written and its recaps are ready (M12): announced in chat and on Discord, and each player's recap opens as a book, once, now or at their first login during it | An admin runs `/season launch` |
| Launch (instant) | World spawn set; title, sound and fireworks; online players teleported to the new spawn in survival with their registered pets; new deaths objective; dragon flag reset; stat baselines taken; old-world zones locked | Becomes Active: Frontier at once |

**Ending is manual.** At TheRanch the group votes to end a season (a Discord poll; Seasons doesn't run votes), and the admin sets a planned end at least a week later with `/season schedule end <time>`. Reminders count down to that time in chat and on Discord at 7 days, 1 day, 1 hour and 10 minutes. Nothing happens on its own at the planned time: the admin runs `/season end` at the live event, so nobody is cut off mid-adventure. A server that wants a hard stop sets `schedule.autoEnd: true`; the countdown then starts at the planned time, or 5 minutes after the next start if the server was down.

**Launch is manual too** (`launch.requireManual: true`). It can be the command, or an op-only button block registered as a `launch` anchor in the Hall. The break between end and launch lasts as long as the admin wants: minutes at the same event, or days.

**Decorating window.** Opens by `decorating.opens` (1.8.0): `before-end` (the default), `decorating.opensBefore` (default 7 days) before the planned end; `homecoming`, the moment Homecoming happens (TheRanch); or `manual`. `/season decorate open` opens it at any time. When it opens, everyone hears it in chat and on Discord. Cells are assigned when it opens (see Hall of Fame). After archiving, owners get decorating.afterArchive more (default 15 minutes; 0 turns it off) to arrange their cell around their new figure, in survival inside their own cell. Cells lock when it runs out, at /season decorate close, or at launch, whichever comes first.

**Free play and final decorating (1.8.4).** For long seasons: with `decorating.lateCells: final`, a player whose first play this season came after the window first opened waits for a cell until final decorating; everyone who played before keeps their cell open as a work in progress, and only its owner changes it, as in any window. With `decorating.finalStarts: before-end`, final decorating starts `decorating.finalBefore` (default 7 days) before the planned end, once one is planned: once a season, announced in chat and on Discord, it deals every player still without a cell by rank, late players too, opening the window if it is shut, and reminds owners that what is left in their cell's containers at the end stays on display. An end planned closer than `finalBefore` starts it at once; moving the end later after it started doesn't start it again; moving or cancelling the end before then moves or cancels it. Whether it has started is kept in `data/season.json`, so a start that fell due while the server was down happens at the next start, once. `/season decorate final` starts it by hand, and `/season decorate deal --late` deals the waiting players without starting it. With `lateCells: final`, the Open stage is named **free play** until final decorating starts, in game, on the dashboard and in the API; a waiting player's first join welcomes them to it. With `finalStarts: none`, waiting players are dealt at their archive or by hand. The defaults (`login`, `none`) keep the window as before.

**Per-player record.** UUID, last known name, seasons played with play time, archived-through season, cell per season, saved return position, vault state, stat baselines, registered pets, furthest block placed this season, firsts earned, last valid position for zones. The full schema is in Data model.

**On login**

| Situation | Action |
| --- | --- |
| Played a finished season, not yet archived, during Intermission | Archive, then teleport to their cell |
| The same, after Launch | Archive, then teleport straight to the new spawn with the season title, bringing their registered pets |
| Missed whole seasons | Archive into the last season they played. If no cell is free, archive without displays and alert admins. |
| New player | No archive, spawn at the season spawn, record created |
| Logged out inside the Hall | Stay there; `/hof leave` still returns them |

**Teleport safety.** Before every Seasons teleport: dismount, stop elytra flight, reset fall distance and fire, close menus, load the destination chunk, cross dimensions if needed. On arrival the player gets 5 s of damage immunity (configurable).

## Archiving a player

Archiving moves everything a player carries into an archive record, saves and resets their advancements, resets them for the new season, and only then renders their displays. Each player is archived exactly once per season.

**When it runs**

- At season end, for every online player, right after the galleries lock.
- On first login after season end, for everyone else (see Season lifecycle).
- On demand, with `/season archive <player>`.

**What is captured**

| Source | Goes to |
| --- | --- |
| Armour slots, main hand, off hand | Figure equipment and the archive record |
| Main inventory (36 slots) | Archive view |
| Cursor item and crafting grid | Returned to the inventory first, then archived |
| Ender chest | Ender vault (policy `vault`, `archive` or `keep`) |
| XP level and points | Season card, then reset |
| Advancements | Saved in the record with every awarded criterion; the count goes on the plaque; then revoked |
| Statistics | The season's difference, for the season card (vanilla stats themselves are kept) |
| Furthest block placed | Season card and the furthest-builder award |
| Position and dimension | Season card (where they ended) |
| Game profile with skin textures | Figure appearance, frozen at that season's skin |
| Registered pets | Not archived: they travel with the owner at launch (see Pets) |

With a mannequin figure, the helmet stays on the figure's head. With the armour stand fallback, the player head goes on the stand and the helmet goes to a trophy anchor, or into the archive view if the cell has none. Mob buckets, such as an axolotl in a bucket, are items like any other and are archived; a curator can return one on request.

**Steps** (journal entries in brackets)

1. Close any open menu and return cursor and crafting-grid items to the inventory.
2. Serialise each item with Paper's `serializeAsBytes`, which records the game's `DataVersion`, and the advancement snapshot into the archive record. Write it atomically and fsync. \[`ARCHIVE_STARTED` with a content hash\]
3. Write the ender vault record the same way. \[`VAULT_SEALED`\]
4. Clear inventory, ender chest, XP and effects. Revoke every advancement criterion except recipe unlocks (when recipes are kept). Extinguish fire, set health and hunger full, clear the respawn point.
5. Mark the player archived for that season. \[`ARCHIVE_DONE`\]
6. Render displays from the record. This step is idempotent and retried until it succeeds.
7. Teleport, following the lifecycle rules.

**Crash recovery.** On startup the plugin replays the journal. An `ARCHIVE_STARTED` with no `ARCHIVE_DONE` resumes at step 3 if the live inventory still matches the hash. If the inventory is already cleared, the archive is marked done. The key (player, season) makes every rerun harmless, and revoking advancements twice changes nothing.

**Resets** (configurable)

| Setting | Default | Options |
| --- | --- | --- |
| `xp` | reset | reset, keep |
| `credits` | reset (each season's first trip home from the End plays the end credits; 1.7.0) | reset, keep |
| `enderChest` | vault | vault, archive, keep |
| `respawnPoint` | clear | clear, keep |
| `effects` | clear | clear, keep |
| `advancements` | archive-and-reset | archive-and-reset, keep |
| `recipes` | keep | keep, reset |
| `statistics` | keep (the card shows the season's difference) | keep |

**Advancement count.** The plaque and season card show completed advancements out of those visible in the advancement screen, such as "88 / 122". Recipe unlocks and hidden entries don't count. Because everyone starts each season at zero, vanilla's own advancement messages become a race, and Seasons records the first player to each one (see Stats).

**Undo.** `/season unarchive <player> <season>` restores the snapshot to the player, advancements included, removes their displays and writes an audit entry. It requires an empty inventory unless `--force` is given, and exists for mistakes only.

## Pets

Players can bring tamed animals into the new season. Everything else alive stays in the old world.

- **Who can travel.** Tamed animals the player owns: wolves, cats, parrots, horses, donkeys, mules, llamas and any other tameable mob. Ownership comes from the game, so wild mobs, villagers and wardens can never be registered.
- **Registering.** `/pet add` while looking at your pet within 5 blocks; `/pet list`; `/pet remove <name>`. Up to `pets.maxPerPlayer` (default 5). Unnamed pets get a name from their type, such as "Wolf 2". Registration closes when the season ends.
- **No smuggling.** A donkey, mule or llama with a chest can't be registered. A registered one that has a chest when it is time to travel stays behind, and the owner is told to remove the chest. Saddles and horse armour travel; nothing else carried does.
- **Travel.** When the owner reaches the new season's spawn (at launch, or at their first login after it), each registered pet is moved next to them. Seasons keeps each pet's last known position, updated whenever its chunk unloads. It loads that chunk without stalling the tick, finds the pet by its id, unleashes and dismounts it, then teleports it.
- A pet that dies is reported to its owner straight away (from 26.3, Paper says why an entity was removed), and its registration is dropped. One that can't be found at travel time is reported the same way.
- Registrations clear after travel, so each season starts with a fresh list. Pets are never archived.

## Hall of Fame

The Hall is a hub with galleries leading off it; galleries hold cells, and cells hold typed anchors. The plugin draws displays at those anchors from archive records, so it works with any build style. The Hall is a place to visit: players arrive at the hub, walk the wings, look around, and click a link or leave to go back to the world. Seasons protects the archives and items; anything that moves or holds players is a setting, and the defaults leave players free.

&#91;embedded content: Hall structure · hub, galleries, cells, anchors\]

TheRanch's Hall is a hub around 0, 256, 0, the world spawn, with one wing per season leading off it in each direction. Season 1's wing already exists, built by hand; `/hof import` converts it (see Importing Season 1's cells), or a `legacy` gallery keeps it as built. Season 2's wing is built new, and the first rollover fills it.

### The hub

- One box, marked with two wand corners (`/hof hall hub`), in `<world>/seasons/hall.yml`. It may not overlap a gallery.
- It holds the **Hall spawn** (`/hof hall spawn`), where plain `/hof` always lands. The Hall spawn must be inside the hub. It may also be the world spawn (TheRanch: it is, with `launch.setWorldSpawn: false`), so players who respawn without a bed, and first-time joiners, arrive there; if the Hall is built elsewhere they are distinct. The Hall spawn may be a small box rather than a block, so a crowd arriving at once (`archive.arrival: hub`) spreads over its floor.
- The Hall's own exits and its links live in the same file. Exits, like links, may be blocks or areas.
- A command that takes a block or a box (`/hof hall spawn`, `/hof hall exit`, `/hof gallery entry`, `/hof gallery exit`), given no position, uses the admin's complete wand selection if they have one, else the block they look at; `sel` is always the selection and `here` always the block stood in, and `here` with a selection says how to use it instead (1.8.4). An exit can so be a plane, such as an opening in the hub's roof.
- Players walk freely between the hub and the wings. `/hof hall check` reports a wing whose box doesn't touch the hub or another wing, since walking across a gap would be leaving the Hall.

### Galleries

- Fields: id, kind (`season`, `museum` or `legacy`), season number, dimension, bounds, entry (a block or a small box), exits, assignment strategy, access mode, decorating window, renderer choice, plaque size.
- **Legacy galleries** keep hand-built cells exactly as they are, such as Season 1's barrier-sealed rooms with real chests and armour stands, without importing them. Seasons protects them as Hall (their chests open as view-only copies for everyone but bypass holders, and nobody but bypass holders breaks a container with something in it or touches a stand's gear), but never draws displays there, never assigns, locks or gates their cells, never counts them in a shortfall, and doesn't ask them for figures. Visitors still visit them: `/hof <season>` lands at a legacy gallery's entry when the season has no `season` gallery with one (M8). `/hof import` can still convert one later, which makes it a `season` gallery.
- A gallery can be any shape: a wing off the hub (a hallway with cells on either side), a room, a building, a row of plinths. Galleries may not overlap each other or the hub. A gallery that doesn't touch the hub, such as a museum built elsewhere, is allowed, and `/hof hall check` warns about it.

### Anchors

| Anchor | Required | Count | What Seasons does there |
| --- | --- | --- | --- |
| figure | Yes | 1 | Spawns the figure wearing the archived gear |
| archive | No | Any | The existing block opens the read-only archive view. Imported cells keep one per original chest, each opening at that chest's page |
| plaque | No | 0 or 1 | Places the season card (a written book on a lectern, or a text display) and the advancement count. The text's size is set per cell or per gallery |
| trophy | No | Any | Item displays for awards, and the helmet when using armour stands |
| entry | No | 0 or 1 | Where visitors land with `/hof <player>`: a block, or a box of up to 32 blocks a side whose free floor spots arrivals are spread over |
| gate | No | 0 or 1 | A plane of blocks the plugin opens and shuts (access mode `gate`), in the cell's doorway or inside it. It may take in an archway's decoration: shutting fills only its air, and opening clears only the gate blocks |

A cell has an id, optional bounds, an owner per season, and its anchors. Stored positions are absolute. Template anchors are relative and rotate with the template.

A cell's bounds are its interior: at TheRanch 7 × 7 × 6 above the floor, the floor itself not included. Owners decorate on that floor. Every anchor sits inside the bounds, except the gate's two corners, which may sit in the layer just outside the bounds, so the gate fills the doorway under the cell's archway (7 × 6 at TheRanch). A gate plane stays inside its gallery and out of every other cell. The plane may include the archway's own blocks: Seasons only ever turns its air into the gate block and the gate block back into air, so decoration in the plane stays as built.

### Defining cells

All four ways write the same gallery file.

1. **Tag an existing build.** Run `/hof cell new <gallery> [id]` (with no id, the gallery's next free `c1`, `c2`, …), then use the wand: sneak-click two corners to set the new cell's bounds, and right-click a block and pick an anchor type. The same command can be repeated for every cell of a wing; tagging cells from the hub outwards puts them in the order `ordered` assignment hands them out.
2. **A row at once.** Select one cell with the wand, then `/hof cell row <gallery> <count>` repeats it along the hallway, sharing one-block walls by default, and `--across <direction> <width>` mirrors the row on the hallway's other side. `--like <cell>` copies that cell's anchors and gate into every new cell, mirrored on the far side. The row is shown as outlines first and written by `/hof cell row confirm`.
3. **Template and stamp.** Build one cell in creative. Place structure blocks in DATA mode with metadata `seasons:figure`, `seasons:archive`, `seasons:plaque`, `seasons:trophy`, `seasons:entry` or `seasons:gate` (two markers for the gate's corners). Save the cell with a structure block into `templates/`. `/hof stamp` pastes copies, registers each marker as an anchor and replaces the marker with air. Two default templates ship in the jar: `alcove` and `plinth`.
4. **Edit the file.** Change `galleries/<id>.yml` by hand, then run `/season reload`.

**Seeing and fixing what's set.** While an admin holds the wand (or after `/hof show on`), the hub, galleries, cells, gates, entries, exits and links nearby are drawn as glowing outlines with their ids, seen only by that admin, Litematica-style. The cell the next selection will set is highlighted and named on the action bar. The wand selects either the block clicked or, in `place` mode, the block a placed block would fill (swap-hands toggles it). Mistakes are fixed in place: `/hof cell swap`, `move`, `rename`, `redefine` and `remove`, and `/hof undo` puts back an admin's last Hall edit. Every anchor is drawn in its type's colour with a label nearby, and the wand cell's line says what it has and lacks (M8); the wand's Move picks an anchor up, sneak-scrolling turns it, and a right-click puts it down inside its cell. A left-click with the wand takes a box (a cell, a gallery, the hub, a link's area, a point's box) to edit with the face clicked picked: sneak-scrolling moves that face by a step (drop cycles 1 and 10), and `/hof sel apply` writes it through its own command.

### Assignment

- **`random` (default).** When the decorating window opens, everyone who has played the season gets a random free cell and a message saying which. Anyone who first plays later gets one at their next login, or at archive time.
- **Swaps.** During the decorating window, two players can swap cells: both run `/hof swap <other player>` within 60 seconds. Ops can reassign with `/hof cell assign`.
- Other strategies: `claim` (players run `/hof claim` during the window), `ordered` (by name or first join), `ranked` and `manual` (ops assign).
- **`ranked`** (1.8.0, TheRanch). Players are ranked by `cells.rankBy` in the season (`play-time` by default; `deaths`, `travelled`, `mob-kills` or any General-tab statistic id), the same numbers as the dashboard's leaderboards, ties to whoever played the season first. The best gets the free cell nearest the hub (straight-line, from the hub's centre, or the Hall spawn without a hub, to the cell's middle), across the season's galleries, the next best the next nearest. Ranking reads statistics off the server thread, so the cells go out a moment after the window opens, and no other path hands out a ranked cell meanwhile. A player first playing later gets the nearest free one. Players hidden from the leaderboards are still ranked.
- **Enough cells.** `/season status` warns while more players have played than there are free cells; admins are alerted if anyone is left without one when the window opens.
- **Chosen cells.** `/hof cell assign` before the window opens keeps those cells out of the draw, such as cells near the hub for the server's leaders; everyone else is dealt the rest.
- **Dealing at first join (M14).** `cells.dealAt: window` (default) deals cells when the decorating window opens, as above. `first-join` (in `config.yml` or a gallery file) gives each player a cell when they first play the season, by the gallery's assignment, so a live gallery fills as the season goes: `random` and `ordered` as usual; `claim` and `manual` don't deal at join; `ranked` deals in arrival order, and the gallery is ordered by rank when the window opens (see Moving cells), before anyone has decorated. `decorating.lateCells` applies only to `window`.
- Any play time at all earns a cell (`minPlaytime`, default 0).
- With no free cell left, the player is archived without displays and admins are alerted. `/season end --dry-run` reports any shortfall in advance.
- **The default layout (1.8.2).** Just before cells are dealt (when the window opens, by `/season decorate deal`, and during the end countdown), every unowned cell without a figure anchor, in a gallery that deals cells, is brought up to `cells.defaultLayout`. A cell with a figure is dealt as it was built; `/hof cell layout` adds the anchors it lacks.
  - A cell nobody has ever owned, with none of the layout's anchors, is **cleared** (its bounds set to air; floor, walls and roof lie outside them) and laid out.
  - Any other cell keeps its blocks and anchors and gains only the anchors it lacks; blocks are placed only into air, and only in a cell nobody has ever owned.
  - `auto` (the default) places every anchor but the gate from the cell's size and doorway (its gate's side, else its most open side, else the side facing the gallery's entry): the figure on the centre line two-thirds of the way back, facing the doorway; the plaque on the same line at the back, above the figure's head where the cell is tall enough, so it is read from the doorway and never hides the figure; an archive (a barrel) and a trophy (on a pedestal) either side of the figure, mirrored; the entry just inside the doorway. Nothing stands between the entry and the figure. A cell under 3 × 3 × 3 inside isn't laid out.
  - A template's name stamps that template when it is exactly the size of the cell's inside and could be stamped; otherwise the cell gets `auto` and admins are told.
  - `none` keeps the rule before 1.8.2: a cell without a figure anchor isn't dealt.
  - A cell holding anything that clearing would lose (a container's items, a lectern's book, an item frame, an armour stand, a dropped item) is never cleared: it isn't dealt, and admins are told which and why.
  - Every change to a cell's blocks is journalled (`CELL_CLEAR_STARTED`, `CELL_CLEAR_DONE`) after a snapshot of the cell (its blocks with their block entities, and its anchors) is saved under `data/cells/`. A change a crash cut short is rolled back from its snapshot at the next start. The last 64 changes can be undone with `/hof cell clear undo` or `/hof undo`, if the cell hasn't changed since (or with `--force`).
- **Dealing by hand (1.8.2).** `/season decorate status` shows the window, how cells go out, who has none and what to run; `/season decorate deal` deals now, as the window's opening does; `/season decorate undeal [--all]` takes back the last deal's cells (or every dealt cell) that nobody has touched since they were dealt; `/season decorate redeal` takes them all back and deals again in order. A cell an admin assigned, or one whose blocks or anchors changed since it was dealt, is never taken back. After an undeal nobody online is handed a cell by themselves until the next deal. Where cells are ranked, a player left waiting when the window opened (no cell was free) is dealt by the next deal, by rank, not as they come by; only a player who first plays after it opened is handed one at once. Every one takes `--dry-run`. Cells dealt by themselves are written down in `data/deals.properties`.

### Access and decorating

| Access mode | Behaviour |
| --- | --- |
| `open` (default) | Anyone walks in, in adventure mode. Visitors can look at everything and open view-only containers, and change nothing |
| `bounds` | Non-owners cannot enter a cell; owners only during the decorating window. Entry is refused at the edge, like a wall; nobody already inside is moved out (`cells.moveOut: false`) |
| `gate` | The gate plane is set to a configured block when shut, and to air when open. Gates are open unless shut on purpose (`cells.gates: open`): an admin shuts one cell's gate or a whole gallery's, and an owner shuts their own; an admin can open any gate. `cells.gates: auto` shuts every gate whenever its cell is locked instead |

- **Nobody is teleported out of a cell.** A gate waits until its cell and its plane are empty before it shuts. With `cells.moveOut: true`, a `bounds` cell's sweep and a gate shutting move people out to the gallery's entry instead.
- During the decorating window, owners are in survival inside their own cell and decorate with their own blocks.
- **Decoration elsewhere in the Hall** (the hub, hallways, archways) comes from builders: players in creative mode (`hof.creativeBuilds: true`) and holders of `seasons.hof.bypass`. Seasons never removes or changes decoration; it touches only its own figures, displays, gate planes, stamp markers and stamped entities. Builders may place any block, so a hub can keep its crafting tables, ender chests and signs. Decoration that would move or expose items does nothing for visitors: workstations don't open, ender chests open for builders only, and chests open as view-only copies. Signs and buttons registered as links work.
- **Containers are allowed as decoration:** chests, barrels, shulker boxes and decorated pots. During the window only the owner can open them; anyone else sees a view-only copy. Owners can't place hoppers, droppers, dispensers, crafters or ender chests, builders can, and nothing can pull items out of a Hall container.
- **Cells lock when the season ends,** at the end of the countdown and before anyone is archived. Owners still in their cell switch to adventure mode. Whatever was placed becomes protected Hall, and every container opens as a view-only copy from then on, the same as the archive anchor. Items put in a cell container are on display forever, so a stash gains nothing.
- Owners can't keep decorating after the lock (`decorating.lockAtEnd: true`). The lock comes `decorating.afterArchive` after their archive (TheRanch: 15 minutes), or at launch if that is sooner.
- **Owners place their own figure** (M11): standing in their cell while they decorate, an owner runs `/hof kit` for a wand limited to it, with a preview of their figure only they see. They move or place the figure, plaque, archive and entry (and a trophy, with an award or a first), never outside the bounds, never removing one and never the gate. `cells.requiredAnchors` (figure, archive, plaque, entry) lists what they are reminded of; what a template or an admin placed counts. The kit is taken back when they leave the cell or it locks.
- Cushions (new in 26.3) are allowed as decoration. Anyone can sit on one; only the owner can place or break them, and only during the window.

### Displays

- **Figure, default mannequin:** a profile with the skin textures captured at archive time, named "Peter · Season 2", standing pose (configurable per cell), immovable, invulnerable, no gravity, silent.
- **Figure fallback, armour stand:** arms shown, all equipment slots disabled, invulnerable, wearing the player head. Used on game versions without mannequins, or by config.
- **In progress (1.8.2):** while its season is played, an owned cell shows its owner's figure in their skin with no gear, and a plaque saying the season is in progress and that the cell is finished when the season ends and their things are archived (`cells.inProgressFigure: skin`; `none` shows nothing until they are archived). It moves with its anchors. The archive replaces it in the same cell, and an owner not yet archived when the season ends gets the placeholder below. `skin` is one of three values since M14; `live`, below, is the default.
- **Live (M14, the default `cells.inProgressFigure: live`; a gallery file may set its own).** While its season is played, an owned cell shows its owner as they are now: their mannequin in their current skin, armour, main hand and off hand (tagged copies, as an archive's); a plaque with their name, "Online now" or "Last seen 2 hours ago", their play time this season and their firsts and awards so far; and, at the archive anchor and on the figure, a view-only copy of their inventory and armour as they are now (never the ender chest or the vault), with every click refused as in the archive view. An offline owner's cell shows them as they left, from a snapshot taken when they leave (`data/live/`, deleted once they're archived). Someone in a blocked zone, vanished, or holding `seasons.hof.live.hide` shows as "Away", with no inventory. Nothing ever shows where a player is. Who sees what is set by `hof.live.figure` (gear: `everyone` by default, or `players` who played the season, or `nobody`), `hof.live.inventory` (`players` by default, or `everyone`, `owner` and admins, `nobody`) and `hof.live.online` (`everyone` or `nobody`); each player turns their own down, never up, with `/hof privacy`, or on the dashboard's My season. A live cell redraws only while someone is within `hof.live.radius` (48 blocks), at most every `hof.live.every` (5 s), and only when what it shows changed. At season end the archive replaces it in the same cell, as it replaces the skin-only figure.
- **Placeholder:** once a season has ended, the cell of an owner who isn't archived yet shows a figure in their skin with no gear and a plaque saying they are arriving soon (`cells.placeholder: true`, M11). Their login catch-up replaces it in the same step. `/hof cell placeholder` shows one for a player who will never return, and `/hof cell card` writes on an imported or placeholder cell's plaque and card.
- **Absent players:** `/hof cell placeholder` also takes a player Seasons has no record of, by a name the server remembers or their UUID, so a wing is complete before everyone is back (1.6.2).
- **Alts:** `/season alt add <alt> <main>` links a person's other account to their main one (1.6.2). An alt's items, archive, vault and pets stay its own, and the rules of zones and rollover are everyone's. It earns no cell, award, first or place on the leaderboards; its archives open from the main account's cells, after the main's pages. Links are an admin's alone: nothing is guessed from addresses or anything else.
- **Ender chests in cells:** `cells.showVault` (`never` as installed, `owner`, `everyone`) adds the ender chest sealed with an archive to its cell's archive view, view-only and as it was when it was archived. Nothing leaves the vault (1.6.2).
- Both renderers sit behind one `FigureRenderer` interface, so switching is a config change.
- **Plaque text size:** 1.0 by default, 0.25 to 4. An admin holding the wand sneaks and scrolls while looking at a plaque to resize it, or uses `/hof cell plaque <cell> scale <n>` or `/hof gallery plaque <gallery> scale <n>`; it is kept in the gallery file.
- Every display entity carries a `seasons:display` tag plus gallery, cell and season ids. Every interaction with one is cancelled.

### Archive view

- Opened from the archive anchor or the figure. Title: "\<name> · Season \<n>".
- A 54-slot chest view, with more pages when needed.
- Built from a throwaway copy. Every item is tagged `seasons:archived`, and all clicks are refused (see Security and integrity).

**Archive anchor block.** Use a real chest, barrel or any block the builder likes as the archive anchor. It opens like a chest, and hovering shows full tooltips: names, enchantments, lore, trims, durability, shulker box contents. No real container sits behind it, so nothing can be taken, hoppered out, broken open or exploded. Figures and trophy displays cannot show hover tooltips in the world, which is why the figure opens the same view.

### Moving cells (M14)

A cell's contents can be lifted and set down in another cell, so a Hall can be reordered without rebuilding it. What moves is the cell's **interior, its bounds**: every block with its state and block entity (a container's contents included), the decoration entities inside (item frames and their items, armour stands and their gear, paintings, cushions, items on the floor; `cells.moveEntities: true`, or `false` to refuse a cell holding one), its anchors, its owner, card, placeholder and dealt flags, and Seasons' displays, redrawn rather than moved. Players never move, and walls, floor and roof lie outside the bounds and stay.

- **Commands** (`seasons.admin.hof`, each with `--dry-run`): `/hof cell contents swap <a> <b>` swaps two cells' contents and owners; `/hof cell contents move <cell> <to>` moves one into an empty cell (no owner and nothing but air inside); `/hof gallery shift <gallery> <from> <to>` moves the run of cells from `from` to `to` along by one in the gallery's cell order, `to` being empty; `/hof gallery order <gallery> by rank|name|first-join` reorders a gallery's owned cells, `rank` by `cells.rankBy` with the best nearest the hub, as `ranked` deals. An ordering is a list of swaps, each its own transaction. `/hof cell contents undo [cell] [--force]` and `/hof undo` put back the last move if neither cell changed since.
- **Which cells.** The same size and dimension; a turn of 90°, 180° or 270° is made when the doorways face differently (the gate's side, else the doorway the default layout finds), and blocks, entities and anchors turn with it. Refused, with what and where: different sizes, a player inside, a cell being decorated by its owner, a block entity or entity of another plugin's. Any kind of cell moves: legacy, imported, archived, live, empty.
- **Ordering by itself.** A gallery file's `order: rank` keeps the gallery in rank order: during a season, at most once a day at `cells.orderAt` (05:00, server time), and never while the decorating window is open unless `cells.orderWhileOpen: true` (then a cell its owner is in is skipped); also once when the window opens and once when it closes, before the cells lock. A cell someone is in is skipped until next time.
- **Nothing lost or doubled.** Each swap or move is journalled: both cells are snapshotted (blocks, block entities, entities, anchors and owners) and saved under `data/cells/`, then `CELL_MOVE_STARTED`; the cells are written from the snapshots, the destination checked against its snapshot, the anchors and owners saved, the world saved to disk, then `CELL_MOVE_DONE`. A move a crash cut short is rolled back at the next start: both cells are written wholly from their snapshots, so it never matters which chunks the game had saved. Every move is audited.

### Displays in the Hall (M14)

Live displays show "this server, now" in the Hall, drawn as display entities and mannequins like figures, never real items.

| Display | Shows |
| --- | --- |
| `podium` | The top three by a measure as mannequins on the anchor, first in the middle, in their gear (or skin only, by `hof.live.figure` and each player's own setting), each with name and number; since 1.12.1 the figures show no name tag or label of their own, as the podium's text names them |
| `leaderboard` | The top N (5 by default) by a measure as text; since M15 each viewer near it who is on the board sees one line of their own under it, for them alone: their place in the top, their place below it, or their number while they hide from the leaderboards |
| `counter` | One number with a label: a measure's total over everyone, or the count of players, deaths or firsts claimed |
| `race` | A bar each for the top N towards a goal, such as "Advancements: Alex 61 / 122" |
| `firsts` | The season's firsts, claimed and still up for grabs |
| `clock` | Days into the season, and the next thing coming |

- **Placing.** `/hof display add <id> <kind> [measure] [--top N] [--season this|all|<n>] [--goal N] [--facing viewer|fixed] [--scale N] [--at x y z]` at the block an admin looks at (or the one typed), facing them; `/hof display move <id> [position]`, `turn <id>`, `set <id> facing|scale <value>`, `remove <id>`, `list`, `info <id>`, each undone by `/hof undo`. Since 1.12.1 a display's text either turns to its reader (`viewer`, the default) or keeps the way the display faces, like a sign (`fixed`), and is drawn at a size from 0.25 to 4 (1 by default), podiums' names and title included; a podium's figures stay life size. The wand's Hall menu on a display's block moves it (picked up, turned by sneaking and scrolling, put down with a right-click, put back with a left-click) or turns it, each one change `/hof undo` takes back. Displays live in `displays.yml`. A display must be in the hub, a gallery, a museum or a **display area**: `/hof area add <id>` (the wand's selection), `remove <id>`, `list`, kept in `hall.yml`. A display area is Hall for protection, as a museum is, and may not overlap the hub, a gallery or another area.
- **A showcase gallery.** A season gallery's `showcase: <measure>` (`/hof gallery showcase <gallery> <measure>|off`) binds its cells to ranks: the cell nearest the hub shows whoever is first by the measure as a live figure with their plaque, the next nearest second, and so on. Cells change hands as the ranking does, redrawn, never moved; nobody decorates them and they aren't dealt during the season. When the season ends the ranking is fixed, each cell is dealt to the player it shows, and they are archived there as usual.
- **Privacy and load.** Players hidden from the leaderboards (`/web privacy`) aren't shown on podiums, leaderboards, races or showcases, and the next moves up; alts are left out; a counter names nobody. A display redraws only while someone is within `hof.live.radius`, at most every `hof.displays.every` (30 s), and only when its numbers changed. Numbers come from one cache, worked out off the server thread.

### Importing Season 1's cells

Season 1's cells were built by hand. Each has an armour stand wearing the player's gear and head, and one or more chests of the rest. `/hof import` turns each cell into the same archive record a rollover makes, without losing or reordering an item, and the hallway looks the same afterwards. It runs once, on a copy of the world first.

1. **Tag the gallery and cells.** `/hof gallery create season-1 1`, then `/hof cell new season-1 <id>` and wand-select each cell's bounds. No anchors are needed: the import finds them.
2. **Dry run.** `/hof import season-1 --dry-run` scans every cell and writes `import-season-1.txt`: for each cell, the owner it found, the stand's gear, each container and its item count, item frames, and anything it can't place. Nothing changes.
3. **Owners.** The owner comes from the player head on the stand (its profile id). A cell with no head, two heads or someone else's head is flagged; set it with `/hof cell assign <cell> <player>` and run the dry run again.
4. **Import.** `/hof import season-1` converts cell by cell, journalled like an archive, so a crash resumes where it stopped.
5. **Check.** For every cell the import compares item counts and a hash of every item before and after, writes both to the audit log, and stops at the first mismatch. Then `/hof reconcile season-1` and walk the hallway.
6. **Undo.** `/hof import undo season-1 [cell]` puts every item back exactly where it came from, from the record, which keeps each item's original position.

What each part of a cell becomes:

| In the Season 1 cell | After the import |
| --- | --- |
| Armour stand with armour, held items and the player's head | A mannequin wearing the same gear, with the skin from the head's texture, so the figure looks as the player did then. The stand is removed |
| Each chest, barrel or shulker box in the bounds (a double chest counts as one) | One page of the archive view, in the same slot order. The container stays as an empty, protected archive anchor that opens the view at its own page |
| Shulker boxes inside chests | Kept whole, contents and all, and shown in the tooltip |
| Items in item frames | Trophy anchors showing the item; the item is stored in the record |
| Signs, books and other decoration | Left in place. Sign text is copied onto the season card |
| Statistics and advancements | Unknown for Season 1, so the season card says "Season 1 · imported" and leaves them off |

Items keep their own data: the server already upgraded them when the world was upgraded, and the record stores them with the current DataVersion. Cells with chests but no stand import without a figure. Remove the old barrier blocks after the import, because the Hall's own protection takes over.

**Or keep them as they are.** A wing that should stay hand-built can be a `legacy` gallery instead (`/hof gallery create season-1 1 --legacy`): barriers, chests and armour stands stay, protected, and the automated seasons go on beside it (see Galleries).

## Visiting the Hall of Fame

Players visit from a safe spot next to a bed and return to where they left, or the nearest safe place if it has changed, or click a link to go somewhere else. Nothing can be stashed in the Hall or carried out of it, and links never lead into land that is locked.

**Entry**

- `/hof` (alias `/halloffame`) or sneak and right-click a bed with an empty hand.
- Plain `/hof` always lands at the Hall spawn in the hub; with no Hall spawn set it is refused. `/hof <season>` or `/hof <player>` lands at that gallery's or cell's entry anchor.
- A link to the Hall (see Links) skips the bed check; the other checks apply.

**Entry conditions** (each configurable)

| Check | Default |
| --- | --- |
| Distance to a bed | Within 3 blocks of any bed of any kind, straw beds included (options: own respawn bed only; `hof.entry.requireBed: false` drops the check) |
| Hostile mobs nearby | None, using vanilla's can't-sleep check |
| Recent damage | None in the last 10 s |
| Movement | On the ground; not riding, gliding, falling or swimming |
| Hazards | Not in lava, fire or powder snow |
| Cooldown | None |
| Command rate limit | 1 attempt per 5 s |

A failed check tells the player which one failed, such as "Monsters are nearby". Holders of `seasons.hof.anywhere` (ops by default) skip every check but the rate limit, and so does everyone while `hof.entry.anywhere` applies (1.8.2): `never`, `after-homecoming` (the default: the season's open stage) or `always`.

**Return**

- `/hof leave`, or step on an exit anchor (a pressure plate or other block marked `exit` in a gallery or the hub).
- The player returns to the saved position, dimension, yaw and pitch, and their previous game mode is restored.
- **No saved position.** A player who arrived without one (after a respawn or a first join at a Hall spawn that is the world spawn) goes to the current season's spawn with `/hof leave` (`hof.leaveWithoutSpot: season-spawn`; `refuse` refuses instead). During the Intermission everyone stays in the Hall, except holders of `seasons.hof.roam`.
- **Return safety.** The saved spot may have changed while they were away. Before returning, Seasons checks it: a solid block to stand on, no lava, fire, magma or powder snow at feet or head, room to stand, and no hostile mobs within 8 blocks. If a check fails, the player goes to their bed (respawn point) if that passes the same checks, then the nearest safe spot within 8 blocks, then the season spawn, and is told why.
- On arrival the player gets 5 s of damage immunity.
- The saved position survives logouts and restarts.

**Leaving and sealing**

- `hof.sealed` says what leaving the Hall's bounds by some other route (walking, falling, another plugin's teleport) does:
  - `intermission` (default): outside the Intermission the player simply leaves. They stay where they land, their game mode comes back and their saved position is dropped. During the Intermission they are brought back to the Hall spawn, since no zone is in force then.
  - `always`: they are returned to their saved position; during the Intermission, with none, to the Hall spawn.
  - `never`: they always simply leave.
- Locked zones still hold outside the Hall: leaving into one is refused by the zone, as any other way in is.
- Inside the Hall: adventure mode, no item dropping or pickup, no ender pearls or chorus fruit, no riding entities in. Visitors may walk into any cell with access mode open, and sit on cushions there.
- Exception: during the decorating window, owners are in survival inside their own cell's bounds. Players in creative or spectator mode keep their mode.
- Ops are not exempt unless they hold `seasons.hof.bypass`, or build in creative mode.
- **Interaction policy** (M11). Deny by default stays the rule; `hof.interactions` is its configurable exception, a list of places (hub, hallways, own-cell, others-cells, locked-cells, museum) for each harmless kind: `sound`, `ride`, `read`, `redstone`, `doors`, `sit` and `craft`. As installed (Strict) it is doors and cushions everywhere. Whatever moves an item or sets a respawn point is never allowed.
- **Exchange** (M11). `hof.exchange` (`never`, `after-homecoming` or `always`) lets players drop and pick up their own items on the hub's floor, never in a gallery or cell and never from the end countdown to launch. What nobody took goes back to whoever dropped it, or their vault's Returned page. Only players' own items move, and never across a rollover.
- **Roaming.** Holders of `seasons.hof.roam` (ops by default, or a LuckPerms group) are never held in the Hall: during the Intermission, or with `hof.sealed: always`, they leave by any route, `/tp`, links and `/hof leave` included. That is how an admin shows the spawn candidates on a livestream, or adds new ones, between seasons. Launch still moves them to the new spawn with everyone.

**Links**

- A link is one destination with any number of triggers (M8): blocks, areas and floating text, made with `/hof link add`, by placing a link sign from `/hof link item`, or from the wand's menu anywhere. A block is clicked (`use`, the default), stepped on (`step`, the default for pressure plates and tripwire) or either (`both`): standing on a button or a sign never takes it. Seasons takes over the click, so a button sends no redstone and no command blocks are needed; command blocks can still send players along a link with `/hof link send <selector> <link>`.
- Destinations: `hall` (the Hall spawn), `season <n>` (that season's spawn; a past season's is recorded with `/season spawn record`), a spot (`/hof link to`), a named point (`/hof point add`), another link's landing (so two links make a two-way pair, `--two-way`), a gallery's entry, or `return` (as `/hof leave`).
- Who may take a link, and when: everyone (links to the Hall and to season spawns, by default), ops (others, by default), or holders of a permission node such as a LuckPerms group's; and always, after Homecoming, in a stage, or by players of a season (`/hof link access`, `when`). Ops, and holders of `seasons.link.anytime`, take any link whatever its `when`, unless the link is `--strict` (`hof.links.opsSkipWhen`, on by default; 1.8.1). Who may take it still applies to them, and so do locked zones.
- An admin sneak-clicking a trigger, or clicking one with the wand, gets the link's editor (Paper's dialog, or a choice menu where it can't show): where it leads, its name, who may take it, test it, remove it. Sign lines and floating text are styled with MiniMessage colours and decorations, a sign glowing without ink; click and hover tags are stripped.
- A link to the Hall skips the bed check; the other entry checks apply. With `hof.links.returnToLink: true` (default), `/hof leave` brings the player back to the link they came from.
- A link into land locked for that player now is refused with the reason ("Season 1's spawn opens at Homecoming"), and works once Homecoming or `/season unlock` opens it. Links out of the Hall are refused during the Intermission, except for holders of `seasons.hof.roam`.
- A link can also be an area of up to 32 blocks a side, such as a doorway or a frame in the sky: walking or flying through it, an elytra flight included, takes the player along it. Exits can be areas too.
- Arriving runs the return-safety checks and gives the usual immunity. Leaving the Hall by a link restores the game mode and drops the saved position.
- TheRanch: a link per season in the hub, to each season's spawn, and a link back to the Hall at each season's spawn. Link blocks outside the Hall can't be broken or changed except by builders. Links live in `<world>/seasons/links.yml`; the links 1.1 and 1.2 kept in `hall.yml` are copied there once, buttons, signs and doors becoming click-only and everything else firing as before, and `hall.yml` is left as it was so the previous Seasons still runs (`/hof link upgrade report|done|import|forget-old`).

**Arriving at season end.** Archiving sends everyone to their own cell (`archive.arrival: cell`, default), where they wake at the live event; `hub` sends them to the Hall spawn instead.

## Old world, zones and Homecoming

The old world has two states. Until Homecoming it is locked: nobody can enter it, change it or take anything from it, and ender chests stay sealed. At Homecoming the whole world unlocks at once, so old bases, chests and items are all playable again: take a stack of Season 1 blocks and build with it, or upgrade a Season 1 base. Nothing is wiped. Seasons enforces the lock with zones an admin draws. A server can make a zone announce-only or no-build instead of blocked; TheRanch blocks.

**Zone model**

| Field | Values |
| --- | --- |
| `id` | Slug, such as `peter-base` or `iron-farm` |
| `dimension` | Any dimension id, such as `minecraft:the_nether` |
| `shape` | `box`, `cylinder`, `polygon` (3 to 64 corners, with a y range), `outside` (of a circle or box), `y-above`, `y-below`, and `union` and `difference` of other shapes, nesting three deep (M11) |
| `mode` | The mode while locked: `off`, `announce`, `block` or `no-build` |
| `lockedUntil` | An unlock condition (below) |
| `afterUnlock` | The mode once unlocked: `off` (default) or `no-build` |
| `exempt` | Regions that are never enforced (the Hall by default) |
| `message` | Text shown on a block or announce |
| `group` | Zones of one group lock, unlock, announce and appear on BlueMap together, with one message; `/season unlock <group>` works like a zone id (M11) |

**Old-world zones at TheRanch**

| Area | Until Homecoming | After Homecoming |
| --- | --- | --- |
| Seasons 1 and 2 land in the overworld: one `old-world` circle around 0,0, plus a box for any build outside it | Locked (`block`): no entering, building, breaking or taking | Unlocked (`off`): everything playable |
| The Nether below the roof: one `old-nether` circle at an eighth of the radius, up to y 127 | Locked (`block`) | Unlocked (`off`) |
| The nether roof (y 128 and up) | Not locked | Not locked |
| Ender chests | Sealed in the ender vault, read-only | Everything withdrawable |
| The End | No zones: the main island is shared, and untouched outer islands are regenerated. For a server-wide opening, an admin may lock it with a zone for the event and unlock it with a countdown (1.7.0) | Same |

An admin draws `old-world` standing at 0,0 with `/season zone add old-world cylinder <radius>`, with the radius just past the furthest Season 1 or 2 build (BlueMap shows it, and players list far-off builds in questionnaire Q18). Any build outside the circle gets its own box with the wand and `/season zone add <id> box`. Then `old-nether` the same way in the Nether with `--max-y 127`, so the roof stays open. Every new zone defaults to mode `block` until Homecoming and `off` after it. The new spawn must sit outside every zone, which validation checks; leave at least 2,000 blocks between the circle's edge and the spawn. The Hall at 0,0 is exempt, so `/hof` still works, and leaving the Hall's bounds sends a visitor back where they came from. The End has no zones: its main island is shared every season, and only untouched outer islands are regenerated (see the runbook).

**No distance limit outside the lock.** Players can go as far as they like from the new spawn, in any direction, up to the edge of the old world. Seasons tracks the furthest block each player places, which feeds the season card, an award, and the choice of next season's spawn.

**Block mode**

- Check every online player every 10 ticks, a tenth of players per tick. Remember each player's last valid position.
- On entry: teleport back to the last valid position, show a title and action-bar message, reset velocity. Dismount from vehicles first, and stop elytra flight.
- Cancel portal travel, teleports, and ender pearl or chorus fruit landings whose destination is inside a blocked zone.
- New nether portals generated by players must not link into a blocked zone. If they would, the trip is cancelled with a message.
- Nothing inside can be changed or taken from outside the edge either. Breaking, placing, opening, buckets and interaction with blocks or entities inside the zone are refused, and pistons, hoppers, liquids, fire and explosions can't cross the edge.
- A player who logs in inside a blocked zone (for example after an admin draws one around them) is sent to the season spawn and told why.
- Holders of `seasons.zone.bypass` are exempt.

**No-build mode**

- Anyone can enter, open containers, use farms, doors, buttons and levers, and trade.
- Placing or breaking blocks, filling or emptying buckets, placing or breaking item frames, paintings, armour stands and cushions, and lighting TNT are refused with a message.
- Explosions and fire inside the zone break and burn nothing.
- Holders of `seasons.zone.bypass` can repair.

**Announce mode**

- On entry, broadcast once per player per zone per day, such as "Peter entered the industrial district (opens at Homecoming)".
- Optionally post the same line to Discord.

**Unlock conditions**

| Kind | Example |
| --- | --- |
| Manual (always works as an override) | `/season unlock homecoming` |
| Fixed date | `date: 2027-01-10T19:00+11:00` |
| Time after launch | `after: 21d` |
| Milestone | `dragonKilled: true`, `playersReachedEnd: 3` |
| A while after the dragon (1.7.0) | `dragonKilled: 15m`: that long after the season's first kill. A kill recorded before 1.7.0, whose time Seasons doesn't know, counts as long ago |
| Combination | `any: [...]`, `all: [...]` |

The default is `manual`. The manual command always works as an override, whatever the condition. A zone's condition, and Homecoming's, can be set by command: `/season zone until <zone|homecoming> manual | homecoming | dragon [15m] | date <time> | after <time> | players-in-end <n>` (1.7.0); `any` and `all` stay in the file.

**Countdowns** (1.7.0). `/season unlock <zone|group|homecoming> --countdown 10s` unlocks after a countdown everyone online sees: a broadcast and Discord post when it starts ("The end opens in 10 seconds!"), a boss bar with the time left, the last 10 seconds as titles, and when it runs out the unlock, with a "Go!" title for a zone. A countdown is kept in `season.json`, so it outlasts a restart. `/season unlock <target>` with no option, or with `--now`, unlocks at once and ends any countdown to it; `--cancel` stops one, as does `/season lock` on its zone. An unlock that comes by itself (a date, a time after launch, or a wait after the dragon) shows the same bar and titles from `zones.countdownBar` before it (default 15 minutes; `0s` shows none). When the dragon dies and Homecoming waits a while for it, everyone hears how long, and admins get the `/season unlock homecoming --now` that skips the wait.

**Zones drawn from elsewhere** (1.7.0). `/season zone add <id> <shape> --in <dimension>` draws a zone in another dimension than the one the admin stands in, or from the console: an End-wide lock for an event is `/season zone add end y-above -64 --in the_end --now`, then `/season zone until end manual`. `/season zone message <zone> <text|none>` sets what a player kept out reads, instead of "The end is locked until …".

**Homecoming event.** For everyone at once: a title and sound for everyone online, a chat broadcast and a Discord post, fireworks at the spawn. Every old-world zone switches to its `afterUnlock` mode in the same tick. Ender vaults switch to withdraw-only for everything. BlueMap's locked-zone areas are replaced by no-build areas where that applies. With the default afterUnlock: off, the whole world is unlocked: old bases, chests and items are all playable, so players can build with a stack of Season 1 blocks or upgrade a Season 1 base. Hall of Fame archives stay view-only: Homecoming unlocks the world, never the Hall.

**Showing zones.** Locked zones are published as BlueMap area markers, which Map Link shows on players' Xaero maps. For servers that use an `outside` circle as a frontier, a per-player world border can draw it (visual only; enforcement stays with the plugin). The vanilla world border is never used, because `/hof` takes players to 0,0.

## Ender vault, museum and dragon egg

Ender chests count as old-world storage, so they are sealed at rollover and opened at Homecoming. One-off trophies go in a display-only museum, and every season's dragon egg goes to whoever slays the dragon.

**Ender vault**

- At archive time, ender chest contents go into a per-player vault record stamped with the season.
- Before Homecoming, `/vault` shows the contents read-only.
- After Homecoming, `/vault` is withdraw-only. Clicking an item runs a server transaction: remove it from the record, persist, then give it to the player. If the give fails (full inventory), the removal is rolled back. The menu itself never moves items, and depositing is impossible.
- After Homecoming everything in the vault can be withdrawn, collectibles included.
- A player with vaults from several seasons sees one page per season, plus a "Returned" page for curator returns and dragon eggs that couldn't be handed over. The Returned page is withdrawable at once, even before Homecoming.
- Policy `archive` sends ender chest contents to the archive view instead (never returned). Policy `keep` leaves them in place.

**Museum**

- A gallery of kind `museum`: trophy anchors, no owners, display-only forever.
- `/museum add <anchor> [label]` takes the op's held item into the store and renders it as an item display with a plaque line (label, season, credit).
- `/museum remove <anchor>` returns the item to the op, with an audit entry.
- Museums are set up by command (M11) and belong to no season: `/hof museum create`, `plinth add`, `plinth egg`, `board` and `tour`, and `/hof gallery kind` converts a gallery none of whose cells is owned. A museum can stand anywhere: it counts as Hall for protection, no zone applies in it, and `/hof hall check` only notes that it doesn't touch the hub.
- `/museum [id]` visits a museum's entry with `/hof`'s entry checks, `list` lists them and `leave` is `/hof leave`; a link can lead to `museum [id]` (M11).
- Clicking a plinth shows its item view-only with its whole tooltip; sneak-clicking it, or its plaque, its card: label, season, who it came from and its story (`/museum story`). A tour is numbered floating links from plinth to plinth. A board lists a season's firsts and awards as text and holds no items (M11).
- **Dragon egg wall.** One trophy anchor per season, tagged `egg`. From the moment the season's dragon falls (1.8.4; before, at season end) Seasons shows a display egg there with the plaque "Season 3 · slain by Taran", and the season's awards join it at the end. The real egg stays with its winner, in their archive if they carried it.
- First use at TheRanch: move the original dragon egg from Harryz101's ender chest onto the first egg plinth before the rollover. Otherwise it gets sealed in his vault.
- **Seasons before Seasons** (1.7.0). `/season firsts add <season> dragon|nether|end <player> [time]` records a first of a season played before Seasons saw it, refused for the season in progress and later ones; `/season firsts remove <season> <key>` forgets one, and `/season firsts [season]` lists any season's. A past season's recorded slayer fills its egg plinth like any other. `/museum add <anchor> [label] --season <n> --credit <name>` gives a trophy from such a season its own season and credit on the plaque, instead of the season in progress and the op.

**A dragon egg every season** (`dragon.newEggEachSeason`, default true)

- At launch, the plugin clears the End's "previously killed" flag through Paper's DragonBattle API. The game may not save that change, so until the season's first kill, every time the End loads with the flag set Seasons clears it again, with a warning and an audit entry (1.7.0). `/season status` says whether the next kill drops an egg and how many end gateways the fights have opened.
- Players respawn the dragon with four end crystals, as in vanilla. Seasons tracks everyone who damages it.
- **The slayer gets the egg.** The slayer is the player who caused the final blow, including by arrow or by a crystal they set off. If no player caused it, the player who dealt the most damage is the slayer; if nobody damaged it, the egg stays on the portal as in vanilla. When the egg appears on the exit portal, Seasons removes it and gives it to the slayer, named "Season 3 Dragon Egg" with the lore "Slain by Taran" (1.8.4). If their inventory is full or they have left, it goes to the Returned page of their vault.
- **Fanfare.** A title and sound for everyone online, fireworks over the exit portal, a chat broadcast, a Discord post, and the season first "Dragon slayer". Once the egg is the slayer's, in hand or on their Returned page, a second broadcast and post say who holds it: "Taran now holds Season 3's dragon egg." (1.7.0).
- **End credits every season** (`resets.credits`, default `reset`, 1.7.0). Archiving forgets that a player has seen the end credits, so each season's first trip home from the End plays them again, as advancements start over. `keep` leaves the game's own rule: only a player's first trip ever.
- Later kills in the same season drop no egg, as in vanilla.
- **Giving an egg again (1.8.4).** `/season egg give <season> [player]` puts a new egg, named for the season and its recorded slayer, on the Returned page of the slayer's vault (or another player's), and into their inventory if they are online with room. It is a new item, like the egg each season's first kill makes: nothing is copied from an archive or the museum. A season with no recorded slayer is refused, pointing at `/season firsts add`.

**Collectibles** (armour trims, pottery sherds, music discs) are items like any other: archived if carried at rollover, locked with the old world until Homecoming, playable after it. The new spawn sits within reach of a stronghold, so every season can still be finished.

## Curation

Curators can move items out of an archive, but only through curation actions that are saved, audited and announced. The archive view itself never becomes an editable chest. Rare items, such as a heavy core or a nether star, are archived like everything else; a curator moving one into the museum is the rare exception, not a routine.

**Curator view.** Open it with `/hof curate <player> <season>`, or by sneak-clicking a cell's archive anchor or figure while holding `seasons.curate.view`. It shows the figure's equipment and the archive contents, with full tooltips.

**Actions** (click an item, pick an action, give a reason)

| Action | Where the item goes | Permission |
| --- | --- | --- |
| Museum | Straight into a chosen museum trophy anchor with a plaque, never through anyone's inventory | `seasons.curate.museum` |
| Return to owner | A "Returned" page in the owner's ender vault, withdrawable at once (even before Homecoming), so it works while they are offline | `seasons.curate.return` |
| Take | The curator's inventory, with the `seasons:archived` tag removed | `seasons.curate.take` |
| Destroy | Removed from the record and kept 30 days in a recycle bin; `/hof curate undo <id>` restores it | `seasons.curate.destroy` |

**Transaction.** Each action removes the item from the record, saves the record, then delivers the item. If delivery fails (full inventory, missing anchor), the removal is rolled back. Clicks are queued per curator, as with the vault.

**Permissions.** `seasons.curate.view`, plus one node per action. Players never get them by default. They default to ops, who can already spawn any item, so this adds no new power. With LuckPerms, grant them to a `curator` group instead.

**Transparency.** Every action needs a reason (`curate.requireReason`, default true). It writes an audit entry: item snapshot, owner, season, slot, destination, curator and reason. It also posts to the admin webhook, and tells the owner in-game (at next login if offline) and on Discord.

**Effect on displays.** Removing equipped gear updates the record, and reconciliation redraws the figure from it.

## Stats, season cards and awards

The plugin snapshots vanilla statistics at the start of each season and compares them at archive time. The differences, plus advancements and the furthest block placed, become a season card in each cell, a set of awards and the season firsts.

**Baselines.** At launch, and at a player's first login in a season, their vanilla statistics are copied into their record. The archive stores end minus baseline.

**Furthest block placed.** On every block placed in the overworld, Seasons compares its horizontal distance from the season spawn, and from 0,0, with the player's best so far. The check is in memory and saved with the player record. Blocks placed in the Hall don't count. `/season status` shows the season's furthest block from 0,0, which guides where the next spawn goes.

**Season card** (a written book on the plaque anchor, or a text display)

- Name, season, first and last day played.
- Highlights: play time, deaths, mob kills, player kills; distance travelled (walking, sprinting, swimming, flying, elytra, boats, minecarts and horses combined); diamonds and ancient debris mined; blocks placed and mined; advancements, such as "88 / 122"; furthest block placed; dragon credit; where they ended the season.
- Every season first they earned.
- Further pages: every statistic on the General tab of the vanilla statistics screen, as this season's difference.
- Seasons Web's profile shows the full per-item, per-block and per-mob tables.

**Awards** (configurable list, computed at season end, announced during Intermission)

| Award | Statistic |
| --- | --- |
| Most deaths | Deaths |
| Furthest travelled | Combined distance |
| Most dedicated | Play time |
| Deepest pockets | Diamonds mined |
| Dragon slayer | The season's dragon slayer |
| Furthest builder | Furthest block placed from the season spawn |
| Most advancements | Advancements completed this season |

Each winner gets a trophy item display in their cell and a line on the museum's season plaque. Ties share the award.

**Season firsts** (broadcast in chat and on Discord, so there is friendly competition, and recorded on the season card)

- First to the Nether, first diamond, first to the End, first elytra, and the dragon slayer.
- First to each advancement. Advancements reset every season, so every one is a race again.
- First to have each item on a configurable rare-items list in their inventory, such as a heavy core, a totem of undying or a trident. Seasons notices within 30 seconds, in the inventory sweep it already runs.

**Season summaries (M12).** When a season's awards are worked out, Seasons writes its summary, `data/summaries/s<n>.json`, kept for good: for every archived player their name, first and last day, play time, the headline figures (play time, deaths, mob and player kills, distance travelled, diamonds, ancient debris, blocks placed and mined, advancements, furthest block placed, jumps, fish caught, villager trades, animals bred, damage dealt), their rank among the season's players for each (1 for the most; ties share a rank; alts and imported cells aren't ranked), their cell, firsts and awards; and for the season its dates, the dragon's slayer and day, its firsts, awards and totals. It is written again when a late player is archived into the season, and on the first start after an upgrade for every finished season with archives but no summary. `/season summary rebuild <season>` writes one again by hand. History, recaps and exports read summaries, never archives. Privacy isn't stored in it: it is the player's choice now.

**Season recaps (M12).** A player's recap of a finished season is a few cards picked by fixed rules from the summaries, with the words in `messages.yml`, so the book, the dashboard and the preview image say the same:

1. The season in one line: play time, days and deaths.
2. Up to three figures where they placed in the top half of the season's players, as "3rd of 14". Never deaths, never last place, and only when more than one player was ranked.
3. Each season first they earned, with its day (four by name, then a count), and each award.
4. Up to three figures that changed by a quarter or more since the last season they played.
5. Personal bests (better than every earlier season of theirs) and server records (more than anyone in any season so far).
6. Their cell, and the server's season together.

Recaps are **shared by default**: logged-in players see each other's on the dashboard and with `/season recap`. `/web recap private` keeps a player's recaps, and their figures in yearbooks, to themselves and the admins; `/web recap public` shares them again. A player always sees their own. In game the recap opens as a book (`Players#openBook`): nothing is given, so nothing lands in an inventory that was just archived. The season card gets one line from it on a page of its own, such as "Recap: 1st for distance travelled · 2 firsts". `recaps.openBook` and `recaps.announce` turn the book at the Intermission and the announcement off.

**Measures (M14).** Ranked dealing, the leaderboards, gallery ordering, showcases and Hall displays rank by one model, a measure: `play-time`, `deaths`, `travelled`, `mob-kills`, a General-tab id such as `minecraft:jump`; Seasons' counts `diamonds`, `debris`, `blocks-placed`, `blocks-mined`; typed statistics written `<kind>:<key>` for the game's `mined`, `crafted`, `used`, `broken`, `picked_up`, `dropped`, `killed` and `killed_by`, such as `mined:diamond_ore` or `killed:zombie`; and `firsts`, `awards` and `advancements`. A measure covers this season (the default), all seasons (the game's own totals), or a finished season (`--season 2`, from the General-tab statistics and counts each archive recorded; not typed statistics or advancements). This season's typed statistics count from a baseline taken for each typed measure in use: at season entry, or, for a measure first used mid-season, for everyone at that moment, and its displays then say since when.

**Deaths display**

- One vanilla scoreboard objective per season (`seasons_deaths_s3`, criterion `deathCount`), so history is kept.
- Shown in the tab list by default, so it never clutters the screen. Options: `list`, `sidebar`, `below_name`, `none`.
- A new objective is created at launch, which acts as the reset.

## Integrations

Every integration is optional and loads only when its plugin or setting is present. Seasons runs fully without any of them.

| Integration | What Seasons does | Notes |
| --- | --- | --- |
| [BlueMap](https://bluemap.bluecolored.de/) | Publishes a `Seasons` marker set: season spawn points, spawn candidates before launch, the Hall, the museum, and areas for locked zones (no-build areas after Homecoming). While a season picker is open, a `Season picker` set (M13): past land in red, good land in green, strongholds and pins; and a web addon with the whole picker inside BlueMap, flat or 3D, framed in the dashboard or on its own | Uses BlueMap's API; markers are kept in Seasons' data and republished when BlueMap reloads. The addon talks only to the dashboard's address |
| Live player positions | Nothing | BlueMap's own settings: `hide-vanished: true` and `hide-sneaking: true`, so players disappear from the map while invisible or sneaking |
| BlueMapPlayerControl (optional plugin) | Nothing | Each player can hide themselves from the map with `/bmpc hide` |
| Shared waypoints | `/season marker add <set> <name>` saves the op's position as a BlueMap point, such as the hub or a megaproject | Server-wide waypoints; personal ones stay in Xaero |
| [Map Link](https://modrinth.com/project/maplink) | Nothing server-side | A client mod: it reads BlueMap's players, markers and areas into Xaero's maps, so everything above appears for anyone running it |
| Xaero's Minimap and World Map | Nothing | Client-side personal waypoints; players can start a "Season 3" set |
| Discord | Outbound webhooks only, no bot: reminders, season end, awards, season firsts, the dragon slayer, launch, Homecoming, announce-mode zone entries | A second admin webhook receives alerts (tripwire hits, reconcile repairs, recovery runs). URLs come from the secrets file or environment. |
| Chat bridges (DiscordSRV and similar) | Nothing | Game broadcasts already appear in their relay |
| Permissions | Bukkit permission checks, so LuckPerms or any permissions plugin works | Without one, nodes use the defaults in paper-plugin.yml: player nodes for everyone, admin and curation nodes for ops |
| LuckPerms contexts (M15) | `seasons-phase` (`setup`, `active`, `countdown`, `archiving`, `intermission`), `seasons-stage` (`frontier`, `open`) and `seasons-zone` (each zone a player stands in, or `none`), so a permission can depend on the season; applied at once as they change, without a relog | Read from one snapshot of the season made on the server thread, at once on any thread |
| PlaceholderAPI (M15) | `%seasons_...%` placeholders: season, phase, stage, day, countdowns, what's coming, zones' unlocks, firsts, a player's cell, and a measure's number, rank and top players (`placeholders.measures`) | In the server's language; never coordinates; `%seasons_zone%` only with `placeholders.playerZone`; players hidden with `/web privacy` have no rank or number and are left out of tops |
| squaremap and Pl3xMap (M15) | The same `Seasons` marker set as BlueMap, flat, and the season picker's layer as markers; Seasons publishes to every supported map installed | BlueMap's addon, flat and 3D, stays BlueMap's. Dynmap waits for a build on the supported drops |
| WorldGuard and CoreProtect (M15) | Nothing; `/season setup check` names either when installed and says what to set: the Hall out of WorldGuard's regions or `passthrough` with entry, exit and teleports allowed, and no CoreProtect rollback inside the Hall | A rollback over the Hall can restore blocks, and in legacy galleries' containers items, that Seasons moved |

Spawn candidates are shown on BlueMap only as small previews, one bounded BlueMap map per candidate, so the group can vote on terrain without the whole new area being revealed. The chosen area stays unrendered until launch. Both are BlueMap settings, covered in the runbook. From M13 the season picker does this for the group: suggestions and shortlisted pins get small generated previews within a budget, and the land nobody chose can be pruned afterwards.

## Web companion

Seasons Web, a separate add-on plugin, turns each server into a live dashboard for phones, iPads and second monitors. A static public site explains the plugins and sends people on to their own server's dashboard. It needs Seasons installed, reads game data only through Seasons' API, and is off by default and read-only in v1. Ballots and pins (M13) are its first writes: a player's own choices, never a change to the world; since M15 so is a player's own live-cell privacy, as `/hof privacy`. Everything else stays read-only until M16. Since M15 the Hall page shows each live cell's owner as its plaque does (online, away or last seen) to viewers who may see who's online, the Hall map shows display areas and displays, a leaderboard a display shows says how to see it in the Hall, and the dashboard is shown in the browser's language where `lang/` has a translation.

**Packaging and compatibility**

- Two plugin jars built from one repository, Seasons and Seasons Web, versioned, tested and released together.
- Seasons runs on its own. Removing Seasons Web leaves Seasons and its data untouched.
- Seasons Web declares Seasons as a required dependency in `paper-plugin.yml`, so Paper always enables Seasons first. On enable it fetches the Seasons API from Bukkit's services manager and checks its version against the range it supports, such as `>=1.2 <2.0`. With any other version it disables itself and says which version it needs.
- The boundary: Seasons publishes read-only snapshots and events through `seasons-api`. Seasons Web reads them and owns everything web: the HTTP server, `/web` commands, logins, sessions, `web.yml` and the dashboard page. It registers the `/web` commands itself through Paper's Commands API.
- `seasons-api` follows semantic versioning. A change that breaks Seasons Web needs a new major version.
- Its files live apart: `plugins/SeasonsWeb/web.yml`, and session records in `<world>/seasons-web/`, with tokens stored only as hashes.
- It registers its own permissions, `seasons.web.*`.
- CI runs the end-to-end tests with both plugins installed, on every supported game version.

**Two sites**

| Site | Hosted on | Holds |
| --- | --- | --- |
| Public site | GitHub Pages behind Cloudflare | What Seasons is, the docs, and a connect page. No data and no secrets. |
| Instance dashboard | The Minecraft server, behind the owner's Cloudflare Tunnel or any HTTPS reverse proxy | The dashboard page and its API, served by Seasons Web. BlueMap gets its own address through the same tunnel or proxy, or shares this one at `/map`. The owner decides whether the map is public, for example with Cloudflare Access; TheRanch's is public at map.petepeterepeat.com. |

**Connect flow**

1. On the public site, the player types the server's address.
2. The page fetches `https://<server>/.well-known/seasons.json`: server name, plugin version, API version, enabled features and login methods, all public. It refuses anything that isn't https or isn't a Seasons instance.
3. The browser goes to the instance's dashboard. Every later call is to that same site.

Why not call the instance from the public site: browsers block cookies set by another site, and Safari on iPad does so by default. Serving the dashboard from the instance keeps the session in an HttpOnly, Secure, SameSite=Strict cookie, and keeps tokens out of JavaScript.

**Login (device code)**

1. The dashboard shows a one-time code, such as `K7QX-2M`.
2. The player types `/web link K7QX-2M` in-game.
3. The dashboard, polling, receives a session for that Minecraft account.

- Codes: 8 characters from an alphabet with no look-alike letters, single-use, expiring after 5 minutes, at most 5 attempts per IP per minute.
- Sessions last 30 days (configurable). `/web sessions` lists them and `/web logout [all]` ends them.
- Discord login may come later. Microsoft sign-in is out of scope.

**Access levels**

| Level | Who | Sees by default |
| --- | --- | --- |
| Public | Anyone with the address, when `public: true` | Season clock and countdowns, rules, who's online and the area they're in, the event feed, the embedded map, the Hall of Fame and museum browser, shared waypoints, links |
| Player | Logged in with a linked account | Everything public, plus leaderboards, full profiles with every statistic, and archived gear as text |
| Admin | Players with `seasons.web.admin`, or the child of it for one widget (M10): `.audit`, `.health`, `.players` | Server health (TPS, tick time, memory), the audit log, pending players |

Every widget and field has a visibility setting in `web.yml`. Players can hide themselves from leaderboards with `/web privacy`, and keep their recaps private with `/web recap private` (M12). Two keys come with M12, both at the players level by default: `recaps`, others' recaps, and `records`, everyone's figures from finished seasons (records, careers and comparisons). A player hidden with `/web privacy` is left out of figures others see.

**Widgets**

| Kind | Widget | Data from |
| --- | --- | --- |
| Live | What's coming (1.8.0): a banner along the top of every page counting down to the next timed moment (a zone opening, Homecoming, decorating, the end), else what Homecoming waits for; toasts when a zone opens, a countdown starts, Homecoming comes, decorating opens, the dragon dies and someone holds the egg. Visibility key `next` | Season state, events |
| Live | Season clock with Homecoming and end countdowns, and what Homecoming and decorating wait for | Season state |
| Live | Online players: head, dimension, region (the biome, or the nearest named marker or zone within 200 blocks; never coordinates), AFK | Player snapshots |
| Live | Leaderboards: deaths, play time, distance this season | Stat deltas |
| Live | Event feed: season firsts, dragon kill, joins, announce-mode zone entries | Event queue |
| Live | Map: BlueMap embedded (a link if framing is blocked). Players appear on it under BlueMap's own rules, so anyone sneaking, invisible or hidden with /bmpc hide doesn't | BlueMap |
| Live, admin | Server health | Server metrics |
| Profile | Seasons played, season cards, awards, Hall of Fame cell, archived gear as text with names, enchants and trims | Player records and archives |
| Reference | Hall of Fame and museum browser, season history, current rules and zones, shared waypoints | Galleries, seasons, markers |
| Reference (1.8.0) | Rules and zones: each zone in force with its dimension, what it stops, what it becomes, and when it opens with a live countdown; Homecoming and decorating likewise. Never a zone's edges | Season state |
| Reference (1.8.0) | The Hall map: the hub and every gallery and museum where they lie relative to the hub, north up, each season a link to its plan. Each season's floor plan is turned flat (never mirrored), the end nearest the hub on the left, with a hub marker. The Hall page, and every season selector, opens on the season being played (the one just ended in the Intermission) | Galleries, hub |
| Tool | Overworld and Nether coordinate converter | Runs in the browser |
| Links | Server playlist (Spotify's official embed), Discord, Trello, BlueMap, rules | `web.yml` |
| Progress (M10) | Biome explorer: Adventuring Time's biomes as tiles by climate, ticked when visited, with the leader's count | Advancement progress |
| Progress (M10) | Checklists: every advancement with more than one step, and what's still to go | Advancement progress |
| Progress (M10) | Firsts board: every season first, claimed, up for grabs or yours, with counts, live | Season firsts |
| Progress (M10) | My goals: pins from the explorer, the checklists and the firsts board, kept in the browser only, with a share link | The browser |
| Profile (M10) | My season: headline stats with a week's trend and last season's figure, advancements, cell, firsts, awards | History, profile |
| Reference (M10) | Server at a glance: players online over a day or a week, busiest hours, season progress, the dragon, the first to the Nether and the End | History, season state, firsts |
| Reference (M10) | Hall floor plan: each wing from above, its cells as tiles with their owners, never where it is | Galleries |
| Links (M10) | Notices pinned by the admins, each until a date | `web.yml` `notices` |
| Profile (M12) | A season recap, `/recap/<season>[/<uuid>]`: the cards as a deck (a row that scrolls on a phone), where the player sits among the season's players for each placing, every figure with its rank, how to keep it private, and **Download my data** for their own | Summaries |
| Reference (M12) | Seasons side by side: dates, days, players, the dragon, firsts and award winners; a chosen figure's total by season; two seasons compared figure by figure. On the History page | Summaries |
| Reference (M12) | Records: the most in one season for each figure, with the runners-up, and the ten best for a chosen figure. On the History page | Summaries |
| Profile (M12) | Career, on a player's profile: seasons played, awards, firsts, totals, each figure by season, and a link to every recap | Summaries |
| Live (M13) | The season picker: `/pick` for players (the map, a verdict for any spot, pin and vote), `/screen/picker` for a stream (large, dark, no controls, a QR code drawn in the browser), `/admin/picker` for moderators (`seasons.web.admin.picker` or `seasons.picker.moderate`). Visibility key `picker`, players at least, never public | Season picker |
| Live (M13) | Votes: open and recent votes with their counts, and a vote button for logged-in players. Visibility key `votes` | Votes |
| Reference (M13) | Events: web.yml's `events`, with an `.ics` feed at `/calendar.ics` and reminders in game and by notification. Visibility key `calendar` | `web.yml` |

Others' **counts** (biomes, advancements) are seen at the players level (`progress.counts`); **which** biomes and criteria someone has only by that player and admins (`progress.criteria`). `/web privacy` hides a player's counts and history from other players. Seasons Web keeps its own **history** for its charts: online counts with server health every 5 minutes and each online player's headline stats every hour, in daily files in `<world>/seasons-web/history/` kept 90 days (`history.enabled`, `history.keep`, `history.sample`). Counts only, never positions.

**Second-screen mode.** A landscape layout for an iPad on a stand: large type, dark theme, auto-refresh, and the Screen Wake Lock API to stop the display sleeping. Its widgets and their order come from `web.yml`. The map, if listed, is large on the left (M10).

**Layout and look (M10).** The map fills its card, with a full-screen button and a link to open it on its own. Widgets come in named sizes (small, medium, large, extra large and tall), and the layout editor offers only the sizes a widget can fill. Players and admins each get a default layout; admins see their widgets first. Every stat, award and first explains itself in a tooltip that works with a mouse, a tap and the keyboard. Charts are drawn by the dashboard itself in the `design/` palette and never rely on colour alone: each has a text alternative.

**Example: `plugins/SeasonsWeb/web.yml`** (TheRanch's values; placeholders in brackets)

```yaml
schema-version: 1
enabled: true
bind: 127.0.0.1:8124              # BlueMap keeps 8100
public-url: https://seasons.petepeterepeat.com
public: true
proxy:
  trusted: [127.0.0.1]            # cloudflared runs on the same machine
  client-ip-header: CF-Connecting-IP
links:
  - { label: Server playlist, url: "https://open.spotify.com/playlist/[ID]", embed: spotify }
  - { label: Discord, url: "https://discord.gg/[INVITE]" }
  - { label: Planning board, url: "https://trello.com/b/[BOARD]" }
  - { label: Map, url: "https://map.petepeterepeat.com", embed: frame }
screens:
  second-screen:
    layout: landscape
    widgets: [season-clock, online, leaderboard, event-feed, map, links]
visibility:
  online.region: public           # public, players, admins or hidden
  event-feed: public
  leaderboards: players
  profiles: players
  server-health: admins
sessions:
  lifetime: 30d
```

**API** (read-only in v1, JSON, versioned under `/api/v1`)

| Endpoint | Access | Returns |
| --- | --- | --- |
| `GET /.well-known/seasons.json` | Public | Instance metadata |
| `POST /api/v1/auth/device`, `GET /api/v1/auth/poll` | Public, rate-limited | A device code; the session cookie once linked |
| `GET /api/v1/season` | Public | Phase, stage, dates, countdowns; free play or final decorating and when it starts (`decorating.stage`, `decorating.finalAt`, 1.8.4) |
| `GET /api/v1/players/online` | By visibility | Online players |
| `GET /api/v1/players/{uuid}` | Own profile, plus public fields of others | Profile, seasons, cards, awards |
| `GET /api/v1/hall/{season}`, `/hall/{season}/{uuid}` | By visibility | Gallery, and archive contents as text |
| `GET /api/v1/leaderboards?season=` | By visibility | Rankings |
| `GET /api/v1/events` | Player | A server-sent event stream |
| `GET /api/v1/waypoints`, `/api/v1/links` | By visibility | Shared waypoints and links |
| `GET /api/v1/advancements` | By visibility | The catalogue: id, title, parent, criteria; the biomes Adventuring Time needs and the bonus ones (M10) |
| `GET /api/v1/advancements/progress` | `progress.counts` | Everyone's counts this season (M10) |
| `GET /api/v1/players/{uuid}/advancements` | Own, or `progress.counts` (`progress.criteria` for which) | Counts, and the criteria awarded (M10) |
| `GET /api/v1/firsts?season=` | By visibility | Firsts claimed and up for grabs, with counters (M10) |
| `GET /api/v1/history/online?range=` | By visibility | Online counts over time, and by hour (M10) |
| `GET /api/v1/players/{uuid}/history?range=` | Own, or by visibility | Headline stats over time (M10) |
| `GET /api/v1/hall/{season}/plan` | By visibility | The floor plan: cells as tiles in blocks from each wing's corner (M10) |
| `GET /api/v1/figures` | `history`; each player's figures by `records`, own always | Every finished season's summary (M12) |
| `GET /api/v1/players/{uuid}/recap/{season}` | Own, admin, or `recaps` unless private | A recap's cards, the player's figures and where they sit, without names (M12) |
| `GET /api/v1/players/{uuid}/export` | Own or admin, once an hour, audited | The player's data as a zip (M12; see Export) |
| `GET /yearbook/{season}/…` | `hall` | A yearbook written by `/web yearbook` (M12) |
| `GET /api/v1/picker`, `/api/v1/picker/verdict?x=&z=`, `/api/v1/picker/biomes` | `picker` (players) | The picker's land, strongholds, pins, round and your part; a spot's verdict; the coarse biome map. Never the seed (M13) |
| `POST /api/v1/picker/pins`, `/api/v1/picker/pins/{id}/remove`, `/api/v1/picker/ballot` | Player, with the session's CSRF token | A pin, taking one back, a ballot (M13) |
| `GET /api/v1/picker/status` | Anyone, from the map's address too | Whether a picker is open and who you are, so BlueMap's addon knows whether to offer itself (M13) |
| `POST /api/v1/auth/map/device`, `/api/v1/auth/map/poll`, `/api/v1/auth/map/logout` | The map's address only, rate-limited | BlueMap's addon logging in with a `/web link` code: a picker-only token once linked, and taking it back (M13) |
| `POST /api/v1/admin/picker` | `seasons.web.admin.picker` or `seasons.picker.moderate`, with the CSRF token | A moderator's action on pins and rounds; setting the spawn stays in game (M13) |
| `GET /api/v1/votes`, `POST /api/v1/votes/{id}` | `votes`; a ballot as a player with the CSRF token | Votes and their counts, a ballot (M13) |
| `GET /api/v1/calendar`, `/calendar.ics` | `calendar` | The events, and the iCalendar feed (M13) |
| `GET /api/v1/push`, `POST /api/v1/push/subscribe`, `/unsubscribe` | Player, with the CSRF token | Turning this device's notifications on or off (M13) |
| `GET /api/v1/admin/health` | Admin | Tick time, TPS, memory, and their history (M10) |
| `GET /api/v1/admin/audit?limit=&before=&kind=&player=` | Admin (`.audit`) | A page of the audit log, without details, and a cursor to the page before it (M10) |
| `GET /api/v1/admin/refused` | Admin (`.audit`) | Refused interactions in the Hall and zones, by kind (M10) |

**Security**

- Off by default and read-only in v1. Admin actions stay in-game. The exceptions (M13) are a player's own pins and ballots, and the picker moderators' actions on pins and rounds: logged-in players only, a CSRF token on every write, from the dashboard's own address, rate limited and audited. Nothing done on the web changes the world.
- Notifications (M13): the dashboard installs as an app, and a player turns notifications on per device. Web Push is signed (VAPID) and encrypted with the JDK only (ADR 0013); its keys live in `plugins/SeasonsWeb/secrets.yml`.
- Listens on localhost only. HTTPS comes from the tunnel or proxy. Binding beyond localhost without an https `public-url` stops the module from starting.
- Built on the JDK's own HTTP server with virtual threads, with no web framework.
- A strict content security policy: no third-party scripts, frames only from allow-listed sites (the BlueMap address and open.spotify.com), and the dashboard itself can't be framed.
- Player-written text and link labels are shown as plain text. Link URLs must be https.
- Never served: IP addresses, unpublished coordinates, secrets, or session tokens in response bodies. The one exception (M13): BlueMap's addon, on the map's own address, gets a picker-only token in the body of its login poll, which it sends as a `Bearer` header. That token reaches the picker, votes and its own logout and nothing else, from the map's address only; those paths answer that address alone with CORS headers, never with cookies, and every other origin is refused.
- Rate limits per IP and per account. Logins, failed codes and revocations go to the audit log.
- Behind a tunnel or proxy every request arrives from 127.0.0.1, so per-IP rate limits read the visitor's address from the header named in proxy.client-ip-header (CF-Connecting-IP for Cloudflare). That header is believed only from the addresses in proxy.trusted; from anywhere else it is ignored.
- Responses that depend on a login carry Cache-Control: private, no-store, so Cloudflare never caches one person's data for another. Public responses may be cached for a few seconds.
- The event stream sends a keep-alive comment every 30 s, so a proxy's idle timeout (100 s on Cloudflare) never cuts it.
- No bundled Minecraft textures: items appear as names and enchant text with our own icons, and skins load from Mojang's texture servers.

**Performance.** Seasons Web never touches game state. It reads the latest snapshot through an atomic reference. The server thread refreshes online players' snapshots every 30 s (configurable), and a worker reads offline players' stats from disk. Live events reach clients through a bounded queue that drops the oldest events for a client that falls behind.

**Hosting at TheRanch.** Players type one address and open two web pages, with no port numbers anywhere. Minecraft's own port is the only one open to the internet; web traffic comes in through a Cloudflare Tunnel.

| Address | Serves | How |
| --- | --- | --- |
| play.petepeterepeat.com | Minecraft (Java) | An A record to the server's IP, DNS only (grey cloud), because Cloudflare's proxy can't carry Minecraft traffic, plus an SRV record so the port never has to be typed |
| map.petepeterepeat.com | BlueMap, public | Cloudflare Tunnel to BlueMap's webserver at 127.0.0.1:8100 |
| seasons.petepeterepeat.com | Seasons Web dashboard | Cloudflare Tunnel to Seasons Web at 127.0.0.1:8124 |

- **DNS** (203.0.113.10 stands in for the real IP): `play  A  203.0.113.10`, DNS only, and `_minecraft._tcp.play  SRV  0 5 25565 play.petepeterepeat.com`. If the host gives a port other than 25565, only the SRV port changes.
- **Tunnel.** cloudflared runs on the server as a service with two public hostnames: `map` to `http://localhost:8100` and `seasons` to `http://localhost:8124`. Cloudflare creates their DNS records and HTTPS certificates. The old `:25572` map address is retired and its port closed.
- **BlueMap.** `ip: "127.0.0.1"` and `port: 8100` in `webserver.conf`, so the map is reachable only through the tunnel. BlueMap 5.24 and newer send keep-alives on their live stream, so Cloudflare doesn't close it. To let the dashboard frame the map, BlueMap's `additional-headers` sets `Content-Security-Policy: frame-ancestors https://seasons.petepeterepeat.com`.
- **On a game panel** where cloudflared can't run, make `map` and `seasons` proxied (orange cloud) A records instead, and add a Cloudflare Origin Rule for each hostname that overrides the destination port to the panel's allocated port. Visitors still see no port.

## Commands and permissions

Players get a handful of commands, plus five web commands with the Seasons Web add-on. Everything else is admin-only. Without a permissions plugin, admin and curation nodes default to ops (Bukkit has no op levels). Bypass nodes default to nobody, ops included, and must be granted explicitly.

**Using the commands**

- **Help.** `/season help [command]` and `/hof help [command]` explain every command the reader may run, with each argument's type and choices, such as `/hof cell row <gallery: gallery id> <count: 1 to 64> [--along (+x|-x|+z|-z)] [--wall <blocks: 0 to 4>]`. Running part of a command with nothing after it (`/hof cell`) lists what can follow, and a mistyped one shows its usage. Clicking a help line puts the command in the chat box.
- **Tab completion** fills every argument: player names (online first, then known players where offline ones are allowed), gallery and cell ids, templates, candidates, links, zones, markers, config paths and each argument's choices.
- **Positions.** Wherever a command takes a position it takes absolute coordinates, relative ones as vanilla commands do (`~ ~1 ~-3`, `^ ^ ^2`), `here` (the block the sender stands in), or nothing, for where the sender stands. Wherever it takes a box it takes two positions (`~ ~ ~ ~6 ~5 ~6`), `sel` or nothing for the wand selection. The console gives absolute coordinates.
- **Next steps.** After a setup step, the admin privately gets one to three clickable suggestions of what usually comes next (`admin.hints`).
- **Everything can be listed, shown, changed and removed.** Each thing Seasons keeps (seasons, spawns and candidates, zones, markers, the hub and Hall spawn, galleries, cells, links, players' records) has `list` and `info` beside the commands that make and change it, and a `remove` that is refused while something depends on it.

**Player commands** (granted to everyone by default)

| Command | Permission | Does |
| --- | --- | --- |
| `/hof [season\|player]` | `seasons.hof.visit` | Visit the Hall (entry conditions apply) |
| `/hof leave` | `seasons.hof.visit` | Return to the saved position, with return safety |
| `/hof swap <player>` | `seasons.hof.swap` | Swap cells during the decorating window; both players run it within 60 s |
| `/hof claim [cell]` | `seasons.hof.claim` | Claim a free cell, only when the gallery uses `claim` assignment |
| `/museum [id]` / `list` / `leave` | `seasons.hof.visit` | Visit a museum, list them, or go back (M11) |
| `/hof kit` | `seasons.hof.kit` | Place your figure, plaque, archive and entry in your own cell while you decorate (M11) |
| `/hof gate open\|shut` | `seasons.hof.gate` | Open or shut the gate of your own cell (access mode `gate`) |
| `/vault` | `seasons.vault` | View, or after Homecoming withdraw from, your ender vault |
| `/pet add` / `remove <name>` / `list` | `seasons.pet` | Register up to 5 tamed pets to travel to the next season's spawn |
| `/season info` | `seasons.info` | Phase, stage, the planned end, your cell, your archive status |
| `/season recap [season] [player]` | `seasons.recap` | Open your recap of a season as a book: the last you played by default, or another player's unless they keep theirs private (M12) |
| `/season history` / `records` | `seasons.recap` | Every finished season side by side, and the most anyone has done in one season (M12) |
| `/season pick` / `pick here [name]` / `pick vote <pins>` / `pick unpin <pin>` / `pick info <pin>` | `seasons.picker` | The season picker in game: the pins with their verdicts and votes, pin where you stand, vote (ranked: best first), take back a pin (M13) |
| `/season vote` / `vote <id> <option>` | `seasons.vote` | The open votes; vote in one (M13) |

**Web commands** (only with Seasons Web installed and enabled; `seasons.web`, granted to everyone)

| Command | Does |
| --- | --- |
| `/web link <code>` | Link the dashboard on another device to your account |
| `/web sessions` | List your logged-in devices |
| `/web logout [all]` | End one session, or all of them |
| `/web privacy` | Show or hide yourself on leaderboards |
| `/web recap [private\|public]` | Keep your season recaps, and your figures in yearbooks, to yourself, or share them again; with neither, how they stand (M12) |

Admin dashboard widgets need `seasons.web.admin`, which is never granted by default, or one of its children for one widget: `seasons.web.admin.audit`, `.health` or `.players` (M10), or `.checklist` (M11).

**Web admin commands** (M10; the console, or the node shown, which ops hold by default; both are children of `seasons.web.admin`)

| Command | Permission | Does |
| --- | --- | --- |
| `/web reload` | `seasons.web.admin.reload` | Apply web.yml and messages.yml without a restart, naming the settings that changed. A web.yml with a problem isn't applied: the dashboard keeps running as it was and the problems are listed |
| `/web check` | `seasons.web.admin.setup` | Check web.yml without applying it (unknown settings with the likely one meant, missing settings, `[fill me]` values), then how the dashboard is reached: the public-url fetched from outside and seen arriving here, the proxy's address and header, discovery records, the game addresses' A, AAAA or SRV records, and the map |
| `/web upgrade [--dry-run]` | `seasons.web.admin.reload` | Add the settings web.yml lacks, with their defaults and comments, keeping a backup and every line the admin wrote; settings only the admin knows are written as `[fill me]` |
| `/web yearbook <season>` | `seasons.web.admin.yearbook` | Write a finished season's yearbook (M12; see Export) |

**Season admin** (`seasons.admin.season`)

| Command | Does |
| --- | --- |
| `/season status` | Phase, planned end, counts of archived and pending players, pending pet travel, furthest block from 0,0, journal health, adapter capability gaps |
| `/season setup` / `next` / `step <step>` / `choose <choice> [answer]` / `skip` | The setup wizard (M11) |
| `/season setup check` / `finish` / `reopen` / `enforce on\|off` / `past <season> <players>` | Every check; finishing; reopening, for operators while nothing is archived; trying zones; who played a past season (M11) |
| `/season setup checkpoint [name]` / `rollback [name] [--dry-run]` | Take a checkpoint, or go back to one (M11) |
| `/season init <season>` | On a server that has never run Seasons, record the season in progress (TheRanch: 2), so the first /season end archives it. Refused once any season has been recorded |
| `/season schedule end <time>` | Set the planned end (ISO time with time zone); reminders count down to it |
| `/season end [--dry-run] [--now]` | Start the end countdown at the live event, or skip it; the dry run reports everything that would happen |
| `/season cancel` | Cancel a countdown before archiving starts |
| `/season decorate open\|close` | Open or close the decorating window early; opening assigns cells |
| `/season decorate status` / `deal [--late] [--dry-run]` / `undeal [--all] [--dry-run]` / `redeal [--dry-run]` | How the window and the cells stand; deal now (`--late`: the players waiting for final decorating too, 1.8.4); take back untouched dealt cells; take back and deal again (1.8.2) |
| `/season decorate final [--dry-run]` | Start final decorating now (1.8.4) |
| `/season egg give <season> [player]` | Give a new dragon egg named for a season to its recorded slayer, or another player (1.8.4) |
| `/season summary rebuild <season>` | Write a finished season's summary again from its archives (M12) |
| `/season export <season\|all>` / `export verify <bundle>` | Write a Seasons bundle (`seasons.admin.export`, ops by default), or check one's checksums (M12; see Export) |
| `/season pick open [--budget n]` / `close` / `status` / `pinning on\|off` / `rename` / `remove` / `merge` / `bypass <pin> <reason\|off>` / `start [single\|shortlist\|final] [--ranked] [--time t] [--through n] [--anyway]` / `extend` / `end` / `tie` / `winner` / `tally <pin> <count>` / `suggest [drop\|add]` / `prepare [--confirm]` / `budget` / `focus` / `present` | Run the season picker (`seasons.picker.moderate`, ops by default) (M13) |
| `/season pick accept [--confirm] [--bypass <reason>]` / `pick tp <pin>` / `pick pregen [radius]` | Make the winner the next spawn candidate, then the spawn; go to a pin; pre-generate around the spawn with Chunky (M13) |
| `/season vote start <kind> …` / `close <id>` / `cancel <id>` | Start, close or cancel a vote (`seasons.vote.run`, ops by default) (M13) |
| `/season version show` / `set <season> <versions> [--last] [--generated <version\|unknown>]` | The game versions each season ran; backdate them (M13) |
| `/season prune candidates [--dry-run]` / `area <x> <z> <radius> [--dry-run]` / `confirm` / `cancel` / `status` / `clean` | Plan, confirm or cancel pruning candidates' land nobody chose, carried out at the next start (M13) |
| `/season launch [--dry-run]` | Launch the next season |
| `/season spawn candidate add <name> [position]` / `move <name> [position]` / `remove <name>` / `list` | Mark spawn candidates at the op's position or a typed one; they appear on BlueMap |
| `/season spawn set [candidate \| at <position> [yaw]]` / `show [season]` / `clear [season]` | Set the next season's spawn to the op's position, a typed position or a candidate; show or clear it |
| `/season spawn record <season> [position] [yaw]` | Record a past season's spawn, for links to it (M8); refused for the season in progress, later ones and the Hall |
| `/season list` | Every season on record: its phase, spawn, galleries and archived players |
| `/season players [season] [online\|archived\|pending]` | Players' records: last name, seasons played, archive status, cell |
| `/season alt add <alt> <main>` / `remove <alt>` / `list` | Link a person's other accounts to their main one (1.6.2) |
| `/season returning set <player> <season>` / `clear <player>` / `list` | Which season a player away since before Seasons played last, so their login archives what they carry into it rather than the season `/season init` recorded (1.6.2) |
| `/season schedule show` / `clear` | Show or clear the planned end |
| `/season tp spawn [season]` / `candidate <name>` / `marker <set> <name>` | Go to a season's spawn, a candidate or a waypoint, with no entry checks |
| `/season unlock homecoming [--countdown <time> \| --now \| --cancel]` | Homecoming now, or after a countdown everyone sees; `--now` skips a wait such as TheRanch's after the dragon |
| `/season unlock <zone> [--countdown <time> \| --now \| --cancel]` / `lock <zone>` | Unlock one zone or group, at once or after a countdown, or relock it |
| `/season archive <player>` | Archive one player now |
| `/season unarchive <player> <season> [--force]` | Restore a snapshot (mistakes only) |
| `/season reprocess <player>` | Rerun pending steps from the journal |
| `/season firsts [season]` | List a season's firsts, this one's by default |
| `/season firsts add <season> <dragon\|nether\|end> <player> [time]` / `remove <season> <key>` | Record or forget a first of a season played before Seasons (1.7.0) |
| `/season reset [--keep-hall]` | Server operators only, never by permission: wipe Seasons from this world for testing, after two confirmations and typing DELETE; a backup is written first and Seasons then stops |

**Zones, config and markers** (`seasons.admin.config`)

| Command | Does |
| --- | --- |
| `/season zone add <id> <shape> [args]` | Create a zone; `box` with no arguments uses the wand selection |
| `/season zone draw <id>` / `corner [x z]` / `back` / `done` | Draw a polygon by walking its corners, or with the wand (M11) |
| `/season zone confirm [id]` / `discard [id]` | A new or redrawn shape is a draft, on BlueMap and locking nothing, until confirmed; `add … --now` skips it (M11) |
| `/season zone suggest <id> [--polygon] [--margin n] [--inhabited]` | Draft a zone around the explored land (M11) |
| `/season zone code <id>` / `paste <id> <code>` | A shape as a checksummed code, and a draft from one (M11) |
| `/season zone group <id> <group\|none>` | Put a zone in a group (M11) |
| `/season zone mode <id> <off\|announce\|block\|no-build>` | Change a zone's mode while locked |
| `/season zone after <id> <off\|no-build>` | Set what a zone becomes after Homecoming |
| `/season zone until <id\|homecoming> <condition>` | Set when a zone, or Homecoming, unlocks by itself (1.7.0) |
| `/season zone message <id> <text\|none>` | Set what a player kept out of a zone reads (1.7.0) |
| `/season zone remove <id>` / `list` / `info <id>` | Remove, list or show zones |
| `/season config check` / `upgrade [--dry-run]` / `preset <friendly\|strict\|minimal> [--dry-run]` | What config.yml and messages.yml lack; adding it, with a backup; a preset's settings (M11) |
| `/season config get <path>` / `set <path> <value>` | Read or change a setting, written back to the file |
| `/season reload` / `validate` | Reload files atomically, or only validate them |
| `/season marker add <set> <name> [position]` / `move` / `remove` / `list` | Shared BlueMap waypoint at the op's position or a typed one |
| `/season audit [player]` | Show recent audit entries |

**Hall admin** (`seasons.admin.hof`)

| Command | Does |
| --- | --- |
| `/hof gallery create <id> <season> [--legacy]` | Create a gallery; then bounds, entry, exit subcommands |
| `/hof gallery list` / `info <gallery>` / `remove <gallery>` | List, show or remove galleries; removing is refused while any cell is owned |
| `/hof gallery entry <gallery> [position \| box] [yaw]` / `exit <gallery> [position \| box \| none]` | Set the gallery's landing block or box, add an exit block or area, or remove them |
| `/hof gallery plaque <gallery> scale <n>` / `/hof cell plaque <cell> scale <n>` | Set the plaque text size, 0.25 to 4 |
| `/hof cell new <gallery> [id]` | Create a cell (with no id, the next free `c<n>`); then anchor \<type>, bounds |
| `/hof cell row <gallery> <count> [--along <dir>] [--wall <n>] [--across <dir> <width>] [--like <cell>]` / `confirm` / `cancel` | Repeat the selected cell along a hallway, on one or both sides, previewed as outlines first |
| `/hof cell list <gallery> [free\|owned]` / `info <cell>` | List a gallery's cells, its free ones or its owned ones, or show one |
| `/hof cell swap <cell> <cell>` / `move <cell> <dx> <dy> <dz>` / `rename <cell> <id>` / `redefine <cell>` / `remove <cell>` | Fix a cell: swap two cells' places, move one with its anchors, rename it, set its bounds again with the wand, or remove it |
| `/hof list` / `locate [player\|gallery\|cell\|link]` | The Hall at a glance, or where something is, with a click to go there |
| `/hof tp <hub\|gallery\|cell\|player\|link>` | Go there with no entry checks |
| `/hof show [on\|off]` | Show or hide the Hall's outlines without holding the wand |
| `/hof sel pos1 [position]` / `pos2 [position]` / `info` / `clear` | Set or read the wand selection by command |
| `/hof wand [mode block\|place]` | Give the wand, or set which block its corners take |
| `/hof undo` | Put back your last Hall edit, if nobody has changed that file since |
| `/hof cell gate <cell> open\|shut` / `/hof gallery gate <gallery> open\|shut` | Open or shut one cell's gate, or every gate of a gallery |
| `/hof hall hub [corners]` | Mark the hub; with no corners, the wand selection |
| `/hof hall spawn [position \| box] [yaw]` | Set the Hall spawn, a block or a small box inside the hub; with no position, where the admin stands |
| `/hof hall exit [position \| box \| none]` / `list` | Add an exit block or area in the hub, list them, or remove them all |
| `/hof hall info` | The hub, the Hall spawn, exits and links |
| `/hof hall check` | Report what doesn't fit together: gaps between wings and the hub, odd-sized cells, galleries without an entry, cells without a figure, links leading nowhere; and the cells and free cells of each gallery |
| `/hof link add <id> [hall\|season <n>] [position \| area <box>]` | Make a block a link (the one looked at, or a typed one), or an area that takes whoever passes through it |
| `/hof link info <id>` / `move <id> [position \| area <box>]` | Show a link, or move its block or area |
| `/hof link to <id> [x y z [yaw]]` / `remove <id>` / `list` | Set where a link leads to a spot (where the admin stands), remove one, or list them |
| `/hof link add <id> [from <source>] to <destination> [--trigger use\|step\|both\|area] [--two-way] [--name <text>]` | M8's grammar: a link from x y z, here, sel, looked or a point, to hall, return, a season, a point, a link, a gallery or a spot |
| `/hof link from` / `trigger add\|kind\|remove\|list` / `landing` / `pair` / `unpair` / `rename` / `name` / `access` / `when` | A link's triggers, landing, pair, id, name and who may take it, when |
| `/hof link item <id> [count] [player]` / `sign <id> line <n> <text>\|glow on\|off` / `text add\|edit\|scale\|line` | Link signs, styled sign lines, floating text links |
| `/hof link go <id>` / `send <targets> <link\|destination> [--checks none\|entry\|full]` / `edit` / `upgrade report\|done\|import\|forget-old` | Take a link; send players a selector picks (command blocks); the editor; the upgrade from 1.2 |
| `/hof point add\|move\|rename\|remove\|list\|info\|tp` | Named spots and boxes, for links to start or end at |
| `/hof sel edit\|face\|expand\|contract\|shift\|step\|apply\|cancel` | Edit a box's faces, as the wand does |
| `/hof cell anchors <cell>` / `anchor move <cell> <type> [#n] <position>` / `unanchor <cell> <type> [#n]` | A cell's anchors numbered; move or remove one of several |
| `/hof cell assign <cell> <player>` / `unassign` | Manual assignment, overriding the random draw |
| `/hof wand` | Give the anchor and zone wand |
| `/hof stamp <template> <gallery> <count> [--step x y z] [--rotate 0\|90\|180\|270]` | Paste cell templates and register their anchors |
| `/hof import <gallery> [cell] [--dry-run\|--backed-up]` | Convert hand-built cells into archive records, once the admin says the world is backed up (M11); /hof import undo \<gallery> \[cell\] puts every item back |
| `/hof why <cell\|player>` / `player <name>` | Why a cell looks as it does, step by step, and what to run; a player's cells, archives and figures across seasons (M11) |
| `/hof cell render <cell>` / `placeholder <cell> <player\|none>` / `card <cell> [edit\|clear]` | Draw one cell now; a placeholder by hand; an imported or placeholder cell's card (M11) |
| `/hof cell layout <cell\|gallery> [--dry-run]` / `confirm` / `cancel` | Bring a cell, or every free cell of a gallery, up to the default layout, shown as outlines first (1.8.2) |
| `/hof cell clear <cell> [--keep-anchors] [--owned] [--dry-run]` / `clear undo [cell] [--force]` | Clear a cell's inside to air, refused if anything there holds items; put a cell back as it was before its last layout or clear (1.8.2) |
| `/hof gallery render <gallery>` | Draw every owned cell of a gallery now (1.8.2) |
| `/hof cell contents swap <a> <b>` / `move <cell> <to>` / `undo [cell] [--force]` | Swap two cells' contents and owners, move one cell's into an empty one, or put the last move back (M14) |
| `/hof gallery shift <gallery> <from> <to>` / `order <gallery> by rank\|name\|first-join` / `showcase <gallery> <measure>\|off` | Move a run of cells along by one; reorder a gallery's owned cells; make a gallery a showcase of a measure's leaders (M14) |
| `/hof display add <id> <kind> [measure] [--top N] [--season this\|all\|<n>] [--goal N]` / `move` / `turn` / `remove` / `list` / `info` | Podiums, leaderboards, counters, races, firsts boards and season clocks in the Hall (M14) |
| `/hof area add <id>` / `remove <id>` / `list` | Display areas: boxes outside the hub and galleries that count as Hall, for displays (M14) |
| `/hof reconcile [gallery]` | Check and repair displays now |
| `/hof restore <player> <season>` | Re-render one player's displays |
| `/museum add <anchor> [label] [--season <n>] [--credit <name>]` / `remove <anchor>` / `story <anchor> [text]` | Manage museum trophies, egg plinths and their stories |
| `/hof museum create <id>` / `plinth add <museum> [position]` / `plinth egg <museum> <season> [position]` / `board <museum> <season> [position\|none]` / `tour <museum> [plinths\|off]` | Set up a museum (M11) |
| `/hof gallery kind <gallery> season\|museum\|legacy [season]` | Convert a gallery; refused while it has owned cells (M11) |

**Live Hall privacy** (everyone): `/hof privacy [figure|inventory|online] [on|off]` shows or turns down what your live cell shows (M14). `seasons.hof.live.hide` (never granted by default) shows its holder as "Away" in live cells and on displays.

**Curation** (`seasons.curate.*`: never granted to players; ops by default)

| Command | Does |
| --- | --- |
| `/hof curate <player> <season>` | Open the curator view for one archive |
| `/hof curate undo <id>` | Restore a destroyed item from the recycle bin |

**Bypass nodes** (never granted by default, ops included): `seasons.zone.bypass`, `seasons.hof.bypass`. Players in creative mode build in the Hall as bypass holders do (`hof.creativeBuilds`).

**Links** (M8): `seasons.admin.links` (ops; a child of `seasons.admin.hof`) makes and changes links anywhere; `seasons.link.place` places link signs; `seasons.link.text.style` styles link text; `seasons.link.op` takes links open to ops; `seasons.link.use.<id>` or `seasons.link.use.*` takes a link open by permission.

**Admin conveniences** (ops by default, grantable to a group): `seasons.hof.anywhere` skips the `/hof` entry checks but the rate limit; `seasons.hof.roam` lets the holder leave the Hall during the Intermission. They move only the holder, so unlike the bypass nodes they protect nothing.

## Season picker (M13)

A social, low-pressure way to choose the next season's spawn. Players pin spots on a shared map and vote, from the dashboard on any device or in game with `/season pick`; a moderator runs the rounds, often streaming the presenter view on Discord. **Warnings explain; they never stop a pin or a vote.** The winner becomes the spawn only when an admin accepts it in game (`/season pick accept`, then `--confirm`), which also records the nearest stronghold and drafts the ending season's old-world zone from the land players spent time in.

- **The map** is drawn on the server, never from the seed: past seasons' land (each spawn and `picker.seasonRadius` around it) and the zones in red; good land in green, inside `picker.ring`, `picker.oldSeasonMargin` from anything red and within `picker.strongholdReach` of a stronghold; strongholds from the generator's placement (`World#locateNearestStructure`), rounded to 16 blocks; and a coarse biome map (`picker.resolution` blocks a cell) from `RegionAccessor#getComputedBiome`, which generates nothing. With BlueMap the picker is also inside BlueMap itself, through a web addon Seasons adds to BlueMap's own app: the land, biomes, ring, strongholds and pins are drawn in BlueMap's scene, so they scale with the map in flat and 3D views; clicking the map gives that spot's verdict and pins it, clicking a pin shows its card, and players vote from the card or the addon's panel. Framed in the dashboard, the addon uses the dashboard's login through it; opened on its own, a player logs in with a `/web link` code and the addon holds a picker-only token. BlueMap is the recommended, richer experience and never a requirement: the dashboard's own map is the fallback with any other map plugin or none, and `/season pick` works in game without Seasons Web.
- **A verdict** for any spot: its biome, the nearest stronghold, the nearest past spawn, the distance from 0, 0, and "Good start" or the warnings ("Too close to Season 2's land", "Nearest stronghold 7,200 blocks away: over 5,000").
- **Fair:** one ballot per player per round, changeable until it ends; alts vote through their main account; `picker.pinsPerPlayer` pins each; rate limits on every action. Rounds are a single vote, or a shortlist then a final; one vote each, or ranked choice. A tie goes to a runoff or a moderator. A moderator can enter a Discord-chat tally as votes "by moderator", marked and audited, and bypass a pin's warnings with a reason, audited.
- **Previews:** a small square (`picker.preview`) around each suggestion and shortlisted pin is generated so BlueMap can show it in 3D, a few chunks a tick, paused while the server is busy, never past `picker.previewBudget`, resumed after a restart. Each chunk generated is recorded with its game version. Seasons suggests `picker.suggestions` good starts before the night. Preparing asks the moderator to confirm the server runs the version the new season will.
- **Versions:** each season's file records the game versions it ran (`game.versions`, appended at launch and at every start on a new version, never overwritten), whether earlier ones are unknown (`game.lastKnown`), and what its spawn land was generated on (`game.generatedOn`); `/season version set` backdates them. If the server's version differs at launch from the winning preview's, the launch dry run, `/season status` and the moderator panel warn; launch goes ahead. **Seasons never upgrades the game.**
- **Pruning what wasn't chosen:** `/season prune candidates` plans removing the land of losing previews and of past candidates on record (`picker.candidateRadius`), and `/season prune area` an area an admin names. Kept whatever the list says: chunks in a zone, the Hall, a season's spawn area or the winner's; chunks players spent more than `picker.pruneInhabited` in; chunks with anything a player made; and `picker.pruneMargin` chunks around anything kept. The plan is shown first, on BlueMap too; an admin confirms; at the next start, before any world loads, each affected region, entities and POI file is copied to `backups/prune-<time>/`, chunks still as planned are cleared and changed ones skipped, journalled (`PRUNE_STARTED`, `PRUNE_DONE` in `data/prune.journal`) so a crash rolls back from the backup and runs again. BlueMap is asked to update the regions. `picker.prune: false` turns it off.
- **The seed is a secret.** It is read from the world (`World#getSeed`) or set as `seed` in `secrets.yml`, which wins and which detection never overwrites. It is never in a web response, a log line, the audit log, a Discord post or an API view, and `/season config get` refuses it; text leaving the server is checked for it in decimal, hex and base64. What a map of biomes and strongholds still tells about a seed is kept small: coarse cells, only the map's area, strongholds rounded, players only and only while a picker is open; `picker.biomes: false` and `picker.strongholds: nearest-only` show less.

## Votes (M13)

`/season vote start <end|homecoming|spawn|custom>`: `end` on dates, `homecoming` now or after a wait, `spawn` opens the picker, `custom` any question with options. Each has a quorum, a deadline and anonymous or open ballots (`votes.*`, or `--quorum`, `--for`, `--open`, `--anonymous`). Players vote in game (`/season vote <id> <option>`) or on the dashboard. **A passed vote offers its command to an admin, one click to run; it never runs it**, so the season's end stays manual. Results go to chat, the dashboard and Discord.

**Scheduled announcements** (`announcements` in config.yml): the season-end reminders generalised to any message, at a time, again every `repeat`, with reminders `before` each.

## Export (M12)

**A player's own data.** Logged in on the dashboard, **Download my data** gives the player a zip of every season they played: `seasons.json` (their record, each season's figures and recap, and what they were archived with, items described as the archive view describes them), `seasons.txt` (the same in words) and a README. It is for reading: no raw item data, so it can't restore anything. Once an hour per player, audited; an admin may download anyone's.

**A Seasons bundle,** the backup of record. `/season export <season|all>` writes `plugins/Seasons/exports/seasons-s<n>-<time>.zip`: a `manifest.json` (format `seasons-bundle`, version 1, the plugin's version, when, the season, and every file's path, size and SHA-256), and under `files/` Seasons' own files at their paths in `<world>/seasons/`: for one season the players' records, vaults, season state, roster, the Hall's, museum's and links' files, that season's archives, summary, season file and galleries; for `all`, everything but `backups/`. It holds no world data. It is written on the writer thread, so no archive is written meanwhile, reads files and changes nothing, and is audited. `/season export verify <bundle>` checks every checksum and that nothing is missing or extra. Importing a bundle, and signing it, wait for M18; until then a bundle is restored by hand.

**A yearbook.** `/web yearbook <season>` writes a static site of a finished season to `plugins/SeasonsWeb/yearbooks/s<n>/`, and the same zipped: the season at a glance, its awards, its story in firsts by day, the top of the season for six figures, its Hall cells and owners, everyone who played, and a page per player with their honours, figures and archived gear as text. It loads nothing from another site and runs no script: the design's tokens, fonts and art are copied in. A player who keeps their recaps private (`/web recap private`) or hides from leaderboards (`/web privacy`) is named, in their cell and among the players, without figures or gear. The dashboard serves the newest one written at `/yearbook/<n>/` under the Hall's visibility. It carries only the server's own name.

## Configuration and data files

Human-owned settings, command-editable definitions and plugin-owned state live in separate files. Hand edits and in-game edits never fight, and runtime state never ends up in a file people edit. World-specific files live in the world folder, so a world backup carries them.

**Layout**

```
plugins/Seasons/
  config.yml              # human-owned settings, fully commented
  messages.yml            # every player-facing string
  lang/<locale>.yml       # M15: translations of messages.yml, by the game's locale (de_de, fr_fr...)
  secrets.yml             # webhook URLs (or env SEASONS_DISCORD_WEBHOOK, SEASONS_ADMIN_WEBHOOK); the seed, if set (M13)
  exports/                # Seasons bundles written by /season export (M12)
<world>/seasons/
  seasons/3.yml           # spawn, zones, unlocks, schedule (command-editable)
  galleries/season-3.yml  # gallery, cells, anchors (command-editable)
  hall.yml                # the hub, the Hall spawn, the Hall's exits (command-editable)
  links.yml               # links and named points (command-editable, M8)
  museum.yml
  templates/*.nbt         # cell templates
  data/players/<uuid>.json
  data/archives/s3/<uuid>.dat   # serializeAsBytes, with DataVersion
  data/vaults/<uuid>.dat
  data/journal.log
  data/summaries/s3.json        # a finished season's summary, kept for good (M12)
  data/picker.json              # the season picker: pins, rounds, ballots, the winner (M13)
  data/picker-map.json          # its survey: coarse biomes and strongholds, per game version (M13)
  data/previews.json            # every chunk generated for a preview, with its version (M13)
  data/votes.json               # votes and ballots (M13)
  data/prune.json, prune.journal  # a confirmed prune and its journal (M13)
  audit/2026-11.jsonl
  backups/                # last 5 copies of every edited file
```

**Format and library.** YAML through [Configurate](https://github.com/SpongePowered/Configurate), mapped onto Java records, with comments generated from annotations. Every file carries `schema-version`. Configurate's versioned transformations migrate old files on load, and the original is kept in `backups/`. Unknown keys log a warning, not an error.

**Example: `plugins/Seasons/config.yml`** (TheRanch's values)

```yaml
schema-version: 1
schedule:
  autoEnd: false                 # the season ends when an admin runs /season end
  reminders: [7d, 1d, 1h, 10m]
  endCountdown: 10m
launch:
  requireManual: true
  setWorldSpawn: false           # the world spawn stays at the Hall spawn; true moves it to each season's spawn
archive:
  arrival: cell                  # cell or hub: where archiving sends everyone at season end
resets:
  xp: reset
  enderChest: vault
  respawnPoint: clear
  effects: clear
  advancements: archive-and-reset
  recipes: keep
  credits: reset                 # reset or keep: the end credits play again each season (1.7.0)
cells:
  assignment: random             # random, claim, ordered, ranked, manual (TheRanch: ranked)
  rankBy: play-time              # with ranked: play-time, deaths, travelled, mob-kills or a statistic id
  minPlaytime: 0
  access: open                   # open, bounds, gate
  containers: [chest, barrel, shulker_box, decorated_pot]
  gates: open                    # open (shut only on purpose) or auto (shut while the cell is locked)
  moveOut: false                 # never move anyone out of a cell
  showVault: never               # never, owner, everyone: the sealed ender chest in a cell's archive view
  inProgressFigure: live         # live, skin or none: an owned cell's figure while its season is played (1.8.2; live since M14)
  dealAt: window                 # window or first-join: when cells are dealt (M14)
  moveEntities: true             # decoration entities move with a cell's contents; false refuses a cell holding one (M14)
  orderAt: "05:00"               # when galleries with order: rank are put in order, once a day (M14)
  orderWhileOpen: false    # true orders them while the window is open too, skipping cells their owners are in (M14)
  defaultLayout: auto            # auto, a template name or none: what a cell is brought up to before it is dealt (1.8.2)
decorating:
  opens: before-end              # before-end, homecoming or manual (TheRanch: homecoming)
  opensBefore: 7d
  lateCells: login               # login, or final: a player who first plays after the window opened waits for final decorating (1.8.4; TheRanch: final)
  finalStarts: none              # none, or before-end: final decorating, finalBefore before the planned end (1.8.4; TheRanch: before-end)
  finalBefore: 7d
  lockAtEnd: true
  afterArchive: 15m              # time to arrange your cell once archived; then it locks
pets:
  enabled: true
  maxPerPlayer: 5
firsts:
  rareItems: [heavy_core, totem_of_undying, trident, nether_star]
hof:
  entry: { anywhere: after-homecoming, requireBed: true, bedDistance: 3, anyBed: true, noHostiles: true, noDamageFor: 10s }
  returnSafety: { hostileRadius: 8, fallbacks: [bed, nearby, spawn] }
  arrivalImmunity: 5s
  sealed: intermission           # intermission, always or never: what leaving the Hall does
  leaveWithoutSpot: season-spawn # season-spawn or refuse
  links: { returnToLink: true }
  creativeBuilds: true
  live: { figure: everyone, inventory: players, online: everyone, every: 5s, radius: 48, saveEvery: 5m }  # M14
  displays: { every: 30s }       # how often Hall displays may redraw (M14)
  exchange: never               # or after-homecoming, always (M11)
  interactions:                 # the places each harmless kind is allowed in (M11)
    doors: [hub, hallways, own-cell, others-cells, locked-cells, museum]
    sit: [hub, hallways, own-cell, others-cells, locked-cells, museum]
wand:
  item: minecraft:blaze_rod
  outlines: { range: 48, max: 64 }  # boxes drawn for an admin holding the wand
admin:
  hints: true                    # suggest the next setup command after each step
dragon:
  newEggEachSeason: true
  eggTo: slayer                  # slayer or portal
zones:
  announceToDiscord: false
  frontierBorder: false
  countdownBar: 15m              # the bar before an unlock that comes by itself; 0s for none (1.7.0)
deaths:
  display: list
```

**Example: `seasons/3.yml`**

```yaml
schema-version: 1
season: 3
spawn: { dimension: minecraft:overworld, pos: [18450, 72, -9120], yaw: 180 }
game:                            # the versions it ran (M13); /season version set backdates them
  versions: ["26.3"]
  lastKnown: false
  generatedOn: "26.3"
spawnCandidates:
  north-mesa:  { pos: [3200, 80, -20100] }
  east-jungle: { pos: [19400, 70, 4100] }
schedule:
  plannedEnd: null               # set with /season schedule end
homecoming:
  unlock: { dragonKilled: 15m }  # TheRanch: 15 minutes after the dragon; /season unlock homecoming --now skips the wait
zones:
  old-world:  { dimension: minecraft:overworld, shape: { cylinder: { center: [0, 0], radius: 12000 } }, mode: block, lockedUntil: homecoming, afterUnlock: off }
  old-nether: { dimension: minecraft:the_nether, shape: { cylinder: { center: [0, 0], radius: 1500, maxY: 127 } }, mode: block, lockedUntil: homecoming, afterUnlock: off }   # the roof stays open
```

All coordinates are placeholders. Item groups name Seasons' own groups or item ids; the adapter resolves them.

**Editing**

- In-game commands edit through the same model as the files. Writes are atomic (temp file, then rename) and keep the last 5 copies.
- Hand edits take effect with `/season reload`.
- Reload parses every file, validates, then swaps the whole config in one step. On any error the previous config stays live, and the error (file, line, message) goes to the console and online admins.
- Rewriting YAML can drop hand-written comments, so command-edited files hold data only. Documentation lives in generated comments and `config.yml`.

**Validation rules**

- Galleries do not overlap each other or the hub; cells sit inside their gallery; anchors sit inside their cell's bounds, but a gate's corners may sit just outside them, and a gate plane stays out of every other cell.
- The Hall spawn sits inside the hub. A link's id is lower-case letters, digits, - and _.
- The season spawn and every spawn candidate sit outside the Hall. As with zones, a hand edit that puts one inside is a warning on reload and validate, the dry run reports it, and `/season launch` is refused until it moves; the commands refuse to put one there.
- Every dimension id exists. A season cell is brought up to `cells.defaultLayout` when it is dealt (1.8.2); with `none`, a cell without a figure anchor isn't dealt, and `/season status`, `/hof hall check` and `/season end --dry-run` say so.
- Entries, the Hall spawn, exits and link areas are at most 32 blocks a side; an entry sits inside its cell or gallery, the Hall spawn inside the hub.
- `hof.entry.bedDistance` is 0 to 16, and a plaque's scale 0.25 to 4.
- Zone shapes are well-formed, and the season spawn and every spawn candidate sit outside every zone.
- The season spawn is within 24,000 blocks of 0,0, so strongholds are in reach. Beyond that is a warning: Java's last stronghold ring ends at 24,320 blocks.
- Item groups name known items; `pets.maxPerPlayer` is between 0 and 10.
- Dates include a time zone; webhook URLs use https.
- On `/season end --dry-run`: the gallery has enough cells for everyone who played the season, and the museum has an egg plinth for the season.

**Plugin-owned data**

- Player records are JSON with a `format-version`.
- Archives and vaults store each item with Paper's `ItemStack#serializeAsBytes`, which records the game's `DataVersion`. On load Paper upgrades older items, so they survive game updates.
- The journal is append-only and fsynced before each world change. It is compacted after each completed rollover.

## Data model

All plugin-owned data carries a `format-version` and migrates forward on load. Items are stored as vanilla item data with their `DataVersion` (see Multi-platform design). Times are UTC ISO-8601. Positions are `{dimension, x, y, z, yaw, pitch}`.

| Record | File | Fields |
| --- | --- | --- |
| Season state | `data/season.json` | Season number, phase, stage, planned end, countdown state, launch time, Homecoming time, decorating window state, spawn, firsts recorded (key, player, time) |
| Player | `data/players/<uuid>.json` | UUID, last name, seasons played (play time, first and last seen), archived-through season, cell per season, saved return position, last valid position, stat baselines, registered pets (entity UUID, type, name, last known position), furthest block (from spawn and from 0,0, with its position), firsts earned, privacy flags, pending notices |
| Archive | `data/archives/s<n>/<uuid>.dat` | Format version, player, season, created time, content hash, equipment and inventory slots as vanilla item data, advancement snapshot (advancement id to awarded criteria with times), XP, statistics difference, furthest block, final position, skin profile (texture value and signature), awards, firsts |
| Vault | `data/vaults/<uuid>.dat` | Pages by season, each slot's item, the Returned page, withdrawal history |
| Gallery | `galleries/<id>.yml` | As in Hall of Fame, plus each cell's owner per season and whether its gate is shut |
| Hall | `hall.yml` | The hub's bounds, the Hall spawn, the Hall's exits, and each link's block and destination |
| Zone | `seasons/<n>.yml` | As in the zone model |
| Museum | `museum.yml` and `data/museum/<anchor>.dat` | Anchor, label, season, credit, stored item |
| Journal entry | `data/journal.log` | Sequence, time, kind (`ARCHIVE_STARTED`, `VAULT_SEALED`, `ARCHIVE_DONE`, `VAULT_WITHDRAW`, `CURATE_STARTED`, `CURATE_DONE`, `EGG_DELIVERED`, `PET_TRAVELLED`), player, season, payload hash |
| Audit entry | `audit/YYYY-MM.jsonl` | Time, actor, action, target, result, details |

**Writes.** Every write is temp file, fsync, rename, keeping the last 5 copies of human-editable files. One player's record writes go through the single writer thread in order, so they never interleave. A record is loaded once per session and cached; saves are coalesced so a busy player costs at most one write per 30 seconds, plus an immediate write at every journal step.

## Security and integrity

The main defence is that no archived item exists in the world. Everything else is layered on top, so one missed check is detected and repaired rather than lost.

**Threats and controls**

| Threat | How it would happen | Controls |
| --- | --- | --- |
| Stealing archived gear (anyone's, including your own) | Break, open, hopper, explode or interact with Hall blocks and entities | No real archived items in the world: displays plus a virtual archive view. Deny-by-default Hall rules. Reconciliation. Tripwire. |
| Duping through the archive view | Shift-click, number-key swap, off-hand swap, Q-drop, drag, double-click collect, clone | Every click type refused server-side, full resync after each, view built from a throwaway copy, one end-to-end test per click type |
| Losing or duping items in a crash mid-rollover | Server stops between steps | Journal, atomic writes with fsync, idempotency key (player, season), recovery on startup |
| Duping through vault withdrawal | Racing clicks, full inventory, disconnect mid-click | One server transaction per click: remove, persist, give, roll back on failure; clicks queued per player |
| Skipping the fresh start | Walking, elytra, pearls, chorus fruit, portals or boats into old bases and farms | Zone checks on movement, teleports, portal destinations and landings |
| Smuggling items into the new season | Pack animals with chests, mob buckets, cell containers | Chested animals can't travel; buckets are archived; cell containers lock view-only |
| Taking from the old world before Homecoming | Entering old land; reaching, hoppering or blowing up into it from the edge; withdrawing from the vault early | Block-mode zones refuse entry and every change across the edge; the vault is read-only until Homecoming |
| Building in old bases after Homecoming | Placing blocks, buckets, TNT | No-build mode |
| Using the Hall as a stash, or to reach locked land | Drop items inside; fill a cell chest; walk out or take a link into a locked zone | No drops or pickup; cell containers view-only after the lock; no hoppers placed but by builders, and none pulls from a Hall container; zones refuse entry from the Hall as from anywhere, and links refuse locked destinations. Travel through the Hall (from a bed or a link to a spawn) is intended; `hof.sealed: always` returns everyone to their saved position instead |
| Griefing someone's `/hof` return | Lava, fire or mobs at their saved spot while they're away | Return safety checks, then bed, nearby spot or spawn; 5 s immunity |
| Text injection | Formatting or click events in names, pet names, sign or book text | Player text is always a plain literal text component. No player text is ever parsed as formatting or put into a command. |
| Leaked secrets | Pasting config into Discord for support | Webhooks in secrets.yml or the environment; redacted in logs; never echoed by `/season config get` |
| Learning the seed (M13) | Reading it from the picker's map, an API view, a log or a post | Computed overlays only, drawn on the server; no seed-based tool in the browser (Chunkbase isn't used); the seed checked out of everything leaving the server; coarse cells, rounded strongholds, players only while a picker is open |
| Permission escalation | Default grants | Admin and curation nodes ops-only; bypass nodes denied to everyone by default |
| Accidents by ops | `/kill @e`, creative-mode edits in the Hall | Reconciliation repairs displays; audit log records it; `/hof restore` |
| Server lag | Many players or zones | Zone checks every 10 ticks, a tenth of players per tick; reconciliation batched per chunk; archive view paged |

**Tripwire.** Every item shown in an archive view or vault page carries custom data `seasons:archived`. The plugin checks for that tag on item pickup, on menu close and in a sweep of online players every 30 s. A tagged item found in a real inventory or on the ground is deleted, audited, and reported to the admin webhook.

**Reconciliation.** On chunk load and every 5 minutes, each cell's displays are compared with its records. Missing entities are respawned, unexpected tagged entities removed, mismatched equipment fixed, and each repair audited.

**Audit log** (`audit/YYYY-MM.jsonl`, one JSON object per line)

- Fields: time, actor, action, target, result, details.
- Logged: archive and unarchive, vault withdrawals, blocked Hall interactions, zone violations, tripwire hits, reconciliation repairs, recovery runs, config changes (path, old value, new value, who), museum changes, curation actions, pet registrations and travel, egg delivery, zone mode changes, Homecoming.
- Secrets are never written.

**Disclosure.** The repository includes `SECURITY.md` asking people to report dupes privately, not in public issues.

## Architecture and engineering standards

A game update should only ever touch one module. The domain logic is plain Java with no Minecraft imports, and a thin Seasons Adapter (Paper in v1) is the only code that calls the game.

&#91;embedded content: module architecture · core, adapter, integrations\]

The core defines ports (interfaces) for everything it needs from the game. The adapter implements them, and optional integrations plug into the same ports.

**Modules**

| Module | Contains | Depends on |
| --- | --- | --- |
| `seasons-api` | Seasons API: public events (`PhaseChanged`, `PlayerArchived`, `ZoneEntered`, `HomecomingStarted`, `SeasonFirst`, `DragonSlain`; since 1.8 `ZoneUnlocked`, `CountdownStarted`, `DecoratingOpened`, `EggHeld`) and read-only queries for other plugins | Nothing |
| `seasons-core` | State machine, archive and vault policy, advancement snapshots, zone geometry and decisions, pet rules, firsts and awards, unlock evaluation, config records and validation, journal, audit model, the port interfaces | `seasons-api` |
| `seasons-adapter-paper` | The Paper Seasons Adapter: port implementations, Brigadier commands through Paper's Commands API, event listeners, item storage with serializeAsBytes | Core, Paper API |
| `seasons-integrations` | BlueMap, Discord webhooks, each enabled only when present | Core |
| `seasons-web` | The separate Seasons Web plugin: HTTP server on virtual threads, device-code login, sessions, the read-only API, the dashboard page, and its `/web` commands | `seasons-api`, Paper API |
| `seasons-testkit` | The platform-neutral scenario suite (Mineflayer bots plus admin commands) and the small test plugin that drives it | Nothing at runtime |

**Repository layout**

```
seasons/
  api/  core/  integrations/  web/  testkit/
  adapters/
    paper/              # v1; fabric/ and neoforge/ later
  templates/            # default cell templates (alcove, plinth)
  docs/                 # config reference, adr/, paper-api.md, runbook
  .github/workflows/    # build.yml, release.yml
  SECURITY.md  CONTRIBUTING.md  CHANGELOG.md  LICENSE   # PolyForm Noncommercial 1.0.0
```

`core/`, `adapters/paper/` and `integrations/` build the Seasons plugin jar for Paper, and `web/` builds the Seasons Web plugin jar.

**Version resilience**

- Use only the public Paper API: no server internals, no reflection, no paperweight-userdev. Every API the adapter calls is listed in `docs/paper-api.md`. The three spots that needed mixins on Fabric use plain API here: `DragonBattle#setPreviouslyKilled`, portal events, and teleport events with the ender pearl cause.
- Use typed API (registry keys, entity setters, Adventure components), never raw NBT or command strings, so game changes surface as compile errors.
- Persist items with `ItemStack#serializeAsBytes`, which records the `DataVersion`. Paper upgrades older items when they load.
- v1 supports 26.3 only. From the next drop on, support the latest drop and the one before it from one branch. Compile against the oldest supported Paper API. CI also compiles against the newest with deprecation warnings as errors, so API removals show up before they land.
- Avoid experimental Paper API, or keep it behind a port with a fallback. Paper 26.3 took the experimental label off most of the data component API, which Seasons uses to describe archived items as text for Seasons Web.

**Runtime rules**

- All world changes happen on the server thread. File I/O runs on one background writer, and the journal is fsynced before the world change it covers.
- Constructor injection throughout. No static singletons apart from entrypoint wiring.
- Zone checks run every 10 ticks and reconciliation is batched per chunk. Nothing scans every loaded entity each tick.

**Threading by feature.** The server thread is the only thread that changes the world, players or entities. Other threads do the slow work on read-only snapshots and hand results back through the server's task queue. Nothing on the server thread ever waits on a lock.

| Feature | Where it runs |
| --- | --- |
| Zone checks | Server thread, spread so each tick checks a tenth of online players |
| Archiving | Server thread copies the inventory; a worker writes and fsyncs the snapshot; the server thread clears the inventory once it is safely written |
| Rendering displays | Server thread, a few cells per tick, so rollover causes no lag spike |
| Reconciliation | Server thread on chunk load, with a budget of about 1 ms per tick |
| Journal and audit log | One writer thread, so entries stay in order |
| Seasons Web, Discord, BlueMap | Their own threads, reading only the latest snapshot, with bounded queues and backoff on retries |
| Stats for offline players | A worker reads them from disk |

Target: well under 1 ms per tick on average, measured with the spark profiler. A test helper fails any end-to-end test that touches game state off the server thread.

**Code standards**

- Java 25: records for data, sealed interfaces for phases and results.
- JSpecify annotations with NullAway, ErrorProne, and Spotless formatting, all enforced in CI.
- SLF4J logging with structured context. Secrets are never logged.
- Javadoc on the public API. Every behaviour change gets a changelog entry.

**Testing**

| Layer | Covers |
| --- | --- |
| Unit tests (core with JUnit; listeners and commands with MockBukkit) | State transitions, unlock rules, zone geometry, config validation and migrations, journal recovery decisions |
| End-to-end (real Paper servers, Mineflayer bots as players) | Archiving end to end; crash recovery at each journal step; each archive-view click type; vault withdrawal with a full inventory; zone enforcement by walking, elytra, pearl, portal and boat; `/hof` entry and return; reconciliation; import |
| Rehearsal | A full rollover on a copy of the real world with Mineflayer bots, before each live season |

**CI and releases**

- GitHub Actions: build, unit tests and end-to-end tests on each supported game version.
- Tagged releases publish to Hangar, Modrinth and GitHub Releases.
- Semantic versioning for both plugins. Config and data formats carry their own version numbers and migrations.

**Documentation.** A README, a config reference generated from the code, decision records in `docs/adr/` (for example why zones instead of the vanilla world border, and why no inventory-GUI library in v1), the runbook, CONTRIBUTING and SECURITY. Seasons, Seasons Web and seasons-api are source-available under the PolyForm Noncommercial License 1.0.0 (see Licence in the Overview).

## Paper implementation

How the design maps onto Paper. Everything here is public Paper API. `docs/paper-api.md` lists every API the adapter calls, so each drop's API changelog can be checked against it in a few minutes.

### Plugin setup

- Each jar ships a `paper-plugin.yml` with `api-version: '26.3'` and no `plugin.yml`.
- Seasons declares BlueMap as an optional server dependency (`required: false`, `load: BEFORE`), so BlueMap's API is on the classpath when it is installed. Since M15 it declares PlaceholderAPI, LuckPerms (for its contexts; permission checks still only call `hasPermission`), squaremap and Pl3xMap the same way.
- Seasons registers its API with Bukkit's `ServicesManager`. Seasons Web and any other plugin fetch it from there.
- Seasons Web declares Seasons as a required server dependency (`required: true`, `load: BEFORE`, `join-classpath: true`), so Paper always enables Seasons first.
- Permission nodes and their defaults are declared in `paper-plugin.yml`: player nodes `true`, admin and curation nodes `op`, bypass nodes `false`. Bukkit has no op levels, so the old level 3 and 4 fallbacks become "ops".
- Configurate is shaded and relocated into the jar rather than downloaded at startup. The plugin works offline, and Gradle dependency verification pins the exact library it contains.
- bStats metrics (bstats-bukkit) are shaded and relocated into Seasons' own package, with one plugin id per jar. They send what bStats always does (server count, game version, server software, Java version) plus a few anonymous charts: whether Seasons Web is installed, the cell assignment mode, the Hall access mode, and how many seasons a server has run. No player names, coordinates or addresses. Server owners turn bStats off for every plugin in plugins/bStats/config.yml.

### Build

- Gradle with the Kotlin DSL and a Java 25 toolchain. `paper-api` is `compileOnly`, pinned to the oldest supported drop with the build number kept in the version pattern (for example `26.3.build.+`), as Paper advises, so a patch release can't sneak in.
- No paperweight-userdev and no server internals. If a future feature ever needs internals, it goes into its own optional module, never into `seasons-adapter-paper`.
- [run-paper](https://github.com/jpenilla/run-task) (`./gradlew runServer`) starts a local Paper server of any supported version with the plugins installed.
- Shadow builds the jars; `paper-plugin.yml` is hand-written, with the version filled in at build time.

### Feature map

| Feature | Paper API | Notes |
| --- | --- | --- |
| Commands | Brigadier through Paper's `Commands` API, registered in the `LifecycleEvents.COMMANDS` event | Tab completion and permission checks per node, so players only see what they can run |
| Permissions | `Permissible#hasPermission`, with nodes declared in `paper-plugin.yml` | Works with LuckPerms or any permissions plugin |
| Messages | Adventure components and MiniMessage, both built into Paper | `messages.yml` strings are MiniMessage, so colours and hover text need no code |
| Capturing gear | `PlayerInventory` (storage, armour, off hand), `Player#getEnderChest`, experience and effects | Copied on the main thread in one tick |
| Storing items | `ItemStack#serializeAsBytes` and `ItemStack.deserializeBytes` | Vanilla item data with its DataVersion, upgraded when a newer server loads it |
| Advancements | `Bukkit.advancementIterator`, `Advancement#getDisplay`, `Player#getAdvancementProgress`, `AdvancementProgress#getAwardedCriteria`, `revokeCriteria` and `awardCriteria` | Visible means it has a display; recipe unlocks are skipped |
| Season firsts | `PlayerAdvancementDoneEvent`; `PlayerChangedWorldEvent` for the Nether and End; the 30 s inventory sweep for rare items | First per key per season, recorded once |
| Archive, curator and cell-container views | Inventories owned by a Seasons `InventoryHolder`; `InventoryOpenEvent` to swap in the view-only copy; `InventoryClickEvent`, `InventoryDragEvent`, `InventoryCloseEvent` | Every click cancelled, then `Player#updateInventory` |
| Tripwire tag | Persistent data container on items (`seasons:archived`) | Checked on `EntityPickupItemEvent`, `InventoryCloseEvent` and the 30 s sweep |
| Figures | `Mannequin` entity: profile (skin), equipment, pose; armour stand with a player head as the fallback | Each display carries its cell id in persistent data, so reconciliation finds it |
| Plaques and trophies | `TextDisplay`, `ItemDisplay` and item frames |  |
| Season card | A written book through Adventure's `Book`, on a lectern or opened with `Player#openBook` |  |
| Teleports | `Player#teleportAsync` with a teleport cause | Loads the destination chunk without stalling the tick |
| Return safety | Material checks at feet, head and below; `World#getNearbyEntities` filtered to monsters; `Player#getRespawnLocation` for the bed | Falls back to bed, then the nearest safe block, then spawn |
| Pets | `Tameable#getOwnerUniqueId`, `ChestedHorse#isCarryingChest`, `EntitiesUnloadEvent` for the last known position, `Entity#getRemovalReason` (26.3) to tell a pet that unloaded from one that died, `World#getChunkAtAsync`, `Server#getEntity`, `Entity#teleportAsync`, `Entity#leaveVehicle`, `LivingEntity#setLeashHolder(null)` | Load the chunk, find the pet by id, then move it |
| Furthest block | `BlockPlaceEvent` | One distance comparison per placement |
| Zone checks | A repeating task over online players, a tenth per tick | As in the threading table |
| Zone teleports and portals | `PlayerTeleportEvent` (ender pearl, chorus fruit, commands), `PlayerPortalEvent`, `EntityPortalEvent`, `VehicleMoveEvent` | Replaces the three Fabric mixins |
| No-build zones | `BlockPlaceEvent`, `BlockBreakEvent`, `PlayerBucketEmptyEvent`, `PlayerBucketFillEvent`, `HangingPlaceEvent`, `HangingBreakByEntityEvent`, EntityPlaceEvent, EntityBreakByEntityEvent (cushions), `PlayerInteractEvent` (TNT, flint and steel), `EntityExplodeEvent` and `BlockExplodeEvent` (block lists cleared), `BlockBurnEvent`, `BlockIgniteEvent` |  |
| Hall containers | `BlockPlaceEvent` refuses hoppers, droppers, dispensers and crafters in the Hall; `InventoryMoveItemEvent` refuses any move touching a Hall container |  |
| Frontier outline (optional) | `Server#createWorldBorder` and `Player#setWorldBorder` | Only for `outside` circle zones; TheRanch doesn't use it |
| Hall sealing | Block break and place, interact, entity damage, hanging break, cushion place and break, explosion, piston and item drop events | Deny by default inside Hall bounds |
| Dragon fight | `World#getEnderDragonBattle`, `DragonBattle#setPreviouslyKilled(false)`, `DragonBattle#getEndPortalLocation`; `EntityDamageByEntityEvent` for participants; `EntityDeathEvent` with its damage source's causing entity for the slayer |  |
| Egg delivery | After the kill, check the block above the exit portal every second for up to 30 s; when the egg appears, set it to air and give the item | Falls back to the Returned vault page |
| Cell templates | `StructureManager` loads `.nbt` templates; DATA structure blocks in the palette give anchor metadata |  |
| Stats | `Player#getStatistic`; the stats files for offline players | Snapshot at launch, differences at archive time |
| Deaths display | A scoreboard objective in the list slot |  |
| Login catch-up | `AsyncPlayerPreLoginEvent` loads the player's record off the main thread; `PlayerJoinEvent` applies it | Joins never wait on disk |
| BlueMap | `BlueMapAPI.onEnable`, marker sets, shape markers for zones | Unchanged from the Fabric plan |

### Threading on Paper

- The threading rules above stand. Paper's main thread is the server thread, and Paper itself refuses many world changes made off it.
- Use Paper's schedulers that also exist on Folia (`GlobalRegionScheduler`, `EntityScheduler`, `AsyncScheduler`) instead of the older `BukkitScheduler`. On Paper they behave as usual; using them now keeps a later Folia port small.
- File and network work stays on Seasons' own virtual-thread executor and single journal writer.

**Folia** is not supported in v1. Folia runs regions on separate threads, while Seasons moves players between distant regions (Hall at 0,0, spawn far out) and keeps one global season state. The scheduler choice above keeps that door open.

### Testing and release

- Core unit tests are unchanged. [MockBukkit](https://github.com/MockBukkit/MockBukkit) covers listener and command tests; it is published per game version and can trail a new drop, so it never blocks a release.
- End-to-end: CI starts real Paper servers with a small test plugin that runs the scenarios and reports each one's pass or fail. run-paper downloads Paper and the Via plugins; the scenario shard runner in `buildSrc` launches the servers, several side by side (see The scenario suite under Development environment and repository). [Mineflayer](https://github.com/PrismarineJS/mineflayer) bots join those offline-mode servers to play the player side: logging in mid-rollover, clicking every slot of the archive view, throwing pearls at a zone edge.
- Tagged releases publish to [Hangar](https://hangar.papermc.io/) (Paper's plugin repository), Modrinth and GitHub Releases from GitHub Actions.

## Multi-platform design (Paper first)

Seasons ships for Paper first, but the code is shaped so adapters for Fabric and NeoForge can follow without a rewrite. This section is the contract that keeps that true. Nothing is built for other platforms in v1; what is built is the boundary.

**Names**

- **Seasons API** (`seasons-api`): the public API. Platform-neutral.
- **Seasons core** (`seasons-core`): all season logic. Plain Java, with no Minecraft or platform imports.
- **Seasons Adapter** (`seasons-adapter-<platform>`): implements the core's ports on one platform. `seasons-adapter-paper` ships in v1; `seasons-adapter-fabric` and `seasons-adapter-neoforge` can follow.
- Each published jar is core plus one adapter plus integrations: "Seasons" for Paper, and later "Seasons for Fabric" and "Seasons for NeoForge".
- **Seasons Web** depends only on Seasons API, so its logic is the same everywhere. Only its small entry point and command registration differ by platform.

**Ports** (interfaces the core owns and every adapter implements)

| Port | Responsibility | In the Paper adapter |
| --- | --- | --- |
| `Players` | Online players, profiles and skins, game mode, health, XP, effects, respawn point, messages, titles, boss bars | Player API, Adventure |
| `Inventories` | Read, clear and restore inventory, ender chest, cursor and crafting grid, as neutral item records | `PlayerInventory`, `serializeAsBytes` |
| `Advancements` | List visible advancements, read progress, revoke, restore | Advancement API |
| `World` | Blocks, containers, chunk loading, positions, dimensions, biomes, spawn | World and Block API |
| `Entities` | Find by id, teleport, tamed owner, pack-animal chests, last known position | `Entity`, `Tameable`, `ChestedHorse` |
| `Displays` | Figures, text and item displays, books | `Mannequin`, `ArmorStand`, display entities |
| `Menus` | View-only and withdraw-only menus with every click type refused | Inventory API with a Seasons holder |
| `Commands` | One command tree described by the core; the adapter registers it | Brigadier through Paper's Commands API |
| `Permissions` | Permission checks and node defaults | Bukkit permissions |
| `Events` | Turns platform events into core intents (move, place, break, open container, move items, pickup, portal, teleport, damage, death, advancement) and applies the core's decision | Paper listeners |
| `Scheduler` | Run for a player, an entity, a location or globally; run later; run off-thread | Paper's region-aware schedulers |
| `DragonFight` | Previously-killed flag, exit portal location | `DragonBattle` |
| `Statistics` | A player's statistics, online or from disk | Statistic API, stats files |
| `Storage` | Paths for config and world data | Plugin data folder, world folder |

**Rules every adapter keeps**

1. **Neutral data on disk.** Archives, vaults and records hold items as vanilla item data (an NBT compound with its `DataVersion`), never a platform format. Paper's `serializeAsBytes` writes that; a Fabric adapter would read and write the same bytes with the game's own item codec and data fixer. A CI test opens every archive the Paper adapter writes with a plain NBT reader, to keep this honest. A server can switch platforms and keep its Hall.
2. **The core never assumes a thread.** It asks the Scheduler port to run work for a player, an entity, a location or globally. On Paper, Fabric and NeoForge those are all the main thread; on Folia they are regions. Nothing in the core blocks on game state.
3. **Decisions, not events.** The core never sees a platform event. Adapters turn events into intents and apply the core's decision: allow, deny, redirect, or deny with a message. The protection rules live once, in the core.
4. **Capabilities, declared.** Each adapter declares what it can do: mannequins, per-player world borders, region threading, protection coverage for world changes made by other mods. The core degrades where one is missing (armour-stand figures, for example), and `/season status` lists any gaps.
5. **One scenario suite.** The end-to-end scenarios drive the server only through Mineflayer bots and admin commands, so the same suite runs unchanged against every adapter. An adapter is done when it passes the whole suite on its supported versions.
6. **Shared libraries only where they span platforms:** Configurate for YAML, Adventure for text (built into Paper, through its mod platform on Fabric and NeoForge), Brigadier for commands.

**What stays in each adapter**

- Protection coverage. Paper fires events for nearly every world change. On Fabric and NeoForge the adapter hooks the game itself, and other mods can still change blocks without telling anyone; the adapter's capability list says so.
- Displays and menus, built from each platform's own entity and screen code.
- Packaging: `paper-plugin.yml` for Paper; `fabric.mod.json` or `neoforge.mods.toml` later.

**Versions are a separate concern.** Each adapter supports the latest drop and the one before it. If an adapter ever has to span more versions, version-specific code lives in small shims inside that adapter (Stonecutter for Fabric and NeoForge), never in the core.

**When to add an adapter.** Only when a real server asks for one, because each adds a full test matrix and release work. The order would be Fabric (the same unobfuscated game code, with mixins for the few missing hooks), then NeoForge. Folia support would come through the Paper adapter, once rule 2 is proven by the scenario suite on Folia.

## Development environment and repository

This section gets a new repository from empty to tagged releases with jars attached. Whoever builds Seasons, a person or a coding agent, works from this spec saved as `docs/spec.md` (export it from Docs as Markdown). It is the source of truth.

**Local machines**

- **MacBook (Apple Silicon, Homebrew), the dev machine:** `brew install --cask temurin@25` (it lands in `/Library/Java/JavaVirtualMachines/temurin-25.jdk`), then `brew install node gh` and `gh auth login` once.
- **CachyOS with Nix home-manager (optional):** the flake below gives the same tools with `nix develop`, or direnv with `use flake`.
- **IDE: IntelliJ IDEA Ultimate.** Open the repository folder and it imports the Gradle build. Set both the project SDK and the Gradle JVM to temurin-25, and run `runServer`, `build` and `scenarioTest` from the Gradle tool window. The optional Minecraft Development plugin adds Minecraft-aware inspections.
- **Minecraft:** a Java Edition 26.3 client, to join the local test server at `localhost`.
- **Coding agent:** Claude Code (or another) runs in the repository root and reads `AGENTS.md` through `CLAUDE.md`.

```nix
# flake.nix
{
  description = "Seasons dev shell";
  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
  outputs = { self, nixpkgs }:
    let
      systems = [ "x86_64-linux" "aarch64-darwin" ];
      forAll = f: nixpkgs.lib.genAttrs systems (s: f nixpkgs.legacyPackages.${s});
    in {
      devShells = forAll (pkgs: {
        default = pkgs.mkShell {
          packages = [ pkgs.jdk25 pkgs.nodejs_24 pkgs.git pkgs.gh ];
          JAVA_HOME = "${pkgs.jdk25}";
        };
      });
    };
}
```

For the Nix machine only: `.envrc` holds one line, `use flake`. If your nixpkgs has no `jdk25`, use `temurin-bin-25`.

**Repository bootstrap** (the first commit of M0, on top of the repository layout in Architecture)

```text
settings.gradle.kts         # include(":api", ":core", ":integrations", ":adapters:paper", ":web", ":testkit")
build.gradle.kts            # Java 25 toolchain for every module, SPDX header check
gradle/libs.versions.toml   # every dependency and plugin version, pinned
gradle/wrapper/             # committed Gradle 9 wrapper
gradle.properties           # version=1.0.0-SNAPSHOT
flake.nix  .envrc           # optional: the Nix dev shell
AGENTS.md  CLAUDE.md        # CLAUDE.md is one line: @AGENTS.md
LICENSE  THIRD_PARTY_NOTICES.md  README.md  CHANGELOG.md  CONTRIBUTING.md  SECURITY.md
docs/spec.md  docs/paper-api.md  docs/questions.md  docs/adr/
.github/workflows/build.yml  .github/workflows/nightly.yml  .github/workflows/release.yml
.github/scripts/docs-only.sh  .github/dependabot.yml
buildSrc/                   # the scenario shard runner: plain Java on the Gradle API
.gitignore                  # build/, .gradle/, run/, .idea/, .direnv/, secrets.yml, *.jar
```

**Dependencies.** Pick the latest stable version of each at M0 and pin it in `libs.versions.toml`; Dependabot proposes updates after that.

| Purpose | Coordinates | Scope |
| --- | --- | --- |
| Paper API | `io.papermc.paper:paper-api:26.3.build.+` from `https://repo.papermc.io/repository/maven-public/` | compileOnly |
| Fat jars | Gradle plugin `com.gradleup.shadow` | build |
| Local server | Gradle plugin `xyz.jpenilla.run-paper`, Minecraft 26.3 | build |
| Config | `org.spongepowered:configurate-yaml` | shaded, relocated |
| Metrics | `org.bstats:bstats-bukkit` | shaded, relocated |
| Map | BlueMap API 2.x (see BlueMap's docs for the repository) | compileOnly |
| Tests | JUnit 5, AssertJ, MockBukkit for the newest version it supports | test |
| Bots | npm `mineflayer`, in `testkit/bots/` with a committed `package-lock.json` | test |

The shaded jars are the only jars: disable the plain `jar` task so `build/libs` holds `Seasons-<version>.jar` (from `adapters/paper`) and `SeasonsWeb-<version>.jar` (from `web`).

**Everyday commands**

```bash
./gradlew build                       # compile, unit tests, both jars
./gradlew :adapters:paper:runServer   # Paper 26.3 in run/ with both plugins installed
./gradlew scenarioTest                # Paper servers plus Mineflayer bots run the acceptance scenarios
./gradlew scenarioTest -Pscenarios=a33-homecoming,m3-*   # just those scenarios
```

**The scenario suite.** `scenarioTest` splits the scenarios into shards, longest first by the committed `testkit/scenario-timings.json`, and runs the shards side by side, each on its own Paper server with its own port and folder: as many as the machine has two cores and 2 GB of memory for, or `-PscenarioShards=<n>`. A shard's server boots once and runs its scenarios one after another, in an order shuffled with a printed seed (`-PscenarioSeed=<n>` repeats it). Between scenarios the test plugin resets the server to a fresh boot (Seasons' state in memory and on disk, players and their files, scoreboards, rules, every block touched in every dimension, entities) and checks it matches the fingerprint of the shard's fresh boot; a difference fails the scenario before it, loudly. Scenarios with sessions or crash points still restart the server; a scenario the reset can't serve is marked `// @isolated <reason>` and gets a fresh server of its own. Scenarios don't wait out time: `/scenario clock` moves Seasons' clock past reminders, countdowns, windows, rate limits and cooldowns, and `/scenario sync` answers once the server has finished its tick, in place of fixed sleeps; only waits the game itself needs ticks for remain (ADR 0003). `-PscenarioIsolation=fresh` runs every scenario on a freshly wiped server of its own, as the nightly workflow does. Each run writes `build/reports/scenario-timings.md`; after adding or changing scenarios, refresh the balance with `./gradlew :testkit:updateScenarioTimings`. Targets: about 5 minutes for a pull request's CI, under a minute for one scenario, under 5 minutes for the full suite on the MacBook.

To test on real data, copy a backup of TheRanch's world into `run/world`, never the live world. `run/server.properties` sets `online-mode=false` so the bots can join; it never ships.

**GitHub**

1. `git init`, commit the bootstrap, then `gh repo create seasons --public --source . --push`. A public repository makes release downloads public; the licence still forbids selling. Make it `--private` until v1 if you prefer.
2. In the repository settings, protect `main`: pull requests only, and the `build` check must pass.
3. Every push and pull request runs `build.yml`: one job builds the jars and runs the unit tests, four shard jobs run the scenarios with those jars (Paper, its libraries and the Via jars cached between runs; Gradle's downloads saved by the jars job, so Maven Central isn't asked for everything six times at once), and a final job named `build` collects every shard's samples, runs the NBT neutrality test and fails unless every shard passed and every session of every scenario file has a passing result among them (`:testkit:scenarioCoverage`), so a shard that never ran can't pass unnoticed. The shard count is the matrix's length alone. A push that changes only documentation (`docs/`, Markdown files at the root, `LICENSE`; `.github/scripts/docs-only.sh`) skips the shards, and the final job passes that, and nothing else, as skipped. A newer push to the same branch cancels the run before it. `nightly.yml` runs the suite in fresh mode every night and on demand. Pushing a tag such as `v1.0.0` runs `release.yml`, which publishes a GitHub Release with both jars and their checksums.

```yaml
# .github/workflows/build.yml
name: build
on:
  push:
    branches: [main]
  pull_request:
permissions:
  contents: read
# A newer push to the same branch or pull request cancels the run before it.
concurrency:
  group: build-${{ github.ref }}
  cancel-in-progress: true
jobs:
  changes:
    runs-on: ubuntu-latest
    outputs:
      docs_only: ${{ steps.rule.outputs.docs_only }}
    steps:
      - uses: actions/checkout@v7
        with:
          fetch-depth: 0
      - name: Does this change only documentation?
        id: rule
        env:
          BASE: ${{ github.event_name == 'pull_request' && github.event.pull_request.base.sha || github.event.before }}
        run: |
          # The rule itself, and the paths that count as docs: .github/scripts/docs-only.sh
          if [ -z "$BASE" ] || [ "$BASE" = 0000000000000000000000000000000000000000 ]; then
            docs_only=false
          else
            docs_only=$(git diff --name-only "$BASE...$GITHUB_SHA" | .github/scripts/docs-only.sh)
          fi
          echo "docs_only=$docs_only" >> "$GITHUB_OUTPUT"
          echo "Docs-only change: $docs_only" >> "$GITHUB_STEP_SUMMARY"

  jars:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '25'
      - uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      # Gradle's downloads, shared with the shard and final jobs (see their restore step).
      - id: deps
        uses: actions/cache/restore@v6
        with:
          path: |
            ~/.gradle/caches/modules-2
            ~/.gradle/wrapper/dists
          key: gradle-deps-${{ hashFiles('**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/verification-metadata.xml', 'gradle/wrapper/gradle-wrapper.properties') }}
      - run: ./gradlew build
      - if: steps.deps.outputs.cache-hit != 'true'
        uses: actions/cache/save@v6
        with:
          path: |
            ~/.gradle/caches/modules-2
            ~/.gradle/wrapper/dists
          key: gradle-deps-${{ hashFiles('**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/verification-metadata.xml', 'gradle/wrapper/gradle-wrapper.properties') }}
      - uses: actions/upload-artifact@v7
        with:
          name: seasons-dev-${{ github.sha }}
          path: |
            adapters/paper/build/libs/Seasons-*.jar
            web/build/libs/SeasonsWeb-*.jar
      - uses: actions/upload-artifact@v7
        with:
          name: scenario-jars-${{ github.sha }}
          retention-days: 3
          path: |
            adapters/paper/build/libs/Seasons-*.jar
            web/build/libs/SeasonsWeb-*.jar
            testkit/build/libs/seasons-testkit-*.jar

  shard:
    needs: [changes, jars]
    if: needs.changes.outputs.docs_only != 'true'
    runs-on: ubuntu-latest
    strategy:
      fail-fast: false
      matrix:
        # The shard count comes from this list alone (strategy.job-total); the final job checks
        # that the shards between them ran every scenario.
        shard: [1, 2, 3, 4]
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '25'
      - uses: actions/setup-node@v7
        with:
          node-version: '24'
      - uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      # Gradle's downloads, saved by the jars job: the other jobs start with them instead of all
      # fetching every dependency from Maven Central at once, which it rate-limits (HTTP 429).
      - uses: actions/cache/restore@v6
        with:
          path: |
            ~/.gradle/caches/modules-2
            ~/.gradle/wrapper/dists
          key: gradle-deps-${{ hashFiles('**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/verification-metadata.xml', 'gradle/wrapper/gradle-wrapper.properties') }}
      - uses: actions/download-artifact@v8
        with:
          name: scenario-jars-${{ github.sha }}
          path: scenario-jars
      - id: month
        run: echo "month=$(date -u +%Y-%m)" >> "$GITHUB_OUTPUT"
      # Paper's jar and the Via jars (run-paper's cache), and Paper unpacked with its libraries.
      # A new month or a version change starts a new cache, which picks up newer Paper builds.
      - uses: actions/cache@v6
        with:
          path: |
            ~/.gradle/caches/run-task-jars
            testkit/build/scenario/*/bundler
          key: paper-${{ steps.month.outputs.month }}-${{ hashFiles('gradle.properties', 'gradle/libs.versions.toml') }}
          restore-keys: paper-
      - name: Scenario shard ${{ matrix.shard }} of ${{ strategy.job-total }}
        run: ./gradlew :testkit:scenarioTest -PscenarioShards=${{ strategy.job-total }} -PscenarioShard=${{ matrix.shard }} -PscenarioJars=scenario-jars
      - if: always()
        uses: actions/upload-artifact@v7
        with:
          name: scenario-results-${{ matrix.shard }}
          retention-days: 7
          path: testkit/build/scenario-results

  # The check branch protection requires. It runs whatever happened before it, and passes only if
  # the jars built and every shard passed, or every shard was skipped for a docs-only change: a job
  # skipped because something it needs failed would otherwise count as passing. After passing
  # shards, every session of every scenario file must have a passing result in their results.
  build:
    needs: [changes, jars, shard]
    if: always()
    runs-on: ubuntu-latest
    steps:
      - name: Every shard passed, or all were skipped for a docs-only change
        env:
          CHANGES: ${{ needs.changes.result }}
          DOCS_ONLY: ${{ needs.changes.outputs.docs_only }}
          JARS: ${{ needs.jars.result }}
          SHARDS: ${{ needs.shard.result }}
        run: |
          echo "changes: $CHANGES (docs only: $DOCS_ONLY), jars: $JARS, shards: $SHARDS"
          [ "$CHANGES" = success ] || { echo "The docs-only check didn't run"; exit 1; }
          [ "$JARS" = success ] || { echo "The jars didn't build"; exit 1; }
          if [ "$DOCS_ONLY" = true ] && [ "$SHARDS" = skipped ]; then
            echo "Docs-only change: the scenario shards were skipped" >> "$GITHUB_STEP_SUMMARY"
            exit 0
          fi
          [ "$SHARDS" = success ] || { echo "A scenario shard didn't pass"; exit 1; }
      - if: needs.shard.result == 'success'
        uses: actions/checkout@v7
      - if: needs.shard.result == 'success'
        uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '25'
      - if: needs.shard.result == 'success'
        uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      - if: needs.shard.result == 'success'
        uses: actions/cache/restore@v6
        with:
          path: |
            ~/.gradle/caches/modules-2
            ~/.gradle/wrapper/dists
          key: gradle-deps-${{ hashFiles('**/*.gradle.kts', 'gradle/libs.versions.toml', 'gradle/verification-metadata.xml', 'gradle/wrapper/gradle-wrapper.properties') }}
      - if: needs.shard.result == 'success'
        uses: actions/download-artifact@v8
        with:
          pattern: scenario-results-*
          merge-multiple: true
          path: testkit/build/scenario-results
      - if: needs.shard.result == 'success'
        name: Every scenario passed in some shard, NBT neutrality of every shard's samples and archives, and the run's timings
        run: |
          ./gradlew :testkit:scenarioCoverage :testkit:nbtNeutralityTest :testkit:scenarioTimings
          cat build/reports/scenario-timings.md >> "$GITHUB_STEP_SUMMARY"
```

```yaml
# .github/workflows/release.yml
name: release
on:
  push:
    tags: ['v*']
permissions:
  contents: write
jobs:
  release:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v6
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: '25'
      - uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      - name: Check the tag matches gradle.properties
        run: |
          v=$(grep '^version=' gradle.properties | cut -d= -f2)
          test "v$v" = "$GITHUB_REF_NAME" || { echo "tag $GITHUB_REF_NAME, version $v"; exit 1; }
      - run: ./gradlew build
      - name: Collect the jars
        run: |
          mkdir dist
          cp adapters/paper/build/libs/Seasons-*.jar web/build/libs/SeasonsWeb-*.jar dist/
          cd dist && sha256sum *.jar > SHA256SUMS
      - uses: softprops/action-gh-release@v3
        with:
          files: dist/*
          generate_release_notes: true
          prerelease: ${{ contains(github.ref_name, '-') }}
```

```yaml
# .github/dependabot.yml
version: 2
updates:
  - package-ecosystem: github-actions
    directory: /
    schedule:
      interval: monthly
  - package-ecosystem: gradle
    directory: /
    schedule:
      interval: monthly
```

Notes on the workflows: `cache-provider: basic` keeps Gradle's open-source cache and avoids the separately licensed caching component in `setup-gradle` v6. The release needs no secrets beyond the built-in token. For stricter supply-chain hygiene, pin each action to a commit hash; Dependabot updates hashes too. Hangar and Modrinth uploads join `release.yml` at M6, with their API tokens stored as repository secrets.

**Releasing.** Set `version=1.0.0` in `gradle.properties`, merge to `main`, wait for the build to pass, then `git tag v1.0.0 && git push origin v1.0.0`. The jars appear under Releases within a few minutes. A tag with a hyphen, such as `v1.1.0-beta.1`, becomes a pre-release. Afterwards set the version to the next `-SNAPSHOT`.

**AGENTS.md** (the agent's standing instructions)

```markdown
# Seasons: instructions for coding agents
- docs/spec.md is the source of truth. Don't change a decision in it. If something is ambiguous, take the safest reading, note it in docs/questions.md, and carry on.
- Build milestone by milestone, M0 to M7. A milestone is done when its acceptance scenarios pass in CI.
- Branch per milestone or feature, small commits with conventional messages, a pull request into main. Never push to main directly.
- Commands: ./gradlew build, ./gradlew scenarioTest, ./gradlew :adapters:paper:runServer.
- While working, run the unit tests and only the scenarios you touch (./gradlew scenarioTest -Pscenarios=<name>,<prefix>-*). Run the full suite once in the background before pushing. Don't wait for CI after pushing.
- Public Paper API only: no server internals, reflection or paperweight-userdev. List every Paper API you call in docs/paper-api.md.
- Only the server thread changes the world. Journal before every world change. No real archived item ever exists in the world.
- Player-facing text goes in messages.yml; settings in config files through Configurate records.
- Every source file starts with: // SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
- Never commit secrets, worlds or jars. Webhook URLs live in secrets.yml, which is gitignored.
- No dependency beyond the spec's list without a short record in docs/adr/.
```

## Acceptance scenarios

These are the behaviours the finished product must show. Each is an end-to-end test (Mineflayer bots plus admin commands on a real Paper server) unless marked as a unit test. A milestone is done when its scenarios pass on every supported version.

**Ending and launch**

- A1. With a planned end set, reminders arrive at 7 days, 1 day, 1 hour and 10 minutes, in chat and on Discord, and nothing ends at the planned time while `autoEnd` is false.
- A2. `/season end` starts a 10-minute boss-bar countdown; `/season cancel` during it changes nothing; `--now` skips it; a second `/season end` during a countdown is refused.
- A3. At the end of the countdown every gallery locks before the first player is archived, and an owner standing in their cell switches to adventure mode first.
- A4. Every online player ends in their own cell (at the Hall spawn with `archive.arrival: hub`) with an empty inventory and ender chest, zero XP, no advancements except recipe unlocks, no respawn point and full health.
- A5. A player offline at season end is archived at their next login: into their cell during Intermission, straight to the new spawn after launch.
- A6. `/season launch` teleports everyone online to the new spawn in survival with 5 s of immunity, sets the world spawn (unless `launch.setWorldSpawn` is false, when it stays where it is), resets the dragon flag, creates the new deaths objective and locks the old-world zones.

**Archive integrity**

- A7. Stopping the server at each journal step and restarting leaves every item exactly once: in the archive or on the player, never both and never neither. One test per step.
- A8. Every click type in the archive view (left, right, shift, number keys, off-hand swap, drop, drag, double-click, creative clone) moves nothing, and the client is resynced.
- A9. An item tagged `seasons:archived` found on the ground or in a real inventory is deleted within 30 s and audited.
- A10. Every archive file opens with a plain NBT reader and holds a `DataVersion`. (Unit test.)
- A11. `/season unarchive` restores items and advancements and removes the displays.

**Advancements and stats**

- A12. A player's advancements at season end are in their archive, the plaque shows "completed / visible total", and their advancement screen is empty afterwards.
- A13. The first player to complete an advancement in a season is broadcast as a season first; the second is not.
- A14. The season card has the highlights, every General-tab statistic as a season difference, the player's firsts and their furthest block.
- A15. Placing a block 30,000 blocks from spawn updates the player's furthest block; placing one in the Hall doesn't.

**Pets**

- A16. `/pet add` works on the player's own tamed wolf, and is refused on a wild wolf, a villager, someone else's cat and a donkey with a chest.
- A17. After launch, a registered pet whose chunk was unloaded arrives next to its owner at the new spawn; an owner offline at launch gets their pets at first login.
- A18. A registered donkey that has a chest at travel time stays behind, and the owner is told why.
- A19. A registered pet that died is reported and its registration dropped.

**Hall and cells**

- A20. Opening the decorating window gives everyone who played the season a random free cell and tells them which; a player who first plays later gets one at next login.
- A21. Two players running `/hof swap` at each other within 60 s swap cells; one alone changes nothing.
- A22. During decorating, an owner can place and open a chest in their cell; another player sees a view-only copy and can take nothing.
- A23. A hopper can't be placed in the Hall except by a builder (creative mode or `seasons.hof.bypass`), and no hopper or hopper minecart can pull from a Hall container.
- A24. After the lock, the owner's chest opens as a view-only copy for everyone, the owner included.
- A25. With access `open`, a visitor walks into any cell in adventure mode and can break, place or take nothing.
- A44. A visitor can sit on a cushion in someone else's cell, but can't place or break one there, or in a no-build zone.
- A45. Before Homecoming nobody can enter the old-world circle by any route; after it, a player can take a stack of Season 1 blocks from an old chest and build with it, and break and rebuild part of a Season 1 base.
- A46. After /season end, an owner can place and break blocks in their own cell for 15 minutes, then the cell locks; /season launch before then locks it at once.
- A47. On a server that has never run Seasons, /season init 2 then /season end archives everyone into the Season 2 gallery, and the imported Season 1 cells are untouched. A second /season init is refused.
- A48. Without logging in, the dashboard shows the season clock, who's online, the event feed, the map and the Hall, but no leaderboards or full profiles; logged-in responses carry Cache-Control: private, no-store.
- A49. Behind the tunnel, per-IP rate limits use CF-Connecting-IP; the same header sent from an address outside proxy.trusted is ignored.
- A50. Importing a Season 1 cell with an armour stand (gear and player head) and three chests makes one record with the same items, one archive page per chest, a mannequin wearing the gear with the head's skin, and three archive anchors. The chests and stand hold nothing real afterwards, and /hof import undo puts every item back where it was.
- A51. A cell whose stand has no head, or a head of someone else, is flagged by the dry run and skipped by the import until an admin assigns its owner.

**Visiting**

- A26. `/hof` works within 3 blocks of any bed (straw beds included), and is refused with the reason when a monster is near, after damage in the last 10 s, while falling or gliding, or in lava.
- A27. Leaving the Hall by walking, pearl, pushing or falling returns the player to their saved spot.
- A28. If lava was poured on the saved spot while the player was away, `/hof leave` puts them at their bed; if the bed is unsafe too, the nearest safe block within 8 blocks; failing that, the season spawn.
- A29. A creeper standing at the saved spot sends the player to their bed instead.

**Old world**

- A30. A player can't walk, fly, ride, pearl, chorus-teleport or portal into a locked base zone, and is put back at their last valid position with a message.
- A31. A player flies 40,000 blocks from spawn without being stopped.
- A32. The nether roof is reachable from day one.
- A33. `/season unlock homecoming` switches every zone to its afterUnlock mode in one tick (off by default, so players can build in old bases), with title, broadcast and Discord post.
- A34. In a no-build zone a player can open chests, use a farm and take normal items, but can't place, break, use buckets or light TNT, and an explosion there breaks nothing.
- A35. Before Homecoming, a player standing at the edge of a blocked zone can't break, place, open or use a bucket on anything inside it, and pistons, hoppers, liquids and explosions can't cross the edge.
- A36. The ender vault is read-only before Homecoming and withdraw-only for everything after it, collectibles included.

**Dragon egg and museum**

- A37. After launch the dragon can be respawned, and the first kill of the season gives the egg to the slayer, with title, fireworks, broadcast and Discord post.
- A38. With a full inventory, the slayer's egg goes to the Returned page of their vault.
- A39. From the kill (1.8.4; before, at season end), the museum's egg plinth for that season shows a display egg with the slayer's name; the slayer's egg is named for the season and slayer, and `/season egg give` gives them another.

**Configuration and admin**

- A40. A broken YAML edit followed by `/season reload` leaves the previous config live and reports the file, line and message.
- A41. `/season end --dry-run` reports a cell shortfall, a spawn inside a zone or inside the Hall, and a spawn beyond 24,000 blocks of 0,0.
- A42. Every curation action needs a reason, writes an audit entry and tells the owner.

**Hub, links and decoration**

- A52. Two wand corners mark the hub; the Hall spawn is refused outside it; plain `/hof` always lands at the Hall spawn and is refused with none set; walking from the hub down a wing and back changes nothing; a visitor can't change anything in the hub.
- A53. Outside the Intermission, a visitor who walks or falls out of the Hall stays where they land, with their game mode back and their saved spot dropped; during the Intermission they are brought back to the Hall spawn; with `hof.sealed: always` they return to their saved spot.
- A54. A link in the hub takes a visitor to the current season's spawn; a link to land in a locked zone is refused before Homecoming and works after it; a link at a season's spawn takes a player to the Hall spawn with no bed near, and `/hof leave` returns them to it; a link block outside the Hall can't be broken; stepping on a pressure plate link works.
- A55. A gate is open by default; an admin shuts one cell's gate, then a whole gallery's; a gate waits until nobody is in its cell; an owner shuts their own gate and an admin opens it; in `bounds` mode nobody inside a cell is moved out when it closes.
- A56. With the Hall spawn as the world spawn and `launch.setWorldSpawn: false`, launch keeps the world spawn; a first-time joiner and a player who respawns without a bed arrive in the hub in adventure mode, and `/hof leave` takes them to the season's spawn.
- A57. A gate plane in a cell's doorway, touching its bounds, is accepted, and the cell's bounds can still be set with it there; a gate corner that doesn't touch the cell is refused.
- A58. `/hof hall check` reports a wing that doesn't touch the hub, odd-sized cells, a gallery without an entry, cells without bounds or a figure and links leading nowhere, and says all is clear, with each gallery's cells and free cells, once they are fixed.
- A59. A creative builder and a bypass holder place and break blocks in the hub, a hopper and an ender chest included; what they place stays through reconciliation and does nothing for visitors; an owner decorates only their own cell, during the window; an op in survival without bypass changes nothing.

**Setting up the Hall**

- A60. With `hof.entry.requireBed: false`, `/hof` works with no bed near while the other checks still refuse; with it on, an op (`seasons.hof.anywhere`) uses `/hof` with no bed, by a monster and just after damage, while a player without the node is refused, and the rate limit holds for both.
- A61. During the Intermission an op, and a player granted `seasons.hof.roam`, walk out of the Hall, are teleported out by `/tp`, take a link to a season's spawn and use `/hof leave`, and stay out; outside they add a spawn candidate where they stand; a player without the node is brought back; launch moves the roamers to the new spawn with everyone.
- A62. Positions can be typed absolute, relative or as `here`, and boxes as two positions or the selection: `/season spawn set at 193 64 110`, `/season spawn candidate add west ~-20 ~ ~`, `/hof hall spawn 0 256 0 180`, `/hof hall hub ~-11 ~-1 ~-11 ~11 ~6 ~11` and `/hof cell bounds c1 ~ ~ ~ ~6 ~5 ~6` each land where typed; a typed spawn inside a zone or the Hall is still refused; the console's relative position is refused and its absolute one works.
- A63. Tab completion offers online and known player names, gallery and cell ids, templates, candidates, links, zones, config paths and each argument's choices, and nothing for commands the player may not run.
- A64. `/hof help`, `/hof help cell` and `/hof help cell row` show each usage with its arguments' types and choices; `/hof cell` alone lists its subcommands; a mistyped command shows its usage; after `/hof gallery create`, `/hof cell new` and `/season end` the admin is privately offered the next steps, and with `admin.hints: false` isn't.
- A65. Galleries, cells, links, candidates, markers, zones, the spawn and the schedule can each be listed, shown, changed and removed; `/hof cell list <gallery> free`, `/season players` and `/hof locate <player>` answer; removing a gallery or cell that is owned is refused; every change is audited.
- A66. `/hof tp` to the hub, a gallery, a cell, a player's cell and a link, and `/season tp` to a candidate, go there with no bed or entry checks; `/hof leave` returns from the Hall; out of the Hall during the Intermission only with `seasons.hof.roam`.
- A67. In `place` mode the wand's corners are the blocks against the faces clicked; swap-hands toggles the mode and the action bar shows it; `/hof sel pos1` and `pos2` set corners by typed or relative position.
- A68. An admin holding the wand sees outlines of the hub, galleries, cells with their ids, gates, entries, exits and links nearby, the wand's cell highlighted and named on the action bar, and a half-made selection with its size; another player sees none of it; putting the wand away, `/hof show off`, logging out and a restart each leave no outline behind, and reconciliation leaves the outlines alone.
- A69. Two cells tagged in each other's places are put right with `/hof cell swap`, ids and owners staying; `move`, `rename`, `redefine` and `remove` each change only that cell; `/hof undo` puts back the last edit and is refused once someone else has changed the file; a cell an owner has been archived into is refused without `--force`.
- A70. With one 7 × 7 × 6 cell selected, `/hof cell row season-2 6 --across +x 3 --like c1` shows twelve outlined cells sharing one-block walls on both sides of a 3-wide hallway, and `confirm` writes them numbered from the hub outwards, each with c1's anchors and gate, mirrored on the far side; a row reaching outside the gallery or over another cell is refused whole.
- A71. Sneaking and scrolling with the wand while looking at a plaque grows and shrinks its text without changing the held slot; `/hof cell plaque` and `/hof gallery plaque` set it; the size survives reconciliation and a restart.
- A72. A gallery entry and the Hall spawn set as boxes spread arriving players over their free floor; an exit set as a doorway plane and one as a hole in a ceiling each send whoever passes through; a link area in a sky frame takes an elytra flight through it to the Hall.
- A73. A gate plane over a decorated archway shuts by filling only its air and opens by clearing only the gate blocks, leaving the archway as built; a block of the gate's own kind in the plane is reported by `/hof hall check`.
- A74. A legacy gallery of barrier-sealed cells with real chests and armour stands loads without figure anchors, draws nothing, is never assigned or locked, and isn't a shortfall; a visitor and a creative builder see its chests as view-only copies and can't touch the stands; `/season end` and `/season launch` fill the Season 2 gallery beside it; `/hof hall check` lists it as legacy.
- A75. An owner decorating their cell, and a builder, place an armour stand there; a visitor can't, and a dispenser can't place one in the Hall.
- A76. `/season reset` is refused for a non-op holding every Seasons node and while a season is ending; for an op it warns with what would go, asks for `/season reset confirm` and then for DELETE typed in chat, and anything else or a minute's wait cancels; once confirmed it writes a backup, removes Seasons' displays and its deaths objectives, gives back the game modes it changed, deletes its world data (keeping the hub, galleries and cells with `--keep-hall`) and stops Seasons; after a restart `/season init 1` works as on a fresh server.

**Reliable links (M8)**

- A77. A sign, a button, a door and a lever made links are taken only by a click, never by standing on them; a plate fires underfoot once until stepped off; a one-block area fires on walking in; a `both` tile fires both ways.
- A78. Far from the Hall and in the Nether the wand's menu makes a block a working link at once; a block put aside is taken by `/hof link add`; a trigger clicked with the wand makes no second link.
- A79. Links from a typed block, a relative one, where the admin stands, the selection and a point to a spot, here, a point, a link's landing, a season's spawn, the Hall, a gallery and back each land where they should.
- A80. Several triggers lead to one place; `--two-way` makes a pair each landing at the other's landing, never fired on arrival; a pair is removed together or unpaired.
- A81. Past seasons' spawns are recorded (inside old land too, never for the season in progress or inside the Hall); a two-way link to Season 1's spawn is refused before Homecoming and works after it.
- A82. Link signs from `/hof link item` become glowing, written triggers where placed; a builder breaking one gets it back; without `seasons.link.place` none is placed.
- A83. Points and links are listed, shown, renamed (links leading to them follow), removed (refused while used unless `--force`) and undone; every change is audited by id.
- A84. An admin's sneak-click opens the editor, anyone else's takes the link; the editor's buttons change where it leads, its name and access, and are refused once the admin loses the node.
- A85. Sign lines are styled gold, bold, mixed colours and glowing without ink; click tags are stripped; styling needs `seasons.link.text.style`.
- A86. A floating text is clicked to take its link, walked into or left-clicked only when set, resized and restyled, and after a restart and reconciliation there is exactly one text and one hitbox.
- A87. A command block's `/hof link send @p`, `@a[distance=..5]` and `@e` send the players they pick and no pig; `--checks none` skips /hof's checks; only link admins run it.
- A88. Links to the Hall and a season's spawn are open to all, others to ops; permission links take their own node, the wildcard or a group's; `when played` refuses players of other seasons.
- A89. A left-click takes a gallery's box with the face clicked; sneak-scrolling and the step move it; apply writes it once and undo puts it back; growing into the hub is refused; a link's area and a point's box are edited the same way.
- A90. The Hall spawn, a Hall exit and a gallery's entry and exit are set from the wand's menu on a block or the selection.
- A91. Links in a 1.2 `hall.yml` are copied once into `links.yml`, buttons and signs click-only and the rest as before, `hall.yml` unchanged; the upgrade is reported and reviewed.
- A92. `/hof 1` lands at a legacy Season 1 gallery's entry, says plainly when it has none, and the legacy gallery stays out of the draw.
- A93. `hall.yml`'s copied links survive Hall edits for the previous Seasons; a change made to them there is reported and can be imported, undone or forgotten; the 1.2 commands reply as before; `seasons.admin.hof` alone runs link commands.
- A94. Every anchor nearby, a link's trigger and landing and a point have outlines and labels for an admin holding the wand, none for a visitor; the action bar says what the wand cell has and lacks.
- A95. An anchor is picked up from the wand's menu, turned and put down inside its cell, as one undoable edit; another cell or outside is refused; anchors are listed, moved and removed one of several by number.
- A99. The End, locked with a zone drawn from the overworld (`--in the_end`), refuses a real end portal with the zone's own message; `/season unlock end --countdown 5s` shows the broadcast, the bar and the last seconds, then "Go!", and the same portal leads in (1.7.0).
- A100. With `homecoming.unlock: { dragonKilled: 1m }`, the dragon's death announces the wait and shows a bar while the old world stays locked; Homecoming comes by itself when the minute is up (1.7.0).
- A101. Before the season's first kill, `/season status` says the next kill drops an egg; after it, a broadcast and a Discord post say the slayer holds the egg (1.7.0).
- A102. With `cells.assignment: ranked`, `cells.rankBy: deaths`, `decorating.opens: homecoming` and Homecoming 30 seconds after the dragon, `/season info` says what's coming; the dragon's death brings Homecoming, then decorating opens with a broadcast, and the player with most deaths is told the cell nearest the hub, the next the next nearest (1.8.0).
- A105. Cells with bounds and nothing else, `cells.assignment: ranked`, `decorating.opens: homecoming` and Homecoming when the dragon dies, with no admin at any step: the dragon dies, Homecoming comes, and every player who played is dealt a cell by rank, each laid out by `auto` with its figure in the middle; `/season decorate status` says everyone has one (1.8.2).
- A106. An owned cell shows its owner's figure in their skin and a plaque saying the season is in progress, to everyone; moving the figure's anchor draws it where it now stands; at the season's end the archive takes its place (1.8.2).
- A107. With the window open and nobody dealt (no figures, `cells.defaultLayout: none`), an admin places a figure in each cell, turns the layout on and deals: the figures stay where placed and the other anchors appear. After a cell nearer the hub is added, `/season decorate redeal` puts the best untouched player there, and a cell built in stays its owner's (1.8.2).
- A108. With the default `hof.entry.anywhere`, `/hof` with no bed near is refused before Homecoming and works after it; `never` refuses again (1.8.2).
- A129. With `opens: homecoming`, `lateCells: final`, `finalStarts: before-end` and `finalBefore: 7d`: the dragon dies, Homecoming comes, and the players who played are dealt cells by rank. A player first joining then is welcomed to Season 3 free play and gets no cell. Planning the end 30 days out puts final decorating 23 days out; when it comes, the late player is dealt the free cell, and a player first joining then is dealt one at login (1.8.4).
- A130. `/season decorate final --dry-run` lists who it would deal; `deal --late` deals the late player without starting it and `undeal` takes that back; an end planned 3 days out starts final decorating at once, announced once; moving the end later doesn't start it again (1.8.4).
- A131. With a selection in the hub's roof, bare `/hof hall exit` makes an exit area of it, and passing through it is leaving; `here` takes the block stood in and points at `sel`; with no selection, bare `exit` takes a block. The same holds for `hall spawn` and a gallery's `entry` and `exit` (1.8.4).
- A132. A season ends: once its awards are worked out its recaps are ready, said in chat with a link; each online player's recap opens as a book and no item is given; `/season recap` opens it again and another player's too; a player who runs `/web recap private` is refused to others but not to an admin; `/season history` lists the season and `/season summary rebuild` writes it again (M12).
- A133. Logged in, a player sees their own recap on the dashboard as a deck of cards with every figure, and another's while it's shared; once that player keeps theirs private it is gone for others, on the page and in the API; a visitor is asked to log in; the History page shows the seasons side by side and a link to the viewer's recap; axe finds no serious problem in either theme or on a phone (M12).
- A115. With a seed set in `secrets.yml`, the picker opens and every picker response, log line and Discord post is checked: the seed appears in none, in any encoding. Detection never overwrites the set seed (M13).
- A116. In two browsers, a phone-sized player view and the presenter view, a player pins a spot near Season 2's spawn and sees "Too close to Season 2's land", then pins a green spot with its stronghold distance; the presenter view shows both pins and the votes live; a moderator starts the vote, two players vote, the moderator closes it, and the winner is shown (M13).
- A117. In game, `/season pick` lists the pins, `/season pick vote` counts, and `/season pick accept` makes the winner the spawn candidate and, on confirmation, the next spawn; the season's old-world zone is drafted from the explored land (M13).
- A118. A pin far from every stronghold, with "bypass warnings" and a reason, wins; the bypass is audited (M13).
- A119. With BlueMap, clicking the map in the dashboard shows the spot's verdict; a message from any other address is ignored, and the addon posts only to the dashboard's address; shortlisting a pin pre-generates and renders its preview within the budget. Opened on its own, BlueMap offers the picker: a player logs in with a `/web link` code, the land and pins are drawn in BlueMap's scene, clicking the map pins a spot, clicking a pin shows its card, the player votes, the view switches between flat and 3D, and the token reaches the picker only (M13).
- A120. With no previews prepared, a player pins and gets a verdict anywhere in the ring at once; prepared suggestions have previews when the picker opens; a shortlisted pin gets its preview within the budget, and with the budget spent it stays on the overview and says why (M13).
- A121. Previews prepared on one version, then the server on another: `/season launch --dry-run` and the moderator panel warn about the winning preview's version, and launch still goes ahead (M13).
- A122. After a winner is accepted, the prune's dry run lists losing previews' chunks and keeps a chunk a player built in and its neighbours; on confirmation and a restart the chunks are gone from the region, entities and POI files, the build remains, and the backup holds the originals; a chunk visited between the plan and the restart is skipped; a crash part-way leaves the world as the plan or as the backup (M13).
- A123. `/season version set 1 1.21.6 --last --generated unknown` and `set 2 1.21.10 --generated 1.21.10` show in `/season version show` and on the picker's red areas; a start on a new version appends it to the season being played and never changes Seasons 1 and 2 (M13).
- A134. A player downloads their own data as a zip, once an hour, and nobody else's; `/season export` writes a bundle that `verify` accepts; `/web yearbook` writes the season's yearbook, served by the dashboard and loading nothing from another site, with a player who keeps their recaps private named but without figures (M12).
- A109. `/hof cell clear` on a cell with a filled chest is refused and names the chest; clearing an empty cell and `/hof cell clear undo` put it back block for block; the clear a deal made on its own is put back the same way (1.8.2).
- A103. The dashboard's banner counts down to the End opening by date; the Rules and zones widget lists the End with its dimension and countdown and Homecoming waiting for the dragon; Server at a glance doesn't say no Homecoming is planned; a toast says the End is open when it opens; the Hall page opens on the season being played, its plan flat with the hub marked, under the Hall map (1.8.0).

- A135. With `dealAt: first-join`, a player's first join gives them a cell in the season's gallery; their live figure shows their armour and held item within 5 s of a change while someone stands near; their plaque says online, then "Last seen" after they leave, still in the gear they left in; at season end the cell becomes their archive (M14).
- A136. The live view shows the owner's inventory to a player who played the season, nothing to one who didn't, and nothing to anyone after `/hof privacy inventory off`; every click is refused (M14).
- A137. `/hof cell contents swap c1 c4` swaps two decorated cells exactly (blocks, a chest's contents, an item frame's item, an armour stand's gear, owners and anchors); `/hof undo` swaps them back (M14).
- A138. A crash after a move's destination is written and before `CELL_MOVE_DONE`, then a start, leaves both cells exactly as before the move, every item once (M14).
- A139. `/hof gallery order season-3 by rank --dry-run` lists the moves; without it the best player's cell ends nearest the hub; `order: rank` orders at `orderAt` and not while the window is open (M14).
- A140. A play-time podium in the hub shows the top three as mannequins in order and redraws within 30 s when the third passes the second; a player hidden from the leaderboards is left off; a mob-kills leaderboard lists the top five (M14), and each of two players near it sees one line of their own and not the other's (M15).
- A141. A counter of diamonds mined this season goes up by exactly the diamond ore mined; a podium in a display area can't be broken (M14).
- A142. A `showcase: play-time` gallery shows the top three's live figures in its three nearest cells and follows the ranking with no block changed; at season end each is dealt the cell that showed them (M14).
- A143. The Hall page shows a live cell's "Online now", then "Last seen" after its owner leaves, and no status after `/hof privacy online off`; a podium is on the Hall map; a leaderboard a display shows says "See it in the Hall"; a player turns what they carry off on My season and the game says so; axe finds no serious problem (M15).
- A144. With PlaceholderAPI, `/papi parse` gives the season, phase, stage, end countdown, a player's play-time rank and the top player's name; a player hidden with `/web privacy` has no rank or number and leaves the top; `%seasons_zone%` is empty unless turned on (M15).
- A145. With LuckPerms, a node granted in `seasons-stage=open` applies at Homecoming without a relog, and one in `seasons-zone=market` applies in the zone and not after leaving it (M15).
- A146. On a server with squaremap, and on one with Pl3xMap, the startup summary and `/season status` name the map and count Seasons' markers on it (M15).
- A147. A player whose game is set to `en_xa` reads `/season info` in the pseudo-locale and another in English; a line the server changed reaches both as written; the dashboard asked in `en-XA` answers in it (M15).
- A148. A plugin subscribed to Seasons API receives `SeasonEnded` with the season's awards and winners (M15).
- A149. With WorldGuard installed, `/hof` and the Hall's protection work as without it, and `/season setup check` says what to set (M15).

**Performance**

- A43. With 20 bots online, 30 zones and a full rollover, the average tick time Seasons adds stays under 1 ms (measured with spark), and rendering displays never adds more than 5 ms to a single tick. Since M14 it runs with a live gallery of 20 cells and ten displays in the hub, the bots nearby.

**Edge cases to handle**

- A player disconnects mid-countdown, mid-archive or mid-teleport: the journal and login catch-up finish the job.
- A player's skin changes between seasons: each figure keeps the skin of its own season.
- The new spawn's chunk isn't generated in time: launch waits for it and shows progress, rather than teleporting anyone into the void.
- A registered pet is inside a locked zone at travel time: travel still works, because the plugin moves it.
- A pet is in a boat or on a lead: it is dismounted and unleashed before travel.
- The dragon dies with no player involved: the egg stays on the portal, as in vanilla.
- A curator returns an item while the owner is offline: it waits on the Returned page.
- A player renames themselves: records follow the UUID; plaques keep the name at archive time.
- Time-zone mistakes: every scheduled time carries its zone, and `/season status` shows the planned end in the server's zone and in UTC.

## Practice world

A small world to learn on, attached to each GitHub release (M11): a hub, a finished wing, an empty one, a museum and an old base, built in CI from the structure templates in `templates/sandbox/` by the scenario that tests it, and never committed as a world. It holds no player's names, skins, signs, books or items.

## Season 3 runbook for TheRanch

World preparation comes first. Upgrade the game, pick spawn candidates in unexplored land, let the group vote, pre-generate the winner, build Season 2's hallway, set up the addresses, and draw the old-world zone. Then rehearse the whole rollover on a copy before doing it live. Nothing in the overworld is wiped.

**About 3 weeks before**

- [ ] Season 3 runs on Minecraft 26.3 "Wilderness Bound", the newest stable drop; Paper 26.3 has stable builds. Its Dappled Forest biome and abandoned camps, like 26.2's [sulfur caves](https://xgamingserver.com/blog/minecraft-26-2-chaos-cubed-release-date-sulfur-caves-everything-new/), [only appear in newly generated chunks](https://minecraft.how/blog/post/minecraft-biome-updates-2026).
- [ ] Check every plugin and client mod has a 26.3 build before upgrading. BlueMap 5.24 or newer reads 26.3 worlds, and DiscordSRV and Xaero's maps have 26.3 versions; check LuckPerms, Chunky, MCA Selector and Map Link too.
- [ ] After the upgrade, check white-list in server.properties: 26.3 turns it on for newly created server configs.
- [ ] In Cloudflare DNS, add play.petepeterepeat.com (A record, DNS only) and its SRV record, as in Hosting at TheRanch.
- [ ] Install cloudflared on the server and add the tunnel's two public hostnames, map and seasons. Bind BlueMap to 127.0.0.1 and close the old 25572 port.
- [ ] Full backup: every dimension plus player data.
- [ ] Upgrade a copy first: an upgraded world can't be downgraded. If the world is still on 1.21.x, remember that [26.1 made large changes to the world data format](https://patchbot.io/games/minecraft/articles/59-minecraft-261). On Paper, [26.1 also moves the Nether and End](https://papermc.io/news/26-1) into `world/dimensions/minecraft/` and migrates the old `world_nether` and `world_the_end` folders on first start, so point backup scripts, MCA Selector and BlueMap's map configs at the new paths.
- [ ] Set BlueMap's live player options `hide-vanished: true` and `hide-sneaking: true`, and install BlueMapPlayerControl so players can `/bmpc hide`.
- [ ] Ask every player for the coordinates of builds far from the hub (questionnaire Q18), so the old-world circle covers them.

**About 2½ weeks before**

- [ ] Pick 2 to 4 spawn candidates 16,000 to 23,000 blocks from 0,0, each in a direction nobody has explored. BlueMap shows which land has already been generated. Land near cold biomes is where 26.3's Dappled Forest appears. From each candidate, check a stronghold is within reach with `/locate structure stronghold`.
- [ ] Pre-generate a 500-block preview around each candidate with Chunky, only after the upgrade, and add one BlueMap map per candidate bounded to that preview.
- [ ] Install Seasons on the live server (it can sit idle until the rollover) and run /season init 2, because Season 2 is the season in progress. Mark the candidates with `/season spawn candidate add <name>`, and post the previews and a poll on Discord. One spawn for everyone.
- [ ] In MCA Selector, on a copy, select the End's outer-island chunks with low InhabitedTime, away from any End farm or build, and delete them so end cities and elytras regenerate. Check the result on the copy, then repeat on the real world after a fresh backup.

**About 2 weeks before**

- [ ] `/season spawn set <winning candidate>`. Pre-generate around it to about 3,000 blocks with Chunky. Keep it unrendered on BlueMap until launch, and remove the other candidates' preview maps.
- [ ] Mark the Hall: stand at the hub's centre (0, 256, 0) and run `/hof hall spawn`, select the hub's two corners with the wand and run `/hof hall hub`, set `launch.setWorldSpawn: false` so the world spawn stays there, then `/hof hall check`. Register the hub's signs as links to each season's spawn (`/hof link add`, then `/hof link to` standing at Season 1's and Season 2's spawns).
- [ ] Build hallway 2, Season 2's gallery, and tag or stamp one cell per player: `/hof cell new season-2`, two wand corners around the cell's 7 × 7 × 6 inside, then its figure, for each cell from the hub outwards. It starts empty: the first automated rollover archives Season 2 into it, so it only needs to be ready before decorating starts. If building runs late, open decorating by hand with /season decorate open. Add the museum's egg wall with one `egg` trophy anchor per season.
- [ ] Convert Season 1's hallway with `/hof import`, or keep it as built as a `legacy` gallery (see Importing Season 1's cells). To convert: on a copy first (dry run, import, check, walk the hallway), then on the live world after a fresh backup. Remove the old barrier blocks afterwards.
- [ ] Draw the old-world zones: stand at 0,0 and run `/season zone add old-world cylinder <radius>`, with the radius just past the furthest Season 1 or 2 build; add a box with the wand for any build outside it; then `old-nether` in the Nether at an eighth of the radius with `--max-y 127`, so the roof stays open. All are `block` until Homecoming and `off` after it. Leave at least 2,000 blocks between the circle's edge and the new spawn.
- [ ] Add the shared waypoints (hub, megaprojects) with `/season marker add`.
- [ ] Tell everyone to register their pets with `/pet add` and take chests off pack animals.

**1 week before**

- [ ] After the group's end vote, `/season schedule end <time>` at least a week out, for the live event. Reminders start.
- [ ] The decorating window opens 7 days before the planned end. Everyone gets a random cell; swaps by agreement.
- [ ] Move the original dragon egg from Harryz101's ender chest onto the museum's first egg plinth with `/museum add`.

**2 days before**

- [ ] Rehearse on a copy of the live world, with Mineflayer bots joining it in offline mode: `/season end`, Intermission, `/season launch`, pet travel, a forced Homecoming, a refused entry at the old-world edge, building in an old base after Homecoming, a vault withdrawal. Read the audit log afterwards.

**The day before**

- [ ] Full backup.
- [ ] Run `/season end --dry-run` on the live server and fix anything it reports.

**Rollover (the live event)**

- [ ] Everyone online at the agreed time. `/season end`: countdown, everyone is archived and wakes up in their cell, with 15 minutes to arrange it before the cells lock.
- [ ] Intermission: look around, announce the awards and firsts.
- [ ] Press the launch button. Everyone, with their pets, arrives at the new spawn.
- [ ] Show the new area on BlueMap, check `/season status` for pending players and pets, post on Discord.
- [ ] Put a link back to the Hall at the new spawn (`/hof link add <id> hall`), and a link to the new spawn in the hub (`/hof link add <id> season 3`).
- [ ] After upgrading to the release with M8: read the startup line and `/hof link upgrade report`, click each link in the hub and at each spawn once, put `both` back (`/hof link trigger kind <id> 1 both`) on any meant to be walked onto, then `/hof link upgrade done`. Record Seasons 1 and 2's spawns with `/season spawn record` and make two-way links to them (`/hof link add hof-s1 from looked to season 1 --two-way`).

**Homecoming (15 minutes after the dragon)**

- [ ] Set it once: `/season zone until homecoming dragon 15m`. When the season's dragon dies everyone hears "Homecoming in 15 minutes!" and sees a bar; then everything opens: build anywhere, old bases and megaprojects included, and vaults become withdraw-only. `/season unlock homecoming --now` has it at once.

**Before Season 4**

- [ ] Note the furthest block from 0,0 in `/season status`, and pick Season 4's candidates in a different unexplored direction, still within 24,000 blocks so strongholds are in reach.

## Milestones and open decisions

Season 3 needs M0 to M3. The rest can follow during the season. Each milestone is done when its acceptance scenarios pass on every supported version.

1. **M0 Skeleton.** Repository bootstrap with the flake, AGENTS.md and the build and release workflows (see Development environment and repository), Gradle build, `paper-plugin.yml`, the ports wired to `seasons-adapter-paper`, run-paper, the CI harness with Mineflayer bots, the NBT neutrality test. Done when CI runs an empty scenario on every supported version.
2. **M1 Core rollover.** Season state and journal, planned end and reminders, manual end and countdown, archiving with advancements, furthest-block tracking, figure displays, archive view, teleports and login catch-up, launch, random cell assignment and swaps, cell tagging by command, legacy import, config and commands. Scenarios A1 to A15, A20, A21, A40, A46, A47, A50, A51.
3. **M2 Hall protection.** Sealing, walk-in cells, cell containers and the lock, `/hof` visits with return safety, deny-by-default rules, reconciliation, tripwire, audit log. Scenarios A22 to A29, A44.
4. **M3 Old world.** Zones with block, no-build and announce modes, Homecoming, the ender vault, pets and their travel, BlueMap areas and spawn candidates. Scenarios A16 to A19, A30 to A36, A41, A45.
5. **M4 Season extras.** Dragon egg to the slayer with fanfare, the egg wall, season cards with full stats, awards, season firsts, the museum, curation, Discord webhooks. Scenarios A37 to A39, A42. Can ship mid-season, ideally before anyone kills the dragon.
6. **M5 Cell tooling.** Wand, templates and stamping. Until this ships, cells are tagged by command.
7. **Post-M5: hub, links and decoration.** The hub and Hall spawn, leaving freely, links, doorway gates that shut only on purpose, decoration by builders, `/hof hall check`. Scenarios A52 to A59; A4, A6, A23 and A41 widened.
8. **Post-M5: setting up the Hall.** The bed rule as a setting and the admin conveniences, roaming during the Intermission, positions typed or relative everywhere, tab completion, help and next steps, list, show, change and remove for everything, admin teleports, wand modes and outlines, fixing and undoing cell edits, rows of cells, plaque size, areas for entries, exits and links, gates over decoration, legacy galleries, armour stands in cells, `/season reset`. Scenarios A60 to A76; A26, A41, A53, A54, A55, A58 widened.
9. **M6 Public release.** Full suite, CI across supported versions, performance scenario A43, generated config docs, Hangar and Modrinth listings.
10. **M7 Seasons Web.** The web server and API, device-code login, the connect page on the public site, the dashboard with the embedded BlueMap, profiles and second-screen mode. Scenarios A48, A49.
11. **M8 Reliable links.** Links from any source to any destination, click-only by default, two-way pairs, named points, past seasons' spawns, access by permission and condition, command blocks, link signs, floating text, the link editor, styled text, the wand anywhere, nudging boxes, anchor markers and dragging, `/hof <season>` for legacy galleries, and the upgrade of 1.2's links. Scenarios A77 to A95; A54, A58, A63, A64, A68 widened.
12. **M9 Design overhaul.** One design system for the public site, the docs and the dashboard; full public docs; finding a dashboard from the game address; rich previews; customisable layouts (plan in `docs/plans/m9-design-overhaul.md`). Released as 1.4.0.
13. **M10 Rich dashboard and web operations** (plan in `docs/plans/m10-rich-dashboard.md`, for 1.5.0). The biome explorer and checklists for multi-step advancements, the firsts board, goals kept in the browser, history charts, a map that fills its card, scrollable widgets, finer admin permissions, `/web reload`, `/web check` and `/web upgrade`, and DNS and hosting guides that start without Cloudflare.
14. **M11 Setup wizard, zone tools, Hall and museum fixes** (plan in `docs/plans/m11-setup-and-hall.md`, for 1.6.0, with the Hall fixes first in 1.4.1). A Setup phase with a wizard, checkpoints and rollback, presets, and safe import of past seasons. Polygon zones, union and difference zones, zone groups, drafts and drawing tools. A configurable interaction policy and item exchange in the Hall, protected cell shells, placeholder figures for late returners, `/hof why`, owner-placed figures and anchors, and text that doesn't clip. Museums by command, with `/museum` to visit them. A practice world. Released as 1.6.0; drawing zones on the dashboard's map moved to M15.
15. **Between M11 and M12: 1.7.0 and 1.8.0.** Unlock countdowns, Homecoming after the dragon, End events, past seasons' firsts and the egg-flag fix (1.7.0); what's coming in game and on the dashboard, decorating at Homecoming, ranked cells and the Hall map (1.8.0).
16. **What's next** (outline in `docs/plans/roadmap.md`, reordered 2026-12-05). **1.8.1**: ops pass any link's `when`, and every Dependabot PR resolved (`docs/plans/patch-1.8.1-link-ops.md`). **M12** (1.9.0, `docs/plans/m12-recaps-and-history.md`): season summaries kept for good, recaps in game and on the dashboard, history across seasons, a player's data, Seasons bundles and yearbooks; scenarios A132 to A134. **M13** (1.10.0, `docs/plans/m13-votes-and-season-picker.md`): the season picker, a seed-safe shared map for choosing the next spawn, with previews, versions per season and pruning candidates' land nobody chose; votes, scheduled announcements, an events calendar and notifications; scenarios A115 to A123. **M14**: the live Hall, with live galleries, cells that move and live displays (`docs/plans/m14-live-hall.md`). **M15** (1.12.0, `docs/plans/m15-reach.md`): M14's dashboard part and review findings, then reach: PlaceholderAPI, LuckPerms contexts, squaremap and Pl3xMap, translations, `SeasonEnded`, and advice beside WorldGuard and CoreProtect; scenarios A143 to A149. **M16**: the admin web console, with the link manager and zone drawing on BlueMap (`docs/plans/m16-admin-web-console.md`). **M17**: platforms. **M18** (long term): worlds, moving to a new world with the Hall and everyone's history, realms, data apart from worlds, and an optional SeasonsMultiverse (`docs/plans/m18-worlds.md`).
17. **Later: Seasons Adapters.** Fabric, then NeoForge, when a real server asks, each passing the same scenario suite. Bedrock players through Geyser if TheRanch wants them, after checking how mannequins and the archive view look to them.

**Open decisions**

- [ ] Answers from the other five players may still change the award list.

## Decision log

Player feedback so far. Q numbers refer to the questionnaire.

| Decision | Source |
| --- | --- |
| The season ends by group vote, with at least a week's notice, by hand at a live event | Taran Gross, Q1 to Q4 |
| Advancements are archived and reset every season; the plaque shows the count | Taran, Q10 |
| Tamed pets can be registered to travel with their owner at launch; pack animals without chests only | Taran, Q12 (travel at launch rather than summoning); limit of 5, Peter |
| Spawn 16,000 to 23,000 blocks out in unexplored land, not a million, so strongholds and the End stay reachable | Taran, Q15 and Q30 |
| The spawn is chosen by a group vote on BlueMap previews | Taran, Q16 |
| Nothing in the overworld is wiped | Taran, Q17 and Q18 |
| The old world is locked until Homecoming (no entering, building or taking), then the whole world unlocks; no distance limit elsewhere | Peter (Q19 and Q20) |
| The nether roof isn't locked | Peter, Q21 |
| Homecoming when the group votes, for everyone at once | Taran, Q22 and Q23 |
| After Homecoming everything is buildable, old bases included, so Season 1 and 2 megaprojects carry on | Peter, replacing Taran's no-build (Q25) |
| End: only untouched outer islands regenerate | Taran, Q26 |
| The End may be locked for a server-wide opening and unlocked with a countdown, so everyone jumps in together | Peter |
| Homecoming comes 15 minutes after the season's dragon is killed, skippable with `/season unlock homecoming --now` | Peter, replacing Taran's group vote (Q22) for TheRanch |
| Everyone hears who holds the season's dragon egg once it is theirs | Peter |
| The end credits play again every season (`resets.credits: reset`) | Peter |
| Past seasons' dragon slayers can be recorded by command, so their egg plinths fill | Peter |
| Decorating opens with Homecoming at TheRanch, so nobody waits for an end date on a two-week season | Peter |
| Cells are ranked by play time by default, the best nearest the hub; the measure is configurable | Peter |
| The dashboard says what's coming, as the game does, with a banner, toasts and a richer Rules and zones widget; never "no Homecoming planned" when it is automatic | Peter |
| The Hall page shows a map of the whole Hall, each season's plan lies flat with the hub marked, and every selector opens on the season being played | Peter |
| Ops take any link whatever its `when`, unless it is `--strict` | Peter |
| The dragon slayer gets the egg, with a fanfare; the museum has an egg plinth per season | Taran, Q28 and Q29 |
| Old collectibles unlock at Homecoming with everything else | Peter, replacing Taran's answer (Q30) |
| Cells lock at season end; visitors walk in, in adventure mode | Taran, Q34 and Q35 |
| Random cell assignment, swaps by agreement; any play time earns a cell | Taran, Q36 and Q37 |
| Containers allowed as cell decoration, view-only after the lock | Taran, Q38 |
| Safe-return checks for `/hof` | Taran, Q40 |
| Late joiners go straight to the new spawn | Taran, Q43 |
| Peter is the only curator | Taran, Q46 |
| Deaths in the tab list only | Taran, Q48 |
| Full statistics on the season card; firsts for every advancement and listed rare items; furthest-builder award | Taran, Q49 to Q51, and Q20 |
| Personal waypoints in Xaero, server-wide ones on BlueMap; no RLCraft-style waypoints | Taran and Peter, Q53 |
| Live positions on the map, hidden while sneaking or invisible, or with `/bmpc hide` | Taran, Q54 |
| The dashboard embeds BlueMap, with the same visibility rules | Peter, Q57 |
| The map and the dashboard's surface are public (season clock, who's online, event feed, Hall, links); leaderboards and full profiles need a login | Peter; Taran, Q58 |
| The dashboard shows who's online and which area they're in | Taran, Q60 |
| Seasons v1 targets Minecraft 26.3 only; TheRanch runs Paper | Peter |
| PolyForm Noncommercial 1.0.0 licence for Seasons, Seasons Web and seasons-api, so nobody else can sell it | Peter |
| The first automated rollover archives Season 2 into a new hallway 2; Season 1's cells are imported | Peter |
| 15 minutes of decorating after archiving, before cells lock | Peter |
| Every kind of bed counts for /hof, straw beds included | Peter |
| Rare items are archived; a curator moving one to the museum is the rare exception | Peter |
| play.petepeterepeat.com with an SRV record; public BlueMap at map.petepeterepeat.com; no extra ports | Peter |
| bStats metrics on; no Bedrock support in v1 | Peter |
| The dashboard is at seasons.petepeterepeat.com | Peter |
| Season 1's hand-built cells convert with /hof import: one archive page per chest, the head's skin on the mannequin, every item checked and undoable | Peter |
| Hall of Fame archives stay view-only forever, even after Homecoming | Peter |
| Development on the MacBook with Homebrew and IntelliJ IDEA Ultimate | Peter |
| The Hall is a hub plus wings: the hub holds the Hall spawn, where plain `/hof` always lands, and at TheRanch the Hall spawn is the world spawn | Peter |
| The Hall is a free place to visit: leaving it by any route just leaves (except during the Intermission), and nobody is teleported into or out of a cell against their will; every restriction that moves or holds players is a setting | Peter |
| Links (buttons, signs, plates) in the hub take players to each season's spawn once that land is open, and a link at each season's spawn leads back to the Hall | Peter |
| Cell bounds are the 7 × 7 × 6 interior above the floor; gates fill the doorway beside it, open unless an admin or the owner shuts them | Peter |
| Decoration outside cells comes from builders (creative mode or bypass) and stays as placed; owners decorate their own cell during the window | Peter |
| At season end everyone still wakes in their own cell; owners can shut their own gate | Peter, on Claude's recommendation |
| The bed rule for `/hof` is a setting, and ops (or a granted group) skip the entry checks | Peter |
| Ops, or a granted group, can leave the Hall during the Intermission, to show spawn candidates on a livestream or add new ones | Peter |
| Setting up the Hall should be easy: help that explains each argument, tab completion everywhere, typed, relative or wand positions, next-step hints, list, show, change and remove for everything, visible outlines, rows of cells at once, and ways to fix a cell tagged in the wrong place | Peter |
| Entries, exits and links can be areas, horizontal or vertical, so doorways and elytra entrances work | Peter |
| Links fire only when clicked unless they are plates or set to fire underfoot; one link can have many triggers and two links can be a pair; links can be made anywhere with the wand, styled, gated by permission and sent from command blocks; existing links upgrade without breaking, and going back to the previous jar still works (M8) | Peter |
| Anchors are shown and dragged with the wand, and any box's faces nudged (M8) | Peter |
| `/hof <season>` visits legacy galleries too (M8) | Peter |
| Gates may take in an archway's decoration and only ever fill or clear their own blocks | Peter |
| Hand-built cells can stay as they are, beside the automated galleries | Peter |
| A server operator can wipe Seasons from a test world, behind two confirmations and typing DELETE | Peter |
| Cells without a figure are dealt with a default layout (every anchor but the gate, the figure central and everything easy to read and reach); cells nobody has owned are cleared first, automatically, with a command to clear any cell and an undo (1.8.2) | Peter |
| While a season is played, owned cells show their owner's figure in their skin with an "in progress" plaque; M14's live figure becomes the default later, skin only staying an option (1.8.2) | Peter |
| Every step that runs by itself can be seen, run again, rewound and finished by hand: `/season decorate status`, `deal`, `undeal` and `redeal` (1.8.2) | Peter |
| `/hof` works from anywhere after Homecoming by default (`hof.entry.anywhere: after-homecoming`) (1.8.2) | Peter |
| Long seasons: the window stays open from Homecoming, players who join later are dealt a cell in final decorating, the week before the end (1.8.4) | Peter |
| The dragon egg goes to the slayer named for its season and slayer, the museum shows a copy from the kill, and a season's egg can be given again by command (1.8.4) | Peter |
| The next spawn is chosen with the season picker: players pin and vote on a shared map, warnings never block, and the winner becomes the spawn only by an admin in game (M13) | Peter |
| Chunkbase isn't used: it needs the seed in the browser. The picker's map is drawn on the server, and the seed never leaves it (M13) | Peter |
| Seasons never upgrades the game. It generates only small, budgeted previews, records their version, and warns when the version changes before launch (M13) | Peter |
| Candidate land nobody chose is pruned, the one exception to "no trimming": only untouched chunks, on an admin's confirmation, at startup before worlds load, journalled, with a backup (M13, 2026-12-05) | Peter |
| Ballots and pins are the dashboard's first writes, a player's own choices; a passed vote offers its command and never runs it (M13) | Peter |
| The live Hall (M14, 2026-12-08): live figures are the default in-progress figure; by default everyone sees a live figure's gear and online status and players who played the season see its inventory, each player turning theirs down; live views and displays honour `/web privacy` and leave alts out | Peter |
| Cells are still dealt when the window opens by default; dealing at first join is a setting (`cells.dealAt`) (M14) | Peter |
| Cells' contents move whole, decoration entities included (`cells.moveEntities`), in journalled transactions that roll back from snapshots; automatic ordering never runs while decorating is open unless `cells.orderWhileOpen` is on (M14) | Peter |
| Reach (M15, 2026-12-08): the owner approved every recommendation. Languages ship as the machinery, English and the pseudo-locale `en_xa`, real ones from the community; a line the server changed in messages.yml is shown as written to everyone; Seasons publishes to every supported map installed; `%seasons_zone%` is off by default; PlaceholderAPI is compiled against and never shipped (ADR 0014), with a licence check alongside the FAQ's wording; squaremap's scenario on every pull request, as each map's | Peter |

## Sources

- [The 26.1 Update](https://papermc.io/news/26-1), PaperMC
- [Minecraft 1.21.9 Pre-Release 1](https://www.minecraft.net/en-us/article/minecraft-1-21-9-pre-release-1) (mannequins), minecraft.net
- [Mannequins](https://kore.ayfri.com/docs/helpers/mannequins), Kore docs
- [DimWorldBorder](https://www.mado-hosting.com/minecraft-mods/dimworldborder) (vanilla per-dimension borders since 1.21.9)
- [Minecraft 26.2 "Chaos Cubed"](https://xgamingserver.com/blog/minecraft-26-2-chaos-cubed-release-date-sulfur-caves-everything-new/), XGamingServer
- [Minecraft biome updates 2026](https://minecraft.how/blog/post/minecraft-biome-updates-2026), minecraft.how
- [Minecraft 26.1](https://patchbot.io/games/minecraft/articles/59-minecraft-261), Patchbot
- [MCA Selector chunk filter](https://github.com/Querz/mcaselector/wiki/Chunk-Filter)
- [Map Link](https://modrinth.com/project/maplink), Modrinth
- [Configurate](https://github.com/SpongePowered/Configurate)
- [Paper plugins](https://docs.papermc.io/paper/dev/getting-started/paper-plugins/) and [project setup](https://docs.papermc.io/paper/dev/project-setup/), Paper docs
- [The future of Paper: hard fork](https://papermc.io/news/the-future-of-paper-hard-fork), PaperMC
- [Bukkit / Spigot global stats](https://test.bstats.org/global/bukkit), bStats
- [The 26.2 Update](https://papermc.io/news/26-2), PaperMC
- [Stronghold](https://wiki.sportskeeda.com/minecraft/stronghold) (ring distances), Sportskeeda Minecraft Wiki
- [Plugin config](https://bluemap.bluecolored.de/wiki/configs/Plugin.html) (hide-sneaking, hide-vanished), BlueMap wiki
- [1MB-MapHide](https://github.com/mrfdev/1MB-MapHide) (a fork of BlueMapPlayerControl, /bmpc), GitHub
- [The 26.3 Update](https://papermc.io/news/26-3), PaperMC
- [BlueMap 5.24](https://hangar.papermc.io/Blue/BlueMap/versions/5.24) (26.3 world support), Hangar
- [Reverse proxy BlueMap](https://bluemap.bluecolored.de/wiki/webserver/ReverseProxy.html), BlueMap wiki
- [Origin Rules](https://developers.cloudflare.com/rules/origin-rules/), Cloudflare docs
- [Import and export records](https://developers.cloudflare.com/dns/manage-dns-records/how-to/import-and-export/), Cloudflare docs
