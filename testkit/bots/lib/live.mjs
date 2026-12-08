// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Live cells (M14): a gallery of one cell dealt at first join, and reading its figure and plaque.
import { FLOOR, buildBareGallery, selectorData } from './hall.mjs'
import { plain } from './museum.mjs'
import { standAt } from './visits.mjs'
import { launchFrontier } from './zones.mjs'

/** A launched season, a two-cell gallery laid out, the admin owning c2, cells dealt at first join. */
export async function liveGallery (ctx, admin) {
  await launchFrontier(ctx, admin)
  const [cell, other] = await buildBareGallery(ctx, admin, { id: 'season-3', season: 3, cells: 2, x: 20, z: 20 })
  await standAt(ctx, admin, admin.username, { x: 70, y: FLOOR, z: 25 })
  await ctx.command(admin, `/hof hall hub 64 ${FLOOR - 1} 20 76 ${FLOOR + 10} 30`, /^The Hall's hub now spans /)
  await ctx.command(admin, '/hof hall spawn', /^The Hall spawn is now at /)
  await ctx.command(admin, '/hof cell layout season-3', /^2 cells are shown as outlines\./)
  await ctx.command(admin, '/hof cell layout confirm', /^Laid out 2 cells\.$/)
  // The admin played the season too: their cell is the other one, so c1 waits for Alex.
  await ctx.command(admin, `/hof cell assign ${other.key} ${admin.username}`, /^Assigned /)
  await ctx.command(admin, '/season config set cells.dealAt first-join', /cells\.dealAt/)
  return cell
}

/** What the figure standing at a position wears in a slot, such as head or mainhand; null if none. */
export async function wears (ctx, admin, at, slot) {
  return selectorData(ctx, admin, `@e[type=minecraft:mannequin,x=${at.x},y=${at.y},z=${at.z},dx=0,dy=1,dz=0,limit=1]`, `equipment.${slot}.id`)
}

/** The plain text of the plaque nearest a position. */
export async function plaqueText (ctx, admin, at) {
  const data = await selectorData(ctx, admin, `@e[type=minecraft:text_display,x=${at.x + 0.5},y=${at.y + 1},z=${at.z + 0.5},distance=..2.5,limit=1,sort=nearest]`, 'text')
  return data === null ? null : plain(data)
}

/** Stands someone just outside the cell, near enough for it to redraw. */
export async function watch (ctx, admin, name, cell) {
  await standAt(ctx, admin, name, { x: cell.figure.x, y: FLOOR, z: cell.z0 - 2 })
}
