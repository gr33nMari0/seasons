# M12: season recaps, history and export (plan)

Status: **built**, 2026-12-07; the owner approved it the same day with the decisions below. Release 1.9.0. Pillars: 2 (a companion players return to), 3 (trust: exports are a backup of record, and nothing private is shown before its owner allows it). Pillar 1 must not slip: everything here runs by itself at the Intermission, with no new setup step.

A season's end is when players care most about it, and today they get a chat line of firsts, the award announcements and a book on their plaque. This milestone gives each player a recap of their season that they can keep and share, lets everyone look back across every season, and lets players and admins take their data away. The recap shared on Discord is the best word-of-mouth a server, and Seasons, can get.

## What's there to build on

- **Archives** (`data/archives/s<n>/<uuid>.dat`, `ArchiveRecord`): every General-tab statistic as end minus baseline, the furthest block, advancements, honours (firsts and awards). These are complete but heavy: gzipped NBT with whole inventories.
- **Player records** (`PlayerRecord`): play time and first and last day per season.
- **Season state**: firsts (`SeasonFirst`), awards (`SeasonAwards`, with `pending` for late archives), the dragon.
- **Season cards** (`SeasonCard`): the book built from an archive, and its `TRAVEL` sum that `Boards` and `Awards` share.
- **Web history** (`web/.../History.java`): daily files of hourly headline stats, deleted after `history.keep` (90 days).
- **Dashboard**: the profile page with season cards, the `/history` page, preview images (`Previews`, `PreviewCards`, ADR 0011), the share sheet.
- **Gap.** M10's decision (its "Delegated" table) promised "one end-of-season summary per player kept for good" for the recaps. It was never built. Part 1 builds it, and everything else in this plan reads it, not the archives.

## 1. Season summaries (the foundation)

A small, permanent JSON file per season, `data/summaries/s<n>.json`, with one entry per player:

- name at archive time, first and last day played, days played, play time;
- the **headline figures**, the ones the season card highlights: deaths, mob and player kills, distance (the `TRAVEL` sum), diamonds and ancient debris, blocks placed and mined, advancements, furthest block placed, dragon credit;
- the player's **rank** among the season's players for each figure (ties share a rank), and how many were ranked;
- their firsts and awards, and their cell (gallery and cell id);
- `hidden`: whether they were hidden with `/web privacy` when it was written.

And for the season as a whole: dates, length, players, the dragon's day and slayer, firsts claimed, award winners, and totals for each headline figure.

**When it's written.**
- At the Intermission, when `Awards` has counted the archives (`Awards.archived` and `refresh`). The same hook updates it when a late player is archived, so `pending` archives join it when they come in.
- On upgrade, for every past season with archives, once, at the first start. `/season summary rebuild <season>` does it again by hand. Season 1's imported cells (`ImportedCell`) have no statistics: they appear with their cell and honours only, marked "before Seasons".

**Why a separate file.** The web and the history views must never open archive NBT for a page view. Summaries are a few kB per season, written off the main thread from a copy made on it, and they never hold an item. It's journalled like any other data file and backed up in `backups/`.

**Careers and records** are worked out from the summaries in memory at start and when one is written. A player's career is their totals and bests across seasons. Records are the best single-season figure for each headline across all seasons, with who and when. Players hidden at the time are left out of anything others see.

## 2. The recap ("Wrapped")

### What a recap says

A recap is a short sequence of cards picked from the player's summary by fixed rules. It's never invented text, and every card can be traced to a number:

1. **The season in one line.** "Season 3: 41 days, 112 hours, 6 deaths."
2. **Where they placed.** Up to three headline figures where they ranked best, as a share of the server: "You travelled 412 km, 3rd of 14." A figure is shown only if they placed in the top half or it's a personal best. Recaps never say "last place".
3. **Firsts and awards** they earned, with the day they got each.
4. **Against last season.** Up to three figures that changed most since the last season they played, as percentages: "Twice as many diamonds as Season 2".
5. **Personal bests.** Any figure that's their best across all their seasons, and any **server record** they set.
6. **Their cell.** The gallery, cell and a link to it on the Hall page.
7. **The server's season.** Totals: "Together you mined 2,318 diamonds."

The picking rules live in core (`Recaps`), with the words in `messages.yml`, so they're the same in the book, on the dashboard and in the preview image.

### Who sees it

- **Its player sees it first, at the Intermission.** Recaps are **private by default**.
- `/web recap public [season]` and `/web recap private [season]` change it, beside `/web privacy`. The dashboard shows the command with a copy button: it stays read-only, as the spec decides for v1.
- A public recap can be opened by anyone who can see profiles (`visibility.recaps`, default `player`; a server can make it `public`). A player hidden with `/web privacy` can still make their recap public. That's their own choice, made for that recap.
- Admins see every recap, so they can check it's right before players share. Admin access is the existing `seasons.web.admin` rule.
- The server's season card (7) is public to whoever can see the season history.

