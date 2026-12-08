// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's live and everyday widgets: the season clock, who's online, leaderboards, the
// event feed, the map, links, rules and zones, waypoints, the coordinate converter, and the admin
// widgets. Each is { node, refresh(), tick?(), event?(type, data) }; the page refreshes them on a
// timer and passes on the feed's events.
import { get } from './api.mjs'
import { say, timed } from './next.mjs'
import { parseCoordinate, toNether, toOverworld } from './convert.mjs'
import { el, head, icon, px, replace } from './dom.mjs'
import { barChart, ringChart, sparklineChart } from './charts.mjs'
import { tipped } from './tooltip.mjs'
import { bytes, countdown, date, dimension, duration, group, region, spotifyEmbed, time } from './format.mjs'

/** A widget's frame: its name for tests and styles, a title, and its body. */
export function card (name, title, ...body) {
  return el('section', { class: ['widget', `widget-${name}`], data: { widget: name } },
    el('h2', {}, title),
    ...body)
}

/** A line saying there is nothing to show. */
export function empty (text) {
  return el('p', { class: 'empty' }, text)
}

/**
 * A long list's box, which scrolls inside its card (M10, L2): a labelled region the keyboard can
 * focus and scroll.
 */
export function scrolling (label, ...children) {
  return el('div', { class: 'scroll', role: 'region', tabindex: 0, 'aria-label': label }, ...children)
}

/** A link to another of the dashboard's pages, followed without reloading. */
export function link (href, ...children) {
  return el('a', { href, data: { internal: true } }, ...children)
}

// The season clock

export function season (app) {
  const body = el('div', { class: 'season' })
  const node = card('season', app.t('season.title'), body)
  const counters = []
  let data = null

  function counter (key, iso) {
    const span = el('span', { class: 'count' })
    counters.push({ span, key, iso })
    return span
  }

  function draw () {
    counters.length = 0
    if (!data || data.season === null) {
      replace(body, el('p', { class: 'big' }, app.t('season.none')))
      return
    }
    const lines = []
    if (data.phase === 'countdown' && data.countdownEndsAt) {
      lines.push(el('p', { class: 'phase ending' }, counter('phase.countdown', data.countdownEndsAt)))
    } else if (data.phase === 'active') {
      // Free play and final decorating name the Open stage on a server that waits for it (1.8.4).
      const stage = data.stage === 'open' && data.decorating ? data.decorating.stage : (data.stage ?? 'open')
      lines.push(el('p', { class: 'phase' }, app.t(`stage.${stage}`)))
      if (data.plannedEnd) lines.push(el('p', {}, counter('season.ends', data.plannedEnd)))
    } else {
      lines.push(el('p', { class: 'phase' }, app.t(`phase.${data.phase}`)))
    }
    const homecoming = (data.upcoming ?? []).find((m) => m.kind === 'homecoming')
    if (data.plannedHomecoming) {
      lines.push(el('p', {}, counter('season.homecoming-in', data.plannedHomecoming)))
    } else if (data.homecomingAt) {
      lines.push(el('p', {}, app.t('season.homecoming-came', { date: date(data.homecomingAt) })))
    } else if (homecoming) {
      // What Homecoming waits for, as the game says it, such as 15m after the dragon falls (1.8.0).
      lines.push(el('p', {}, say(app, homecoming)))
    }
    const decorating = (data.upcoming ?? []).find((m) => m.kind === 'decorating')
    if (decorating && (decorating.when === 'open' || decorating.when === 'homecoming' || timed(decorating))) {
      lines.push(el('p', { class: 'quiet' }, timed(decorating) ? counter(null, decorating) : say(app, decorating)))
    }
    const last = (data.upcoming ?? []).find((m) => m.kind === 'final')
    if (last) lines.push(el('p', { class: 'quiet' }, timed(last) ? counter(null, last) : say(app, last)))
    if (data.launchedAt) lines.push(el('p', { class: 'quiet' }, app.t('season.launched', { date: date(data.launchedAt) })))
    replace(body, el('p', { class: 'big' }, app.t('season.number', { season: data.season })), lines)
    tick()
  }

  function tick () {
    for (const c of counters) {
      // A moment counts down in its own words; a key, in messages.yml's.
      c.span.textContent = c.key === null ? say(app, c.iso) : app.t(c.key, { time: countdown(app.clock.until(c.iso)) })
    }
  }

  async function refresh () {
    const r = await get('/api/v1/season')
    if (r.status !== 200) return
    app.clock.sync(r.json.now)
    data = r.json
    app.season = data
    draw()
  }

  return {
    node,
    refresh,
    tick,
    event (type) {
      if (['phase', 'homecoming', 'countdown', 'decorating', 'dragon', 'zone-open'].includes(type)) refresh()
    }
  }
}

