// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The reference pages' widgets: the Hall of Fame browser, the museum, season history and a player's
// profile with their season cards and archived gear as text.
import { get } from './api.mjs'
import { el, head, icon, replace, svg } from './dom.mjs'
import { date, duration, item, statLabel, statValue } from './format.mjs'
import { tipped } from './tooltip.mjs'
import { iconFor } from './items.mjs'
import { card, empty, link } from './live.mjs'
import { hubLocal, turn } from './plan.mjs'

/** The seasons that have a gallery, newest first, or the season now when history is hidden. */
async function gallerySeasons (app) {
  if (app.sees('history')) {
    const r = await get('/api/v1/seasons')
    if (r.status === 200) return r.json.seasons.filter((s) => s.gallery).map((s) => s.season).reverse()
  }
  const s = await get('/api/v1/season')
  return s.status === 200 && s.json.season ? [s.json.season] : []
}

// The Hall of Fame

/**
 * The season a page opens on (1.8.0): the season being played, or in the Intermission the one that
 * just ended, if it is among those offered; else the newest offered that isn't later than it.
 */
export async function currentOf (offered) {
  if (offered.length === 0) return undefined
  const s = await get('/api/v1/season')
  const now = s.status === 200 ? s.json.season : null
  if (now === null || now === undefined) return offered[0]
  if (offered.includes(now)) return now
  return offered.find((n) => n <= now) ?? offered[offered.length - 1]
}

/**
 * A season's gallery: its cells, their owners and awards; with no season, the season being played.
 * Above it, the whole Hall from above (1.8.0).
 */
export function hall (app, { season } = {}) {
  const picker = el('nav', { class: 'picker' })
  const body = el('div', {})
  const overview = el('div', { class: 'hall-map-box' })
  const title = el('h2', {}, app.t('hall.title'))
  const node = el('section', { class: ['widget', 'widget-hall'], data: { widget: 'hall' } }, title, overview, picker, body)

  async function refresh () {
    const seasons = await gallerySeasons(app)
    const shown = season ?? await currentOf(seasons)
    const map = await get('/api/v1/hall/map')
    replace(overview, map.status === 200 ? hallMap(app, map.json, shown) : null)
    replace(picker, seasons.map((n) => el('a', { href: `/hall/${n}`, class: n === shown ? 'on' : null, data: { internal: true } }, app.t('hall.season', { season: n }))))
    replace(title, app.t('hall.title'), shown ? [' · ', app.t('hall.season', { season: shown })] : null)
    if (!shown) {
      replace(body, empty(app.t('hall.none')))
      return
    }
    const r = await get(`/api/v1/hall/${shown}`)
    if (r.status !== 200) {
      replace(body, empty(app.t('hall.none')))
      return
    }
    const plan = await get(`/api/v1/hall/${shown}/plan`)
    // Live cells (M15): what each one's plaque says of its owner, as in the Hall.
    const live = new Map()
    if (plan.status === 200) {
      for (const w of plan.json.wings) {
        for (const c of w.cells) if (c.live) live.set(`${w.gallery}:${c.cell}`, c.live)
      }
    }
    replace(body,
      plan.status === 200 ? plan.json.wings.map((w) => floorPlan(app, w, plan.json.hub)) : null,
      el('ul', { class: 'cells' }, r.json.cells.map((c) => el('li', { class: c.owner ? 'cell' : 'cell vacant' },
        el('span', { class: 'cell-id' }, c.cell),
        c.owner
          ? link(`/player/${c.owner.uuid}`, head(null, c.owner.name), c.owner.name)
          : el('span', { class: 'quiet' }, app.t('hall.empty-cell')),
        c.owner && live.has(`${c.gallery}:${c.cell}`) ? liveStatus(app, live.get(`${c.gallery}:${c.cell}`)) : null,
        c.awards.length ? el('span', { class: 'awards' }, icon('trophy'), awardList(app, c.awards)) : null))))
  }
  return { node, refresh }
}

