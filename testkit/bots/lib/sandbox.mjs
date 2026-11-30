// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Building the practice world (M11 plan, P): the buildings from templates/sandbox placed on a flat
// world, marked with Seasons' own commands, and the world copied without anything of a player's.
import { cpSync, copyFileSync, existsSync, mkdirSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { FLOOR } from './hall.mjs'

const TEMPLATES = resolve(dirname(fileURLToPath(import.meta.url)), '../../../templates/sandbox')
const OVERWORLD = 'dimensions/minecraft/overworld'
const GROUND = FLOOR - 1

/** Where each building's lowest corner stands. */
const PLACES = {
  hub: { x: -8, z: -8 },
  wing: { x: 9, z: -6 },
  wing_empty: { x: -33, z: -6 },
  museum: { x: -6, z: 9 },
  old_base: { x: 60, z: 60 }
}

/** The finished wing's cells, four on each side of its hallway. */
export function cells () {
  const out = []
  const { x: wx, z: wz } = PLACES.wing
  for (const side of ['north', 'south']) {
    for (let i = 0; i < 4; i++) {
      const x = wx + 3 + 6 * i
      const back = side === 'north' ? wz + 1 : wz + 11
      const front = side === 'north' ? wz + 4 : wz + 8
      out.push({
        id: `c${out.length + 1}`,
        from: { x: x - 2, y: FLOOR, z: Math.min(back, front) },
        to: { x: x + 2, y: FLOOR + 3, z: Math.max(back, front) },
        figure: { x, y: FLOOR, z: back, yaw: side === 'north' ? 0 : 180 },
        archive: { x: x - 2, y: FLOOR, z: back },
        plaque: { x: x + 2, y: FLOOR, z: back },
        entry: { x, y: FLOOR, z: front, yaw: side === 'north' ? 180 : 0 }
      })
    }
  }
  return out
}

/** Places every building and marks the hub, the finished wing and the museum. */
export async function buildSandbox (ctx, admin) {
  // Where the game keeps structures saved in a world, by either name versions have had for it.
  for (const folder of ['generated/sandbox/structure', 'generated/sandbox/structures', `${OVERWORLD}/generated/sandbox/structure`]) {
    const structures = join(ctx.serverDir, 'world', folder)
    mkdirSync(structures, { recursive: true })
    for (const file of readdirSync(TEMPLATES)) copyFileSync(join(TEMPLATES, file), join(structures, file))
  }
  await ctx.command(admin, '/forceload add -40 -16 40 32', /^(Marked|No chunks were marked)/)
  await ctx.command(admin, '/forceload add 56 56 80 72', /^(Marked|No chunks were marked)/)
  for (const [name, { x, z }] of Object.entries(PLACES)) {
    await ctx.command(admin, `/place template sandbox:${name} ${x} ${GROUND} ${z}`, /^(Generated|Placed|Loaded) /, 20_000)
  }
  await ctx.command(admin, `/hof hall hub -8 ${GROUND} -8 8 ${FLOOR + 5} 8`, /^The Hall's hub now spans /)
  await ctx.command(admin, `/hof hall spawn 0 ${FLOOR} 0 -90`, /^The Hall spawn is now at /)
  await ctx.command(admin, '/hof gallery create season-1 1', /^Created gallery season-1 /)
  await ctx.command(admin, `/hof gallery bounds season-1 9 ${GROUND} -6 33 ${FLOOR + 4} 6`, /^Gallery season-1 now spans /)
  await ctx.command(admin, `/hof gallery entry season-1 10 ${FLOOR} 0 -90`, /^Gallery season-1's entry is now at /)
  for (const c of cells()) {
    const key = `season-1:${c.id}`
    await ctx.command(admin, `/hof cell new season-1 ${c.id}`, /^Created cell /)
    await ctx.command(admin, `/hof cell bounds ${key} ${c.from.x} ${c.from.y} ${c.from.z} ${c.to.x} ${c.to.y} ${c.to.z}`, /^Cell \S+ now spans /)
    for (const type of ['figure', 'archive', 'plaque', 'entry']) {
      const at = c[type]
      await ctx.command(admin, `/hof cell anchor ${key} ${type} ${at.x} ${at.y} ${at.z}${at.yaw === undefined ? '' : ` ${at.yaw}`}`, /^Added an? \w+ anchor to /)
    }
  }
  await ctx.command(admin, '/hof museum create museum', /^Created museum museum\./)
  await ctx.command(admin, `/hof gallery bounds museum -6 ${GROUND} 9 6 ${FLOOR + 4} 21`, /^Gallery museum now spans /)
  await ctx.command(admin, `/hof gallery entry museum 0 ${FLOOR} 10 0`, /^Gallery museum's entry is now at /)
  await ctx.command(admin, `/hof museum plinth add museum -3 ${FLOOR + 1} 17`, /^Added plinth museum:p1 /)
  await ctx.command(admin, `/hof museum plinth egg museum 1 0 ${FLOOR + 1} 17`, /^Added Season 1's egg plinth /)
  await ctx.command(admin, `/hof museum plinth egg museum 2 3 ${FLOOR + 1} 17`, /^Added Season 2's egg plinth /)
}

/** What the practice world keeps of Seasons' folder: what was marked, and nothing of a player's. */
const SEASONS = ['hall.yml', 'links.yml', 'galleries', 'seasons', 'templates']

const README = `Seasons practice world
======================

A small flat world to try Seasons on: a hub, a finished wing with eight cells, an empty wing to mark
yourself, a museum, and an old base to draw a zone around.

1. Make a new Paper server with Seasons, and start it once so it makes its folders. Stop it.
2. Delete the server's world folder and put this zip's world folder there.
3. Start it and run /season setup: the wizard starts from the beginning.

The guide is at https://seasonsmc.petepeterepeat.com/docs/guides/practice/
`

/** Copies the built world into `sandbox/` beside it, ready to zip. Resolves with that folder. */
export function packSandbox (ctx) {
  const from = join(ctx.serverDir, 'world')
  const to = join(ctx.serverDir, 'sandbox')
  rmSync(to, { recursive: true, force: true })
  const keep = ['level.dat', `${OVERWORLD}/region`, `${OVERWORLD}/data/minecraft/world_gen_settings.dat`, ...SEASONS.map((p) => `${OVERWORLD}/seasons/${p}`)]
  for (const path of keep) {
    if (existsSync(join(from, path))) cpSync(join(from, path), join(to, 'world', path), { recursive: true })
  }
  writeFileSync(join(to, 'README.txt'), README)
  return to
}
