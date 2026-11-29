// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's charts (M10, L5), drawn as SVG with no library: a sparkline, bars, stacked bars,
// an area over time, a progress ring and a grid of tiles. Each says what it shows in a <title> and
// lists its numbers in a table only screen readers see. Colours come from the design's chart tokens
// through classes (series-1 to series-8, step-1 to step-5, biome-<group>), never inline styles.
// The geometry is pure, so Node's test runner checks it; the drawing is checked in a browser.
import { el, svg } from './dom.mjs'

const round = (n) => Math.round(n * 100) / 100
const clamp01 = (n) => Math.max(0, Math.min(1, n))

/** The top of a scale: the smallest of 1, 2, 2.5 and 5 times a power of ten at or above `max`. */
export function scaleMax (max) {
  if (!(max > 0)) return 1
  const power = 10 ** Math.floor(Math.log10(max))
  for (const step of [1, 2, 2.5, 5, 10]) {
    if (step * power >= max - 1e-9) return round(step * power)
  }
  return 10 * power
}

/** A sparkline's points in a width × height box, highest at the top, with a little room above and below. */
export function sparkline (values, width, height, pad = 2) {
  const list = values.filter((v) => Number.isFinite(v))
  if (list.length === 0) return { points: [], path: '', min: 0, max: 0, last: null }
  const min = Math.min(...list)
  const max = Math.max(...list)
  const y = (v) => (max === min ? height / 2 : round(pad + (1 - (v - min) / (max - min)) * (height - 2 * pad)))
  const points = list.length === 1
    ? [[width / 2, y(list[0])]]
    : list.map((v, i) => [round((i / (list.length - 1)) * width), y(v)])
  return { points, path: pathOf(points), min, max, last: list[list.length - 1] }
}

const pathOf = (points) => points.map(([x, y], i) => `${i ? 'L' : 'M'}${x} ${y}`).join('')

/** Bars as fractions of the largest value; nothing below zero. */
export function bars (rows) {
  const max = Math.max(0, ...rows.map((r) => r.value))
  return rows.map((r) => ({ ...r, fraction: max > 0 ? clamp01(r.value / max) : 0 }))
}

/** Stacked bars: each part's start and share, against the largest row's total. */
export function stack (rows) {
  const totals = rows.map((r) => r.parts.reduce((sum, p) => sum + Math.max(0, p.value), 0))
  const max = Math.max(0, ...totals)
  return rows.map((r, i) => {
    let start = 0
    const parts = r.parts.map((p) => {
      const fraction = max > 0 ? Math.max(0, p.value) / max : 0
      const part = { ...p, start: round(start), fraction: round(fraction) }
      start += fraction
      return part
    })
    return { ...r, total: totals[i], parts }
  })
}

/** An area over time: points placed by time across the width, value up the height from zero. */
export function area (points, width, height) {
  if (points.length === 0) return { line: '', fill: '' }
  const t0 = Math.min(...points.map((p) => p.t))
  const t1 = Math.max(...points.map((p) => p.t))
  const top = scaleMax(Math.max(...points.map((p) => p.v)))
  const xy = [...points].sort((a, b) => a.t - b.t).map((p) => [
    round(t1 === t0 ? width / 2 : ((p.t - t0) / (t1 - t0)) * width),
    round(height - clamp01(p.v / top) * height)
  ])
  const line = pathOf(xy)
  return { line, fill: `${line}L${xy[xy.length - 1][0]} ${height}L${xy[0][0]} ${height}Z` }
}

/** A ring of radius 16 (in a 36-unit box) filled to `value` of `max`. */
export function ring (value, max) {
  const fraction = max > 0 ? clamp01(value / max) : 0
  const circumference = 2 * Math.PI * 16
  return { r: 16, fraction, circumference, filled: fraction * circumference }
}

/** Tiles grouped in `order`, with groups it doesn't name after them, each with how many are done. */
export function tileGroups (items, order = []) {
  const groups = new Map(order.map((g) => [g, []]))
  for (const item of items) {
    if (!groups.has(item.group)) groups.set(item.group, [])
    groups.get(item.group).push(item)
  }
  return [...groups].filter(([, list]) => list.length > 0)
    .map(([group, list]) => ({ group, items: list, done: list.filter((i) => i.done).length, total: list.length }))
}

/** The groups biomes are coloured by. */
/**
 * Columns side by side, such as players online by hour of the day: each { x, y, w, h } in a
 * `width` by `height` box, tallest at full height, with a gap between.
 */
export function columns (values, width, height, gap = 1) {
  const top = scaleMax(Math.max(0, ...values))
  const w = values.length ? width / values.length : 0
  return values.map((v, i) => {
    const h = round((Math.max(0, v) / top) * height)
    return { x: round(i * w + gap / 2), y: round(height - h), w: round(Math.max(0, w - gap)), h }
  })
}