// Who's online

export function online (app) {
  const list = el('ul', { class: 'players' })
  const node = card('online', app.t('online.title'), list)
  let soon = null

  async function refresh () {
    const r = await get('/api/v1/players/online')
    if (r.status !== 200) return
    const players = r.json.players
    if (players.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t('online.none')))
      return
    }
    replace(list, players.map((p) => el('li', { class: 'player' },
      head(p.skin, p.name),
      el('span', { class: 'name' }, p.name),
      p.dimension ? el('span', { class: 'dimension' }, dimension(p.dimension)) : null,
      p.region ? el('span', { class: 'region', data: { region: p.region.kind } }, region(p.region)) : null,
      p.afk ? el('span', { class: 'badge' }, app.t('online.afk')) : null)))
  }

  return {
    node,
    refresh,
    event (type) {
      // Who's online is looked at again within a second of a join.
      if (type === 'join') {
        clearTimeout(soon)
        soon = setTimeout(refresh, 1500)
      }
    }
  }
}

// Leaderboards

const BOARDS = [
  ['deaths', 'leaderboards.deaths', (v) => group(v)],
  ['play-time', 'leaderboards.play-time', (v) => duration(v)],
  ['distance', 'leaderboards.distance', (v) => `${group(v)} blocks`]
]

export function leaderboards (app) {
  const body = el('div', { class: 'boards' })
  const note = el('div', {})
  const node = card('leaderboards', app.t('leaderboards.title'), note, body)

  async function refresh () {
    const [r, map] = await Promise.all([get('/api/v1/leaderboards'), get('/api/v1/hall/map')])
    if (r.status !== 200) return
    // A board a Hall display shows links to it (M15): the command that takes a player there.
    const inHall = (key) => (map.status === 200 ? map.json.displays ?? [] : [])
      .find((d) => d.measure === (key === 'distance' ? 'travelled' : key) && (d.span === 'this' || !d.span))
    const me = app.viewer().uuid
    replace(note, r.json.you?.hidden ? el('p', { class: 'note' }, app.t('leaderboards.hidden')) : null)
    replace(body, BOARDS.map(([key, title, show], i) => {
      const rows = r.json.boards[key] ?? []
      return el('div', { class: 'board' },
        el('h3', {}, tipped(app.t(title), app.t(`tip.${key}`))),
        inHall(key) ? el('p', { class: 'quiet small in-hall' }, app.t('leaderboards.in-hall'), ' ', el('code', {}, inHall(key).visit)) : null,
        rows.length === 0
          ? empty(app.t('leaderboards.empty'))
          : barChart({
            label: app.t(title),
            series: i,
            rows: rows.slice(0, 10).map((e) => ({
              label: [el('span', { class: 'rank' }, `${e.rank}.`), ' ', link(`/player/${e.uuid}`, e.name)],
              value: e.value,
              text: show(e.value),
              you: e.uuid === me
            }))
          }))
    }))
  }

  return { node, refresh }
}

// The event feed

