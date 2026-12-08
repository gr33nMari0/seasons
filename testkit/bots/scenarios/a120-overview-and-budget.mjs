// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A120 (M13). With no previews, a spot anywhere in the ring has a verdict at once. Suggestions are
// prepared after the version is confirmed, within the budget; a shortlisted pin gets its preview;
// with the budget spent a pin stays on the overview and says why.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { openPicker, player, twoSeasons, until } from '../lib/picker.mjs'

export default {
  name: 'a120-overview-and-budget',
  timeoutMs: 8 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await dashboard(ctx, admin)
    await twoSeasons(ctx, admin, { picker: { resolution: 512, previewBudget: 30, preview: 64, suggestions: 3 } })
    await openPicker(ctx, admin)
    const web = await player(ctx, admin)
    const v = await web.verdict(-21000, 4000)
    assert(v.headline && v.fromOrigin > 20000, `a verdict at once: ${JSON.stringify(v)}`)
    await ctx.command(admin, '/season pick suggest', /^Suggested \d starts\./)
    await ctx.command(admin, '/season pick prepare', /The server runs .*Is this the version/i)
    await ctx.command(admin, '/season pick prepare --confirm', /^Preparing \d previews\./)
    await until(ctx, async () => {
      const view = await web.view()
      return view.pins.some((p) => p.preview === 'ready') && view.pins.some((p) => p.preview === 'no-budget')
    }, 120 * SECOND, 'a preview ready and one over budget')
    const view = await web.view()
    assert(view.previews.used <= 30, `within the budget: ${JSON.stringify(view.previews)}`)
    await ctx.command(admin, '/season pick status', /Previews: \d+ of 30 chunks/)
  }
}
