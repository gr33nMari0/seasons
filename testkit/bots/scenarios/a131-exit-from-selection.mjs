// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A131 (1.8.4). With a selection in the hub's roof, bare /hof hall exit makes an exit area of the
// selection, and passing through it is leaving. here takes the block stood in and points at sel.
// The same holds for /hof hall spawn and a gallery's entry and exit.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { HOME, bed, hallToVisit, hof, move, standAt } from '../lib/visits.mjs'

function inBox (at, box) {
  return Math.floor(at.x) >= box.x1 && Math.floor(at.x) <= box.x2 && Math.floor(at.z) >= box.z1 && Math.floor(at.z) <= box.z2
}

export default {
  name: 'a131-exit-from-selection',
  async run (ctx) {
    const admin = await ctx.admin()
    const ann = await ctx.join('Ann')
    await hallToVisit(ctx, admin, { sealed: null })
    await bed(ctx, admin, { x: HOME.x + 1, y: FLOOR, z: HOME.z })

    // A hole in the hub's roof, selected with the wand's corners: bare exit takes it.
    await ctx.command(admin, `/hof sel pos1 12 ${FLOOR + 4} 27`, /^Corner 1: /)
    await ctx.command(admin, `/hof sel pos2 13 ${FLOOR + 4} 28`, /^Selected /)
    const using = ctx.waitForMessages(admin, /^Using your selection\./)
    await ctx.command(admin, '/hof hall exit', /^Added a Hall exit 12, -56, 27 to 13, -56, 28\.$/)
    await using

    // Flying up through it is leaving.
    await standAt(ctx, admin, 'Ann', HOME)
    await hof(ctx, ann, '/hof', /^Welcome to the Hall of Fame\./)
    await standAt(ctx, admin, 'Ann', { x: 12, y: FLOOR + 2, z: 27 })
    const told = ctx.waitForMessages(ann, /^Back where you left\.$/)
    await move(ctx, admin, 'Ann', { x: 12.5, y: FLOOR + 6, z: 27.5 }, 'fly')
    await told

    // here is always the block stood in, and points at sel while there is a selection.
    const pointed = ctx.waitForMessages(admin, /^Here is the block you stand in\. You have a selection: \/hof hall exit sel uses it\.$/)
    await ctx.command(admin, '/hof hall exit here', /./)
    await pointed

    // The Hall spawn and a gallery's entry and exit take the selection the same way.
    await ctx.command(admin, `/hof sel pos1 15 ${FLOOR} 21`, /^Corner 1: /)
    await ctx.command(admin, `/hof sel pos2 18 ${FLOOR} 24`, /^Selected /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now 15, -60, 21 to 18, -60, 24\.$/)
    await ctx.command(admin, `/hof sel pos1 21 ${FLOOR} 21`, /^Corner 1: /)
    await ctx.command(admin, `/hof sel pos2 23 ${FLOOR} 21`, /^Selected /)
    await ctx.command(admin, '/hof gallery entry season-2', /^Gallery season-2's entry is now 21, -60, 21 to 23, -60, 21\.$/)
    await standAt(ctx, admin, 'Ann', HOME)
    await hof(ctx, ann, '/hof 2', /^Welcome to the Hall of Fame\./)
    await ctx.eventually(async () => assert(inBox(await ctx.position(admin, 'Ann'), { x1: 21, x2: 23, z1: 21, z2: 21 }), 'Ann landed in the entry from the selection'))
    await ctx.command(admin, '/hof gallery exit season-2', /^Added an exit to gallery season-2: 21, -60, 21 to 23, -60, 21\.$/)

    // With no selection, bare exit takes a block, as before.
    await ctx.command(admin, '/hof sel clear', /^Selection cleared\.$/)
    await ctx.command(admin, '/hof hall exit', /^(Added a Hall exit at -?\d+, -?\d+, -?\d+\.|A Hall exit goes inside the hub\.|Look at a block within 6 blocks, or give its x y z\.)$/)
  }
}
