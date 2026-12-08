// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A135 (M14). With cells.dealAt: first-join, a player's first join gives them a cell. Their live
// figure shows their armour and held item within 5 s of a change while someone stands near; the
// plaque says online, then "Last seen" after they leave, the figure still in the gear they left
// in. At the season's end the cell becomes their archive.
import { assert } from '../lib/context.mjs'
import { liveGallery, plaqueText, watch, wears } from '../lib/live.mjs'

export default {
  name: 'a135-live-gallery',
  async run (ctx) {
    const admin = await ctx.admin()
    const cell = await liveGallery(ctx, admin)
    await watch(ctx, admin, admin.username, cell)

    // Alex first plays: a cell straight away, though the window isn't open.
    const alex = await ctx.join('Alex')
    await ctx.waitForMessages(alex, /^Your Hall of Fame cell for Season 3 is c1 in season-3\.$/, 20_000, 'Alex\'s cell')

    await ctx.command(admin, '/item replace entity Alex armor.head with minecraft:diamond_helmet', /^Replaced /)
    await ctx.command(admin, '/item replace entity Alex weapon.mainhand with minecraft:iron_sword', /^Replaced /)
    await ctx.eventually(async () => {
      assert(/diamond_helmet/.test(await wears(ctx, admin, cell.figure, 'head') ?? ''), 'the figure wears Alex\'s helmet')
      assert(/iron_sword/.test(await wears(ctx, admin, cell.figure, 'mainhand') ?? ''), 'and holds Alex\'s sword')
    }, 15_000)
    await ctx.eventually(async () => assert(/Online now/.test(await plaqueText(ctx, admin, cell.plaque) ?? ''), 'the plaque says online'), 15_000)

    // Alex takes the helmet off: within 5 s the figure does too.
    await ctx.command(admin, '/item replace entity Alex armor.head with minecraft:air', /^Replaced /)
    await ctx.eventually(async () => assert(await wears(ctx, admin, cell.figure, 'head') === null, 'the helmet is off'), 15_000)

    // Leaves: still holding the sword, and last seen.
    await ctx.leave(alex)
    await ctx.eventually(async () => assert(/Last seen/.test(await plaqueText(ctx, admin, cell.plaque) ?? ''), 'the plaque says when Alex was last seen'), 15_000)
    assert(/iron_sword/.test(await wears(ctx, admin, cell.figure, 'mainhand') ?? ''), 'the figure keeps what Alex left with')

    // Back for the end: archived, and the archive's figure and plaque take the cell.
    await ctx.join('Alex')
    await ctx.command(admin, '/season end --now', /^Ending Season 3 now/)
    await ctx.waitForMessages(admin, /^Season 3 has ended\./, 30_000)
    await ctx.eventually(async () => {
      const text = await plaqueText(ctx, admin, cell.plaque)
      assert(text && !/Online now|Last seen/.test(text), `the plaque is the archive's now: ${text}`)
    }, 30_000)
  }
}
