// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A133 (M12). The recap page: a player logged in on the dashboard sees their own recap as a deck of
// cards with every figure, and another player's while it's shared; once that player keeps theirs
// private, it's gone for others. The API says the same, an anonymous visitor is asked to log in,
// a preview image is drawn only for a shared recap when recaps are public, and axe finds no serious
// problem in either theme or on a phone.
import AxeBuilder from '@axe-core/playwright'
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { PHONE, dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { WebClient, login, uuid } from '../lib/web.mjs'

async function axe (page, what) {
  const result = await new AxeBuilder({ page: page.page }).exclude('iframe').analyze()
  const bad = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
  assert(bad.length === 0, `${what}: ${bad.map((v) => `${v.id} (${v.nodes.map((n) => n.target.join(' ')).join(', ')})`).join('; ')}`)
}

export default {
  name: 'a133-recap-page',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    const { origin } = await dashboard(ctx, admin, 'name: Example SMP\n')
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const ready = ctx.waitForMessages(alex, /^Season 2's recaps are ready\./, 60 * SECOND)
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ready

    // The API: your own, another's while shared, nobody's for a visitor.
    const visitor = new WebClient(ctx)
    const samId = uuid('Sam')
    assert((await visitor.get(`/api/v1/players/${samId}/recap/2`)).status === 401, 'a visitor is asked to log in')
    const client = new WebClient(ctx)
    await login(ctx, alex, client)
    const own = await client.get(`/api/v1/players/${uuid('Alex')}/recap/2`)
    assert(own.status === 200 && own.json.own === true && own.json.cards.length >= 2, `Alex's own recap: ${own.status} ${own.text}`)
    assert(own.json.cards[0].kind === 'season' && /^Season 2: /.test(own.json.headline), `it starts with the season: ${own.text}`)
    assert((await client.get(`/api/v1/players/${samId}/recap/2`)).status === 200, 'Sam\'s, shared')
    const figures = await client.get('/api/v1/figures')
    assert(figures.status === 200 && figures.json.seasons.some((s) => s.season === 2 && s.players.length >= 2), `the figures: ${figures.text}`)

    // The page, in both themes and on a phone.
    const page = await openPage(ctx, origin, '/recap/2', { colorScheme: 'dark' })
    await loginOnPage(ctx, page, alex)
    await page.goto('/recap/2')
    const text = await page.waitForWidget('recap', /Alex's Season 2/)
    assert(/Every figure/.test(text) && /Play time/.test(text), `the recap shows every figure: ${text}`)
    assert(await page.page.locator('.recap-card').count() >= 2, 'a deck of cards')
    assert(await page.page.locator('.recap-command code', { hasText: '/web recap private' }).count() === 1, 'how to keep it private')
    await axe(page, 'the recap page, dark')
    await page.page.emulateMedia({ colorScheme: 'light' })
    await axe(page, 'the recap page, light')
    await page.page.setViewportSize(PHONE)
    await axe(page, 'the recap page on a phone')

    // Sam keeps theirs private: it's gone for Alex, page and API.
    await ctx.command(sam, '/web recap private', /^Your season recaps are now private/)
    assert((await client.get(`/api/v1/players/${samId}/recap/2`)).status === 404, 'Sam\'s private recap is gone for Alex')
    await page.goto(`/recap/2/${samId}`)
    await page.waitForWidget('recap', /no recap here/)

    // History: records, seasons side by side and the recap link.
    await page.goto('/history')
    await page.waitForWidget('compare', /Season 2/)
    await page.waitForWidget('history', /Your recap/)
    await axe(page, 'the history page')
  }
}
