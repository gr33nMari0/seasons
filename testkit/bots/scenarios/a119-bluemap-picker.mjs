// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins bluemap
// A119 (M13). With BlueMap, the open picker shows as a Season picker marker set with its land,
// strongholds and pins, and Seasons' web addon is written into BlueMap's web app, set to talk to
// the dashboard's address only. (Messages from any other address are refused by the dashboard's
// bridge, checked by picker.test.mjs; the addon's own check is the same rule.)
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { bluemap } from '../lib/map.mjs'
import { openPicker, player, twoSeasons, until } from '../lib/picker.mjs'

export default {
  name: 'a119-bluemap-picker',
  timeoutMs: 8 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const { origin } = await dashboard(ctx, admin)
    await twoSeasons(ctx, admin)
    await openPicker(ctx, admin)
    const web = await player(ctx, admin)
    const view = await web.view()
    const pinned = await web.pin(view.ring[0] + 500, 0, 'East')
    assert(pinned.status === 200, `pinned: ${pinned.text}`)
    await until(ctx, async () => {
      const found = await bluemap(ctx, admin)
      const picker = found.markers.filter((m) => m.set === 'seasons-picker')
      return picker.some((m) => /^East: /.test(m.label)) && picker.some((m) => m.label === 'Good land') && picker.some((m) => /^Season 2/.test(m.label))
    }, 60 * SECOND, 'the picker on BlueMap')
    const script = ctx.listFiles('bluemap/web/assets/seasons')
    assert(script.includes('seasons-picker.js'), `the addon is in BlueMap's web root: ${script}`)
    const text = ctx.readFile('bluemap/web/assets/seasons/seasons-picker.js')
    assert(text.includes(`var ORIGIN = '${origin}'`), 'the addon talks to the dashboard\'s address only')
    assert(!text.includes("'*'"), 'never to any address')
    await ctx.command(admin, '/season pick close', /is closed/)
    await until(ctx, async () => !(await bluemap(ctx, admin)).markers.some((m) => m.set === 'seasons-picker'), 30 * SECOND, 'the picker gone from BlueMap')
  }
}
