// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Hall displays (M14): a launched season with a hub to put displays in, and reading what they say.
import { FLOOR, selectorData } from './hall.mjs'
import { plain } from './museum.mjs'
import { standAt } from './visits.mjs'
import { launchFrontier } from './zones.mjs'

/** A launched Season 3 with a hub from x 64 to 76, z 20 to 30, and the admin standing in it. */
export async function hub (ctx, admin) {
  await launchFrontier(ctx, admin)
  await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
  await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
  await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
}

/** Every text a display shows: its text displays within a few blocks of its block, joined. */
export async function displayText (ctx, admin, at) {
  const texts = []
  for (let i = 0; i < 8; i++) {
    const data = await selectorData(ctx, admin, `@e[type=minecraft:text_display,x=${at.x + 0.5},y=${at.y + 2},z=${at.z + 0.5},distance=..5,limit=1,sort=nearest,tag=!m14seen]`, 'text')
    if (data === null) break
    texts.push(plain(data))
    await ctx.command(admin, `/tag @e[type=minecraft:text_display,x=${at.x + 0.5},y=${at.y + 2},z=${at.z + 0.5},distance=..5,limit=1,sort=nearest,tag=!m14seen] add m14seen`, /(Added tag|Nothing changed)/)
  }
  await ctx.command(admin, `/tag @e[type=minecraft:text_display,tag=m14seen] remove m14seen`, /(Removed tag|No entity|Nothing changed|Found no)/)
  return texts.join('\n')
}

/** How many figures stand within a few blocks of a display's block. */
export async function figuresNear (ctx, admin, at) {
  const line = await ctx.command(admin, `/execute if entity @e[type=minecraft:mannequin,x=${at.x + 0.5},y=${at.y + 1},z=${at.z + 0.5},distance=..4]`, /^Test (passed|failed)/)
  return line.startsWith('Test failed') ? 0 : Number(/count: (\d+)/i.exec(line)?.[1] ?? 1)
}

/** Sets a player's play time, in minutes, as the game counts it. */
export async function playTime (ctx, admin, name, minutes) {
  await ctx.command(admin, `/scenario stat ${name} minecraft:play_time ${minutes * 60 * 20}`, /^Set minecraft:play_time of /)
}
