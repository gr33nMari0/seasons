// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Placeholders and why (M11 plan, H2; questions 389). An owner away when the season ends has a
// placeholder in their cell, /hof why says what it waits for, and coming back archives them and
// draws the real figure in its place. An admin can show a placeholder by hand and write its card.
import { assert } from '../lib/context.mjs'
import { giveGear } from '../lib/gear.mjs'
import { at, buildGallery, cellOf, owners } from '../lib/hall.mjs'

export default {
  name: 'm11-placeholder',
  async run (ctx) {
    const admin = await ctx.admin()
    const away = await ctx.join('Away')
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const cells = await buildGallery(ctx, admin, { cells: 4 })
    await giveGear(ctx, admin, 'Away')
    await ctx.command(admin, '/hof cell assign season-2:c2 Away', /^Assigned /)
    await ctx.command(admin, '/hof why season-2:c2', /^Season 2 is still being played: /)
    await ctx.leave(away)
    await ctx.eventually(async () => assert(!await ctx.holds(admin, 'entity @a[name=Away]'), 'Away has left'))
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ctx.waitForMessages(admin, /^Season 2 has ended\./, 20_000)

    const cell = cells[1]
    await ctx.eventually(async () => assert(await ctx.holds(admin, `entity ${at('minecraft:mannequin', cell.figure)}`), 'a placeholder stands in the cell'))
    await ctx.command(admin, '/hof why season-2:c2', /^✗ No archive yet: Away hasn't logged in since Season 2 ended\. A placeholder stands in/)
    await ctx.command(admin, '/hof player Away', /^Season 2: season-2:c2 · not archived · placeholder drawn$/)
    // Since M14 the cell showed Away live, in what they left in; the end draws the bare placeholder.
    await ctx.eventually(async () => {
      const bare = await ctx.command(admin, `/data get entity ${at('minecraft:mannequin', cell.figure)} equipment`, /(has the following entity data|Found no elements)/)
      assert(!/iron|diamond/.test(bare), `the placeholder wears nothing: ${bare}`)
    })

    // Its card, by hand.
    await ctx.command(admin, '/hof cell card season-2:c2 edit Built the farm|Gone fishing', /^Wrote season-2:c2's card\.$/)
    await ctx.command(admin, '/hof cell card season-2:c2', /^\s*Gone fishing$/)

    // Back: archived, the real figure in its place, in their gear.
    await ctx.join('Away')
    await ctx.eventually(async () => assert((await ctx.archive(admin, 'Away', 2)).archivedThrough === 2, 'Away is archived'))
    await ctx.eventually(async () => {
      const line = await ctx.command(admin, '/hof player Away', /^Season 2: /)
      assert(/archived · figure drawn$/.test(line), line)
    })
    const count = await ctx.command(admin, `/execute if entity @e[type=minecraft:mannequin,x=${cell.x0},y=-61,z=${cell.z0},dx=4,dy=6,dz=8]`, /^Test (passed|failed)/)
    assert(/count: 1$/i.test(count), `one figure: ${count}`)
    await ctx.command(admin, '/hof why Away', /Its displays are drawn\. Nothing is missing\.$/)

    // A cell nobody owns says so.
    const all = await owners(ctx, admin, 'season-2', cells)
    const free = Object.keys(all).find((c) => all[c] === null)
    await ctx.command(admin, `/hof why season-2:${free}`, /^✗ Nobody owns it for Season 2\./)
    await ctx.command(admin, '/hof cell render season-2:c2', /^season-2:c2's displays are as they should be\.$/)
    assert(await cellOf(ctx, admin, 'season-2', cells, 'Away'), 'Away keeps the cell')
  }
}
