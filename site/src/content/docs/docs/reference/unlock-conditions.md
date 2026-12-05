---
title: Unlock conditions
description: Every way a zone or Homecoming can unlock by itself, written in the season file and by command, and what players see for each.
audience: owners
sidebar:
  order: 5
---

A zone's `lockedUntil`, and Homecoming's `homecoming.unlock`, say when it unlocks by itself. `/season unlock <zone|homecoming>` always works as well, whatever the condition, and `--countdown 10s` adds a countdown.

## The conditions

| Condition | In the season file | By command | Players see |
| --- | --- | --- | --- |
| By hand | `manual` | `/season zone until <id> manual` | "opens when an admin opens it" |
| At Homecoming (zones only; the default) | `homecoming` | `/season zone until <id> homecoming` | "opens at Homecoming" |
| At a date | `{ date: "2027-01-10T19:00+11:00" }` | `… date 2027-01-10T19:00+11:00` | the date and a countdown |
| A while after launch | `{ after: 21d }` | `… after 21d` | the date and a countdown |
| When the dragon falls | `{ dragonKilled: true }` | `… dragon` | "as soon as the dragon falls" |
| A while after the dragon | `{ dragonKilled: 15m }` | `… dragon 15m` | "15m after the dragon falls", then a countdown once it falls |
| Once players reach the End | `{ playersReachedEnd: 3 }` | `… players-in-end 3` | "once 3 players reach the End" |
| Any of several | `{ any: [ … ] }` | season file only | the soonest |
| All of several | `{ all: [ … ] }` | season file only | the one still waited for |

For Homecoming, use `homecoming` as the id: `/season zone until homecoming dragon 15m`. Times are written like `7d`, `1h30m`, `15m` or `10s`; dates in ISO 8601 with their zone.

In the season file:

```yaml
homecoming:
  unlock: { any: [ { dragonKilled: 15m }, { after: 21d } ] }
zones:
  end: { dimension: minecraft:the_end, shape: { y-above: -64 }, lockedUntil: manual, message: "<gold>The End opens at the event!</gold>" }
```

Then `/season reload`.

## What players see

Every unlock that comes by itself shows a boss bar for its last `zones.countdownBar` (15 minutes; `0s` turns it off), with the last ten seconds as titles. A countdown started with `--countdown` shows for its whole length. When it comes, everyone hears it in chat and on Discord.

Before then, the same words appear in `/season info`, in a line when players join, and on the dashboard: in its banner along the top, the season clock, Server at a glance, and the Rules and zones widget, which lists each zone with where it is, what it stops, what it becomes, and when it opens.

A wait after the dragon is counted from the kill, so a restart during it doesn't start it over. A kill recorded before 1.7.0, whose time Seasons doesn't know, counts as long ago.
