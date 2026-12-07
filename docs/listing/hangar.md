![Seasons: every season ends. Its legends stay in the Hall of Fame.](https://raw.githubusercontent.com/gr33nMari0/seasons/main/docs/images/banner.png)

[![SeasonsMC](https://img.shields.io/hangar/views/SeasonsMC?link=https%3A%2F%2Fhangar.papermc.io%2Fgr33nMari0%2FSeasonsMC&style=flat)](https://hangar.papermc.io/gr33nMari0/SeasonsMC) | [![SeasonsMC](https://img.shields.io/hangar/stars/SeasonsMC?link=https%3A%2F%2Fhangar.papermc.io%2Fgr33nMari0%2FSeasonsMC&style=flat)](https://hangar.papermc.io/gr33nMari0/SeasonsMC) | [![SeasonsMC](https://img.shields.io/hangar/dt/SeasonsMC?link=https%3A%2F%2Fhangar.papermc.io%2Fgr33nMari0%2FSeasonsMC&style=flat)](https://hangar.papermc.io/gr33nMari0/SeasonsMC)

**Seasons** runs your server in seasons on one Minecraft world that never resets.

When a season ends, everyone's gear goes into a **Hall of Fame**: each player gets a cell with a figure wearing their armour, a plaque, and their whole inventory on display. Then everyone starts again with nothing, at a fresh spawn far out in land nobody has explored. The old world stays locked until **Homecoming**, when you open it, on a date, or a while after the season's dragon falls, and then the whole world opens up again.

Nothing anyone built is ever wiped. It's a server-side Paper plugin, so players install nothing.

## How a season works

1. **Play.** Build, explore, kill the dragon. Season firsts are tracked as they happen, and everyone can see what's coming: Homecoming, decorating, the season's end.
2. **Homecoming.** The old world opens for everyone at once, by command, on a date, or a set time after the dragon dies. Old bases, chests and megaprojects are all still there.
3. **Decorating.** Everyone who played gets a cell to make their own: before the end, at Homecoming, or when you say. Cells can go out at random, by leaderboard rank (the best nearest the hub), by claim, or by hand.
4. **Season end.** Reminders count down to the date you set. At a live event, `/season end` starts a countdown and archives everyone online. Anyone offline is archived when they next log in.
5. **New spawn.** `/season launch` takes everyone, and their registered pets, to the new spawn with a fanfare. The old world locks behind them.

## Features

**The Hall of Fame**
- Galleries of cells, one per player per season, with a figure in your armour, a plaque, your whole inventory to look at but never take, and a season card with your stats, firsts and awards.
- Players decorate their own cell and can swap with a friend; a cell kit places their figure and plaque.
- Visit from any bed with `/hof`; `/hof leave` takes you back to where you were. Links (buttons, signs, plates, doorways) take players anywhere in the Hall or to any season's spawn.
- Build the Hall however you like. A wand, cell rows and ready-made templates make laying out cells quick, and `/hof hall check` tells you what's missing.

**The old world and events**
- Zones (circles, boxes, polygons, everything outside a radius, above or below a height, in any dimension) that block entry, block building or just announce, until Homecoming or any condition you set.
- Countdowns everyone sees, a boss bar and the last seconds as titles, for Homecoming or any zone: lock the End and open it together for the dragon fight.
- Ender chests are sealed into a vault that opens at Homecoming.

**Season extras**
- A new dragon egg every season for its slayer, announced to everyone, and an egg wall in the museum, past seasons' slayers included.
- Season firsts, awards with trophies, and a museum for one-off items; curators can move archived items with every action audited.
- The end credits play again each season.
- Registered pets (up to 5) travel with their owner to the new spawn.
- BlueMap markers for spawns, the Hall, the museum and every zone; Discord posts for reminders, countdowns, the dragon, Homecoming and more.

**Seasons Web (optional)**
- A live dashboard served from your own server, for phones, tablets and second screens: the season clock, a banner counting down to what's next, who's online, leaderboards, season firsts, goals, the event feed and the map.
- The Hall of Fame on the web: every season's floor plan and a map of the whole Hall.
- Players log in with a code from the game. No passwords, no tracking, no coordinates.

## Built so nothing is lost

Every step that moves an item is journalled before it happens. A crash at any moment leaves every item exactly once: archived or still carried, never both and never lost. Archives are stored as vanilla item data, which the game upgrades itself, so they survive Minecraft updates. Items on display are tagged, and a tagged copy found anywhere it shouldn't be is deleted and reported.

## Requirements

- **Paper 26.3**, or a fork that runs Paper plugins, such as Purpur. Spigot and Folia are not supported.
- **Java 25.**
- Optional: [BlueMap](https://bluemap.bluecolored.de/) 5.24 or newer, for zones, spawn candidates and waypoints on the map.
- Any permissions plugin, such as LuckPerms.

## Getting started

1. Put the jar in `plugins/` and restart. Seasons writes `config.yml`, `messages.yml` and `secrets.yml` to `plugins/Seasons/`, and `/season setup` walks you through the rest. Every setting is explained in the file and in the [configuration reference](https://seasonsmc.petepeterepeat.com/docs/reference/config/).
2. Record the season you're in: `/season init 1` on a new server, or `/season init 2` if you're partway through your own season 2. Seasons sits idle until you do this, so installing it mid-season is fine.
3. Build the Hall, mark it with the wand (`/hof wand`) and add a gallery and cells.
4. Lock the old world with `/season zone add old-world cylinder <radius>`, then `/season zone confirm`.
5. Pick the next spawn, set the end date with `/season schedule end <date>`, and run `/season end --dry-run` the day before.

**Back up your world and try a rollover on a copy first**, or on the practice world attached to every release. The [full walkthrough](https://seasonsmc.petepeterepeat.com/docs/start/first-season/) covers every step, and `/season help` and `/hof help` explain every command in game.

## Player commands

| Command | Does |
| --- | --- |
| `/hof [season\|player]` | Visit the Hall of Fame from near a bed |
| `/hof leave` | Go back to where you were |
| `/hof swap <player>` | Swap cells while decorating is open |
| `/vault` | See your sealed ender chest, and take from it after Homecoming |
| `/pet add` / `remove` / `list` | Register pets to travel with you to the next spawn |
| `/season info` | The season, what's next, and your cell |
| `/web link` | Log in to the dashboard |

Admin commands sit under `/season` and `/hof`, are op-only by default, and are split into permission groups so you can hand out exactly what each rank needs. The [command reference](https://seasonsmc.petepeterepeat.com/docs/reference/commands/) lists every command and permission node.

## Links

- [Discord](https://discord.gg/fJrpUPu32H): questions, support and the community. Ask in `#help`.
- [Documentation](https://seasonsmc.petepeterepeat.com/docs/)
- [Source code](https://github.com/gr33nMari0/seasons) and [roadmap](https://github.com/gr33nMari0/seasons/blob/main/docs/plans/roadmap.md)
- [Report a bug](https://github.com/gr33nMari0/seasons/issues). Please don't report dupes or exploits in public: see [SECURITY.md](https://github.com/gr33nMari0/seasons/blob/main/SECURITY.md).
- [Changelog](https://github.com/gr33nMari0/seasons/blob/main/CHANGELOG.md)

## Metrics

Seasons uses [bStats](https://bstats.org/plugin/bukkit/SeasonsMC/35499) to count servers. Besides what bStats always sends, it reports four anonymous charts (cell assignment mode, cell access mode, number of seasons run, and whether Seasons Web is installed). It never sends player names, coordinates or addresses. Turn it off in `plugins/bStats/config.yml`.

## Licence

Seasons is source-available under the [PolyForm Noncommercial License 1.0.0](https://github.com/gr33nMari0/seasons/blob/main/LICENSE). Use it, change it and share it for anything noncommercial, such as your friends' server. Commercial use needs written permission from Peter Woodhead.

---

[![SeasonsMC](https://api.mcbanners.com/banner/resource/hangar/SeasonsMC/banner.png?background__template=DARK_GUNMETAL)](https://hangar.papermc.io/gr33nMari0/SeasonsMC)
