// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Recaps and history's pure parts (M12): where a value sits, records with their runners-up, a
// player's career, two seasons side by side and the day of a season. Drawing them is checked in a
// real browser by the m12-recap-page and m12-history scenarios.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { module } from './paths.mjs'

const R = await module('recap.mjs')

const alex = { uuid: 'a', name: 'Alex' }
const sam = { uuid: 's', name: 'Sam' }
const jo = { uuid: 'j', name: 'Jo' }
const player = (who, figures, extra = {}) => ({ player: who, figures, ranks: {}, firsts: [], awards: [], imported: false, ...extra })
const seasons = [
  { season: 2, totals: { travelled: 1000, diamonds: 10 }, players: [player(alex, { travelled: 900, diamonds: 4, deaths: 50 }), player(sam, { travelled: 100, diamonds: 6 }), player(jo, {}, { imported: true })] },
  { season: 3, totals: { travelled: 3000, diamonds: 5 }, players: [player(alex, { travelled: 2000, diamonds: 5, deaths: 1 }, { awards: ['furthest-travelled'], firsts: [{ key: 'nether' }] }), player(sam, { travelled: 1000 })] }
]

test('a value\'s place along the line from least to most, the player\'s own marked', () => {
  const s = R.spread([0, 50, 100], 50)
  assert.deepEqual(s.dots.map((d) => d.x), [0, 0.5, 1])
  assert.equal(s.you, 0.5)
  assert.equal(R.spread([7, 7], 7).you, 0.5)
})

test('records are the most in one season, with the runners-up, never for deaths or imported cells', () => {
  const list = R.records(seasons, 3)
  const travelled = list.find((r) => r.key === 'travelled')
  assert.equal(travelled.best.player.name, 'Alex')
  assert.equal(travelled.best.season, 3)
  assert.deepEqual(travelled.runners.map((r) => [r.player.name, r.season]), [['Sam', 3], ['Alex', 2]])
  assert.equal(list.find((r) => r.key === 'diamonds').best.player.name, 'Sam')
  assert.equal(list.some((r) => r.key === 'deaths'), false)
})

test('a career adds up the seasons played, keeps the best of each, and links every season', () => {
  const c = R.career(seasons, 'a')
  assert.deepEqual(c.seasons, [2, 3])
  assert.equal(c.totals.travelled, 2900)
  assert.deepEqual(c.bests.travelled, { season: 3, value: 2000 })
  assert.deepEqual(c.series.diamonds.map((x) => x.value), [4, 5])
  assert.equal(c.awards, 1)
  assert.equal(c.firsts, 1)
  assert.deepEqual(R.career(seasons, 'j').series.travelled, [])
  assert.deepEqual(R.career(seasons, 'nobody').seasons, [])
})

test('two seasons side by side, with the change as a share of the first', () => {
  const rows = R.compare(seasons[0], seasons[1])
  assert.deepEqual(rows.find((r) => r.key === 'travelled'), { key: 'travelled', a: 1000, b: 3000, change: 200 })
  assert.equal(rows.find((r) => r.key === 'diamonds').change, -50)
  assert.equal(rows.find((r) => r.key === 'fish').change, null)
})

test('ordinals and days', () => {
  assert.deepEqual([1, 2, 3, 4, 11, 12, 13, 21, 22, 103].map(R.ordinal), ['1st', '2nd', '3rd', '4th', '11th', '12th', '13th', '21st', '22nd', '103rd'])
  assert.equal(R.dayOf('2026-11-01T10:00:00Z', '2026-11-01T22:00:00Z'), 1)
  assert.equal(R.dayOf('2026-11-01T10:00:00Z', '2026-11-03T11:00:00Z'), 3)
})

test('figures read with their units', () => {
  const app = { t: (key, v) => (key === 'unit.blocks' ? `${v.n} blocks` : `${v.n} hearts`) }
  assert.equal(R.figureText(app, 'travelled', 12345), '12,345 blocks')
  assert.equal(R.figureText(app, 'play-time', 7260), '2h 1m')
  assert.equal(R.figureText(app, 'damage-dealt', 40), '40 hearts')
  assert.equal(R.figureText(app, 'diamonds', 1500), '1,500')
})
