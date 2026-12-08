// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A136 (M14). A live cell's archive anchor opens a view-only copy of its owner's inventory to a
// player who played the season, and nothing once the owner runs /hof privacy inventory off. Its
// items can't be taken. Holding seasons.hof.live.hide shows its owner as away, with no view.
import { assert } from '../lib/context.mjs'
import { liveGallery, plaqueText, watch } from '../lib/live.mjs'

export default {
  name: 'a136-live-view',
  async run (ctx) {
    const admin = await ctx.admin()
    const cell = await liveGallery(ctx, admin)
    const alex = await ctx.join('Alex')
    await ctx.waitForMessages(alex, /^Your Hall of Fame cell for Season 3 is c1 in season-3\.$/, 20_000, 'Alex\'s cell')
    const sam = await ctx.join('Sam')
    await watch(ctx, admin, 'Sam', cell)
    await ctx.command(admin, '/item replace entity Alex hotbar.3 with minecraft:bread 5', /^Replaced /)
    // The layout puts the archive's barrel on one side of the figure or the other.
    const sides = [cell.archive, cell.pedestal]
    let barrel = null
    for (const at of sides) {
      if (await ctx.holds(admin, `block ${at.x} ${at.y} ${at.z} minecraft:barrel`)) barrel = at
    }
    assert(barrel !== null, 'the cell has its archive barrel')
    const use = `/scenario use Sam ${barrel.x} ${barrel.y} ${barrel.z}`

    // Sam played the season: the view opens, with Alex's bread in it. A player who just joined is
    // held a moment while their login runs, so the click is tried until it goes through.
    let window = null
    for (let tries = 0; tries < 10 && window === null; tries++) {
      const opened = new Promise((resolve) => {
        sam.once('windowOpen', resolve)
        setTimeout(() => resolve(null), 2_000)
      })
      await ctx.command(admin, use, /^Used minecraft:barrel at .*\(the click was taken over\)$/)
      window = await opened
    }
    assert(window !== null, 'the live view opened for Sam')
    assert(/Alex · now/.test(JSON.stringify(window.title)), `the live view is Alex's: ${JSON.stringify(window.title)}`)
    await ctx.eventually(async () => assert(sam.currentWindow?.slots.slice(0, 45).some((i) => i?.name === 'bread'), 'it shows the bread'))
    // Nothing can be taken.
    const slot = sam.currentWindow.slots.findIndex((i) => i?.name === 'bread')
    await sam.clickWindow(slot, 0, 1).catch(() => {})
    await ctx.sync(admin, [sam], 10)
    assert(!sam.inventory.items().some((i) => i.name === 'bread'), 'Sam took nothing')
    sam.closeWindow(sam.currentWindow)

    // Alex keeps it to themselves.
    await ctx.command(alex, '/hof privacy inventory off', /^Your live cell shows: .*inventory off \(your choice\)/)
    await ctx.command(admin, use, /^Used minecraft:barrel at .*\(the click was taken over\)$/)
    await ctx.waitForMessages(sam, /^Alex keeps their inventory to themselves\.$/, 10_000, 'the refusal')
    await ctx.command(alex, '/hof privacy inventory on', /inventory on/)

    // Away: no gear, no view, the plaque says so.
    await ctx.command(admin, '/scenario permit Alex seasons.hof.live.hide', /^Permitted /)
    await ctx.eventually(async () => assert(/Away/.test(await plaqueText(ctx, admin, cell.plaque) ?? ''), 'the plaque says Alex is away'), 15_000)
    await ctx.command(admin, use, /^Used minecraft:barrel at .*\(the click was taken over\)$/)
    await ctx.waitForMessages(sam, /^Alex keeps their inventory to themselves\.$/, 10_000, 'no view while away')
  }
}
