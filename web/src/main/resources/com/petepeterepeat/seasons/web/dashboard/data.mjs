// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's rich data widgets (M10 plan, R1 to R8): the biome explorer, the checklists, the
// firsts board, My goals, My season, the server at a glance and the admins' notices. Each is
// { node, refresh(), event?(type, data) }, as in live.mjs. What a viewer may see is the server's
// call: a widget draws what the API gives it.
import { get, send } from './api.mjs'
import { bare, biomeGroup, words } from './biomes.mjs'
import { areaChart, barChart, columnChart, sparklineChart, tileGrid } from './charts.mjs'
import { el, replace } from './dom.mjs'
import { date, duration, group, time } from './format.mjs'
import { GOALS_KEY, fromShareCode, merge, parseGoals, pinned, serialiseGoals, shareCode, state, toggle } from './goals.mjs'
import { card, empty, link, scrolling } from './live.mjs'
import { say } from './next.mjs'
import { tipped } from './tooltip.mjs'

const TIME = 'minecraft:adventure/adventuring_time'

// Shared reads: several widgets want the same answers, so each is asked once in a few seconds.

const cache = new Map()

function cached (path, ms = 5000) {
  const hit = cache.get(path)
  if (hit && Date.now() - hit.at < ms) return hit.promise
  const promise = get(path)
  cache.set(path, { at: Date.now(), promise })
  return promise
}

/** Forgets what was read, so the next refresh asks again: after a first, say. */
function forget (...prefixes) {
  for (const key of [...cache.keys()]) if (prefixes.some((p) => key.startsWith(p))) cache.delete(key)
}

const catalogue = () => cached('/api/v1/advancements', 60_000)

/** The viewer's own progress, or null for a visitor. */
async function ownProgress (app) {
  const me = app.viewer()
  if (me.kind !== 'player') return null
  const r = await cached(`/api/v1/players/${me.uuid}/advancements`)
  return r.status === 200 ? r.json : null
}

// Goals, kept in this browser (R4)

