---
title: API
description: seasons-api for other plugins, and the read-only Web API Seasons Web serves.
art: server
audience: owners
sidebar:
  order: 4
---

## seasons-api, for plugins

Seasons publishes read-only snapshots and events through `seasons-api`, which follows semantic versioning: a change that breaks a plugin using it needs a new major version. Seasons Web is built on it.

Get it from Bukkit's services manager once Seasons has enabled:

```java
RegisteredServiceProvider<SeasonsApi> reg =
    getServer().getServicesManager().getRegistration(SeasonsApi.class);
SeasonsApi seasons = reg.getProvider();
```

Declare Seasons as a dependency in your `paper-plugin.yml`, and check `seasons.apiVersion()` against the range you support.

**Queries:** `version()`, `apiVersion()`, `currentSeason()`, `season()`, `online()`, `isOnline(uuid)`, `profile(uuid)`, `gallery(season)`, `archive(season, uuid)`, `leaderboards(season)`, `waypoints()`, `seasons()`, `museum()`, `pending()`, `audit(count)`, since 1.4 `playerId(name)`, and since 1.5 `audit(query)`, `catalogue()` (the server's advancements, biomes and first items), `advancements(uuid)`, `allAdvancements()`, `firsts(season)` and `hallPlan(season)`, since 1.8 `hallMap()`, since 1.9 `figures()` (every finished season's summary), `recap(uuid, season)` and `setRecapHidden(uuid, hidden)`, and since 1.10 the season picker's `picker(viewer)`, `pickerVerdict(x, z)` and `pickerSurvey()`, a player's `pickerPin`, `pickerUnpin` and `pickerVote`, a moderator's `pickerModerate(uuid, action, arguments)`, `votes(viewer)`, `vote(uuid, id, option)` and `dashboard(url)`, where players open the dashboard. None of them ever hold the seed. Those that read files return a `CompletableFuture`.

Since 1.8, `season()` says what's coming: `upcoming()` lists the season's end, Homecoming, each locked zone and the decorating window, soonest first, each with how it comes (`at`, `countdown`, `dragon`, `players-in-end`, `manual`, `homecoming`, `before-end`, `open` or `none`) and when. Each zone also has its dimension, group, what it becomes once unlocked, and when it `opens()`. Since 1.8.4, `upcoming()` can include `final` (final decorating), and on a server whose late players wait for it, `decorating()` says whether the season is in `free-play` or `final` decorating, and when final decorating starts. A hall plan's wings, and the hub, say where they lie relative to the hub's centre, never where in the world.

**Events** (`subscribe(listener)`): `PlayerJoined`, `SeasonFirst`, `DragonSlain`, `ZoneEntered`, `PhaseChanged`, `HomecomingStarted`, `PlayerArchived`, since 1.8 `ZoneUnlocked`, `CountdownStarted`, `DecoratingOpened` and `EggHeld`, since 1.9 `RecapsReady`, since 1.10 `PickerOpened`, `PinAdded` (never where), `VoteCast` (counts only, never who), `VoteClosed` and `PickerChanged`, and since 1.12 `SeasonEnded`, with each award given and its winners. New events come in minor versions, so give a `switch` over events a `default` branch.

Since 1.12: `liveCells(season)` (each live cell and what its plaque says of its owner: `online`, `away`, `seen` with when, or `none`), `hallDisplays()` (display areas and displays, placed relative to the hub as `hallMap()` places galleries), and a player's own `livePrivacy(uuid)` and `setLivePrivacy(uuid, part, shown)`.

## The Web API

Seasons Web serves a JSON API under `/api/v1`, versioned, on your dashboard's address. It's read-only but for a player's own pins, ballots and notifications, and the picker's moderators' actions (1.10): each a `POST` with a JSON body and the `X-Seasons-CSRF` token the dashboard reads from `/api/v1/dashboard`. Each endpoint answers by its [visibility](/docs/owners/seasons-web/#who-sees-what) for the viewer.

