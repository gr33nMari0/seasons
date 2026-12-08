// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A141 (M14). A counter of diamonds mined this season goes up by exactly the diamond ore mined; a
// display area counts as Hall, so nobody breaks the podium's block in it.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { breakBlock } from '../lib/hall.mjs'
import { displayText, hub, playTime } from '../lib/displays.mjs'

export default {
  name: 'a141-counter-and-area',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await ctx.join('Sam')
    await hub(ctx, admin)
    const counter = { x: 66, y: FLOOR - 1, z: 22 }
    await ctx.command(admin, `/hof display add gems counter diamonds --at ${counter.x} ${counter.y} ${counter.z}`, /^Added the counter gems/)
    await ctx.eventually(async () => assert(/Diamonds mined[\s\S]*(\\n|\s)0$/.test(await displayText(ctx, admin, counter)), 'none mined yet'), 20_000)
    await ctx.command(admin, '/scenario stat Alex minecraft:mined:diamond_ore 4', /^Set /)
    await ctx.command(admin, '/scenario stat Sam minecraft:mined:diamond_ore 3', /^Set /)
    await ctx.eventually(async () => assert(/(\\n|\s)7$/.test(await displayText(ctx, admin, counter)), 'seven mined'), 70_000)

    // A display area outside the hub, with a podium in it.
    await ctx.command(admin, `/hof sel pos1 100 ${FLOOR - 1} 20`, /./)
    await ctx.command(admin, `/hof sel pos2 110 ${FLOOR + 6} 30`, /./)
    await ctx.command(admin, '/hof area add plaza', /^Display area plaza .* counts as Hall now\.$/)
    const stand = { x: 105, y: FLOOR, z: 25 }
    await ctx.command(admin, `/setblock ${stand.x} ${stand.y} ${stand.z} minecraft:gold_block`, /^Changed the block/)
    await playTime(ctx, admin, 'Alex', 30)
    await ctx.command(admin, `/hof display add top podium play-time --at ${stand.x} ${stand.y} ${stand.z}`, /^Added the podium top/)
    assert(!await breakBlock(ctx, admin, 'Alex', stand), 'Alex can\'t break the podium\'s block')
    assert(await ctx.holds(admin, `block ${stand.x} ${stand.y} ${stand.z} minecraft:gold_block`), 'it is still there')
  }
}