function loadGoals () {
  let goals = []
  try { goals = parseGoals(localStorage.getItem(GOALS_KEY)) } catch {}
  // A share code in the address adds its goals to this browser's, once.
  const m = /(?:^#|&)goals=([^&]+)/.exec(location.hash)
  if (m) {
    const shared = fromShareCode(decodeURIComponent(m[1]))
    if (shared) {
      goals = merge(goals, shared)
      saveGoals(goals)
    }
    history.replaceState(null, '', location.pathname + location.search)
  }
  return goals
}

function saveGoals (goals) {
  try { localStorage.setItem(GOALS_KEY, serialiseGoals(goals)) } catch {}
}

const GOALS_CHANGED = 'seasons:goals'

/** A ★ button that pins a goal, or unpins it. */
function pinButton (app, goal) {
  const on = pinned(loadGoals(), goal)
  const b = el('button', {
    type: 'button',
    class: ['pin', 'quiet-button', on ? 'on' : null],
    'aria-pressed': String(on),
    'aria-label': app.t(on ? 'goals.unpin' : 'goals.pin', { goal: goal.label }),
    title: app.t(on ? 'goals.unpin' : 'goals.pin', { goal: goal.label })
  }, on ? '★' : '☆')
  b.addEventListener('click', () => {
    const next = toggle(loadGoals(), goal)
    saveGoals(next)
    const now = pinned(next, goal)
    b.classList.toggle('on', now)
    b.setAttribute('aria-pressed', String(now))
    b.textContent = now ? '★' : '☆'
    b.setAttribute('aria-label', app.t(now ? 'goals.unpin' : 'goals.pin', { goal: goal.label }))
    window.dispatchEvent(new CustomEvent(GOALS_CHANGED))
  })
  return b
}

/** Filter buttons: one pressed at a time; `on(name)` hears the choice. */
function filters (app, prefix, names, on) {
  let chosen = names[0]
  const buttons = names.map((name) => el('button', {
    type: 'button',
    class: 'chip',
    data: { filter: name },
    'aria-pressed': String(name === chosen)
  }, app.t(`${prefix}.filter-${name}`)))
  for (const b of buttons) {
    b.addEventListener('click', () => {
      chosen = b.dataset.filter
      for (const x of buttons) x.setAttribute('aria-pressed', String(x === b))
      on(chosen)
    })
  }
  return { node: el('div', { class: 'filters', role: 'group', 'aria-label': app.t(`${prefix}.filters`) }, buttons), chosen: () => chosen }
}

// The biome explorer (R1)

export function biomes (app) {
  const summary = el('p', { class: 'big' })
  const leader = el('p', { class: 'quiet' })
  const grid = el('div', {})
  const bonus = el('p', { class: 'quiet small' })
  const show = (f) => {
    for (const t of grid.querySelectorAll('.tile')) {
      const done = t.dataset.done === 'true'
      t.hidden = (f === 'todo' && done) || (f === 'done' && !done)
    }
  }
  const choose = filters(app, 'biomes', ['all', 'todo', 'done'], show)
  const node = card('biomes', app.t('biomes.title'), summary, leader, choose.node, scrolling(app.t('biomes.title'), grid), bonus)

  async function refresh () {
    const [c, own] = await Promise.all([catalogue(), ownProgress(app)])
    if (c.status !== 200) return
    const needed = c.json.biomes.required
    const visited = new Set(own?.advancements?.[TIME]?.awarded ?? [])
    const have = needed.filter((b) => visited.has(b)).length
    replace(summary, app.t('biomes.summary', { have, need: needed.length, left: needed.length - have }))
    replace(grid, tileGrid({
      items: needed.map((id) => {
        const hint = app.has(`biome.hint.${bare(id)}`) ? app.t(`biome.hint.${bare(id)}`) : null
        return { id, label: words(id), group: biomeGroup(id), done: visited.has(id), hint }
      }),
      order: ['snowy', 'cold', 'temperate', 'warm', 'ocean', 'cave', 'nether', 'end', 'other'],
      groupLabel: (g) => app.t(`biome.group.${g}`),
      doneText: app.t('biomes.visited'),
      todoText: app.t('biomes.to-go'),
      extra: (t) => t.done ? null : pinButton(app, { kind: 'biome', id: t.id, label: t.label }),
      tip: tipped
    }))
    show(choose.chosen())
    replace(bonus, c.json.biomes.bonus.length ? app.t('biomes.bonus', { biomes: c.json.biomes.bonus.map(words).join(', ') }) : null)
    // The leader's count: how far others have got, never which biomes they've seen.
    if (app.field('progress.counts')) {
      const r = await cached('/api/v1/advancements/progress')
      const top = r.status === 200 ? r.json.players[0] : null
      replace(leader, !top || top.biomes === 0
        ? app.t('biomes.nobody')
        : top.biomes >= needed.length
          ? app.t('biomes.done-by', { name: top.player.name })
          : app.t('biomes.leader', { name: top.player.name, count: top.biomes, need: needed.length }))
    }
  }
  return { node, refresh }
}

// Checklists (R2)

export function checklists (app) {
  const list = el('ul', { class: 'checklists' })
  const node = card('checklists', app.t('checklists.title'), scrolling(app.t('checklists.title'), list))

  async function refresh () {
    const [c, own] = await Promise.all([catalogue(), ownProgress(app)])
    if (c.status !== 200) return
    const lists = c.json.advancements
      .filter((a) => a.criteria.length > 1 && a.id !== TIME && !a.hidden)
      .map((a) => {
        const mine = own?.advancements?.[a.id]
        const got = new Set(mine?.awarded ?? [])
        return { a, done: Boolean(mine?.done), have: a.criteria.filter((x) => got.has(x)).length, left: a.criteria.filter((x) => !got.has(x)) }
      })
      // Closest first; those not started next; done last.
      .sort((x, y) => (x.done - y.done) || (y.have / y.a.criteria.length - x.have / x.a.criteria.length))
    if (lists.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t('checklists.none')))
      return
    }
    replace(list, lists.map((l) => el('li', { class: ['checklist', l.done ? 'done' : null], data: { advancement: l.a.id } },
      el('div', { class: 'checklist-head' },
        el('span', { class: 'checklist-title' }, l.a.title),
        el('span', { class: 'quiet' }, app.t('checklists.count', { have: l.have, total: l.a.criteria.length })),
        l.done ? null : pinButton(app, { kind: 'advancement', id: l.a.id, label: l.a.title })),
      el('progress', { max: l.a.criteria.length, value: l.have, 'aria-label': app.t('checklists.progress', { title: l.a.title }) }),
      l.done || l.left.length === 0
        ? null
        : el('details', {},
          el('summary', {}, app.t('checklists.to-go', { count: l.left.length })),
          el('p', { class: 'small' }, l.left.map(words).join(', '))))))
  }
  return { node, refresh }
}

