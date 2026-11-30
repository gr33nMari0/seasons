// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A suggested old-world zone (M11 plan, Z4; questions 397): a circle around the generated land
// joined to the land nearest 0, 0, or its outline, as a draft that locks nothing. Sampling how long
// players spent there never generates anything.
import { assert } from '../lib/context.mjs'
import { forceload } from '../lib/zones.mjs'

export default {
  name: 'm11-zone-suggest',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    await forceload(ctx, admin, { x: 0, y: -60, z: 0 }, 32)
    // Region files appear as chunks are saved.
    await ctx.command(admin, '/save-all flush', /^Saved the game$/, 30_000)
    await ctx.command(admin, '/season zone suggest old-world', [/^Looking at the generated land in minecraft:overworld\.$/, /^Found \d+ regions? of land|^Found \d+ regions/, /^Draft old-world: a cylinder of radius \d+ around /], 30_000)
    await ctx.command(admin, '/season zone discard old-world', /^Dropped draft old-world\.$/)
    await ctx.command(admin, '/season zone suggest old-world --polygon --margin 64', /^Draft old-world: a polygon of \d+ corners in minecraft:overworld\./, 30_000)
    await ctx.command(admin, '/season zone discard old-world', /^Dropped draft old-world\.$/)
    await ctx.command(admin, '/season zone suggest old-world --inhabited', /^Draft old-world: a cylinder of radius \d+ around /, 60_000)
    await ctx.command(admin, '/season zone suggest old-world --sideways', /^Use \/season zone suggest /)
    const list = await ctx.command(admin, '/season zone list', /^Draft old-world: /)
    assert(/not in force$/.test(list), list)
  }
}