export const BIOME_GROUPS = ['snowy', 'cold', 'temperate', 'warm', 'ocean', 'cave', 'nether', 'end']

export const seriesClass = (i) => `series-${(i % 8) + 1}`
export const stepClass = (value, max) => `step-${Math.min(5, Math.floor(clamp01(max > 0 ? value / max : 0) * 5) + 1)}`
export const biomeClass = (group) => `biome-${BIOME_GROUPS.includes(group) ? group : 'other'}`

// Drawing

let ids = 0
const nextId = (what) => `chart-${what}-${++ids}`

/** The numbers behind a chart, as a table only screen readers see. */
export function chartTable (caption, headers, rows) {
  return el('table', { class: ['chart-table', 'sr-only'] },
    el('caption', {}, caption),
    el('thead', {}, el('tr', {}, headers.map((h) => el('th', { scope: 'col' }, h)))),
    el('tbody', {}, rows.map((cells) => el('tr', {}, cells.map((c, i) => (i === 0 ? el('th', { scope: 'row' }, c) : el('td', {}, c)))))))
}

/** An <svg> that's one picture to a screen reader, named by its <title>. */
function picture (cls, viewBox, title, ...children) {
  const id = nextId('title')
  return svg('svg', { class: cls, viewBox, role: 'img', 'aria-labelledby': id, preserveAspectRatio: 'none', focusable: 'false' },
    svg('title', { id }, title), ...children)
}

/**
 * A sparkline: values over time as a line, with the latest value beside it.
 *
 * @param label what the line is, such as "Play time, last 7 days"
 * @param show turns a value into text
 */
export function sparklineChart ({ values, label, show = String, series = 0 }) {
  const s = sparkline(values, 120, 32)
  const last = s.last === null ? '' : show(s.last)
  return el('figure', { class: ['chart', 'chart-sparkline'] },
    picture('chart-svg', '0 0 120 32', `${label}: ${last}`, svg('path', { class: ['chart-line', seriesClass(series)].join(' '), d: s.path })),
    el('figcaption', { class: 'chart-last' }, last),
    chartTable(label, ['#', label], values.map((v, i) => [String(i + 1), show(v)])))
}

/**
 * Horizontal bars, one a row: its label (text or nodes, such as a rank and a link), the bar, and the
 * value. The rows are a list a screen reader reads as label and value, so it needs no table; the
 * bars themselves are hidden from it.
 *
 * @param rows [{ label, value, text?, you? }], text being the value as shown
 */
export function barChart ({ rows, label, show = String, series = 0 }) {
  return el('div', { class: ['chart', 'chart-bars'] },
    el('ol', { class: 'bars', 'aria-label': label }, bars(rows).map((r) => el('li', { class: 'bar', data: { you: r.you ? 'true' : null } },
      el('span', { class: 'bar-label' }, r.label),
      svg('svg', { class: 'bar-track', viewBox: '0 0 100 8', preserveAspectRatio: 'none', focusable: 'false', 'aria-hidden': 'true' },
        svg('rect', { class: 'bar-bg', x: 0, y: 0, width: 100, height: 8 }),
        svg('rect', { class: ['bar-fill', seriesClass(series)].join(' '), x: 0, y: 0, width: round(r.fraction * 100), height: 8 })),
      el('span', { class: 'bar-value' }, r.text ?? show(r.value))))))
}

/**
 * Stacked bars: each row split into its parts, with a key.
 *
 * @param keys [{ key, label }] in the order parts stack
 */
export function stackedChart ({ rows, keys, label, show = String }) {
  const drawn = stack(rows)
  const index = new Map(keys.map((k, i) => [k.key, i]))
  return el('div', { class: ['chart', 'chart-stacked'] },
    el('ul', { class: 'chart-key', 'aria-hidden': 'true' }, keys.map((k, i) => el('li', {},
      svg('svg', { class: 'key-swatch', viewBox: '0 0 8 8', focusable: 'false' }, svg('rect', { class: ['key-fill', seriesClass(i)].join(' '), width: 8, height: 8 })),
      k.label))),
    el('ol', { class: 'bars', 'aria-hidden': 'true' }, drawn.map((r) => el('li', { class: 'bar' },
      el('span', { class: 'bar-label' }, r.label),
      svg('svg', { class: 'bar-track', viewBox: '0 0 100 8', preserveAspectRatio: 'none', focusable: 'false' },
        svg('rect', { class: 'bar-bg', x: 0, y: 0, width: 100, height: 8 }),
        r.parts.map((p) => svg('rect', { class: ['bar-fill', seriesClass(index.get(p.key) ?? 0)].join(' '), x: round(p.start * 100), y: 0, width: round(p.fraction * 100), height: 8 }))),
      el('span', { class: 'bar-value' }, show(r.total))))),
    chartTable(label, [label, ...keys.map((k) => k.label)], drawn.map((r) => [String(r.label), ...keys.map((k) => show(r.parts.find((p) => p.key === k.key)?.value ?? 0))])))
}

