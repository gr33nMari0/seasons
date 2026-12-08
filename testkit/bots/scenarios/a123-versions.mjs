// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// @sessions 2
// A123 (M13). /season version set backdates Seasons 1 and 2, /season version show and the
// picker's red areas say so, and a start on a new game version appends it to the season being
// played and never changes Seasons 1 and 2.
import { assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { openPicker, player, twoSeasons } from '../lib/picker.mjs'

export default {
  name: 'a123-versions',
  sessions: [
    async (ctx) => {
      const admin = await ctx.admin()
      await twoSeasons(ctx, admin)
      await ctx.command(admin, '/season version set 1 1.21.6 --last --generated unknown', /^Season 1 ran 1\.21\.6 or earlier/)
      await ctx.command(admin, '/season version set 2 1.21.10 --generated 1.21.10', /^Season 2 ran 1\.21\.10/)
      await ctx.eventually(() => ctx.command(admin, '/season version show', [/^Season 1: 1\.21\.6 or earlier/, /^Season 2: 1\.21\.10;/], 3000), 20_000)
      ctx.writeFile('plugins/Seasons/scenario-game-version.txt', '99.2\n')
    },
    async (ctx) => {
      const admin = await ctx.admin()
      try {
        await ctx.command(admin, '/season version show', [/^Season 1: 1\.21\.6 or earlier;/, /^Season 2: 1\.21\.10, 99\.2;/])
        await dashboard(ctx, admin)
        await openPicker(ctx, admin)
        const view = await (await player(ctx, admin)).view()
        assert(view.lands.some((l) => l.season === 1 && l.versions === '1.21.6 or earlier'), `the red areas say so: ${JSON.stringify(view.lands)}`)
      } finally {
        ctx.writeFile('plugins/Seasons/scenario-game-version.txt', '')
      }
    }
  ]
}
