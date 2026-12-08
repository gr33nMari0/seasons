// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The season picker on the dashboard (M13): choosing the next season's spawn together.
//   /pick            the player view: the map, what's at any spot, pins and votes, on any device
//   /screen/picker   the presenter view for a stream: large, dark, no controls, a QR code to join
//   /admin/picker    the moderator panel, kept on another screen or a phone
// Everything is computed by Seasons on the server; the seed never reaches this page.
//
// Maps: the dashboard's own map always works, with any map plugin or none. When the map the
// dashboard frames speaks the picker's bridge (bridge.mjs; Seasons' BlueMap addon does), the page
// offers it as the richer 3D map and switches to it, unless the player has already started on the
// dashboard's own. A framed map that never says hello is a map without the picker: it isn't shown.
import { get, send } from './api.mjs'
import { el, replace } from './dom.mjs'
import { countdown } from './format.mjs'
import { card, empty } from './live.mjs'
import { notifyButton } from './notify.mjs'
import { pickMap } from './pickmap.mjs'
import { qr } from './qr.mjs'
import { words } from './biomes.mjs'
import { allowedRequest, fromAddon, toAddon } from './bridge.mjs'

function originOf (url) {
  try {
    return new URL(url, location.href).origin
  } catch {
    return ''
  }
}

/** The state shared by a page: the picker, the survey, and keeping them fresh. */
function picking (app, onChange) {
  const s = { view: null, survey: null, surveyed: false }
  async function refresh () {
    const r = await get('/api/v1/picker')
    s.view = r.status === 200 ? r.json : { open: false, denied: r.status }
    if (s.view.open && !s.surveyed) {
      s.surveyed = true
      const b = await get('/api/v1/picker/biomes')
      s.survey = b.status === 200 ? b.json : null
      if (!s.survey) s.surveyed = false
    }
    onChange(s)
  }
  return { s, refresh }
}

function pinName (pin) {
  return pin.name || `${pin.x}, ${pin.z}`
}

function verdictLines (app, v) {
  const lines = []
  if (v.biome) lines.push(app.t('picker.biome', { biome: words(v.biome) }))
  if (v.stronghold !== undefined) lines.push(app.t('picker.stronghold', { distance: v.stronghold.toLocaleString('en') }))
  if (v.nearestSeason !== undefined) lines.push(app.t('picker.nearest', { season: v.nearestSeason, distance: v.nearestDistance.toLocaleString('en') }))
  lines.push(app.t('picker.origin', { distance: v.fromOrigin.toLocaleString('en') }))
  return lines
}

function verdictNode (app, v) {
  return el('div', { class: ['verdict', v.good ? 'verdict-good' : 'verdict-warn'], data: { verdict: v.good ? 'good' : 'warn' } },
    el('strong', {}, v.good ? '✓ ' : '⚠ ', v.headline),
    el('p', { class: 'quiet small' }, app.t('picker.at', { x: v.x, z: v.z })),
    el('ul', {}, verdictLines(app, v).map((l) => el('li', {}, l))),
    v.warnings.length > 1 ? el('ul', { class: 'warnings' }, v.warnings.slice(1).map((w) => el('li', {}, '⚠ ', w))) : null)
}

/** How long a framed map has to say hello before the page decides it has no picker. */
const HELLO_WAIT_MS = 45_000

/**
 * The richer map, when the dashboard frames a map that speaks the picker's bridge: BlueMap with
 * Seasons' addon, which draws the picker in 3D. It loads out of sight; `onReady` is called when its
 * addon says hello, and `onAbsent` if it never does, after which the frame is gone. This page
 * answers the addon's requests with this viewer's login, for the picker's own paths only.
 */
