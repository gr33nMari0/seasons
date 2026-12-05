// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The End locked for a server-wide opening (1.7.0): drawn from the overworld with --in, opened only
// by an admin, with its own message. A real end portal refuses the trip; a countdown everyone sees
// ends in a Go, and the same portal then leads in. Skipping and stopping are unit tests (ZonesTest).
import { SECOND, assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { SPAWN, launchFrontier, waitForTitle, zoneList } from '../lib/zones.mjs'

const PORTAL = { x: SPAWN.x + 12, y: FLOOR, z: SPAWN.z }
const AWAY = { x: SPAWN.x + 6, y: FLOOR, z: SPAWN.z }

export default {
  name: 'a99-end-unlock',
  async run (ctx) {
    const admin = await ctx.admin()
    const pat = await ctx.join('Pat')
    await launchFrontier(ctx, admin)

    await ctx.command(admin, '/season zone add end y-above -64 --in the_end --now', /^Added zone end: /)
    await ctx.command(admin, '/season zone until end manual', /^Zone end now opens when an admin opens it\.$/)
    await ctx.command(admin, '/season zone message end <gold>The End opens at the event</gold>', /^Players kept out of zone end now read your message\.$/)
    const line = (await zoneList(ctx, admin, ['end'])).end
    assert(/in minecraft:the_end/.test(line) && /now block\.$/.test(line), `the End is locked: ${line}`)

    // A real end portal block by the spawn: stepping in is refused with the zone's message.
    await ctx.command(admin, `/setblock ${PORTAL.x} ${PORTAL.y} ${PORTAL.z} minecraft:end_portal`, /^Changed the block/)
    const refused = ctx.waitForMessages(pat, /^The End opens at the event$/, 15 * SECOND, 'the zone message')
    await ctx.command(admin, `/tp Pat ${PORTAL.x + 0.5} ${PORTAL.y} ${PORTAL.z + 0.5}`, /^Teleported /)
    await refused
    await ctx.sync(admin, [pat], 20)
    assert(!pat.game.dimension.includes('the_end'), `Pat is still in the overworld: ${pat.game.dimension}`)
    await ctx.command(admin, `/tp Pat ${AWAY.x + 0.5} ${AWAY.y} ${AWAY.z + 0.5}`, /^Teleported /)

    // The countdown: announced, the last seconds as titles, then Go and the End open.
    const started = ctx.waitForMessages(pat, /^The end opens in 5 seconds!$/, 10 * SECOND, 'the announcement')
    const three = waitForTitle(pat, /3/, 20 * SECOND)
    const go = waitForTitle(pat, /Go!/, 20 * SECOND)
    const open = ctx.waitForMessages(pat, /^The end is open!$/, 20 * SECOND, 'the opening')
    await ctx.command(admin, '/season unlock end --countdown 5s', /^Counting down to unlocking end: 5 seconds\./)
    await started
    await ctx.waitForBossBar(pat, /The end opens in 0:0\d/)
    await ctx.command(admin, '/season status', /^Unlocking end in /)
    await Promise.all([three, go, open])
    await ctx.waitForNoBossBar(pat)
    assert(/now off\.$/.test((await zoneList(ctx, admin, ['end'])).end), 'the End is unlocked')

    await ctx.command(admin, `/tp Pat ${PORTAL.x + 0.5} ${PORTAL.y} ${PORTAL.z + 0.5}`, /^Teleported /)
    await ctx.eventually(async () => assert(pat.game.dimension.includes('the_end'), `Pat went through: ${pat.game.dimension}`), 20 * SECOND)
    await ctx.command(admin, '/season zone remove end', /^Removed zone end\.$/)
  }
}
