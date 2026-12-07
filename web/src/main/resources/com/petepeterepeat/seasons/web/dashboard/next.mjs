// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// What's coming (1.8.0): the banner along the top of every page, the words the season clock, the
// rules and the glance share for each moment, and the toasts that say when one comes. The plugin
// works out what is coming and when; this only says it, in messages.yml's words, counting down live.
import { get } from './api.mjs'
import { el, px, replace } from './dom.mjs'
import { countdown, date, time } from './format.mjs'

/** How long a toast stays, in milliseconds. */
const TOAST_FOR = 9000

/** At most this many moments in the banner. */
const BANNER_MOMENTS = 2

/**
 * A moment in words: "Homecoming in 1h 42m", "The end opens 15m after the dragon falls". With no
 * clock (a static line), timed moments say their date instead of counting down.
 */
export function say (app, m, { live = true } = {}) {
  const left = m.at ? countdown(app.clock.until(m.at)) : ''
  const when = m.when === 'dragon' && !m.afterSeconds ? 'dragon-now' : m.when
  const timed = (when === 'at' || when === 'countdown') && m.at
  const key = `next.${m.kind}.${timed && !live ? 'on' : when}`
  return app.t(key, {
    name: m.name ?? '',
    time: left,
    date: m.at ? `${date(m.at)} ${time(m.at)}` : '',
    after: m.afterSeconds ? wait(m.afterSeconds) : '',
    players: m.players ?? ''
  })
}

/** A wait in its largest whole unit, as the game says it: "7 days", "1 hour", "15m", "30s". */
export function wait (seconds) {
  const s = Math.max(0, Math.round(seconds))
  const unit = (n, one, many) => `${n} ${n === 1 ? one : many}`
  if (s > 0 && s % 86400 === 0) return unit(s / 86400, 'day', 'days')
  if (s > 0 && s % 3600 === 0) return unit(s / 3600, 'hour', 'hours')
  if (s >= 60 && s % 60 === 0) return `${s / 60}m`
  if (s >= 60) return `${Math.floor(s / 60)}m ${s % 60}s`
  return `${s}s`
}

/** Whether a moment counts down to a time. */
export function timed (m) {
  return Boolean(m.at) && (m.when === 'at' || m.when === 'countdown')
}

/** The pixel glyph for a kind of moment. */
function glyph (m) {
  return { end: 'clock', homecoming: 'home', zone: 'unlock', decorating: 'star', final: 'star' }[m.kind] ?? 'clock'
}

/**
 * The banner of what's coming, along the top: the soonest one or two things with a time, counting
 * down, or else what Homecoming and decorating wait for. Empty when nothing is coming, or the
 * viewer may not see it (web.yml's next).
 */
export function banner (app) {
  const list = el('ul', { class: 'next-list' })
  const node = el('aside', { class: 'next-bar', 'aria-label': app.t('next.label'), hidden: true }, list)
  let moments = []
  const spans = []

  function draw () {
    spans.length = 0
    const shown = pick(moments)
    node.hidden = shown.length === 0
    replace(list, shown.map((m) => {
      const text = el('span', { class: 'next-text' }, say(app, m))
      if (timed(m)) spans.push({ span: text, m })
      return el('li', { class: `next-item next-${m.kind}`, data: { kind: m.kind, when: m.when } },
        px(glyph(m)), text,
        timed(m) ? el('time', { class: 'next-date quiet', datetime: m.at }, `${date(m.at)} ${time(m.at)}`) : null)
    }))
  }

  function tick () {
    for (const { span, m } of spans) span.textContent = say(app, m)
    // A moment that has come drops off at the next refresh; ask for it now.
    if (spans.some(({ m }) => app.clock.until(m.at) <= 0)) refresh()
  }

  async function refresh () {
    const r = await get('/api/v1/season')
    if (r.status !== 200) return
    app.clock.sync(r.json.now)
    moments = r.json.upcoming ?? []
    draw()
  }

  return {
    node,
    refresh,
    tick,
    event (type) {
      if (['phase', 'homecoming', 'zone-open', 'countdown', 'decorating', 'dragon'].includes(type)) refresh()
    }
  }
}

/**
 * The moments worth a banner: those counting down, soonest first, then, if none, what Homecoming
 * and an open decorating window say. Never "when an admin opens it" or "no end planned yet".
 */
export function pick (moments) {
  const counting = moments.filter(timed).slice(0, BANNER_MOMENTS)
  if (counting.length) return counting
  return moments
    .filter((m) => (m.kind === 'homecoming' && m.when !== 'manual') || (m.kind === 'decorating' && m.when === 'open'))
    .slice(0, BANNER_MOMENTS)
}

/** The toasts' corner of the page, made once. */
let corner = null

function toastCorner () {
  if (corner && document.body.contains(corner)) return corner
  corner = el('div', { class: 'toasts', role: 'status', 'aria-live': 'polite' })
  document.body.append(corner)
  return corner
}

/**
 * A toast for an event that is news to everyone looking: a zone opened, a countdown began,
 * Homecoming, decorating opened, the dragon slain and who holds the egg. Others make none.
 */
export function toast (app, type, d) {
  const text = toastText(app, type, d)
  if (!text) return
  const close = el('button', { type: 'button', class: 'icon-button toast-close', 'aria-label': app.t('next.dismiss') }, px('close'))
  const item = el('div', { class: `toast toast-${type}`, data: { toast: type } }, el('p', {}, text), close)
  const gone = () => item.remove()
  close.addEventListener('click', gone)
  toastCorner().append(item)
  setTimeout(gone, TOAST_FOR)
}

export function toastText (app, type, d) {
  switch (type) {
    case 'zone-open': return app.t('next.toast.zone-open', { name: d.zone })
    case 'countdown': return d.target === 'homecoming'
      ? app.t('next.toast.homecoming-countdown', { time: countdown(app.clock.until(d.endsAt)) })
      : app.t('next.toast.countdown', { name: d.target, time: countdown(app.clock.until(d.endsAt)) })
    case 'homecoming': return app.t('next.toast.homecoming')
    case 'decorating': return app.t('next.toast.decorating')
    case 'dragon': return d.slayer ? app.t('next.toast.dragon', { name: d.slayer.name }) : null
    case 'egg': return app.t('next.toast.egg', { name: d.player.name })
    case 'recaps': return app.t('next.toast.recaps', { season: d.season })
    default: return null
  }
}