/** A live cell's owner as its plaque says (M15): online, away, or when they were last seen. */
function liveStatus (app, live) {
  let text
  switch (live.status) {
    case 'online': text = app.t('hall.live-online'); break
    case 'away': text = app.t('hall.live-away'); break
    case 'seen': text = app.t('hall.live-seen', { ago: duration(Math.max(60, Math.round((Date.now() - Date.parse(live.lastSeen)) / 1000))) }); break
    default: return null
  }
  return el('span', { class: ['live-status', `live-${live.status}`] }, text)
}

/**
 * A wing of the Hall from above (M10, R8): its outline, and each cell a tile with its owner's name;
 * the list below links each to their profile. In blocks from the wing's corner, never where in the
 * world it is. Since 1.8.0 it lies flat, its long side left to right, turned (never mirrored) so the
 * end nearest the hub is on the left, with a marker where the hub is.
 */
export function floorPlan (app, wing, hub) {
  const scale = 10
  const t = turn(wing)
  const W = t.width * scale
  const H = t.depth * scale
  const marker = hubMarker(wing, t, hub)
  const pad = marker ? 70 : 0
  // Room for the marker on its side.
  const left = marker?.side === 'left' ? pad : 0
  const top = marker?.side === 'top' ? pad / 2 : 0
  const vw = W + (marker && (marker.side === 'left' || marker.side === 'right') ? pad : 0)
  const vh = H + (marker && (marker.side === 'top' || marker.side === 'bottom') ? pad / 2 : 0)
  const title = app.t('hall.plan', { gallery: wing.gallery })
  return el('figure', { class: 'floor-plan' },
    svg('svg', { class: 'plan', viewBox: `${-left} ${-top} ${vw} ${vh}`, role: 'img', 'aria-label': title, focusable: 'false' },
      svg('rect', { class: 'plan-wing', x: 0, y: 0, width: W, height: H }),
      wing.cells.map((c) => {
        const r = t.rect(c.x, c.z, c.w, c.d)
        return svg('g', {},
          svg('rect', { class: c.owner ? 'plan-cell owned' : 'plan-cell', x: r.x * scale + 1, y: r.z * scale + 1, width: r.w * scale - 2, height: r.d * scale - 2 }),
          svg('text', { class: 'plan-label', x: (r.x + r.w / 2) * scale, y: (r.z + r.d / 2) * scale, 'text-anchor': 'middle', 'dominant-baseline': 'central' }, c.owner ? c.owner.name : c.cell))
      }),
      marker ? drawMarker(app, marker, W, H, pad, scale) : null),
    el('figcaption', { class: 'quiet small' }, title, marker ? [' · ', app.t('hall.plan-hub')] : null))
}

/** Which side of a turned wing the hub is past, and where along it. */
function hubMarker (wing, t, hub) {
  const at = hubLocal(wing)
  if (!at) return null
  const [x, z] = t.point(...at)
  let side
  if (x < 0) side = 'left'
  else if (x > t.width) side = 'right'
  else if (z < 0) side = 'top'
  else if (z > t.depth) side = 'bottom'
  else side = 'left'
  const clamp = (v, max) => Math.max(0, Math.min(max, v))
  return { side, x: clamp(x, t.width), z: clamp(z, t.depth), hub }
}

function drawMarker (app, m, W, H, pad, scale) {
  const label = app.t('hall.hub')
  const bw = pad - 20
  const bh = 26
  let bx, by, ax1, ay1, ax2, ay2
  const mz = m.z * scale
  const mx = m.x * scale
  switch (m.side) {
    case 'right':
      bx = W + 18; by = Math.max(0, Math.min(H - bh, mz - bh / 2)); ax1 = bx - 2; ay1 = by + bh / 2; ax2 = W + 2; ay2 = ay1
      break
    case 'top':
      bx = Math.max(0, Math.min(W - bw, mx - bw / 2)); by = -pad / 2 + 2; ax1 = bx + bw / 2; ay1 = by + bh; ax2 = ax1; ay2 = -2
      break
    case 'bottom':
      bx = Math.max(0, Math.min(W - bw, mx - bw / 2)); by = H + pad / 2 - bh - 2; ax1 = bx + bw / 2; ay1 = by; ax2 = ax1; ay2 = H + 2
      break
    default:
      bx = -pad + 2; by = Math.max(0, Math.min(H - bh, mz - bh / 2)); ax1 = bx + bw; ay1 = by + bh / 2; ax2 = -2; ay2 = ay1
  }
  return svg('g', { class: 'plan-hub' },
    svg('line', { class: 'plan-hub-arrow', x1: ax1, y1: ay1, x2: ax2, y2: ay2 }),
    svg('rect', { class: 'plan-hub-box', x: bx, y: by, width: bw, height: bh }),
    svg('text', { class: 'plan-label', x: bx + bw / 2, y: by + bh / 2, 'text-anchor': 'middle', 'dominant-baseline': 'central' }, label))
}