### In game

- When the Intermission starts, and at a player's first login during it, their recap **opens as a book** (`Players.openBook`, nothing is given). A clickable line says how to open it again and how to share it.
- `/season recap [season] [player]`: their own, any season they played; another player's only if it's public, or for admins.
- **Not an item.** Giving a written book at the Intermission would put an item into inventories that were just archived. That's a risk to the archive, and it would leave a stack of books in every cell. A copy as an item can come later if players ask.
- **A line on the season card** (the plaque's book): "Recap: 3rd furthest travelled · 2 firsts", on its highlights page. The text display plaque is left alone, so `PlaqueFit` is unchanged.

### On the dashboard

- A **recap page**, `/recap/<season>` (your own) and `/recap/<season>/<name>` (a public one). It shows the cards one at a time on a phone and as a grid on a laptop, with the player's head and the season's colours from `design/` tokens. It meets the same accessibility checks as every page (ADR 0012), and when motion is reduced the cards don't animate.
- A **banner** at the Intermission: "Your Season 3 recap is ready."
- **A preview image** for each public recap, `/og/recap/<season>/<name>-<hash>.png`, drawn by `PreviewCards` like the others: the head, the one-line summary and the best placing. A link pasted into Discord unfurls into it. Private recaps have no preview image, and their link shows the generic server card.
- The share sheet offers the link, the image and the text.

### On Discord

One webhook post at the Intermission, after the awards: "Season 3's recaps are ready: open yours at …". It never names a player or a figure, since every recap starts private.

## 3. History views

The `/history` page and the profile grow from summaries:

- **Seasons side by side.** A table of every season: dates, length, players, the dragon's day and slayer, firsts claimed, award winners, and totals. On a phone it's a list of cards. Selecting two seasons compares them figure by figure.
- **Records.** The best single-season figure for each headline, all-time, with holder and season, and the runners-up. Hidden players are left out.
- **A player's career,** on their profile above the season cards: seasons played, totals and bests, a small chart of each headline across seasons (`charts.mjs`), every first and award, and their cells. The same visibility as profiles.
- **In game:** `/season history` (seasons side by side, short) and `/season records`, as clickable chat.

## 4. Export

### A player's own data

- From the dashboard, logged in, your own only: **Download my data** gives a zip with:
  - `seasons.json`: their record, summaries, careers, honours, and archives as structured text (items with names, counts, enchantments and trims, as the archive view shows them);
  - `seasons.txt`, the same in plain words;
  - their recaps.
- Raw item bytes are not included: a player's export is for reading, not for restoring.
- `GET /api/v1/players/{uuid}/export`. Own, or admins. Rate-limited to one an hour per player, and audited.

### An admin's backup of record

- `/season export <season|all> [--out <dir>]` writes a **Seasons bundle**: a zip in `plugins/Seasons/exports/` with:
  - a `manifest.json`: format version, the plugin's version, the game version and DataVersion, the seasons included, and a SHA-256 for every file;
  - records, summaries, season state, galleries, the hall and museum definitions with positions relative to the hub, and the archives and vaults **as they are on disk**.
- `/season export verify <file>` checks the checksums.
- This is the first half of M18's bundle. Importing, and signing, wait for M18. Until then a bundle restores only by hand, as the docs explain.
- A bundle holds no world data. It's written off the main thread from files that are closed and journalled, during a pause in archive writes (the same lock `Archiver` takes). It's audited, and it needs `seasons.admin.export`.
- **Nothing in a bundle is ever an item in the world.** Exporting reads files and changes nothing.

### The yearbook

- `/season yearbook <season> [--out <dir>]` writes a **static site** of a finished season to `plugins/Seasons/exports/yearbook-s<n>/`, and the same zipped. It works when opened straight from disk or hosted anywhere, with no server, no script that calls home, and nothing loaded from another site: fonts and tokens are copied from `design/`.
- **Pages:**
  - the season's page: dates, the story in firsts, awards, totals;
  - the Hall: the floor plan and each cell with its owner, card and gear as text;
  - the museum's plinths for the season;
  - one page per player.
- **Privacy:**
  - A player's page has their season card's figures only if their recap is public, or with `--all-figures`, which an admin runs knowing the yearbook may be shared.
  - Players hidden with `/web privacy` appear by name in their cell and nowhere else.
  - The yearbook is built only from what the public Hall browser already shows, plus public recaps.
- Seasons Web can also serve it at `/yearbook/<n>/`, under the Hall's visibility, so a server can link it from Discord.
- **Generic by default:** the yearbook carries the server's name and links from its own `web.yml`, never anything on the public site.

## API and web

New endpoints, all read-only:

| Endpoint | Access | Returns |
| --- | --- | --- |
| `GET /api/v1/seasons/compare?a=&b=` | `history` | Two seasons' summaries, figure by figure |
| `GET /api/v1/records` | `records` (new, default `player`) | All-time records and runners-up |
| `GET /api/v1/players/{uuid}/career` | As profiles | Totals, bests, per-season figures |
| `GET /api/v1/players/{uuid}/recap/{season}` | Own, admin, or public and `recaps` | The recap's cards |
| `GET /api/v1/players/{uuid}/export` | Own or admin, rate-limited | The player's zip |
| `GET /og/recap/<season>/<name>-<hash>.png` | Public recaps only | The preview image |
| `GET /yearbook/<n>/...` | `hall` | A yearbook, when one has been written |

`GET /api/v1/seasons` gains each season's totals and dragon from its summary. Seasons API gains `summary(season)`, `career(player)` and `recap(player, season)`, and a `RecapShared` event when a player makes a recap public.

`web.yml` gains `visibility.recaps`, `visibility.records` and `visibility.careers`. `config.yml` gains `recap.enabled` (true), `recap.openAtIntermission` (true) and `export.dir`. `ConfigUpgrade` fills these in, and every key is in the generated reference.

## Acceptance scenarios

| Id | Scenario |
| --- | --- |
| A104 | A season ends: summaries are written once awards are counted. A late player archived later joins the summary, the records and their recap. |
| A105 | At the Intermission the recap opens as a book. No item is added. `/season recap` opens it again. Another player is refused until `/web recap public`, then sees it. |
| A106 | The recap page in a browser: your own, refused for another player while private, open once public. The preview image exists only once it's public. The accessibility checks pass, and the page works with reduced motion. |
| A107 | An upgrade on a server with two past seasons builds their summaries at start. Season 1's imported cells show "before Seasons". |
| A108 | The history page: seasons side by side, records without hidden players, and a career with a chart. |
| A109 | **Download my data** gives your own zip. Another player's is refused, and so is a second download within the hour. The download is in the audit log. |
| A110 | `/season export 3` writes a bundle that `verify` accepts. A changed byte fails verification. Archive writes wait while it runs, and nothing in the world changes. |
| A111 | `/season yearbook 3` writes a site with no external URL, no request off the page when opened from disk, and no figures for a private recap. A hidden player appears by name only. |

Unit tests:
- `SummariesTest`: ranks and ties, late archives, the upgrade, imported cells.
- `RecapsTest`: every rule, never "last", and personal bests against an earlier season.
- `CareersTest`, `ExportTest` (manifest, checksums, the lock) and `YearbookTest` (privacy and no external links).
- `VisibilityTest` for the new keys, and JS tests for the recap page and the history views.

## Spec amendments (applied when the owner approves this plan)

- **Data layout:** `data/summaries/s<n>.json`, and `exports/` in `plugins/Seasons/`.
- **Stats, season cards and awards:** season summaries; the recap and its rules; the recap line on the season card.
- **Season lifecycle, the Intermission row:** the recap opens, and the Discord post.
- **Web companion:** recap, records and career widgets; the `recaps`, `records` and `careers` visibility keys; `/web recap public|private`; the new API rows.
- **Commands and permissions:** `/season recap|history|records|summary rebuild|export|yearbook`, and `seasons.admin.export`.
- **A new section, "Export":** the player zip, the bundle and its manifest format v1, and the yearbook and its privacy rules.

No new dependency. Zip and SHA-256 come from the JDK. The yearbook is rendered by templates in the web module's resources, with no new library.

## Slices

Each is a pull request into main, in order, with the docs and references in the same pull request:

1. **`m12-summaries`:** summaries, the upgrade, careers and records in core. Seasons API's `summary` and `career`. A104, A107.
2. **`m12-recap`:**
   - `Recaps`, the book at the Intermission, and `/season recap` and `/web recap`;
   - the card line, the recap page and its preview image;
   - the banner and the Discord post.
   - A105, A106.
3. **`m12-history`:** the history page, records, careers on profiles, and `/season history|records`. A108.
4. **`m12-export`:** the player's zip, the bundle with `verify`, and the yearbook. A109, A110, A111.

Release 1.9.0 when all four are in. Slice 1 alone is worth shipping as a 1.8.x if a season ends before slice 2 is ready: summaries written at the Intermission are what the recaps read later, whenever they come.

## Decisions (owner, 2026-12-07)

| Topic | Decided |
| --- | --- |
| Recap privacy | **Shared with logged-in players unless the player opts out** with `/web recap private`. This replaces "private by default" above |
| The recap in game | A book that opens, never an item |
| Yearbook figures | **Every player's**, unless they keep their recaps private or hide with `/web privacy`; no `--all-figures` flag |
| Player export | Readable text and data, no raw item bytes (Claude's call, reading 451) |
| Bundle import | Waits for M18 (Claude's call) |

Also changed while building: the scenarios are A132 to A134 (A104 to A131 were taken by 1.8.1 to 1.8.4); careers, records and comparisons are worked out in the browser from `GET /api/v1/figures`, with no `career` endpoint; and the yearbook is written by `/web yearbook` in Seasons Web, which holds the design files it copies.