/** One event as a line of text. */
export function feedLine (app, type, d) {
  const name = d.player?.name ?? ''
  switch (type) {
    case 'join': return app.t('feed.join', { name })
    case 'first': return app.t('feed.first', { name, label: d.label })
    case 'dragon': return d.slayer ? app.t('feed.dragon', { name: d.slayer.name }) : app.t('feed.dragon-nobody')
    case 'zone': return app.t('feed.zone', { name, zone: d.zone })
    case 'phase': return app.t(`feed.phase-${d.phase}`, { season: d.season, next: d.season + 1 })
    case 'homecoming': return app.t('feed.homecoming', { season: d.season })
    case 'archived': return app.t('feed.archived', { name, season: d.season })
    case 'zone-open': return app.t('feed.zone-open', { zone: d.zone })
    case 'countdown': return d.target === 'homecoming' ? app.t('feed.homecoming-countdown') : app.t('feed.countdown', { zone: d.target })
    case 'decorating': return app.t('feed.decorating', { season: d.season })
    case 'recaps': return app.t('feed.recaps', { season: d.season })
    case 'season-ended': return app.t('feed.season-ended', { season: d.season, count: (d.awards ?? []).length })
    case 'egg': return app.t('feed.egg', { name, season: d.season })
    default: return null
  }
}

export function eventFeed (app) {
  const list = el('ol', { class: 'feed' })
  const node = card('event-feed', app.t('feed.title'), scrolling(app.t('feed.title'), list))

  function draw () {
    if (app.feed.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t('feed.empty')))
      return
    }
    replace(list, app.feed.map((e) => el('li', { data: { type: e.type } },
      el('time', { datetime: e.at }, time(e.at)), ' ', e.text)))
  }

  draw()
  return {
    node,
    async refresh () { draw() },
    event () { draw() }
  }
}

// The map

const MAP_VIEW = 'seasons-map-view'

/** The map's last view in this browser (BlueMap's address after #), for the map at `url`. */
export function savedView (url) {
  try {
    const saved = JSON.parse(localStorage.getItem(MAP_VIEW) ?? 'null')
    return saved && saved.url === url && /^#[\w.,:;=&/-]{1,200}$/.test(saved.hash) ? saved.hash : ''
  } catch {
    return ''
  }
}

function saveView (url, hash) {
  try { localStorage.setItem(MAP_VIEW, JSON.stringify({ url, hash })) } catch {}
}

/** The map's address with a view: the saved one in place of any the address had. */
export function withView (url, hash) {
  return hash ? url.replace(/#.*$/, '') + hash : url
}

export function map (app) {
  const m = app.config.map
  const note = el('p', { class: 'quiet small' }, app.t('map.note'))
  const body = el('div', { class: 'map' })
  const view = savedView(m.url)
  const pop = el('a', { class: 'quiet-button map-pop', href: withView(m.url, view), target: '_blank', rel: 'noopener noreferrer', data: { action: 'map-pop-out' }, 'aria-label': app.t('map.pop-out'), title: app.t('map.pop-out') }, px('external'))
  const full = el('button', { type: 'button', class: 'quiet-button map-full', data: { action: 'map-fullscreen' }, 'aria-pressed': 'false', 'aria-label': app.t('map.fullscreen'), title: app.t('map.fullscreen') }, px('resize'))
  const tools = el('div', { class: 'map-tools' }, full, pop)
  const node = card('map', m.label || app.t('map.title'), body, note)

  // Full screen where the browser allows it (not on an iPhone, whose Safari can't).
  if (!document.fullscreenEnabled) full.hidden = true
  full.addEventListener('click', () => {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {})
    else body.requestFullscreen?.().catch(() => {})
  })
  document.addEventListener('fullscreenchange', () => {
    const on = document.fullscreenElement === body
    full.setAttribute('aria-pressed', String(on))
    const label = app.t(on ? 'map.exit-fullscreen' : 'map.fullscreen')
    full.setAttribute('aria-label', label)
    full.title = label
  })

  const asCard = () => {
    tools.hidden = true
    replace(body,
      el('a', { class: 'map-card', href: m.url, target: '_blank', rel: 'noopener noreferrer', data: { mapLink: true } },
        icon('map'), el('span', {}, app.t('map.card')), el('strong', {}, app.t('map.open'))))
  }

  if (m.framing === 'blocked' || m.framing === 'unreachable') {
    asCard()
  } else {
    const frame = el('iframe', { src: withView(m.url, view), title: m.label || app.t('map.title'), referrerpolicy: 'no-referrer', allow: 'fullscreen' })
    let loaded = false
    frame.addEventListener('load', () => { loaded = true })
    // A frame that never loads gives way to the link (docs/questions.md).
    setTimeout(() => { if (!loaded && frame.isConnected) asCard() }, 10_000)
    // The tools sit on the map, so they stay with it full screen, where nothing else is shown.
    replace(body, frame, tools)
    // The view is remembered when the browser lets the page read the map's address: a map on the
    // dashboard's own address. A map on another site keeps its address to itself (questions).
    const watch = setInterval(() => {
      if (!frame.isConnected) { clearInterval(watch); return }
      let hash = ''
      try { hash = frame.contentWindow.location.hash } catch { clearInterval(watch); return }
      if (hash && hash !== savedView(m.url)) {
        saveView(m.url, hash)
        pop.href = withView(m.url, hash)
      }
    }, 5000)
  }
  return { node, async refresh () {} }
}