/**
 * The whole Hall from above (1.8.0): the hub and each gallery where it lies, north up, each season
 * a link to its plan, the one shown picked out; and the same as a list for screen readers.
 */
export function hallMap (app, map, shown) {
  const placed = map.galleries.filter((g) => g.area)
  if (placed.length === 0) return null
  // Display areas and displays (M15), placed as galleries are.
  const areas = (map.displayAreas ?? []).filter((a) => a.area)
  const displays = (map.displays ?? []).filter((d) => d.at)
  const boxes = placed.map((g) => g.area).concat(map.hub ? [map.hub] : [], areas.map((a) => a.area))
  const minX = Math.min(...boxes.map((b) => b.x))
  const minZ = Math.min(...boxes.map((b) => b.z))
  const maxX = Math.max(...boxes.map((b) => b.x + b.w))
  const maxZ = Math.max(...boxes.map((b) => b.z + b.d))
  const margin = Math.max(4, Math.round(Math.max(maxX - minX, maxZ - minZ) * 0.04))
  const size = Math.max(3, Math.round(Math.max(maxX - minX, maxZ - minZ) / 40))
  const name = (g) => g.kind === 'museum'
    ? app.t('hall.map-museum', { gallery: g.gallery })
    : app.t(g.kind === 'legacy' ? 'hall.map-legacy' : 'hall.map-gallery', { season: g.season })
  const label = (text, b) => svg('text', { class: 'map-label', x: b.x + b.w / 2, y: b.z + b.d / 2, 'font-size': size, 'text-anchor': 'middle', 'dominant-baseline': 'central' }, text)
  const shape = (g) => {
    const b = g.area
    const parts = [
      svg('rect', { class: g.season === shown && g.kind !== 'museum' ? 'map-wing on' : 'map-wing', x: b.x, y: b.z, width: b.w, height: b.d }),
      g.cells.map((c) => svg('rect', { class: c.owner ? 'map-cell owned' : 'map-cell', x: b.x + c.x, y: b.z + c.z, width: c.w, height: c.d })),
      label(name(g), b)
    ]
    return g.kind !== 'museum' && g.season
      ? svg('a', { href: `/hall/${g.season}`, 'data-internal': 'true', 'aria-label': app.t('hall.map-open', { season: g.season }) }, parts)
      : svg('g', {}, parts)
  }
  return el('figure', { class: 'hall-map' },
    svg('svg', { class: 'map-svg', viewBox: `${minX - margin} ${minZ - margin} ${maxX - minX + 2 * margin} ${maxZ - minZ + 2 * margin}`, role: 'group', 'aria-label': app.t('hall.map'), focusable: 'false' },
      map.hub ? svg('g', {}, svg('rect', { class: 'map-hub', x: map.hub.x, y: map.hub.z, width: map.hub.w, height: map.hub.d }), label(app.t('hall.hub'), map.hub)) : null,
      placed.map(shape),
      areas.map((a) => svg('g', {}, svg('rect', { class: 'map-area', x: a.area.x, y: a.area.z, width: a.area.w, height: a.area.d }), label(a.id, a.area))),
      displays.map((d) => svg('circle', { class: 'map-display', cx: d.at.x + 0.5, cy: d.at.z + 0.5, r: Math.max(1, size / 2) },
        svg('title', {}, displayName(app, d))))),
    el('figcaption', { class: 'quiet small' }, app.t('hall.map'), displays.length ? [' · ', app.t('hall.map-displays')] : null),
    el('ul', { class: 'sr-only' },
      placed.map((g) => el('li', {}, app.t('hall.map-list', { gallery: name(g), cells: g.cells.length }))),
      displays.map((d) => el('li', {}, displayName(app, d)))))
}