function richMap (app, { onClick = () => {}, onReady = () => {}, onAbsent = () => {}, mode = 'player' } = {}) {
  const m = app.config.map
  if (!m || m.framing === 'blocked' || m.framing === 'unreachable') return null
  const origin = originOf(m.url)
  if (!origin) return null
  const frame = el('iframe', { class: ['pickmap-frame', 'waiting'], src: m.url, title: m.label || app.t('map.title'), referrerpolicy: 'no-referrer', allow: 'fullscreen', tabindex: '-1', 'aria-hidden': 'true' })
  let ready = false
  const post = (type, data) => { if (frame.contentWindow) frame.contentWindow.postMessage(toAddon(type, data), origin) }
  const listener = async (event) => {
    if (!fromAddon(event, frame, origin)) return
    const msg = event.data
    if (msg.type === 'hello') {
      const first = !ready
      ready = true
      const v = app.viewer()
      post('welcome', { mode, viewer: { kind: v.kind, name: v.name ?? null } })
      if (first) onReady()
    } else if (msg.type === 'request' && Number.isInteger(msg.id)) {
      if (!allowedRequest(msg.method, msg.path)) {
        post('response', { id: msg.id, status: 403, json: { error: 'not-allowed' } })
        return
      }
      const r = msg.method === 'GET' ? await get(msg.path) : await send(msg.path, msg.body ?? {}, app.viewer().csrf)
      post('response', { id: msg.id, status: r.status, json: r.json })
    } else if (msg.type === 'click' && Number.isFinite(msg.x) && Number.isFinite(msg.z)) {
      onClick(Math.floor(msg.x), Math.floor(msg.z))
    }
  }
  window.addEventListener('message', listener)
  const stop = () => window.removeEventListener('message', listener)
  setTimeout(() => {
    if (ready) return
    stop()
    frame.remove()
    onAbsent()
  }, HELLO_WAIT_MS)
  return {
    node: frame,
    ready: () => ready,
    /** Shows the richer map in place of the dashboard's own, or hides it again, kept loaded. */
    shown (on) {
      frame.classList.toggle('waiting', !on)
      if (on) { frame.removeAttribute('tabindex'); frame.removeAttribute('aria-hidden') } else { frame.setAttribute('tabindex', '-1'); frame.setAttribute('aria-hidden', 'true') }
    },
    fly: (x, z, distance) => post('fly', { x, z, distance }),
    view: (view) => post('view', { view }),
    focus: (pin) => post('focus', { pin }),
    changed: () => post('changed', {}),
    stop
  }
}

