// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// What a player leaves riding comes back with them (questions 406). The game puts them back on it
// just after the join event, while Seasons holds them, and deletes it if that is refused. A boat
// with a villager aboard, a horse and a happy ghast in the world; a cushion and a horse in the
// Hall, where riding and spawning are refused; and a horse whose rider is archived at login, which
// stays where they left.
import { assert } from '../lib/context.mjs'
import { FLOOR } from '../lib/hall.mjs'
import { hallToVisit, sit, standAt } from '../lib/visits.mjs'
import { endSeason2, forceload, permit } from '../lib/zones.mjs'

const OUT = { x: 100, y: FLOOR, z: 130 }
const HUB = { x: 14, y: FLOOR, z: 25 }
const ANIMAL = 'NoAI:1b,PersistenceRequired:1b,'

export default {
  name: 'm1-mount-login',
  async run (ctx) {
    const admin = await ctx.admin()
    let pat = await ctx.join('Pat')
    await hallToVisit(ctx, admin)
    await forceload(ctx, admin, HUB, 16)

    const exists = (tag) => ctx.holds(admin, `entity @e[tag=${tag}]`)
    const mount = async (type, tag, at, nbt = '') => {
      await standAt(ctx, admin, 'Pat', at)
      await ctx.command(admin, `/summon minecraft:${type} ${at.x + 0.5} ${at.y} ${at.z + 0.5} {${nbt}Tags:["${tag}"]}`, /^Summoned /)
      // Catch-up may still hold them, and the summoned entity takes a tick to be found.
      await ctx.eventually(async () => assert(await sit(ctx, admin, 'Pat', `minecraft:${type}`, at), `Pat rides ${tag}`))
    }
    const relog = async (tag) => {
      await ctx.leave(pat)
      await ctx.sync(admin, [], 5)
      assert(!await exists(tag), `${tag} leaves with its rider`)
      pat = await ctx.join('Pat')
      await ctx.sync(admin, [pat], 5)
      assert(await exists(tag), `${tag} is back`)
      const line = await ctx.command(admin, `/execute as Pat on vehicle if entity @s[tag=${tag}]`, /^Test (passed|failed)/)
      assert(line.startsWith('Test passed'), `Pat is on ${tag}`)
    }
    const done = async () => {
      await ctx.command(admin, '/ride Pat dismount', /^Pat stopped riding /)
    }

    // In the world, twice each: what came back is saved and comes back again.
    const villager = 'Passengers:[{id:"minecraft:villager",NoAI:1b,Tags:["mate"]}],'
    for (const [type, nbt] of [['oak_boat', villager], ['horse', ANIMAL], ['happy_ghast', ANIMAL]]) {
      await mount(type, type, { ...OUT, x: OUT.x + 8 * ['oak_boat', 'horse', 'happy_ghast'].indexOf(type) }, nbt)
      await relog(type)
      await relog(type)
      if (type === 'oak_boat') assert(await exists('mate'), 'and so is the villager in the boat')
      await done()
    }

    // In the Hall: a cushion, where anyone sits, and a horse that a bypass holder rode.
    await mount('cushion', 'seat', HUB)
    await relog('seat')
    await done()
    await permit(ctx, admin, 'Pat', 'seasons.hof.bypass')
    await mount('horse', 'hallhorse', HUB, ANIMAL)
    await relog('hallhorse')
    await done()
    // Permits end as they leave, so the Hall refuses them again: only the coming back was let in.
    assert(!await sit(ctx, admin, 'Pat', 'minecraft:horse', HUB), 'riding in the Hall is still refused')

    // Archived as they log in: taken off the horse, which stays where they left.
    await mount('horse', 'left', { ...OUT, z: OUT.z - 10 }, ANIMAL)
    await ctx.leave(pat)
    await endSeason2(ctx, admin)
    pat = await ctx.join('Pat')
    await ctx.eventually(async () => {
      const at = await ctx.position(admin, 'Pat')
      assert(at.x < 60, `Pat was archived and moved to the Hall, at ${JSON.stringify(at)}`)
    })
    assert(await ctx.holds(admin, `entity @e[tag=left,x=${OUT.x + 0.5},y=${FLOOR},z=${OUT.z - 9.5},distance=..3]`), 'the horse stays where they left')
    assert(!ctx.serverLog().includes('reattach entity'), 'the game never failed to put a mount back')
  }
}
