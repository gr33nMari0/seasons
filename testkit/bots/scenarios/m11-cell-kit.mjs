// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The cell kit (M11 plan, H5; questions 390). While they decorate, an owner standing in their cell
// gets a kit, sees a preview of their figure nobody else does, moves the figure and places an
// archive their cell lacks. It works in no other cell, and is taken back when they leave the cell,
// so no kit is ever archived.
import { assert } from '../lib/context.mjs'
import { FLOOR, buildGallery, visit } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { anchorMenu, cellInFile, choices, click, pickAnchor } from '../lib/wand.mjs'

export default {
  name: 'm11-cell-kit',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const cells = await buildGallery(ctx, admin, { cells: 2 })
    await ctx.command(admin, '/hof cell unanchor season-2:c1 archive', /^Removed /)
    await ctx.command(admin, '/hof cell assign season-2:c1 Alex', /^Assigned /)
    await visit(ctx, admin, 'Alex', cells[0])
    await ctx.command(alex, '/hof kit', /^The kit works in your own cell, while you may decorate it\.$/)

    const told = ctx.waitForMessages(alex, [/^Build anything in your cell\./, /^Still to place: archive\.$/])
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 2 is open/)
    await told
    await ctx.command(alex, '/hof kit', /^Here is your cell kit\./)
    await ctx.command(alex, '/hof kit', /^You have a cell kit already\.$/)
    // The preview stands at the figure anchor, for Alex only: no archive, so nothing else is there.
    const figure = cells[0].figure
    await ctx.eventually(async () => assert(await ctx.holds(admin, `entity @e[type=minecraft:mannequin,x=${figure.x},y=${figure.y},z=${figure.z},dx=0,dy=1,dz=0]`), 'the preview stands there'))

    const spot = { x: cells[0].x0 + 1, y: FLOOR - 1, z: cells[0].z0 + 3 }
    const menu = await anchorMenu(ctx, admin, alex, spot)
    assert(JSON.stringify(choices(menu)) === JSON.stringify(['figure', 'plaque', 'archive', 'entry']), `the kit offers what an owner may place: ${choices(menu)}`)
    await pickAnchor(ctx, alex, 'figure', /^Moved season-2:c1's figure anchor to /)
    const moved = cellInFile(ctx, 'c1').anchors.find((a) => a.type === 'figure')
    assert(moved.x === spot.x && moved.z === spot.z, `the figure moved: ${JSON.stringify(moved)}`)
    await anchorMenu(ctx, admin, alex, spot)
    await pickAnchor(ctx, alex, 'archive', /^Added an archive anchor to season-2:c1 at /)

    // Not in someone else's cell.
    const refused = ctx.waitForMessages(alex, /^That isn't in your cell\.$/)
    await click(ctx, admin, 'Alex', { x: cells[1].x0 + 1, y: FLOOR - 1, z: cells[1].z0 + 3 })
    await refused

    // Out of the cell, the kit is put away.
    const away = ctx.waitForMessages(alex, /^Your cell kit is put away\.$/)
    await standAt(ctx, admin, 'Alex', { x: 100, y: FLOOR, z: 100 })
    await away
    assert(await ctx.itemCount(admin, 'Alex') === 0, 'no kit is left')
  }
}
