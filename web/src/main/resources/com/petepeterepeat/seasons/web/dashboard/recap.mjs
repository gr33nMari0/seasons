// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Season recaps and history across seasons (M12): a player's recap as a deck of cards, where they
// sit among the season's players, every figure with its rank; all-time records; the finished
// seasons side by side; and a player's career on their profile. Everything comes from the season
// summaries Seasons writes when a season's awards are worked out. The sums are pure functions, so
// Node's test runner checks them; the drawing is checked in a browser. Numbers count up as a card
// comes into view, unless the device asks for less motion.
import { get } from './api.mjs'
import { el, head, icon, px, replace, svg } from './dom.mjs'
import { date, duration, group } from './format.mjs'
import { barChart, chartTable, sparklineChart } from './charts.mjs'

// The page's own small pieces, as live.mjs has them; not imported from it, so Node can load this.
const card = (name, title, ...body) => el('section', { class: ['widget', `widget-${name}`], data: { widget: name } }, el('h2', {}, title), ...body)
const empty = (text) => el('p', { class: 'empty' }, text)
const link = (href, ...children) => el('a', { href, data: { internal: true } }, ...children)

/** The figures a summary has, in the order they're shown. */
export const FIGURES = [
  'play-time', 'deaths', 'mob-kills', 'player-kills', 'travelled', 'diamonds', 'debris', 'placed',
  'mined', 'advancements', 'furthest', 'jumps', 'fish', 'trades', 'bred', 'damage-dealt'
]

/** Figures where fewer is better, which records and careers don't call a best. */
export const FEWER = new Set(['deaths'])

/** Figures added up over seasons; the rest are a best. */
const ADDED = new Set(FIGURES.filter((f) => f !== 'furthest' && f !== 'advancements'))

/** Each card kind's pixel icon. */
const KIND_ICON = {
  season: 'clock',
  placing: 'star',
  first: 'trophy',
  award: 'trophy',
  change: 'arrow',
  best: 'star',
  record: 'trophy',
  cell: 'home',
  server: 'users'
}

// Words and numbers

/** A figure's value with its unit. */
export function figureText (app, key, value) {
  const v = Number(value) || 0
  if (key === 'play-time') return duration(v)
  if (key === 'travelled' || key === 'furthest') return app.t('unit.blocks', { n: group(v) })
  if (key === 'damage-dealt') return app.t('unit.hearts', { n: group(v) })
  return group(v)
}

/** 1st, 2nd, 3rd, 11th. */
export function ordinal (n) {
  const tens = n % 100
  if (tens >= 11 && tens <= 13) return `${n}th`
  return `${n}${({ 1: 'st', 2: 'nd', 3: 'rd' })[n % 10] ?? 'th'}`
}

/**
 * Where each value sits along a line from the least to the most, as a share from 0 to 1, with the
 * player's own marked. Equal values share a place.
 */
export function spread (values, mine) {
  const list = values.map(Number).filter(Number.isFinite)
  const min = Math.min(...list, mine)
  const max = Math.max(...list, mine)
  const at = (v) => (max === min ? 0.5 : (v - min) / (max - min))
  return { dots: list.map((v) => ({ v, x: Math.round(at(v) * 1000) / 1000 })), you: Math.round(at(mine) * 1000) / 1000, min, max }
}

/**
 * The most anyone has done in one season, for each figure, with the runners-up. Players hidden from
 * others are already left out by the API; imported cells have no figures.
 */
export function records (seasons, keep = 3) {
  const out = []
  for (const key of FIGURES) {
    if (FEWER.has(key)) continue
    const rows = []
    for (const s of seasons) {
      for (const p of s.players) {
        if (p.imported) continue
        const v = p.figures?.[key] ?? 0
        if (v > 0) rows.push({ player: p.player, season: s.season, value: v })
      }
    }
    rows.sort((a, b) => b.value - a.value || a.season - b.season)
    if (rows.length) out.push({ key, best: rows[0], runners: rows.slice(1, keep) })
  }
  return out
}

