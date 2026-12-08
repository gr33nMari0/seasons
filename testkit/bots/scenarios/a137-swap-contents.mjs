// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A137 (M14). /hof cell contents swap swaps two decorated cells exactly: a chest's contents, an
// armour stand's helmet, an item frame's apple and the blocks under it, with the owners. /hof undo
// swaps them back. Nothing is dropped and nothing is doubled.
import { assert } from '../lib/context.mjs'
import { owners } from '../lib/hall.mjs'
import { assertOnce, countIn, decoratedPair, holdsAlexs, holdsSams } from '../lib/moves.mjs'

export default {
  name: 'a137-swap-contents',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await ctx.join('Sam')
    const at = await decoratedPair(ctx, admin)
    const [one, two] = at.cells

    await ctx.command(admin, '/hof cell contents swap season-3:c1 season-3:c2 --dry-run', /^Would swap the contents of season-3:c1 and season-3:c2/)
    assert(await holdsAlexs(ctx, admin, one, at), 'a dry run moves nothing')

    await ctx.command(admin, '/hof cell contents swap season-3:c1 season-3:c2', /^Swapped the contents of season-3:c1 and season-3:c2, owners and all/, 20_000)
    assert(await holdsAlexs(ctx, admin, two, at), 'Alex\'s chest and stand are in c2')
    assert(await holdsSams(ctx, admin, one, at), 'Sam\'s frame and stone are in c1')
    assert(!await holdsAlexs(ctx, admin, one, at), 'and no longer in c1')
    let assigned = await owners(ctx, admin, 'season-3', at.cells)
    assert(assigned.c1 === 'Sam' && assigned.c2 === 'Alex', `the owners swapped too: ${JSON.stringify(assigned)}`)
    assertOnce(await countIn(ctx, admin, 'minecraft:armor_stand'), 'armour stand')
    assertOnce(await countIn(ctx, admin, 'minecraft:item_frame'), 'item frame')
    assert(await countIn(ctx, admin, 'minecraft:item') === 0, 'nothing was dropped')

    await ctx.command(admin, '/hof undo', /^Put the contents of season-3:c\d and season-3:c\d back where they were\.$/, 20_000)
    assert(await holdsAlexs(ctx, admin, one, at), 'Alex\'s things are back in c1')
    assert(await holdsSams(ctx, admin, two, at), 'Sam\'s are back in c2')
    assigned = await owners(ctx, admin, 'season-3', at.cells)
    assert(assigned.c1 === 'Alex' && assigned.c2 === 'Sam', `and the owners: ${JSON.stringify(assigned)}`)
    assertOnce(await countIn(ctx, admin, 'minecraft:armor_stand'), 'armour stand')
    assertOnce(await countIn(ctx, admin, 'minecraft:item_frame'), 'item frame')
  }
}