/** A Hall display in words: "Podium: play time (Season 3 gallery)". */
export function displayName (app, d) {
  const kind = app.has(`hall.display-${d.kind}`) ? app.t(`hall.display-${d.kind}`) : d.kind
  return app.t('hall.display', { kind, measure: d.measure ? words(d.measure.replace(/^[a-z_]+:/, '')) : '', box: d.box })
}

/** Awards in words, each with a tip saying how it's won when messages.yml has one. */
function awardList (app, ids) {
  return ids.map((id, i) => [i ? ', ' : null, app.has(`tip.award.${id}`) ? tipped(words(id), app.t(`tip.award.${id}`)) : words(id)])
}

/** How a first is won, by the kind of first its key names. */
function firstTip (app, key) {
  const kind = String(key).startsWith('advancement:') ? 'advancement' : String(key).startsWith('item:') ? 'item' : key
  return app.has(`tip.first.${kind}`) ? app.t(`tip.first.${kind}`) : null
}

/** An award's id in words, such as "furthest-builder" as "Furthest builder". */
function words (id) {
  const t = String(id).replace(/[-_]+/g, ' ').trim()
  return t.charAt(0).toUpperCase() + t.slice(1)
}

// The museum

export function museum (app) {
  const body = el('div', {})
  const node = card('museum', app.t('museum.title'), body)
  async function refresh () {
    const r = await get('/api/v1/museum')
    if (r.status !== 200) return
    const { trophies, eggs } = r.json
    if (trophies.length === 0 && eggs.length === 0) {
      replace(body, empty(app.t('museum.none')))
      return
    }
    replace(body,
      el('ul', { class: 'trophies' }, trophies.map((t) => {
        const text = t.item ? item(t.item) : null
        return el('li', {},
          icon(t.item ? iconFor(t.item.id) : 'trophy'),
          el('div', {},
            el('strong', {}, t.label ?? text?.title ?? t.anchor),
            text ? el('span', { class: 'kind' }, text.kind ?? (t.label ? text.title : null)) : null,
            text && text.details.length ? el('span', { class: 'details' }, text.details.join(', ')) : null,
            el('span', { class: 'quiet' }, app.t('museum.trophy-line', { season: t.season, credit: t.credit })),
            t.story ? el('p', { class: 'story' }, t.story) : null))
      })),
      eggs.length
        ? [el('h3', {}, app.t('museum.eggs')),
            el('ul', { class: 'eggs' }, eggs.map((e) => el('li', {}, icon('egg'),
              el('div', {}, app.t('museum.egg', { season: e.season, name: e.slayer.name }),
                e.story ? el('p', { class: 'story' }, e.story) : null))))]
        : null)
  }
  return { node, refresh }
}

// Season history

export function history (app) {
  const body = el('div', {})
  const node = card('history', app.t('history.title'), body)
  async function refresh () {
    const r = await get('/api/v1/seasons')
    if (r.status !== 200) return
    const seasons = [...r.json.seasons].reverse()
    if (seasons.length === 0) {
      replace(body, empty(app.t('history.none')))
      return
    }
    // The viewer's own recaps (M12): the finished seasons they're in.
    const mine = new Set()
    if (app.viewer().kind === 'player') {
      const f = await get('/api/v1/figures')
      if (f.status === 200) {
        for (const s of f.json.seasons) if (s.players.some((p) => p.player.uuid === app.viewer().uuid)) mine.add(s.season)
      }
    }
    replace(body, el('ol', { class: 'history' }, seasons.map((s) => {
      const name = app.t('hall.season', { season: s.season })
      const span = s.firstSeen
        ? app.t('history.span', { from: date(s.firstSeen), to: s.current ? app.t('history.now') : date(s.lastSeen) })
        : null
      return el('li', { data: { current: s.current ? 'true' : null } },
        el('strong', {}, s.gallery && app.sees('hall') ? link(`/hall/${s.season}`, name) : name),
        s.current ? el('span', { class: 'badge' }, app.t('history.now')) : null,
        el('span', {}, s.players === 1 ? app.t('history.player') : app.t('history.players', { count: s.players })),
        el('span', {}, s.firsts === 1 ? app.t('history.first') : app.t('history.firsts', { count: s.firsts })),
        span ? el('span', { class: 'quiet' }, span) : null,
        mine.has(s.season) ? link(`/recap/${s.season}`, icon('trophy'), app.t('history.recap')) : null)
    })))
  }
  return { node, refresh }
}