// Links

export function links (app) {
  const list = el('ul', { class: 'links' })
  const embeds = el('div', { class: 'embeds' })
  const node = card('links', app.t('links.title'), list, embeds)
  let drawn = ''

  async function refresh () {
    const r = await get('/api/v1/links')
    if (r.status !== 200) return
    const mapUrl = app.config.map?.url
    const shown = r.json.links.filter((l) => !(l.embed === 'frame' && l.url === mapUrl))
    // Drawn again only when they change, so a playing embed isn't cut off.
    const key = JSON.stringify(shown)
    if (key === drawn) return
    drawn = key
    replace(list, shown.map((l) => el('li', {},
      el('a', { href: l.url, target: '_blank', rel: 'noopener noreferrer' }, icon('link'), l.label))))
    replace(embeds, shown.map((l) => {
      if (l.embed === 'spotify') {
        const src = spotifyEmbed(l.url)
        return src ? el('iframe', { class: 'spotify', src, title: l.label, allow: 'encrypted-media', loading: 'lazy', referrerpolicy: 'no-referrer' }) : null
      }
      if (l.embed === 'frame') {
        return el('iframe', { class: 'frame', src: l.url, title: l.label, loading: 'lazy', referrerpolicy: 'no-referrer' })
      }
      return null
    }))
  }

  return { node, refresh }
}

// Rules and zones

/** A dimension in words, from its id. */
function dimensionName (app, id) {
  const key = { 'minecraft:overworld': 'rules.overworld', 'minecraft:the_nether': 'rules.nether', 'minecraft:the_end': 'rules.end' }[id]
  return key ? app.t(key) : String(id ?? '').replace(/^minecraft:/, '').replace(/_/g, ' ')
}

/**
 * Every zone in force (1.8.0): its name, where it is, what it stops now, what it becomes once
 * unlocked, and when it unlocks in words, with a date and a live countdown when it has one; then
 * Homecoming and the decorating window the same way. Never where a zone's edges are.
 */
