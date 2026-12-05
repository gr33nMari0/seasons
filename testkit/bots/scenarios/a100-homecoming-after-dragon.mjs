// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Homecoming a while after the dragon (1.7.0): set by command, announced when the dragon dies, the
// old world still locked during the wait, then Homecoming by itself. Skipping the wait with --now,
// and a restart during it, are unit tests (ZonesTest).
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { box, launchFrontier, waitForTitle, zoneList } from '../lib/zones.mjs'

export default {
  name: 'a100-homecoming-after-dragon',
  async run (ctx) {
    const admin = await ctx.admin()
    const pat = await ctx.join('Pat')
    await launchFrontier(ctx, admin)
    await box(ctx, admin, 'keep', { x: 340, y: FLOOR - 1, z: -300 }, { x: 350, y: FLOOR + 10, z: -290 })
    await ctx.command(admin, '/season zone until homecoming dragon 1m', /^Homecoming now happens 1 minute after the dragon is killed\./)

    const wait = ctx.waitForMessages(pat, /^Homecoming in 1 minute!$/, 20 * SECOND, 'the wait')
    await ctx.command(admin, '/execute in minecraft:the_end run forceload add -16 -16 16 16', /^(Marked|No chunks were marked)/)
    await ctx.command(admin, '/execute in minecraft:the_end run summon minecraft:ender_dragon 0 100 0 {Tags:["seasons_test"]}', /^Summoned /)
    await ctx.command(admin, '/kill @e[type=minecraft:ender_dragon,tag=seasons_test]', /^Killed /)
    await wait
    await ctx.waitForBossBar(pat, /^Homecoming in 0:\d\d$/)
    await ctx.sync(admin, [pat], 40)
    assert(/now block\.$/.test((await zoneList(ctx, admin, ['keep'])).keep), 'the old world waits out the minute')

    const title = waitForTitle(pat, /Homecoming/, 30 * SECOND)
    await ctx.advance(admin, 61 * SECOND)
    await title
    await ctx.waitForNoBossBar(pat)
    await ctx.eventually(async () => assert(/now off\.$/.test((await zoneList(ctx, admin, ['keep'])).keep), 'the keep opened at Homecoming'), 10 * SECOND)
  }
}
