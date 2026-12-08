// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @plugins squaremap
// A146 (M15). On a server with squaremap, Seasons publishes its marker set there as on BlueMap: the
// season's spawn and a locked zone, in the overworld. /season status and the startup summary name
// the map.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { cylinder, launchFrontier } from '../lib/zones.mjs'

export default {
  name: 'a146-maps-squaremap',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.eventually(async () => {
      const log = ctx.readFile('logs/latest.log')
      assert(/squaremap: (found|\d+ markers?)|squaremap is installed but/.test(log) || /squaremap: /.test(log), 'the startup summary names squaremap')
    }, 60 * SECOND)
    await launchFrontier(ctx, admin)
    await cylinder(ctx, admin, 'old', { x: 500, y: 64, z: 500 }, 40)
    await ctx.eventually(async () => {
      await ctx.command(admin, '/season status', /^squaremap: \d+ markers? on [1-9]\d* maps?\.$/)
    }, 90 * SECOND)
  }
}
