---
title: Seasons Web
description: "The optional live dashboard served from your own server: install, web.yml, putting it behind a tunnel or proxy, visibility, the second screen and link previews."
art: map
audience: owners
since: 1.2.0
sidebar:
  order: 16
---

Seasons Web is a second, optional plugin that turns your server into a live dashboard for phones, tablets and second monitors: the season clock, who's online and where (never coordinates), the event feed, your map, leaderboards, profiles, the Hall of Fame and the museum, and a second-screen mode for a tablet on a stand. Players lay out their own dashboards, too.

It's **off by default** and **read-only**: admin actions stay in game. It runs on your server, behind your own address; the public site only helps people find it.

## Install

1. Put `SeasonsWeb-<version>.jar` beside `Seasons-<version>.jar` in `plugins/` and restart. It needs Seasons and is released with it.
2. In `plugins/SeasonsWeb/web.yml`, set:

   ```yaml
   enabled: true
   bind: 127.0.0.1:8019                     # change the port if 8019 is taken
   public-url: https://seasons.example.com  # the https address players open
   game-addresses: [play.example.com]       # the address players join with
   name: Example SMP                        # shown on the dashboard and in previews
   ```

3. Put an **HTTPS reverse proxy** or a **tunnel** in front of `127.0.0.1:8019`, at your `public-url`. HTTPS comes from there. Binding beyond localhost without an https `public-url` stops the dashboard from starting. [Addresses and hosting](/docs/hosting/records/) walks through the DNS records and each way to do it, starting with the simplest.
4. Tell it about the proxy, so rate limits see visitors' real addresses:

   ```yaml
   proxy:
     trusted: [127.0.0.1]               # where the tunnel or proxy connects from
     client-ip-header: CF-Connecting-IP # Cloudflare's; X-Forwarded-For for most proxies
   ```

5. Run `/web reload`, then open your `public-url`. Run [`/web check`](/docs/hosting/check-it/) to test the whole setup.
6. Publish the discovery record so players can find the dashboard from the address they play on: see [Let players find your dashboard](/docs/hosting/find-your-dashboard/).

## Logging in

The dashboard shows a one-time code, such as `K7QX-2M`; the player types `/web link K7QX-2M` in game, and that device is logged in as them for 30 days (`sessions.lifetime`). No passwords. `/web sessions` lists their devices and `/web logout [device|all]` ends them. Codes are single-use, expire after 5 minutes and are rate-limited.

## Who sees what

| Level | Who | Sees by default |
| --- | --- | --- |
| Public | Anyone with the address, when `public: true` | What's coming (the banner and its toasts), the season clock, who's online and the area they're in, the event feed, the map, the Hall and museum, history, waypoints, links, the firsts board, the server at a glance, notices |
| Player | Logged in with `/web link` | Everything public, plus leaderboards, full profiles and archived gear as text, the biome explorer, checklists, My goals, My season, others' counts, the season picker and votes |
| Admin | Players with `seasons.web.admin` (nobody by default) | Server health, pending players, the audit log, the setup checklist |

