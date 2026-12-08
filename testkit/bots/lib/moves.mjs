// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Cells with contents to move (M14): a gallery of two cells, Alex's with a chest of diamonds and an
// armour stand in a helmet, Sam's with an item frame holding an apple on a stone block.
import { assert } from './context.mjs'
import { FLOOR, blockItems, buildBareGallery, selectorData } from './hall.mjs'
import { standAt } from './visits.mjs'
import { launchFrontier } from './zones.mjs'

/** Where the pair's cells are and where things stand in each, as decoratedPair builds them. */
export function pairLayout () {
  const cells = [0, 1].map((i) => ({ id: `c${i + 1}`, key: `season-3:c${i + 1}`, x0: 20 + 6 * i, x1: 24 + 6 * i, z0: 23, z1: 27 }))
  return {
    cells,
    chest: (c) => ({ x: c.x0 + 1, y: FLOOR, z: c.z0 + 1 }),
    stand: (c) => ({ x: c.x0 + 3, y: FLOOR, z: c.z0 + 1 }),
    base: (c) => ({ x: c.x0 + 1, y: FLOOR, z: c.z0 + 3 }),
    frame: (c) => ({ x: c.x0 + 1, y: FLOOR + 1, z: c.z0 + 3 })
  }
}

/** Builds the gallery and decorates both cells; returns the cells and where things are in each. */
export async function decoratedPair (ctx, admin) {
  await launchFrontier(ctx, admin)
  const cells = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 2, x: 20, z: 20 })
  await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
  await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
  await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
  await ctx.command(admin, '/hof cell assign season-3:c1 Alex', /^Assigned season-3:c1 to Alex for Season 3\.$/)
  await ctx.command(admin, '/hof cell assign season-3:c2 Sam', /^Assigned season-3:c2 to Sam for Season 3\.$/)
  const [one, two] = cells
  // The same places in each cell, relative to its corner.
  const chest = (c) => ({ x: c.x0 + 1, y: FLOOR, z: c.z0 + 1 })
  const stand = (c) => ({ x: c.x0 + 3, y: FLOOR, z: c.z0 + 1 })
  const base = (c) => ({ x: c.x0 + 1, y: FLOOR, z: c.z0 + 3 })
  const frame = (c) => ({ x: c.x0 + 1, y: FLOOR + 1, z: c.z0 + 3 })
  await ctx.command(admin, `/setblock ${chest(one).x} ${chest(one).y} ${chest(one).z} minecraft:chest`, /^Changed the block/)
  await ctx.command(admin, `/item replace block ${chest(one).x} ${chest(one).y} ${chest(one).z} container.0 with minecraft:diamond 7`, /^Replaced /)
  await ctx.command(admin, `/summon minecraft:armor_stand ${stand(one).x + 0.5} ${stand(one).y} ${stand(one).z + 0.5} {equipment:{head:{id:"minecraft:golden_helmet",count:1}}}`, /^Summoned new /)
  await ctx.command(admin, `/setblock ${base(two).x} ${base(two).y} ${base(two).z} minecraft:stone`, /^Changed the block/)
  await ctx.command(admin, `/summon minecraft:item_frame ${frame(two).x} ${frame(two).y} ${frame(two).z} {Facing:1b,Item:{id:"minecraft:apple",count:1}}`, /^Summoned new /)
  return { cells, chest, stand, base, frame }
}

/** Whether a cell holds Alex's things (its chest of 7 diamonds and its stand in a helmet). */
export async function holdsAlexs (ctx, admin, c, at) {
  const items = await blockItems(ctx, admin, at.chest(c))
  const helmet = await selectorData(ctx, admin, standSelector(at.stand(c)), 'equipment.head.id')
  return items !== null && /minecraft:diamond/.test(items) && /count: 7/.test(items) && /golden_helmet/.test(helmet ?? '')
}

/** Whether a cell holds Sam's things (a stone block and a frame with an apple on it). */
export async function holdsSams (ctx, admin, c, at) {
  const b = at.base(c)
  const f = at.frame(c)
  const stone = await ctx.holds(admin, `block ${b.x} ${b.y} ${b.z} minecraft:stone`)
  const apple = await selectorData(ctx, admin, `@e[type=minecraft:item_frame,x=${f.x},y=${f.y},z=${f.z},dx=0,dy=0,dz=0,limit=1]`, 'Item.id')
  return stone && /apple/.test(apple ?? '')
}

/** How many of a kind of entity, and stacks of dropped items, are anywhere in the gallery. */
export async function countIn (ctx, admin, type) {
  const line = await ctx.command(admin, `/execute if entity @e[type=${type},x=18,y=${FLOOR - 1},z=18,dx=20,dy=10,dz=12]`, /^Test (passed|failed)/)
  const m = /count: (\d+)/.exec(line)
  return line.startsWith('Test failed') ? 0 : Number(m ? m[1] : 1)
}

function standSelector (at) {
  return `@e[type=minecraft:armor_stand,x=${at.x},y=${at.y},z=${at.z},dx=0,dy=1,dz=0,limit=1]`
}

export function assertOnce (count, what) {
  assert(count === 1, `exactly one ${what}: ${count}`)
}
