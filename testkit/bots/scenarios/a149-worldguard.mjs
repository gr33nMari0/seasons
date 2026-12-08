// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins worldguard
// A149 (M15). With WorldGuard (and WorldEdit) installed, Seasons notices it at startup, /hof and the
// Hall's protection work as without it, and /season setup check says what to set beside it.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { liveGallery } from '../lib/live.mjs'
import { bed as placeBed } from '../lib/visits.mjs'

export default {
  name: 'a149-worldguard',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    assert(/worldguard is installed beside Seasons/.test(ctx.readFile('logs/latest.log')), 'Seasons noticed WorldGuard at startup')
    const cell = await liveGallery(ctx, admin)
    const alex = await ctx.join('Alex')
    await ctx.waitForMessages(alex, /^Your Hall of Fame cell for Season 3 is c1 in season-3\.$/, 20 * SECOND, 'Alex\'s cell')

    // /hof takes Alex to the Hall from beside a bed, and the Hall stops Alex breaking its floor.
    const out = await ctx.position(admin, 'Alex')
    const bed = { x: Math.floor(out.x) + 1, y: Math.floor(out.y), z: Math.floor(out.z) }
    await placeBed(ctx, admin, bed)
    await ctx.command(alex, '/hof', /./)
    await ctx.eventually(async () => {
      const at = await ctx.position(admin, 'Alex')
      assert(at.x >= 64 && at.x <= 76 && at.z >= 20 && at.z <= 30, `Alex is in the hub: ${JSON.stringify(at)}`)
    }, 15 * SECOND)
    await ctx.command(admin, `/scenario break Alex 70 ${FLOOR - 1} 25`, /(refused|cancelled|Can't|was not)/i)

    // The setup check names WorldGuard and says what to set.
    await ctx.command(admin, '/season setup check', /WorldGuard is installed\. Leave the Hall out of its regions/, 20 * SECOND)
    assert(cell.figure, 'the gallery stands')
  }
}
