// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's M10 layout (part 2) in real browsers: the map fills its card on a phone, an iPad
// both ways round and a desktop, in both themes, and is tall on a phone; nothing runs off the page
// sideways; the map has a full-screen button and a pop-out link; the editor offers only the sizes a
// widget can take and applies one; a tooltip opens on hover, on a tap and on focus, and Escape
// closes it; leaderboards draw bars with a table for screen readers; an admin's default layout puts
// the admin widgets first, with memory as a ring; and axe finds no serious problem in either theme.
import AxeBuilder from '@axe-core/playwright'
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { IPAD_LANDSCAPE, PHONE, dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { tunnelPort, startMap } from '../lib/tunnel.mjs'

const LAYOUT = new URL('../../../web/src/main/resources/com/petepeterepeat/seasons/web/dashboard/layout.mjs', import.meta.url)

const IPAD_PORTRAIT = { width: 820, height: 1180 }
const DESKTOP = { width: 1440, height: 900 }

/** Where the map's frame sits in its card, and how much of the card's body it leaves empty. */
async function mapBoxes (page) {
  return page.page.evaluate(() => {
    const card = document.querySelector('[data-widget="map"]')
    const body = card.querySelector('.map')
    const frame = card.querySelector('iframe')
    const box = (n) => { const r = n.getBoundingClientRect(); return { x: r.x, y: r.y, w: r.width, h: r.height, bottom: r.bottom, right: r.right } }
    return { card: box(card), body: box(body), frame: box(frame) }
  })
}

/** Anything wider than the page, or wider than its own card. */
async function overflows (page) {
  return page.page.evaluate(() => {
    const out = []
    if (document.documentElement.scrollWidth > window.innerWidth + 1) out.push(`the page: ${document.documentElement.scrollWidth} > ${window.innerWidth}`)
    for (const w of document.querySelectorAll('.widget')) {
      if (w.scrollWidth > w.clientWidth + 1) out.push(`${w.dataset.widget}: ${w.scrollWidth} > ${w.clientWidth}`)
    }
    return out
  })
}

async function axe (page, what) {
  const result = await new AxeBuilder({ page: page.page }).exclude('iframe').analyze()
  const bad = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
  assert(bad.length === 0, `${what}: ${bad.map((v) => `${v.id} (${v.nodes.map((n) => n.target.join(' ')).join(', ')})`).join('; ')}`)
}

export default {
  name: 'm10-layout',
  timeoutMs: 8 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const dashboardOrigin = `https://localhost:${tunnelPort(ctx)}`
    const map = await startMap(ctx, { n: 0, headers: { 'Content-Security-Policy': `frame-ancestors ${dashboardOrigin}` } })
    const { origin } = await dashboard(ctx, admin, [
      'name: Example SMP',
      'links:',
      `  - { label: Map, url: "${map}", embed: frame }`,
      'visibility:',
      '  leaderboards: public',
      ''
    ].join('\n'))
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)

    // The map fills its card everywhere, in both themes; on a phone it is taller than it is wide.
    for (const [name, viewport] of [['phone', PHONE], ['ipad-portrait', IPAD_PORTRAIT], ['ipad-landscape', IPAD_LANDSCAPE], ['desktop', DESKTOP]]) {
      for (const colorScheme of ['dark', 'light']) {
        const what = `${name}, ${colorScheme}`
        const page = await openPage(ctx, origin, '/', { viewport, colorScheme, frames: [map] })
        await page.page.frameLocator('[data-widget="map"] iframe').locator('#bluemap').waitFor({ timeout: 15 * SECOND })
        const b = await mapBoxes(page)
        assert(b.frame.w >= b.body.w - 1 && b.frame.h >= b.body.h - 1, `${what}: the frame fills the map's body (${JSON.stringify(b)})`)
        assert(b.frame.bottom <= b.card.bottom && b.frame.right <= b.card.right + 1, `${what}: the frame stays inside its card`)
        assert(b.frame.h >= b.card.h * 0.6, `${what}: the frame is most of its card (${Math.round(b.frame.h)} of ${Math.round(b.card.h)})`)
        if (name === 'phone') assert(b.frame.h >= b.frame.w * 4 / 3 - 1, `${what}: taller than wide (${Math.round(b.frame.w)} × ${Math.round(b.frame.h)})`)
        else assert(b.frame.h >= 320, `${what}: the map is big enough to use (${Math.round(b.frame.h)})`)
        const wide = await overflows(page)
        assert(wide.length === 0, `${what}: nothing runs off sideways: ${wide.join('; ')}`)
        if (name === 'desktop' || name === 'phone') await axe(page, what)
        page.check(what)
        await page.close()
      }
    }

    const page = await openPage(ctx, origin, '/', { viewport: DESKTOP, colorScheme: 'dark', frames: [map] })
    await page.page.frameLocator('[data-widget="map"] iframe').locator('#bluemap').waitFor({ timeout: 15 * SECOND })

    // Full screen, and the map on its own.
    const pop = page.page.locator('[data-widget="map"] a[data-action="map-pop-out"]')
    assert(await pop.getAttribute('href') === map, 'the pop-out link opens the map itself')
    assert(await pop.getAttribute('target') === '_blank', 'in a new tab')
    await page.page.click('[data-widget="map"] [data-action="map-fullscreen"]')
    await page.page.waitForFunction(() => document.fullscreenElement?.classList.contains('map'), null, { timeout: 5 * SECOND })
    // The button follows the fullscreenchange event, which may land a moment after the element.
    const said = await page.page.waitForFunction(() => document.querySelector('[data-widget="map"] [data-action="map-fullscreen"]')?.getAttribute('aria-pressed') === 'true', null, { timeout: 5 * SECOND }).then(() => true, () => false)
    assert(said, 'the button says the map is full screen')
    await page.page.click('[data-widget="map"] [data-action="map-fullscreen"]')
    await page.page.waitForFunction(() => !document.fullscreenElement, null, { timeout: 5 * SECOND })

    // Tooltips: hover, focus, a tap, and Escape.
    const trigger = page.page.locator('[data-widget="leaderboards"] [data-tip]').first()
    await trigger.waitFor({ timeout: 15 * SECOND })
    const tipId = await trigger.getAttribute('aria-describedby')
    assert(tipId, 'the trigger names its tooltip')
    const tip = page.page.locator(`#${tipId}`)
    assert(await tip.getAttribute('role') === 'tooltip', 'a tooltip')
    assert(!(await tip.isVisible()), 'hidden at first')
    await trigger.hover()
    await tip.waitFor({ state: 'visible', timeout: 2 * SECOND })
    assert(/./.test(await tip.innerText()), 'it says something')
    await page.page.keyboard.press('Escape')
    await tip.waitFor({ state: 'hidden', timeout: 2 * SECOND })
    await page.page.mouse.move(0, 0)
    await trigger.focus()
    await tip.waitFor({ state: 'visible', timeout: 2 * SECOND })
    await trigger.blur()
    await tip.waitFor({ state: 'hidden', timeout: 2 * SECOND })

    // Leaderboards as bars: a list a screen reader reads as name and value, the bars hidden from it.
    await page.page.locator('[data-widget="leaderboards"] .chart-bars').first().waitFor({ timeout: 40 * SECOND })
    const bars = await page.page.evaluate(() => {
      const chart = document.querySelector('[data-widget="leaderboards"] .chart-bars')
      return {
        rows: chart.querySelectorAll('.bar').length,
        filled: [...chart.querySelectorAll('.bar-fill')].every((n) => /series-\d/.test(n.getAttribute('class'))),
        hidden: [...chart.querySelectorAll('.bar-track')].every((n) => n.getAttribute('aria-hidden') === 'true'),
        values: [...chart.querySelectorAll('.bar-value')].every((n) => n.textContent.trim().length > 0),
        named: Boolean(chart.querySelector('ol[aria-label]'))
      }
    })
    assert(bars.rows >= 1 && bars.filled, `the bars are drawn in the palette: ${JSON.stringify(bars)}`)
    assert(bars.hidden && bars.values && bars.named, `the list carries the numbers: ${JSON.stringify(bars)}`)

    // A tap opens a tip on a touch screen, and a second tap closes it.
    const phone = await openPage(ctx, origin, '/', { viewport: PHONE, colorScheme: 'dark', frames: [map], hasTouch: true })
    const tapped = phone.page.locator('[data-widget="leaderboards"] [data-tip]').first()
    await tapped.waitFor({ timeout: 15 * SECOND })
    const tapTip = phone.page.locator(`#${await tapped.getAttribute('aria-describedby')}`)
    await tapped.tap()
    await tapTip.waitFor({ state: 'visible', timeout: 2 * SECOND })
    await tapped.tap()
    await tapTip.waitFor({ state: 'hidden', timeout: 2 * SECOND })
    phone.check('tapping a tip')
    await phone.close()

    // The editor offers only the sizes a widget takes, and applies one.
    await loginOnPage(ctx, page, alex)
    await page.page.click('[data-action="layout-edit"]')
    await page.page.waitForSelector('.edit-bar')
    const { sizesFor } = await import(LAYOUT)
    const offered = await page.page.locator('[data-slot="map"] select[data-size-for="map"] option').evaluateAll((os) => os.map((o) => o.value).filter(Boolean))
    assert(JSON.stringify(offered) === JSON.stringify(sizesFor('map')), `the map's sizes: ${offered}`)
    await page.page.selectOption('[data-slot="map"] select[data-size-for="map"]', 'xl')
    await page.page.waitForFunction(() => {
      const grid = document.querySelector('.grid').getBoundingClientRect()
      const map = document.querySelector('[data-slot="map"]').getBoundingClientRect()
      return map.width > grid.width * 0.9
    }, null, { timeout: 5 * SECOND })
    await page.page.waitForFunction(() => /Map: column 1, row \d+, 12 wide/.test(document.querySelector('[role="status"][aria-live]')?.textContent ?? ''))
    await page.page.click('[data-action="layout-done"]')
    page.check('the player dashboard')
    await page.close()

    // An admin's default layout: the admin widgets first, and memory as a ring.
    await ctx.command(admin, `/scenario permit ${admin.username} seasons.web.admin`, /^Permitted /)
    const desk = await openPage(ctx, origin, '/', { viewport: DESKTOP, colorScheme: 'light', frames: [map] })
    await loginOnPage(ctx, desk, admin)
    await desk.page.locator('[data-widget="server-health"] .chart-ring').waitFor({ timeout: 20 * SECOND })
    const first = await desk.page.evaluate(() => [...document.querySelectorAll('.grid > .widget')]
      .map((n) => ({ id: n.dataset.widget, top: n.getBoundingClientRect().top }))
      .sort((a, b) => a.top - b.top)[0].id)
    assert(['server-health', 'pending-players', 'audit-log'].includes(first), `an admin widget comes first, not ${first}`)
    assert(/\d+%/.test(await desk.page.locator('[data-widget="server-health"] .chart-ring title').textContent()), 'the ring says its share')
    await axe(desk, 'the admin dashboard, light')
    desk.check('the admin dashboard')
  }
}
