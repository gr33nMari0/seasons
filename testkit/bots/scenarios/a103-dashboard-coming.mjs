// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A103 (1.8.0). The dashboard says what's coming: the banner counts down to the End opening, the
// rules list the End with its dimension and countdown and Homecoming waiting for the dragon, the
// glance no longer says no Homecoming is planned, and a toast says the End is open when it opens.
// The Hall page opens on the season being played, its plan lying flat with the hub marked, under a
// map of the whole Hall.
import { HOUR, MINUTE, SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildGallery } from '../lib/hall.mjs'
import { dashboard, openPage } from '../lib/browser.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

export default {
  name: 'a103-dashboard-coming',
  timeoutMs: 4 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    const { origin } = await dashboard(ctx, admin)
    await launchFrontier(ctx, admin)

    // Season 3's wing runs west to east with the Hall spawn west of it; a Season 4 wing is ready too.
    await buildGallery(ctx, admin, { id: 'season-3', season: 3, cells: 3, x: 20, z: 20 })
    await buildGallery(ctx, admin, { id: 'season-4', season: 4, cells: 3, x: 20, z: 60 })
    await standAt(ctx, admin, admin.username, { x: 10, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 4 ${FLOOR - 1} 20 16 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)

    await ctx.command(admin, '/season zone until homecoming dragon 15m', /^Homecoming now happens 15 minutes after the dragon is killed\./)
    await ctx.command(admin, '/season zone add end y-above -64 --in the_end --now', /^Added zone end: /)
    await ctx.command(admin, `/season zone until end date ${ctx.isoIn(2 * HOUR).replace(/\.\d+Z$/, 'Z')}`, /^Zone end now opens on /)

    const page = await openPage(ctx, origin, '/')
    const bar = page.page.locator('.next-bar')
    await bar.waitFor({ state: 'visible', timeout: 30 * SECOND })
    await ctx.eventually(async () => assert(/The end opens in 1h 5\dm/.test(await bar.innerText()), `the banner counts down: ${await bar.innerText()}`), 30 * SECOND)
    const rules = await page.waitForWidget('rules', /The End/)
    assert(/end/.test(rules) && /The end opens in/.test(rules), `the rules show the End's countdown: ${rules}`)
    assert(/Homecoming 15m after the dragon falls/.test(rules), `the rules say what Homecoming waits for: ${rules}`)
    const glance = await page.waitForWidget('server-glance', /Homecoming/)
    assert(!/No Homecoming planned/.test(glance) && /15m after the dragon falls/.test(glance), `the glance: ${glance}`)

    // The End opens: a toast says so.
    await ctx.command(admin, '/season unlock end --countdown 3s', /^Counting down to unlocking end: 3 seconds\./)
    const toast = page.page.locator('.toast', { hasText: 'The end is open!' })
    await toast.waitFor({ state: 'visible', timeout: 30 * SECOND })

    // The Hall page opens on Season 3, not the Season 4 being prepared.
    await page.goto('/hall')
    const hall = await page.waitForWidget('hall', /Season 3/)
    assert(/Hall of Fame · Season 3/.test(hall), `the Hall opens on the season being played: ${hall}`)
    const plan = page.page.locator('[data-widget="hall"] .floor-plan svg').first()
    const box = await plan.getAttribute('viewBox')
    const [, , w, h] = box.split(' ').map(Number)
    assert(w > h, `the plan lies flat: ${box}`)
    assert(await page.page.locator('[data-widget="hall"] .floor-plan .plan-hub').count() > 0, 'the plan marks the hub')
    const map = page.page.locator('[data-widget="hall"] .hall-map')
    await map.waitFor({ state: 'visible', timeout: 15 * SECOND })
    assert(/Season 4/.test(await map.innerText()) || await page.page.locator('.hall-map text', { hasText: 'Season 4' }).count() > 0, 'the map shows the Season 4 wing too')
  }
}
