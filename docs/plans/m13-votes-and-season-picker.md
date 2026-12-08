# M13: votes, events and the season picker (plan)

Status: **built**, 2026-12-08 (approved by the owner on asking for it to be built; proposed 2026-12-05). Release 1.10.0. Pillars: 2 (a companion players return to), 1 (effortless operation), 3 (trust: the seed never leaves the server).

The format runs on group decisions (where the next season starts, when Homecoming comes, when to end), and today they happen in Discord polls, with an admin flying out to check spawn candidates by hand. This milestone brings them into Seasons. Its centrepiece is the **season picker**: choosing the next season's spawn as a social, low-pressure event. It's a shared map, like Chunkbase but seed-safe, that everyone opens on their own phone or laptop while an admin streams it on Discord. Players drop pins, see at once whether a spot is a good start, vote, and the winner becomes the next spawn, with the old land locked behind it.

## 1. The season picker

### The experience

**For players (the player view, on any device):**
- Open the dashboard; when a picker is running, it opens on it, or a banner leads there.
- Pan and zoom a map of the overworld around 0, 0. The map shows:
  - every **past season's spawn and its land**, in red, with each season's name;
  - the **locked old world** (the zones), in red too;
  - **strongholds**, as markers;
  - **good land**, in green: outside every red area, far enough from old spawns, and within reach of a stronghold.
- Tap anywhere to see what's there:
  - the biome;
  - the distance to the nearest stronghold;
  - the distance to the nearest past spawn and to 0, 0;
  - a **verdict**: "Good start", or a warning ("Too close to Season 2's land", "Nearest stronghold 7,200 blocks away: over 5,000"). A warning never stops anyone.
- **Pin** a spot as a candidate, with an optional name ("Cherry valley"), or **vote** for someone else's.
- Watch the pins and votes arrive live from everyone else.

**For the presenter** (an admin or moderator, screen-sharing on a Discord stream):
- A presenter page, `/screen/picker`: large type, dark, made for a stream at 1080p. It shows:
  - the same map with every pin and live vote counts;
  - a **QR code and short link** to join from a phone;
  - a countdown for the current round;
  - who's voting (names only, never where anyone is in game).
- The presenter page has no controls on it, so nothing private appears on the stream. The controls are on a separate **moderator panel**, `/admin/picker`, kept on another screen or a phone.

**For moderators and admins** (the moderator panel):
- Open a picker; set its rounds and timers.
- Open or close pinning; merge pins close together; rename or remove a pin.
- Start the vote: one round, or a shortlist round then a final.
- Extend or end a round; break a tie.
- Mark a pin "bypass warnings" with a reason.
- Choose how votes count: one person one vote, or ranked choice for finals.
- Pick the winner.

**In game, for players who'd rather stay in Minecraft:**
- `/season pick` lists the pins with their verdicts and votes, as clickable chat.
- `/season pick vote <pin>` votes; `/season pick here` pins where they stand, if they're in the overworld.
- `/season pick tp <pin>`, for admins only, to look around a candidate before the vote.

**On Discord:**
- Webhook posts (no bot, as the spec decides): "The season picker is open: join at …", each round's shortlist with a link, and the result.
- Voting from Discord chat would need a bot, which the spec leaves out. A moderator can enter a Discord-chat tally as votes "by moderator", which are marked as such and audited. The usual way is the link, which works on any phone.

### The map: BlueMap, inside the dashboard

The picker's map **is BlueMap**, framed in the Seasons Web dashboard as the map widget already is. BlueMap does the heavy lifting: it renders the world from the world's own chunks, in 3D and as a flat map, with no seed involved. Seasons adds what the picker needs on top and makes it clickable.

**What Seasons draws on BlueMap,** through its API (already used for zones and waypoints), in a `Season picker` marker set shown only while a picker is open:
- past seasons' land and the locked zones, as red areas (`ShapeMarker`);
- good land, as green areas: the ring, minus everything red, minus what's beyond stronghold reach;
- strongholds, as POI markers, rounded and only within the map's bounds;
- every pin, with its name, verdict and live vote count, as a marker that updates as votes come in;
- for land not generated yet, an optional coarse biome overlay, an image Seasons draws on the server (see the seed section) and hands to BlueMap with `WebApp#createImage`.