/** The player view: /pick. */
export function pickPage (app) {
  const status = el('p', { class: 'picker-status', role: 'status' })
  const said = el('p', { class: 'quiet small', role: 'status', 'aria-live': 'polite' })
  const here = el('div', { class: 'picker-here' }, el('p', { class: 'quiet' }, app.t('picker.tap')))
  const pins = el('div', { class: 'picker-pins' })
  const legend = el('ul', { class: 'picker-legend' },
    ['good', 'near', 'red', 'far'].map((k) => el('li', { class: `legend-${k}` }, el('span', { class: 'swatch' }), app.t(`picker.legend.${k}`))),
    el('li', { class: 'legend-stronghold' }, el('span', { class: 'swatch' }), app.t('picker.legend.stronghold')))
  const typed = el('form', { class: 'picker-typed' },
    el('label', {}, 'x ', el('input', { name: 'x', inputmode: 'numeric', size: '7', required: true })),
    el('label', {}, 'z ', el('input', { name: 'z', inputmode: 'numeric', size: '7', required: true })),
    el('button', { type: 'submit', class: 'button small' }, app.t('picker.check')))
  let chosen = null
  let ranking = []
  // The player started on the dashboard's own map: the richer one is offered, not switched to.
  let started = false
  const map = pickMap(app, { onTap: (x, z) => { started = true; ask(x, z) }, onLongPress: (x, z) => { ask(x, z).then(() => pinAt(x, z, '')) } })
  const mapSwitch = el('button', { type: 'button', class: 'button small', hidden: true, 'aria-pressed': 'false', data: { action: 'bluemap' } }, app.t('picker.bluemap'))
  const showRich = (on) => {
    mapSwitch.setAttribute('aria-pressed', String(on))
    map.node.hidden = on
    frame.shown(on)
    if (!on) map.redraw()
  }
  const frame = richMap(app, {
    onClick: (x, z) => map.mark(x, z),
    onReady: () => { mapSwitch.hidden = false; if (!started) showRich(true) },
    onAbsent: () => mapSwitch.remove()
  })
  const mapBox = el('div', { class: 'picker-map' }, map.node, frame ? frame.node : null)
  mapSwitch.addEventListener('click', () => showRich(mapSwitch.getAttribute('aria-pressed') !== 'true'))
  typed.addEventListener('submit', () => { started = true })
  const node = el('section', { class: ['widget', 'widget-picker-page'], data: { widget: 'pick' } },
    el('h2', {}, app.t('picker.title')),
    status,
    el('div', { class: 'picker-layout' },
      el('div', { class: 'picker-main' }, mapBox, el('div', { class: 'picker-maptools' }, mapSwitch, legend), typed),
      el('div', { class: 'picker-side' }, here, said, pins, notifyButton(app))))

  typed.addEventListener('submit', (e) => {
    e.preventDefault()
    const x = Number.parseInt(typed.elements.x.value, 10)
    const z = Number.parseInt(typed.elements.z.value, 10)
    if (Number.isFinite(x) && Number.isFinite(z)) {
      map.mark(x, z)
      map.show(x, z)
      ask(x, z)
    }
  })

  const { s, refresh } = picking(app, draw)

  async function ask (x, z) {
    const r = await get(`/api/v1/picker/verdict?x=${x}&z=${z}`)
    if (r.status !== 200) {
      replace(here, el('p', { class: 'quiet' }, app.t('picker.no-verdict')))
      return
    }
    const v = r.json
    chosen = v
    const name = el('input', { name: 'name', maxlength: '32', placeholder: app.t('picker.name-placeholder'), 'aria-label': app.t('picker.name') })
    const you = s.view?.you
    const canPin = s.view?.open && s.view.pinning && you?.mayTakePart && you.pinsLeft > 0
    replace(here, verdictNode(app, v),
      canPin
        ? el('form', { class: 'picker-pin', on: { submit: (e) => { e.preventDefault(); pinAt(v.x, v.z, name.value) } } },
          name, el('button', { type: 'submit', class: 'button', data: { action: 'pin' } }, app.t('picker.pin-here')))
        : el('p', { class: 'quiet small' }, you?.pinsLeft === 0 ? app.t('picker.no-pins-left') : s.view?.pinning === false ? app.t('picker.pinning-shut') : ''))
  }

  async function pinAt (x, z, name) {
    const r = await send('/api/v1/picker/pins', { x, z, name }, app.viewer().csrf)
    said.textContent = r.json?.message ?? app.t('picker.failed')
    await refresh()
  }

  async function vote (choices) {
    const r = await send('/api/v1/picker/ballot', { choices }, app.viewer().csrf)
    said.textContent = r.json?.message ?? app.t('picker.failed')
    await refresh()
  }

  async function unpin (id) {
    const r = await send(`/api/v1/picker/pins/${id}/remove`, {}, app.viewer().csrf)
    said.textContent = r.json?.message ?? app.t('picker.failed')
    await refresh()
  }

  function draw () {
    const v = s.view
    if (!v || !v.open) {
      replace(status, v?.denied === 401 ? app.t('picker.login') : app.t('picker.closed'))
      replace(pins, empty(app.t('picker.none')))
      return
    }
    map.setData(v)
    map.setSurvey(s.survey)
    const round = v.round
    const open = round && !round.closed
    replace(status,
      app.t('picker.for', { season: v.season }), ' ',
      open
        ? app.t('picker.round-open', { round: round.number, left: round.endsAt ? countdown(Date.parse(round.endsAt) - app.clock.now()) : app.t('picker.untimed') })
        : v.pinning ? app.t('picker.pinning-open') : app.t('picker.pinning-shut'),
      v.winner ? ` ${app.t('picker.winner', { name: pinName(v.pins.find((p) => p.id === v.winner) ?? { name: v.winner }) })}` : '')
    const ranked = open && round.method === 'ranked'
    const ballot = v.you?.ballot ?? []
    if (!ranked) ranking = []
    else if (ranking.length === 0) ranking = [...ballot]
    replace(pins, v.pins.length === 0 ? empty(app.t('picker.no-pins')) : v.pins.map((p) => {
      const onBallot = open && round.candidates.includes(p.id)
      const mine = p.owner?.uuid === app.viewer().uuid
      const place = ranking.indexOf(p.id)
      return el('article', { class: ['picker-pin-card', p.verdict.good ? 'good' : 'warn'], data: { pin: p.id } },
        el('h3', {}, el('span', { class: 'pin-id' }, p.id), ' ', pinName(p), p.suggested ? el('span', { class: 'badge' }, app.t('picker.suggested')) : null),
        el('p', { class: 'small' }, p.verdict.good ? '✓ ' : '⚠ ', p.verdict.headline),
        el('p', { class: 'quiet small' },
          p.owner ? app.t('picker.by', { name: p.owner.name }) : '', ' ',
          app.t('picker.votes', { count: p.votes }), ' ',
          p.preview !== 'none' ? app.t(`picker.preview.${p.preview}`, { done: p.previewDone, total: p.previewTotal }) : ''),
        el('div', { class: 'actions' },
          el('button', { type: 'button', class: 'button small', data: { action: 'show' }, on: { click: () => { map.select(p.id); map.show(p.x, p.z); if (frame) frame.fly(p.x, p.z, 400); ask(p.x, p.z) } } }, app.t('picker.show')),
          onBallot && !ranked && v.you?.mayTakePart
            ? el('button', { type: 'button', class: 'button small', 'aria-pressed': String(ballot.includes(p.id)), data: { action: 'vote' }, on: { click: () => vote([p.id]) } }, app.t(ballot.includes(p.id) ? 'picker.your-vote' : 'picker.vote'))
            : null,
          onBallot && ranked && v.you?.mayTakePart
            ? el('button', { type: 'button', class: 'button small', data: { action: 'rank' }, on: { click: () => { ranking = place >= 0 ? ranking.filter((id) => id !== p.id) : [...ranking, p.id]; draw() } } }, place >= 0 ? app.t('picker.ranked', { place: place + 1 }) : app.t('picker.rank'))
            : null,
          mine && !onBallot ? el('button', { type: 'button', class: 'quiet-button', data: { action: 'unpin' }, on: { click: () => unpin(p.id) } }, app.t('picker.unpin')) : null))
    }),
    ranked && ranking.length > 0
      ? el('button', { type: 'button', class: 'button', data: { action: 'cast-ranked' }, on: { click: () => vote(ranking) } }, app.t('picker.cast-ranked', { pins: ranking.join(', ') }))
      : null)
    if (chosen) map.mark(chosen.x, chosen.z)
  }

  return {
    node,
    refresh,
    tick () {
      if (s.view?.round && !s.view.round.closed && s.view.round.endsAt) draw()
    },
    event (type) {
      if (['picker-open', 'pin', 'picker', 'vote', 'vote-closed'].includes(type)) {
        refresh()
        if (frame) frame.changed()
      }
    }
  }
}

