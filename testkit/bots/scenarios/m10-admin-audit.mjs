// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The admin permission split and the paged audit log (M10 plan, R9 and L2): seasons.web.admin.audit
// alone shows the audit log but not server health or the players waiting; the audit API pages back
// through older entries with a cursor, filters by kind and by player, and still answers its 1.4
// shape with no query; on the page the log scrolls inside its card, with a labelled region the
// keyboard can scroll, and a button that loads older entries, with filters by kind and player and a
// search; refused interactions are counted by kind; seasons.web.admin shows everything.
import { MINUTE, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { WebClient, login } from '../lib/web.mjs'

export default {
  name: 'm10-admin-audit',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const { origin } = await dashboard(ctx, admin)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    // 60 entries: each change to config.yml is audited.
    for (let i = 0; i < 30; i++) {
      await ctx.command(admin, '/season config set hof.creativeBuilds false', /^Set hof\.creativeBuilds to false/)
      await ctx.command(admin, '/season config set hof.creativeBuilds true', /^Set hof\.creativeBuilds to true/)
    }

    await ctx.command(admin, `/scenario permit ${admin.username} seasons.web.admin.audit`, /^Permitted /)
    const api = new WebClient(ctx)
    await login(ctx, admin, api)
    assert((await api.get('/api/v1/admin/health')).status === 403, 'audit alone: no server health')
    assert((await api.get('/api/v1/admin/pending')).status === 403, 'audit alone: no players waiting')

    // The 1.4 shape, unchanged: the last 50, oldest first.
    const plain = await api.get('/api/v1/admin/audit')
    assert(plain.status === 200 && plain.json.entries.length === 50, `50 entries: ${plain.json?.entries?.length}`)
    const times = plain.json.entries.map((e) => e.time)
    assert(times.every((t, i) => i === 0 || t >= times[i - 1]), 'oldest first')
    assert(typeof plain.json.next === 'string', 'a cursor to older entries')

    // Older entries, with no overlap and nothing skipped.
    const older = await api.get(`/api/v1/admin/audit?limit=50&before=${encodeURIComponent(plain.json.next)}`)
    assert(older.status === 200, `older: ${older.status}`)
    const all = [...older.json.entries, ...plain.json.entries]
    const edits = all.filter((e) => e.action === 'config')
    assert(edits.length === 60, `every config edit across the two pages: ${edits.length}`)
    assert(older.json.entries.every((e) => e.time <= plain.json.entries[0].time), 'the older page is older')

    const kind = await api.get('/api/v1/admin/audit?kind=CONFIG&limit=100')
    assert(kind.json.entries.length === 60 && kind.json.entries.every((e) => e.action === 'config'),
      `the kind filter: ${kind.json.entries.length}`)
    const nobody = await api.get('/api/v1/admin/audit?player=Alex')
    assert(nobody.json.entries.length === 0, 'nothing Alex did')
    const mine = await api.get(`/api/v1/admin/audit?player=${admin.username}&limit=10`)
    assert(mine.json.entries.length === 10 && mine.json.entries.every((e) => e.actor === admin.username || e.target === admin.username),
      'the player filter')
    assert((await api.get('/api/v1/admin/audit?limit=0')).status === 400, 'a limit out of range is refused')

    // Refused interactions, counted by kind, from the same log.
    const refused = await api.get('/api/v1/admin/refused')
    assert(refused.status === 200 && Array.isArray(refused.json.kinds) && refused.json.looked > 0, `refused by kind: ${refused.status} ${refused.text}`)

    const player = new WebClient(ctx)
    await login(ctx, alex, player)
    assert((await player.get('/api/v1/admin/audit')).status === 403, 'a player has no audit log')
    assert((await player.get('/api/v1/admin/refused')).status === 403, 'nor its refusals')

    // On the page: the log scrolls inside its card and loads older entries.
    const page = await openPage(ctx, origin, '/')
    await loginOnPage(ctx, page, admin)
    await page.waitForWidget('audit-log', /config/)
    assert(await page.widget('server-health') === null, 'no health widget with audit alone')
    const region = page.page.locator('[data-widget="audit-log"] [role="region"]')
    assert(await region.count() === 1, 'the log is a region')
    const scroll = await region.evaluate((e) => ({
      overflow: getComputedStyle(e).overflowY,
      scrolls: e.scrollHeight > e.clientHeight,
      tab: e.tabIndex,
      label: e.getAttribute('aria-label')
    }))
    assert(scroll.overflow === 'auto' && scroll.scrolls, `the log scrolls inside its card: ${JSON.stringify(scroll)}`)
    assert(scroll.tab === 0 && scroll.label, `the keyboard can scroll it: ${JSON.stringify(scroll)}`)
    const before = await page.page.locator('[data-widget="audit-log"] li').count()
    await page.page.locator('[data-widget="audit-log"] button.older').click()
    await ctx.eventually(async () => {
      const now = await page.page.locator('[data-widget="audit-log"] li').count()
      assert(now > before, `older entries loaded: ${before} -> ${now}`)
    })
    // Filters: by kind and by player, through the API, and a search of what's loaded.
    const kinds = page.page.locator('[data-widget="audit-log"] select[name="kind"]')
    await ctx.eventually(async () => assert((await kinds.locator('option[value="config"]').count()) === 1, 'config is a kind to filter by'))
    await kinds.selectOption('config')
    await ctx.eventually(async () => {
      const actions = await page.page.locator('[data-widget="audit-log"] li .action').allInnerTexts()
      assert(actions.length > 0 && actions.every((a) => a === 'config'), `only config: ${JSON.stringify(actions.slice(0, 5))}`)
    })
    assert(page.apiPaths().filter((p) => p === '/api/v1/admin/audit').length >= 2, 'the filter asks the API')
    await page.page.locator('[data-widget="audit-log"] input[name="player"]').fill('Alex')
    await page.page.locator('[data-widget="audit-log"] input[name="player"]').press('Enter')
    await page.waitForWidget('audit-log', /Nothing in the audit log matches/)
    await page.page.locator('[data-widget="audit-log"] input[name="player"]').fill('')
    await page.page.locator('[data-widget="audit-log"] input[name="player"]').press('Enter')
    await page.page.locator('[data-widget="audit-log"] input[name="search"]').fill('creativeBuilds')
    await ctx.eventually(async () => {
      const targets = await page.page.locator('[data-widget="audit-log"] li .target').allInnerTexts()
      assert(targets.length > 0 && targets.every((t) => /creativeBuilds/.test(t)), `the search: ${JSON.stringify(targets.slice(0, 3))}`)
    })
    page.check('the audit log')
    await page.close()

    await ctx.command(admin, `/scenario permit ${admin.username} seasons.web.admin`, /^Permitted /)
    await ctx.eventually(async () => {
      const health = await api.get('/api/v1/admin/health')
      assert(health.status === 200, `seasons.web.admin shows server health: ${health.status}`)
    }, 45_000)
  }
}