// The firsts board (R3)

/** A first's kind, for its tip: advancement, item, or nether, end or dragon. */
const kindOf = (key) => key.startsWith('advancement:') ? 'advancement' : key.startsWith('item:') ? 'item' : key

export function firsts (app) {
  const headline = el('p', { class: 'big' })
  const chart = el('div', {})
  const list = el('ul', { class: 'firsts' })
  let board = null
  let own = null
  let shown = 'all'
  const choose = filters(app, 'firsts', ['all', 'open', 'claimed', 'yours'], (f) => { shown = f; draw() })
  const node = card('firsts', app.t('firsts.title'), headline, chart, choose.node, scrolling(app.t('firsts.title'), list))

  /** How close you are to an advancement, as the share of its criteria you have. */
  function closeness (key) {
    if (!key.startsWith('advancement:')) return 0
    const id = key.slice('advancement:'.length)
    return (own?.advancements?.[id]?.awarded?.length ?? 0)
  }

  function draw () {
    if (!board) return
    const me = app.viewer().uuid
    replace(headline, app.t('firsts.headline', { claimed: board.claimed.length, total: board.total, players: board.players }))
    replace(chart, board.byPlayer.length === 0
      ? null
      : barChart({
        label: app.t('firsts.by-player'),
        series: 3,
        rows: board.byPlayer.slice(0, 8).map((p) => ({ label: link(`/player/${p.player.uuid}`, p.player.name), value: p.count, you: p.player.uuid === me }))
      }))
    const claimed = board.claimed.map((f) => ({ ...f, state: f.player.uuid === me ? 'yours' : 'claimed' }))
    const open = board.open.map((f) => ({ ...f, state: 'open' })).sort((a, b) => closeness(b.key) - closeness(a.key))
    const rows = { all: [...open, ...claimed], open, claimed, yours: claimed.filter((f) => f.state === 'yours') }[shown]
    if (rows.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t(`firsts.none-${shown}`)))
      return
    }
    replace(list, rows.map((f) => {
      const tip = app.has(`tip.first.${kindOf(f.key)}`) ? app.t(`tip.first.${kindOf(f.key)}`) : null
      return el('li', { class: ['first', `first-${f.state}`], data: { first: f.key, state: f.state } },
        el('span', { class: 'first-mark', 'aria-hidden': 'true' }, f.state === 'open' ? '○' : '●'),
        tip ? tipped(f.label, tip) : el('span', {}, f.label),
        f.state === 'open'
          ? [' ', el('span', { class: 'quiet small' }, app.t('firsts.open')), pinButton(app, { kind: 'first', id: f.key, label: f.label })]
          : [' ', el('span', { class: 'quiet small' }, app.t('firsts.claimed-by', { name: f.player.name, date: date(f.at) }))])
    }))
  }

  async function refresh () {
    const [r, mine] = await Promise.all([cached('/api/v1/firsts'), ownProgress(app)])
    if (r.status !== 200) {
      replace(headline, app.t('firsts.no-season'))
      return
    }
    board = r.json
    own = mine
    draw()
  }

  function event (type) {
    if (type === 'first' || type === 'dragon') {
      forget('/api/v1/firsts', '/api/v1/players/')
      refresh()
    }
  }
  return { node, refresh, event }
}

