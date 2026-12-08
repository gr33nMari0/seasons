// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @sessions 2
// A138 (M14). The server stops dead once a swap has written both cells and before CELL_MOVE_DONE
// (Runtime.halt, through the scenario hooks). At the next start both cells are exactly as they
// were before the swap: every item once, in its own cell.
import { assert } from '../lib/context.mjs'
import { owners } from '../lib/hall.mjs'
import { assertOnce, countIn, decoratedPair, holdsAlexs, holdsSams, pairLayout } from '../lib/moves.mjs'

export default {
  name: 'a138-move-crash',
  sessions: [
    async (ctx) => {
      const admin = await ctx.admin()
      await ctx.join('Alex')
      await ctx.join('Sam')
      await decoratedPair(ctx, admin)
      // Built long before the move: on disk, as a halt keeps only what is saved.
      await ctx.command(admin, '/save-all flush', /^Saved the game/)
      await ctx.command(admin, `/scenario crash-at CELL_MOVE_WRITTEN ${admin.username}`, /^Armed crash point /)
      const gone = ctx.disconnected(admin)
      admin.chat('/hof cell contents swap season-3:c1 season-3:c2')
      await gone
      ctx.log('the server halted with both cells written')
    },
    async (ctx) => {
      const admin = await ctx.admin()
      await ctx.command(admin, '/season status', /^Journal: .*, 0 waiting for recovery$/, 30_000)
      const at = pairLayout()
      const [one, two] = at.cells
      await ctx.eventually(async () => assert(await holdsAlexs(ctx, admin, one, at), 'Alex\'s things are in c1, as before'), 20_000)
      assert(await holdsSams(ctx, admin, two, at), 'Sam\'s are in c2, as before')
      assert(!await holdsAlexs(ctx, admin, two, at), 'and not in c2 as well')
      const assigned = await owners(ctx, admin, 'season-3', at.cells)
      assert(assigned.c1 === 'Alex' && assigned.c2 === 'Sam', `the owners are as before: ${JSON.stringify(assigned)}`)
      assertOnce(await countIn(ctx, admin, 'minecraft:armor_stand'), 'armour stand')
      assertOnce(await countIn(ctx, admin, 'minecraft:item_frame'), 'item frame')
      assert(await countIn(ctx, admin, 'minecraft:item') === 0, 'nothing was dropped')
    }
  ]
}
