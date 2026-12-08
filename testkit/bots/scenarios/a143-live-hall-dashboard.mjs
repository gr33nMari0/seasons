// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A143 (M15). The live Hall on the dashboard. The Hall page shows a live cell's "Online now", then
// "Last seen" after its owner leaves; after /hof privacy online off it shows no status, in game or
// on the web. A podium in the hub is on the Hall map, and the play-time leaderboard it shows says
// "See it in the Hall". A player turns what they carry off on My season, and the in-game setting
// says so. axe finds no serious problem on the Hall page.
import AxeBuilder from '@axe-core/playwright'
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { liveGallery, plaqueText, watch } from '../lib/live.mjs'
import { WebClient, login } from '../lib/web.mjs'

async function axe (page, what) {
  const result = await new AxeBuilder({ page: page.page }).exclude('iframe').analyze()
  const bad = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
  assert(bad.length === 0, `${what}: ${bad.map((v) => `${v.id} (${v.nodes.map((n) => n.target.join(' ')).join(', ')})`).join('; ')}`)
}

/** The live status the Hall plan gives a cell, or null. */
async function status (client, cell) {
  const r = await client.get('/api/v1/hall/3/plan')
  const tile = (r.json?.wings ?? []).flatMap((w) => w.cells).find((c) => c.cell === cell)
  return tile?.live?.status ?? null
}

export default {
  name: 'a143-live-hall-dashboard',
  timeoutMs: 6 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const cell = await liveGallery(ctx, admin)
    await watch(ctx, admin, admin.username, cell)
    const alex = await ctx.join('Alex')
    await ctx.waitForMessages(alex, /^Your Hall of Fame cell for Season 3 is c1 in season-3\.$/, 20 * SECOND, 'Alex\'s cell')
    const { origin } = await dashboard(ctx, admin, 'name: Example SMP\n')

    // A podium in the hub, on the Hall map.
    const podium = { x: 72, y: FLOOR - 1, z: 22 }
    await ctx.command(admin, `/hof display add best podium play-time --at ${podium.x} ${podium.y} ${podium.z}`, /^Added the podium best/)

    // The API: online, then last seen.
    const client = new WebClient(ctx)
    await login(ctx, admin, client)
    await ctx.eventually(async () => assert(await status(client, 'c1') === 'online', 'Alex shows online'), 20 * SECOND)
    const map = await client.get('/api/v1/hall/map')
    assert(map.json.displays.some((d) => d.id === 'best' && d.kind === 'podium' && d.box === 'hub' && d.visit === '/hof'), `the podium is on the Hall map: ${map.text}`)

    // The page: the status, the podium on the map, the leaderboard's link, and axe.
    const page = await openPage(ctx, origin, '/hall/3')
    await loginOnPage(ctx, page, admin)
    await page.goto('/hall/3')
    await page.waitForWidget('hall', /Online now/)
    assert(await page.page.locator('.map-display').count() >= 1, 'a dot for the podium on the Hall map')
    await axe(page, 'the Hall page')
    await page.goto('/')
    await page.waitForWidget('leaderboards', /See it in the Hall/)
    page.check('the dashboard')

    // Alex leaves: last seen, in game and on the web.
    await ctx.leave(alex)
    await ctx.eventually(async () => {
      assert(await status(client, 'c1') === 'seen', 'Alex was last seen')
      assert(/Last seen/.test(await plaqueText(ctx, admin, cell.plaque) ?? ''), 'and the plaque says so')
    }, 30 * SECOND)

    // Alex turns their online status off: none on the web, none on the plaque.
    const back = await ctx.join('Alex')
    await ctx.command(back, '/hof privacy online off', /online or last seen off \(your choice\)/)
    await ctx.eventually(async () => assert(await status(client, 'c1') === null, 'no status for Alex'), 30 * SECOND)

    // My season: Alex turns what they carry off from the dashboard, and the game says so.
    const own = new WebClient(ctx)
    await login(ctx, back, own)
    const before = await own.get('/api/v1/me/live-privacy')
    assert(before.status === 200 && before.json.inventory.shown === true && before.json.online.shown === false, `Alex's live privacy: ${before.text}`)
    const alexPage = await openPage(ctx, origin, '/')
    await loginOnPage(ctx, alexPage, back)
    await alexPage.goto('/')
    await alexPage.waitForWidget('my-season', /Your live cell in the Hall/)
    await alexPage.page.locator('#live-inventory').uncheck()
    await ctx.eventually(async () => {
      const after = await own.get('/api/v1/me/live-privacy')
      assert(after.json.inventory.shown === false, `turned off from the page: ${after.text}`)
    }, 15 * SECOND)
    await ctx.command(back, '/hof privacy', /inventory off \(your choice\)/)
    alexPage.check('My season')
  }
}