export function rules (app) {
  const body = el('div', {})
  const node = card('rules', app.t('rules.title'), body)
  const counters = []

  function when (m) {
    if (!m) return null
    if (!timed(m)) return el('span', { class: 'opens' }, say(app, m))
    const span = el('span', { class: 'opens count' }, say(app, m))
    counters.push({ span, m })
    return [span, ' ', el('time', { class: 'quiet', datetime: m.at }, say(app, m, { live: false }))]
  }

  /** Sooner first: counting down, then the rest. */
  function order (m) {
    if (!m) return Number.MAX_SAFE_INTEGER
    return timed(m) ? new Date(m.at).getTime() : Number.MAX_SAFE_INTEGER - 1
  }

  async function refresh () {
    const [s, l] = await Promise.all([
      get('/api/v1/season'),
      app.sees('links') ? get('/api/v1/links') : Promise.resolve({ status: 0 })
    ])
    if (s.status !== 200) return
    app.clock.sync(s.json.now)
    counters.length = 0
    const upcoming = s.json.upcoming ?? []
    const zones = [...(s.json.zones ?? [])].sort((a, b) => order(a.opens) - order(b.opens) || a.name.localeCompare(b.name))
    const homecoming = upcoming.find((m) => m.kind === 'homecoming')
    const decorating = upcoming.find((m) => m.kind === 'decorating')
    let homecomingLine = null
    if (s.json.homecomingAt) homecomingLine = app.t('rules.homecoming-came')
    else if (homecoming) homecomingLine = when(homecoming)
    else if (s.json.plannedHomecoming) homecomingLine = app.t('rules.homecoming-date', { date: date(s.json.plannedHomecoming) })
    const ruleLinks = l.status === 200 ? l.json.links.filter((x) => /rule/i.test(x.label)) : []
    replace(body,
      zones.length === 0
        ? empty(app.t('rules.none'))
        : el('ul', { class: 'zones' }, zones.map((z) => el('li', { class: 'zone', data: { mode: z.mode } },
          el('div', { class: 'zone-head' },
            el('span', { class: 'name' }, z.name),
            el('span', { class: `mode mode-${z.mode}` }, app.t(`zone.${z.mode}`)),
            z.dimension ? el('span', { class: 'badge' }, dimensionName(app, z.dimension)) : null),
          z.opens
            ? el('p', { class: 'zone-when' },
              when(z.opens),
              z.afterUnlock ? el('span', { class: 'quiet' }, ' · ', app.t(`rules.after-${z.afterUnlock}`)) : null)
            : null))),
      s.json.season === null
        ? null
        : el('dl', { class: 'season-rules' },
          homecomingLine ? [el('dt', {}, app.t('rules.homecoming')), el('dd', {}, homecomingLine)] : null,
          decorating ? [el('dt', {}, app.t('rules.decorating')), el('dd', {}, when(decorating))] : null),
      ruleLinks.map((x) => el('p', {}, el('a', { href: x.url, target: '_blank', rel: 'noopener noreferrer' }, icon('link'), x.label))))
  }

  return {
    node,
    refresh,
    tick () { for (const c of counters) c.span.textContent = say(app, c.m) },
    event (type) {
      if (['phase', 'homecoming', 'zone-open', 'countdown', 'decorating', 'dragon'].includes(type)) refresh()
    }
  }
}

// Shared waypoints

export function waypoints (app) {
  const body = el('div', {})
  const node = card('waypoints', app.t('waypoints.title'), body)

  async function refresh () {
    const r = await get('/api/v1/waypoints')
    if (r.status !== 200) return
    const all = r.json.waypoints
    if (all.length === 0) {
      replace(body, empty(app.t('waypoints.none')))
      return
    }
    const sets = new Map()
    for (const w of all) {
      if (!sets.has(w.set)) sets.set(w.set, [])
      sets.get(w.set).push(w)
    }
    replace(body, [...sets].map(([set, points]) => el('div', { class: 'set' },
      el('h3', {}, set),
      el('ul', {}, points.map((w) => el('li', {},
        el('span', { class: 'name' }, w.name), ' ',
        el('span', { class: 'at' }, `${w.x}, ${w.y}, ${w.z}`), ' ',
        el('span', { class: 'quiet' }, dimension(w.dimension)),
        w.dimension === 'minecraft:overworld'
          ? [' · ', el('span', { class: 'nether' }, app.t('waypoints.nether', { x: toNether(w.x), z: toNether(w.z) }))]
          : null,
        app.converter
          ? el('button', { type: 'button', class: 'small', data: { action: 'convert' }, on: { click: () => app.converter.fill(w) } }, app.t('waypoints.convert'))
          : null))))))
  }

  return { node, refresh }
}

// The coordinate converter

