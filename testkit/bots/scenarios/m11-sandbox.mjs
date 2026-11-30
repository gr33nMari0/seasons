// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @isolated it builds the practice world, which is packed as a world of its own
// The practice world (M11 plan, P; questions 405): built from templates/sandbox with Seasons' own
// commands, with nothing wrong in its Hall, a cell for each of eight players, and a rollover that
// works in it. What is packed holds nothing of a player's. The sandboxZip task packs what this
// leaves.
import { readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { assert } from '../lib/context.mjs'
import { at } from '../lib/hall.mjs'
import { buildSandbox, cells, packSandbox } from '../lib/sandbox.mjs'

function files (folder, under = '') {
  return readdirSync(folder).flatMap((name) => {
    const path = join(folder, name)
    return statSync(path).isDirectory() ? files(path, `${under}${name}/`) : [`${under}${name}`]
  })
}

export default {
  name: 'm11-sandbox',
  timeoutMs: 120_000,
  async run (ctx) {
    const admin = await ctx.admin()
    await buildSandbox(ctx, admin)
    await ctx.command(admin, '/hof hall check', /^Everything in the Hall fits together\.|^The Hall is in order|clear/i)
    await ctx.command(admin, '/save-all flush', /^Saved the game$/, 30_000)
    const packed = files(packSandbox(ctx))
    ctx.log(`packed: ${packed.join(' ')}`)
    assert(packed.includes('README.txt') && packed.includes('world/level.dat'), 'the world and how to use it')
    assert(packed.some((f) => f.endsWith('galleries/season-1.yml')) && packed.some((f) => f.endsWith('.mca')), 'with its Hall')
    assert(!packed.some((f) => /players|playerdata|audit|usercache|seasons\/data|setup|journal|entities/.test(f)), `nothing of a player's: ${packed.join(' ')}`)

    // It works: a rollover puts the admin's figure in a cell.
    await ctx.command(admin, '/season init 1', /^Recorded Season 1 /)
    await ctx.command(admin, '/season setup check', /^✓ Season: Season 1 is recorded\.$/)
    await ctx.command(admin, '/season end --now', /^Ending Season 1 now/)
    await ctx.waitForMessages(admin, /^Season 1 has ended\./, 20_000)
    await ctx.eventually(async () => {
      let figures = 0
      for (const cell of cells()) {
        if (await ctx.holds(admin, `entity ${at('minecraft:mannequin', cell.figure)}`)) figures++
      }
      assert(figures === 1, `one figure in the wing: ${figures}`)
    }, 15_000)
  }
}
