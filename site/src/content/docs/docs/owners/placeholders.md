---
title: Placeholders
description: The %seasons_...% placeholders PlaceholderAPI gives scoreboards, tab lists and chat plugins, and what they never show.
art: map-large
audience: owners
sidebar:
  order: 16
---

With [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) installed, Seasons registers its own placeholders by itself: there is nothing to download with `/papi ecloud`. Any plugin that reads placeholders (a scoreboard, a tab list, a chat format, a hologram) can show the season.

Try one in game:

```text
/papi parse me %seasons_end_in%
```

## The season

| Placeholder | Shows |
| --- | --- |
| `%seasons_season%` | The season's number, such as `3` |
| `%seasons_phase%` | `active`, `countdown`, `archiving`, `intermission`, or `setup` before the first season |
| `%seasons_stage%` | `frontier` or `open` while a season is played |
| `%seasons_days%` | Which day of the season it is |
| `%seasons_end_in%` | How long until the planned end, or the end countdown, such as `3 days` |
| `%seasons_homecoming_in%` | How long until Homecoming, when it comes at a known time |
| `%seasons_next%`, `%seasons_next_in%` | What's coming next, and how long until it |
| `%seasons_zone_<id>_opens_in%` | How long until a zone unlocks, such as `%seasons_zone_old-world_opens_in%` |
| `%seasons_firsts_claimed%` | How many of the season's firsts are claimed |
| `%seasons_first_<key>%` | Who holds a first, or `unclaimed` |

## Players

| Placeholder | Shows |
| --- | --- |
| `%seasons_cell%` | The player's Hall cell this season, such as `season-3 c12` |
| `%seasons_stat_<measure>%` | The player's number this season, such as `%seasons_stat_play-time%` |
| `%seasons_rank_<measure>%` | Their place by that measure |
| `%seasons_top_<measure>_<n>_name%`, `%seasons_top_<measure>_<n>_value%` | Who is nth, and their number, such as `%seasons_top_play-time_1_name%` |
| `%seasons_zone%` | The zone the player stands in; off unless `placeholders.playerZone: true` |

A measure is written as [Hall displays](/docs/owners/live-hall/#what-a-display-can-measure) write it: `play-time`, `deaths`, `mob-kills`, `diamonds`, `advancements`, `mined:diamond_ore`, `killed:zombie` and so on. Placeholders name the measures in `placeholders.measures` in `config.yml`, and any measure a Hall display, a showcase or `cells.rankBy` already uses. Others show nothing, and the console says which, once.

## What placeholders never show

- **Where anyone is.** No placeholder gives coordinates. `%seasons_zone%` says roughly where a player is, and a tab list shows it to everyone, so it is off until you turn it on.
- **Players who hide.** A player who ran `/web privacy` has no `stat` or `rank`, and is left out of `top`: the next player moves up. Alts are left out of `top` too.

Placeholders are always in your server's language, since a placeholder doesn't know who reads it.
