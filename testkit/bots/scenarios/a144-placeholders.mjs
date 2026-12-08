// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins placeholderapi
// A144 (M15). With PlaceholderAPI installed, /papi parse gives the season, phase and stage, the
// end countdown, a player's play-time rank and the top player's name; a player hidden with
// /web privacy has no rank and isn't in the top. The zone placeholder says nothing unless turned on.
import { DAY, MINUTE, SECOND, assert } from '../lib/context.mjs'
import { playTime } from '../lib/displays.mjs'
import { webConfig } from '../lib/web.mjs'
import { launchFrontier } from '../lib/zones.mjs'

/** A placeholder as PlaceholderAPI parses it for a player, between markers so empty shows. */
async function parse (ctx, admin, player, placeholder) {
  const line = await ctx.command(admin, `/papi parse ${player} [%seasons_${placeholder}%]`, /^\[.*\]$/)
  return line.slice(1, -1)
}

export default {
  name: 'a144-placeholders',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await ctx.join('Sam')
    await webConfig(ctx, admin)
    await launchFrontier(ctx, admin)
    await ctx.command(admin, `/season schedule end ${ctx.isoIn(3 * DAY)}`, /./)
    await playTime(ctx, admin, 'Alex', 300)
    await playTime(ctx, admin, 'Sam', 100)
    await playTime(ctx, admin, admin.username, 1)

    await ctx.eventually(async () => {
      assert(await parse(ctx, admin, 'Alex', 'season') === '3', 'the season')
      assert(await parse(ctx, admin, 'Alex', 'phase') === 'active', 'the phase')
      assert(await parse(ctx, admin, 'Alex', 'stage') === 'frontier', 'the stage')
      assert(/day/.test(await parse(ctx, admin, 'Alex', 'end_in')), 'the end countdown')
    }, 20 * SECOND)
    await ctx.eventually(async () => {
      assert(await parse(ctx, admin, 'Sam', 'top_play-time_1_name') === 'Alex', 'Alex is first')
      assert(await parse(ctx, admin, 'Sam', 'rank_play-time') === '2', 'Sam is second')
    }, 90 * SECOND)
    assert(await parse(ctx, admin, 'Alex', 'zone') === '', 'no zone unless turned on')

    // Alex hides: no rank, and Sam leads.
    await ctx.command(alex, '/web privacy', /^You're now hidden from the dashboard's leaderboards/)
    await ctx.eventually(async () => {
      assert(await parse(ctx, admin, 'Sam', 'top_play-time_1_name') === 'Sam', 'Sam leads now')
      assert(await parse(ctx, admin, 'Alex', 'rank_play-time') === '', 'Alex has no rank')
      assert(await parse(ctx, admin, 'Alex', 'stat_play-time') === '', 'nor a figure')
    }, 90 * SECOND)
  }
}
