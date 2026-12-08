// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A118 (M13). A pin far from every stronghold, marked "bypass warnings" with a reason, wins, and is
// accepted; the bypass and its reason are in the audit log.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { farSpot, openPicker, player, twoSeasons, until } from '../lib/picker.mjs'

export default {
  name: 'a118-bypass',
  timeoutMs: 6 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await dashboard(ctx, admin)
    await twoSeasons(ctx, admin, { picker: { strongholdReach: 800 } })
    await openPicker(ctx, admin)
    const web = await player(ctx, admin)
    const spot = farSpot(await web.view())
    assert(spot, 'some land far from every stronghold')
    const pinned = await web.pin(spot[0], spot[1], 'Far away')
    assert(/Nearest stronghold [\d,]+ blocks away/.test(pinned.json.message), `warned: ${pinned.text}`)
    await ctx.command(admin, `/season pick winner ${pinned.json.id}`, /^Far away wins!/)
    await ctx.command(admin, '/season pick accept', /^The winner has warnings/)
    await ctx.command(admin, `/season pick bypass ${pinned.json.id} The group loves the mesa`, /warnings are bypassed/)
    await ctx.command(admin, '/season pick accept', /^Added spawn candidate pick-/, 60_000)
    await until(ctx, () => ctx.listFiles('world/dimensions/minecraft/overworld/seasons/audit')
      .map((f) => ctx.readFile(`world/dimensions/minecraft/overworld/seasons/audit/${f}`))
      .some((audit) => /picker-bypass/.test(audit) && /The group loves the mesa/.test(audit)), 10 * SECOND, 'the bypass and its reason in the audit log')
  }
}
