---
title: Homecoming
description: Opening the old world for everyone at once, what changes, and unlocking zones one at a time.
art: lock-open
audience: owners
sidebar:
  order: 3
---

Until Homecoming the old world is locked: nobody can enter old seasons' land, change it or take anything from it, and ender chests stay sealed in each player's vault. **Homecoming unlocks the whole world at once**, so old bases, chests and items are playable again and megaprojects carry on. Nothing is ever wiped.

## Running it

When you're ready:

```text
/season unlock homecoming
```

Or count down to it, so everyone sees it coming: `/season unlock homecoming --countdown 30s` shows a boss bar and the last ten seconds as titles, and `--cancel` stops it.

For everyone at once, in the same tick:

- a title and sound for everyone online, a chat broadcast, a Discord post and fireworks at the spawn;
- every old-world zone switches to its after-Homecoming mode (`off` by default: fully open; or `no-build`);
- every ender vault becomes withdraw-only for everything (see [The ender vault](/docs/owners/vault/));
- BlueMap's locked areas are replaced by no-build areas where that applies.

The season moves from its **Frontier** stage to **Open**. Homecoming happens once per season. The Hall of Fame stays view-only: Homecoming unlocks the world, never the archives.

## Homecoming after the dragon

To have Homecoming follow the season's dragon fight, with time to come home and watch the credits first:

```text
/season zone until homecoming dragon 15m
```

When the dragon dies, everyone hears "Homecoming in 15 minutes!" and sees a boss bar counting down, with the last ten seconds as titles. Admins are told how to skip the wait:

```text
/season unlock homecoming --now
```

The wait is counted from the kill, so a restart during it doesn't start it over. `/season zone until homecoming manual` goes back to running it by hand. Homecoming never moves anyone, so players watching the end credits aren't interrupted.

## Unlocking on a schedule

Each zone has an unlock condition. The default, **manual**, waits for the command. A zone can instead unlock on its own:

| Kind | Example |
| --- | --- |
| Manual | `/season unlock homecoming` |
| Fixed date | `date: 2027-01-10T19:00+11:00` |
| Time after launch | `after: 21d` |
| A milestone | `dragonKilled: true`, `playersReachedEnd: 3` |
| A while after the dragon | `dragonKilled: 15m` |
| A combination | `any: [...]`, `all: [...]` |

Set one with `/season zone until <zone|homecoming> <condition>`, where the condition is `manual`, `homecoming` (zones only), `dragon` or `dragon 15m`, `date 2027-01-10T19:00+11:00`, `after 21d` or `players-in-end 3`. Combinations go in the season's file, then `/season reload`. The manual command always works as an override, whatever the condition.

Anything that unlocks by itself shows the same boss bar for its last 15 minutes. `zones.countdownBar` sets how long, and `0s` turns it off.

## One zone at a time

- `/season unlock <zone>` opens one zone early, such as a shared farm. Add `--countdown 10s` to count down to it.
- `/season lock <zone>` locks it again.
- `/season zone after <zone> no-build` makes a zone no-build after Homecoming instead of open, for a build everyone should be able to visit but not change.

## Links and Homecoming

Links to old seasons' spawns are refused while those spawns are in locked land ("That leads into land locked until Homecoming"), and work once Homecoming opens it. A link can also wait for Homecoming whether or not a zone covers where it leads: `/hof link when <link> after-homecoming`.
