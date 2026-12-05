// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A104 (1.8.1). Ops take any link whatever its when: an op goes through a link open only after
// Homecoming, before it, and is told players can't yet; a player is refused. --strict makes the op
// wait too, and so does hof.links.opsSkipWhen: false. A player granted seasons.link.anytime goes
// through like an op.
import { FLOOR } from '../lib/hall.mjs'
import { FOLLOWED, go as goFrom, link, setBlock } from '../lib/links.mjs'
import { HOME, hallToVisit, middle, standAt, waitNear } from '../lib/visits.mjs'
import { permit } from '../lib/zones.mjs'

const S3 = { x: 300, y: FLOOR, z: 300 }
const TRIGGER = { x: 102, y: FLOOR, z: 100 }
const NOT_NOW = /^This link isn't open yet\.$/
const AS_OP = /^You went through as an op: players can't take this link yet\.$/

export default {
  name: 'a104-link-ops-anytime',
  async run (ctx) {
    const admin = await ctx.admin()
    const visitor = await ctx.join('Visitor')
    await hallToVisit(ctx, admin, { sealed: null })
    await ctx.command(admin, '/forceload add 290 290 310 310', /^(Marked|No chunks were marked)/)
    await ctx.command(admin, `/season spawn set at ${S3.x} ${S3.y} ${S3.z}`, /^Season 3's spawn is now /)
    await setBlock(ctx, admin, TRIGGER, 'minecraft:lodestone')
    await link(ctx, admin, `add to-s3 from ${TRIGGER.x} ${TRIGGER.y} ${TRIGGER.z} to season 3`, /^Link to-s3 leads to Season 3's spawn, /)
    await link(ctx, admin, 'when to-s3 after-homecoming', /^Link to-s3 /)

    const go = async (name, bot, expect) => {
      await standAt(ctx, admin, name, HOME)
      return goFrom(ctx, bot, 'to-s3', expect)
    }

    // Before Homecoming: the player waits, the op goes and is told why only they could.
    await go('Visitor', visitor, NOT_NOW)
    await go(admin.username, admin, [FOLLOWED, AS_OP])
    await waitNear(ctx, admin, admin.username, middle(S3))

    // --strict: the op waits too.
    await link(ctx, admin, 'when to-s3 after-homecoming --strict', /^Link to-s3 /)
    await go(admin.username, admin, NOT_NOW)

    // Without --strict, but with ops skipping when turned off: the op waits.
    await link(ctx, admin, 'when to-s3 after-homecoming', /^Link to-s3 /)
    await ctx.command(admin, '/season config set hof.links.opsSkipWhen false', /hof\.links\.opsSkipWhen/)
    await go(admin.username, admin, NOT_NOW)
    await ctx.command(admin, '/season config set hof.links.opsSkipWhen true', /hof\.links\.opsSkipWhen/)

    // A player with seasons.link.anytime goes through as an op does.
    await permit(ctx, admin, 'Visitor', 'seasons.link.anytime')
    await go('Visitor', visitor, [FOLLOWED, AS_OP])
    await waitNear(ctx, admin, 'Visitor', middle(S3))
  }
}
