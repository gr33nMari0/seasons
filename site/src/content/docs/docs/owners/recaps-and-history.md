---
title: Recaps, history and exports
description: Each player's season recap, history across seasons, a player's own data, Seasons bundles as a backup of record, and a season's yearbook.
art: hourglass
audience: everyone
sidebar:
  order: 15
---

When a season ends, Seasons keeps a summary of it for good. Recaps, history, records and exports are all built from these summaries. None of them need any setup.

## Season summaries

Once a season's [awards](/docs/owners/stats-awards/) are worked out at the Intermission, Seasons writes its summary to `<world>/seasons/data/summaries/s3.json`. For each player, it holds:

- their headline figures, such as play time, deaths, distance travelled, diamonds, blocks placed and mined, advancements, the furthest block placed, fish caught, villager trades and animals bred;
- their rank among the season's players for each figure;
- their cell, firsts and awards.

It also holds the season's dates, the dragon's slayer and day, and its totals.

- A late player is added when they're archived.
- After you upgrade, Seasons writes a summary for every finished season that has archives, at the first start. An imported Season 1 cell has no figures, so it shows as "before Seasons".
- To write one again by hand, run `/season summary rebuild 3`.

## Recaps

A recap is a player's season in a few cards. Every card is a number from the summary:

- **The season in one line:** play time, days played and deaths.
- **Placings:** up to three figures where they placed in the top half, such as "Distance travelled: 41,200 blocks, 3rd of 14". A recap never mentions deaths or last place.
- **Honours:** their season firsts, with the day of each, and their awards.
- **Changes:** what changed by a quarter or more since the last season they played.
- **Bests:** their personal bests, and any server record they set.
- **The rest:** their cell, and the server's season together.

When the recaps are ready, chat says so and Discord gets one post that names nobody. Each player's recap then opens as a book: at once if they're online, otherwise at their first login during the Intermission. Nothing is given, so no item lands in an inventory that was just archived. The season card on their plaque gets one line from it too.

- `/season recap` opens your latest recap again; `/season recap 2` opens Season 2's.
- `/season recap 2 Alex` opens another player's recap, unless Alex keeps theirs private. Admins can see every recap.
- `/season history` lists every finished season side by side, and `/season records` shows the most anyone has done in one season.

Recaps are **shared by default**: logged-in players can see each other's. A player who'd rather keep theirs to themselves runs `/web recap private`. This also leaves their figures out of yearbooks. `/web recap public` shares them again, and `/web recap` says how they stand now.

To turn off the book or the announcement, set them in `config.yml`:

```yaml
recaps:
  openBook: true   # open each player's recap as a book at the Intermission
  announce: true   # say in chat, and on Discord, that recaps are ready
```

## On the dashboard

- **The recap page,** `/recap/3`, shows the cards as a deck: a row you swipe on a phone. Under it are where you sit among the season's players for each placing, and every figure with its rank. Players get there from the History page or the event feed.
- **Seasons side by side** and **Records** are on the History page. Pick a figure to chart it by season, or two seasons to compare them figure by figure.
- **Career,** on each player's profile, shows their totals and bests, each figure by season, and links to every recap.

Players hidden with `/web privacy` are left out of records and of the figures others see. See [Seasons Web](/docs/owners/seasons-web/#who-sees-what) for the `recaps` and `records` visibility settings.

## A player's own data

On the recap page, **Download my data** gives a player a zip of every season they played:

- each season's figures and recap;
- what they were archived with, as items in words;
- the same as data in `seasons.json`.

It's a copy to keep: it can't put anything back. A player can download it once an hour, and only their own. Downloads are in the audit log.

## Seasons bundles

A bundle is your backup of record. Write one with:

```
/season export 3
/season export all
```

This writes `plugins/Seasons/exports/seasons-s3-<time>.zip` (`seasons.admin.export`, ops by default). It holds:

- Seasons' own files: the players' records and vaults, the season state, the Hall's, museum's and links' files;
- that season's archives, summary, season file and galleries;
- a manifest with the SHA-256 checksum of every file.

It never holds world data, and writing it changes nothing.

To check a bundle, run `/season export verify seasons-s3-20270301-200000.zip`. It finds any changed, missing or extra file.

You can't import a bundle yet: until then, you restore one by hand by unzipping `files/` into `<world>/seasons/` while the server is stopped.

## A season's yearbook

```
/web yearbook 3
```

This writes a website of Season 3 to `plugins/SeasonsWeb/yearbooks/s3/`, and the same as `yearbook-s3.zip`. It has:

- the season at a glance;
- its awards;
- its story in firsts, day by day;
- the top players for six figures;
- its Hall of Fame cells;
- a page for each player, with their honours, figures and archived gear as text.

You can open it straight from disk, or host it anywhere: it loads nothing from another site and runs no script. The dashboard also serves it at `/yearbook/3/`, so you can link it from Discord.

Players who keep their recaps private, or who hide with `/web privacy`, appear by name only. The yearbook carries your server's name from `web.yml`, and nothing else of yours. Only the console and players with `seasons.web.admin.yearbook` (ops by default) can run `/web yearbook`.
