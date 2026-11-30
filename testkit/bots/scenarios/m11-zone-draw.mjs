// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins bluemap
// Drawing zones (M11 plan, Z1 to Z3; questions 394 to 396). An admin walks an outline corner by
// corner, with the command and the wand: it is a draft, shown on BlueMap and locking nothing, until
// confirmed, and then nobody walks in. A zone around the spawn can be drafted but not confirmed. A
// square minus a circle locks the ring and not the middle. A group unlocks with one command. A
// code carries a shape to another id.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { bluemap, describe, markersIn } from '../lib/map.mjs'
import { move, standAt, waitNear } from '../lib/visits.mjs'
import { click, giveWand } from '../lib/wand.mjs'
import { forceload } from '../lib/zones.mjs'

const OVERWORLD = 'minecraft:overworld'
const SPAWN = { x: 3000, y: FLOOR, z: 0 }
const AT = { x: 400, y: FLOOR, z: 400 }

export default {
  name: 'm11-zone-draw',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Visitor')
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    await forceload(ctx, admin, SPAWN, 8)
    await forceload(ctx, admin, AT, 60)
    await standAt(ctx, admin, 'SeasonsAdmin', SPAWN)
    await ctx.command(admin, '/season spawn set', /^Season 3's spawn is now /)

    // Walked: two corners where the admin stands, one typed, one by the wand, one taken back.
    await standAt(ctx, admin, 'SeasonsAdmin', AT)
    await ctx.command(admin, '/season zone corner', /^You aren't drawing a zone/)
    await ctx.command(admin, '/season zone draw shore', /^Drawing shore: /)
    await ctx.command(admin, '/season zone corner', /^Corner 1 at 400, 400\.$/)
    await ctx.command(admin, '/season zone corner 430 400', /^Corner 2 at 430, 400\.$/)
    await ctx.command(admin, '/season zone done', /^A zone needs at least 3 corners\.$/)
    await ctx.command(admin, '/season zone corner 900 900', /^Corner 3 /)
    await ctx.command(admin, '/season zone back', /^Took the last corner away: 2 left\.$/)
    await giveWand(ctx, admin)
    const third = ctx.waitForMessages(admin, /^Corner 3 at 430, 430\.$/)
    await click(ctx, admin, 'SeasonsAdmin', { x: 430, y: FLOOR - 1, z: 430 }, { sneak: true })
    await third
    await ctx.command(admin, '/season zone done', [/^Draft shore: a polygon of 3 corners/, /^It covers about /, /^No spawn, candidate or Hall is in it\.$/])
    await ctx.command(admin, '/season zone list', /^Draft shore: /)
    await ctx.eventually(async () => {
      const over = markersIn(await bluemap(ctx, admin), OVERWORLD)
      assert(over.get('seasons/draft-shore')?.label === 'shore: being drawn, not in force', `the draft is on the map: ${describe(over)}`)
      assert(over.get('seasons/draft-shore').points === 3, 'with its corners')
    }, 15_000)
    await ctx.command(admin, '/season zone confirm', /^Added zone shore: a polygon of 3 corners in minecraft:overworld, /)

    // Around the spawn: drafted, said so, and never confirmed.
    await ctx.command(admin, '/season zone add round polygon 2990 -10 3010 -10 3010 10 2990 10', /^In it: Season 3's spawn\.$/)
    await ctx.command(admin, '/season zone confirm round', /^That zone would hold Season 3's spawn /)
    await ctx.command(admin, '/season zone discard round', /^Dropped draft round\.$/)

    // A square minus a circle, from drafts; grouped with the shore.
    await ctx.command(admin, '/season zone add square box 500 -64 500 560 319 560', /^Draft square: /)
    await standAt(ctx, admin, 'SeasonsAdmin', { x: 530, y: FLOOR, z: 530 })
    await ctx.command(admin, '/season zone add hole cylinder 12', /^Draft hole: /)
    await ctx.command(admin, '/season zone add ring difference square minus hole', /^Draft ring: a box .* without a cylinder /)
    await ctx.command(admin, '/season zone confirm ring', /^Added zone ring: /)
    await ctx.command(admin, '/season zone discard square', /^Dropped draft square\.$/)
    await ctx.command(admin, '/season zone discard hole', /^Dropped draft hole\.$/)
    await ctx.command(admin, '/season zone group shore coast', /^Zone shore is in group coast: /)
    await ctx.command(admin, '/season zone group ring coast', /^Zone ring is in group coast: /)

    // A code, pasted under another id.
    const line = await ctx.command(admin, '/season zone code shore', /^Zone shore's code/)
    const code = /SZ1\.\S+/.exec(line)[0]
    await ctx.command(admin, `/season zone paste copy ${code}`, /^Draft copy: a polygon of 3 corners/)
    await ctx.command(admin, `/season zone paste cut ${code.slice(0, 30)}`, /^That isn't a whole zone code\./)
    await ctx.command(admin, '/season zone discard copy', /^Dropped draft copy\.$/)

    // In force after launch.
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ctx.waitForMessages(admin, /^Season 2 has ended\./, 20_000)
    await ctx.command(admin, '/season launch', /^Season 3 has begun!$/, 30_000)
    await ctx.eventually(async () => {
      const over = markersIn(await bluemap(ctx, admin), OVERWORLD)
      assert(over.get('seasons/zone-ring')?.holes === 1, `the ring has its hole: ${describe(over)}`)
      assert(over.get('seasons/zone-shore')?.label === 'coast: locked until Homecoming', `the group names its zones: ${describe(over)}`)
      assert(![...over.keys()].some((k) => k.startsWith('seasons/draft-')), 'no draft is left')
    }, 15_000)
    const outside = { x: 380, y: FLOOR, z: 400 }
    await standAt(ctx, admin, 'Visitor', outside)
    await move(ctx, admin, 'Visitor', { x: 425.5, y: FLOOR, z: 410.5 }, 'walk')
    await waitNear(ctx, admin, 'Visitor', { x: 380.5, y: FLOOR, z: 400.5 })
    // The dent of the triangle is outside it.
    await move(ctx, admin, 'Visitor', { x: 402.5, y: FLOOR, z: 420.5 }, 'walk')
    await waitNear(ctx, admin, 'Visitor', { x: 402.5, y: FLOOR, z: 420.5 })
    // The middle of the ring is open; the ring isn't.
    await standAt(ctx, admin, 'Visitor', { x: 530, y: FLOOR, z: 530 })
    await move(ctx, admin, 'Visitor', { x: 550.5, y: FLOOR, z: 530.5 }, 'walk')
    await waitNear(ctx, admin, 'Visitor', { x: 530.5, y: FLOOR, z: 530.5 })

    await ctx.command(admin, '/season unlock coast', /^Zone coast is unlocked/)
    await move(ctx, admin, 'Visitor', { x: 550.5, y: FLOOR, z: 530.5 }, 'walk')
    await waitNear(ctx, admin, 'Visitor', { x: 550.5, y: FLOOR, z: 530.5 })
  }
}