/** A player's career: their seasons, totals and bests by figure, and each figure by season. */
export function career (seasons, uuid) {
  const played = []
  for (const s of seasons) {
    const me = s.players.find((p) => p.player.uuid === uuid)
    if (me) played.push({ season: s.season, me, ranked: s.ranked })
  }
  const totals = {}
  const bests = {}
  const series = {}
  for (const key of FIGURES) {
    const known = played.filter((p) => !p.me.imported)
    series[key] = known.map((p) => ({ season: p.season, value: p.me.figures?.[key] ?? 0 }))
    totals[key] = ADDED.has(key)
      ? known.reduce((sum, p) => sum + (p.me.figures?.[key] ?? 0), 0)
      : Math.max(0, ...known.map((p) => p.me.figures?.[key] ?? 0))
    const best = [...known].sort((a, b) => (b.me.figures?.[key] ?? 0) - (a.me.figures?.[key] ?? 0))[0]
    if (best && (best.me.figures?.[key] ?? 0) > 0) bests[key] = { season: best.season, value: best.me.figures[key] }
  }
  return {
    seasons: played.map((p) => p.season),
    awards: played.reduce((n, p) => n + p.me.awards.length, 0),
    firsts: played.reduce((n, p) => n + p.me.firsts.length, 0),
    totals,
    bests,
    series
  }
}

/** Two seasons figure by figure: each total, and the change from the first to the second. */
export function compare (a, b) {
  return FIGURES.map((key) => {
    const x = a.totals?.[key] ?? 0
    const y = b.totals?.[key] ?? 0
    return { key, a: x, b: y, change: x > 0 ? Math.round(((y - x) / x) * 100) : null }
  })
}

/** Days from one time to another, counting the first: the same day is day 1. */
export function dayOf (from, at) {
  return Math.max(1, Math.floor((new Date(at) - new Date(from)) / 86_400_000) + 1)
}

// Counting up, as a card comes into view

const reduced = () => typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches

/** A number that counts up from 0 when first seen; the final text is set at once for screen readers. */
function countUp (final, value, show) {
  // The final text from the start, so a number never seen still reads right; counted up once seen.
  const node = el('span', { class: 'count-up' }, final)
  node.dataset.value = String(value)
  if (reduced() || typeof IntersectionObserver !== 'function' || !(value > 0)) return node
  const seen = new IntersectionObserver((entries) => {
    if (!entries.some((e) => e.isIntersecting)) return
    seen.disconnect()
    node.textContent = show(0)
    const start = performance.now()
    const step = (now) => {
      const t = Math.min(1, (now - start) / 900)
      const eased = 1 - (1 - t) ** 3
      node.textContent = t >= 1 ? final : show(value * eased)
      if (t < 1) requestAnimationFrame(step)
    }
    requestAnimationFrame(step)
  }, { threshold: 0.4 })
  seen.observe(node)
  return node
}

/** Cards fade up as they come into view, unless the device asks for less motion. */
function reveal (nodes) {
  if (reduced() || typeof IntersectionObserver !== 'function') return
  const seen = new IntersectionObserver((entries) => {
    for (const e of entries) {
      if (e.isIntersecting) {
        e.target.classList.add('seen')
        seen.unobserve(e.target)
      }
    }
  }, { threshold: 0.2 })
  for (const n of nodes) {
    n.classList.add('will-reveal')
    seen.observe(n)
  }
}

// Pieces

/** A strip of dots, one a player, with the player's own larger: where they sit. */
function strip (app, key, values, mine, label) {
  const s = spread(values, mine)
  // Ticks, not dots, so the strip can stretch to any width and stay crisp.
  const x = (share) => Math.round(share * 960) / 10 + 2
  return el('figure', { class: 'strip' },
    svg('svg', { class: 'strip-svg', viewBox: '0 0 100 16', preserveAspectRatio: 'none', role: 'img', 'aria-label': label, focusable: 'false' },
      svg('line', { class: 'strip-line', x1: 0, y1: 8, x2: 100, y2: 8 }),
      s.dots.map((d) => svg('line', { class: 'strip-dot', x1: x(d.x), y1: 3, x2: x(d.x), y2: 13 })),
      svg('line', { class: 'strip-you', x1: x(s.you), y1: 0, x2: x(s.you), y2: 16 })),
    el('figcaption', { class: 'strip-ends', 'aria-hidden': 'true' },
      el('span', {}, figureText(app, key, s.min)), el('span', {}, figureText(app, key, s.max))))
}