// My goals (R4)

export function goals (app) {
  const list = el('ul', { class: 'goals' })
  const share = el('div', { class: 'goal-share' })
  const node = card('goals', app.t('goals.title'), el('p', { class: 'quiet small' }, app.t('goals.note')), list, share)

  async function refresh () {
    const mine = loadGoals()
    if (mine.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t('goals.none')))
      replace(share, null)
      return
    }
    const [board, progress] = await Promise.all([cached('/api/v1/firsts'), ownProgress(app)])
    const firsts = board.status === 200 ? board.json : null
    const me = app.viewer().uuid
    replace(list, mine.map((g) => {
      const s = state(g, { progress, firsts, me })
      const claim = firsts?.claimed?.find((f) => f.key === g.id)
      return el('li', { class: ['goal', s ? 'done' : null], data: { goal: `${g.kind} ${g.id}` } },
        el('span', { class: 'goal-mark', 'aria-hidden': 'true' }, s ? '✓' : '★'),
        el('span', { class: 'goal-label' }, g.label),
        ' ',
        el('span', { class: 'quiet small' },
          s === 'done' ? app.t('goals.done') : s === 'claimed' ? app.t('goals.claimed', { name: claim?.player?.name ?? '' }) : app.t(`goals.kind-${g.kind}`)),
        el('button', {
          type: 'button',
          class: 'quiet-button small',
          'aria-label': app.t('goals.unpin', { goal: g.label }),
          on: { click: () => { saveGoals(toggle(loadGoals(), g)); refresh(); window.dispatchEvent(new CustomEvent(GOALS_CHANGED)) } }
        }, '×'))
    }))
    const code = shareCode(mine)
    const copy = el('button', { type: 'button', class: 'quiet-button small', data: { share: code } }, app.t('goals.copy'))
    copy.addEventListener('click', async () => {
      const url = `${location.origin}/#goals=${code}`
      try { await navigator.clipboard.writeText(url); copy.textContent = app.t('goals.copied') } catch { copy.textContent = url }
    })
    replace(share, copy)
  }

  window.addEventListener(GOALS_CHANGED, () => refresh())
  function event (type) {
    if (type === 'first' || type === 'dragon') {
      forget('/api/v1/firsts', '/api/v1/players/')
      refresh()
    }
  }
  return { node, refresh, event }
}

// My season (R5)

const STATS = ['play-time', 'distance', 'deaths', 'mob-kills']