**Clicking BlueMap, in the dashboard.** BlueMap posts no messages to the page around it, and the dashboard usually serves from another address, so today the dashboard can't tell where someone clicked (reading 396). Seasons fixes that with its own **BlueMap web addon**: a small script and stylesheet it writes into BlueMap's web root and registers with `WebApp#registerScript` and `#registerStyle` at startup. The script:
- listens to BlueMap's own click and hover events, and sends `{x, z}` and the camera's position to the parent page with `postMessage`, to the dashboard's configured address only (`web.yml` `public-url`), never `*`;
- takes messages from that address only: fly to a pin, highlight an area, show a verdict popup in BlueMap's own style;
- does nothing when BlueMap is opened on its own, outside the dashboard, beyond showing the markers.

The dashboard turns a click into "what's here?": it asks Seasons for the verdict (biome, stronghold distance, nearest old spawn), shows it beside the map, and offers **Pin here** and **Vote**. On a phone, a long-press pins.

**Seeing a new area in 3D.** BlueMap draws only land that has been generated. How the picker gets 3D for new land without anyone waiting is in the next section; in short:
- The overview shows red and green areas, strongholds, pins and the coarse biome overlay over BlueMap's flat map, wherever it has land and beyond.
- When a pin is **shortlisted**, Seasons offers moderators to **pre-generate** a small area around it (`picker.preview`, 256 blocks by default) through Chunky if installed, else gently itself, a few chunks a tick. A total budget (`picker.previewBudget`, chunks per picker) keeps the world from growing much.
- BlueMap then renders it, and everyone can fly over the candidate in 3D before the final vote. This is the runbook's "pre-generate a preview around each candidate", done for you.
- Progress shows on the moderator panel and as a "rendering…" badge on the pin.
- Pre-generated land is ordinary generated land, the same as a player flying past would make. It gives nothing about the seed away that the world doesn't already show.

**Streams.** The presenter view frames BlueMap in large type, follows the active pin with a slow fly-over, and switches between 2D and 3D on the moderator's cue.

**Without BlueMap,** the picker falls back to the server-drawn flat map described under the seed section, with the same pins, votes and verdicts.

### 3D where it's cheap, never a wait: the three layers

BlueMap draws only generated land, and the best candidates are usually land nobody has visited. Players love the 3D view, but they shouldn't have to wait for it, and no admin should have to scout spots and run Chunky by hand first. So the picker is built in three layers, each good on its own:

1. **The overview, instant and costing nothing.**
   - From the moment a picker opens, the whole ring is explorable. That covers red and green areas, strongholds, a verdict for any spot, and the coarse biome layer Seasons computes from the generator without generating a chunk.
   - It's drawn over BlueMap's flat map, so the old seasons' land shows in full detail and the new land as coloured biomes.
   - Anyone can pin anywhere, at once.
2. **Suggested spots, in 3D from the start.**
   - Before the picker night, Seasons **suggests** a handful of good starts (`picker.suggestions`, 6 by default) inside the green land, and an admin reviews them on the moderator panel.
   - Suggestions are spread around the ring, each near a stronghold, with different biomes, scored by how varied the land around them is.
   - On one click, **Prepare previews**, Seasons pre-generates a small patch around each (`picker.preview`, 256 blocks) and BlueMap renders it. It can run quietly over a day while the server is quiet (`picker.prepareAt`, or by hand).
   - On the night, the picker opens with those suggestions already flyable in 3D, labelled "Suggested", next to whatever players pin.
   - An admin can drop or add suggestions before preparing.
3. **Shortlisted pins, in 3D automatically.**
   - When a round produces a shortlist, every shortlisted pin without a preview gets one at once, within the budget, with a "rendering…" badge until it's ready.
   - A small patch takes a minute or two on a typical server.
   - The final vote waits for the previews, or a moderator starts it anyway.

**The budget.** `picker.previewBudget` (chunks per picker, about 12 previews by default) caps how much land previews add. The moderator panel shows what's used, and nothing generates beyond it without a moderator raising it.