/** Before and now as two bars. */
function change (app, c) {
  return barChart({
    rows: [
      { label: app.t('hall.season', { season: c.beforeSeason }), value: c.before, text: figureText(app, c.figure, c.before) },
      { label: app.t('hall.season', { season: c.season }), value: c.value, text: figureText(app, c.figure, c.value), you: true }
    ],
    label: app.t(`figure.${c.figure}`),
    series: 1
  })
}

/** A placing's ring: the share of players they placed above. */
function placingRing (c) {
  const filled = c.of > 1 ? (c.of - c.rank + 1) / c.of : 1
  const r = 16
  const circumference = 2 * Math.PI * r
  return svg('svg', { class: 'recap-ring', viewBox: '0 0 36 36', 'aria-hidden': 'true', focusable: 'false' },
    svg('circle', { class: 'ring-bg', cx: 18, cy: 18, r }),
    svg('circle', { class: 'ring-fill series-1', cx: 18, cy: 18, r, 'stroke-dasharray': `${Math.round(filled * circumference * 100) / 100} ${Math.round(circumference * 100) / 100}`, transform: 'rotate(-90 18 18)' }),
    svg('text', { class: 'ring-text', x: 18, y: 18, 'text-anchor': 'middle', 'dominant-baseline': 'central' }, ordinal(c.rank)))
}

/** Each card kind's picture from the shared art, where it has one. */
const KIND_ART = { first: 'firework', award: 'trophy', record: 'trophy', best: 'chestplate', cell: 'house', server: 'tree' }

/** Three figures side by side, big. */
function stats (rows) {
  return el('dl', { class: 'recap-stats' }, rows.map(([label, value]) => el('div', {}, el('dt', {}, label), el('dd', {}, value))))
}

/** One card of the deck. */
function recapCard (app, c, i, count, v) {
  const season = v.season
  const visual = []
  if (c.kind === 'season' && v.me && !v.me.imported) {
    visual.push(stats([
      [app.t('figure.play-time'), figureText(app, 'play-time', v.me.playTime ?? 0)],
      [app.t('recap.days'), group(dayOf(v.me.firstSeen, v.me.lastSeen))],
      [app.t('figure.deaths'), group(v.me.figures?.deaths ?? 0)]
    ]))
  } else if (c.kind === 'server' && v.totals) {
    visual.push(stats([
      [app.t('compare.players'), group(v.playerCount ?? 0)],
      [app.t('figure.travelled'), figureText(app, 'travelled', v.totals.travelled ?? 0)],
      [app.t('figure.diamonds'), group(v.totals.diamonds ?? 0)]
    ]))
  } else if (KIND_ART[c.kind] && c.kind !== 'record' && c.kind !== 'best') {
    visual.push(el('img', { class: 'recap-card-art', src: `/app/design/art/${KIND_ART[c.kind]}.svg`, alt: '', width: 56, height: 56 }))
  }
  if (c.kind === 'cell') {
    visual.push(el('p', {}, link(`/hall/${season}`, icon('trophy'), app.t('nav.hall'))))
  }
  if (c.kind === 'placing' && c.rank) {
    visual.push(el('div', { class: 'recap-visual' }, placingRing(c),
      el('div', {}, el('p', { class: 'recap-number' }, countUp(figureText(app, c.figure, c.value), c.value, (v) => figureText(app, c.figure, v))),
        el('p', { class: 'quiet' }, app.t(`figure.${c.figure}`), ' · ', app.t('recap.of', { rank: ordinal(c.rank), of: c.of })))))
  } else if (c.kind === 'change' && c.before !== undefined) {
    visual.push(el('div', { class: 'recap-visual recap-change' }, change(app, { ...c, season })))
  } else if ((c.kind === 'best' || c.kind === 'record') && c.value !== undefined) {
    visual.push(el('p', { class: 'recap-number' }, countUp(figureText(app, c.figure, c.value), c.value, (v) => figureText(app, c.figure, v))))
  }
  return el('li', { class: 'recap-card', data: { kind: c.kind }, 'aria-label': app.t('recap.card', { n: i + 1, of: count }) },
    el('p', { class: 'recap-kind' }, px(KIND_ICON[c.kind] ?? 'star'), app.t(`recap.kind.${c.kind}`)),
    visual,
    el('p', { class: 'recap-text' }, c.text))
}