export function mySeason (app) {
  const tiles = el('div', { class: 'stat-tiles' })
  const more = el('div', {})
  const node = card('my-season', app.t('my-season.title'), tiles, more)

  async function refresh () {
    const me = app.viewer()
    if (me.kind !== 'player') {
      replace(tiles, empty(app.t('my-season.login')))
      return
    }
    const [profile, hist, progress] = await Promise.all([
      cached(`/api/v1/players/${me.uuid}`),
      app.config.history ? cached(`/api/v1/players/${me.uuid}/history?range=7d`, 60_000) : Promise.resolve({ status: 404 }),
      ownProgress(app)
    ])
    if (profile.status !== 200) {
      replace(tiles, empty(app.t('my-season.none')))
      return
    }
    const seasons = profile.json.seasons
    const now = seasons.at(-1)
    const before = seasons.length > 1 ? seasons.at(-2) : null
    const points = hist.status === 200 ? hist.json.points : []
    const value = (s, key) => {
      const st = s?.statistics ?? {}
      switch (key) {
        case 'play-time': return Math.floor((st['minecraft:play_time'] ?? 0) / 20)
        case 'deaths': return st['minecraft:deaths'] ?? 0
        case 'mob-kills': return st['minecraft:mob_kills'] ?? 0
        case 'distance': return Math.floor(Object.entries(st).filter(([k]) => k.endsWith('_one_cm') && k !== 'minecraft:fall_one_cm').reduce((n, [, v]) => n + v, 0) / 100)
        default: return 0
      }
    }
    const show = (key, v) => key === 'play-time' ? duration(v) : key === 'distance' ? app.t('my-season.blocks', { count: group(v) }) : group(v)
    replace(tiles, STATS.map((key, i) => {
      const v = value(now, key)
      const series = points.map((p) => p.stats[key] ?? 0)
      return el('div', { class: 'stat-tile', data: { stat: key } },
        el('span', { class: 'stat-name' }, app.t(`my-season.${key}`)),
        el('span', { class: 'stat-value' }, show(key, v)),
        series.length > 1 ? sparklineChart({ values: series, label: app.t('my-season.trend', { stat: app.t(`my-season.${key}`) }), show: (x) => show(key, x), series: i }) : null,
        before ? el('span', { class: 'quiet small' }, app.t('my-season.last', { value: show(key, value(before, key)) })) : null)
    }))
    replace(more, await livePrivacy(app), el('ul', { class: 'fact-list' },
      progress ? el('li', {}, app.t('my-season.advancements', { done: progress.counts.done, total: progress.counts.total })) : null,
      now?.cell ? el('li', {}, app.t('my-season.cell', { cell: now.cell })) : null,
      now?.firsts?.length ? el('li', {}, app.t('my-season.firsts', { count: now.firsts.length })) : null,
      now?.awards?.length ? el('li', {}, app.t('my-season.awards'), ' ', now.awards.map((id, i) => [i ? ', ' : null, app.has(`tip.award.${id}`) ? tipped(words(id.replace(/-/g, '_')), app.t(`tip.award.${id}`)) : words(id.replace(/-/g, '_'))])) : null))
  }
  return { node, refresh }
}

/**
 * Your live cell's privacy (M15), as /hof privacy: each part on or off, never above what the server
 * allows. A player's own choice, written as the in-game command writes it.
 */
async function livePrivacy (app) {
  const r = await get('/api/v1/me/live-privacy')
  if (r.status !== 200) return null
  const parts = ['figure', 'inventory', 'online']
  const box = el('fieldset', { class: 'live-privacy' }, el('legend', {}, app.t('my-season.live-title')))
  const draw = (state) => replace(box, el('legend', {}, app.t('my-season.live-title')), parts.map((part) => {
    const id = `live-${part}`
    const input = el('input', { type: 'checkbox', id, checked: state[part].shown && state[part].allowed ? true : null, disabled: state[part].allowed ? null : true })
    input.addEventListener('change', async () => {
      input.disabled = true
      const changed = await send('/api/v1/me/live-privacy', { part, shown: input.checked }, app.viewer().csrf)
      if (changed.status === 200) draw(changed.json)
      else input.disabled = false
    })
    return el('div', { class: 'toggle' }, input, el('label', { for: id }, app.t(`my-season.live-${part}`)),
      state[part].allowed ? null : el('span', { class: 'quiet small' }, ' ', app.t('my-season.live-server-off')))
  }))
  draw(r.json)
  return box
}

// The server at a glance (R6)

/** Hours of the day in this browser's time, from the server's UTC hours. */
function localHours (utc) {
  const offset = -new Date().getTimezoneOffset() / 60
  const out = []
  for (let h = 0; h < 24; h++) {
    const from = ((h - offset) % 24 + 24) % 24
    out.push(utc[Math.floor(from)] ?? 0)
  }
  return out
}