// A player's profile

/** Archived gear as text, each item with our icon for its kind. */
export function gearList (items) {
  return el('ul', { class: 'gear', data: { gear: true } }, items.map((g) => {
    const text = item(g)
    return el('li', {},
      icon(iconFor(g.id)),
      el('span', { class: 'title' }, text.title),
      text.kind ? el('span', { class: 'kind' }, `(${text.kind})`) : null,
      text.details.length ? el('span', { class: 'details' }, text.details.join(', ')) : null)
  }))
}

export function profile (app, { uuid }) {
  const body = el('div', {})
  const node = card('profile', app.t('profile.title'), body)

  async function refresh () {
    const r = await get(`/api/v1/players/${uuid}`)
    if (r.status === 401 || r.status === 403) {
      replace(body, empty(app.t('profile.login')))
      return
    }
    if (r.status !== 200) {
      replace(body, empty(app.t('profile.not-found')))
      return
    }
    const p = r.json
    const seasons = [...p.seasons].sort((a, b) => b.season - a.season)
    const full = seasons.some((s) => s.statistics)
    const gear = app.field('hall.gear') && app.sees('hall')
      ? await Promise.all(seasons.map(async (s) => {
        const g = await get(`/api/v1/hall/${s.season}/${uuid}`)
        return g.status === 200 && Array.isArray(g.json.gear) ? g.json.gear : null
      }))
      : seasons.map(() => null)
    replace(body,
      el('div', { class: 'who' }, head(p.skin, p.name), el('strong', { class: 'big' }, p.name),
        el('span', {}, seasons.length === 1 ? app.t('profile.season') : app.t('profile.seasons', { count: seasons.length }))),
      full ? null : el('p', { class: 'note' }, app.t('profile.login')),
      seasons.map((s, i) => seasonCard(app, s, gear[i])))
  }
  return { node, refresh }
}

function seasonCard (app, s, gear) {
  const stats = s.statistics
    ? Object.entries(s.statistics)
      .map(([id, v]) => [statLabel(id), statValue(id, v)])
      .sort((a, b) => a[0].localeCompare(b[0]))
    : []
  const n = s.cell ? s.cell.split('/').pop() : null
  return el('article', { class: 'card', data: { season: s.season } },
    el('h3', {}, app.t('hall.season', { season: s.season })),
    s.cell
      ? el('p', {}, link(`/hall/${s.season}`, icon('trophy'), app.t('profile.cell', { cell: n })))
      : null,
    s.playTime !== undefined
      ? el('dl', { class: 'facts' },
        el('dt', {}, app.t('profile.play-time')), el('dd', {}, duration(s.playTime)),
        el('dt', {}, app.t('profile.first-seen')), el('dd', {}, date(s.firstSeen)),
        el('dt', {}, app.t('profile.last-seen')), el('dd', {}, date(s.lastSeen)))
      : null,
    s.awards.length ? [el('h4', {}, app.t('profile.awards')), el('p', {}, awardList(app, s.awards))] : null,
    s.firsts.length ? [el('h4', {}, app.t('profile.firsts')), el('ul', {}, s.firsts.map((f) => { const tip = firstTip(app, f.key); return el('li', {}, tip ? tipped(f.label, tip) : f.label) }))] : null,
    stats.length
      ? [el('h4', {}, app.t('profile.statistics')),
          el('table', { class: 'stats' }, el('tbody', {}, stats.map(([label, value]) => el('tr', {}, el('th', { scope: 'row' }, label), el('td', {}, value)))))]
      : null,
    gear ? [el('h4', {}, app.t('profile.gear')), gear.length ? gearList(gear) : empty(app.t('profile.no-gear'))] : null)
}