/** A command to type in game, with a button that copies it. */
function command (app, text) {
  const status = el('span', { class: 'sr-only', role: 'status' })
  const button = el('button', {
    type: 'button',
    class: 'quiet-button',
    on: {
      click: async () => {
        try {
          await navigator.clipboard.writeText(text)
          status.textContent = app.t('recap.copied')
          button.dataset.copied = 'true'
          setTimeout(() => delete button.dataset.copied, 1500)
        } catch {}
      }
    }
  }, px('copy'), app.t('recap.copy'))
  return el('p', { class: 'recap-command' }, el('code', {}, text), button, status)
}

/** Whether a season's values differ at all, so a strip would say something. */
const varied = (values) => Array.isArray(values) && values.length > 1 && Math.min(...values) !== Math.max(...values)

// The recap page

/**
 * A recap: with no uuid, the viewer's own; with no season, the newest they have.
 */
export function recap (app, { season, uuid } = {}) {
  const body = el('div', { class: 'recap' })
  const node = card('recap', app.t('recap.title'), body)
  node.querySelector('h2').classList.add('sr-only')

  async function refresh () {
    const viewer = app.viewer()
    const who = uuid ?? (viewer.kind === 'player' ? viewer.uuid : null)
    if (!who) {
      replace(body, empty(app.t('recap.login')))
      return
    }
    const figures = await get('/api/v1/figures')
    const all = figures.status === 200 ? figures.json.seasons : []
    const theirs = all.filter((s) => s.players.some((p) => p.player.uuid === who)).map((s) => s.season)
    const shown = season ?? theirs[theirs.length - 1]
    if (!shown) {
      replace(body, empty(app.t('recap.none')))
      return
    }
    const r = await get(`/api/v1/players/${who}/recap/${shown}`)
    if (r.status === 401) {
      replace(body, empty(app.t('recap.login')))
      return
    }
    if (r.status !== 200) {
      replace(body, empty(app.t('recap.none')))
      return
    }
    const v = r.json
    const profile = await get(`/api/v1/players/${who}`)
    const skin = profile.status === 200 ? profile.json.skin : null
    replace(body, page(app, v, skin, theirs, uuid ? `/${uuid}` : ''))
    reveal(body.querySelectorAll('.recap-card, .figure-tile'))
  }
  return { node, refresh }
}