export function converter (app) {
  const field = (name) => el('input', { name, inputmode: 'numeric', autocomplete: 'off', 'aria-label': name.replace('-', ' ') })
  const ox = field('overworld-x')
  const oz = field('overworld-z')
  const nx = field('nether-x')
  const nz = field('nether-z')
  const pair = (fromX, fromZ, toX, toZ, convert) => () => {
    for (const [from, to] of [[fromX, toX], [fromZ, toZ]]) {
      const n = parseCoordinate(from.value)
      to.value = n === null ? '' : String(convert(n))
    }
  }
  ox.addEventListener('input', pair(ox, oz, nx, nz, toNether))
  oz.addEventListener('input', pair(ox, oz, nx, nz, toNether))
  nx.addEventListener('input', pair(nx, nz, ox, oz, toOverworld))
  nz.addEventListener('input', pair(nx, nz, ox, oz, toOverworld))
  const node = card('converter', app.t('converter.title'),
    el('div', { class: 'converter' },
      el('fieldset', {}, el('legend', {}, app.t('converter.overworld')), el('label', {}, 'X ', ox), el('label', {}, 'Z ', oz)),
      el('fieldset', {}, el('legend', {}, app.t('converter.nether')), el('label', {}, 'X ', nx), el('label', {}, 'Z ', nz))),
    el('p', { class: 'quiet' }, app.t('converter.note')))
  app.converter = {
    fill (w) {
      if (w.dimension === 'minecraft:the_nether') {
        nx.value = String(w.x)
        nz.value = String(w.z)
        pair(nx, nz, ox, oz, toOverworld)()
      } else {
        ox.value = String(w.x)
        oz.value = String(w.z)
        pair(ox, oz, nx, nz, toNether)()
      }
      node.scrollIntoView({ block: 'nearest' })
    }
  }
  return { node, async refresh () {} }
}

// Admin

export function serverHealth (app) {
  const body = el('dl', { class: 'health' })
  const ring = el('div', { class: 'health-ring' })
  const trend = el('div', { class: 'health-trend' })
  const node = card('server-health', app.t('health.title'), el('div', { class: 'health-body' }, ring, body), trend)
  async function refresh () {
    const r = await get('/api/v1/admin/health')
    if (r.status !== 200) return
    const h = r.json
    replace(ring, ringChart({ value: h.memory.used, max: h.memory.max, label: app.t('health.memory'), text: `${bytes(h.memory.used)} / ${bytes(h.memory.max)}`, series: 1 }))
    replace(body,
      el('dt', {}, app.t('health.tps')), el('dd', {}, h.tps.map((v) => v.toFixed(1)).join(' · ')),
      el('dt', {}, app.t('health.tick')), el('dd', {}, `${h.tickMs.toFixed(1)} ms`),
      el('dt', {}, app.t('health.memory')), el('dd', {}, `${bytes(h.memory.used)} / ${bytes(h.memory.max)}`))
    // TPS and tick time over the last day, from the history's samples (M10, R9).
    const past = h.history ?? []
    replace(trend, past.length < 2
      ? null
      : [sparklineChart({ values: past.map((p) => p.tps), label: app.t('health.tps-day'), show: (v) => v.toFixed(1), series: 4 }),
          sparklineChart({ values: past.map((p) => p.tickMs), label: app.t('health.tick-day'), show: (v) => `${v.toFixed(1)} ms`, series: 5 })])
  }
  return { node, refresh, every: 10 }
}

export function setupChecklist (app) {
  const body = scrolling(app.t('setup.title'))
  const node = card('setup-checklist', app.t('setup.title'), body)
  const mark = (state) => app.t(`setup.states.${state}`)
  async function refresh () {
    const r = await get('/api/v1/admin/setup')
    if (r.status !== 200) return
    const { setup, steps, checks } = r.json
    const open = checks.filter((c) => c.level !== 'pass')
    replace(body,
      el('p', { class: 'quiet' }, app.t(setup ? 'setup.going' : 'setup.finished')),
      setup
        ? el('ol', {}, steps.map((s) => el('li', {}, `${s.title}: `, el('span', { class: 'quiet' }, mark(s.state)))))
        : null,
      el('h3', {}, app.t('setup.checks')),
      open.length === 0
        ? empty(app.t('setup.clear'))
        : el('ul', {}, open.map((c) => el('li', {}, el('strong', {}, `${mark(c.level)}: `), c.text))))
  }
  return { node, refresh }
}

export function pendingPlayers (app) {
  const body = scrolling(app.t('pending.title'))
  const node = card('pending-players', app.t('pending.title'), body)
  async function refresh () {
    const r = await get('/api/v1/admin/pending')
    if (r.status !== 200) return
    const players = r.json.players
    replace(body, players.length === 0
      ? empty(app.t('pending.none'))
      : el('ul', {}, players.map((p) => el('li', {}, app.t('pending.line', { name: p.name, season: p.season })))))
  }
  return { node, refresh }
}

