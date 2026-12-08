// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The biome explorer and checklists (M10 plan, R1 and R2). The catalogue lists the server's own
// advancements, with Adventuring Time's biomes as its criteria. Alex visits biomes, and the explorer
// ticks them off. Alex sees which biomes they have; Sam, logged in, sees only Alex's counts; an
// admin sees everything; a visitor sees nothing. Alex's progress still reads once Alex is offline,
// from the game's own file. /web privacy hides Sam's counts from everyone else. On the page, the
// explorer draws a tile per biome, filters to the ones to go, and gives a hint on each, and the
// checklists list what a multi-step advancement still needs.
import { MINUTE, assert } from '../lib/context.mjs'
import { dashboard, loginOnPage, openPage } from '../lib/browser.mjs'
import { WebClient, login, uuid } from '../lib/web.mjs'

const TIME = 'minecraft:adventure/adventuring_time'
const VISITED = ['minecraft:desert', 'minecraft:snowy_plains', 'minecraft:jungle']

export default {
  name: 'm10-biomes',
  timeoutMs: 5 * MINUTE,
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    const { origin } = await dashboard(ctx, admin)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)

    // The catalogue: public, from the server's own advancements.
    const visitor = new WebClient(ctx)
    const catalogue = await visitor.get('/api/v1/advancements')
    assert(catalogue.status === 200, `the catalogue: ${catalogue.status} ${catalogue.text}`)
    const time = catalogue.json.advancements.find((a) => a.id === TIME)
    assert(time && time.title === 'Adventuring Time' && time.criteria.includes('minecraft:desert'), `Adventuring Time and its biomes: ${JSON.stringify(time)}`)
    assert(catalogue.json.biomes.required.length === time.criteria.length, 'the biomes it needs are its criteria')
    assert(catalogue.json.advancements.every((a) => !a.id.includes(':recipes/')), 'no recipe unlocks')
    assert(catalogue.json.advancements.some((a) => a.id === 'minecraft:husbandry/balanced_diet' && a.criteria.length > 10), 'A Balanced Diet has its foods')

    for (const biome of VISITED) {
      await ctx.command(admin, `/advancement grant Alex only ${TIME} ${biome}`, /^Granted (the )?criterion/)
    }
    await ctx.command(admin, '/advancement grant Alex only minecraft:husbandry/balanced_diet apple', /^Granted (the )?criterion/)

    const alexPhone = new WebClient(ctx)
    const samPhone = new WebClient(ctx)
    const adminPhone = new WebClient(ctx)
    await login(ctx, alex, alexPhone)
    await login(ctx, sam, samPhone)
    await ctx.command(admin, `/scenario permit ${admin.username} seasons.web.admin`, /^Permitted /)
    await login(ctx, admin, adminPhone)
    const path = `/api/v1/players/${uuid('Alex')}/advancements`

    // Alex's own: which biomes, and what's still to go.
    const own = await alexPhone.get(path)
    assert(own.status === 200, `Alex's own progress: ${own.status} ${own.text}`)
    const biomes = own.json.advancements[TIME]
    assert(VISITED.every((b) => biomes.awarded.includes(b)), `the biomes Alex visited: ${JSON.stringify(biomes)}`)
    assert(own.json.counts.biomes >= VISITED.length && own.json.counts.biomesNeeded === time.criteria.length, `the counts: ${JSON.stringify(own.json.counts)}`)
    assert(own.json.advancements['minecraft:husbandry/balanced_diet'].awarded.includes('apple'), 'the apple counts')

    // Sam sees the counts and nothing more; a visitor, nothing.
    const others = await samPhone.get(path)
    assert(others.status === 200 && others.json.counts.biomes >= VISITED.length, `Sam sees Alex's counts: ${others.text}`)
    assert(others.json.advancements === undefined, `but not which biomes: ${others.text}`)
    assert((await visitor.get(path)).status === 401, 'a visitor sees nothing')
    // Alex is a live bot, so the game may tick off the biome Alex stands in between two reads:
    // the admin sees every biome Alex had, which biomes and not just how many.
    const full = await adminPhone.get(path)
    const seen = full.json.advancements?.[TIME]?.awarded ?? []
    assert(biomes.awarded.every((b) => seen.includes(b)), `an admin sees it all: ${full.text}`)

    // Everyone's counts, for the leader's line.
    const leaders = await samPhone.get('/api/v1/advancements/progress')
    assert(leaders.status === 200, `everyone's counts: ${leaders.status} ${leaders.text}`)
    const alexLine = leaders.json.players.find((p) => p.player.name === 'Alex')
    assert(alexLine && alexLine.biomes >= VISITED.length, `Alex on it: ${leaders.text}`)
    assert(!JSON.stringify(leaders.json).includes('minecraft:desert'), 'counts only')

    // Offline, from the game's own file.
    await ctx.leave(alex)
    await ctx.eventually(async () => {
      const offline = await alexPhone.get(path)
      assert(offline.status === 200 && VISITED.every((b) => offline.json.advancements[TIME].awarded.includes(b)),
        `Alex's progress, offline: ${offline.status} ${offline.text}`)
    })

    // /web privacy hides Sam's counts from everyone else.
    await ctx.command(sam, '/web privacy', /^You're now hidden from the dashboard's leaderboards/)
    await ctx.eventually(async () => {
      assert((await alexPhone.get(`/api/v1/players/${uuid('Sam')}/advancements`)).status === 404, 'Sam is hidden from Alex')
      const now = await alexPhone.get('/api/v1/advancements/progress')
      assert(!now.json.players.some((p) => p.player.name === 'Sam'), `and from the counts: ${now.text}`)
    })
    assert((await samPhone.get(`/api/v1/players/${uuid('Sam')}/advancements`)).status === 200, 'but not from Sam')

    // On the page, as Alex.
    const again = await ctx.join('Alex')
    const page = await openPage(ctx, origin, '/')
    await loginOnPage(ctx, page, again)
    const text = await page.waitForWidget('biomes', new RegExp(`\\d+ of ${time.criteria.length} biomes`))
    ctx.log(`explorer: ${text.slice(0, 120)}`)
    const tiles = page.page.locator('[data-widget="biomes"] .tile')
    assert(await tiles.count() >= time.criteria.length, `a tile per biome: ${await tiles.count()}`)
    assert(await page.page.locator('[data-widget="biomes"] .tile.done').count() >= VISITED.length, 'the visited ones ticked')
    await page.page.locator('[data-widget="biomes"] [data-filter="todo"]').click()
    await ctx.eventually(async () => {
      const shown = await page.page.locator('[data-widget="biomes"] .tile.done:visible').count()
      assert(shown === 0, `to go hides the visited: ${shown}`)
    })
    const desert = page.page.locator('[data-widget="biomes"] [data-id="minecraft:desert"]')
    assert(await desert.count() === 1, 'the desert has its tile')
    await page.waitForWidget('checklists', /A Balanced Diet/)
    page.check('the explorer')
    await page.close()
  }
}
