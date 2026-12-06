// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A108 (1.8.2). With the default hof.entry.anywhere (after-homecoming), /hof away from any bed is
// refused before Homecoming and works after it; hof.entry.anywhere: never refuses both.
import { FLOOR, buildBareGallery } from '../lib/hall.mjs'
import { HOME, hof, standAt } from '../lib/visits.mjs'
import { launchFrontier, waitForTitle } from '../lib/zones.mjs'

const NO_BED = /^You need to be within 3 blocks of a bed\.$/
const ARRIVED = /^Welcome to the Hall of Fame\. \/hof leave takes you back\.$/

export default {
  name: 'a108-hof-anywhere-after-homecoming',
  async run (ctx) {
    const admin = await ctx.admin()
    const visitor = await ctx.join('Visitor')
    await launchFrontier(ctx, admin)
    await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 1, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, `/forceload add ${HOME.x - 16} ${HOME.z - 16} ${HOME.x + 16} ${HOME.z + 16}`, /^(Marked|No chunks were marked)/)

    // Before Homecoming: no bed, no visit.
    await standAt(ctx, admin, 'Visitor', HOME)
    await hof(ctx, visitor, '/hof', NO_BED)

    // After Homecoming: from anywhere.
    const homecoming = waitForTitle(visitor, /Homecoming/, 30_000)
    await ctx.command(admin, '/season unlock homecoming', /^Homecoming! /)
    await homecoming
    await standAt(ctx, admin, 'Visitor', HOME)
    await hof(ctx, visitor, '/hof', ARRIVED)
    await hof(ctx, visitor, '/hof leave', /^Back where you left\.$/)

    // Turned off: the checks apply again.
    await ctx.command(admin, '/season config set hof.entry.anywhere never', /hof\.entry\.anywhere/)
    await standAt(ctx, admin, 'Visitor', HOME)
    await hof(ctx, visitor, '/hof', NO_BED)
  }
}
