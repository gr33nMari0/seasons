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

**Queries:** `version()`, `apiVersion()`, `currentSeason()`, `season()`, `online()`, `isOnline(uuid)`, `profile(uuid)`, `gallery(season)`, `archive(season, uuid)`, `leaderboards(season)`, `waypoints()`, `seasons()`, `museum()`, `pending()`, `audit(count)`, since 1.4 `playerId(name)`, and since 1.5 `audit(query)`, `catalogue()` (the server's advancements, biomes and first items), `advancements(uuid)`, `allAdvancements()`, `firsts(season)` and `hallPlan(season)`. Those that read files return a `CompletableFuture`.

**Events** (`subscribe(listener)`): `PlayerJoined`, `SeasonFirst`, `DragonSlain`, `ZoneEntered`, `PhaseChanged`, `HomecomingStarted`, `PlayerArchived`.

## The Web API

Seasons Web serves a read-only JSON API under `/api/v1`, versioned, on your dashboard's address. Each endpoint answers by its [visibility](/docs/owners/seasons-web/#who-sees-what) for the viewer.

| Endpoint | Access | Returns |
| --- | --- | --- |
| `GET /.well-known/seasons.json` | Public | The instance: name, versions, features, login methods, game addresses |
| `POST /api/v1/auth/device`, `GET /api/v1/auth/poll` | Public, rate-limited | A device code; the session once linked |
| `GET /api/v1/season` | Public | Phase, stage, dates, countdowns |
| `GET /api/v1/seasons` | By visibility | Season history |
| `GET /api/v1/players/online` | By visibility | Who's online, their dimension and area, never coordinates |
| `GET /api/v1/players/{uuid}` | Own profile, plus public fields of others | Profile, seasons, cards, awards |
| `GET /api/v1/hall/{season}`, `/hall/{season}/{uuid}` | By visibility | A gallery, and archive contents as text |
| `GET /api/v1/museum` | By visibility | The museum |
| `GET /api/v1/leaderboards?season=` | By visibility | Rankings |
| `GET /api/v1/waypoints`, `/api/v1/links` | By visibility | Shared waypoints and links |
| `GET /api/v1/events` | By visibility | A server-sent event stream |
| `GET /api/v1/advancements` | By visibility | The catalogue: each advancement's id, title, parent and criteria; the biomes Adventuring Time needs, and the others |
| `GET /api/v1/advancements/progress` | `progress.counts` | Everyone's counts this season: biomes and advancements, never which |
| `GET /api/v1/players/{uuid}/advancements` | Own, or `progress.counts` | Counts; with `progress.criteria`, or for your own, the criteria awarded |
| `GET /api/v1/firsts?season=` | By visibility | Firsts claimed and up for grabs, with the counts |
| `GET /api/v1/history/online?range=` | By visibility | Players online over the last `24h`, `7d` or `30d`, and by hour of the day (UTC) |
| `GET /api/v1/players/{uuid}/history?range=` | Own, or by `profiles` | Headline stats over time |
| `GET /api/v1/hall/{season}/plan` | By visibility | The floor plan: each wing's size and its cells as tiles, in blocks from the wing's corner |
| `GET /api/v1/dashboard` | Public | The page's settings, text and notices |
| `GET /api/v1/admin/health`, `/admin/pending`, `/admin/audit?before=&kind=&player=&limit=`, `/admin/refused` | Admin | Tick time, TPS, memory and their history; pending players; audit entries, paged and filtered; refused interactions by kind |
| `GET /og/<kind>/<key>-<hash>.png` | Public, when previews are on | A page's preview picture |
| `GET /p/<name>` | Public | A redirect to that player's profile |

Sessions are an HttpOnly, Secure, SameSite=Strict cookie, so tokens never reach JavaScript.