**Pacing.** Previews go through Chunky when it's installed, with its own throttling; otherwise Seasons generates a few chunks a tick, and pauses while the server's tick time is high. They never block the server, and a restart resumes them.

**If 3D isn't there,** because BlueMap isn't installed, the budget is spent, or a preview is still rendering, the overview is the experience: the same pins, verdicts and votes on a flat map with biomes. Nothing in the picker needs 3D to work.

### Versions and the order of things

Land is generated by the game version running when it's made. Previews and the computed biome layer belong to the version the server runs **at the time**. So a picker run on one version, followed by an upgrade before launch, would start the new season on previews from the old version: without the new version's biomes or structures in those patches.

Seasons **never upgrades the server.** That belongs to the admin and the host. It doesn't regenerate land either. It does remove the land it generated for candidates that weren't chosen (see "Pruning what wasn't chosen"). It makes the right order easy and the wrong one visible:
- **The order, in the checklist.** The next-season steps (the setup wizard's and the docs' runbook) are, in order: back up; upgrade Paper and the plugins, if this season will be on a new version; open the picker; prepare previews; vote; accept.
- **A check when preparing.** "Prepare previews" and the first shortlist preview show the server's version and ask the moderator to confirm it's the version the new season will run on.
- **The version recorded.** Each preview, and each season's launch, keeps the version it was made on.
- **A warning if it changes.** If the server's version differs at launch from the winning spot's preview, `/season launch --dry-run`, `/season status` and the moderator panel warn. Only the preview's patch is the older version; everything else is generated fresh as players explore. The warning says so, and how to trim that patch with MCA Selector if the admin wants. Launch isn't refused.
- **Losing candidates' land is pruned** after the winner is accepted; see the next section.

### Pruning what wasn't chosen

Land generated only to look at a candidate is clutter once the winner is chosen. It sits in the region files and on BlueMap, far out in unexplored land, and it will be from the wrong version if the server upgrades before players get there. TheRanch shows it: before Season 3, admins teleported to two to five candidate areas so they would generate, and those areas are still in the world and on the map.

**What is pruned.** After `/season pick accept`, Seasons offers to remove the land around every candidate that wasn't chosen, chunk by chunk, keeping only chunks that are safe to lose:
- **Previews Seasons generated:** every chunk is recorded as it's generated for a preview, with its region and the version.
- **Past spawn candidates on record:** the areas around candidates added with `/season spawn candidate add` in earlier seasons (`spawnCandidates` in each season's file), within `picker.candidateRadius` (500 blocks, the runbook's preview size). For land generated by hand before Seasons recorded previews, such as Season 3's candidates.
- **An area an admin names:** `/season prune area <x> <z> <radius> --dry-run`, for candidate land Seasons never knew about.

**Kept, whatever the list says:**
- a chunk inside any zone, the Hall, a season's spawn area, or the winning candidate's area;
- a chunk players spent time in: `InhabitedTime` over `picker.pruneInhabited` (5 minutes by default; a preview's chunks have none, and a flying admin's a few seconds);
- a chunk with anything a player made: blocks the world doesn't generate, player-placed block entities, or entities such as boats, armour stands and item frames. These are checked as the End reset tool did, generalised to the overworld's palette;
- a chunk next to one that's kept (a margin of `picker.pruneMargin`, 2 chunks), so nothing is cut off at the edge of something used.

