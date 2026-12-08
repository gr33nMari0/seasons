// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A147 (M15). A player whose game is set to en_xa, the pseudo-locale, reads /season info in it;
// another player reads English. A line the server changed in messages.yml reaches both as written.
// The dashboard asked for en-XA answers in the pseudo-locale and says so.
import { SECOND, assert } from '../lib/context.mjs'
import { WebClient, webConfig } from '../lib/web.mjs'
import { launchFrontier } from '../lib/zones.mjs'

const MESSAGES = 'plugins/Seasons/messages.yml'

export default {
  name: 'a147-languages',
  // It changes messages.yml, which the next scenario on a shared server mustn't see.
  async run (ctx) {
    const admin = await ctx.admin()
    await launchFrontier(ctx, admin)
    await webConfig(ctx, admin)
    const pseudo = await ctx.join('Alex')
    const english = await ctx.join('Sam')
    pseudo.setSettings({ locale: 'en_xa' })
    await new Promise((resolve) => setTimeout(resolve, SECOND))

    await ctx.command(pseudo, '/season info', /^⟦Šéášöñ 3 ~+⟧$/)
    await ctx.command(english, '/season info', /^Season 3$/)

    // The server words the phase line its own way: everyone reads it as written.
    const original = ctx.readFile(MESSAGES)
    try {
      const info = 'info:\n  season: "<gray>Season</gray> <white><season></white>"\n  phase: "<gray>Phase:</gray> <white><phase></white>"'
      assert(original.includes(info), 'messages.yml has the info lines as bundled')
      ctx.writeFile(MESSAGES, original.replace(info, info.replace(/phase: .*$/, 'phase: "Stage of play: <phase>"')))
      await ctx.command(admin, '/season reload', /^Reloaded /)
      await ctx.command(pseudo, '/season info', /^Stage of play: /)
      await ctx.command(english, '/season info', /^Stage of play: /)
    } finally {
      ctx.writeFile(MESSAGES, original)
      await ctx.command(admin, '/season reload', /^Reloaded /)
    }

    // The dashboard, asked in en-XA.
    const client = new WebClient(ctx)
    const r = await client.get('/api/v1/dashboard?lang=en-XA')
    assert(r.status === 200 && r.json.lang === 'en-XA', `the dashboard's language: ${r.text}`)
    assert(/^⟦/.test(r.json.texts['leaderboards.title']), `in the pseudo-locale: ${r.json.texts['leaderboards.title']}`)
    const plain = await client.get('/api/v1/dashboard?lang=en-US')
    assert(plain.json.texts['leaderboards.title'] === 'Leaderboards', 'English stays English')
  }
}
