// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Setting up (M11 plan, S1 to S5; questions 398 to 401). In Setup nothing ends or launches and no
// zone is in force. The wizard goes on where it stopped, as a dialog or numbered lines. A checkpoint
// brings back the settings, the Hall and the season as they were, and the blocks a stamp placed,
// unless a player changed one since. Setup finishes only once nothing fails.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { forceload } from '../lib/zones.mjs'

const AT = { x: 40, y: FLOOR, z: 40 }

export default {
  name: 'm11-setup',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.command(admin, '/season setup next', /^The server is set up already\./)
    await ctx.command(admin, '/season setup reopen', /^Setup is open again: /)
    await ctx.command(admin, '/season end --now', /^The server is still being set up: /)
    await ctx.command(admin, '/season setup finish', [/^✗ Season: No season is recorded/, /^Fix these first: /])

    // The wizard, a step at a time.
    await ctx.command(admin, '/season setup choose new', /^Welcome: done\.$/)
    await ctx.command(admin, '/season setup choose friendly', /^Preset: done\.$/)
    await ctx.command(admin, '/season config get hof.exchange', /^hof\.exchange = after-homecoming$/)
    await ctx.command(admin, '/season setup choose init 2', /^Season number: done\.$/)
    await ctx.command(admin, '/season setup next', /^Next, step 4 of 11: Past seasons\./)
    await ctx.command(admin, '/season setup checkpoint', /^ +welcome /)

    // A checkpoint, then a wing with a stamped cell.
    await forceload(ctx, admin, AT, 24)
    await standAt(ctx, admin, 'SeasonsAdmin', AT)
    await ctx.command(admin, '/season setup checkpoint before-hall', /^Took checkpoint before-hall\.$/)
    await ctx.command(admin, '/hof gallery create season-2 2', /^Created gallery season-2 /)
    await ctx.command(admin, `/hof gallery bounds season-2 30 ${FLOOR - 1} 30 80 ${FLOOR + 15} 60`, /^Gallery season-2 now spans /)
    await ctx.command(admin, '/hof stamp plinth season-2 1', /^Stamped /, 30_000)
    const stamped = await ctx.eventually(async () => {
      const line = await ctx.command(admin, '/season setup rollback before-hall --dry-run', /^Going back to before-hall changes \d+ files and \d+ blocks\.$/)
      assert(!/and 0 blocks/.test(line), line)
      return line
    })
    ctx.log(stamped)

    // Built on since: refused, with where. Put back: it goes.
    const where = ctx.readFile('world/dimensions/minecraft/overworld/seasons/setup/checkpoints/before-hall/blocks.tsv').split('\n')[0].split('\t')
    const [, x, y, z, , after] = where
    await ctx.command(admin, `/setblock ${x} ${y} ${z} minecraft:gold_block`, /^Changed the block/)
    await ctx.command(admin, '/season setup rollback before-hall', [/^1 blocks Seasons placed have been changed since/, new RegExp(`^ +${x}, ${y}, ${z} in minecraft:overworld$`)])
    await ctx.command(admin, `/setblock ${x} ${y} ${z} ${after}`, /^Changed the block/)
    await ctx.command(admin, '/season setup rollback before-hall', /within a minute does it\.$/)
    await ctx.command(admin, '/season setup rollback confirm', /^Back at before-hall\.$/, 30_000)
    assert(!await ctx.holds(admin, `block ${x} ${y} ${z} ${after.replace(/\[.*/, '')}`), 'the stamped block is gone')
    await ctx.command(admin, '/hof gallery info season-2', /^There is no gallery season-2\.$/)
    await ctx.command(admin, '/season info', /Season 2/)

    // Nothing fails now; warnings ask once.
    await ctx.command(admin, '/season setup finish', /^Those are worth a look\./)
    await ctx.command(admin, '/season setup finish confirm', /^Setup is finished\./)
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ctx.waitForMessages(admin, /^Season 2 has ended\./, 20_000)
    await ctx.command(admin, '/season setup rollback', /^A season has ended or launched since/)

    // What the files lack, and an upgrade of them.
    await ctx.command(admin, '/season config check', /^config\.yml and messages\.yml have everything this version has\.$/)
    await ctx.command(admin, '/season config preset strict --dry-run', /^Nothing was written\./)
  }
}
