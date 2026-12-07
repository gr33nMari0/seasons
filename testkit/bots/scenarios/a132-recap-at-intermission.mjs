// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A132 (M12). A season ends: once its awards are worked out its summary is written and its recaps
// are ready. Chat says so with a link to open yours; each player's recap opens as a book with no
// item given; /season recap opens it again, and another player's too. A player who keeps theirs
// private with /web recap private is refused to others, and an admin still sees it. /season history
// and /season records list the season.
import { SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'

function bookOpened (bot, timeoutMs = 15 * SECOND) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`${bot.username} got no book`)), timeoutMs)
    bot._client.once('open_book', () => { clearTimeout(timer); resolve() })
  })
}

export default {
  name: 'a132-recap-at-intermission',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    await dashboard(ctx, admin)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)

    const ready = ctx.waitForMessages(alex, /^Season 2's recaps are ready\. Open yours/, 60 * SECOND)
    const alexBook = bookOpened(alex, 60 * SECOND)
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ready
    await alexBook
    assert(await ctx.itemCount(admin, 'Alex') === 0, 'the recap is a book to read, never an item')

    // Again, and someone else's.
    let again = bookOpened(alex)
    alex.chat('/season recap')
    await again
    again = bookOpened(alex)
    alex.chat('/season recap 2 Sam')
    await again

    // Sam keeps theirs private: Alex is refused, an admin isn't.
    await ctx.command(sam, '/web recap private', /^Your season recaps are now private/)
    await ctx.command(sam, '/web recap', /^Your season recaps are private/)
    await ctx.command(alex, '/season recap 2 Sam', /^Sam keeps their recaps private\./)
    const adminBook = bookOpened(admin)
    admin.chat('/season recap 2 Sam')
    await adminBook
    await ctx.command(sam, '/web recap public', /^Your season recaps are shared again/)

    await ctx.command(admin, '/season history', [/^Every finished season:/, /^Season 2 .*\d+ players/])
    await ctx.command(admin, '/season summary rebuild 2', /^Season 2's summary was written again: \d+ players\./)
  }
}
