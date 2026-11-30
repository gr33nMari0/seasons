// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Players Seasons has no record of, alts, and ender chests in cells (1.6.2, questions 407 to 410).
// A placeholder by name for a player who hasn't returned, replaced by their figure when they do; a
// returning player archived into the season an admin said; an alt with no cell whose archive opens
// from its main account's; and cells.showVault, for nobody, the owner and everyone.
import { assert } from '../lib/context.mjs'
import { giveGear } from '../lib/gear.mjs'
import { at, buildGallery, cellOf, owners, use } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'

const VIEW_SLOTS = 45

async function pagesOf (ctx, admin, bot, cell) {
  await standAt(ctx, admin, bot.username, { x: cell.x0 + 2, y: cell.figure.y, z: cell.z0 + 1 })
  const opened = new Promise((resolve) => bot.once('windowOpen', resolve))
  await use(ctx, admin, bot.username, cell.archive)
  await opened
  const pages = []
  for (;;) {
    await bot._syncWindow(bot.currentWindow)
    const slots = bot.currentWindow.slots
    pages.push(slots.slice(0, VIEW_SLOTS).filter(Boolean).map((item) => item.name))
    if (!slots[53]) break
    await bot.clickWindow(53, 0, 0)
    await ctx.sync(admin, [bot], 3)
  }
  bot.closeWindow(bot.currentWindow)
  await ctx.sync(admin, [bot], 2)
  return pages
}

async function showVault (ctx, admin, value) {
  await ctx.command(admin, `/season config set cells.showVault ${value}`, new RegExp(`^Set cells\\.showVault to ${value} in config\\.yml`))
}

export default {
  name: 'm11-alts',
  async run (ctx) {
    const admin = await ctx.admin()
    // All of them played here before Seasons, then went away.
    for (const name of ['Absent', 'Oldie', 'Maine', 'Alty']) {
      const bot = await ctx.join(name)
      await giveGear(ctx, admin, name)
      if (name === 'Maine') await ctx.command(admin, '/item replace entity Maine enderchest.0 with minecraft:emerald 5', /^Replaced \d+ slot/)
      if (name === 'Alty') await ctx.command(admin, '/item replace entity Alty enderchest.0 with minecraft:lapis_lazuli 3', /^Replaced \d+ slot/)
      await ctx.leave(bot)
    }
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const cells = await buildGallery(ctx, admin, { cells: 4 })
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ctx.waitForMessages(admin, /^Season 2 has ended\./, 20_000)
    await ctx.command(admin, '/scenario permit SeasonsAdmin seasons.hof.bypass', /^Permitted /)

    // A placeholder for someone Seasons has no record of, by name.
    const all = await owners(ctx, admin, 'season-2', cells)
    const reserved = cells.find((c) => all[c.id] === null)
    await ctx.command(admin, `/hof cell placeholder ${reserved.key} Absent`, new RegExp(`^Cell ${reserved.key} shows a placeholder of Absent for Season 2\\.$`))
    await ctx.eventually(async () => assert(await ctx.holds(admin, `entity ${at('minecraft:mannequin', reserved.figure)}`), 'the placeholder stands'))

    await ctx.command(admin, '/season returning set Oldie 1', /^When Oldie next logs in, what they carry is archived into Season 1\.$/)
    await ctx.command(admin, '/season alt add Alty Maine', /^Alty is now an alt of Maine:/)

    // Back: their figure replaces the placeholder, in the same cell.
    await ctx.join('Absent')
    await ctx.eventually(async () => assert((await ctx.archive(admin, 'Absent', 2)).archivedThrough === 2, 'Absent is archived'))
    assert((await cellOf(ctx, admin, 'season-2', cells, 'Absent')).key === reserved.key, 'in the cell kept for them')
    await ctx.eventually(async () => assert(/figure drawn$/.test(await ctx.command(admin, '/hof player Absent', /^Season 2: /)), 'the real figure'))

    // Into Season 1, and no Season 2 cell.
    await ctx.join('Oldie')
    await ctx.eventually(async () => assert((await ctx.archive(admin, 'Oldie', 1)).archivedThrough === 1, 'Oldie is archived into Season 1'))
    assert(!Object.values(await owners(ctx, admin, 'season-2', cells)).includes('Oldie'), 'Oldie has no Season 2 cell')

    // The alt has no cell; the main account has.
    await ctx.join('Alty')
    await ctx.eventually(async () => assert((await ctx.archive(admin, 'Alty', 2)).archivedThrough === 2, 'Alty is archived'))
    const maine = await ctx.join('Maine')
    await ctx.eventually(async () => assert((await ctx.archive(admin, 'Maine', 2)).archivedThrough === 2, 'Maine is archived'))
    const cell = await ctx.eventually(() => cellOf(ctx, admin, 'season-2', cells, 'Maine'))
    assert(!Object.values(await owners(ctx, admin, 'season-2', cells)).includes('Alty'), 'Alty has no cell')
    const visitor = await ctx.join('Visitor')
    await ctx.sync(admin, [maine, visitor], 20)

    // Both accounts' archives from the one cell, and no ender chest by default.
    let pages = await pagesOf(ctx, admin, visitor, cell)
    assert(pages.length === 2, `the main's page and the alt's: ${JSON.stringify(pages)}`)
    await showVault(ctx, admin, 'owner')
    pages = await pagesOf(ctx, admin, visitor, cell)
    assert(pages.length === 2, `a visitor sees no ender chest: ${JSON.stringify(pages)}`)
    pages = await pagesOf(ctx, admin, maine, cell)
    assert(pages.length === 4 && pages[1].includes('emerald') && pages[3].includes('lapis_lazuli'), `the owner sees both: ${JSON.stringify(pages)}`)
    await showVault(ctx, admin, 'everyone')
    pages = await pagesOf(ctx, admin, visitor, cell)
    assert(pages.length === 4, `everyone sees them: ${JSON.stringify(pages)}`)

    // Looked at only: nothing left the vault.
    assert(await ctx.itemCount(admin, 'Visitor') === 0 && await ctx.itemCount(admin, 'Maine') === 0, 'nobody took anything')
    assert((await ctx.archive(admin, 'Maine', 2)).vault === 5, `the vault keeps it: ${JSON.stringify(await ctx.archive(admin, 'Maine', 2))}`)
  }
}
