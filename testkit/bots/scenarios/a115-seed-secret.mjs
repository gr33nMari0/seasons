// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A115 (M13). With a seed set in secrets.yml, the picker opens, players pin and vote and Discord
// hears of it, and the seed is in no picker response, Discord post or log line, in any encoding.
// A reload, which reads the world's own seed again, never overwrites the one set.
import { MINUTE, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { openPicker, player, twoSeasons } from '../lib/picker.mjs'

const SEED = 7_310_955_520_144_002_831n

function forms (seed) {
  const n = BigInt.asIntN(64, seed)
  const bytes = new Uint8Array(8)
  new DataView(bytes.buffer).setBigInt64(0, n)
  const b64 = Buffer.from(bytes).toString('base64')
  return [n.toString(), BigInt.asUintN(64, n).toString(), BigInt.asUintN(64, n).toString(16), b64, b64.replace(/=+$/, ''), Buffer.from(bytes).toString('base64url')]
}

export default {
  name: 'a115-seed-secret',
  timeoutMs: 6 * MINUTE,
  async run (ctx) {
    const discord = await ctx.webhook()
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    await dashboard(ctx, admin)
    await twoSeasons(ctx, admin, { secrets: `discordWebhook: "${discord.url}"\nseed: "${SEED}"\n` })
    const before = ctx.readFile('plugins/Seasons/secrets.yml')
    await openPicker(ctx, admin)
    const web = await player(ctx, alex)
    const seen = []
    const view = await web.view()
    seen.push(JSON.stringify(view))
    seen.push(JSON.stringify(await web.verdict(17000, 2000)))
    const pinned = await web.pin(17000, 2000, `Seed ${SEED}`)
    seen.push(pinned.text)
    await ctx.command(admin, '/season pick start --time 5m', /^Round 1 is open\./)
    seen.push((await web.vote([pinned.json.id])).text)
    seen.push(JSON.stringify(await web.view()))
    seen.push((await web.client.get('/api/v1/picker/biomes')).text)
    await ctx.command(admin, '/season config get seed', /./)
    await discord.waitFor(/season picker for Season 3 is open/)
    seen.push(...discord.posts.map((p) => p.content ?? ''))
    seen.push(ctx.serverLog())
    await ctx.command(admin, '/season reload', /^Reloaded /)
    assert(ctx.readFile('plugins/Seasons/secrets.yml') === before, 'detection never writes secrets.yml')
    for (const text of seen) {
      for (const form of forms(SEED)) {
        assert(!text.includes(form), `the seed (${form}) left the server: ${text.slice(0, 200)}`)
      }
    }
  }
}
