// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A148 (M15). Another plugin subscribed to Seasons API receives SeasonEnded at the Intermission,
// with the season's awards and their winners.
import { SECOND, assert } from '../lib/context.mjs'

export default {
  name: 'a148-season-ended',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.command(admin, '/scenario events watch', /^Watching Seasons API events$/)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    await ctx.command(admin, `/scenario stat ${admin.username} minecraft:play_time 72000`, /^Set /)
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ctx.waitForMessages(admin, /^Season 2 has ended\./, 30 * SECOND)
    await ctx.eventually(async () => {
      const line = await ctx.command(admin, '/scenario events ended', /^(Season \d+ ended:.*|No season has ended)$/)
      assert(/^Season 2 ended:.* most-dedicated=SeasonsAdmin/.test(line), `the end and its awards: ${line}`)
    }, 30 * SECOND)
  }
}
