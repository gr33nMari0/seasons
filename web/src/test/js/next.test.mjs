// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// What's coming (1.8.0): every moment the plugin sends has words in messages.yml, the banner picks
// what counts down before what waits, toasts say what happened, and a wing's plan is turned flat
// with the hub's end on the left, never mirrored. Drawing them is checked in a real browser by the
// a102-dashboard-coming scenario.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { MESSAGES, module } from './paths.mjs'

const N = await module('next.mjs')
const P = await module('plan.mjs')

// The dashboard's own lines from messages.yml, flattened as the server sends them.
function texts () {
  const out = {}
  const stack = []
  let inDashboard = false
  for (const line of readFileSync(MESSAGES, 'utf8').split('\n')) {
    if (/^dashboard:\s*$/.test(line)) { inDashboard = true; continue }
    if (/^\S/.test(line)) inDashboard = false
    if (!inDashboard || !line.trim() || line.trim().startsWith('#')) continue
    const m = /^( *)("?[^":]+"?):\s*(.*)$/.exec(line)
    if (!m) continue
    const depth = m[1].length / 2 - 1
    const key = m[2].replace(/"/g, '')
    stack.length = depth
    if (m[3] === '') { stack[depth] = key; continue }
    out[[...stack, key].join('.')] = m[3].replace(/^"|"$/g, '').replace(/\\"/g, '"')
  }
  return out
}

const T = texts()
const app = {
  clock: { until: (iso) => Date.parse(iso) - Date.parse('2026-12-05T18:00:00Z') },
  t (key, values = {}) {
    assert.ok(key in T, `messages.yml has dashboard.${key}`)
    return T[key].replace(/<([a-z-]+)>/g, (w, k) => (k in values ? String(values[k]) : w))
  }
}

const KINDS = {
  end: ['at', 'countdown', 'none'],
  homecoming: ['at', 'countdown', 'dragon', 'players-in-end', 'manual'],
  zone: ['at', 'countdown', 'dragon', 'players-in-end', 'manual', 'homecoming'],
  decorating: ['at', 'countdown', 'homecoming', 'before-end', 'open', 'manual'],
  final: ['at', 'countdown', 'before-end', 'manual']
}

test('every moment the plugin can send reads as words, live or as a date', () => {
  for (const [kind, whens] of Object.entries(KINDS)) {
    for (const when of whens) {
      const m = { kind, target: kind, name: 'old world', when, at: '2026-12-05T19:00:00Z', afterSeconds: 900, players: 3 }
      const said = N.say(app, m)
      assert.ok(!/<[a-z-]+>/.test(said), `${kind} ${when}: ${said}`)
      if (N.timed(m)) assert.ok(!/<[a-z-]+>/.test(N.say(app, m, { live: false })))
    }
  }
  assert.equal(N.say(app, { kind: 'homecoming', when: 'dragon', afterSeconds: 900 }), 'Homecoming 15m after the dragon falls')
  assert.equal(N.say(app, { kind: 'homecoming', when: 'dragon' }), 'Homecoming as soon as the dragon falls')
  assert.equal(N.say(app, { kind: 'zone', name: 'end', when: 'countdown', at: '2026-12-05T18:00:10Z' }), 'The end opens in 10s')
})

test('the banner shows what counts down, soonest first, else what Homecoming waits for', () => {
  const later = { kind: 'zone', when: 'at', at: '2026-12-06T00:00:00Z' }
  const sooner = { kind: 'homecoming', when: 'countdown', at: '2026-12-05T18:10:00Z' }
  const end = { kind: 'end', when: 'none' }
  assert.deepEqual(N.pick([end, later, sooner, { kind: 'decorating', when: 'at', at: '2026-12-07T00:00:00Z' }]), [later, sooner])
  const dragon = { kind: 'homecoming', when: 'dragon', afterSeconds: 900 }
  assert.deepEqual(N.pick([end, dragon, { kind: 'decorating', when: 'homecoming' }]), [dragon])
  assert.deepEqual(N.pick([end, { kind: 'homecoming', when: 'manual' }, { kind: 'decorating', when: 'manual' }]), [])
})

test('toasts say what happened, and nothing for events that aren\'t news', () => {
  assert.equal(N.toastText(app, 'zone-open', { zone: 'end' }), 'The end is open!')
  assert.equal(N.toastText(app, 'egg', { player: { name: 'Alex' } }), 'Alex now holds the dragon egg.')
  assert.equal(N.toastText(app, 'join', { player: { name: 'Alex' } }), null)
  assert.equal(N.toastText(app, 'dragon', {}), null)
})

test('a wing deeper than it is wide is turned a quarter, the hub\'s end to the left', () => {
  // Season 3: 10 wide, 100 deep, the hub 20 blocks north of its corner.
  const wing = { width: 10, depth: 100, area: { x: -5, z: 20 } }
  const t = P.turn(wing)
  assert.equal(t.width, 100)
  assert.equal(t.depth, 10)
  // The wing's north end, nearest the hub, is now on the left.
  assert.ok(t.point(5, 0)[0] < t.point(5, 100)[0])
  // Cells keep their places relative to one another: c1 at the north end stays nearest the hub.
  const c1 = t.rect(0, 0, 5, 7)
  const c10 = t.rect(0, 90, 5, 7)
  assert.ok(c1.x < c10.x)
  // A wide wing with the hub to its east is turned half way round.
  const east = P.turn({ width: 100, depth: 10, area: { x: -150, z: -5 } })
  assert.equal(east.q, 2)
  assert.equal(P.turn({ width: 100, depth: 10 }).q, 0)
})

test('a wait reads in its largest whole unit', () => {
  assert.equal(N.wait(7 * 86400), '7 days')
  assert.equal(N.wait(3600), '1 hour')
  assert.equal(N.wait(900), '15m')
  assert.equal(N.wait(90), '1m 30s')
  assert.equal(N.wait(30), '30s')
  assert.equal(N.say(app, { kind: 'decorating', when: 'before-end', afterSeconds: 7 * 86400 }), "Decorating opens 7 days before the season's end, once one is planned")
})
