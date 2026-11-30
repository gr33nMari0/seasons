// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Trading in the hub (M11 plan, H3; questions 388). Off as installed. With hof.exchange always, a
// player drops an item in the hub and another picks it up; nothing is dropped in a wing. What
// nobody took goes back to its dropper when the end countdown starts, and into their vault's
// Returned page if they are away.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { drop as dropHeld, hallToVisit, standAt } from '../lib/visits.mjs'

const IN_HUB = { x: 12, y: FLOOR, z: 25 }
const FAR = { x: 12, y: FLOOR, z: 21 }
const IN_WING = { x: 38, y: FLOOR, z: 21 }

/** Drops what a player holds; resolves with whether it left their hands. */
async function drop (ctx, admin, name) {
  const before = await ctx.itemCount(admin, name)
  await dropHeld(ctx, admin, name)
  await ctx.sync(admin, [], 2)
  return await ctx.itemCount(admin, name) < before
}

async function give (ctx, admin, name, item, count) {
  await ctx.command(admin, `/clear ${name}`, /^(Removed|No items were found)/)
  await ctx.command(admin, `/item replace entity ${name} weapon.mainhand with ${item} ${count}`, /^Replaced /)
}

export default {
  name: 'm11-exchange',
  async run (ctx) {
    const admin = await ctx.admin()
    await ctx.join('Alex')
    const kim = await ctx.join('Kim')
    await hallToVisit(ctx, admin)
    await standAt(ctx, admin, 'SeasonsAdmin', { x: 60, y: FLOOR, z: 60 })
    await standAt(ctx, admin, 'Alex', IN_HUB)
    await give(ctx, admin, 'Alex', 'minecraft:diamond', 4)
    assert(!await drop(ctx, admin, 'Alex'), 'nothing is dropped in the Hall as installed')

    await ctx.command(admin, '/season config set hof.exchange always', /^Set hof\.exchange to always /)
    await standAt(ctx, admin, 'Alex', IN_WING)
    assert(!await drop(ctx, admin, 'Alex'), 'nor in a wing while trading is on')

    await standAt(ctx, admin, 'Alex', IN_HUB)
    assert(await drop(ctx, admin, 'Alex'), 'dropped in the hub')
    await ctx.eventually(async () => assert(await ctx.holds(admin, `entity @e[type=minecraft:item,x=8,y=${FLOOR - 1},z=20,dx=11,dy=11,dz=10]`), 'it lies in the hub'))
    // Kim walks up and takes it.
    await standAt(ctx, admin, 'Alex', FAR)
    const before = await ctx.itemCount(admin, 'Kim')
    await ctx.command(admin, '/execute as @e[type=minecraft:item,limit=1] run data merge entity @s {PickupDelay:0s}', /^Modified entity data/)
    await ctx.command(admin, '/execute at @e[type=minecraft:item,limit=1] run tp Kim ~ ~ ~', /^Teleported /)
    await ctx.eventually(async () => assert(await ctx.itemCount(admin, 'Kim') > before, 'Kim picked it up'))

    // Left on the floor as the countdown starts: back to whoever dropped it.
    await standAt(ctx, admin, 'Kim', { x: 60, y: FLOOR, z: 60 })
    await give(ctx, admin, 'Alex', 'minecraft:emerald', 1)
    await standAt(ctx, admin, 'Alex', IN_HUB)
    assert(await drop(ctx, admin, 'Alex'), 'an emerald dropped')
    await ctx.command(admin, '/season end', /^Season 2 ends in 10 minutes/)
    await ctx.eventually(async () => assert(!await ctx.holds(admin, `entity @e[type=minecraft:item,x=8,y=${FLOOR - 1},z=20,dx=11,dy=11,dz=10]`), 'the floor is clear'))
    await ctx.eventually(async () => assert(await ctx.holds(admin, 'items entity Alex container.* minecraft:emerald') || await ctx.holds(admin, 'items entity Alex weapon.mainhand minecraft:emerald'), 'Alex has the emerald back'))
    assert(!await drop(ctx, admin, 'Alex'), 'nothing is dropped during the countdown')
    assert(kim)
  }
}
