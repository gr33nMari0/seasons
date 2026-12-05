# M18: worlds (plan, long term)

Status: **proposed, long term**, 2026-12-05. Release 3.0.0. Pillars: 3 (trust: nothing lost in a move), 4 (reach), 1 (effortless operation). It comes after M17 and needs a research spike first (below).

Seasons assumes one persistent world forever. That holds for years, but not for ever:
- the world grows to hundreds of gigabytes;
- a big game update makes old land feel stale;
- the group simply wants a fresh map.

At that point a server should be able to **move on to a new world without starting Seasons over**: everyone's archives, cards, stats, firsts, awards, the museum and the Hall come along, or stay and are bridged, as the group chooses.

This milestone makes Seasons **world-aware**:
- a season is played in a *realm* (an overworld with its Nether and End);
- the Hall can live in any world;
- Seasons' data lives apart from any one world;
- moving to a new realm is a guided, journalled operation.

The same model also covers the formats the roadmap listed as research: a new world every season, and networks. An optional **SeasonsMultiverse** add-on fits it to servers that manage worlds with Multiverse.

## What has to change in the core first

The core can't be left to an add-on: today the core itself assumes one world.
- **Seasons' data lives in the first world's folder**, `<world>/seasons/` (`PaperStorage.worldDataDirectory`): records, archives, vaults, the journal, galleries, season files and backups. A new world would leave all of it behind.
- **Defaults assume `minecraft:overworld`**: zones, galleries, the Hall, spawns and the dragon all do.
- **Season state has no idea which world a season was played in.**

So the core gains:

1. **Storage apart from worlds.** Seasons' data moves to `plugins/Seasons/data/`, or a configured `storage.root`.
   - It's migrated once, on first start of 3.0.0: copied and checked, journalled, with the old folder kept until an admin removes it.
   - A world backup no longer carries Seasons' data, so backups need both. The upgrade says so loudly, and the docs' backup steps change.
   - Per-world things, such as a realm's zones, stay keyed by world.
2. **Realms.** A realm is a set of worlds a season is played in: an overworld, and its Nether and End, by their world keys.
   - Each season records its realm.
   - Zones, spawns, spawn candidates, the dragon (per realm End), BlueMap maps and the picker all belong to a realm.
   - The realm in use is the one being played; older realms are **past realms**.
3. **The Hall's world.** The Hall (hub, galleries, museum) can be in the realm, or in a world of its own, such as a void lobby world.
   - Positions already carry a world key; the work is removing every "overworld" default and checking each command takes a world.
   - `/hof` works from any realm; links can cross worlds.
4. **World-qualified everything,** checked by a sweep of the code and scenarios with two worlds.

## Moving to a new world

One guided operation, `/season world move`, with a dry run and checkpoints like M11's setup wizard. It runs at a rollover, since that's when everyone is already being moved. An admin chooses:

| Choice | Options |
| --- | --- |
| **The new realm** | A world already made, or one Seasons creates through Paper's `WorldCreator` (seed, generator, environment). With SeasonsMultiverse, through Multiverse |
| **The old realm** | Kept and visitable (read-only, or no-build, as zones are today, but realm-wide); kept and reachable only by link; or unloaded and archived (an admin's own backup) |
| **The Hall** | Stays where it is and is bridged by links from the new realm; or **moves**: hub, galleries and cells copied block for block into the new world (M14's cell moves, journalled, with recovery) |
| **New galleries** | Written only in the new world (the default when the Hall stays), or in the Hall wherever it is |
| **Stats and records** | Carried: player records, archives, cards, firsts, awards, the museum and vaults are world-independent once storage is |
| **Ender chests and vaults** | Sealed as at a rollover. The vault is world-independent, so Homecoming opens it in the new realm, while the old realm's land stays as the admin chose |

**What players experience** is a rollover like any other, with a bigger fanfare: the season ends, everyone wakes in their cell, then launch takes them to the new world's spawn, found with M13's season picker. Their past seasons are in the Hall, whichever world it is in.

**Bridging between worlds:**
- links from the new realm's spawn to the Hall and to the old realm;
- `/hof` from either realm;
- the dashboard's Hall map showing galleries in several worlds;
- BlueMap with a map per realm.

**Moving between servers** uses the same machinery. M12's export, a signed and checksummed **Seasons bundle** of records, archives, vaults, the museum and galleries with positions relative to the hub, imports on another server into a chosen world. It never contains world data: that's the admin's to copy.

## Formats that share the model (from M17's research)

- **A new world every season:** a realm per season, the Hall in its own world, past realms visitable or archived. This is a preset on top of moving worlds, not a separate code path.
- **Networks** (Velocity): the Hall on a lobby server and seasons on a survival server, sharing one store. This needs storage that several servers can share safely (a database port, ADR needed), so it's the last part, behind a research spike of its own.

## SeasonsMultiverse (optional add-on)

Servers that already run Multiverse manage worlds with it, so an optional plugin, **SeasonsMultiverse**, built on Seasons API and Multiverse-Core's API, adds:
- **Worlds:** creating and loading realms and the Hall world through Multiverse, and respecting its world properties, aliases and per-world spawns.
- **Destinations:** Multiverse destinations for Seasons places (`seasons:hall`, `seasons:season:3`, `seasons:museum`), so Multiverse-Portals portals can lead there.
- **Multiverse-Inventories:** per-world inventory groups decide which inventory a player has in which world. SeasonsMultiverse tells Seasons which group is a realm's "season inventory", so archiving at season end takes that group's inventory, never the Hall world's or a creative world's. It refuses to start a move while the groups don't make sense.
- **Checks:** `/season setup check` items for Multiverse settings that conflict, such as per-world gamemodes in the Hall.

The core works without it: Paper's own world API covers creating and loading worlds. SeasonsMultiverse only fits Seasons to Multiverse's way of doing it. It's a separate jar, like Seasons Web, so nobody pays for what they don't use.

## Research spike first

Before a full plan:
- **Demand:** bStats, Hangar and Modrinth comments.
- **Inventory plugins:** what Multiverse-Inventories, and similar plugins, do to a player's inventory as they change worlds, and how archiving must behave.
- **Storage:** the safest way to move existing servers' data out of the world folder.
- **Hall size:** how big a real Hall is to copy block for block.
- **The spec:** what changes. The spec's core premise, one persistent world, becomes "one persistent world at a time, and the Hall forever".

The spike ends in a written proposal for the owner.

## Acceptance scenarios (sketch)

- **A124.** A server upgraded from 2.x moves its data to `plugins/Seasons/data/`; every archive, vault and record reads back the same, and a crash part-way through resumes.
- **A125.** At a rollover, `/season world move --dry-run` lists everything the move does. The real move launches everyone into a new world with their pets, keeps the old realm visitable read-only, and keeps the Hall where it is with links both ways. Past archives open from the Hall.
- **A126.** A move that also moves the Hall copies every gallery and cell exactly, a chest's contents included, and a crash part-way through leaves one Hall, never two or none.
- **A127.** A bundle exported on one server and imported on another shows the same Hall and archives in a new world.
- **A128.** With Multiverse and Multiverse-Inventories, SeasonsMultiverse archives the realm group's inventory at season end and leaves the Hall world's alone.

## Spec amendments (for the owner)

- **The core premise:** one persistent world at a time; the Hall and everyone's history are forever, and can move between worlds and servers.
- **Storage:** outside the world folder, with a migration.
- **Realms:** seasons, zones, spawns and the dragon belong to a realm.
- **SeasonsMultiverse** as an optional plugin, with an ADR for the Multiverse dependency.

## Slices (after the spike)

1. Storage apart from worlds, and its migration.
2. Realms and world-qualified positions everywhere; the Hall in any world; links across worlds.
3. `/season world move`: the dry run, a new realm, the old realm's modes, bridging links.
4. Moving the Hall, with M14's journalled moves.
5. Bundles: export and import between servers.
6. SeasonsMultiverse.
7. A new world every season, as a preset.
8. Networks, if the spike says so.