| Endpoint | Access | Returns |
| --- | --- | --- |
| `GET /.well-known/seasons.json` | Public | The instance: name, versions, features, login methods, game addresses |
| `POST /api/v1/auth/device`, `GET /api/v1/auth/poll` | Public, rate-limited | A device code; the session once linked |
| `GET /api/v1/season` | Public | Phase, stage, dates, countdowns, each zone and when it opens, with `next`, what's coming, and on a server with [final decorating](/docs/owners/decorating/#long-seasons-free-play-and-final-decorating), `decorating.stage` (`free-play` or `final`) and `decorating.finalAt` |
| `GET /api/v1/seasons` | By visibility | Season history |
| `GET /api/v1/players/online` | By visibility | Who's online, their dimension and area, never coordinates |
| `GET /api/v1/players/{uuid}` | Own profile, plus public fields of others | Profile, seasons, cards, awards |
| `GET /api/v1/hall/{season}`, `/hall/{season}/{uuid}` | By visibility | A gallery, and archive contents as text |
| `GET /api/v1/museum` | By visibility | The museum |
| `GET /api/v1/leaderboards?season=` | By visibility | Rankings |
| `GET /api/v1/waypoints`, `/api/v1/links` | By visibility | Shared waypoints and links |
| `GET /api/v1/events` | By visibility | A server-sent event stream: `join`, `first`, `dragon`, `zone`, `phase`, `homecoming`, `archived`, and since 1.8 `zone-open`, `countdown`, `decorating` and `egg`, since 1.9 `recaps`, and since 1.10 `picker-open`, `pin`, `picker`, `vote` and `vote-closed`, for those who see `picker` or `votes` |
| `GET /api/v1/advancements` | By visibility | The advancements and their criteria, and the biomes |
| `GET /api/v1/advancements/progress` | By visibility | Everyone's counts this season, never which |
| `GET /api/v1/players/{uuid}/advancements` | Own, or by visibility | Counts, and for your own or with `progress.criteria`, the criteria |
| `GET /api/v1/firsts?season=` | By visibility | Firsts claimed and up for grabs |
| `GET /api/v1/history/online` | By visibility | Players online over a `range` (`24h`, `7d`, `30d`), and by hour |
| `GET /api/v1/players/{uuid}/history` | Own, or by visibility | Headline stats over a `range` |
| `GET /api/v1/hall/{season}/plan` | By visibility | Each wing's floor plan, and where it lies from the hub, never where it is |
| `GET /api/v1/hall/map` | By visibility | The hub and every gallery and museum, relative to the hub |
| `GET /api/v1/figures` | By visibility (`history`; each player's figures by `records`) | Every finished season's summary: dates, the dragon, firsts, awards, totals, and each player's figures and ranks (1.9) |
| `GET /api/v1/players/{uuid}/recap/{season}` | Own, admin, or `recaps` unless private | A recap's cards, the player's figures, and where they sit among the season's players, without names (1.9) |
| `GET /api/v1/players/{uuid}/export` | Own or admin, once an hour | The player's data as a zip (1.9) |
| `GET /yearbook/{season}/` | By visibility (`hall`) | A yearbook written by `/web yearbook` (1.9) |
| `GET /api/v1/picker` | `picker` (players, never public) | While a picker is open: the ring, past land and zones, the land's kinds, strongholds, pins with their verdicts and votes, the round with its counts and who voted, the winner, and your pins left and ballot (1.10) |
| `GET /api/v1/picker/verdict?x=&z=` | `picker` | A spot's biome, nearest stronghold and past spawn, distance from 0, 0, and verdict (1.10) |
| `GET /api/v1/picker/biomes` | `picker` | The coarse biome map, run-length coded rows, with an `ETag` (1.10) |
| `POST /api/v1/picker/pins` (`{x, z, name}`), `/api/v1/picker/pins/{id}/remove`, `/api/v1/picker/ballot` (`{choices}`) | Player, with the token | A pin, taking yours back, a ballot (1.10) |
| `GET /api/v1/picker/status` | Anyone | Whether a picker is open, and the viewer's name if logged in (1.10) |
| `POST /api/v1/auth/map/device`, `/api/v1/auth/map/poll` (`{device}`), `/api/v1/auth/map/logout` | Your map's address only, rate limited | BlueMap's season picker logging in with a `/web link` code: the poll answers `202` until linked, then a picker-only `token` to send as `Authorization: Bearer`, which reaches `/api/v1/picker` and `/api/v1/votes` only (1.10) |
| `POST /api/v1/admin/picker` (`{action, args}`) | `seasons.web.admin.picker` or `seasons.picker.moderate`, with the token | A moderator's action, as `/season pick <action>` takes it (1.10) |
| `GET /api/v1/votes`, `POST /api/v1/votes/{id}` (`{option}`) | `votes`; a ballot as a player with the token | Votes with their counts, and who voted in open ones; a ballot (1.10) |
| `GET /api/v1/calendar`, `/calendar.ics` | `calendar` | The events, and an iCalendar feed (1.10) |
| `GET /api/v1/push`, `POST /api/v1/push/subscribe`, `/api/v1/push/unsubscribe` | Player, with the token | Whether notifications are on and the key to subscribe with; turning this device's on or off (1.10) |
| `GET /api/v1/dashboard` | Public | The page's settings, text and notices; for a player, the CSRF token for writes |
| `GET /api/v1/admin/health` | Admin | Tick time, TPS and memory, with their history |
| `GET /api/v1/admin/pending` | Admin | Players waiting to be archived |
| `GET /api/v1/admin/audit` | Admin | Audit entries, by `limit`, `before`, `kind` and `player` |
| `GET /api/v1/admin/refused` | Admin | Refused interactions, by kind |
| `GET /og/<kind>/<key>-<hash>.png` | Public, when previews are on | A page's preview picture |
| `GET /p/<name>` | Public | A redirect to that player's profile |

Sessions are an HttpOnly, Secure, SameSite=Strict cookie, so tokens never reach JavaScript.
