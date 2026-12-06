// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A105 (1.8.2). Cells with bounds and nothing else, ranked, decorating with Homecoming, and no admin
// at any step: the dragon dies, Homecoming comes, and every player who played is dealt a cell by
// rank, each laid out by the default layout, figure and all. /season decorate status shows it.
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, figureAt, laidOut, owners } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

const TOLD = /^Your Hall of Fame cell for Season 3 is (c\d) in season-3\.$/

export default {
  name: 'a105-bare-cells-at-homecoming',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    await launchFrontier(ctx, admin)

    // Three bare cells running east from x 20; the Hall spawn is east of them, so c3 is nearest.
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 3, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.assignment ranked', /cells\.assignment/)
    await ctx.command(admin, '/season config set cells.rankBy deaths', /cells\.rankBy/)
    await ctx.command(admin, '/season config set decorating.opens homecoming', /decorating\.opens/)
    await ctx.command(admin, '/season zone until homecoming dragon', /^Homecoming now happens /)
    await ctx.command(admin, '/season status', /^3 cells of Season 3 get the default layout as they are dealt\.$/)

    // Sam dies twice and Alex once, past the arrival immunity after launch.
    await ctx.advance(admin, 6 * SECOND)
    for (const name of ['Sam', 'Sam', 'Alex']) {
      await ctx.command(admin, `/kill ${name}`, new RegExp(`^Killed ${name}`))
      await ctx.sync(admin, [], 20)
    }

    // The dragon dies: Homecoming, decorating, and the cells laid out and dealt.
    const samTold = ctx.waitForMessages(sam, TOLD, 40 * SECOND, 'Sam\'s cell')
    const alexTold = ctx.waitForMessages(alex, TOLD, 40 * SECOND, 'Alex\'s cell')
    await ctx.command(admin, '/execute in minecraft:the_end run forceload add -16 -16 16 16', /^(Marked|No chunks were marked)/)
    await ctx.command(admin, '/execute in minecraft:the_end run summon minecraft:ender_dragon 0 100 0 {Tags:["seasons_test"]}', /^Summoned /)
    await ctx.command(admin, '/kill @e[type=minecraft:ender_dragon,tag=seasons_test]', /^Killed /)
    const samCell = TOLD.exec(await samTold)[1]
    const alexCell = TOLD.exec(await alexTold)[1]
    assert(samCell === 'c3', `Sam, with the most deaths, has the cell nearest the hub: ${samCell}`)
    assert(alexCell === 'c2', `Alex is next: ${alexCell}`)
    const assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c3 === 'Sam' && assigned.c2 === 'Alex', `the gallery records it: ${JSON.stringify(assigned)}`)

    for (const cell of cells) {
      assert(await laidOut(ctx, admin, cell), `${cell.key} is laid out`)
    }
    await ctx.eventually(async () => assert(await figureAt(ctx, admin, cells[2].figure), 'Sam\'s figure stands in the middle of c3'))
    await ctx.command(admin, '/season decorate status', [/^Decorating, Season 3$/, /^Everyone who earned a cell has one\.$/])
  }
}