function page (app, v, skin, seasons, suffix) {
  const name = v.player.name
  const cards = v.cards
  const deck = el('ol', { class: 'recap-cards', tabindex: 0, 'aria-label': app.t('recap.heading', { name, season: v.season }) },
    cards.map((c, i) => recapCard(app, c, i, cards.length, v)))
  const scrollBy = (dir) => {
    const one = deck.querySelector('.recap-card')
    deck.scrollBy({ left: dir * (one ? one.getBoundingClientRect().width + 16 : 300), behavior: reduced() ? 'auto' : 'smooth' })
  }
  const me = v.me
  const placings = cards.filter((c) => c.kind === 'placing' && c.figure)
  const where = me && v.spread && placings.length
    ? el('section', { class: 'recap-where' },
      el('h3', {}, v.own ? app.t('recap.where') : app.t('recap.where-them', { name })),
      el('ul', { class: 'where-list' }, placings.map((c) => el('li', {},
        el('span', { class: 'where-label' }, app.t(`figure.${c.figure}`)),
        strip(app, c.figure, v.spread[c.figure] ?? [], c.value, `${app.t(`figure.${c.figure}`)}: ${figureText(app, c.figure, c.value)}, ${ordinal(c.rank)} of ${c.of}`),
        el('span', { class: 'where-rank' }, ordinal(c.rank))))))
    : null
  const every = me && !me.imported
    ? el('section', { class: 'recap-figures' },
      el('h3', {}, app.t('recap.figures')),
      el('ul', { class: 'figure-tiles' }, FIGURES.map((key) => {
        const value = me.figures?.[key] ?? 0
        const rank = me.ranks?.[key]
        return el('li', { class: 'figure-tile', data: { figure: key } },
          el('span', { class: 'figure-label' }, app.t(`figure.${key}`)),
          el('span', { class: 'figure-value' }, countUp(figureText(app, key, value), value, (x) => figureText(app, key, x))),
          rank && value > 0 && v.ranked > 1 ? el('span', { class: 'figure-rank' }, app.t('recap.rank', { rank: ordinal(rank), of: v.ranked })) : null,
          varied(v.spread?.[key]) ? strip(app, key, v.spread[key], value, `${app.t(`figure.${key}`)}: ${figureText(app, key, value)}`) : null)
      })),
      chartTable(app.t('recap.figures'), [app.t('records.figure'), app.t('compare.total'), app.t('records.season')],
        FIGURES.map((key) => [app.t(`figure.${key}`), figureText(app, key, me.figures?.[key] ?? 0), me.ranks?.[key] ? ordinal(me.ranks[key]) : '']))
    )
    : null
  return [
    el('header', { class: 'recap-hero' },
      el('div', { class: 'recap-who' }, head(skin, name)),
      el('div', {},
        el('p', { class: 'eyebrow' }, app.t('recap.eyebrow', { season: v.season })),
        el('p', { class: 'big' }, app.t('recap.heading', { name, season: v.season })),
        el('p', { class: 'recap-headline' }, v.headline),
        v.firstSeen ? el('p', { class: 'quiet small' }, `${date(v.firstSeen)} – ${date(v.lastSeen)}`) : null),
      el('img', { class: 'recap-art', src: '/app/design/art/hourglass.svg', alt: '', width: 72, height: 72 })),
    seasons.length > 1
      ? el('nav', { class: 'picker', 'aria-label': app.t('recap.seasons') }, seasons.map((n) => el('a', {
        href: `/recap/${n}${suffix}`,
        class: n === v.season ? 'on' : null,
        'aria-current': n === v.season ? 'page' : null,
        data: { internal: true }
      }, app.t('hall.season', { season: n }))))
      : null,
    el('div', { class: 'recap-deck' },
      el('button', { type: 'button', class: 'icon-button deck-prev', 'aria-label': app.t('recap.prev'), on: { click: () => scrollBy(-1) } }, px('chevron')),
      deck,
      el('button', { type: 'button', class: 'icon-button deck-next', 'aria-label': app.t('recap.next'), on: { click: () => scrollBy(1) } }, px('chevron'))),
    where,
    every,
    el('footer', { class: 'recap-foot' },
      el('p', { class: 'recap-privacy', data: { hidden: v.hidden ? 'true' : 'false' } },
        px(v.hidden ? 'lock' : 'users'), v.hidden ? app.t('recap.private') : app.t('recap.shared')),
      v.own ? [
        el('p', { class: 'quiet small' }, v.hidden ? app.t('recap.make-public') : app.t('recap.make-private')),
        command(app, v.hidden ? '/web recap public' : '/web recap private'),
        el('p', {}, el('a', { class: 'button small', href: `/api/v1/players/${v.player.uuid}/export`, download: '' }, px('download'), app.t('recap.download'))),
        el('p', { class: 'quiet small' }, app.t('recap.download-note'))
      ] : null,
      el('p', {}, link(`/player/${v.player.uuid}`, icon('head'), app.t('recap.profile'))))
  ]
}

// Records

