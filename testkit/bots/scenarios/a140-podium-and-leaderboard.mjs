// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A140 (M14). A play-time podium in the hub stands the top three as mannequins, in order, and
// redraws within 30 s when the third passes the second; a player hidden from the leaderboards is
// left off and the next moves up. A mob-kills leaderboard lists the top five. Since M15, each
// viewer near it sees one line of their own under it, which nobody else sees: two players standing
// by the board each see the board and one more line, not each other's.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { displayText, figuresNear, hub, playTime } from '../lib/displays.mjs'
import { webConfig } from '../lib/web.mjs'

export default {
  name: 'a140-podium-and-leaderboard',
  timeoutMs: 180_000,
  async run (ctx) {
    const admin = await ctx.admin()
    const bots = {}
    for (const name of ['Alex', 'Sam', 'Kim', 'Ana']) bots[name] = await ctx.join(name)
    await webConfig(ctx, admin)
    await hub(ctx, admin)
    await playTime(ctx, admin, 'Alex', 300)
    await playTime(ctx, admin, 'Sam', 200)
    await playTime(ctx, admin, 'Kim', 100)
    await playTime(ctx, admin, 'Ana', 50)
    await playTime(ctx, admin, admin.username, 1)
    const podium = { x: 70, y: FLOOR - 1, z: 22 }
    await ctx.command(admin, `/hof display add best podium play-time --at ${podium.x} ${podium.y} ${podium.z}`, /^Added the podium best/)
    await ctx.eventually(async () => {
      assert(await figuresNear(ctx, admin, podium) === 3, 'three figures on the podium')
      const text = await displayText(ctx, admin, podium)
      assert(/1\. Alex/.test(text) && /2\. Sam/.test(text) && /3\. Kim/.test(text), `in order: ${text}`)
    }, 20_000)

    // Kim passes Sam: drawn again within 30 s.
    await playTime(ctx, admin, 'Kim', 250)
    await ctx.eventually(async () => {
      const text = await displayText(ctx, admin, podium)
      assert(/2\. Kim/.test(text) && /3\. Sam/.test(text), `Kim is second now: ${text}`)
    }, 70_000)

    // Alex hides from the leaderboards: left off, and Ana moves up to third.
    await ctx.command(bots.Alex, '/web privacy', /^You're now hidden from the dashboard's leaderboards/)
    await ctx.eventually(async () => {
      const text = await displayText(ctx, admin, podium)
      assert(!/Alex/.test(text) && /1\. Kim/.test(text) && /3\. Ana/.test(text), `Alex is left off: ${text}`)
    }, 70_000)

    // A mob-kills leaderboard, top five.
    for (const [name, kills] of [['Sam', 9], ['Kim', 7], ['Ana', 5]]) {
      await ctx.command(admin, `/scenario stat ${name} minecraft:mob_kills ${kills}`, /^Set /)
    }
    const board = { x: 74, y: FLOOR - 1, z: 28 }
    await ctx.command(admin, `/hof display add kills leaderboard mob-kills --at ${board.x} ${board.y} ${board.z}`, /^Added the leaderboard kills/)
    await ctx.eventually(async () => {
      const text = await displayText(ctx, admin, board)
      assert(/Mob kills/.test(text) && /1\. Sam · 9/.test(text) && /2\. Kim · 7/.test(text) && /3\. Ana · 5/.test(text), `the top five: ${text}`)
    }, 20_000)

    // Each viewer's own line (M15, M14's N2): seen by them alone.
    for (const name of ['Sam', 'Kim']) {
      await ctx.command(admin, `/tp ${name} ${board.x} ${board.y + 1} ${board.z + 3}`, /^Teleported /)
    }
    const near = (bot) => Object.values(bot.entities).filter((e) =>
      e.name === 'text_display' &&
      Math.abs(e.position.x - (board.x + 0.5)) < 3 &&
      Math.abs(e.position.z - (board.z + 0.5)) < 3).length
    await ctx.eventually(async () => {
      for (const name of ['Sam', 'Kim']) {
        assert(near(bots[name]) === 2, `${name} sees the board and their own line, not the other's: ${near(bots[name])}`)
      }
      const all = await ctx.command(admin, `/execute if entity @e[type=minecraft:text_display,x=${board.x + 0.5},y=${board.y + 2},z=${board.z + 0.5},distance=..3]`, /^Test (passed|failed)/)
      assert(/count: [3-9]/i.test(all), `the server holds a line for each of them: ${all}`)
    }, 20_000)
  }
}
