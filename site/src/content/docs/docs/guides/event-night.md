---
title: Running an event night
description: Lock the End, gather everyone at the portal, open it with a countdown, fight the dragon, then Homecoming and decorating follow by themselves.
art: egg
audience: owners
sidebar:
  order: 2
---

A season's dragon fight makes a good event: everyone at the portal for a screenshot, a countdown, everyone through at once, the fight, and then the old world opening and everyone's Hall of Fame cell ready to decorate. This guide sets all of that up in advance, so on the night you run one command.

Do this while the season is in its Frontier stage, before Homecoming.

## Before the night

1. **Freshen the outer End,** if you like, so its cities and elytras come back: see [Regenerating the End](/docs/guides/end-regeneration/). Do it with the server stopped, a few days before.
2. **Check the dragon drops an egg.** `/season status` says whether the next kill drops an egg, and how many end gateways the fights have opened.
3. **Lock the End until the event,** from anywhere:

   ```text
   /season zone add end y-above -64 --in the_end --now
   /season zone until end date 2026-12-05T19:00+11:00
   /season zone message end <gold>The End opens at 7pm. Meet at the portal!</gold>
   ```

   Anyone in the End is sent back, and a portal into it is refused with your message. With a date, the End opens by itself at that time. For an opening you start by hand, use `/season zone until end manual` instead.
4. **Have Homecoming follow the fight:**

   ```text
   /season zone until homecoming dragon 15m
   ```

5. **Open decorating with Homecoming,** with cells for the best players nearest the hub:

   ```yaml
   cells:
     assignment: ranked
     rankBy: play-time
   decorating:
     opens: homecoming
   ```

   Then `/season reload`. See [Decorating and cells](/docs/owners/decorating/). Cells need only their bounds: each is laid out with a figure, plaque, archive, trophy and entry just before it is dealt.
6. **Check the cells before the dragon:** `/season decorate status` says how many cells are free, which will be laid out, and anything that would leave someone without a cell, such as too few cells or a cell with items in it. Admins hear the same when Homecoming's countdown starts.
7. **Test the lock:** walk into the end portal yourself. Ops don't bypass zones; only `seasons.zone.bypass` does.

Everyone sees what's coming: `/season info` in game, and the dashboard's banner along the top, which counts down to the End opening. Set `zones.countdownBar` to how long before an opening by date its boss bar should show (15 minutes by default).

## On the night

1. With everyone at the portal, open the End with a countdown everyone sees:

   ```text
   /season unlock end --countdown 10s
   ```

   A boss bar counts down, the last ten seconds as titles, then **Go!**. With a date set, it opens by itself at that time and the bar shows for the last 15 minutes. `--cancel` stops a countdown, and `/season unlock end` opens it at once.
2. **The fight.** Players respawn the dragon with four end crystals. When it dies, everyone hears who slew it, then who holds the egg once it's in their hands. Everyone hears "Homecoming in 15 minutes!" and sees a bar.
3. **Homecoming** comes by itself when the wait is up, or at once with `/season unlock homecoming --now`. It never moves anyone, so players watching the end credits aren't interrupted. Decorating opens with it, cells are dealt, and from then on `/hof` works from anywhere.
4. **If the cells didn't go out as you wanted,** `/season decorate status` says why, `/season decorate redeal` deals the untouched cells again, and `/season decorate deal` deals anyone still waiting. See [Checking and fixing a deal](/docs/owners/decorating/#checking-and-fixing-a-deal).
4. **Decorating opens with it.** Everyone hears that decorating is open, and each player which cell is theirs.
5. **Tidy up:** `/season zone remove end`.

## Afterwards

The dashboard's toasts and event feed told everyone watching it, and Discord had each step. A season played before Seasons was installed can still have its dragon slayer recorded for the museum: `/season firsts add 1 dragon Alex`. See [The museum](/docs/owners/museum/).
