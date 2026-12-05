// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A102 (1.8.0). Homecoming a while after the dragon, then the decorating window with it: what's
// coming is said in game before, Homecoming comes by itself, everyone hears decorating is open, and
// each player's cell follows the ranking, the best nearest the hub (here, by deaths).
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildGallery, owners } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier, waitForTitle } from '../lib/zones.mjs'

const TOLD = /^Your Hall of Fame cell for Season 3 is (c\d) in season-3\.$/

export default {
  name: 'a102-decorating-at-homecoming',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    await launchFrontier(ctx, admin)

    // Four cells running east from x 20; the Hall spawn is east of them, so c4 is nearest.
    const cells = await buildGallery(ctx, admin, { id: 'season-3', season: 3, cells: 4, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.assignment ranked', /cells\.assignment/)
    await ctx.command(admin, '/season config set cells.rankBy deaths', /cells\.rankBy/)
    await ctx.command(admin, '/season config set decorating.opens homecoming', /decorating\.opens/)
    await ctx.command(admin, '/season zone until homecoming dragon 30s', /^Homecoming now happens 30 seconds after the dragon is killed\./)

    // Sam dies twice and Alex once, past the arrival immunity after launch.
    await ctx.advance(admin, 6 * SECOND)
    for (const name of ['Sam', 'Sam', 'Alex']) {
      await ctx.command(admin, `/kill ${name}`, new RegExp(`^Killed ${name}`))
      await ctx.sync(admin, [], 20)
    }
    await ctx.command(admin, '/season info', [/^What's next this season:$/, /^Homecoming 30 seconds after the dragon falls$/, /^Decorating opens at Homecoming$/])

    // The dragon dies: the wait, then Homecoming, and decorating with it.
    const wait = ctx.waitForMessages(alex, /^Homecoming in 30 seconds!$/, 20 * SECOND, 'the wait')
    await ctx.command(admin, '/execute in minecraft:the_end run forceload add -16 -16 16 16', /^(Marked|No chunks were marked)/)
    await ctx.command(admin, '/execute in minecraft:the_end run summon minecraft:ender_dragon 0 100 0 {Tags:["seasons_test"]}', /^Summoned /)
    await ctx.command(admin, '/kill @e[type=minecraft:ender_dragon,tag=seasons_test]', /^Killed /)
    await wait

    const homecoming = waitForTitle(alex, /Homecoming/, 30 * SECOND)
    const decorating = ctx.waitForMessages(alex, /^Decorating is open! Everyone who played Season 3 has a cell/, 40 * SECOND, 'decorating opens')
    const samTold = ctx.waitForMessages(sam, TOLD, 40 * SECOND, 'Sam\'s cell')
    const alexTold = ctx.waitForMessages(alex, TOLD, 40 * SECOND, 'Alex\'s cell')
    await ctx.advance(admin, 31 * SECOND)
    await homecoming
    await decorating
    const samCell = TOLD.exec(await samTold)[1]
    const alexCell = TOLD.exec(await alexTold)[1]
    assert(samCell === 'c4', `Sam, with the most deaths, has the cell nearest the hub: ${samCell}`)
    assert(alexCell === 'c3', `Alex is next: ${alexCell}`)
    const assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c4 === 'Sam' && assigned.c3 === 'Alex', `the gallery records it: ${JSON.stringify(assigned)}`)
    await ctx.command(admin, '/season info', /^Decorating is open: \/hof takes you to the Hall$/)
  }
}