**How it's done safely.** Paper has no API to remove a chunk from a running world, and editing region files while the server has them open would corrupt them. So pruning happens **at the next start, before any world loads**, in Seasons' Paper plugin bootstrap, which runs first:
1. **Plan.** `/season prune candidates --dry-run`, or the moderator panel's **Prune** button, scans the recorded areas off the server thread. It lists what would go and what is kept and why, with counts, and draws both on BlueMap: going in grey, kept in yellow.
2. **Confirm.** An admin confirms in game. Seasons writes the plan to `data/prune.json` (chunk coordinates, with each chunk's hash as last seen) and says it happens at the next restart.
3. **At startup, before worlds load:**
   - Seasons checks each chunk's hash again, and skips any that changed since the plan, such as a player who went there in the meantime;
   - it moves each affected region file to `backups/prune-<time>/` first, then removes the chunks from the region, entities and POI files by clearing their entries;
   - whole region files left empty are moved, not deleted.

   It's journalled (`PRUNE_STARTED`, `PRUNE_DONE`), so a crash part-way finishes or rolls back from the backup at the next start.
4. **After.** Seasons asks BlueMap to update those regions, through its command, so the old tiles go, and reports what was pruned in `/season status` and the audit log. The backup stays until an admin removes it with `/season prune clean`, or for `picker.pruneKeep` (14 days).

**Never automatic.** Pruning always needs an admin's confirmation, its plan is always shown first, and it only ever *removes* land so it generates again when someone goes there. Nothing is ever lost that a player made. `picker.prune: off` turns it off.

### Versions, recorded and backdated

Which version made which land matters for the picker (where the newest biomes and structures can be) and for pruning. So Seasons keeps, for each season:
- `game.versions`: the game versions the server ran during the season, first to last, recorded at launch and at every startup that finds a new version;
- `game.generatedOn`: the version the season's spawn land was generated on, if known;
- each preview's version, as above.

**Backdating.** Seasons before it was installed, or before 1.10.0, are recorded by hand:

```text
/season version set 1 1.21.6 --last --generated unknown
/season version set 2 1.21.10 --generated 1.21.10
/season version show
```

- `--last` marks the version as the last one known; earlier ones are unknown.
- `--generated` takes a version or `unknown`.
- The same goes in each season's file:

  ```yaml
  game:
    versions: ["1.21.6"]
    lastKnown: true
    generatedOn: unknown
  ```

  Then `/season reload`.

**Where it shows:**
- `/season status` and `/season version show`;
- the dashboard's history;
- the picker, where each past season's red area says its versions, such as "Season 1: 1.21.6 or earlier";
- the moderator panel, where a candidate near land from an older version notes that its edge may lack the newest biomes.

Recorded versions are never overwritten by detection; detection only appends a new version it sees.


### Rules that keep it easy

- **Not restrictive.** Warnings explain; they never block a pin or a vote. An admin can bypass any warning when choosing the winner, and the reason is audited.
- **Settings** (`picker:` in `config.yml`, all optional):
  - `strongholdReach: 5000`: green land is within this many blocks of a stronghold;
  - `oldSeasonMargin: 2000`: how far from past seasons' land;
  - `ring: [16000, 24000]`: how far from 0, 0 green land lies, TheRanch's spec choice;
  - `seasonRadius`: how far each past spawn's land is drawn when no zone covers it;
  - `who`: who may pin and vote, `players` (logged in), `played` (played a past or this season), or a permission.
- **Fair:**
  - one vote per player per round, changeable until the round ends;
  - alts vote through their main account;
  - pins per player limited (3 by default);
  - rate limits on every action.
- **Ties** go to a runoff, or the moderator breaks them, and it's audited.

### What happens when a spot wins

The point is that the new season is ready with almost no effort:
1. The winning pin becomes the next season's **spawn candidate** and, on an admin's confirmation in game, **its spawn**: one click in chat (`/season pick accept`), so in game stays the authority (the spec's rule, until M16).
2. **The old land is locked for you.** Seasons drafts the old-world zones for the season about to end, from the land explored (M11's zone suggest), and shows them on the picker's map and on BlueMap as drafts to confirm. Nothing is forgotten when the rollover comes.
3. **Feasibility, before launch:**
   - the nearest stronghold's distance and direction, recorded with the spawn;
   - a check that the spawn is outside every zone (already enforced);
   - with Chunky installed, an offer to pre-generate around it (the runbook's step), with progress in the moderator panel;
   - with BlueMap, a preview map of the area.
4. The result goes to Discord, the dashboard's banner, and `/season status`.

### The seed never leaves the server

Players must never learn the seed: with it, every structure and ore is a lookup away. So the map is drawn **server-side**, from what the server computes, and **no seed-based tool runs in the browser**.

- **Not Chunkbase.** Chunkbase draws in the browser *from the seed*, so embedding it, or linking to it with the seed, gives the seed away. The picker uses BlueMap, which draws from generated chunks, and Seasons' own overlays.
- **Where the seed comes from.** The plugin reads it from the overworld (`World#getSeed`). An admin can instead set `seed` in `secrets.yml`, which always wins and is never overwritten by detection. That covers a world whose files carry a different seed from the one wanted, and test copies. The seed is treated as a secret:
  - never in a web response, a log line, the audit log, a Discord post, an API view or a crash report;
  - masked by `/season config get`;
  - not readable through the API.
  A test sends every picker endpoint's responses and every log line through a check that the seed (as a decimal number, in hex and in base64) appears nowhere.
- **What Seasons computes on the server,** for the overlays on BlueMap, and for the fallback map without it:
  - **Biome tiles:** low-resolution images, one pixel per 64 blocks by default (`picker.resolution`), computed with `RegionAccessor#getComputedBiome`, which reads the generator without generating chunks. Only within the map's bounds, cached, built off the server thread in slices so the server doesn't lag. With BlueMap they're one image overlay; without it they're the map.
  - **Strongholds:** from `World#locateNearestStructure` with `Structure.STRONGHOLD`, which doesn't generate land. Only those within the map's bounds, rounded to 16 blocks.
  - **Verdicts and distances** for a tapped spot, worked out on the server.
- **What's still revealed, honestly.** Any map of biomes and structures tells a determined player something about the seed: enough samples can narrow a seed down. The defaults keep that hard:
  - coarse biome tiles;
  - only the map's area;
  - strongholds rounded;
  - players only (not the public), and only while a picker is open.

  An admin can go further with `picker.biomes: off`, which shows only the red and green areas and strongholds, or `picker.strongholds: nearest-only`. The docs say plainly what each choice reveals.

## 2. Votes

The picker is one kind of vote. The same machinery serves the rest, as the roadmap planned.

- `/season vote` kinds: `end` (on dates), `homecoming`, `spawn` (the picker), and `custom`. Each has a quorum, a deadline, and anonymous or open ballots.
- Players vote in game, or on the dashboard (logged in). Results show live in the banner and a votes widget, and go to Discord.
- **A passed vote offers its command to an admin; it never runs it.** "The group chose 2026-12-20 19:00: `/season schedule end …`", one click to run. This keeps the spec's manual end.

## 3. Events and notifications

- An **events calendar** in `web.yml` (the picker night, the rollover, a build contest), on the dashboard, with an `.ics` feed and in-game reminders.
- **Scheduled announcements:** the reminder system generalised to any message.
- **Notifications:** the dashboard as an installable PWA with opt-in Web Push, built on 1.8.0's what's-coming model and events. "The season picker is open", "Vote closes in 10 minutes", "Homecoming!". VAPID keys go in `secrets.yml`, and push signing uses the JDK only (an ADR is needed).
- **Discord:** vote and picker posts with results, and optional Discord login for the dashboard.

## API and web

- **Seasons API 1.10:**
  - the picker's state: pins, votes, rounds, verdicts, never the seed;
  - biome tiles and strongholds within bounds;
  - votes and their results;
  - events `PickerOpened`, `PinAdded`, `VoteCast` (counts only) and `VoteClosed`.
- **BlueMap:** the `Season picker` marker set, the web addon script and style (versioned, written to BlueMap's web root, re-registered if BlueMap reloads), and a documented message format between the addon and the dashboard, tested from both sides.
- **Web:**
  - the player view `/pick`, the presenter view `/screen/picker` and the moderator panel `/admin/picker` (grant `seasons.web.admin.picker`, and `seasons.picker.moderate` for moderators who aren't admins);
  - live updates over the event stream;
  - tiles served with caching;
  - a QR code drawn in the browser, with no third-party service.
- **The first web writes, kept narrow.** Pins and ballots are the dashboard's first writes. They are a player's own choices, not world changes:
  - logged-in players only;
  - CSRF tokens on every write;
  - rate limits on every action;
  - an audit entry for each.

  Nothing a player does on the web changes the world. Choosing the winner and setting the spawn stay in game, so this needs the spec's read-only rule amended for ballots only. M16 opens the rest.

## Acceptance scenarios

- **A115.** With a seed set in `secrets.yml`, the picker opens and every picker response, log line and Discord post is checked: the seed appears in none, in any encoding. Detection never overwrites the set seed.
- **A119.** With BlueMap, clicking the map in the dashboard shows the spot's verdict. A message from any other address is ignored, and the addon posts only to the dashboard's address. Shortlisting a pin pre-generates and renders its preview within the budget, and the presenter view flies over it in 3D.
- **A116.** In two browsers (a phone-sized player view and the presenter view), a player pins a spot near Season 2's spawn and sees "Too close to Season 2's land", then pins a green spot with its stronghold distance. The presenter view shows both pins and the votes live. A moderator starts the vote, two players vote, the moderator closes it, and the winner is shown.
- **A117.** In game, `/season pick` lists the pins, `/season pick vote` counts, and `/season pick accept` makes the winner the spawn candidate and, on confirmation, the next spawn. The season's old-world zone is drafted from the explored land.
- **A118.** A pin far from every stronghold, with "bypass warnings" and a reason, wins. The bypass is audited.
- **A120.** With no previews prepared, a player pins and gets a verdict anywhere in the ring at once, on the overview. Prepared suggestions are flyable in 3D when the picker opens. A shortlisted pin gets its preview within the budget. With the budget spent, it stays on the overview and says why.
- **A122.** After a winner is accepted, `/season prune candidates --dry-run` lists two losing previews' chunks to remove and keeps a chunk a player built in, and its neighbours. On confirmation and a restart, the chunks are gone from the region, entities and POI files, the build remains, BlueMap no longer shows them, and the backup holds the originals. A chunk a player visited between the plan and the restart is skipped. A crash part-way through, at the next start, leaves the world as the plan or as the backup, never half.
- **A123.** `/season version set 1 1.21.6 --last --generated unknown` and `set 2 1.21.10 --generated 1.21.10` show in `/season version show` and on the picker's red areas. A startup on a new version appends it to the season being played, and never changes Seasons 1 and 2.
- **A121.** Previews are prepared on one version, and the scenario server then reports a different version. `/season launch --dry-run` and the moderator panel warn about the winning preview's version, and launch still goes ahead.
- **A43** is widened with the picker's tile building running during play.

## Spec amendments

- **Season picker:** a social way to choose the next spawn, with warnings, not rules. The winner becomes the spawn only by an admin in game.
- **Secrets:** the seed, detected or set, is a secret and never leaves the server.
- **Seasons Web:** ballots and pins are the first writes. They are a player's own choices, not world changes; the rest stays read-only until M16.
- **Votes:** kinds, quorum and deadlines; a passed vote offers its command and never runs it.
- **Decision log:** Chunkbase isn't used, because it needs the seed in the browser.
- **Decision log:** Seasons never upgrades the game. It generates only small, budgeted previews, records their version, and warns when the version changes before launch.
- **Out of scope, amended:** "Trimming or regenerating chunks" stays out of scope, except that Seasons prunes candidate land nobody chose. That covers its own previews, past candidates on record, and areas an admin names. Only untouched chunks, only on an admin's confirmation, only at startup before worlds load, journalled, with a backup. The owner asked for this (2026-12-05), and the decision log records it.
- **Season files:** `game.versions`, `game.lastKnown` and `game.generatedOn`, and `/season version`.

## Slices

1. The seed as a secret: detection, the `secrets.yml` override, masking, and the leak test.
2. Votes: the model, in game, on the dashboard, and to Discord.
3. The picker's map data: biome tiles, strongholds and verdicts, off the server thread.
4. The BlueMap layer: the marker set, and the web addon with its message bridge.
5. Previews: suggestions, preparing, shortlist previews, the budget, pacing and resuming.
6. Versions: recorded at launch and startup, backdated by command and file, shown everywhere.
7. Pruning: the plan and its dry run, the bootstrap step before worlds load, the journal and backup, BlueMap's update, and past candidates' areas.
8. The player, presenter and moderator views, and live updates.
9. Accepting a winner: candidate, spawn and drafted zones.
10. The events calendar, scheduled announcements and push.
11. Docs: a "Picking the next season's spawn" guide (it replaces the runbook's manual steps), a "Votes" page, and the presenter's checklist for a stream.
