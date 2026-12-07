// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Votes and the events calendar on the dashboard (M13). A logged-in player votes from here as in
// game, and changes their mind until a vote closes; anonymous votes show counts only. A passed
// vote shows the command it offers an admin; nothing here runs it. The calendar lists what's
// coming with an .ics link for a phone's calendar.
import { get, send } from './api.mjs'
import { el, replace } from './dom.mjs'
import { countdown, date, time } from './format.mjs'
import { card, empty } from './live.mjs'
import { notifyButton } from './notify.mjs'

/** The votes widget. */
export function votes (app) {
  const list = el('div', { class: 'votes' })
  const status = el('p', { class: 'quiet small', role: 'status' })
  const node = card('votes', app.t('votes.title'), list, status)
  let all = []

  async function vote (id, option) {
    const r = await send(`/api/v1/votes/${encodeURIComponent(id)}`, { option }, app.viewer().csrf)
    status.textContent = r.json?.message ?? app.t('votes.failed')
    await refresh()
  }

  function draw () {
    const now = app.clock.now()
    const shown = all.filter((v) => !v.closed || now - Date.parse(v.deadline) < 86400_000)
    if (shown.length === 0) {
      replace(list, empty(app.t('votes.none')))
      return
    }
    replace(list, shown.map((v) => {
      const total = Math.max(1, v.ballots)
      return el('article', { class: 'vote', data: { vote: v.id } },
        el('h3', {}, v.question),
        el('p', { class: 'quiet small' }, v.closed
          ? (v.passed ? app.t('votes.passed', { option: v.winner }) : app.t('votes.not-passed'))
          : app.t('votes.open', { left: countdown(Date.parse(v.deadline) - now), ballots: v.ballots, quorum: v.quorum })),
        el('ul', { class: 'vote-options' }, v.options.map((o) => {
          const count = v.counts[o] ?? 0
          const mine = v.yours === o
          return el('li', { class: ['vote-option', mine ? 'mine' : null] },
            el('span', { class: 'vote-label' }, o),
            el('span', { class: 'vote-bar', role: 'presentation' }, el('span', { class: 'vote-fill', data: { share: Math.round((count / total) * 10) } })),
            el('span', { class: 'vote-count' }, app.t('votes.count', { count })),
            !v.closed && app.viewer().kind === 'player'
              ? el('button', { type: 'button', class: 'button small', 'aria-pressed': String(mine), data: { action: 'vote' }, on: { click: () => vote(v.id, o) } }, app.t(mine ? 'votes.yours' : 'votes.vote'))
              : null)
        })),
        v.anonymous ? null : el('p', { class: 'quiet small' }, app.t('votes.voters', { names: v.voters.join(', ') || '—' })),
        v.command ? el('p', { class: 'small' }, app.t('votes.offer'), ' ', el('code', {}, v.command)) : null)
    }))
  }

  async function refresh () {
    const r = await get('/api/v1/votes')
    if (r.status !== 200) {
      replace(list, empty(app.t('votes.unavailable')))
      return
    }
    all = r.json.votes
    draw()
  }

  return {
    node,
    refresh,
    tick: draw,
    every: 30,
    event (type, data) {
      if ((type === 'vote' || type === 'vote-closed') && String(data.vote).startsWith('vote:')) refresh()
    }
  }
}

/** The events calendar widget. */
export function calendar (app) {
  const list = el('ul', { class: 'calendar' })
  const node = card('calendar', app.t('calendar.title'), list,
    el('p', { class: 'small' },
      el('a', { href: '/calendar.ics', data: { action: 'ics' } }, app.t('calendar.subscribe')),
      ' ', notifyButton(app)))
  let events = []
  function draw () {
    const now = app.clock.now()
    if (events.length === 0) {
      replace(list, el('li', { class: 'empty' }, app.t('calendar.none')))
      return
    }
    replace(list, events.map((e) => {
      const start = Date.parse(e.start)
      const end = Date.parse(e.end)
      const when = now < start
        ? app.t('calendar.in', { left: countdown(start - now) })
        : now < end ? app.t('calendar.now') : app.t('calendar.past')
      return el('li', { class: 'calendar-event' },
        el('strong', {}, e.title),
        el('span', { class: 'quiet small' }, ` ${date(e.start)} ${time(e.start)} · ${when}`),
        e.text ? el('p', {}, e.text) : null)
    }))
  }
  return {
    node,
    tick: draw,
    every: 60,
    async refresh () {
      const r = await get('/api/v1/calendar')
      events = r.status === 200 ? r.json.events : []
      draw()
    }
  }
}