/**
 * An area over time.
 *
 * @param points [{ t, v }], t a time in milliseconds
 * @param when turns a time into text for the table
 */
export function areaChart ({ points, label, show = String, when = (t) => new Date(t).toISOString(), series = 0 }) {
  const a = area(points, 300, 80)
  const top = Math.max(0, ...points.map((p) => p.v))
  return el('figure', { class: ['chart', 'chart-area'] },
    picture('chart-svg', '0 0 300 80', `${label}: up to ${show(top)}`,
      svg('path', { class: ['chart-fill', seriesClass(series)].join(' '), d: a.fill }),
      svg('path', { class: ['chart-line', seriesClass(series)].join(' '), d: a.line })),
    chartTable(label, ['', label], [...points].sort((x, y) => x.t - y.t).map((p) => [when(p.t), show(p.v)])))
}

/**
 * Columns, one a value, such as players online in each hour of the day, with the labels under
 * every few and the numbers in a table for screen readers.
 *
 * @param labels one for each value, such as "19:00"
 */
export function columnChart ({ values, labels, label, show = String, series = 0, every = 6 }) {
  const cols = columns(values, 240, 60)
  return el('figure', { class: ['chart', 'chart-columns'] },
    picture('chart-svg', '0 0 240 60', label,
      cols.map((c) => svg('rect', { class: ['col-fill', seriesClass(series)].join(' '), x: c.x, y: c.y, width: c.w, height: c.h }))),
    el('div', { class: 'chart-axis', 'aria-hidden': 'true' }, labels.filter((_, i) => i % every === 0).map((l) => el('span', {}, l))),
    chartTable(label, ['', label], values.map((v, i) => [labels[i], show(v)])))
}

/**
 * A progress ring with its share in the middle.
 *
 * @param text what the value is, as shown under the ring, such as "1.2 GB of 4 GB"
 */
export function ringChart ({ value, max, label, text = '', series = 0 }) {
  const g = ring(value, max)
  const pct = `${Math.round(g.fraction * 100)}%`
  return el('figure', { class: ['chart', 'chart-ring-figure'] },
    picture('chart-ring', '0 0 36 36', `${label}: ${pct}${text ? ` (${text})` : ''}`,
      svg('circle', { class: 'ring-bg', cx: 18, cy: 18, r: g.r }),
      svg('circle', { class: ['ring-fill', seriesClass(series)].join(' '), cx: 18, cy: 18, r: g.r, 'stroke-dasharray': `${round(g.filled)} ${round(g.circumference)}`, transform: 'rotate(-90 18 18)' }),
      svg('text', { class: 'ring-text', x: 18, y: 18, 'text-anchor': 'middle', 'dominant-baseline': 'central', 'aria-hidden': 'true' }, pct)),
    text ? el('figcaption', { class: 'quiet small' }, text) : null)
}

/**
 * Tiles in groups, each ticked when done, such as biomes visited.
 *
 * @param items [{ id, label, group, done, hint? }]
 * @param tip draws a label with its hint as a tip, (label, hint, cls) => node, such as tooltip.mjs's
 *   tipped; without it a hint is left out
 * @param groupLabel names a group; colour comes from biomeClass(group)
 * @param doneText and todoText say a tile's state, for screen readers
 * @param extra more for a tile, such as a pin button: (item) => nodes
 */
export function tileGrid ({ items, order = BIOME_GROUPS, groupLabel = String, doneText = 'done', todoText = 'to do', extra = null, tip = null }) {
  return el('div', { class: ['chart', 'chart-tiles'] }, tileGroups(items, order).map((g) => el('section', { class: 'tile-group', data: { group: g.group } },
    el('h3', {}, groupLabel(g.group), ' ', el('span', { class: 'quiet' }, `${g.done}/${g.total}`)),
    el('ul', { class: 'tiles' }, g.items.map((t) => el('li', { class: ['tile', biomeClass(g.group), t.done ? 'done' : null], data: { done: t.done ? 'true' : 'false', id: t.id } },
      el('span', { class: 'tile-mark', 'aria-hidden': 'true' }),
      t.hint && tip ? tip(t.label, t.hint, 'tile-label') : el('span', { class: 'tile-label' }, t.label),
      el('span', { class: 'sr-only' }, ` (${t.done ? doneText : todoText})`),
      extra ? extra(t) : null))))))
}
