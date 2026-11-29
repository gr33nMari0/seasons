// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Seasons Web's history store (M10 plan, R7) and the widgets drawn from it (R5, R6, R8, R9). Samples
// of who's online and each online player's headline stats go to small daily files; the online
// counts are public, a player's own history is theirs, and someone hidden with /web privacy is left
// out of what others see. history.enabled: false stops the sampling. The page draws the online
// chart and busiest hours, My season's sparklines, the Hall's floor plan and the admins' notices,
// and an admin's health widget charts TPS.
import { MINUTE, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { buildGallery } from '../lib/hall.mjs'
import { WebClient, login, uuid } from '../lib/web.mjs'

const HISTORY = 'world/dimensions/minecraft/overworld/seasons-web/history'

const NOTICES = [
  'notices:',
  '  - { title: "Rollover party", text: "Saturday at 7 pm in the Hall." }',
  '  - { title: "Old news", text: "Gone already.", until: "2020-01-01T00:00:00Z" }',
  ''
].join('\n')

async function sample (ctx, admin) {
  return ctx.command(admin, '/scenario web sample', /^Sampled: \d+ online, \d+ players?$/)
}

export default {
  name: 'm10-history',
  timeoutMs: 6 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    const { origin } = await dashboard(ctx, admin, NOTICES)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    await ctx.command(admin, '/kill Alex', /Killed Alex/)
    await buildGallery(ctx, admin, { cells: 2 })

    // Three samples an hour apart.
    await sample(ctx, admin)
    await ctx.advance(admin, 60 * MINUTE)
    await ctx.command(admin, '/kill Alex', /Killed Alex/)
    await sample(ctx, admin)
    await ctx.advance(admin, 60 * MINUTE)
    await sample(ctx, admin)
    await ctx.eventually(async () => {
      const files = ctx.listFiles(HISTORY)
      assert(files.some((f) => /^online-\d{4}-\d{2}-\d{2}\.jsonl$/.test(f)) && files.some((f) => /^players-\d{4}-\d{2}-\d{2}\.jsonl$/.test(f)),
        `daily files: ${JSON.stringify(files)}`)
    })

    // Online counts: public, counts only.
    const visitor = new WebClient(ctx)
    const online = await visitor.get('/api/v1/history/online?range=24h')
    assert(online.status === 200, `online history: ${online.status} ${online.text}`)
    assert(online.json.points.length >= 3 && online.json.points.every((p) => typeof p.t === 'string' && p.v >= 2), `the counts: ${online.text}`)
    assert(online.json.hours.length === 24, 'busiest hours, one per hour')
    assert(!/Alex|Sam/.test(online.text), 'counts only, no names')
    assert((await visitor.get('/api/v1/history/online?range=forever')).status === 400, 'an unknown range is refused')

    // A player's own history; others by visibility; never a hidden player's.
    const alexPhone = new WebClient(ctx)
    const samPhone = new WebClient(ctx)
    const adminPhone = new WebClient(ctx)
    await login(ctx, alex, alexPhone)
    await login(ctx, sam, samPhone)
    await ctx.command(admin, `/scenario permit ${admin.username} seasons.web.admin`, /^Permitted /)
    await login(ctx, admin, adminPhone)
    const path = `/api/v1/players/${uuid('Alex')}/history?range=24h`
    const own = await alexPhone.get(path)
    assert(own.status === 200 && own.json.points.length >= 3, `Alex's history: ${own.status} ${own.text}`)
    const deaths = own.json.points.map((p) => p.stats.deaths ?? 0)
    assert(deaths.at(-1) >= 2 && deaths[0] <= deaths.at(-1), `deaths over time: ${JSON.stringify(deaths)}`)
    assert(typeof own.json.points[0].stats['play-time'] === 'number', 'play time')
    assert((await visitor.get(path)).status === 401, 'not for a visitor')
    assert((await samPhone.get(path)).status === 200, 'Sam sees Alex\'s, as with profiles')
    await ctx.command(alex, '/web privacy', /^You're now hidden from the dashboard's leaderboards/)
    await ctx.eventually(async () => assert((await samPhone.get(path)).status === 404, 'hidden from Sam'))
    assert((await alexPhone.get(path)).status === 200, 'but not from Alex')
    assert((await adminPhone.get(path)).status === 200, 'nor from an admin')

    // Admin health charts its samples.
    const health = await adminPhone.get('/api/v1/admin/health')
    assert(health.status === 200 && health.json.history.length >= 3 && health.json.history.every((p) => typeof p.tps === 'number'),
      `TPS over time: ${health.text}`)

    // The Hall's floor plan: cells as tiles within their wing, never where the wing is.
    const plan = await visitor.get('/api/v1/hall/2/plan')
    assert(plan.status === 200, `the plan: ${plan.status} ${plan.text}`)
    const wing = plan.json.wings.find((w) => w.gallery === 'season-2')
    assert(wing && wing.cells.length === 2, `a wing of two cells: ${plan.text}`)
    assert(wing.cells.every((c) => c.x >= 0 && c.z >= 0 && c.x + c.w <= wing.width && c.z + c.d <= wing.depth), 'the cells sit inside their wing')
    assert(wing.cells[0].x === 0 && wing.cells[1].x === 6 && wing.cells[0].z === 2 && wing.width === 19, `placed from the wing's corner: ${JSON.stringify(wing.cells)}`)
    assert(!/"(minX|maxX|y)"/.test(plan.text), 'no world coordinates')
    assert((await visitor.get('/api/v1/hall/9/plan')).status === 404, 'no plan for a season with no Hall')

    // The notices: the expired one is gone.
    const page = await openPage(ctx, origin, '/')
    await page.waitForWidget('notices', /Rollover party/)
    assert(!/Old news/.test(await page.widget('notices')), 'an expired notice is gone')
    await page.waitForWidget('hall', /c1/)
    assert(await page.page.locator('[data-widget="hall"] svg.plan').count() === 1, 'the floor plan')
    await page.waitForWidget('server-glance', /online/i)
    assert(await page.page.locator('[data-widget="server-glance"] svg').count() >= 2, 'the online chart and the busiest hours')
    await loginOnPage(ctx, page, sam)
    await page.waitForWidget('my-season', /Deaths/)
    assert(await page.page.locator('[data-widget="my-season"] svg').count() >= 1, 'sparklines')
    page.check('the history widgets')
    await page.close()

    // Off: no more samples.
    await dashboard(ctx, admin, `${NOTICES}history:\n  enabled: false\n`)
    const before = ctx.listFiles(HISTORY).map((f) => ctx.readFile(`${HISTORY}/${f}`)).join('').length
    await ctx.command(admin, '/scenario web sample', /^Sampled: off$/)
    await ctx.sync(admin, [], 20)
    const after = ctx.listFiles(HISTORY).map((f) => ctx.readFile(`${HISTORY}/${f}`)).join('').length
    assert(after === before, `history.enabled: false samples nothing: ${before} -> ${after}`)
    const off = await visitor.get('/api/v1/history/online?range=24h')
    assert(off.status === 404, `and the charts are gone: ${off.status}`)
  }
}
