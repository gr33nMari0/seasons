// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins luckperms
// A145 (M15). With LuckPerms installed, a node granted in seasons-stage=open applies at Homecoming
// without a relog, and one granted in seasons-zone=market applies while the player stands in the
// zone and not after they leave it.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { box, launchFrontier } from '../lib/zones.mjs'

/** LuckPerms ignores a player's commands sent too close together: two seconds between them. */
async function lp (ctx, admin, command, expect) {
  await new Promise((resolve) => setTimeout(resolve, 2 * SECOND))
  return ctx.command(admin, command, expect)
}

/** Whether LuckPerms says a player has a node now, in their current contexts. */
async function has (ctx, admin, player, node) {
  await new Promise((resolve) => setTimeout(resolve, 2 * SECOND))
  const lines = []
  const listen = (text) => lines.push(text)
  admin.on('messagestr', listen)
  try {
    await ctx.command(admin, `/lp user ${player} permission check ${node}`, new RegExp(node.replace(/\./g, '\\.')))
    await new Promise((resolve) => setTimeout(resolve, SECOND))
  } finally {
    admin.off('messagestr', listen)
  }
  const text = lines.join('\n')
  ctx.log(`check ${node}: ${text}`)
  return /result:\s*true/i.test(text)
}

export default {
  name: 'a145-contexts',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    await launchFrontier(ctx, admin)
    const market = { from: { x: 300, y: FLOOR - 5, z: 300 }, to: { x: 320, y: FLOOR + 20, z: 320 } }
    await box(ctx, admin, 'market', market.from, market.to)
    await ctx.command(admin, '/season zone mode market announce', /^Zone market is now announce while it is locked\.$/)

    await lp(ctx, admin, '/lp user Alex permission set example.open true seasons-stage=open', /example\.open/)
    await lp(ctx, admin, '/lp user Alex permission set example.market true seasons-zone=market', /example\.market/)
    assert(!await has(ctx, admin, 'Alex', 'example.open'), 'not in the Frontier stage')

    // Homecoming: the stage is open, and the node applies without a relog.
    await ctx.command(admin, '/season unlock homecoming', /^Homecoming! /)
    await ctx.eventually(async () => assert(await has(ctx, admin, 'Alex', 'example.open'), 'the open stage\'s node applies'), 20 * SECOND)

    // Into the market and out again.
    assert(!await has(ctx, admin, 'Alex', 'example.market'), 'not in the market yet')
    await standAt(ctx, admin, 'Alex', { x: 310, y: FLOOR, z: 310 })
    await ctx.eventually(async () => assert(await has(ctx, admin, 'Alex', 'example.market'), 'in the market'), 20 * SECOND)
    await standAt(ctx, admin, 'Alex', { x: 0, y: FLOOR, z: 0 })
    await ctx.eventually(async () => assert(!await has(ctx, admin, 'Alex', 'example.market'), 'out of the market'), 20 * SECOND)
  }
}
