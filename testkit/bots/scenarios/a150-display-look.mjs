// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A150 (1.12.1). A podium's figures show no name tag of their own. A leaderboard added
// with --facing fixed --scale 2 is a fixed text display at size 2; /hof display set turns it back
// to its reader at size 1, and /hof undo puts the size back. From the wand's menu on its block the
// admin picks it up, turns it, is refused outside the Hall, and stands it two blocks away; a left
// click puts a held display back.
import { assert } from '../lib/context.mjs'
import { FLOOR, selectorData } from '../lib/hall.mjs'
import { displayText, figuresNear, hub, playTime } from '../lib/displays.mjs'
import { pick, wandMenu } from '../lib/links.mjs'
import { click, giveWand } from '../lib/wand.mjs'

const GROUND = FLOOR - 1

/** The text display nearest a point, as entity data at a path; null if none. */
function nearest (ctx, admin, at, path) {
  return selectorData(ctx, admin, `@e[type=minecraft:text_display,x=${at.x},y=${at.y},z=${at.z},distance=..3,limit=1,sort=nearest]`, path)
}

async function scroll (ctx, admin, bot) {
  const to = (bot.quickBarSlot + 8) % 9
  await ctx.command(admin, `/scenario scroll ${bot.username} ${to} sneak`, /^Scrolled /)
}

export default {
  name: 'a150-display-look',
  timeoutMs: 180_000,
  async run (ctx) {
    const admin = await ctx.admin()
    for (const name of ['Alex', 'Sam', 'Kim']) await ctx.join(name)
    await hub(ctx, admin)
    await playTime(ctx, admin, 'Alex', 300)
    await playTime(ctx, admin, 'Sam', 200)
    await playTime(ctx, admin, 'Kim', 100)

    // The podium: its text names the figures, which show no name tag or label of their own.
    const podium = { x: 70, y: GROUND, z: 22 }
    await ctx.command(admin, `/hof display add best podium play-time --at ${podium.x} ${podium.y} ${podium.z}`, /^Added the podium best/)
    await ctx.eventually(async () => assert(await figuresNear(ctx, admin, podium) === 3, 'three figures'), 20_000)
    const mannequin = `@e[type=minecraft:mannequin,x=${podium.x + 0.5},y=${podium.y + 2},z=${podium.z + 0.5},distance=..1,limit=1]`
    assert(!/1b|true/.test(await selectorData(ctx, admin, mannequin, 'CustomNameVisible') ?? ''), 'no name tag')
    const description = await selectorData(ctx, admin, mannequin, 'description')
    const hidden = await selectorData(ctx, admin, mannequin, 'hide_description')
    assert(description === null || /1b|true/.test(hidden ?? ''), `no "NPC" label: ${description} ${hidden}`)
    assert(/1\. Alex/.test(await displayText(ctx, admin, podium)), 'the podium names first place')

    // A fixed leaderboard at size 2.
    const board = { x: 74, y: GROUND, z: 27 }
    await ctx.command(admin, `/hof display add kills leaderboard play-time --facing fixed --scale 2 --at ${board.x} ${board.y} ${board.z}`, /^Added the leaderboard kills/)
    const text = { x: board.x + 0.5, y: board.y + 2.5, z: board.z + 0.5 }
    await ctx.eventually(async () => {
      assert(/fixed/.test(await nearest(ctx, admin, text, 'billboard') ?? ''), 'it keeps its facing')
      assert(/2\.0f/.test(await nearest(ctx, admin, text, 'transformation.scale') ?? ''), 'at size 2')
    }, 20_000)
    await ctx.command(admin, '/hof display info kills', /facing fixed, size 2/)

    await ctx.command(admin, '/hof display set kills facing viewer', /^Display kills now faces viewer at size 2\.$/)
    await ctx.command(admin, '/hof display set kills scale 1', /^Display kills now faces viewer at size 1\.$/)
    await ctx.eventually(async () => {
      assert(/center/.test(await nearest(ctx, admin, text, 'billboard') ?? ''), 'it turns to its reader')
      assert(/1\.0f/.test(await nearest(ctx, admin, text, 'transformation.scale') ?? ''), 'at size 1')
    }, 40_000)
    await ctx.command(admin, '/hof undo', /^Put the Hall's displays back as they were\.$/)
    await ctx.command(admin, '/hof display info kills', /facing viewer, size 2/)

    // The wand: pick it up, turn it, refused outside the Hall, stood two blocks away.
    await giveWand(ctx, admin)
    await wandMenu(ctx, admin, admin, board)
    await pick(ctx, admin, 'sticky_piston', /^Holding display kills: /)
    await scroll(ctx, admin, admin)
    await Promise.all([ctx.waitForMessages(admin, /^Displays go in the hub/), click(ctx, admin, admin.username, { x: 90, y: GROUND, z: 25 })])
    const moved = { x: board.x - 2, y: board.y, z: board.z }
    await Promise.all([ctx.waitForMessages(admin, /^Moved display kills to 72, -61, 27\.$/), click(ctx, admin, admin.username, moved)])
    await ctx.command(admin, '/hof display info kills', /at 72 -61 27, facing viewer/)
    await ctx.eventually(async () => assert(/Play time/.test(await displayText(ctx, admin, moved)), 'it is drawn where it stands now'), 40_000)

    // A left click puts a held display back.
    await wandMenu(ctx, admin, admin, moved)
    await pick(ctx, admin, 'sticky_piston', /^Holding display kills: /)
    await Promise.all([ctx.waitForMessages(admin, /^Put display kills back\.$/), click(ctx, admin, admin.username, board, { left: true })])
    await ctx.command(admin, '/hof display info kills', /at 72 -61 27/)
  }
}
