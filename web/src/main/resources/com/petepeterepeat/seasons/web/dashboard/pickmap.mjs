// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The season picker's overview map (M13), drawn in the page from what Seasons computed on the
// server: the coarse biome map, past seasons' land and the locked zones in red, good land in
// green, the strongholds and every pin. It needs nothing generated and nothing from the seed.
// North is up. Drag or use the arrow keys to move, the wheel, a pinch or the buttons to zoom; a tap
// asks what's there, a long press pins. Colours come from the design's tokens, and every mark has
// a text alternative beside the map, so nothing relies on colour alone.
import { biomeGroup } from './biomes.mjs'
import { el } from './dom.mjs'

/** A run-length coded row (index, count, ...) as one index per cell. */
export function decodeRow (runs) {
  const out = []
  for (let i = 0; i + 1 < runs.length; i += 2) {
    for (let k = 0; k < runs[i + 1]; k++) out.push(runs[i])
  }
  return out
}

/** A point of the world on the canvas, for a view centred at cx, cz with `scale` pixels a block. */
export function toScreen (view, x, z) {
  return [(x - view.cx) * view.scale + view.width / 2, (z - view.cz) * view.scale + view.height / 2]
}

/** A point of the canvas in the world, as whole blocks. */
export function toWorld (view, px, py) {
  return [Math.floor((px - view.width / 2) / view.scale + view.cx), Math.floor((py - view.height / 2) / view.scale + view.cz)]
}

/** The scale that fits the square -bound..bound into the canvas. */
export function fitScale (bound, width, height) {
  return Math.min(width, height) / Math.max(1, 2 * bound)
}

const LONG_PRESS = 550
const MOVED = 6

/**
 * The map: a canvas, its zoom buttons and a list of what's on it in words.
 *
 * @param onTap called with (x, z) when a spot is tapped or chosen
 * @param onLongPress called with (x, z) after a long press, to pin there
 */
