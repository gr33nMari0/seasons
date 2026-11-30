// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Dashboards laid out on a 12-column grid (M9): where each widget sits and how big it is, kept in
// this browser only. Pure, so Node's test runner checks it: placing, moving, resizing and adding
// widgets without overlaps, share codes, the web.yml screens block, and what storage holds.

export const COLUMNS = 12
export const MAX_ROWS = 60

/**
 * The named sizes the editor offers (M10, L3), in columns and 44-pixel rows: small, medium, large,
 * extra large and tall. A widget offers those of them it can fill.
 */
export const PRESETS = {
  s: { w: 3, h: 3 },
  m: { w: 4, h: 5 },
  l: { w: 8, h: 8 },
  xl: { w: 12, h: 10 },
  tall: { w: 4, h: 10 }
}

/**
 * Each widget's default and smallest size, in columns and 44-pixel rows (rows grow with content),
 * and the named sizes it offers.
 */
export const SIZES = {
  season: { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm', 'l'] },
  online: { w: 4, h: 5, minW: 3, minH: 3, sizes: ['s', 'm', 'tall'] },
  'event-feed': { w: 4, h: 5, minW: 3, minH: 3, sizes: ['m', 'l', 'tall'] },
  map: { w: 8, h: 9, minW: 4, minH: 5, sizes: ['m', 'l', 'xl'] },
  leaderboards: { w: 4, h: 6, minW: 3, minH: 4, sizes: ['m', 'l', 'xl'] },
  hall: { w: 12, h: 4, minW: 6, minH: 3, sizes: ['l', 'xl'] },
  rules: { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm', 'l'] },
  waypoints: { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm', 'tall'] },
  converter: { w: 4, h: 5, minW: 3, minH: 4, sizes: ['m', 'l'] },
  links: { w: 4, h: 4, minW: 3, minH: 2, sizes: ['s', 'm'] },
  help: { w: 4, h: 5, minW: 3, minH: 3, sizes: ['s', 'm', 'tall'] },
  museum: { w: 12, h: 4, minW: 6, minH: 3, sizes: ['l', 'xl'] },
  history: { w: 12, h: 4, minW: 6, minH: 3, sizes: ['l', 'xl'] },
  'server-health': { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm'] },
  'pending-players': { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm', 'tall'] },
  'setup-checklist': { w: 6, h: 5, minW: 4, minH: 3, sizes: ['m', 'l', 'tall'] },
  'audit-log': { w: 8, h: 6, minW: 4, minH: 4, sizes: ['m', 'l', 'xl', 'tall'] },
  biomes: { w: 8, h: 8, minW: 4, minH: 5, sizes: ['m', 'l', 'xl', 'tall'] },
  checklists: { w: 4, h: 8, minW: 3, minH: 4, sizes: ['m', 'l', 'tall'] },
  firsts: { w: 4, h: 8, minW: 3, minH: 4, sizes: ['m', 'l', 'tall'] },
  goals: { w: 4, h: 5, minW: 3, minH: 3, sizes: ['s', 'm', 'tall'] },
  'my-season': { w: 8, h: 5, minW: 4, minH: 4, sizes: ['m', 'l', 'xl'] },
  'server-glance': { w: 4, h: 8, minW: 3, minH: 4, sizes: ['m', 'l', 'tall'] },
  notices: { w: 4, h: 3, minW: 3, minH: 2, sizes: ['s', 'm'] }
}

const DEFAULT_SIZE = { w: 4, h: 4, minW: 3, minH: 3, sizes: ['s', 'm'] }
export const sizeOf = (id) => SIZES[id] ?? DEFAULT_SIZE

const overlaps = (a, b) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h
const clamp = (n, lo, hi) => Math.max(lo, Math.min(hi, n))

/** One item made whole: whole numbers, within the grid, no smaller than its widget allows. */
export function normalise (item) {
  const s = sizeOf(item.id)
  const w = clamp(Math.round(Number(item.w) || s.w), s.minW, COLUMNS)
  const h = clamp(Math.round(Number(item.h) || s.h), s.minH, 20)
  const x = clamp(Math.round(Number(item.x) || 0), 0, COLUMNS - w)
  const y = clamp(Math.round(Number(item.y) || 0), 0, MAX_ROWS)
  return { id: String(item.id), x, y, w, h }
}

/** The first free spot for an item of a size, scanning rows from the top. */
function firstFit (placed, w, h) {
  for (let y = 0; y <= MAX_ROWS; y++) {
    for (let x = 0; x + w <= COLUMNS; x++) {
      const probe = { x, y, w, h }
      if (!placed.some((p) => overlaps(p, probe))) return { x, y }
    }
  }
  return { x: 0, y: MAX_ROWS }
}

/** Widgets in their default sizes, packed into the first free spots in order. */
export function place (ids) {
  const placed = []
  for (const id of ids) {
    const s = sizeOf(id)
    const at = firstFit(placed, s.w, s.h)
    placed.push({ id, ...at, w: s.w, h: s.h })
  }
  return placed
}

/**
 * Items without overlaps: the item that moved (if any) keeps its place, each other item keeps its
 * place if free or goes down until it is, then everything rises as far as it can, so no gaps open.
 */
export function resolve (items, moved = null) {
  const list = items.map(normalise)
  const first = list.filter((i) => i.id === moved)
  const rest = list.filter((i) => i.id !== moved).sort((a, b) => a.y - b.y || a.x - b.x)
  const placed = []
  for (const item of [...first, ...rest]) {
    const next = { ...item }
    while (placed.some((p) => overlaps(p, next)) && next.y < MAX_ROWS) next.y++
    placed.push(next)
  }
  // Gravity: each item rises while nothing is in its way.
  placed.sort((a, b) => a.y - b.y || a.x - b.x)
  for (const item of placed) {
    while (item.y > 0) {
      const up = { ...item, y: item.y - 1 }
      if (placed.some((p) => p !== item && overlaps(p, up))) break
      item.y--
    }
  }
  return order(placed)
}

/** Items in reading order: by row, then column. */
export const order = (items) => [...items].sort((a, b) => a.y - b.y || a.x - b.x)

export function move (items, id, x, y) {
  return resolve(items.map((i) => (i.id === id ? { ...i, x, y } : i)), id)
}

export function resize (items, id, w, h) {
  return resolve(items.map((i) => (i.id === id ? { ...i, w, h } : i)), id)
}

/** The named sizes a widget offers, each no smaller than it may be. */
export function sizesFor (id) {
  const s = sizeOf(id)
  return s.sizes.filter((name) => PRESETS[name] && PRESETS[name].w >= s.minW && PRESETS[name].h >= s.minH)
}

/** The name of an item's size, or null for a size dragged by hand. */
export function sizeName (item) {
  return Object.keys(PRESETS).find((name) => PRESETS[name].w === item.w && PRESETS[name].h === item.h) ?? null
}

/** Gives a widget one of its named sizes; a size it doesn't offer changes nothing. */
export function setSize (items, id, name) {
  if (!sizesFor(id).includes(name)) return items
  return resize(items, id, PRESETS[name].w, PRESETS[name].h)
}

/**
 * The server's default layouts (M10, L3), as widgets and sizes in reading order: the season clock
 * and a large map first for everyone, then who's online, the lists, the Hall and the tools. Admins
 * get their own widgets above it all. Packed in order, so a widget the viewer may not see leaves
 * no hole: the next one takes its place.
 */
export const DEFAULTS = {
  player: [
    ['season', 4, 4], ['map', 8, 8], ['notices', 4, 3], ['online', 4, 4], ['my-season', 8, 5], ['goals', 4, 5],
    ['biomes', 8, 8], ['firsts', 4, 8], ['leaderboards', 4, 6], ['checklists', 4, 6], ['event-feed', 4, 6],
    ['server-glance', 4, 8], ['rules', 4, 6], ['hall', 12, 4], ['waypoints', 4, 4], ['converter', 4, 5],
    ['links', 4, 4], ['help', 4, 5]
  ],
  admin: [['audit-log', 8, 6], ['server-health', 4, 3], ['pending-players', 4, 3], ['setup-checklist', 6, 5]]
}

/** A default layout for a kind of viewer ('player' or 'admin'), with only the widgets `can` allows. */
export function defaultLayout (audience, can) {
  const list = [...(audience === 'admin' ? DEFAULTS.admin : []), ...DEFAULTS.player].filter(([id]) => can(id))
  const placed = []
  for (const [id, w, h] of list) {
    const at = firstFit(placed, w, h)
    placed.push({ id, ...at, w, h })
  }
  return order(placed)
}

/** Lays `ids` side by side in a region `width` columns wide from column `x`, `perRow` to a row, the last row stretched to fill. */
function rows (ids, x, y, width, perRow, h) {
  const out = []
  for (let i = 0; i < ids.length; i += perRow) {
    const row = ids.slice(i, i + perRow)
    const w = Math.floor(width / row.length)
    row.forEach((id, n) => out.push({ id, x: x + n * w, y, w: n === row.length - 1 ? width - n * w : w, h }))
    y += h
  }
  return out
}

/**
 * The second screen's layout for the widgets web.yml names, in its 12-column grid of equal rows:
 * the map large on the left, two rows tall, with up to four widgets beside it; then the rest three
 * to a row. Every row is filled edge to edge.
 */
export function screenLayout (ids) {
  const rest = ids.filter((id) => id !== 'map')
  if (!ids.includes('map')) return rows(rest, 0, 0, COLUMNS, 3, 1)
  const beside = rest.slice(0, 4)
  const out = [{ id: 'map', x: 0, y: 0, w: 6, h: 2 }]
  if (beside.length === 1) out.push({ id: beside[0], x: 6, y: 0, w: 6, h: 2 })
  else if (beside.length > 1) out.push(...rows(beside, 6, 0, 6, 2, 1))
  return order([...out, ...rows(rest.slice(4), 0, 2, COLUMNS, 3, 1)])
}

/** Adds a widget at the first free spot, in its default size; a widget already there stays. */
export function add (items, id) {
  if (items.some((i) => i.id === id)) return items
  const s = sizeOf(id)
  return resolve([...items, { id, ...firstFit(items.map(normalise), s.w, s.h), w: s.w, h: s.h }])
}

export function remove (items, id) {
  return resolve(items.filter((i) => i.id !== id))
}

/** "Season clock: column 3, row 2, 4 wide, 3 high", for the screen reader after a move. */
export function describe (item, title) {
  return { title, column: item.x + 1, row: item.y + 1, wide: item.w, high: item.h }
}

// Share codes: "S1." and the layout as base64url JSON, so a layout can be pasted on another device.

const CODE = 'S1.'

function b64url (text) {
  const bytes = new TextEncoder().encode(text)
  let bin = ''
  for (const b of bytes) bin += String.fromCharCode(b)
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function unb64url (code) {
  const bin = atob(code.replace(/-/g, '+').replace(/_/g, '/'))
  return new TextDecoder().decode(Uint8Array.from(bin, (c) => c.charCodeAt(0)))
}

/** A dashboard as a share code. */
export function encode (dashboard) {
  return CODE + b64url(JSON.stringify({ n: String(dashboard.name).slice(0, 40), i: dashboard.items.map((i) => [i.id, i.x, i.y, i.w, i.h]) }))
}

/** A share code as a dashboard { name, items }, or null if it isn't one. Unknown widgets are kept: the page says they aren't available. */
export function decode (code) {
  const text = String(code ?? '').trim()
  if (!text.startsWith(CODE) || text.length > 4000) return null
  try {
    const data = JSON.parse(unb64url(text.slice(CODE.length)))
    if (!data || !Array.isArray(data.i) || data.i.length > 40) return null
    const items = []
    for (const entry of data.i) {
      if (!Array.isArray(entry) || typeof entry[0] !== 'string' || !/^[a-z0-9-]{1,32}$/.test(entry[0])) return null
      if (entry.slice(1).some((n) => !Number.isFinite(n))) return null
      items.push({ id: entry[0], x: entry[1], y: entry[2], w: entry[3], h: entry[4] })
    }
    const name = typeof data.n === 'string' && data.n.trim() ? data.n.trim().slice(0, 40) : null
    return { name, items: resolve(items) }
  } catch {
    return null
  }
}

/** The screens: block of web.yml for a dashboard, its widgets in reading order. */
export function toWebYml (dashboard) {
  const slug = String(dashboard.name).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 32) || 'my-screen'
  const widgets = order(dashboard.items).map((i) => (i.id === 'season' ? 'season-clock' : i.id === 'leaderboards' ? 'leaderboard' : i.id))
  return `screens:\n  ${slug}:\n    layout: landscape\n    widgets: [${widgets.join(', ')}]\n`
}

// Storage: this browser only, per dashboard address (each server is its own origin).

export const STORAGE_KEY = 'seasons-dashboards'

/** The version of what storage holds. 1.4 saved none; its layouts are read as they are. */
export const STORE_VERSION = 2

/** What goes into storage, with its version. */
export function serialise (store) {
  return JSON.stringify({ v: STORE_VERSION, dashboards: store.dashboards, active: store.active, screen: store.screen })
}

/** What storage holds, made safe: { dashboards: [{ id, name, items }], active, screen }. */
export function parseStore (text) {
  let data
  try { data = JSON.parse(text ?? 'null') } catch { data = null }
  const dashboards = Array.isArray(data?.dashboards)
    ? data.dashboards
      .filter((d) => d && typeof d.id === 'string' && Array.isArray(d.items))
      .slice(0, 12)
      .map((d) => ({ id: d.id, name: typeof d.name === 'string' && d.name.trim() ? d.name.slice(0, 40) : 'Dashboard', items: resolve(d.items.filter((i) => i && typeof i.id === 'string')) }))
    : []
  const ids = new Set(dashboards.map((d) => d.id))
  return {
    dashboards,
    active: ids.has(data?.active) ? data.active : null,
    screen: ids.has(data?.screen) ? data.screen : null
  }
}

export function newId (store) {
  let n = store.dashboards.length + 1
  while (store.dashboards.some((d) => d.id === `d${n}`)) n++
  return `d${n}`
}
