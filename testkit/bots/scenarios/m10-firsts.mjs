// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The firsts board (M10 plan, R3): every season first in three states, claimed (who and when), up
// for grabs, and yours, with a headline count and the claims per player. A first claimed while the
// board is open lights up from the event stream. Pinning one to My goals (R4) keeps it in this
// browser, and a share code carries the goals to another; a goal that's done ticks off.
import { MINUTE, SECOND, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { WebClient } from '../lib/web.mjs'

const STONE = 'advancement:minecraft:story/mine_stone'
const IRON = 'advancement:minecraft:story/smelt_iron'

export default {
  name: 'm10-firsts',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    const { origin } = await dashboard(ctx, admin)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const heard = ctx.waitForMessages(sam, /^Season first! Alex completed \[Stone Age\]\.$/, 15 * SECOND)
    await ctx.command(admin, '/advancement grant Alex only minecraft:story/mine_stone', /^Granted the advancement/)
    await heard

    // Public: claimed and up for grabs, with the counters.
    const visitor = new WebClient(ctx)
    // The API's snapshot of the season catches up within a second.
    let board
    await ctx.eventually(async () => {
      board = await visitor.get('/api/v1/firsts')
      assert(board.status === 200 && board.json.claimed.some((f) => f.key === STONE), `the board: ${board.status} ${board.text}`)
    })
    const stone = board.json.claimed.find((f) => f.key === STONE)
    assert(stone && stone.player.name === 'Alex' && stone.label === 'Stone Age' && stone.at, `Stone Age is Alex's: ${JSON.stringify(stone)}`)
    assert(board.json.open.some((f) => f.key === IRON && f.label === 'Acquire Hardware'), 'Acquire Hardware is up for grabs')
    assert(board.json.open.some((f) => f.key === 'nether') && board.json.open.some((f) => f.key === 'item:minecraft:diamond'),
      'so are the Nether and the first diamond')
    assert(!board.json.open.some((f) => f.key === STONE), 'a claimed first is not up for grabs')
    assert(board.json.total === board.json.claimed.length + board.json.open.length, `the total: ${board.json.total}`)
    assert(board.json.players === 1 && board.json.byPlayer[0].player.name === 'Alex' && board.json.byPlayer[0].count === board.json.claimed.length,
      `one player with firsts: ${JSON.stringify(board.json.byPlayer)}`)
    assert((await visitor.get('/api/v1/firsts?season=1')).status === 404, 'no board for a season never played')

    // On the page as Sam: the headline, then a first lights up live.
    const page = await openPage(ctx, origin, '/')
    await loginOnPage(ctx, page, sam)
    await page.waitForWidget('firsts', new RegExp(`${board.json.claimed.length} of ${board.json.total} firsts claimed`))
    await page.page.locator('[data-widget="firsts"] [data-filter="open"]').click()
    const iron = page.page.locator(`[data-widget="firsts"] [data-first="${IRON}"]`)
    assert(await iron.count() === 1, 'Acquire Hardware is listed up for grabs')

    // Pinned to My goals, kept in this browser.
    await iron.locator('button.pin').click()
    await page.waitForWidget('goals', /Acquire Hardware/)
    const saved = await page.page.evaluate(() => Object.keys(localStorage).filter((k) => k.startsWith('seasons.goals')))
    assert(saved.length === 1, `goals in this browser: ${JSON.stringify(saved)}`)
    const code = await page.page.locator('[data-widget="goals"] [data-share]').getAttribute('data-share')
    assert(code && code.length > 4, `a share code: ${code}`)

    await ctx.command(admin, '/advancement grant Sam only minecraft:story/smelt_iron', /^Granted the advancement/)
    await page.waitForWidget('firsts', new RegExp(`${board.json.claimed.length + 1} of ${board.json.total} firsts claimed`), 20 * SECOND)
    await page.waitForWidget('goals', /Acquire Hardware.*(done|claimed)/i, 40 * SECOND)
    assert(await page.page.locator('[data-widget="goals"] li.done').count() === 1, 'the goal ticks off')
    page.check('the firsts board')
    await page.close()

    // The share code carries the goals to another browser.
    const other = await openPage(ctx, origin, `/#goals=${encodeURIComponent(code)}`)
    await loginOnPage(ctx, other, alex)
    await other.waitForWidget('goals', /Acquire Hardware/)
    other.check('the shared goals')
    await other.close()

    await ctx.eventually(async () => {
      const after = await new WebClient(ctx).get('/api/v1/firsts')
      assert(after.json.claimed.some((f) => f.key === IRON), 'the board has Acquire Hardware')
    })
    const after = await new WebClient(ctx).get('/api/v1/firsts')
    assert(after.json.claimed.some((f) => f.key === IRON && f.player.name === 'Sam'), 'Sam has Acquire Hardware')
    assert(after.json.players === 2, `two players with firsts: ${after.json.players}`)
  }
}