export function auditLog (app) {
  const list = el('ol', { class: 'audit' })
  const region = scrolling(app.t('audit.title'), list)
  const older = el('button', { type: 'button', class: ['quiet-button', 'older', 'more'], hidden: true }, app.t('audit.older'))
  // Filters (M10, R9): a kind and a player, which ask the API; a search of what's loaded.
  const kind = el('select', { name: 'kind', 'aria-label': app.t('audit.kind') }, el('option', { value: '' }, app.t('audit.any-kind')))
  const player = el('input', { name: 'player', type: 'search', placeholder: app.t('audit.player'), 'aria-label': app.t('audit.player'), autocomplete: 'off', maxlength: 36 })
  const search = el('input', { name: 'search', type: 'search', placeholder: app.t('audit.search'), 'aria-label': app.t('audit.search'), autocomplete: 'off' })
  const refused = el('p', { class: 'quiet small refused' })
  const node = card('audit-log', app.t('audit.title'), el('div', { class: 'audit-filters' }, kind, player, search), refused, region, older)
  // The newest page, refreshed; and older pages, loaded on asking and kept across refreshes.
  let newest = []
  let earlier = []
  let cursor = null
  const kinds = new Set()
  const key = (e) => `${e.time}|${e.actor}|${e.action}|${e.target}|${e.result}`

  function query (extra = '') {
    const q = new URLSearchParams()
    if (kind.value) q.set('kind', kind.value)
    if (player.value.trim()) q.set('player', player.value.trim())
    const text = q.toString()
    return text || extra ? `?${[text, extra].filter(Boolean).join('&')}` : ''
  }

  function draw () {
    const seen = new Set()
    const words = search.value.trim().toLowerCase()
    const all = [...newest].reverse().concat([...earlier].reverse())
      .filter((e) => !seen.has(key(e)) && seen.add(key(e)))
    const filtered = words ? all.filter((e) => `${e.actor} ${e.action} ${e.target} ${e.result}`.toLowerCase().includes(words)) : all
    // Every kind seen stays a choice.
    for (const e of all) {
      if (!kinds.has(e.action)) {
        kinds.add(e.action)
        kind.append(el('option', { value: e.action }, e.action))
      }
    }
    if (filtered.length === 0) {
      const filtering = kind.value || player.value.trim() || words
      replace(list, el('li', { class: 'empty' }, app.t(filtering ? 'audit.no-match' : 'audit.none')))
    } else {
      replace(list, filtered.map((e) => el('li', {},
        el('time', { datetime: e.time }, `${date(e.time)} ${time(e.time)}`), ' ',
        el('span', { class: 'actor' }, e.actor), ' ',
        el('span', { class: 'action' }, e.action), ' ',
        el('span', { class: 'target' }, e.target), ' ',
        el('span', { class: `result result-${e.result}` }, e.result))))
    }
    older.hidden = !cursor
  }

  async function refresh () {
    const [r, why] = await Promise.all([get(`/api/v1/admin/audit${query()}`), get('/api/v1/admin/refused')])
    if (r.status !== 200) return
    newest = r.json.entries
    if (earlier.length === 0) cursor = r.json.next ?? null
    draw()
    if (why.status === 200) {
      replace(refused, why.json.kinds.length === 0
        ? app.t('audit.refused-none')
        : [app.t('audit.refused'), ' ', why.json.kinds.slice(0, 6).map((k, i) => [i ? ' · ' : null, `${k.action} ${k.count}`])])
    }
  }

  /** A new kind or player starts again from the newest page. */
  function again () {
    newest = []
    earlier = []
    cursor = null
    refresh()
  }
  kind.addEventListener('change', again)
  player.addEventListener('keydown', (e) => { if (e.key === 'Enter') again() })
  player.addEventListener('search', again)
  search.addEventListener('input', draw)

  older.addEventListener('click', async () => {
    if (!cursor) return
    older.disabled = true
    const r = await get(`/api/v1/admin/audit${query(`limit=100&before=${encodeURIComponent(cursor)}`)}`)
    older.disabled = false
    if (r.status !== 200) return
    earlier = r.json.entries.concat(earlier)
    cursor = r.json.next ?? null
    draw()
  })

  return { node, refresh }
}
