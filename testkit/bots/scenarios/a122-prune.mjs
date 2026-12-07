// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @sessions 2
// A122 (M13). After a winner is accepted, the prune's dry run lists the losing previews' chunks
// and keeps a chunk a player built in, and its neighbours. Confirmed, at the next start the chunks
// are gone and the build stays, the backup holds the originals, and /season prune status says so.
// (The crash part-way and a chunk changed after the plan are checked by PruneTest on real region
// files.)
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { openPicker, player, twoSeasons, until } from '../lib/picker.mjs'

export default {
  name: 'a122-prune',
  timeoutMs: 8 * MINUTE,
  sessions: [
    async (ctx) => {
      const admin = await ctx.admin()
      await dashboard(ctx, admin)
      await twoSeasons(ctx, admin, { picker: { resolution: 512, previewBudget: 400, preview: 160, suggestions: 2 } })
      await openPicker(ctx, admin)
      const web = await player(ctx, admin)
      await ctx.command(admin, '/season pick suggest', /^Suggested 2 starts\./)
      await ctx.command(admin, '/season pick prepare --confirm', /^Preparing 2 previews\./)
      await until(ctx, async () => (await web.view()).pins.filter((p) => p.preview === 'ready').length === 2, 120 * SECOND, 'both previews')
      const view = await web.view()
      const [winner, loser] = view.pins
      // Someone builds in the losing preview.
      await ctx.command(admin, `/tp ${loser.x} 210 ${loser.z}`, /^Teleported/)
      await ctx.sync(admin, [], 20)
      await ctx.eventually(async () => {
        await ctx.command(admin, `/setblock ${loser.x} 200 ${loser.z} minecraft:white_concrete`, /./, 3000)
        return ctx.command(admin, `/execute if block ${loser.x} 200 ${loser.z} minecraft:white_concrete run say built`, /built/, 3000)
      }, 20 * SECOND)
      await ctx.command(admin, `/tp ${winner.x} 210 ${winner.z}`, /./)
      await ctx.command(admin, `/season pick winner ${winner.id}`, /wins!/)
      await ctx.command(admin, '/season pick accept', /^Added spawn candidate pick-/, 60_000)
      await ctx.command(admin, '/season pick accept --confirm', /starts at/, 60_000)
      ctx.writeFile('loser.txt', `${loser.x} ${loser.z}`)
      await ctx.command(admin, '/save-all flush', /./, 30_000)
      await ctx.command(admin, '/season prune candidates --dry-run', [/^The plan: \d+ chunks go, \d+ are kept\./, /Kept, something a player made: \d+/, /Kept, next to land kept: \d+/], 60_000)
      await ctx.command(admin, '/season prune candidates', /^The plan: /, 60_000)
      await ctx.command(admin, '/season prune confirm', /chunks will be pruned at the next start/)
    },
    async (ctx) => {
      const admin = await ctx.admin()
      await ctx.command(admin, '/season prune status', /^Pruning: [1-9]\d* chunks pruned, \d+ skipped; backup in backups\/prune-/)
      const backups = ctx.listFiles('world/dimensions/minecraft/overworld/seasons/backups')
      assert(backups.some((f) => f.startsWith('prune-')), `a backup: ${backups}`)
      const [x, z] = ctx.readFile('loser.txt').split(' ')
      await ctx.command(admin, `/tp ${x} 210 ${z}`, /^Teleported/)
      await ctx.sync(admin, [], 20)
      await ctx.eventually(() => ctx.command(admin, `/execute if block ${x} 200 ${z} minecraft:white_concrete run say kept`, /kept/, 3000), 20 * SECOND)
    }
  ]
}
