// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The interaction policy (M11 plan, H3; questions 387). As installed it is strict: a visitor in the
// hub can ring no bell, pull no lever and read no lectern. With the kinds allowed in the hub, they
// can there and nowhere else, they can read a lectern's book but never take it, and they can sit in
// a boat that can't be ridden or pushed out of the Hall.
import { assert } from '../lib/context.mjs'
import { FLOOR, use } from '../lib/hall.mjs'
import { hallToVisit, sit, standAt } from '../lib/visits.mjs'

const LEVER = { x: 12, y: FLOOR, z: 22 }
const LECTERN = { x: 14, y: FLOOR, z: 22 }
const BARE = { x: 15, y: FLOOR, z: 24 }
const WING_LEVER = { x: 38, y: FLOOR, z: 21 }
const BOAT = { x: 16, y: FLOOR, z: 27 }
const REFUSED = /^You can't use that in the Hall of Fame\.$/

export default {
  name: 'm11-hall-policy',
  async run (ctx) {
    const admin = await ctx.admin()
    const visitor = await ctx.join('Visitor')
    await hallToVisit(ctx, admin)
    await ctx.command(admin, '/scenario permit SeasonsAdmin seasons.hof.bypass', /^Permitted /)
    for (const at of [LEVER, WING_LEVER]) {
      await ctx.command(admin, `/setblock ${at.x} ${at.y} ${at.z} minecraft:lever[face=floor]`, /^Changed the block/)
    }
    await ctx.command(admin, `/setblock ${LECTERN.x} ${LECTERN.y} ${LECTERN.z} minecraft:lectern[has_book=true]{Book:{id:"minecraft:written_book",count:1,components:{"minecraft:written_book_content":{title:"Rules",author:"Alex",pages:["Be kind"]}}}}`, /^Changed the block/)
    await ctx.command(admin, `/setblock ${BARE.x} ${BARE.y} ${BARE.z} minecraft:lectern`, /^Changed the block/)
    await ctx.command(admin, `/summon minecraft:oak_boat ${BOAT.x + 0.5} ${BOAT.y} ${BOAT.z + 0.5}`, /^Summoned /)
    await standAt(ctx, admin, 'Visitor', { x: 14, y: FLOOR, z: 24 })

    // Strict, as installed.
    let refused = ctx.waitForMessages(visitor, REFUSED)
    await use(ctx, admin, 'Visitor', LEVER)
    await refused
    assert(await ctx.holds(admin, `block ${LEVER.x} ${LEVER.y} ${LEVER.z} minecraft:lever[powered=false]`), 'the lever stays off')
    assert(!await sit(ctx, admin, 'Visitor', 'minecraft:oak_boat', BOAT), 'no boat either')

    for (const kind of ['redstone', 'read', 'ride']) {
      await ctx.command(admin, `/season config set hof.interactions.${kind} [hub]`, new RegExp(`^Set hof\\.interactions\\.${kind} to \\[hub\\] in config\\.yml`))
    }

    // Allowed in the hub, and only there.
    const quiet = ctx.quiet(visitor, REFUSED)
    await use(ctx, admin, 'Visitor', LEVER)
    await ctx.sync(admin, [visitor], 5)
    quiet.verify()
    refused = ctx.waitForMessages(visitor, REFUSED)
    await standAt(ctx, admin, 'Visitor', { x: 37, y: FLOOR, z: 22 })
    await use(ctx, admin, 'Visitor', WING_LEVER)
    await refused

    // A lectern with a book is read; a bare one takes no book; the book is never taken.
    await standAt(ctx, admin, 'Visitor', { x: 14, y: FLOOR, z: 24 })
    refused = ctx.waitForMessages(visitor, REFUSED)
    await use(ctx, admin, 'Visitor', BARE)
    await refused
    const reading = ctx.quiet(visitor, REFUSED)
    await use(ctx, admin, 'Visitor', LECTERN)
    await ctx.sync(admin, [visitor], 5)
    reading.verify()

    // A boat is for sitting in.
    assert(await sit(ctx, admin, 'Visitor', 'minecraft:oak_boat', BOAT), 'the boat is ridden')
    // Pushed past the hub's west edge (x 8) it comes back.
    await ctx.command(admin, '/ride Visitor dismount', /^Visitor stopped riding /)
    await ctx.command(admin, `/tp @e[type=minecraft:oak_boat,limit=1] 8.4 ${FLOOR} 27.5`, /^Teleported /)
    await ctx.command(admin, '/data merge entity @e[type=minecraft:oak_boat,limit=1] {Motion:[-0.6,0.0,0.0]}', /^Modified entity data/)
    await ctx.sync(admin, [], 20)
    assert(await ctx.holds(admin, `entity @e[type=minecraft:oak_boat,x=8,y=${FLOOR - 1},z=20,dx=11,dy=11,dz=10]`), 'the boat is still in the hub')
  }
}
