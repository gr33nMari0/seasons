# M13: votes, events and the season picker (plan)

Status: **proposed**, 2026-12-05. Release 1.10.0. Pillars: 2 (a companion players return to), 1 (effortless operation), 3 (trust: the seed never leaves the server).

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

- **Not Chunkbase.** Chunkbase draws in the browser *from the seed*, so embedding it, or linking to it with the seed, gives the seed away. The picker is our own map.
- **Where the seed comes from.** The plugin reads it from the overworld (`World#getSeed`). An admin can instead set `seed` in `secrets.yml`, which always wins and is never overwritten by detection. That covers a world whose files carry a different seed from the one wanted, and test copies. The seed is treated as a secret:
  - never in a web response, a log line, the audit log, a Discord post, an API view or a crash report;
  - masked by `/season config get`;
  - not readable through the API.
  A test sends every picker endpoint's responses and every log line through a check that the seed (as a decimal number, in hex and in base64) appears nowhere.
- **What the server sends instead:**
  - **Biome tiles:** low-resolution images, one pixel per 64 blocks by default (`picker.resolution`), computed with `RegionAccessor#getComputedBiome`, which reads the generator without generating chunks. Only within the map's bounds, cached, built off the server thread in slices so the server doesn't lag.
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
- **A116.** In two browsers (a phone-sized player view and the presenter view), a player pins a spot near Season 2's spawn and sees "Too close to Season 2's land", then pins a green spot with its stronghold distance. The presenter view shows both pins and the votes live. A moderator starts the vote, two players vote, the moderator closes it, and the winner is shown.
- **A117.** In game, `/season pick` lists the pins, `/season pick vote` counts, and `/season pick accept` makes the winner the spawn candidate and, on confirmation, the next spawn. The season's old-world zone is drafted from the explored land.
- **A118.** A pin far from every stronghold, with "bypass warnings" and a reason, wins. The bypass is audited.
- **A43** is widened with the picker's tile building running during play.

## Spec amendments

- **Season picker:** a social way to choose the next spawn, with warnings, not rules. The winner becomes the spawn only by an admin in game.
- **Secrets:** the seed, detected or set, is a secret and never leaves the server.
- **Seasons Web:** ballots and pins are the first writes. They are a player's own choices, not world changes; the rest stays read-only until M16.
- **Votes:** kinds, quorum and deadlines; a passed vote offers its command and never runs it.
- **Decision log:** Chunkbase isn't used, because it needs the seed in the browser.

## Slices

1. The seed as a secret: detection, the `secrets.yml` override, masking, and the leak test.
2. Votes: the model, in game, on the dashboard, and to Discord.
3. The picker's map data: biome tiles, strongholds and verdicts, off the server thread.
4. The player, presenter and moderator views, and live updates.
5. Accepting a winner: candidate, spawn, drafted zones, and the Chunky and BlueMap offers.
6. The events calendar, scheduled announcements and push.
7. Docs: a "Picking the next season's spawn" guide (it replaces the runbook's manual steps), a "Votes" page, and the presenter's checklist for a stream.
