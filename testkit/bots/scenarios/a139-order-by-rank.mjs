// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A139 (M14). /hof gallery order season-3 by rank --dry-run lists the swaps and moves nothing;
// without it the best player's cell ends nearest the hub, with its contents. With order: rank the
// gallery is put in order by itself at cells.orderAt, and not while the decorating window is open.
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR, blockItems, buildBareGallery, owners } from '../lib/hall.mjs'
import { launchFrontier } from '../lib/zones.mjs'
import { standAt } from '../lib/visits.mjs'

export default {
  name: 'a139-order-by-rank',
  async run (ctx) {
    const admin = await ctx.admin()
    for (const name of ['Alex', 'Sam', 'Kim']) await ctx.join(name)
    await launchFrontier(ctx, admin)
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 3, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.rankBy deaths', /cells\.rankBy/)
    // Kim dies most, then Sam, then Alex; the hub is east, so c3 is nearest it.
    await ctx.advance(admin, 6 * SECOND)
    for (const name of ['Kim', 'Kim', 'Kim', 'Sam', 'Sam']) {
      await ctx.command(admin, `/kill ${name}`, new RegExp(`^Killed ${name}`))
      await ctx.sync(admin, [], 20)
    }
    await ctx.command(admin, '/hof cell assign season-3:c1 Kim', /^Assigned /)
    await ctx.command(admin, '/hof cell assign season-3:c2 Alex', /^Assigned /)
    await ctx.command(admin, '/hof cell assign season-3:c3 Sam', /^Assigned /)
    // Kim's cell has a chest of emeralds, which goes with her.
    const kims = { x: cells[0].x0 + 2, y: FLOOR, z: cells[0].z0 + 2 }
    await ctx.command(admin, `/setblock ${kims.x} ${kims.y} ${kims.z} minecraft:chest`, /^Changed the block/)
    await ctx.command(admin, `/item replace block ${kims.x} ${kims.y} ${kims.z} container.0 with minecraft:emerald 5`, /^Replaced /)

    await ctx.command(admin, '/hof gallery order season-3 by rank --dry-run', [/^season-3: 2 to do\.$/, /^swap c3 and c1$/], 20 * SECOND)
    let assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c1 === 'Kim', `a dry run moves nothing: ${JSON.stringify(assigned)}`)

    await ctx.command(admin, '/hof gallery order season-3 by rank', /^season-3: done \(2 swaps or moves\)\.$/, 30 * SECOND)
    assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c3 === 'Kim' && assigned.c2 === 'Sam' && assigned.c1 === 'Alex', `best nearest the hub: ${JSON.stringify(assigned)}`)
    const moved = { x: cells[2].x0 + 2, y: FLOOR, z: cells[2].z0 + 2 }
    assert(/emerald/.test(await blockItems(ctx, admin, moved) ?? ''), 'Kim\'s chest went with her')
    assert(await blockItems(ctx, admin, kims) === null, 'and is gone from c1')

    // With the window open, order: rank leaves a gallery alone, even at orderAt.
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 3 is open/)
    await ctx.command(admin, '/hof cell contents swap season-3:c3 season-3:c1', /^Swapped the contents /, 20 * SECOND)
    const file = 'world/dimensions/minecraft/overworld/seasons/galleries/season-3.yml'
    ctx.writeFile(file, ctx.readFile(file).replace(/^cells:/m, 'order: rank\ncells:'))
    await ctx.command(admin, '/season reload', /^Reloaded /)
    const now = new Date(Date.now() - 60_000)
    const hhmm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`
    await ctx.command(admin, `/season config set cells.orderAt "${hhmm}"`, /cells\.orderAt/)
    await ctx.advance(admin, 70 * SECOND)
    assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c1 === 'Kim', `not ordered while the window is open: ${JSON.stringify(assigned)}`)
  }
}
