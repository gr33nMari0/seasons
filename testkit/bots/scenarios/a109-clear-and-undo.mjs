// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A109 (1.8.2). Clearing a cell holding a filled chest is refused and names the chest. Clearing an
// empty one and putting it back restores it block for block, and the clear a deal made on its own,
// laying out a cell nobody owned, is put back the same way.
import { assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, laidOut } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

export default {
  name: 'a109-clear-and-undo',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await launchFrontier(ctx, admin)
    const [cell] = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 1, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    const chest = { x: cell.x0 + 1, y: FLOOR, z: cell.z0 + 1 }
    const stone = { x: cell.x0 + 3, y: FLOOR + 1, z: cell.z0 + 1 }
    const isStone = () => ctx.holds(admin, `block ${stone.x} ${stone.y} ${stone.z} minecraft:stone`)

    // A chest with something in it: refused, and named.
    await ctx.command(admin, `/setblock ${chest.x} ${chest.y} ${chest.z} minecraft:chest`, /^Changed the block/)
    await ctx.command(admin, `/item replace block ${chest.x} ${chest.y} ${chest.z} container.0 with minecraft:diamond 3`, /^Replaced /)
    await ctx.command(admin, `/hof cell clear ${cell.key}`, new RegExp(`^Cell ${cell.key} isn't cleared: minecraft:chest at ${chest.x} ${chest.y} ${chest.z} holds something\\. Take it out first\\.$`))
    assert(await ctx.holds(admin, `block ${chest.x} ${chest.y} ${chest.z} minecraft:chest`), 'the chest is still there')

    // Emptied: cleared, then put back block for block.
    await ctx.command(admin, `/setblock ${chest.x} ${chest.y} ${chest.z} minecraft:air`, /^Changed the block/)
    await ctx.command(admin, `/setblock ${stone.x} ${stone.y} ${stone.z} minecraft:stone`, /^Changed the block/)
    await ctx.command(admin, `/hof cell clear ${cell.key}`, new RegExp(`^Cleared cell ${cell.key}\\.$`))
    assert(!await isStone(), 'the clear took the stone')
    await ctx.command(admin, `/hof cell clear undo ${cell.key}`, new RegExp(`^Put cell ${cell.key} back as it was\\.$`))
    assert(await isStone(), 'the undo put the stone back')

    // A deal clears and lays out the cell nobody owned; that is put back the same way.
    await ctx.command(admin, '/season decorate open', /^The decorating window for Season 3 is open/)
    await ctx.eventually(async () => assert(await laidOut(ctx, admin, cell), 'the deal laid the cell out'))
    assert(!await isStone(), 'laying out cleared it first')
    await ctx.command(admin, `/hof cell clear undo ${cell.key}`, new RegExp(`^Put cell ${cell.key} back as it was\\.$`))
    assert(await isStone(), 'the stone is back')
    assert(!await laidOut(ctx, admin, cell), 'and the layout\'s blocks are gone')
  }
}
