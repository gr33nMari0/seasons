// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A107 (1.8.2). The window is open and nobody was dealt a cell, because the cells had no figures
// and the layout was off. An admin places a figure by hand in each cell, turns the layout on and
// deals: the figures stay where they were placed and the other anchors appear. After a cell nearer
// the hub is added, redealing puts the best untouched player there; a cell built in stays put.
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, laidOut, owners } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

export default {
  name: 'a107-deal-by-hand',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await ctx.join('Sam')
    await launchFrontier(ctx, admin)
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 2, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.assignment ranked', /cells\.assignment/)
    await ctx.command(admin, '/season config set cells.rankBy deaths', /cells\.rankBy/)
    await ctx.command(admin, '/season config set cells.defaultLayout none', /cells\.defaultLayout/)
    await ctx.advance(admin, 6 * SECOND)
    for (const name of ['Sam', 'Sam', 'Alex']) {
      await ctx.command(admin, `/kill ${name}`, new RegExp(`^Killed ${name}`))
      await ctx.sync(admin, [], 20)
    }

    // The window opens, and once everyone is ranked admins hear nobody could be dealt a cell.
    const none = ctx.waitForMessages(admin, /^3 players who played Season 3 have no cell, and none is free/, 30 * SECOND, 'the empty deal')
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 3 is open/)
    await none
    // Alex, Sam and the admin played; none has a cell.
    await ctx.command(admin, '/season decorate status', [/^3 earned a cell and have none: /, /have no figure anchor, and cells\.defaultLayout is none/])

    // A figure placed by hand in each cell, the layout turned on, then a deal.
    const placed = cells.map((cell) => ({ x: cell.x0 + 1, y: FLOOR, z: cell.z0 + 1 }))
    for (const [i, cell] of cells.entries()) {
      await ctx.command(admin, `/hof cell anchor ${cell.key} figure ${placed[i].x} ${placed[i].y} ${placed[i].z}`, new RegExp(`^Added a figure anchor to ${cell.key} at `))
    }
    await ctx.command(admin, '/season config set cells.defaultLayout auto', /cells\.defaultLayout/)
    // Cells with a figure are dealt as they are; laying them out adds what they lack.
    await ctx.command(admin, '/hof cell layout season-3', /^2 cells are shown as outlines\./)
    await ctx.command(admin, '/hof cell layout confirm', /^Laid out 2 cells\.$/)
    await ctx.command(admin, '/season decorate deal --dry-run', [/^A deal now would give 2 cells:$/, /^• Sam → season-3:c2$/])
    await ctx.command(admin, '/season decorate deal', /^Dealt 2 cells:$/, 20 * SECOND)
    let assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c2 === 'Sam' && assigned.c1 === 'Alex', `dealt by rank: ${JSON.stringify(assigned)}`)
    for (const [i, cell] of cells.entries()) {
      assert(await laidOut(ctx, admin, cell), `${cell.key} gained its archive and trophy`)
      await ctx.eventually(async () => assert(await ctx.holds(admin, `entity @e[type=minecraft:mannequin,x=${placed[i].x},y=${placed[i].y},z=${placed[i].z},dx=0,dy=1,dz=0]`), `${cell.key}'s figure stands where it was placed`))
    }

    // Alex builds in her cell; a cell nearer the hub is added; then a redeal.
    await ctx.command(admin, `/setblock ${cells[0].x0 + 1} ${FLOOR + 2} ${cells[0].z0 + 4} minecraft:oak_planks`, /^Changed the block/)
    await ctx.command(admin, '/hof cell new season-3 c3', /^Created cell c3 in gallery season-3\.$/)
    await ctx.command(admin, `/hof cell bounds season-3:c3 32 ${FLOOR} 23 36 ${FLOOR + 4} 27`, /^Cell season-3:c3 now spans /)
    await ctx.command(admin, '/season decorate redeal', [/^Took back 1 cells\.$/, /^• season-3:c1 is kept: something was built in it since it was dealt$/, /^Dealt 2 cells:$/], 20 * SECOND)
    const all = [...cells, { id: 'c3' }]
    assigned = await owners(ctx, admin, 'season-3', all)
    assert(assigned.c3 === 'Sam', `Sam has the new cell nearest the hub: ${JSON.stringify(assigned)}`)
    assert(assigned.c1 === 'Alex', `Alex's decorated cell stays hers: ${JSON.stringify(assigned)}`)
    assert(assigned.c2 === admin.username, `the admin, with no deaths, has the cell left: ${JSON.stringify(assigned)}`)
  }
}
