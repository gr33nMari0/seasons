---
title: Upgrading
description: How to update Seasons safely, and what to do after each release that needs it.
art: chest
audience: owners
sidebar:
  order: 5
---

## Every update

1. Read the [changelog](/changelog/) for every version between yours and the new one.
2. Back up the world folder and `plugins/`.
3. Stop the server, replace `Seasons-<version>.jar` (and `SeasonsWeb-<version>.jar`, which is always released with it), and start again.
4. Read the startup lines. If something needs your attention, the last line says which command lists it.

Every Seasons file records its format version, so a newer Seasons reads older files. Archives store items as vanilla item data, which the game upgrades when it loads them, so they survive game updates too. Updating Seasons and the game separately is safest: one change at a time.

## From 1.10 to 1.11

- **Owned cells show their owners as they are now** while the season is played: their gear, whether they're online, and a view of what they carry to players who played the season. If your `config.yml` already says `cells.inProgressFigure: skin`, nothing changes until you set `live`; `/season config upgrade` adds the new settings with their explanations. See [The live Hall](/docs/owners/live-hall/) for who sees what, and `hof.live` to change it.
- **Moving a cell's contents saves the world to disk** before the move is marked done, as stamping and importing already did; nothing to do.

## From 1.8 to 1.8.2

- **`/hof` works from anywhere after Homecoming.** The new `hof.entry.anywhere` defaults to `after-homecoming`: once the old world is open, everyone skips the bed, monster and damage checks, as ops do. Set it to `never` to keep the checks.
- **Cells without a figure are dealt.** Before such a cell is dealt it gets the default layout (`cells.defaultLayout: auto`): a cell nobody has ever owned, with no anchors, is cleared and laid out; otherwise the anchors it lacks are added. Cells with a figure are left as they are. Set `cells.defaultLayout: none` to keep the old rule, where a cell without a figure isn't dealt. See [Cells laid out for you](/docs/owners/decorating/#cells-laid-out-for-you).
- **Owned cells show their owner's figure during the season,** with an "in progress" plaque. `cells.inProgressFigure: none` turns it off.
- **In a ranked gallery, players already waiting when decorating opened are dealt by rank with the next deal,** rather than as they log in. If decorating is open with players waiting, run `/season decorate status`, then `/season decorate deal`.

## From 1.5 to 1.6

Nothing changes until you ask for it, with two exceptions: cells of players who haven't logged in since a season ended now show a placeholder figure (`cells.placeholder: false` turns them off), and owners get `/hof kit` and reminders while they decorate.

Your server counts as set up already, and keeps the settings it has. `/season setup check` checks it, `/season config check` lists the settings and messages your files lack or don't know, `/season config upgrade` adds the missing ones with their explanations (a backup is kept, and `--dry-run` shows them first), and `/season config preset friendly --dry-run` shows what the Friendly preset would change.

`/hof import` now asks you to back the world up first: run it with `--backed-up`.

`/season zone add` now makes a draft, which `/season zone confirm` puts in force. Add `--now` where a script or a command block adds a zone.

An empty list in `config.yml`, such as `firsts.rareItems: []`, now means none. Before 1.6 it was read as the default list.

## From 1.4 to 1.5

If you run Seasons Web:

1. Run `/web upgrade --dry-run` to see the settings your `web.yml` lacks, then `/web upgrade` to add them with their explanations. A backup is kept, and every line you wrote stays. See [Check it](/docs/hosting/check-it/).
2. From now on, `/web reload` applies `web.yml` without a restart, and `/web check` tests the whole setup.
3. Anyone given `seasons.web.admin` keeps every admin widget. To give someone only the audit log, grant `seasons.web.admin.audit` instead (see [Seasons Web](/docs/owners/seasons-web/)).

## From 1.3 to 1.4

1.4 is the design overhaul of the dashboard and these docs. Nothing to do in game. If you run Seasons Web, add your game address to `web.yml` so players can find your dashboard from the address they play on (see [Let players find your dashboard](/docs/hosting/find-your-dashboard/)), then run `/web discovery` for the record to publish.

## From 1.2 to 1.3

1.3 reworked links. Links moved from `hall.yml` to `<world>/seasons/links.yml`, copied once on the first start; `hall.yml` is left as it was, so going back to 1.2 is swapping the jar.

1. After the first start, read `/hof link upgrade report`. It lists every link copied, each trigger before and after.
2. Buttons, signs, doors and levers became **click-only**: standing on one no longer takes it. Click each link once and stand on each pressure plate to check.
3. On any link meant to be walked onto, put `both` back: `/hof link trigger kind <id> 1 both`.
4. Run `/hof link upgrade done` to stop the reminder.

To go back, stop the server, put the 1.2 jar back and start: it reads `hall.yml`'s links as they were at the upgrade. `/hof link upgrade import --replace` copies them again later, and `/hof link upgrade forget-old` drops the old copy once you're sure.