export function recordsWidget (app) {
  const body = el('div', {})
  const node = card('records', app.t('records.title'), body)
  let chosen = 'travelled'

  async function refresh () {
    const r = await get('/api/v1/figures')
    if (r.status !== 200) return
    const list = records(r.json.seasons, 3)
    if (list.length === 0) {
      replace(body, empty(app.t('records.none')))
      return
    }
    if (!list.some((x) => x.key === chosen)) chosen = list[0].key
    const top = (key) => {
      const rows = []
      for (const s of r.json.seasons) {
        for (const p of s.players) {
          const v = p.figures?.[key] ?? 0
          if (!p.imported && v > 0) rows.push({ p, s: s.season, v })
        }
      }
      rows.sort((a, b) => b.v - a.v)
      return rows.slice(0, 10)
    }
    const chart = el('div', { class: 'records-chart' })
    const draw = () => replace(chart, barChart({
      rows: top(chosen).map((x) => ({
        label: [link(`/player/${x.p.player.uuid}`, x.p.player.name), el('span', { class: 'quiet' }, ` · ${app.t('hall.season', { season: x.s })}`)],
        value: x.v,
        text: figureText(app, chosen, x.v),
        you: app.viewer().uuid === x.p.player.uuid
      })),
      label: app.t(`figure.${chosen}`),
      series: 2
    }))
    const select = el('select', { class: 'select', 'aria-label': app.t('records.figure'), on: { change: (e) => { chosen = e.target.value; draw() } } },
      list.map((x) => el('option', { value: x.key, selected: x.key === chosen }, app.t(`figure.${x.key}`))))
    draw()
    replace(body,
      el('div', { class: 'scroll', role: 'region', tabindex: 0, 'aria-label': app.t('records.title') },
        el('table', { class: 'records' },
          el('thead', {}, el('tr', {},
            el('th', { scope: 'col' }, app.t('records.figure')),
            el('th', { scope: 'col' }, app.t('records.best')),
            el('th', { scope: 'col' }, app.t('records.holder')),
            el('th', { scope: 'col' }, app.t('records.runners')))),
          el('tbody', {}, list.map((x) => el('tr', { data: { figure: x.key } },
            el('th', { scope: 'row' }, app.t(`figure.${x.key}`)),
            el('td', { class: 'num' }, figureText(app, x.key, x.best.value)),
            el('td', {}, link(`/player/${x.best.player.uuid}`, x.best.player.name), el('span', { class: 'quiet' }, ` · ${app.t('hall.season', { season: x.best.season })}`)),
            el('td', { class: 'quiet' }, x.runners.map((y, i) => [i ? ', ' : '', link(`/player/${y.player.uuid}`, y.player.name), ` (${figureText(app, x.key, y.value)})`]))))))),
      el('label', { class: 'records-pick' }, app.t('records.figure'), ' ', select),
      chart)
  }
  return { node, refresh }
}

// Seasons side by side

export function compareWidget (app) {
  const body = el('div', {})
  const node = card('compare', app.t('compare.title'), body)
  let figure = 'travelled'
  let a = null
  let b = null

  async function refresh () {
    const r = await get('/api/v1/figures')
    if (r.status !== 200) return
    const seasons = r.json.seasons
    if (seasons.length === 0) {
      replace(body, empty(app.t('compare.none')))
      return
    }
    a = a ?? seasons[Math.max(0, seasons.length - 2)].season
    b = b ?? seasons[seasons.length - 1].season
    const find = (n) => seasons.find((s) => s.season === n) ?? seasons[0]
    const chart = el('div', { class: 'compare-chart' })
    const side = el('div', { class: 'compare-side' })
    const drawChart = () => replace(chart,
      el('h3', {}, app.t('compare.chart', { figure: app.t(`figure.${figure}`) })),
      barChart({
        rows: seasons.map((s) => ({ label: app.t('hall.season', { season: s.season }), value: s.totals?.[figure] ?? 0, text: figureText(app, figure, s.totals?.[figure] ?? 0) })),
        label: app.t('compare.chart', { figure: app.t(`figure.${figure}`) }),
        series: 3
      }))
    const drawSide = () => {
      const x = find(a)
      const y = find(b)
      replace(side, el('table', { class: 'compare-table' },
        el('thead', {}, el('tr', {},
          el('th', { scope: 'col' }, app.t('compare.figure')),
          el('th', { scope: 'col' }, app.t('hall.season', { season: x.season })),
          el('th', { scope: 'col' }, app.t('hall.season', { season: y.season })),
          el('th', { scope: 'col' }, ''))),
        el('tbody', {}, compare(x, y).filter((row) => row.a || row.b).map((row) => el('tr', { data: { figure: row.key } },
          el('th', { scope: 'row' }, app.t(`figure.${row.key}`)),
          el('td', { class: 'num' }, figureText(app, row.key, row.a)),
          el('td', { class: 'num' }, figureText(app, row.key, row.b)),
          el('td', { class: ['num', 'delta', row.change > 0 ? 'up' : row.change < 0 ? 'down' : null] },
            row.change === null ? '' : `${row.change > 0 ? '+' : ''}${row.change}%`))))))
    }
    const pick = (value, on) => el('select', { class: 'select', on: { change: (e) => on(Number(e.target.value)) } },
      seasons.map((s) => el('option', { value: s.season, selected: s.season === value }, app.t('hall.season', { season: s.season }))))
    const figureSelect = el('select', { class: 'select', 'aria-label': app.t('compare.figure'), on: { change: (e) => { figure = e.target.value; drawChart() } } },
      FIGURES.map((f) => el('option', { value: f, selected: f === figure }, app.t(`figure.${f}`))))
    drawChart()
    drawSide()
    replace(body,
      el('div', { class: 'scroll', role: 'region', tabindex: 0, 'aria-label': app.t('compare.title') },
        el('table', { class: 'seasons-table' },
          el('thead', {}, el('tr', {}, ['season', 'days', 'players', 'dragon', 'firsts', 'awards'].map((k) => el('th', { scope: 'col' }, app.t(`compare.${k}`))))),
          el('tbody', {}, [...seasons].reverse().map((s) => el('tr', { data: { season: s.season } },
            el('th', { scope: 'row' }, link(`/hall/${s.season}`, app.t('hall.season', { season: s.season })), el('span', { class: 'quiet small when' }, `${date(s.firstSeen)} – ${date(s.lastSeen)}`)),
            el('td', { class: 'num' }, String(dayOf(s.firstSeen, s.lastSeen))),
            el('td', { class: 'num' }, String(s.playerCount)),
            el('td', {}, s.slayer ? [app.t('compare.dragon-day', { day: dayOf(s.firstSeen, s.dragonAt) }), ' · ', link(`/player/${s.slayer.uuid}`, s.slayer.name)] : el('span', { class: 'quiet' }, app.t('compare.dragon-none'))),
            el('td', { class: 'num' }, String(s.firsts.length)),
            el('td', {}, s.awards.map((w, i) => [i ? ', ' : '', w.winners.map((p) => p.name).join(' & ')]))))))),
      el('div', { class: 'compare-grid' },
        el('div', {},
          el('div', { class: 'compare-controls' },
            el('label', {}, app.t('compare.figure'), ' ', figureSelect)),
          chart),
        el('div', {},
          el('div', { class: 'compare-controls' },
            el('label', {}, app.t('compare.pick'), ' ', pick(a, (n) => { a = n; drawSide() })),
            el('label', {}, app.t('compare.with'), ' ', pick(b, (n) => { b = n; drawSide() }))),
          side)))
  }
  return { node, refresh }
}

