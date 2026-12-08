// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A116 (M13). In two browsers, a phone-sized player view and the presenter view: a player pins a
// spot near Season 2's spawn and sees "Too close to Season 2's land", then a green spot with its
// stronghold distance. The presenter view shows both pins and the votes live. A moderator starts
// the vote from the dashboard, two players vote, the moderator closes it, and the winner is shown.
import AxeBuilder from '@axe-core/playwright'
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { PHONE, dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { goodSpot, openPicker, player, twoSeasons } from '../lib/picker.mjs'

export default {
  name: 'a116-picker-browsers',
  timeoutMs: 8 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    const { origin } = await dashboard(ctx, admin)
    await twoSeasons(ctx, admin)
    await openPicker(ctx, admin)

    const phone = await openPage(ctx, origin, '/pick', { viewport: PHONE, hasTouch: true, colorScheme: 'dark' })
    await loginOnPage(ctx, phone, alex)
    await phone.goto('/pick')
    await phone.waitForWidget('pick', /Choosing Season 3's spawn/)
    const presenter = await openPage(ctx, origin, '/screen/picker', { colorScheme: 'dark' })
    await loginOnPage(ctx, presenter, admin)
    await presenter.goto('/screen/picker')
    await presenter.waitForWidget('presenter', /Pick Season 3's spawn/)
    assert(await presenter.page.locator('svg.qr').count() === 1, 'a QR code to join')

    // Near Season 2: a warning, never a refusal.
    await phone.page.fill('input[name=x]', '300')
    await phone.page.fill('input[name=z]', '18300')
    await phone.page.click('.picker-typed button')
    await phone.waitForWidget('pick', /Too close to Season 2's land/)
    await phone.page.fill('input[name=name]', 'Near home')
    await phone.page.click('[data-action=pin]')
    await phone.waitForWidget('pick', /Pinned Near home/)

    // A green spot, with its stronghold (a player pins at most every few seconds).
    await new Promise((resolve) => setTimeout(resolve, 5500))
    const alexWeb = await player(ctx, alex)
    const [x, z] = goodSpot(await alexWeb.view())
    const verdict = await alexWeb.verdict(x, z)
    assert(verdict.good && verdict.stronghold !== undefined, `a good start near a stronghold: ${JSON.stringify(verdict)}`)
    const green = await alexWeb.pin(x, z, 'Green valley')
    assert(green.status === 200, `pinned: ${green.text}`)
    await presenter.waitForWidget('presenter', /Near home[\s\S]*Green valley|Green valley[\s\S]*Near home/)

    // The moderator runs the vote from the dashboard; two vote; it closes.
    const mod = await player(ctx, admin)
    assert((await mod.moderate('start', ['single --time 10m'])).status === 200, 'the vote starts')
    const samWeb = await player(ctx, sam)
    assert((await alexWeb.vote([green.json.id])).status === 200, 'Alex votes')
    assert((await samWeb.vote([green.json.id])).status === 200, 'Sam votes')
    await presenter.waitForWidget('presenter', /Voting: Alex, Sam/, 20 * SECOND)
    assert((await mod.moderate('end')).status === 200, 'the vote closes')
    await presenter.waitForWidget('presenter', /We have a winner!/, 20 * SECOND)
    const after = await alexWeb.view()
    assert(after.winner === green.json.id, `the winner: ${JSON.stringify(after.round)}`)

    const result = await new AxeBuilder({ page: phone.page }).exclude('iframe').exclude('canvas').analyze()
    const bad = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
    assert(bad.length === 0, `the player view on a phone: ${bad.map((v) => v.id).join(', ')}`)
  }
}
