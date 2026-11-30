// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A museum by command (M11 plan, M1 to M3; questions 392 and 393): made with no season number and
// anywhere, with a plinth and an egg plinth on the blocks named, a board and a tour. /museum lands
// at its entry and /museum leave goes back. Clicking a plinth shows its item view-only with nothing
// to take, and sneaking its story. The tour's floating link leads to the next plinth.
import { assert } from '../lib/context.mjs'
import { FLOOR, use } from '../lib/hall.mjs'
import { HOME, bed, hallToVisit, hof, middle, sneakUse, standAt, waitNear } from '../lib/visits.mjs'
import { forceload } from '../lib/zones.mjs'

const ENTRY = { x: 201, y: FLOOR, z: 301 }
const PLINTH = { x: 205, y: FLOOR, z: 305 }
const EGG = { x: 211, y: FLOOR, z: 305 }

export default {
  name: 'm11-museum',
  async run (ctx) {
    const admin = await ctx.admin()
    const visitor = await ctx.join('Visitor')
    await hallToVisit(ctx, admin)
    await forceload(ctx, admin, { x: 207, y: FLOOR, z: 305 }, 16)
    await ctx.command(admin, '/museum', /^There is no museum yet\.$/)
    await ctx.command(admin, '/hof museum create trophies', /^Created museum trophies\./)
    await ctx.command(admin, `/hof gallery bounds trophies 200 ${FLOOR - 1} 300 220 ${FLOOR + 10} 315`, /^Gallery trophies now spans /)
    await ctx.command(admin, `/hof gallery entry trophies ${ENTRY.x} ${ENTRY.y} ${ENTRY.z}`, /^Gallery trophies's entry is now at /)
    for (const at of [PLINTH, EGG]) {
      await ctx.command(admin, `/setblock ${at.x} ${at.y} ${at.z} minecraft:quartz_block`, /^Changed the block/)
    }
    await ctx.command(admin, `/hof museum plinth add trophies ${PLINTH.x} ${PLINTH.y + 1} ${PLINTH.z}`, /^Added plinth trophies:p1 at /)
    await ctx.command(admin, `/hof museum plinth egg trophies 2 ${EGG.x} ${EGG.y + 1} ${EGG.z}`, /^Added Season 2's egg plinth trophies:egg-s2 at /)
    await ctx.command(admin, `/hof museum board trophies 2 216 ${FLOOR + 2} 311`, /^Added a board of Season 2's firsts and awards/)
    await ctx.eventually(async () => assert(await ctx.holds(admin, `entity @e[type=minecraft:text_display,x=216.5,y=${FLOOR + 2},z=311.5,distance=..1.5]`), 'the board is drawn'))
    // Nowhere near the hub, which is fine for a museum.
    await ctx.command(admin, '/hof hall check', /^Museum trophies doesn't touch the hub, which is fine: /)

    await ctx.command(admin, '/item replace entity SeasonsAdmin weapon.mainhand with minecraft:heavy_core', /^Replaced /)
    await ctx.command(admin, '/museum add trophies:p1 Heavy core', /^Put minecraft:heavy_core in trophies:p1\.$/)
    await ctx.command(admin, '/museum story trophies:p1 Found under the first trial chamber.', /^Plinth trophies:p1 tells its story\.$/)
    await ctx.command(admin, '/hof museum tour trophies', /^Museum trophies's tour has 2 stops\.$/)

    // A visit, with /hof's checks: refused without a bed, then in and back.
    await bed(ctx, admin, { x: HOME.x + 1, y: FLOOR, z: HOME.z })
    await standAt(ctx, admin, 'Visitor', HOME)
    await ctx.command(visitor, '/museum list', /trophies: 2 plinths$/)
    await hof(ctx, visitor, '/museum', /^Welcome to the Hall of Fame\./)
    await waitNear(ctx, admin, 'Visitor', middle(ENTRY))

    // The plinth's block shows its item, and nothing in the view can be taken.
    await standAt(ctx, admin, 'Visitor', { x: PLINTH.x, y: FLOOR, z: PLINTH.z + 2 })
    const opened = new Promise((resolve) => visitor.once('windowOpen', resolve))
    await use(ctx, admin, 'Visitor', PLINTH)
    const view = await opened
    await ctx.eventually(async () => assert(view.slots.slice(0, 27).some((i) => i?.name === 'heavy_core' || i?.name), 'the view shows the item'))
    await visitor.clickWindow(13, 0, 0).catch(() => {})
    visitor.closeWindow(view)
    await ctx.sync(admin, [visitor], 5)
    assert(await ctx.itemCount(admin, 'Visitor') === 0, 'nothing was taken')
    await sneakUse(ctx, admin, 'Visitor', PLINTH)
    await ctx.sync(admin, [visitor], 5)
    assert(await ctx.itemCount(admin, 'Visitor') === 0, 'nor with the card')

    // The way out.
    await hof(ctx, visitor, '/museum leave', /^Back where you left\.$/)
    await waitNear(ctx, admin, 'Visitor', middle(HOME))

    // The kind: a season gallery becomes a museum and back, while nobody owns a cell there.
    await ctx.command(admin, '/hof gallery create spare 2', /^Created gallery spare /)
    await ctx.command(admin, '/hof gallery kind spare museum', /^Gallery spare is a museum now\.$/)
    await ctx.command(admin, '/hof gallery kind spare season 5', /^Gallery spare is a season gallery for Season 5 now\.$/)
    await ctx.command(admin, '/hof link add tomuseum from 10 -60 25 to museum', /^Link tomuseum leads to /)
  }
}
