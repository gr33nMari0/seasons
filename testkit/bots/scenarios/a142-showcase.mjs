// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A142 (M14). A showcase: play-time gallery shows the leaders' live figures in its cells, the
// nearest the hub first, follows the ranking with no block changed, and at the season's end deals
// each the cell that showed them.
import { assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, owners } from '../lib/hall.mjs'
import { plaqueText } from '../lib/live.mjs'
import { hub, playTime } from '../lib/displays.mjs'
import { standAt } from '../lib/visits.mjs'

export default {
  name: 'a142-showcase',
  timeoutMs: 180_000,
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await ctx.join('Sam')
    await hub(ctx, admin)
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 2, x: 20, z: 20 })
    await ctx.command(admin, '/hof cell layout season-3', /^2 cells are shown as outlines\./)
    await ctx.command(admin, '/hof cell layout confirm', /^Laid out 2 cells\.$/)
    await playTime(ctx, admin, 'Alex', 100)
    await playTime(ctx, admin, 'Sam', 200)
    await playTime(ctx, admin, admin.username, 1)
    await ctx.command(admin, '/hof gallery showcase season-3 play-time', /^season-3 is a showcase of play-time now/)
    await standAt(ctx, admin, admin.username, { x: 32, y: FLOOR, z: 18 })
    const [c1, c2] = cells
    // The hub is east: c2 is nearest it, so it shows the leader.
    await ctx.eventually(async () => {
      assert(/Sam · Season 3/.test(await plaqueText(ctx, admin, c2.plaque) ?? ''), 'c2 shows Sam')
      assert(/Alex · Season 3/.test(await plaqueText(ctx, admin, c1.plaque) ?? ''), 'c1 shows Alex')
    }, 30_000)

    await playTime(ctx, admin, 'Alex', 400)
    await ctx.eventually(async () => assert(/Alex · Season 3/.test(await plaqueText(ctx, admin, c2.plaque) ?? ''), 'Alex leads now, in c2'), 70_000)
    let assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c1 === null && assigned.c2 === null, `nobody owns a showcase's cells: ${JSON.stringify(assigned)}`)

    await ctx.command(admin, '/season end --now', /^Ending Season 3 now/)
    await ctx.waitForMessages(admin, /^Season 3 has ended\./, 60_000)
    assigned = await owners(ctx, admin, 'season-3', cells)
    assert(assigned.c2 === 'Alex' && assigned.c1 === 'Sam', `each is dealt the cell that showed them: ${JSON.stringify(assigned)}`)
  }
}
