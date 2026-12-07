// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A121 (M13). Previews are prepared on one game version, the winner is accepted, and the server
// then reports another: /season launch --dry-run and /season status warn about the winning
// preview's version, and launch still goes ahead.
import { MINUTE, SECOND } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { openPicker, player, twoSeasons, until } from '../lib/picker.mjs'

export default {
  name: 'a121-version-warning',
  timeoutMs: 8 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await dashboard(ctx, admin)
    await twoSeasons(ctx, admin, { picker: { resolution: 512, previewBudget: 200, preview: 32, suggestions: 1 } })
    await openPicker(ctx, admin)
    const web = await player(ctx, admin)
    await ctx.command(admin, '/season pick suggest', /^Suggested 1 starts\./)
    await ctx.command(admin, '/season pick prepare --confirm', /^Preparing 1 previews\./)
    await until(ctx, async () => (await web.view()).pins.some((p) => p.preview === 'ready'), 120 * SECOND, 'the preview')
    await ctx.command(admin, '/season pick winner s1', /wins!/)
    await ctx.command(admin, '/season pick accept', /^Added spawn candidate pick-/, 60_000)
    await ctx.command(admin, '/season pick accept --confirm', /Season 3 starts at/, 60_000)
    try {
      ctx.writeFile('plugins/Seasons/scenario-game-version.txt', '99.1\n')
      await ctx.command(admin, '/season status', /preview was generated on .* and the server now runs 99\.1/)
      await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
      await ctx.eventually(() => ctx.command(admin, '/season info', /^Phase: Intermission/, 3000), 60 * SECOND)
      await ctx.command(admin, '/season launch --dry-run', /preview was generated on/)
      await ctx.command(admin, '/season launch', /./)
      await ctx.eventually(() => ctx.command(admin, '/season info', /^Phase: Active/, 3000), 60 * SECOND)
    } finally {
      ctx.writeFile('plugins/Seasons/scenario-game-version.txt', '')
    }
  }
}
