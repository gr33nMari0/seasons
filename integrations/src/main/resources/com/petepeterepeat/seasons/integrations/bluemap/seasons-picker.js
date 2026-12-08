// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The Seasons season picker, inside BlueMap (M13). Seasons writes this file into BlueMap's web app
// and registers it, so it runs in BlueMap's own page, with BlueMap's own map and camera.
//
// It draws the picker in BlueMap's scene, in block coordinates, so everything scales with the map
// in the flat view, in 3D and in free flight: the coarse biome map, the land's kinds (past seasons'
// land in red, good land in green), past seasons' land and the zones as outlines, the ring good
// land lies in, the strongholds and every pin. A pin is a button anchored in the world: click it
// to see it, vote for it or fly to it. Click anywhere, on generated land or not, to ask what's
// there; the answer is a card at that spot, with Pin here. A side panel (a sheet on a phone) holds
// the round, its countdown, the pins and your ballot, the layers, and flat, 3D or free flight.
//
// Everything comes from the Seasons dashboard's API, computed on the server: no seed is ever here.
// Two ways to reach it:
//   framed by the dashboard (its /pick or /screen/picker page), this page asks the dashboard, which
//   holds the login, through postMessage, to and from the dashboard's own address only;
//   opened on its own, it logs in with the same /web link code and keeps a token that may use the
//   picker and votes and nothing else, sent in a header to the dashboard's address only.
//
// Messages with the dashboard: { source, version: 2, type, ... }
//   to the dashboard ('seasons-bluemap'):  hello · request { id, method, path, body } · click { x, z }
//                                           · camera { x, z, distance, view }
//   from the dashboard ('seasons-dashboard'): welcome { mode: 'player'|'presenter', viewer }
//                                           · response { id, status, json } · changed · fly { x, z, distance? }
//                                           · view { view: 'flat'|'perspective'|'free' } · focus { pin }
(function () {
  'use strict'
  var ORIGIN = '__SEASONS_DASHBOARD_ORIGIN__'
  var VERSION = 2
  var TOKEN_KEY = 'seasons-picker-token'
  var GROUND = 64

  // The design's colours (design/tokens.css, dark theme), so the picker on BlueMap matches the
  // dashboard. AddonTest checks each value against the tokens.
  var COLOURS = {
    danger: '#e46a62',
    warning: '#f08a24',
    success: '#6fbf4c',
    muted: '#a9b0bf',
    info: '#3fc6c6',
    accent: '#e6b422',
    'biome-snowy': '#dfe9f2',
    'biome-cold': '#7fb0e0',
    'biome-temperate': '#6fbf4c',
    'biome-warm': '#e6b422',
    'biome-ocean': '#3fc6c6',
    'biome-cave': '#a9b0bf',
    'biome-nether': '#e46a62',
    'biome-end': '#c9a6f0',
    'biome-other': '#c9ced8'
  }
  var KINDS = { red: 'danger', near: 'warning', far: 'muted', good: 'success' }

  // Each vanilla biome's climate group, as the dashboard's biomes.mjs has them.
  var GROUPS = {
    snowy: ['snowy_plains', 'ice_spikes', 'snowy_taiga', 'snowy_beach', 'grove', 'snowy_slopes', 'jagged_peaks', 'frozen_peaks', 'frozen_river'],
    cold: ['windswept_hills', 'windswept_gravelly_hills', 'windswept_forest', 'taiga', 'old_growth_pine_taiga', 'old_growth_spruce_taiga', 'stony_shore', 'stony_peaks'],
    temperate: ['plains', 'sunflower_plains', 'forest', 'flower_forest', 'birch_forest', 'old_growth_birch_forest', 'dark_forest', 'pale_garden', 'swamp', 'mangrove_swamp', 'river', 'beach', 'mushroom_fields', 'meadow', 'cherry_grove'],
    warm: ['desert', 'savanna', 'savanna_plateau', 'windswept_savanna', 'jungle', 'sparse_jungle', 'bamboo_jungle', 'badlands', 'eroded_badlands', 'wooded_badlands'],
    ocean: ['ocean', 'deep_ocean', 'warm_ocean', 'lukewarm_ocean', 'deep_lukewarm_ocean', 'cold_ocean', 'deep_cold_ocean', 'frozen_ocean', 'deep_frozen_ocean'],
    cave: ['dripstone_caves', 'lush_caves', 'deep_dark']
  }
  var GROUP_OF = {}
  Object.keys(GROUPS).forEach(function (g) { GROUPS[g].forEach(function (id) { GROUP_OF['minecraft:' + id] = g }) })

  // Pure helpers, which AddonTest and the dashboard's tests run without a browser.

  function biomeGroup (id) { return GROUP_OF[id] || 'other' }

  function words (id) {
    var bare = String(id).slice(String(id).indexOf(':') + 1)
    return bare.split('_').filter(Boolean).map(function (w) { return w.charAt(0).toUpperCase() + w.slice(1) }).join(' ')
  }

  function blocks (n) { return Number(n).toLocaleString('en-US') }

  function votesText (n) { return n === 1 ? '1 vote' : blocks(n) + ' votes' }

  function countdown (ms) {
    var s = Math.max(0, Math.floor(ms / 1000))
    var m = Math.floor(s / 60)
    if (m >= 60) return Math.floor(m / 60) + 'h ' + (m % 60) + 'm'
    if (m > 0) return m + 'm ' + String(s % 60).padStart(2, '0') + 's'
    return s + 's'
  }

  function decodeRow (runs) {
    var out = []
    for (var i = 0; i + 1 < runs.length; i += 2) for (var k = 0; k < runs[i + 1]; k++) out.push(runs[i])
    return out
  }

  /** Where a click on the map points: the land it hit, else where its ray meets the ground. */
  function groundPoint (detail) {
    var hit = detail.hiresHit || (detail.lowresHits || []).find(Boolean)
    if (hit && hit.point) return { x: Math.floor(hit.point.x), z: Math.floor(hit.point.z), generated: true }
    var ray = detail.ray
    if (!ray || !ray.direction || Math.abs(ray.direction.y) < 1e-6) return null
    var t = (GROUND - ray.origin.y) / ray.direction.y
    if (!(t > 0)) return null
    return { x: Math.floor(ray.origin.x + ray.direction.x * t), z: Math.floor(ray.origin.z + ray.direction.z * t), generated: false }
  }

  /** Whether a message is one the dashboard sent, from its own address, to this frame. */
  function fromDashboard (event, origin) {
    var m = event.data
    return Boolean(origin && event.origin === origin && event.source === window.parent &&
      m && m.source === 'seasons-dashboard' && m.version === VERSION)
  }

  var helpers = { votesText: votesText, biomeGroup: biomeGroup, words: words, blocks: blocks, countdown: countdown, decodeRow: decodeRow, groundPoint: groundPoint, fromDashboard: fromDashboard, VERSION: VERSION, COLOURS: COLOURS }
  window.SeasonsPickerAddon = helpers

  if (!ORIGIN || typeof document === 'undefined' || window.__seasonsPickerTest) return

  // ---- Talking to the dashboard ----

  var framed = window.parent !== window
  var transport = { mode: 'none', viewer: null, presenter: false }
  var pending = {}
  var nextId = 1
  var listeners = []

  function post (type, data) {
    var m = { source: 'seasons-bluemap', version: VERSION, type: type }
    for (var k in data) m[k] = data[k]
    window.parent.postMessage(m, ORIGIN)
  }

  window.addEventListener('message', function (event) {
    if (!fromDashboard(event, ORIGIN)) return
    var m = event.data
    if (m.type === 'welcome') {
      transport.mode = 'bridge'
      transport.viewer = m.viewer || null
      transport.presenter = m.mode === 'presenter'
      listeners.forEach(function (fn) { fn('welcome') })
    } else if (m.type === 'response' && pending[m.id]) {
      pending[m.id]({ status: m.status, json: m.json })
      delete pending[m.id]
    } else if (m.type === 'changed') {
      listeners.forEach(function (fn) { fn('changed') })
    } else if (m.type === 'fly' && isFinite(m.x) && isFinite(m.z)) {
      fly(Number(m.x), Number(m.z), isFinite(m.distance) ? Number(m.distance) : null)
    } else if (m.type === 'view') {
      setView(m.view)
    } else if (m.type === 'focus') {
      ui.focus = m.pin || null
      draw()
    }
  })

  function token () {
    try { return localStorage.getItem(TOKEN_KEY) || '' } catch (e) { return '' }
  }
  function setToken (value) {
    try { if (value) localStorage.setItem(TOKEN_KEY, value); else localStorage.removeItem(TOKEN_KEY) } catch (e) {}
  }

  /** A request to the dashboard's API: through the dashboard when framed, else with the token. */
  function api (method, path, body) {
    if (transport.mode === 'bridge') {
      return new Promise(function (resolve) {
        var id = nextId++
        pending[id] = resolve
        post('request', { id: id, method: method, path: path, body: body === undefined ? null : body })
        setTimeout(function () { if (pending[id]) { delete pending[id]; resolve({ status: 0, json: null }) } }, 15000)
      })
    }
    var headers = { Accept: 'application/json' }
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    var t = token()
    if (t) headers.Authorization = 'Bearer ' + t
    return fetch(ORIGIN + path, { method: method, headers: headers, body: body === undefined ? undefined : JSON.stringify(body), mode: 'cors', credentials: 'omit' })
      .then(function (res) {
        return res.json().catch(function () { return null }).then(function (json) {
          if (res.status === 401 && t) setToken('')
          return { status: res.status, json: json }
        })
      })
      .catch(function () { return { status: 0, json: null } })
  }

  // ---- State ----

  var ui = {
    status: null, // { open, season } for anyone
    view: null, // the picker, logged in
    survey: null,
    spot: null, // { x, z, verdict }
    selected: null,
    focus: null,
    ranking: [],
    message: '',
    login: null, // { code, device, interval }
    panel: false,
    layers: { land: true, biomes: true, outlines: true, strongholds: true, pins: true },
    loading: false
  }

  // ---- The scene ----

  var bm = null
  var THREE = null
  var root = null
  var layer = {}

  function el (tag, attrs) {
    var node = document.createElement(tag)
    for (var k in (attrs || {})) {
      var v = attrs[k]
      if (v === null || v === undefined || v === false) continue
      if (k === 'on') for (var e in v) node.addEventListener(e, v[e])
      else if (k === 'class') node.className = v
      else if (k === 'text') node.textContent = v
      else node.setAttribute(k, v === true ? '' : String(v))
    }
    for (var i = 2; i < arguments.length; i++) {
      var c = arguments[i]
      if (c === null || c === undefined || c === false) continue
      if (Array.isArray(c)) c.forEach(function (x) { if (x) node.appendChild(x instanceof Node ? x : document.createTextNode(String(x))) })
      else node.appendChild(c instanceof Node ? c : document.createTextNode(String(c)))
    }
    return node
  }

  /** Keeps BlueMap's own controls from taking a press meant for the picker. */
  function own (node) {
    ['mousedown', 'pointerdown', 'touchstart', 'wheel', 'click', 'dblclick'].forEach(function (e) {
      node.addEventListener(e, function (ev) { ev.stopPropagation() }, { passive: true })
    })
    node.style.pointerEvents = 'auto'
    return node
  }

  /** An HTML element anchored at a point of the world, as BlueMap's own markers are. */
  function anchored (node, x, y, z) {
    var holder = document.createElement('div')
    holder.appendChild(node)
    var object = new BlueMap.CSS2DObject(node)
    object.position.set(x, y, z)
    object.disableDepthTest = true
    return object
  }

  function plane (bound, canvas, opacity, y, order) {
    var texture = new THREE.CanvasTexture(canvas)
    texture.magFilter = THREE.NearestFilter
    texture.minFilter = THREE.LinearFilter
    var mesh = new THREE.Mesh(
      new THREE.PlaneGeometry(2 * bound, 2 * bound).rotateX(-Math.PI / 2),
      new THREE.MeshBasicMaterial({ map: texture, transparent: true, opacity: opacity, depthTest: false, depthWrite: false })
    )
    mesh.position.set(0, y, 0)
    mesh.renderOrder = order
    mesh.raycast = function () {}
    return mesh
  }

  function line (points, colour, y, opacity) {
    var geometry = new THREE.BufferGeometry().setFromPoints(points.map(function (p) { return new THREE.Vector3(p[0], y, p[1]) }))
    var loop = new THREE.LineLoop(geometry, new THREE.LineBasicMaterial({ color: colour, transparent: true, opacity: opacity, depthTest: false }))
    loop.renderOrder = 3
    loop.raycast = function () {}
    return loop
  }

  function circle (x, z, r, n) {
    var out = []
    for (var i = 0; i < n; i++) { var a = 2 * Math.PI * i / n; out.push([x + Math.cos(a) * r, z + Math.sin(a) * r]) }
    return out
  }

  function clear (group) {
    while (group.children.length) {
      var c = group.children[0]
      group.remove(c)
      if (c.geometry) c.geometry.dispose()
      if (c.material) { if (c.material.map) c.material.map.dispose(); c.material.dispose() }
    }
  }

  function drawBiomes () {
    clear(layer.biomes)
    var s = ui.survey
    if (!s || !ui.layers.biomes) return
    var rows = s.rows.map(decodeRow)
    var canvas = document.createElement('canvas')
    canvas.width = rows[0] ? rows[0].length : 1
    canvas.height = rows.length || 1
    var ctx = canvas.getContext('2d')
    var palette = s.palette.map(function (id) { return COLOURS['biome-' + biomeGroup(id)] })
    rows.forEach(function (cells, y) {
      cells.forEach(function (index, x) {
        if (index < 0) return
        ctx.fillStyle = palette[index]
        ctx.fillRect(x, y, 1, 1)
      })
    })
    layer.biomes.add(plane(s.bound + s.resolution / 2, canvas, 0.35, GROUND - 1, 1))
  }

  function drawLand () {
    clear(layer.land)
    var v = ui.view
    if (!v || !ui.layers.land) return
    var bound = (v.ring[1] || 24000) + 4000
    var px = 64
    var size = Math.ceil(2 * bound / px)
    var canvas = document.createElement('canvas')
    canvas.width = size
    canvas.height = size
    var ctx = canvas.getContext('2d')
    v.patches.forEach(function (p) {
      ctx.fillStyle = COLOURS[KINDS[p[0]] || 'muted']
      ctx.fillRect((p[1] + bound) / px, (p[2] + bound) / px, (p[3] - p[1]) / px, (p[4] - p[2]) / px)
    })
    layer.land.add(plane(bound, canvas, 0.28, GROUND, 2))
  }

  function drawOutlines () {
    clear(layer.outlines)
    var v = ui.view
    if (!v || !ui.layers.outlines) return
    v.ring.forEach(function (r) { layer.outlines.add(line(circle(0, 0, r, 360), COLOURS.accent, GROUND + 1, 0.9)) })
    v.lands.forEach(function (l) {
      layer.outlines.add(line(circle(l.x, l.z, l.radius, 96), COLOURS.danger, GROUND + 1, 0.95))
      layer.outlines.add(anchored(el('div', { class: 'sp-tag sp-land', text: 'Season ' + l.season + (l.versions && l.versions !== 'unknown' ? ' · ' + l.versions : '') }), l.x, GROUND + 2, l.z))
    })
    v.zones.forEach(function (zone) {
      if (zone.corners.length > 2) layer.outlines.add(line(zone.corners, COLOURS.danger, GROUND + 1, 0.95))
    })
  }

  function drawStrongholds () {
    clear(layer.strongholds)
    var v = ui.view
    if (!v || !ui.layers.strongholds) return
    v.strongholds.forEach(function (s) {
      layer.strongholds.add(anchored(el('div', { class: 'sp-stronghold', title: 'Stronghold', 'aria-label': 'Stronghold' }), s[0], GROUND + 2, s[1]))
    })
  }

  function drawPins () {
    clear(layer.pins)
    var v = ui.view
    if (!v || !ui.layers.pins) return
    var round = v.round
    var counts = (round && round.counts) || {}
    v.pins.forEach(function (pin) {
      var on = ui.selected === pin.id || ui.focus === pin.id
      var kind = pin.suggested ? 'suggested' : pin.verdict.good ? 'good' : 'warn'
      var votes = counts[pin.id] || pin.votes || 0
      var button = own(el('button', {
        type: 'button',
        class: 'sp-pin sp-' + kind + (on ? ' sp-on' : '') + (v.winner === pin.id ? ' sp-winner' : ''),
        'aria-pressed': on ? 'true' : 'false',
        'data-pin': pin.id,
        title: pin.verdict.headline,
        on: { click: function () { select(pin.id) } }
      }, el('span', { class: 'sp-dot' }), el('span', { class: 'sp-name', text: pin.id + ' ' + (pin.name || (pin.x + ', ' + pin.z)) }),
      votes ? el('span', { class: 'sp-votes', text: String(votes) }) : null))
      layer.pins.add(anchored(button, pin.x + 0.5, GROUND + 3, pin.z + 0.5))
      // The ground the pin stands for, which scales with the map.
      layer.pins.add(line(circle(pin.x + 0.5, pin.z + 0.5, 48, 48), COLOURS[kind === 'warn' ? 'warning' : kind === 'good' ? 'success' : 'accent'], GROUND + 1, on ? 1 : 0.6))
    })
  }

  /** The buttons a pin has for this player: vote, rank or take back. */
  function pinButtons (p) {
    var v = ui.view
    if (!v) return []
    var round = v.round
    var onBallot = round && !round.closed && round.candidates.indexOf(p.id) >= 0
    var ranked = onBallot && round.method === 'ranked'
    var ballot = (v.you && v.you.ballot) || []
    var mine = p.owner && v.you && p.owner.name === v.you.name
    var place = ui.ranking.indexOf(p.id)
    var may = v.you && v.you.mayTakePart
    var out = []
    if (onBallot && !ranked && may) {
      var yours = ballot.indexOf(p.id) >= 0
      out.push(el('button', { type: 'button', class: 'sp-button' + (yours ? ' sp-primary' : ''), 'aria-pressed': yours ? 'true' : 'false', text: yours ? 'Your vote' : 'Vote', on: { click: function () { vote([p.id]) } } }))
    }
    if (ranked && may) {
      out.push(el('button', { type: 'button', class: 'sp-button', text: place >= 0 ? 'Your #' + (place + 1) : 'Rank it', on: { click: function () { ui.ranking = place >= 0 ? ui.ranking.filter(function (x) { return x !== p.id }) : ui.ranking.concat([p.id]); draw(); drawSpot(); redraw() } } }))
    }
    if (mine && !onBallot) {
      out.push(el('button', { type: 'button', class: 'sp-link', text: 'Take back', on: { click: function () { unpin(p.id) } } }))
    }
    return out
  }

  function drawSpot () {
    clear(layer.spot)
    var s = ui.spot
    if (!s) return
    layer.spot.add(line(circle(s.x + 0.5, s.z + 0.5, 24, 32), COLOURS.accent, GROUND + 1, 1))
    if (transport.presenter) return
    var p = s.pin && ui.view ? ui.view.pins.find(function (x) { return x.id === s.pin }) : null
    if (p) {
      var counts = (ui.view.round && ui.view.round.counts) || {}
      var pv = p.verdict
      var pinCard = own(el('div', { class: 'sp-card', role: 'dialog', 'aria-label': 'Pin ' + p.id },
        el('button', { type: 'button', class: 'sp-close', 'aria-label': 'Close', text: '×', on: { click: function () { ui.spot = null; ui.selected = null; drawSpot(); drawPins(); draw(); redraw() } } }),
        el('strong', { text: p.id + ' ' + (p.name || (p.x + ', ' + p.z)) }),
        el('div', { class: pv.good ? 'sp-good-text' : 'sp-warn-text', text: (pv.good ? '✓ ' : '⚠ ') + pv.headline }),
        el('div', { class: 'sp-small', text: votesText(counts[p.id] || p.votes || 0) + (p.owner ? ' · pinned by ' + p.owner.name : ' · suggested') + (p.preview && p.preview !== 'none' ? ' · 3D preview ' + p.preview : '') }),
        el('ul', { class: 'sp-facts' },
          pv.biome ? el('li', { text: 'Biome: ' + words(pv.biome) }) : null,
          pv.stronghold !== undefined ? el('li', { text: 'Nearest stronghold: ' + blocks(pv.stronghold) + ' blocks' }) : null,
          pv.nearestSeason !== undefined ? el('li', { text: 'Nearest past spawn: Season ' + pv.nearestSeason + ', ' + blocks(pv.nearestDistance) + ' blocks' }) : null,
          el('li', { text: blocks(pv.fromOrigin) + ' blocks from 0, 0' }),
          pv.warnings.slice(1).map(function (w) { return el('li', { class: 'sp-warn-text', text: '⚠ ' + w }) }),
          p.bypass ? el('li', { text: 'Warnings bypassed: ' + p.bypass }) : null),
        el('div', { class: 'sp-row' }, pinButtons(p))))
      layer.spot.add(anchored(pinCard, p.x + 0.5, GROUND + 4, p.z + 0.5))
      return
    }
    var v = s.verdict
    var you = ui.view && ui.view.you
    var canPin = ui.view && ui.view.open && ui.view.pinning && you && you.mayTakePart && you.pinsLeft > 0
    var name = el('input', { class: 'sp-input', maxlength: '32', placeholder: 'Name it, if you like', 'aria-label': 'Name for the pin' })
    var card = own(el('div', { class: 'sp-card', role: 'dialog', 'aria-label': 'What\'s here' },
      el('button', { type: 'button', class: 'sp-close', 'aria-label': 'Close', text: '×', on: { click: function () { ui.spot = null; drawSpot(); redraw() } } }),
      v ? el('strong', { class: v.good ? 'sp-good-text' : 'sp-warn-text', text: (v.good ? '✓ ' : '⚠ ') + v.headline }) : el('em', { text: 'Asking…' }),
      el('div', { class: 'sp-small', text: s.x + ', ' + s.z + (s.generated ? '' : ' · not generated yet') }),
      v ? el('ul', { class: 'sp-facts' },
        v.biome ? el('li', { text: 'Biome: ' + words(v.biome) }) : null,
        v.stronghold !== undefined ? el('li', { text: 'Nearest stronghold: ' + blocks(v.stronghold) + ' blocks' }) : null,
        v.nearestSeason !== undefined ? el('li', { text: 'Nearest past spawn: Season ' + v.nearestSeason + ', ' + blocks(v.nearestDistance) + ' blocks' }) : null,
        el('li', { text: blocks(v.fromOrigin) + ' blocks from 0, 0' }),
        v.warnings.slice(1).map(function (w) { return el('li', { class: 'sp-warn-text', text: '⚠ ' + w }) })) : null,
      canPin && v ? el('form', { class: 'sp-row', on: { submit: function (e) { e.preventDefault(); pin(s.x, s.z, name.value) } } },
        name, el('button', { type: 'submit', class: 'sp-button sp-primary', text: 'Pin here' })) : null,
      !you && ui.view === null ? el('div', { class: 'sp-small', text: 'Log in to pin and vote.' }) : null))
    layer.spot.add(anchored(card, s.x + 0.5, GROUND + 4, s.z + 0.5))
  }

  function redraw () {
    if (bm && bm.mapViewer && bm.mapViewer.redraw) bm.mapViewer.redraw()
  }

  function drawScene () {
    if (!root) return
    drawLand()
    drawOutlines()
    drawStrongholds()
    drawPins()
    drawSpot()
    layer.biomes.visible = ui.layers.biomes
    // BlueMap's own Season picker markers say the same; hide them while the picker's drawn here.
    bm.mapViewer.markers.traverse(function (o) { if (o.isMarkerSet && o.data && o.data.id === 'seasons-picker') o.visible = !ui.view })
    redraw()
  }

  // ---- Camera ----

  function fly (x, z, distance) {
    var c = bm && bm.mapViewer && bm.mapViewer.controlsManager
    if (!c) return
    var sx = c.position.x
    var sz = c.position.z
    var sd = c.distance
    BlueMap.animate(function (p) {
      var e = 1 - Math.pow(1 - p, 3)
      c.position.x = sx + (x - sx) * e
      c.position.z = sz + (z - sz) * e
      if (distance) c.distance = sd + (distance - sd) * e
    }, 900)
  }

  function setView (view) {
    if (!bm) return
    if (view === 'flat' && bm.setFlatView) bm.setFlatView(600)
    else if (view === 'perspective' && bm.setPerspectiveView) {
      bm.setPerspectiveView(600)
      // Tilted, so it reads as 3D rather than the flat map from straight above.
      var c = bm.mapViewer && bm.mapViewer.controlsManager
      if (c && c.angle < 0.6) {
        var from = c.angle
        setTimeout(function () { BlueMap.animate(function (p) { c.angle = from + (0.95 - from) * p }, 700) }, 650)
      }
    }
    else if (view === 'free' && bm.setFreeFlight) bm.setFreeFlight(600)
  }

  // ---- Actions ----

  function say (text) {
    ui.message = text || ''
    draw()
  }

  function ask (x, z, generated) {
    ui.spot = { x: x, z: z, generated: generated, verdict: null }
    drawSpot()
    redraw()
    if (!ui.view) { draw(); return }
    api('GET', '/api/v1/picker/verdict?x=' + x + '&z=' + z).then(function (r) {
      if (!ui.spot || ui.spot.x !== x || ui.spot.z !== z) return
      ui.spot.verdict = r.status === 200 ? r.json : null
      drawSpot()
      draw()
      redraw()
    })
  }

  function select (id) {
    ui.selected = id
    var p = ui.view && ui.view.pins.find(function (x) { return x.id === id })
    if (p) { ui.panel = true; ui.spot = { x: p.x, z: p.z, pin: p.id, generated: true, verdict: p.verdict } }
    drawPins()
    drawSpot()
    draw()
    redraw()
  }

  function pin (x, z, name) {
    api('POST', '/api/v1/picker/pins', { x: x, z: z, name: name || '' }).then(function (r) {
      say(r.json && r.json.message ? r.json.message : 'That didn\'t work. Try again in a moment.')
      if (r.status === 200) { ui.spot = null; ui.selected = r.json.id }
      refresh()
    })
  }

  function unpin (id) {
    api('POST', '/api/v1/picker/pins/' + encodeURIComponent(id) + '/remove', {}).then(function (r) {
      say(r.json && r.json.message ? r.json.message : '')
      refresh()
    })
  }

  function vote (choices) {
    api('POST', '/api/v1/picker/ballot', { choices: choices }).then(function (r) {
      say(r.json && r.json.message ? r.json.message : 'That didn\'t work. Try again in a moment.')
      refresh()
    })
  }

  function login () {
    api('POST', '/api/v1/auth/map/device', {}).then(function (r) {
      if (r.status !== 200) { say('The dashboard can\'t give a code just now. Try again in a minute.'); return }
      ui.login = { code: r.json.code, device: r.json.device, interval: (r.json.interval || 2) * 1000, until: Date.now() + (r.json.expiresIn || 300) * 1000 }
      draw()
      pollLogin()
    })
  }

  function pollLogin () {
    var l = ui.login
    if (!l) return
    if (Date.now() > l.until) { ui.login = null; say('That code expired. Ask for a new one.'); return }
    setTimeout(function () {
      if (ui.login !== l) return
      api('POST', '/api/v1/auth/map/poll', { device: l.device }).then(function (r) {
        if (ui.login !== l) return
        if (r.status === 200 && r.json && r.json.token) {
          setToken(r.json.token)
          ui.login = null
          say('Logged in as ' + r.json.player.name + '.')
          refresh()
        } else if (r.status === 410) {
          ui.login = null
          say('That code expired. Ask for a new one.')
        } else {
          pollLogin()
        }
      })
    }, l.interval)
  }

  function logout () {
    api('POST', '/api/v1/auth/map/logout', {}).then(function () {
      setToken('')
      ui.view = null
      say('Logged out on this device.')
      drawScene()
    })
  }

  function signedIn () {
    return transport.mode === 'bridge' ? Boolean(transport.viewer && transport.viewer.kind === 'player') : Boolean(token())
  }

  var refreshing = false
  function refresh () {
    if (refreshing) return
    refreshing = true
    api('GET', '/api/v1/picker/status').then(function (r) {
      ui.status = r.status === 200 ? r.json : null
      if (!ui.status || !ui.status.open) {
        ui.view = null
        refreshing = false
        drawScene()
        draw()
        return
      }
      if (!signedIn()) {
        ui.view = null
        refreshing = false
        drawScene()
        draw()
        return
      }
      return api('GET', '/api/v1/picker').then(function (p) {
        refreshing = false
        ui.view = p.status === 200 && p.json && p.json.open ? p.json : null
        if (ui.view && !ui.survey) {
          api('GET', '/api/v1/picker/biomes').then(function (b) {
            if (b.status === 200) { ui.survey = b.json; drawBiomes(); redraw() }
          })
        }
        if (ui.view && ui.view.focus !== undefined) ui.focus = ui.view.focus || ui.focus
        if (ui.spot && ui.spot.pin && ui.view) {
          var still = ui.view.pins.find(function (x) { return x.id === ui.spot.pin })
          if (still) ui.spot.verdict = still.verdict
          else ui.spot = null
        }
        drawScene()
        draw()
      })
    })
  }

  // ---- The panel ----

  var shell = null
  var panel = null
  var toggle = null
  var statusLine = null

  function draw () {
    if (!shell) return
    var open = ui.status && ui.status.open
    toggle.hidden = transport.presenter || !open
    toggle.setAttribute('aria-expanded', ui.panel ? 'true' : 'false')
    panel.hidden = transport.presenter || !ui.panel
    if (!ui.panel || transport.presenter) return
    var v = ui.view
    var parts = []
    parts.push(el('div', { class: 'sp-head' },
      el('strong', { text: open ? 'Pick Season ' + ui.status.season + '\'s spawn' : 'Season picker' }),
      el('button', { type: 'button', class: 'sp-close', 'aria-label': 'Close the picker', text: '×', on: { click: function () { ui.panel = false; draw() } } })))
    statusLine = el('div', { class: 'sp-status', role: 'status' })
    parts.push(statusLine)
    if (ui.message) parts.push(el('div', { class: 'sp-message', role: 'status', 'aria-live': 'polite', text: ui.message }))
    if (!open) {
      parts.push(el('p', { text: 'No season picker is open.' }))
    } else if (!signedIn()) {
      if (transport.mode === 'bridge') {
        parts.push(el('p', { text: 'Log in on the dashboard to pin and vote.' }))
      } else if (ui.login) {
        parts.push(el('p', {}, 'In Minecraft, type ', el('code', { class: 'sp-code', text: '/web link ' + ui.login.code })),
          el('p', { class: 'sp-small', text: 'This device then pins and votes as you. It can do nothing else.' }),
          el('button', { type: 'button', class: 'sp-button', text: 'Cancel', on: { click: function () { ui.login = null; draw() } } }))
      } else {
        parts.push(el('p', { text: 'Log in to pin spots and vote, right here on the map.' }),
          el('button', { type: 'button', class: 'sp-button sp-primary', text: 'Log in', on: { click: login } }))
      }
    } else if (v) {
      var round = v.round
      var counts = (round && round.counts) || {}
      var ranked = round && !round.closed && round.method === 'ranked'
      var ballot = (v.you && v.you.ballot) || []
      if (!ranked) ui.ranking = []
      else if (ui.ranking.length === 0) ui.ranking = ballot.slice()
      parts.push(el('div', { class: 'sp-row sp-who' },
        el('span', { class: 'sp-small', text: v.you && v.you.name ? 'Logged in as ' + v.you.name : '' }),
        transport.mode === 'direct' ? el('button', { type: 'button', class: 'sp-link', text: 'Log out', on: { click: logout } }) : null))
      parts.push(el('div', { class: 'sp-small', text: 'Click the map to see what\'s there. ' + (v.pinning ? 'Pinning is open' + (v.you ? ': ' + v.you.pinsLeft + ' pins left.' : '.') : 'Pinning is shut.') }))
      if (v.winner) {
        var w = v.pins.find(function (p) { return p.id === v.winner })
        parts.push(el('div', { class: 'sp-winner-line', text: '★ Winner: ' + (w ? (w.name || w.id) : v.winner) }))
      }
      var list = el('ul', { class: 'sp-list' })
      v.pins.forEach(function (p) {
        var votes = counts[p.id] || p.votes || 0
        list.appendChild(el('li', { class: 'sp-item' + (ui.selected === p.id ? ' sp-item-on' : ''), 'data-pin': p.id },
          el('button', { type: 'button', class: 'sp-item-main', on: { click: function () { select(p.id); fly(p.x, p.z, 600) } } },
            el('span', { class: 'sp-dot sp-' + (p.suggested ? 'suggested' : p.verdict.good ? 'good' : 'warn') }),
            el('span', { class: 'sp-item-name', text: p.id + ' ' + (p.name || (p.x + ', ' + p.z)) }),
            el('span', { class: 'sp-small', text: (p.verdict.good ? '✓ ' : '⚠ ') + p.verdict.headline + ' · ' + votesText(votes) + (p.owner ? ' · by ' + p.owner.name : '') + (p.preview && p.preview !== 'none' ? ' · 3D preview ' + p.preview : '') })),
          el('div', { class: 'sp-row' }, pinButtons(p))))
      })
      parts.push(el('div', { class: 'sp-section', text: v.pins.length ? 'Pins' : 'No pins yet: click the map and pin a spot.' }), list)
      if (ranked && ui.ranking.length) {
        parts.push(el('button', { type: 'button', class: 'sp-button sp-primary', text: 'Cast my ranking: ' + ui.ranking.join(', '), on: { click: function () { vote(ui.ranking) } } }))
      }
    }
    parts.push(el('div', { class: 'sp-section', text: 'View' }),
      el('div', { class: 'sp-row' },
        el('button', { type: 'button', class: 'sp-button', text: 'Flat', on: { click: function () { setView('flat') } } }),
        el('button', { type: 'button', class: 'sp-button', text: '3D', on: { click: function () { setView('perspective') } } }),
        el('button', { type: 'button', class: 'sp-button', text: 'Fly', on: { click: function () { setView('free') } } }),
        el('button', { type: 'button', class: 'sp-button', text: 'Whole ring', on: { click: function () { setView('flat'); fly(0, 0, 60000) } } })))
    var layerBox = el('div', { class: 'sp-layers' })
    ;[['land', 'Land: red past, green good'], ['biomes', 'Biomes'], ['outlines', 'Ring and past land'], ['strongholds', 'Strongholds'], ['pins', 'Pins']].forEach(function (l) {
      var box = el('input', { type: 'checkbox', id: 'sp-layer-' + l[0] })
      box.checked = ui.layers[l[0]]
      box.addEventListener('change', function () {
        ui.layers[l[0]] = box.checked
        if (l[0] === 'biomes') drawBiomes()
        drawScene()
      })
      layerBox.appendChild(el('label', { for: 'sp-layer-' + l[0] }, box, ' ' + l[1]))
    })
    parts.push(el('div', { class: 'sp-section', text: 'Layers' }), layerBox)
    while (panel.firstChild) panel.removeChild(panel.firstChild)
    parts.forEach(function (p) { panel.appendChild(p) })
    tick()
  }

  function tick () {
    if (!statusLine) return
    var v = ui.view
    var round = v && v.round
    statusLine.textContent = round && !round.closed
      ? 'Round ' + round.number + ' (' + round.kind + (round.method === 'ranked' ? ', ranked' : '') + ') is open' + (round.endsAt ? ': ' + countdown(Date.parse(round.endsAt) - Date.now()) + ' left' : '') + (round.voters.length ? ' · voted: ' + round.voters.join(', ') : '')
      : v ? (v.pinning ? 'Pinning is open.' : 'Waiting for the next round.') : ''
  }

  // ---- Start ----

  function start () {
    bm = window.bluemap
    THREE = BlueMap.Three
    root = new THREE.Group()
    root.name = 'seasons-picker'
    ;['biomes', 'land', 'outlines', 'strongholds', 'pins', 'spot'].forEach(function (name) {
      layer[name] = new THREE.Group()
      layer[name].name = 'seasons-picker-' + name
      root.add(layer[name])
    })
    bm.mapViewer.markers.add(root)

    shell = own(el('div', { class: 'sp-shell' }))
    toggle = el('button', { type: 'button', class: 'sp-toggle', hidden: true, 'aria-controls': 'sp-panel', on: { click: function () { ui.panel = !ui.panel; draw() } } }, el('span', { class: 'sp-dot sp-good' }), ' Season picker')
    panel = el('div', { class: 'sp-panel', id: 'sp-panel', role: 'region', 'aria-label': 'Season picker', hidden: true })
    shell.appendChild(toggle)
    shell.appendChild(panel)
    document.body.appendChild(shell)

    bm.events.addEventListener('bluemapMapInteraction', function (event) {
      var at = groundPoint(event.detail || {})
      if (!at) return
      if (transport.mode === 'bridge') post('click', { x: at.x, z: at.z })
      if (!ui.status || !ui.status.open || transport.presenter) return
      // BlueMap's own block popup gives way to the picker's card while the picker is open.
      setTimeout(function () { if (bm.popupMarker) bm.popupMarker.visible = false; redraw() }, 0)
      ask(at.x, at.z, at.generated)
    })

    var last = ''
    setInterval(function () {
      tick()
      if (transport.mode !== 'bridge') return
      var c = bm.mapViewer && bm.mapViewer.controlsManager
      if (!c || !c.position) return
      var at = { x: Math.round(c.position.x), z: Math.round(c.position.z), distance: Math.round(c.distance || 0), view: bm.appState && bm.appState.controls ? String(bm.appState.controls.state || '') : '' }
      var key = JSON.stringify(at)
      if (key !== last) { last = key; post('camera', at) }
    }, 1000)

    listeners.push(function (what) {
      if (what === 'welcome' && transport.presenter) { ui.layers.biomes = true; ui.panel = false }
      refresh()
    })
    if (framed) {
      transport.mode = 'pending'
      post('hello', {})
      setTimeout(function () { if (transport.mode === 'pending') { transport.mode = 'direct'; refresh() } }, 1500)
    } else {
      transport.mode = 'direct'
      refresh()
    }
    // Standalone, nothing tells this page of a change: it looks every few seconds.
    setInterval(function () { if (!document.hidden) refresh() }, framed ? 20000 : 5000)
  }

  function wait () {
    var b = window.bluemap
    if (b && b.mapViewer && b.mapViewer.markers && b.events && window.BlueMap && window.BlueMap.Three && window.BlueMap.CSS2DObject) start()
    else setTimeout(wait, 300)
  }
  wait()
})()
