// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A129 (1.8.4). With opens: homecoming, lateCells: final, finalStarts: before-end and finalBefore:
// 7d: the dragon dies, Homecoming comes, and the players who played are dealt cells by rank. A
// player who first joins after is welcomed to Season 3 free play and gets no cell. Planning the end
// 30 days out puts final decorating 23 days out; when it comes, the late player is dealt the free
// cell, and a player first joining then is dealt one at login.
import { DAY, HOUR, SECOND, assert } from '../lib/context.mjs'
import { FLOOR, buildBareGallery, owners } from '../lib/hall.mjs'
import { standAt } from '../lib/visits.mjs'
import { launchFrontier } from '../lib/zones.mjs'

const TOLD = /^Your Hall of Fame cell for Season 3 is (c\d) in season-3\.$/

export default {
  name: 'a129-free-play',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    await launchFrontier(ctx, admin)
    const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 5, x: 20, z: 20 })
    await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
    await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
    await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
    await ctx.command(admin, '/season config set cells.assignment ranked', /cells\.assignment/)
    await ctx.command(admin, '/season config set decorating.opens homecoming', /decorating\.opens/)
    await ctx.command(admin, '/season config set decorating.lateCells final', /decorating\.lateCells/)
    await ctx.command(admin, '/season config set decorating.finalStarts before-end', /decorating\.finalStarts/)
    await ctx.command(admin, '/season zone until homecoming dragon', /^Homecoming now happens /)

    // The dragon dies: Homecoming, decorating, and everyone who played dealt a cell.
    const samTold = ctx.waitForMessages(sam, TOLD, 40 * SECOND, 'Sam\'s cell')
    const alexTold = ctx.waitForMessages(alex, TOLD, 40 * SECOND, 'Alex\'s cell')
    await ctx.command(admin, '/execute in minecraft:the_end run forceload add -16 -16 16 16', /^(Marked|No chunks were marked)/)
    await ctx.command(admin, '/execute in minecraft:the_end run summon minecraft:ender_dragon 0 100 0 {Tags:["seasons_test"]}', /^Summoned /)
    await ctx.command(admin, '/kill @e[type=minecraft:ender_dragon,tag=seasons_test]', /^Killed /)
    await samTold
    await alexTold
    await ctx.command(admin, '/season status', /^Phase: Active, Open stage · free play$/)

    // Kim first joins now: welcomed to free play, and no cell.
    await ctx.advance(admin, HOUR)
    const kim = await ctx.join('Kim')
    const welcome = ctx.waitForMessages(kim, /^Welcome to Season 3 free play! (The dragon fell on \d{4}-\d{2}-\d{2} and Homecoming opened|Homecoming has opened) the old world\. Build, explore and play as you like\. You'll get a cell in the Hall of Fame for final decorating, 7 days before the season ends\.$/, 20 * SECOND, 'Kim\'s welcome')
    await welcome
    await ctx.sync(admin, [kim], 40)
    let assigned = await owners(ctx, admin, 'season-3', cells)
    assert(!Object.values(assigned).includes('Kim'), `Kim has no cell in free play: ${JSON.stringify(assigned)}`)
    await ctx.command(admin, '/season decorate status', [/^1 first played after decorating opened and get a cell in final decorating: Kim\./, /^Final decorating starts by decorating\.finalBefore before the end/])

    // Planning the end puts final decorating on the calendar, 7 days before it.
    await ctx.command(admin, `/season schedule end ${ctx.isoIn(30 * DAY)}`, /./)
    await ctx.command(admin, '/season decorate status', /^Final decorating starts \S+ \S+ \S+ \(in 23 days\)\./)

    // When it comes: announced, and Kim is dealt the nearest free cell.
    const started = ctx.waitForMessages(alex, /^Final decorating has started: Season 3 ends in 7 days\./, 30 * SECOND, 'the start')
    const kimTold = ctx.waitForMessages(kim, TOLD, 30 * SECOND, 'Kim\'s cell')
    await ctx.advance(admin, 23 * DAY)
    await started
    await kimTold
    await ctx.command(admin, '/season status', /^Phase: Active, Open stage · final decorating$/)

    // Someone first joining now is dealt one at login, as without free play.
    await ctx.join('Lee')
    await ctx.eventually(async () => {
      assigned = await owners(ctx, admin, 'season-3', cells)
      assert(Object.values(assigned).includes('Kim') && Object.values(assigned).includes('Lee'), `Kim and Lee have cells: ${JSON.stringify(assigned)}`)
    })
  }
}