`seasons.web.admin` grants every admin widget. To give someone only part of it, grant its children instead: `seasons.web.admin.checklist` (the setup checklist), `seasons.web.admin.audit` (the audit log), `seasons.web.admin.health` (server health), `seasons.web.admin.players` (players waiting to be archived) or `seasons.web.admin.picker` (the season picker's moderator panel). Its other two children are commands, which ops have by default: `seasons.web.admin.reload` runs `/web reload` and `/web upgrade`, and `seasons.web.admin.setup` runs `/web check`. Neither shows anything on the dashboard.

The audit log scrolls inside its card; **Older entries** loads the page before, as far back as the log goes. Pick a kind of entry, or type a player and press Enter, to ask for only those; the search box narrows what's shown. Above the log, the interactions the Hall and the zones refused lately are counted by kind. Long lists such as the event feed scroll inside their cards too, so the page doesn't run on. With history on, server health also charts TPS and tick time over the last day.

Progress has two fields of its own. `progress.counts` (players by default) is how many biomes and advancements others have; `progress.criteria` (admins by default) is which ones. A player always sees their own, and `/web privacy` hides a player's counts from everyone but admins.

Every widget and field has a visibility setting: `public`, `players`, `admins` or `hidden`.

```yaml
visibility:
  online.region: players
  leaderboards: players
  hall.gear: players
  server-health: admins
```

Players can hide themselves from leaderboards with `/web privacy`.

Recaps and history have two keys of their own, both `players` by default:

- `recaps` is who can see other players' [recaps](/docs/owners/recaps-and-history/). A player always sees their own, and `/web recap private` keeps a player's recaps to themselves and the admins.
- `records` is who can see everyone's figures from finished seasons: records, careers and comparisons. The season totals follow `history`.

## The season picker, votes and events

Three keys arrived with the [season picker](/docs/guides/spawn-picking/) and [votes](/docs/owners/votes/):

- `picker` (players) is the season picker's pages: **/pick** for players, **/screen/picker** for a stream, and **/admin/picker** for moderators, who need `seasons.web.admin.picker` or `seasons.picker.moderate`. It can be `players`, `admins` or `hidden`, never `public`: a map of biomes and strongholds says something about the seed.
- `votes` (players) is the Votes widget, with each vote's counts.
- `calendar` (public) is the Events widget and the `.ics` feed at `/calendar.ics`, from `web.yml`'s `events`.

Pins and ballots are the dashboard's first writes. They are a player's own choices and never change the world: only logged-in players can make them, each carries a token only your dashboard's page can read, they're rate limited, and each goes in Seasons Web's audit log. The moderator panel's actions on pins and rounds work the same way; making the winner the spawn stays in game.

The dashboard installs as an app, and players can turn on notifications per device; with an https `public-url` that's on by default (`push.enabled`). See [Votes, announcements and the calendar](/docs/owners/votes/).

## What's coming

A banner along the top of every page counts down to the next thing coming, such as "The end opens in 1h 42m" or "Homecoming in 12m 40s", with its date. When nothing has a time yet, it says what Homecoming waits for: "Homecoming 15m after the dragon falls". It never says "when an admin opens it". The second screen shows it too, in large type.

When something comes, a toast says so for a few seconds: a zone opening, a countdown starting, Homecoming, decorating opening, the dragon slain, and who holds the egg. They are in the event feed as well.

The **Rules and zones** widget lists each zone in force with where it is (Overworld, Nether or End), what it stops now, what it becomes once unlocked, and when it opens, with a live countdown when it has a time; then when Homecoming comes and when decorating opens. Zones' edges are never shown. The season clock and **Server at a glance** say the same about Homecoming and decorating.

All of it follows what the plugin is set to: see [Unlock conditions](/docs/reference/unlock-conditions/) and [Decorating and cells](/docs/owners/decorating/). The banner and toasts have a visibility setting of their own, `next`, public by default:

```yaml
visibility:
  next: players
```

## The Hall of Fame page

The Hall of Fame page opens on the season being played (in the Intermission, the one that just ended), not a gallery built ahead for the next season; the tabs pick another.

Above them, a **map of the whole Hall** shows the hub and every season's gallery and the museum where they stand relative to one another, north up; each gallery's cells are tiles, and clicking a gallery opens its plan. Each season's **floor plan** is turned to lie flat, its long side left to right with the end nearest the hub on the left, and a **Hub** marker shows which way the hub is. Only positions relative to the hub are sent, never where in the world the Hall is.

## Notices

Pin notices to the dashboard, such as a rollover party or a build contest:

```yaml
notices:
  - { title: "Rollover party", text: "Saturday at 7 pm in the Hall.", until: "2026-12-06" }
```

`until` takes a notice down after a date, or at a time such as `2026-12-06T19:00:00Z`. Leave it out to keep the notice up. `/web reload` applies a change.

## History

Seasons Web keeps its own history for its charts: how many players were online every 5 minutes, with server health, and each online player's headline stats every hour. It goes in small daily files in `<world>/seasons-web/history/`, kept for 90 days. It's counts only, never where anyone was, and deleting the files loses the charts, nothing more.

```yaml
history:
  enabled: true
  keep: 90d
  sample:
    online: 5m
    players: 1h
```

`enabled: false` stops the sampling and hides the charts. A player's history follows `profiles`, and a player hidden with `/web privacy` is left out of what others see.

## Links and the map

```yaml
links:
  - { label: Discord, url: "https://discord.gg/[INVITE]" }
  - { label: Server playlist, url: "https://open.spotify.com/playlist/[ID]", embed: spotify }
  - { label: Map, url: "https://map.example.com", embed: frame }
```

The first link with `embed: frame` is the map widget. If your map refuses to be framed, the widget links to it instead.

Its address is also the one place outside your dashboard that may use the [season picker](/docs/guides/spawn-picking/#picking-inside-bluemap): BlueMap's own page, where players log in with a `/web link` code and pick and vote inside BlueMap. That login reaches the picker and votes only, and only from the map's address.

## Help for your players

The dashboard has a **Help** page and widget with the player guides from these docs, bundled in the plugin so they match your version. Add your own server's rules and links there:

```yaml
help:
  links:
    - { label: Server rules, url: "https://example.com/rules" }
  rules: rules.md   # a Markdown file in plugins/SeasonsWeb/
```

## The second screen

`/screen` is a landscape layout for a tablet on a stand or a spare monitor: large type, always dark, kept up to date and kept awake. Its widgets and their order come from `web.yml`:

```yaml
screens:
  second-screen:
    layout: landscape
    widgets: [season-clock, online, leaderboard, event-feed, map, links]
```

The screen lays the widgets out itself: if you list the `map`, it takes the left half, with up to four widgets beside it, and the rest go three to a row below, filling the screen edge to edge.

Add more screens under other names and open them at `/screen/<name>`. An easier way to design one: arrange a dashboard in the browser, then use **Copy as web.yml** in its edit menu.

## Custom dashboards

Every viewer can make their own dashboards: drag and resize widgets, add and remove them, and keep several. Layouts are kept in that browser. See [The dashboard](/docs/players/dashboard/) in the players' guide. Visibility still applies: a layout can only show what that viewer is allowed to see.

## Link previews

Shared dashboard links unfurl with a title, a description and a picture drawn by Seasons Web: the server's season, phase and who's online; a player's head, seasons and awards; a gallery's figures; the museum's eggs; a recap's headline and best placing, only with `recaps: public` and when its player shares it. Previews only ever show what an anonymous visitor may see: with `profiles: players` (the default) a player's preview names the server and nothing about them, and players hidden with `/web privacy` never get a personal card.

```yaml
previews:
  enabled: true
  skins: true        # draw players' heads from their skins; false uses a plain figure
```

Previews need an https `public-url`, since that's the address the pictures are served from. Short links work too: `https://seasons.example.com/p/Alex` goes to Alex's profile.

## Rate limits and caching

The defaults suit a small community; raise them for a big one:

```yaml
rate-limits:
  requests-per-minute-per-ip: 120
  requests-per-minute-per-account: 240
cache:
  public-max-age: 5s   # how long Cloudflare may cache a public answer
```
