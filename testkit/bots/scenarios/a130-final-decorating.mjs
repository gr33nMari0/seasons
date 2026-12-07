// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A130 (1.8.4). With lateCells: final and finalStarts: before-end: /season decorate final --dry-run
// lists who it would deal; deal --late deals the late player without starting it, and undeal takes
// that deal back. An end planned 3 days out starts final decorating at once, announced once, and
// moving the end later doesn't start it again.
import { DAY, HOUR, SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, owners } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

export default {
  name: 'a130-final-decorating',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await launchFrontier(ctx, admin)
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 4, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.assignment ranked', /cells\.assignment/)
    await ctx.command(admin, '/season config set decorating.lateCells final', /decorating\.lateCells/)
    await ctx.command(admin, '/season config set decorating.finalStarts before-end', /decorating\.finalStarts/)
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 3 is open/)
    await ctx.eventually(async () => {
      const dealt = await owners(ctx, admin, 'season-3', cells)
      assert(Object.values(dealt).includes('Alex'), `Alex is dealt a cell: ${JSON.stringify(dealt)}`)
    })

    // Kim first plays after the window opened: she waits.
    await ctx.advance(admin, HOUR)
    const kim = await ctx.join('Kim')
    await ctx.sync(admin, [kim], 40)
    await ctx.command(admin, '/season decorate final --dry-run', [/^A deal now would give 1 cells:$/, /^• Kim → season-3:c\d$/])
    await ctx.command(admin, '/season decorate deal --dry-run', /^Nobody is waiting for a cell, or no cell is free\.$/)

    // deal --late deals her without starting final decorating; undeal takes it back.
    await ctx.command(admin, '/season decorate deal --late', [/^Dealt 1 cells:$/, /^• Kim → season-3:c\d$/], 20 * SECOND)
    await ctx.command(admin, '/season decorate status', /^Final decorating starts by decorating\.finalBefore before the end/)
    await ctx.command(admin, '/season decorate undeal', /^Took back 1 cells\.$/, 20 * SECOND)
    let assigned = await owners(ctx, admin, 'season-3', cells)
    assert(!Object.values(assigned).includes('Kim'), `Kim's cell was taken back: ${JSON.stringify(assigned)}`)
    await ctx.command(admin, '/season decorate status', /^1 first played after decorating opened and get a cell in final decorating: Kim\./)

    // An end 3 days out is closer than finalBefore: final decorating starts at once.
    const started = ctx.waitForMessages(alex, /^Final decorating has started: Season 3 ends in 3 days\./, 30 * SECOND, 'the start')
    await ctx.command(admin, `/season schedule end ${ctx.isoIn(3 * DAY)}`, /./)
    await started
    await ctx.eventually(async () => {
      assigned = await owners(ctx, admin, 'season-3', cells)
      assert(Object.values(assigned).includes('Kim'), `Kim is dealt in final decorating: ${JSON.stringify(assigned)}`)
    })

    // Moving the end later doesn't start it again.
    const again = ctx.expectNoMessage(alex, /^Final decorating has started/, 5 * SECOND)
    await ctx.command(admin, `/season schedule end ${ctx.isoIn(20 * DAY)}`, /./)
    await ctx.advance(admin, 2 * SECOND)
    await again
    await ctx.command(admin, '/season decorate final', /^Final decorating has already started this season\.$/)
  }
}