/** The presenter view: /screen/picker. Large, dark, and nothing private, for a stream. */
export function presenterPage (app) {
  const link = `${location.origin}/pick`
  const code = qrNode(link)
  const timer = el('div', { class: 'presenter-timer', role: 'timer' })
  const board = el('ol', { class: 'presenter-board' })
  const voters = el('p', { class: 'presenter-voters' })
  const heading = el('h2', { class: 'presenter-title' }, app.t('picker.title'))
  const map = pickMap(app, { large: true })
  let lastView = 'flat'
  // 3D only once the framed map's addon is there; until then, and without one, the flat map.
  const showView = () => {
    const rich = lastView === 'perspective' && frame?.ready()
    map.node.hidden = Boolean(rich)
    if (frame) frame.shown(Boolean(rich))
    if (!rich) map.redraw()
    if (frame?.ready()) frame.view(lastView)
  }
  const frame = richMap(app, { mode: 'presenter', onReady: showView })
  const mapBox = el('div', { class: 'presenter-map' }, map.node, frame ? frame.node : null)
  const node = el('section', { class: ['widget', 'widget-presenter'], data: { widget: 'presenter' } },
    heading,
    el('div', { class: 'presenter-layout' },
      mapBox,
      el('div', { class: 'presenter-side' },
        timer,
        board,
        voters,
        el('div', { class: 'presenter-join' }, code, el('p', {}, app.t('picker.join')), el('p', { class: 'presenter-link' }, link.replace(/^https?:\/\//, ''))))))
  const { s, refresh } = picking(app, draw)
  let turn = 0

  function draw () {
    const v = s.view
    if (!v || !v.open) {
      replace(board, el('li', { class: 'empty' }, app.t('picker.closed')))
      replace(timer)
      replace(voters)
      return
    }
    heading.textContent = app.t('picker.presenter-title', { season: v.season })
    map.setData(v)
    map.setSurvey(s.survey)
    const round = v.round
    const counts = round?.counts ?? {}
    const sorted = [...v.pins].sort((a, b) => (counts[b.id] ?? 0) - (counts[a.id] ?? 0))
    const most = Math.max(1, ...sorted.map((p) => counts[p.id] ?? 0))
    replace(board, sorted.map((p) => el('li', { class: ['presenter-pin', v.winner === p.id ? 'winner' : null], data: { pin: p.id } },
      el('span', { class: 'presenter-name' }, `${p.id} ${pinName(p)}`),
      el('span', { class: 'presenter-verdict' }, p.verdict.good ? '✓' : '⚠', ' ', p.verdict.headline),
      el('span', { class: 'vote-bar' }, el('span', { class: 'vote-fill', data: { share: Math.round(((counts[p.id] ?? 0) / most) * 10) } })),
      el('span', { class: 'presenter-count' }, String(counts[p.id] ?? 0)))))
    replace(voters, round ? app.t('picker.voting', { names: round.voters.join(', ') || '—' }) : '')
    tick()
    if (v.presenterView !== lastView) {
      lastView = v.presenterView
      showView()
    }
  }

  function tick () {
    const round = s.view?.round
    if (!round || round.closed) {
      replace(timer, s.view?.winner ? app.t('picker.winner-big') : app.t('picker.pin-now'))
      return
    }
    replace(timer, round.endsAt ? countdown(Date.parse(round.endsAt) - app.clock.now()) : app.t('picker.voting-now'))
  }

  // A slow fly-over: the focused pin, or each pin in turn.
  setInterval(() => {
    const v = s.view
    if (!v?.open || v.pins.length === 0 || !node.isConnected) return
    const pin = v.focus ? v.pins.find((p) => p.id === v.focus) : v.pins[turn++ % v.pins.length]
    if (!pin) return
    map.select(pin.id)
    map.show(pin.x, pin.z)
    if (frame) { frame.focus(pin.id); frame.fly(pin.x, pin.z, 300) }
  }, 12_000)

  return {
    node,
    refresh,
    tick,
    event (type) {
      if (['picker-open', 'pin', 'picker', 'vote', 'vote-closed'].includes(type)) {
        refresh()
        if (frame) frame.changed()
      }
    }
  }
}

/** A QR code as an SVG of squares, its colours from the stylesheet. */
export function qrNode (text) {
  const NS = 'http://www.w3.org/2000/svg'
  const grid = qr(text)
  const size = grid.length + 8
  const svg = document.createElementNS(NS, 'svg')
  svg.setAttribute('viewBox', `0 0 ${size} ${size}`)
  svg.setAttribute('class', 'qr')
  svg.setAttribute('role', 'img')
  svg.setAttribute('aria-label', text)
  const back = document.createElementNS(NS, 'rect')
  back.setAttribute('class', 'qr-light')
  back.setAttribute('width', String(size))
  back.setAttribute('height', String(size))
  svg.append(back)
  const path = document.createElementNS(NS, 'path')
  let d = ''
  grid.forEach((row, y) => row.forEach((dark, x) => { if (dark) d += `M${x + 4} ${y + 4}h1v1h-1z` }))
  path.setAttribute('d', d)
  path.setAttribute('class', 'qr-dark')
  svg.append(path)
  return svg
}

/** The moderator panel: /admin/picker. */
export function moderatorPage (app) {
  const said = el('pre', { class: 'moderator-said', role: 'status', 'aria-live': 'polite' })
  const summary = el('div', { class: 'moderator-summary' })
  const pins = el('div', { class: 'moderator-pins' })
  const field = (name, label, attrs = {}) => el('label', {}, label, ' ', el('input', { name, ...attrs }))
  async function act (action, args = []) {
    const r = await send('/api/v1/admin/picker', { action, args: args.map(String) }, app.viewer().csrf)
    said.textContent = r.json?.message ?? app.t('picker.failed')
    await refresh()
  }
  const form = (fields, label, run) => {
    const f = el('form', { class: 'moderator-form' }, fields, el('button', { type: 'submit', class: 'button small' }, label))
    f.addEventListener('submit', (e) => { e.preventDefault(); run(f.elements) })
    return f
  }
  const button = (label, action, args) => el('button', { type: 'button', class: 'button small', data: { action }, on: { click: () => act(action, args ? args() : []) } }, label)
  const controls = el('div', { class: 'moderator-controls' },
    el('h3', {}, app.t('moderator.picker')),
    el('div', { class: 'actions' },
      form(field('budget', app.t('moderator.budget'), { inputmode: 'numeric', size: '6' }), app.t('moderator.open'), (f) => act('open', f.budget.value ? ['--budget', f.budget.value] : [])),
      button(app.t('moderator.close'), 'close'),
      button(app.t('moderator.pinning-on'), 'pinning', () => ['on']),
      button(app.t('moderator.pinning-off'), 'pinning', () => ['off'])),
    el('h3', {}, app.t('moderator.rounds')),
    form([
      el('label', {}, app.t('moderator.kind'), ' ', el('select', { name: 'kind' }, ['single', 'shortlist', 'final'].map((k) => el('option', { value: k }, app.t(`moderator.kind-${k}`))))),
      el('label', {}, el('input', { type: 'checkbox', name: 'ranked' }), ' ', app.t('moderator.ranked')),
      field('time', app.t('moderator.time'), { size: '5', placeholder: '10m' }),
      field('through', app.t('moderator.through'), { size: '3', inputmode: 'numeric' }),
      el('label', {}, el('input', { type: 'checkbox', name: 'anyway' }), ' ', app.t('moderator.anyway'))
    ], app.t('moderator.start'), (f) => {
      const args = [f.kind.value]
      if (f.ranked.checked) args.push('--ranked')
      if (f.time.value) args.push('--time', f.time.value)
      if (f.through.value) args.push('--through', f.through.value)
      if (f.anyway.checked) args.push('--anyway')
      act('start', [args.join(' ')])
    }),
    el('div', { class: 'actions' },
      form(field('time', app.t('moderator.extend-by'), { size: '5', placeholder: '5m' }), app.t('moderator.extend'), (f) => act('extend', [f.time.value])),
      button(app.t('moderator.end'), 'end')),
    el('h3', {}, app.t('moderator.suggestions')),
    el('div', { class: 'actions' },
      button(app.t('moderator.suggest'), 'suggest'),
      button(app.t('moderator.prepare'), 'prepare'),
      button(app.t('moderator.prepare-confirm'), 'prepare-confirm'),
      form(field('chunks', app.t('moderator.budget'), { size: '6', inputmode: 'numeric' }), app.t('moderator.set-budget'), (f) => act('budget', [f.chunks.value]))),
    el('h3', {}, app.t('moderator.presenter')),
    el('div', { class: 'actions' },
      button(app.t('moderator.flat'), 'present', () => ['flat']),
      button(app.t('moderator.perspective'), 'present', () => ['perspective']),
      button(app.t('moderator.follow-all'), 'focus', () => ['none'])),
    el('p', { class: 'quiet small' }, app.t('moderator.accept-in-game')))
  const node = el('section', { class: ['widget', 'widget-moderator'], data: { widget: 'moderator' } },
    el('h2', {}, app.t('moderator.title')), summary, said, controls, pins)
  const { s, refresh } = picking(app, draw)

  function draw () {
    const v = s.view
    if (!app.viewer().moderator) {
      replace(summary, app.t('moderator.not-allowed'))
      return
    }
    if (!v?.open) {
      replace(summary, app.t('picker.closed'))
      replace(pins)
      return
    }
    replace(summary,
      el('p', {}, app.t('moderator.summary', { season: v.season, pins: v.pins.length, used: v.previews.used, budget: v.previews.budget })),
      v.round ? el('p', {}, app.t('moderator.round', { round: v.round.number, kind: v.round.kind, ballots: v.round.voters.length, state: app.t(v.round.closed ? 'moderator.closed' : 'moderator.open-now') })) : null,
      v.round?.tie ? el('p', { class: 'warning' }, app.t('moderator.tie')) : null)
    replace(pins, el('table', { class: 'moderator-table' },
      el('thead', {}, el('tr', {}, ['pin', 'name', 'verdict', 'votes', 'preview', 'actions'].map((h) => el('th', { scope: 'col' }, app.t(`moderator.col-${h}`))))),
      el('tbody', {}, v.pins.map((p) => el('tr', { data: { pin: p.id } },
        el('td', {}, p.id),
        el('td', {}, pinName(p), p.owner ? el('span', { class: 'quiet small' }, ` · ${p.owner.name}`) : null),
        el('td', {}, p.verdict.good ? '✓ ' : '⚠ ', p.verdict.headline, p.bypass ? el('span', { class: 'quiet small' }, ` · ${app.t('moderator.bypassed', { reason: p.bypass })}`) : null,
          p.verdict.notes.length ? el('span', { class: 'quiet small' }, ` · ${p.verdict.notes.join(' · ')}`) : null),
        el('td', {}, String(p.votes)),
        el('td', {}, p.preview !== 'none' ? app.t(`picker.preview.${p.preview}`, { done: p.previewDone, total: p.previewTotal }) : '—'),
        el('td', { class: 'actions' },
          button(app.t('moderator.focus'), 'focus', () => [p.id]),
          button(app.t('moderator.winner'), 'winner', () => [p.id]),
          v.round?.tie ? button(app.t('moderator.tie-break'), 'tie', () => [p.id]) : null,
          form(field('name', app.t('moderator.rename'), { size: '10', maxlength: '32' }), app.t('moderator.rename'), (f) => act('rename', [p.id, f.name.value])),
          form(field('into', app.t('moderator.merge-into'), { size: '4' }), app.t('moderator.merge'), (f) => act('merge', [p.id, f.into.value])),
          form(field('reason', app.t('moderator.reason'), { size: '12' }), app.t('moderator.bypass'), (f) => act('bypass', [p.id, f.reason.value])),
          form(field('count', app.t('moderator.tally'), { size: '3', inputmode: 'numeric' }), app.t('moderator.add-votes'), (f) => act('tally', [p.id, f.count.value])),
          p.suggested ? button(app.t('moderator.drop'), 'drop', () => [p.id]) : button(app.t('moderator.remove'), 'remove', () => [p.id])))))))
  }

  return {
    node,
    refresh,
    event (type) {
      if (['picker-open', 'pin', 'picker', 'vote', 'vote-closed'].includes(type)) refresh()
    }
  }
}

/** The home card: the picker is open, with a way in. */
export function pickerCard (app) {
  const body = el('div', {})
  const node = card('picker', app.t('picker.title'), body)
  return {
    node,
    async refresh () {
      const r = await get('/api/v1/picker')
      const v = r.status === 200 ? r.json : null
      replace(body, v?.open
        ? [el('p', {}, app.t('picker.card-open', { season: v.season, pins: v.pins.length })),
            el('a', { class: 'button', href: '/pick', data: { internal: true } }, app.t('picker.join-button'))]
        : el('p', { class: 'empty' }, app.t('picker.closed')))
    },
    event (type) {
      if (['picker-open', 'pin', 'picker'].includes(type)) this.refresh()
    }
  }
}
