---
title: Troubleshooting
description: What you see, why it happens, and what to do, for the problems server owners meet most.
art: hourglass
audience: owners
sidebar:
  order: 7
---

Start with the console: at startup Seasons writes a short summary, and its last line says which command lists anything that needs attention. `/season status` and `/hof hall check` cover most setup problems.

## Links let players into the old world

A link to an old season's spawn should say "That leads into land locked until Homecoming". If it lets players through, one of these is true:

1. **No `block` zone covers that spawn.** Run `/season zone list`. With no zones, nothing is locked. Draw `old-world` so it reaches past every old spawn: see [Old-world zones](/docs/owners/zones/).
2. **The tester skips zones.** Only `seasons.zone.bypass` does that; nobody has it by default, but a LuckPerms `*` grants it. Ops also have `seasons.hof.anywhere`, so `/hof` works for them with no bed near. Test with a normal player.
3. **Homecoming has happened.** `/season status`: after Homecoming, the old world is open by design.

To make a link wait for Homecoming whatever covers its destination: `/hof link when <link> after-homecoming`.

## "/hof" is refused

The message says which check failed. Defaults: within 3 blocks of any bed, no monsters near, no damage in the last 10 seconds, on the ground, not in lava, fire or powder snow, at most one try every 5 seconds. Each is a setting under `hof.entry`. A link to the Hall skips the bed check. After Homecoming everyone skips them all but the last (`hof.entry.anywhere: after-homecoming`); `never` keeps them, `always` drops them all season.

## Decorating opened, but nobody got a cell

Run `/season decorate status`. It names what stopped the deal: no gallery for the season, too few cells, cells too small to lay out, cells with items in them, or `cells.defaultLayout: none` with cells that have no figure. Fix that, then `/season decorate deal`. See [Checking and fixing a deal](/docs/owners/decorating/#checking-and-fixing-a-deal).

## Standing on a button or sign doesn't take the link

Since 1.3, block links fire on a click, except pressure plates and tripwire. To fire underfoot too: `/hof link trigger kind <link> <n> both`.

## A boat, horse or other mount vanished when its rider left

It is meant to leave with them: the game saves a mount with its only player and puts them back on it when they return. From 1.0.0 to 1.6.0, Seasons stopped that and the game deleted the mount as they logged in; the console then says `Couldn't reattach entity to player`. Update to 1.6.1 or later before anyone who left while riding logs in: their mount is still saved with them and comes back.

A mount that is already gone is in a backup taken after its rider left and before they came back, in their player file under `RootVehicle`. Copy only that: restoring the whole file takes their inventory back too. If it still happens on 1.6.1 or later, look for another plugin that cancels mounting or spawning.

## A player has no cell

`/hof why <player>` says why, season by season, and what to run.

`/season end --dry-run` reports a shortfall. Add cells (`/hof cell row`, `/hof stamp`), or set `cells.minPlaytime` so people who barely played don't take one. A player archived without a free cell keeps their archive; give them a cell and run `/hof restore <player> <season>` to draw it.

If it says the unowned cells have no figure anchor, the cells exist but none can be given out: place a figure anchor in each with the wand or `/hof cell anchor`. `/hof hall check` lists them.

## A player who came back late has no cell or figure

Players who played before you installed Seasons and ran `/season init`, and who were away from then until the season ended, are archived when they next log in. Since 1.4.1 they also get a free cell in that season's gallery, and their figure is drawn there, whether they come back during the Intermission or after the next launch. On 1.4.0 they were archived without a cell: give them one with `/hof cell assign <cell> <player>`, then `/hof restore <player> <season>`.

## Owners broke through their cell's walls, floor or roof

The cell's bounds take in its walls: they were selected from the outside. Run `/hof hall check` to find such cells and `/hof gallery shrink <gallery>` to fix them all; see [Select the inside of a cell](/docs/owners/the-hall/#select-the-inside-of-a-cell-not-its-walls). Builders repair the damage.

## A plaque's text is inside a wall or cut off

Since 1.4.1 a plaque's text stands in front of its block and shrinks to fit. If it faces the wrong way, set it with `/hof cell plaque <cell> facing <side>`; `/hof hall check` lists plaques that had to shrink. See [Which way a plaque faces](/docs/owners/anchors/#which-way-a-plaque-faces).

## A figure or plaque is missing or wrong

Run `/hof why <cell>`: it names the step that is missing. Moving or changing a cell's anchors redraws that cell at once. `/hof reconcile <gallery>` checks and redraws the gallery's displays; `/hof restore <player> <season>` redraws one player's, and `/hof cell render <cell>` one cell. Displays are always rebuilt from the archives, so nothing is lost.

## "That's in the <zone>, which is locked"

A `block` zone refuses changes across its edge too: pistons, hoppers, liquids and explosions can't reach in from outside. Build further from the edge, or `/season unlock <zone>` that zone early.

## A reload did nothing

`/season reload` is all or nothing. If any file has an error, the old settings stay and the error (file, line, what's wrong) goes to the console and to online admins. `/season validate` checks without reloading.

## Players can't find the dashboard

Run `/web check`. It tests `web.yml`, fetches your `public-url` from outside, and checks the proxy, the DNS records and the map, each with what to do: see [Check it](/docs/hosting/check-it/). Then publish and check the discovery record: [Let players find your dashboard](/docs/hosting/find-your-dashboard/).

## A web.yml change did nothing

Run `/web reload` to apply it. If `web.yml` has a problem, the dashboard keeps running as it was and the reply lists what's wrong.

## Chasing anything else

List areas under `logging.debug` in `config.yml` (`hall`, `archive`, `zones`, `discord`, `maps`, `commands`), run `/season reload`, reproduce the problem, read the log, and turn them off again. Then ask in `#help` on [the Seasons Discord](https://discord.gg/fJrpUPu32H), or [open an issue](https://github.com/gr33nMari0/seasons/issues), with what you found. Never post a dupe or exploit in public: see the [security policy](https://github.com/gr33nMari0/seasons/blob/main/SECURITY.md).
