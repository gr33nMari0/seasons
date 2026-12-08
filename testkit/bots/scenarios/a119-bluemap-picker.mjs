// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins bluemap
// A119 (M13). The season picker inside BlueMap. With BlueMap, the open picker shows as a Season
// picker marker set, and Seasons' addon is in BlueMap's own web app, talking to the dashboard's
// address only. Opened on its own in a browser, BlueMap offers the season picker: a player logs in
// there with a /web link code, the picker's land and pins are drawn in BlueMap's scene, clicking
// the map asks what's there and pins it, clicking a pin selects it, the player votes from the
// panel, and the view switches between flat and 3D. The token it holds reaches the picker only.
// On the dashboard's /pick, the framed BlueMap's addon says hello and the page switches to it from
// its own map, which stays a button away (without BlueMap, a116 picks on the dashboard's map).
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { bluemap } from '../lib/map.mjs'
import { openPicker, player, twoSeasons, until } from '../lib/picker.mjs'
import { startBlueMap } from '../lib/tunnel.mjs'

export default {
  name: 'a119-bluemap-picker',
  timeoutMs: 10 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const map = await startBlueMap(ctx)
    const { origin } = await dashboard(ctx, admin, `links:\n  - { label: Map, url: "${map}/", embed: frame }\n`)
    await twoSeasons(ctx, admin)
    await openPicker(ctx, admin)
    const web = await player(ctx, admin)
    const view = await web.view()
    const pinned = await web.pin(view.ring[0] + 500, 0, 'East')
    assert(pinned.status === 200, `pinned: ${pinned.text}`)

    // BlueMap's own marker set, for maps and mods that read BlueMap's markers.
    await until(ctx, async () => {
      const found = await bluemap(ctx, admin)
      const picker = found.markers.filter((m) => m.set === 'seasons-picker')
      return picker.some((m) => /^East: /.test(m.label)) && picker.some((m) => m.label === 'Good land') && picker.some((m) => /^Season 2/.test(m.label))
    }, 60 * SECOND, 'the picker on BlueMap')
    const script = ctx.readFile('bluemap/web/assets/seasons/seasons-picker.js')
    assert(script.includes(`var ORIGIN = '${origin}'`), 'the addon talks to the dashboard\'s address only')

    // BlueMap on its own, in a browser.
    const page = await openPage(ctx, origin, '/', { webgl: true, viewport: { width: 1280, height: 900 } })
    await page.page.goto(`${map}/`)
    await page.page.waitForFunction(() => window.SeasonsPickerAddon && window.bluemap && window.bluemap.mapViewer, null, { timeout: 60 * SECOND })
    const toggle = page.page.locator('.sp-toggle')
    await toggle.waitFor({ state: 'visible', timeout: 30 * SECOND })
    await toggle.click()
    await page.page.locator('.sp-panel button', { hasText: 'Log in' }).click()
    const code = await page.page.locator('.sp-code').textContent({ timeout: 15 * SECOND })
    assert(/^\/web link [A-Z0-9-]+$/.test(code), `a code to type: ${code}`)
    await ctx.command(alex, code, /^Linked: /)
    await page.page.locator('.sp-panel', { hasText: 'Logged in as Alex' }).waitFor({ timeout: 30 * SECOND })

    // The picker in BlueMap's scene: land, outlines and a pin, which scale with the map.
    await until(ctx, () => page.page.evaluate(() => {
      const group = (name) => window.bluemap.mapViewer.markers.getObjectByName('seasons-picker-' + name)
      return group('land').children.length > 0 && group('outlines').children.length > 0 && group('pins').children.length > 0
    }), 30 * SECOND, 'the picker drawn in BlueMap')
    await page.page.locator('.sp-pin[data-pin="p1"]').waitFor({ timeout: 15 * SECOND })

    // Clicking the map asks what's there, at a spot BlueMap may not have drawn, and pins it.
    await page.page.evaluate(() => {
      const c = window.bluemap.mapViewer.controlsManager
      c.position.x = 0
      c.position.z = 17500
      c.distance = 3000
      window.bluemap.setFlatView(0)
    })
    await page.page.waitForTimeout(1500)
    const box = await page.page.locator('#map-container').boundingBox()
    await page.page.mouse.click(box.x + box.width / 2, box.y + box.height / 2)
    const card = page.page.locator('.sp-card')
    await card.locator('strong').filter({ hasText: /Good start|Too close|stronghold|0, 0|zone/ }).waitFor({ timeout: 20 * SECOND })
    await card.locator('input').fill('From BlueMap')
    await card.locator('button', { hasText: 'Pin here' }).click()
    await page.page.locator('.sp-message', { hasText: /Pinned From BlueMap/ }).waitFor({ timeout: 20 * SECOND })
    await page.page.locator('.sp-pin', { hasText: 'From BlueMap' }).waitFor({ timeout: 20 * SECOND })

    // A pin is a button in the world: clicking it selects it, with its verdict. (It moves with every
    // frame BlueMap draws, so it's clicked as an event rather than waited on to be still.)
    await page.page.locator('.sp-pin[data-pin="p1"]').dispatchEvent('click')
    await page.page.locator('.sp-item-on[data-pin="p1"]').waitFor({ timeout: 10 * SECOND })

    // A round opens; Alex votes from BlueMap.
    await ctx.command(admin, '/season pick start --time 10m', /^Round 1 is open\./)
    await page.page.locator('.sp-status', { hasText: /Round 1/ }).waitFor({ timeout: 20 * SECOND })
    await page.page.locator('.sp-item[data-pin="p1"] .sp-button', { hasText: /^Vote$/ }).click()
    await page.page.locator('.sp-message', { hasText: /You voted for East/ }).waitFor({ timeout: 20 * SECOND })
    const after = await web.view()
    assert(after.round.voters.includes('Alex'), `Alex's ballot counts: ${JSON.stringify(after.round)}`)

    // Pictures of the picker in BlueMap, for reviewing by eye (kept with the shard's files).
    const shot = async (name) => page.page.screenshot({ path: `${ctx.serverDir}/m13-shots/${name}.png` })
    await page.page.evaluate(() => { const c = window.bluemap.mapViewer.controlsManager; c.position.x = 8000; c.position.z = 8000; c.distance = 70000 })
    await page.page.waitForTimeout(1500)
    await shot('bluemap-picker-ring')
    await page.page.locator('.sp-pin[data-pin="p1"]').dispatchEvent('click')
    await page.page.evaluate(() => { const c = window.bluemap.mapViewer.controlsManager; c.position.x = 16500; c.position.z = 0; c.distance = 1500 })
    await page.page.waitForTimeout(1500)
    await shot('bluemap-picker-pin-flat')

    // Flat and 3D, from the panel.
    await page.page.locator('.sp-panel button', { hasText: '3D' }).click()
    await until(ctx, () => page.page.evaluate(() => window.bluemap.appState.controls.state === 'perspective'), 10 * SECOND, '3D')
    await page.page.waitForTimeout(1500)
    await shot('bluemap-picker-3d')
    await page.page.locator('.sp-panel button', { hasText: 'Flat' }).click()
    await until(ctx, () => page.page.evaluate(() => window.bluemap.appState.controls.state === 'flat'), 10 * SECOND, 'flat')
    assert(page.errors.length === 0, `no script errors: ${page.errors}`)

    // The dashboard's /pick: its own map first, then BlueMap once the addon there says hello.
    const pick = await openPage(ctx, origin, '/pick', { webgl: true, frames: [new URL(map).origin], viewport: { width: 1280, height: 900 } })
    await loginOnPage(ctx, pick, alex)
    await pick.page.locator('.picker-map .pickmap-frame:not(.waiting)').waitFor({ timeout: 60 * SECOND })
    const toggleMap = pick.page.locator('[data-action="bluemap"]')
    assert(await toggleMap.getAttribute('aria-pressed') === 'true', 'the page switched to BlueMap')
    assert(await pick.page.locator('.picker-map .pickmap').isHidden(), 'the dashboard\'s own map is out of the way')
    await pick.page.frameLocator('.pickmap-frame').locator('.sp-toggle').waitFor({ state: 'attached', timeout: 30 * SECOND })
    await toggleMap.click()
    await pick.page.locator('.picker-map .pickmap-canvas').waitFor({ state: 'visible', timeout: 10 * SECOND })
    assert(await pick.page.locator('.picker-map .pickmap-frame.waiting').count() === 1, 'BlueMap kept, out of sight')
    pick.check('the picker with BlueMap')

    await ctx.command(admin, '/season pick close', /is closed/)
    await until(ctx, async () => !(await bluemap(ctx, admin)).markers.some((m) => m.set === 'seasons-picker'), 30 * SECOND, 'the picker gone from BlueMap')
  }
}