// A player's career, on their profile

export function careerWidget (app, { uuid }) {
  const body = el('div', {})
  const node = card('career', app.t('career.title'), body)

  async function refresh () {
    const r = await get('/api/v1/figures')
    if (r.status !== 200) {
      node.hidden = true
      return
    }
    const c = career(r.json.seasons, uuid)
    if (c.seasons.length === 0) {
      node.hidden = true
      return
    }
    node.hidden = false
    const tiles = ['play-time', 'travelled', 'diamonds', 'mob-kills', 'placed', 'advancements']
    replace(body,
      el('ul', { class: 'career-tiles' },
        el('li', {}, el('span', { class: 'figure-value' }, String(c.seasons.length)), el('span', { class: 'figure-label' }, c.seasons.length === 1 ? app.t('career.season') : app.t('career.seasons'))),
        el('li', {}, el('span', { class: 'figure-value' }, String(c.awards)), el('span', { class: 'figure-label' }, app.t('profile.awards'))),
        el('li', {}, el('span', { class: 'figure-value' }, String(c.firsts)), el('span', { class: 'figure-label' }, app.t('profile.firsts'))),
        tiles.map((key) => el('li', {}, el('span', { class: 'figure-value' }, figureText(app, key, c.totals[key])), el('span', { class: 'figure-label' }, app.t(`figure.${key}`))))),
      c.seasons.length > 1
        ? el('ul', { class: 'career-trends' }, FIGURES.filter((k) => c.series[k].some((x) => x.value > 0)).map((key) => el('li', {},
          el('span', { class: 'figure-label' }, app.t(`figure.${key}`)),
          sparklineChart({ values: c.series[key].map((x) => x.value), label: app.t('career.trend', { figure: app.t(`figure.${key}`) }), show: (v) => figureText(app, key, v), series: 1 }),
          c.bests[key] && !FEWER.has(key) ? el('span', { class: 'quiet small' }, app.t('career.best'), ' ', app.t('career.best-in', { season: c.bests[key].season })) : null)))
        : null,
      el('p', { class: 'career-recaps' }, el('strong', {}, app.t('career.recaps')), ' ',
        c.seasons.map((n, i) => [i ? ' · ' : '', link(`/recap/${n}/${uuid}`, app.t('career.recap', { season: n }))])))
  }
  return { node, refresh }
}
