// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A106 (1.8.2). While the season is played, an owned cell shows its owner's figure, in their skin,
// to everyone, with a plaque saying the season is in progress; moving the figure's anchor draws it
// again where it now stands. At the season's end the archive takes its place in the same cell.
import { assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, figureAt, selectorData } from '../lib/hall.mjs'
import { plain } from '../lib/museum.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

async function plaque (ctx, admin, at) {
  const data = await selectorData(ctx, admin, `@e[type=minecraft:text_display,x=${at.x + 0.5},y=${at.y + 1},z=${at.z + 0.5},distance=..2.5,limit=1,sort=nearest]`, 'text')
  return data === null ? null : plain(data)
}

export default {
  name: 'a106-in-progress-figure',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await launchFrontier(ctx, admin)
    const [cell] = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 1, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    // The skin-only figure of 1.8.2; live figures are M14's default (A135).
    await ctx.command(admin, '/season config set cells.inProgressFigure skin', /cells\.inProgressFigure/)

    const told = ctx.waitForMessages(alex, /^Your Hall of Fame cell for Season 3 is c1 in season-3\.$/, 20_000, 'Alex\'s cell')
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 3 is open/)
    await told

    // Everyone sees Alex's figure in the middle of the cell, and the plaque behind it.
    await ctx.eventually(async () => assert(await figureAt(ctx, admin, cell.figure), 'Alex\'s figure stands in c1'))
    await ctx.eventually(async () => {
      const text = await plaque(ctx, admin, cell.plaque)
      assert(text && text.includes('Season 3 in progress'), `the plaque says the season is in progress: ${text}`)
    })

    // The figure moves with its anchor, as it does with the owner's kit.
    const moved = { x: cell.figure.x - 1, y: FLOOR, z: cell.figure.z - 1 }
    await ctx.command(admin, `/hof cell anchor move ${cell.key} figure ${moved.x} ${moved.y} ${moved.z}`, /^Moved season-3:c1's figure anchor to /)
    await ctx.eventually(async () => assert(await figureAt(ctx, admin, moved), 'the figure stands where its anchor went'))
    assert(!await figureAt(ctx, admin, cell.figure), 'and no longer where it was')

    // The end: Alex is archived, and the archive's figure stands there instead.
    await ctx.command(admin, '/season end --now', /^Ending Season 3 now/)
    await ctx.waitForMessages(admin, /^Season 3 has ended\./, 30_000)
    await ctx.eventually(async () => {
      const text = await plaque(ctx, admin, cell.plaque)
      assert(text && !text.includes('in progress'), `the plaque is the archive's now: ${text}`)
    }, 30_000)
    await ctx.eventually(async () => assert(await figureAt(ctx, admin, moved), 'Alex\'s archived figure stands in c1'))
  }
}
