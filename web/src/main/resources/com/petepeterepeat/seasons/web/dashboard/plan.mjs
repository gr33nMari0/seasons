// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A wing's floor plan turned to lie flat with the hub's end on the left (1.8.0): pure geometry, in
// blocks, for the Hall of Fame page and its tests.

/**
 * How to turn a wing so it lies flat with the hub's end on the left: a quarter turn either way if
 * it is deeper than it is wide, else none or a half turn. Turning never mirrors, so cells keep their
 * places relative to one another.
 */
export function turn (wing, hubAt = hubLocal(wing)) {
  const Wd = wing.width
  const D = wing.depth
  const turns = D > Wd ? [1, 3] : [0, 2]
  const make = (q) => {
    const point = (x, z) => {
      switch (q) {
        case 1: return [D - z, x]
        case 2: return [Wd - x, D - z]
        case 3: return [z, Wd - x]
        default: return [x, z]
      }
    }
    const width = q % 2 ? D : Wd
    const depth = q % 2 ? Wd : D
    return {
      q,
      width,
      depth,
      point,
      rect (x, z, w, d) {
        const [ax, az] = point(x, z)
        const [bx, bz] = point(x + w, z + d)
        return { x: Math.min(ax, bx), z: Math.min(az, bz), w: Math.abs(bx - ax), d: Math.abs(bz - az) }
      }
    }
  }
  const options = turns.map(make)
  if (!hubAt) return options[0]
  return options.reduce((best, o) => (o.point(...hubAt)[0] < best.point(...hubAt)[0] ? o : best))
}

/** The hub's centre in the wing's own blocks, if the plan says where the wing lies. */
export function hubLocal (wing) {
  return wing.area ? [-wing.area.x, -wing.area.z] : null
}
