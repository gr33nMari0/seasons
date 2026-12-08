// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A117 (M13). In game: /season pick lists the pins, /season pick vote counts, and /season pick
// accept makes the winner the spawn candidate and, on confirmation, the next spawn, with the
// ending season's old-world zone drafted from the explored land.
import { MINUTE } from '../lib/context.mjs'
import { goodSpot, openPicker, player, twoSeasons } from '../lib/picker.mjs'
import { dashboard } from '../lib/browser.mjs'

export default {
  name: 'a117-pick-in-game',
  timeoutMs: 6 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await dashboard(ctx, admin)
    await twoSeasons(ctx, admin)
    await openPicker(ctx, admin)
    const [x, z] = goodSpot(await (await player(ctx, admin)).view())
    await ctx.command(admin, `/tp ${x} 200 ${z}`, /./)
    await ctx.command(admin, '/season pick here Green valley', /^Pinned Green valley \(p1\): Good start/)
    await ctx.command(alex, '/season pick', [/^Season 3's picker: 1 pins/, /^p1 Green valley by /])
    await ctx.command(admin, '/season pick start --time 5m', /^Round 1 is open\./)
    await ctx.command(alex, '/season pick vote p1', /^You voted for Green valley\./)
    await ctx.command(alex, '/season pick', /^p1 Green valley .* 1 votes/)
    await ctx.command(admin, '/season pick end', /^Green valley wins!/)
    await ctx.command(admin, '/season pick accept', [/^The winner is now spawn candidate pick-green-valley\./, /^Added spawn candidate pick-green-valley/], 60_000)
    await ctx.command(admin, '/season spawn candidate list', /pick-green-valley/)
    await ctx.command(admin, '/season pick accept --confirm', /Nearest stronghold: [\d,]+ blocks/, 60_000)
    await ctx.command(admin, '/season spawn show', new RegExp(`${x}.*${z}|Season 3`))
    await ctx.eventually(() => ctx.command(admin, '/season zone list', /season-2-land/, 3000), 60_000)
  }
}