export function pickMap (app, { onTap = () => {}, onLongPress = () => {}, large = false } = {}) {
  const canvas = el('canvas', { class: 'pickmap-canvas', tabindex: '0', role: 'img', 'aria-label': app.t('picker.map-label') })
  const zoomIn = el('button', { type: 'button', class: 'quiet-button', 'aria-label': app.t('picker.zoom-in'), title: app.t('picker.zoom-in'), data: { action: 'zoom-in' } }, '+')
  const zoomOut = el('button', { type: 'button', class: 'quiet-button', 'aria-label': app.t('picker.zoom-out'), title: app.t('picker.zoom-out'), data: { action: 'zoom-out' } }, '−')
  const fit = el('button', { type: 'button', class: 'quiet-button', 'aria-label': app.t('picker.zoom-fit'), title: app.t('picker.zoom-fit'), data: { action: 'zoom-fit' } }, '⤢')
  const node = el('div', { class: ['pickmap', large ? 'pickmap-large' : null] }, canvas, el('div', { class: 'pickmap-tools' }, zoomIn, zoomOut, fit))
  const state = { view: { cx: 0, cz: 0, scale: 0.02, width: 1, height: 1 }, data: null, survey: null, rows: null, selected: null, mark: null, fitted: false }

  const colour = (name) => getComputedStyle(node).getPropertyValue(name).trim() || '#888'

  function resize () {
    const box = canvas.getBoundingClientRect()
    const ratio = window.devicePixelRatio || 1
    canvas.width = Math.max(1, Math.round(box.width * ratio))
    canvas.height = Math.max(1, Math.round(box.height * ratio))
    state.view.width = canvas.width
    state.view.height = canvas.height
    if (!state.fitted && state.data) fitAll()
    draw()
  }

  function bound () {
    const ring = state.data?.ring ?? [16000, 24000]
    return state.survey?.bound ?? ring[1] + 2000
  }

  function fitAll () {
    state.view.cx = 0
    state.view.cz = 0
    state.view.scale = fitScale(bound(), state.view.width, state.view.height)
    state.fitted = true
  }

  function draw () {
    const ctx = canvas.getContext('2d')
    if (!ctx) return
    const v = state.view
    ctx.save()
    ctx.fillStyle = colour('--surface-2')
    ctx.fillRect(0, 0, v.width, v.height)
    // Biomes, faint, under everything.
    if (state.survey && state.rows) {
      const res = state.survey.resolution
      const b = state.survey.bound
      const palette = state.survey.palette.map((id) => colour(`--biome-${biomeGroup(id)}`))
      ctx.globalAlpha = 0.45
      for (let row = 0; row < state.rows.length; row++) {
        const z = -b + row * res
        const [, y0] = toScreen(v, 0, z)
        const [, y1] = toScreen(v, 0, z + res)
        if (y1 < 0 || y0 > v.height) continue
        const cells = state.rows[row]
        let col = 0
        while (col < cells.length) {
          const index = cells[col]
          let end = col + 1
          while (end < cells.length && cells[end] === index) end++
          if (index >= 0) {
            const [x0] = toScreen(v, -b + col * res, z)
            const [x1] = toScreen(v, -b + end * res, z)
            ctx.fillStyle = palette[index]
            ctx.fillRect(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0))
          }
          col = end
        }
      }
      ctx.globalAlpha = 1
    }
    const d = state.data
    if (d) {
      // Land: red, near, far, good.
      const fills = { red: '--danger', near: '--warning', far: '--text-3', good: '--success' }
      ctx.globalAlpha = 0.28
      for (const [kind, minX, minZ, maxX, maxZ] of d.patches ?? []) {
        const [x0, y0] = toScreen(v, minX, minZ)
        const [x1, y1] = toScreen(v, maxX, maxZ)
        ctx.fillStyle = colour(fills[kind] ?? '--text-3')
        ctx.fillRect(x0, y0, x1 - x0, y1 - y0)
      }
      ctx.globalAlpha = 1
      // The ring good land lies in.
      ctx.strokeStyle = colour('--accent')
      ctx.lineWidth = 2
      ctx.setLineDash([8, 6])
      for (const r of d.ring ?? []) {
        const [x, y] = toScreen(v, 0, 0)
        ctx.beginPath()
        ctx.arc(x, y, r * v.scale, 0, Math.PI * 2)
        ctx.stroke()
      }
      ctx.setLineDash([])
      // Past seasons' land and the zones, outlined in red with their names.
      ctx.strokeStyle = colour('--danger')
      ctx.fillStyle = colour('--text')
      ctx.font = `${Math.round(12 * (window.devicePixelRatio || 1))}px ${colour('--font-body')}`
      for (const l of d.lands ?? []) {
        const [x, y] = toScreen(v, l.x, l.z)
        ctx.beginPath()
        ctx.arc(x, y, Math.max(3, l.radius * v.scale), 0, Math.PI * 2)
        ctx.stroke()
        ctx.fillText(app.t('picker.land-label', { season: l.season }), x + 6, y - 6)
      }
      for (const zone of d.zones ?? []) {
        if (!zone.corners.length) continue
        ctx.beginPath()
        zone.corners.forEach(([x, z], i) => {
          const [px, py] = toScreen(v, x, z)
          if (i === 0) ctx.moveTo(px, py)
          else ctx.lineTo(px, py)
        })
        ctx.closePath()
        ctx.stroke()
      }
      // Strongholds.
      ctx.fillStyle = colour('--info')
      for (const [x, z] of d.strongholds ?? []) {
        const [px, py] = toScreen(v, x, z)
        ctx.beginPath()
        ctx.moveTo(px, py - 5)
        ctx.lineTo(px + 5, py)
        ctx.lineTo(px, py + 5)
        ctx.lineTo(px - 5, py)
        ctx.closePath()
        ctx.fill()
      }
      // Pins.
      for (const pin of d.pins ?? []) {
        const [px, py] = toScreen(v, pin.x, pin.z)
        const on = state.selected === pin.id || d.focus === pin.id
        ctx.fillStyle = colour(pin.suggested ? '--accent' : pin.verdict.good ? '--success' : '--warning')
        ctx.strokeStyle = colour('--bg')
        ctx.lineWidth = on ? 4 : 2
        ctx.beginPath()
        ctx.arc(px, py, on ? 9 : 7, 0, Math.PI * 2)
        ctx.fill()
        ctx.stroke()
        ctx.fillStyle = colour('--text')
        ctx.fillText(`${pin.id} ${pin.name}${pin.votes ? ` · ${pin.votes}` : ''}`, px + 10, py + 4)
      }
    }
    // The spot asked about.
    if (state.mark) {
      const [px, py] = toScreen(v, state.mark[0], state.mark[1])
      ctx.strokeStyle = colour('--focus')
      ctx.lineWidth = 3
      ctx.beginPath()
      ctx.moveTo(px - 10, py)
      ctx.lineTo(px + 10, py)
      ctx.moveTo(px, py - 10)
      ctx.lineTo(px, py + 10)
      ctx.stroke()
    }
    ctx.restore()
  }

  function zoom (factor, px = state.view.width / 2, py = state.view.height / 2) {
    const [wx, wz] = toWorld(state.view, px, py)
    const next = Math.min(4, Math.max(fitScale(bound(), state.view.width, state.view.height) / 2, state.view.scale * factor))
    state.view.scale = next
    const [ax, az] = toWorld(state.view, px, py)
    state.view.cx += wx - ax
    state.view.cz += wz - az
    draw()
  }

  // Pointers: drag to move, pinch to zoom, tap to ask, long press to pin.
  const pointers = new Map()
  let press = null
  let pinch = null
  const point = (e) => {
    const box = canvas.getBoundingClientRect()
    const ratio = window.devicePixelRatio || 1
    return [(e.clientX - box.left) * ratio, (e.clientY - box.top) * ratio]
  }
  canvas.addEventListener('pointerdown', (e) => {
    canvas.setPointerCapture?.(e.pointerId)
    pointers.set(e.pointerId, point(e))
    if (pointers.size === 1) {
      const at = point(e)
      press = { at, moved: false, timer: setTimeout(() => { if (press && !press.moved) { press.long = true; onLongPress(...toWorld(state.view, ...at)) } }, LONG_PRESS) }
    } else if (pointers.size === 2) {
      const [a, b] = [...pointers.values()]
      pinch = { distance: Math.hypot(a[0] - b[0], a[1] - b[1]) }
      if (press) { clearTimeout(press.timer); press.moved = true }
    }
  })
  canvas.addEventListener('pointermove', (e) => {
    if (!pointers.has(e.pointerId)) return
    const before = pointers.get(e.pointerId)
    const now = point(e)
    pointers.set(e.pointerId, now)
    if (pointers.size === 2 && pinch) {
      const [a, b] = [...pointers.values()]
      const distance = Math.hypot(a[0] - b[0], a[1] - b[1])
      zoom(distance / pinch.distance, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
      pinch.distance = distance
      return
    }
    if (press && Math.hypot(now[0] - press.at[0], now[1] - press.at[1]) > MOVED) {
      press.moved = true
      clearTimeout(press.timer)
    }
    if (press?.moved) {
      state.view.cx -= (now[0] - before[0]) / state.view.scale
      state.view.cz -= (now[1] - before[1]) / state.view.scale
      draw()
    }
  })
  const end = (e) => {
    pointers.delete(e.pointerId)
    if (pointers.size < 2) pinch = null
    if (press && pointers.size === 0) {
      clearTimeout(press.timer)
      if (!press.moved && !press.long) {
        const [x, z] = toWorld(state.view, ...press.at)
        state.mark = [x, z]
        draw()
        onTap(x, z)
      }
      press = null
    }
  }
  canvas.addEventListener('pointerup', end)
  canvas.addEventListener('pointercancel', (e) => { pointers.delete(e.pointerId); press = null; pinch = null })
  canvas.addEventListener('wheel', (e) => {
    e.preventDefault()
    zoom(e.deltaY < 0 ? 1.25 : 0.8, ...point(e))
  }, { passive: false })
  canvas.addEventListener('keydown', (e) => {
    const step = 64 / state.view.scale
    const moves = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }
    if (moves[e.key]) {
      e.preventDefault()
      state.view.cx += moves[e.key][0]
      state.view.cz += moves[e.key][1]
      draw()
    } else if (e.key === '+' || e.key === '=') zoom(1.25)
    else if (e.key === '-') zoom(0.8)
    else if (e.key === 'Enter') {
      const at = [Math.round(state.view.cx), Math.round(state.view.cz)]
      state.mark = at
      draw()
      onTap(...at)
    }
  })
  zoomIn.addEventListener('click', () => zoom(1.5))
  zoomOut.addEventListener('click', () => zoom(1 / 1.5))
  fit.addEventListener('click', () => { fitAll(); draw() })
  if (typeof ResizeObserver !== 'undefined') new ResizeObserver(resize).observe(canvas)

  return {
    node,
    setData (data) {
      state.data = data
      if (!state.fitted && state.view.width > 1) fitAll()
      draw()
    },
    setSurvey (survey) {
      state.survey = survey
      state.rows = survey ? survey.rows.map(decodeRow) : null
      draw()
    },
    select (id) {
      state.selected = id
      draw()
    },
    mark (x, z) {
      state.mark = [x, z]
      draw()
    },
    /** Centres the map on a spot, closer in if it's far out. */
    show (x, z) {
      state.view.cx = x
      state.view.cz = z
      state.view.scale = Math.max(state.view.scale, 0.08)
      draw()
    },
    redraw: draw
  }
}