export function serverGlance (app) {
  const season = el('ul', { class: 'fact-list' })
  const online = el('div', {})
  const hours = el('div', {})
  let range = '24h'
  const choose = filters(app, 'glance', ['24h', '7d'], (f) => { range = f; refresh() })
  const node = card('server-glance', app.t('glance.title'), season, app.config.history ? [choose.node, online, hours] : null)

  async function refresh () {
    const [s, board] = await Promise.all([cached('/api/v1/season'), cached('/api/v1/firsts')])
    const facts = []
    if (s.status === 200 && s.json.season !== null) {
      const now = Date.parse(s.json.now)
      if (s.json.launchedAt) facts.push(app.t('glance.days-in', { days: Math.max(0, Math.floor((now - Date.parse(s.json.launchedAt)) / 86_400_000)) }))
      if (s.json.plannedEnd) facts.push(app.t('glance.days-left', { days: Math.max(0, Math.ceil((Date.parse(s.json.plannedEnd) - now) / 86_400_000)) }))
      // Homecoming as the game says it: when it came, the date it's planned for, or what it waits
      // for, such as 15m after the dragon falls; "not planned" only when an admin opens it (1.8.0).
      const homecoming = (s.json.upcoming ?? []).find((m) => m.kind === 'homecoming')
      if (s.json.homecomingAt) facts.push(app.t('glance.homecoming-came', { date: date(s.json.homecomingAt) }))
      else if (s.json.plannedHomecoming) facts.push(app.t('glance.homecoming-planned', { date: date(s.json.plannedHomecoming) }))
      else if (homecoming && homecoming.when !== 'manual') facts.push(say(app, homecoming, { live: false }))
      else facts.push(app.t('glance.homecoming-none'))
      const decorating = (s.json.upcoming ?? []).find((m) => m.kind === 'decorating')
      if (decorating && decorating.when !== 'manual' && decorating.when !== 'before-end') facts.push(say(app, decorating, { live: false }))
    }
    if (board.status === 200) {
      const first = (key) => board.json.claimed.find((f) => f.key === key)
      const dragon = first('dragon')
      facts.push(dragon ? app.t('glance.dragon-slain', { name: dragon.player.name, date: date(dragon.at) }) : app.t('glance.dragon-alive'))
      for (const key of ['nether', 'end']) {
        const f = first(key)
        facts.push(f ? app.t(`glance.first-${key}`, { name: f.player.name }) : app.t(`glance.nobody-${key}`))
      }
    }
    replace(season, facts.map((f) => el('li', {}, f)))
    if (!app.config.history) return
    const r = await cached(`/api/v1/history/online?range=${range}`, 60_000)
    if (r.status !== 200) {
      replace(online, empty(app.t('glance.no-history')))
      replace(hours, null)
      return
    }
    const points = r.json.points.map((p) => ({ t: Date.parse(p.t), v: p.v }))
    replace(online, points.length < 2
      ? empty(app.t('glance.no-history'))
      : [el('h3', {}, app.t('glance.online', { range: app.t(`glance.filter-${range}`) })),
          areaChart({ points, label: app.t('glance.online', { range: app.t(`glance.filter-${range}`) }), when: (t) => `${date(new Date(t).toISOString())} ${time(new Date(t).toISOString())}`, series: 1 })])
    const byHour = localHours(r.json.hours)
    replace(hours, el('h3', {}, app.t('glance.busiest')),
      columnChart({ values: byHour, labels: byHour.map((_, h) => `${String(h).padStart(2, '0')}:00`), label: app.t('glance.busiest'), show: (v) => String(v), series: 2 }))
  }
  return { node, refresh, every: 60 }
}

// The admins' notices (R8)

export function notices (app) {
  const list = el('ul', { class: 'notices' })
  const node = card('notices', app.t('notices.title'), list)
  async function refresh () {
    const all = app.config.notices ?? []
    replace(list, all.length === 0
      ? el('li', { class: 'empty' }, app.t('notices.none'))
      : all.map((n) => el('li', { class: 'notice-item' },
        el('strong', {}, n.title),
        n.text ? el('p', {}, n.text) : null,
        n.until ? el('p', { class: 'quiet small' }, app.t('notices.until', { date: date(n.until) })) : null)))
  }
  return { node, refresh }
}
