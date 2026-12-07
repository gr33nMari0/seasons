# Seasons

![Seasons: every season ends. Its legends stay in the Hall of Fame.](docs/images/banner.png)

[![Hangar downloads](https://img.shields.io/hangar/dt/SeasonsMC?label=Hangar&style=flat)](https://hangar.papermc.io/gr33nMari0/SeasonsMC) [![Modrinth](https://img.shields.io/badge/Modrinth-seasonsmc-00af5c?logo=modrinth&style=flat)](https://modrinth.com/project/seasonsmc) [![GitHub release](https://img.shields.io/github/v/release/gr33nMari0/seasons?style=flat)](https://github.com/gr33nMari0/seasons/releases) [![Docs](https://img.shields.io/badge/docs-seasonsmc-e6b422?style=flat)](https://seasonsmc.petepeterepeat.com/docs/) [![Discord](https://img.shields.io/discord/1579329482395754667?label=Discord&logo=discord&logoColor=white&color=5865f2&style=flat)](https://discord.gg/fJrpUPu32H)

**Seasons runs your Minecraft server in seasons on one world that never resets.** When a season ends, everyone's gear goes on display in a Hall of Fame, everyone starts again at a fresh spawn in new land, and the old world stays locked until Homecoming, when you choose or a while after the dragon falls. Then the whole world opens up again. Nothing anyone built is ever wiped.

It's a server-side Paper plugin: players install nothing.

**[Documentation](https://seasonsmc.petepeterepeat.com/docs/)** · **[Download](https://seasonsmc.petepeterepeat.com/download/)** · **[Commands](https://seasonsmc.petepeterepeat.com/docs/reference/commands/)** · **[Changelog](CHANGELOG.md)** · **[Discord](https://discord.gg/fJrpUPu32H)**

## What it does

- **A Hall of Fame for every season.** Each player gets a cell: a figure wearing their armour in their skin, a chest of everything else they carried, and a season card with their stats, firsts and awards. View-only, forever. Works with any Hall you build.
- **One-button rollovers.** Reminders count down to a date you set; at a live event, `/season end` archives everyone online (and anyone offline when they next log in), and `/season launch` sends everyone, with their pets, to the new spawn.
- **The old world, locked until Homecoming.** Zones you draw lock old land (or make it no-build or announce-only), ender chests wait in a vault, and Homecoming opens it all at once: by command, on a date, or a while after the season's dragon falls.
- **Events everyone sees coming.** Countdowns with a boss bar and titles, an End you can lock and open together for the dragon fight, and what's next said the same way in game and on the dashboard.
- **Decorating, made easy.** Cells go out at Homecoming or before the end, at random or by leaderboard rank with the best nearest the hub; owners decorate their own with a cell kit.
- **Links anywhere.** Buttons, signs, plates, doorways and floating text that take players to the Hall, any season's spawn or a named point, open to everyone or a permission group.
- **Season extras.** A dragon egg for each season's slayer, season firsts, awards with trophies, a museum, curation of archived items, BlueMap markers and Discord posts.
- **Seasons Web, optional.** A live dashboard served from your own server for phones, tablets and second screens: a banner counting down to what's next, leaderboards, firsts, goals, the Hall's floor plans and map, laid out the way each player likes.

Every item move is journalled, so a crash at any moment leaves every item exactly once: archived or still carried, never both and never lost.

![How a season works: play, the season ends, gear goes into the Hall of Fame, everyone starts at a new spawn, and Homecoming reopens the old world.](docs/images/gallery-1-season-loop.png)

## Requirements

- Paper 26.3, or a fork that runs Paper plugins, such as Purpur. Spigot and Folia aren't supported.
- Java 25.
- Optional: BlueMap 5.24 or newer, and any permissions plugin, such as LuckPerms.

## Install

1. Download `Seasons-<version>.jar` from [Modrinth](https://modrinth.com/project/seasonsmc), [Hangar](https://hangar.papermc.io/gr33nMari0/SeasonsMC) or [GitHub Releases](https://github.com/gr33nMari0/seasons/releases). Each release lists SHA-256 checksums.
2. Put it in `plugins/` and restart.
3. For the dashboard, add `SeasonsWeb-<version>.jar` too and follow [Seasons Web](https://seasonsmc.petepeterepeat.com/docs/owners/seasons-web/).

## Getting started

1. `/season init <season>` records the season you're in.
2. `/hof wand`, then mark the Hall's hub, a gallery and its cells.
3. `/season zone add old-world cylinder <radius>` locks the old world.
4. `/season spawn set <name>` picks the next spawn; `/season schedule end <time>` sets the date.
5. At the live event: `/season end`, then `/season launch`.

The full walkthrough, with a checklist you can tick off, is **[Your first season](https://seasonsmc.petepeterepeat.com/docs/start/first-season/)**.

## Documentation

| | |
| --- | --- |
| [Start here](https://seasonsmc.petepeterepeat.com/docs/) | Install, set up, your first season, how Seasons works, upgrading |
| [Running a server](https://seasonsmc.petepeterepeat.com/docs/owners/season-lifecycle/) | The lifecycle, rollover day, zones, Homecoming, decorating and cells, the Hall, the museum, links, Seasons Web |
| [Guides](https://seasonsmc.petepeterepeat.com/docs/guides/event-night/) | Running an event night, regenerating the End, picking a spawn, importing a hand-built Hall, troubleshooting |
| [Reference](https://seasonsmc.petepeterepeat.com/docs/reference/commands/) | Every command, permission and setting (generated from the code), unlock conditions, the API |

## Roadmap

Shipped: rollovers and the Hall of Fame, the old world and Homecoming, season extras, cell tooling, reliable links, Seasons Web with a rich dashboard, the setup wizard, event nights, and what's coming everywhere (1.8.0).

Next, in order ([full roadmap](docs/plans/roadmap.md)):

1. **1.8.1**: ops can take any link whatever its `when`, and dependencies brought up to date.
2. **Season recaps**: a per-player "Wrapped" for every season, history across seasons, and exports.
3. **Votes and the season picker**: vote in game or on the dashboard, and choose the next spawn together on a shared BlueMap, seed kept secret.
4. **The live Hall**: live galleries during a season, cells that move, podiums and leaderboards in game.
5. **Reach**: PlaceholderAPI, LuckPerms contexts, more map plugins, translations.
6. **The admin web console** (2.0): links, zones and setup from the dashboard.
7. **Platforms**: new drops, Folia, Fabric, Geyser.
8. **Worlds** (3.0, long term): move on to a new world with the Hall and everyone's history, realms, an optional SeasonsMultiverse, and a new world each season.

## Project documents

For contributors, and for anyone (or any AI agent) working on the code:

| Document | What it is |
| --- | --- |
| [docs/spec.md](docs/spec.md) | The design, and the source of truth: every rule, setting, command and decision |
| [docs/plans/roadmap.md](docs/plans/roadmap.md) | Vision, milestones in order, and the plans for what's next in [docs/plans/](docs/plans/) |
| [docs/progress.md](docs/progress.md) | What each release built, and the scenarios that prove it |
| [docs/questions.md](docs/questions.md) | Every reading of the spec where it was open, numbered |
| [AGENTS.md](AGENTS.md) | Rules for coding agents and contributors: branches, tests, docs, the trust rules |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each release |

## Help, community and security

Questions, support and the community are on **[the Seasons Discord](https://discord.gg/fJrpUPu32H)**: ask in `#help`, share your Hall in `#showcase`, and follow development in `#dev-chat`. See [Help and community](https://seasonsmc.petepeterepeat.com/docs/support/).

Bug reports and ideas are welcome on [GitHub Issues](https://github.com/gr33nMari0/seasons/issues). To build Seasons or contribute, see [CONTRIBUTING.md](CONTRIBUTING.md). **Never report a dupe or an exploit in public**: see [SECURITY.md](SECURITY.md).

## Licence

Seasons, Seasons Web and the Seasons API are source-available under the [PolyForm Noncommercial License 1.0.0](LICENSE). You can use, change and share them for anything noncommercial, such as running them on your community's server. You may not sell them or use them commercially without written permission from Peter Woodhead, who can grant commercial licences. Bundled libraries and fonts keep their own licences: see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
