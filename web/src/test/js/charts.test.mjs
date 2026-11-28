// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's charts (M10, L5): the geometry behind each kind, worked out without a browser.
// Drawing them is checked in a real browser by the m10-layout scenario.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { module } from './paths.mjs'

const C = await module('charts.mjs')

const numbers = (path) => path.match(/-?\d+(\.\d+)?/g).map(Number)

test('a scale ends at a round number at or above the largest value', () => {
  assert.equal(C.scaleMax(0), 1)
  assert.equal(C.scaleMax(-3), 1)
  assert.equal(C.scaleMax(1), 1)
  assert.equal(C.scaleMax(7), 10)
  assert.equal(C.scaleMax(23), 25)
  assert.equal(C.scaleMax(140), 200)
  assert.equal(C.scaleMax(2500), 2500)
  assert.equal(C.scaleMax(0.3), 0.5)
})

test('a sparkline spans its box, highest at the top, and a flat or short series stays inside', () => {
  const s = C.sparkline([1, 5, 3], 100, 20)
  assert.deepEqual(s.points, [[0, 18], [50, 2], [100, 10]])
  assert.equal(s.path, 'M0 18L50 2L100 10')
  assert.deepEqual([s.min, s.max, s.last], [1, 5, 3])
  const flat = C.sparkline([4, 4, 4], 100, 20)
  assert.ok(flat.points.every(([, y]) => y === 10), 'a flat series sits in the middle')
  assert.deepEqual(C.sparkline([7], 100, 20).points, [[50, 10]])
  assert.deepEqual(C.sparkline([], 100, 20), { points: [], path: '', min: 0, max: 0, last: null })
  for (const [x, y] of C.sparkline([3, -2, 9, 0], 60, 30).points) assert.ok(x >= 0 && x <= 60 && y >= 0 && y <= 30)
})

test('bars are fractions of the largest, never below zero', () => {
  assert.deepEqual(C.bars([{ label: 'Alex', value: 40 }, { label: 'Sam', value: 10 }, { label: 'Kai', value: -2 }]).map((b) => b.fraction), [1, 0.25, 0])
  assert.deepEqual(C.bars([{ label: 'Alex', value: 0 }]).map((b) => b.fraction), [0])
  assert.deepEqual(C.bars([]), [])
})

test('stacked bars: each part starts where the last ended, against the largest total', () => {
  const rows = C.stack([
    { label: 'Alex', parts: [{ key: 'walk', value: 30 }, { key: 'boat', value: 10 }] },
    { label: 'Sam', parts: [{ key: 'walk', value: 20 }, { key: 'boat', value: 0 }] }
  ])
  assert.equal(rows[0].total, 40)
  assert.deepEqual(rows[0].parts.map((p) => [p.key, p.start, p.fraction]), [['walk', 0, 0.75], ['boat', 0.75, 0.25]])
  assert.deepEqual(rows[1].parts.map((p) => [p.start, p.fraction]), [[0, 0.5], [0.5, 0]])
})

test('an area over time: x by time, the fill closed along the bottom', () => {
  const a = C.area([{ t: 0, v: 0 }, { t: 10, v: 10 }, { t: 20, v: 5 }], 200, 40)
  assert.equal(a.line, 'M0 40L100 0L200 20')
  assert.equal(a.fill, 'M0 40L100 0L200 20L200 40L0 40Z')
  const uneven = C.area([{ t: 0, v: 1 }, { t: 30, v: 1 }, { t: 40, v: 1 }], 40, 10)
  assert.deepEqual(numbers(uneven.line).filter((_, i) => i % 2 === 0), [0, 30, 40], 'points are placed by their time, not their order')
  assert.deepEqual(C.area([], 10, 10), { line: '', fill: '' })
})

test('a progress ring fills its share of the circle, clamped to empty and full', () => {
  const half = C.ring(5, 10)
  assert.equal(half.fraction, 0.5)
  assert.ok(Math.abs(half.filled - half.circumference / 2) < 1e-9)
  assert.equal(C.ring(15, 10).fraction, 1)
  assert.equal(C.ring(-1, 10).fraction, 0)
  assert.equal(C.ring(3, 0).fraction, 0)
})

test('tiles are grouped in the order given, unknown groups last, each with its count done', () => {
  const groups = C.tileGroups([
    { id: 'desert', group: 'warm', done: true },
    { id: 'snowy_plains', group: 'snowy', done: false },
    { id: 'ice_spikes', group: 'snowy', done: true },
    { id: 'odd', group: 'mystery', done: false }
  ], ['snowy', 'cold', 'warm'])
  assert.deepEqual(groups.map((g) => [g.group, g.done, g.total]), [['snowy', 1, 2], ['warm', 1, 1], ['mystery', 0, 1]])
  assert.deepEqual(groups[0].items.map((i) => i.id), ['snowy_plains', 'ice_spikes'])
})

test('every series and group has a colour class the stylesheet defines', () => {
  assert.equal(C.seriesClass(0), 'series-1')
  assert.equal(C.seriesClass(8), 'series-1', 'eight colours, then round again')
  assert.equal(C.stepClass(0, 5), 'step-1')
  assert.equal(C.stepClass(4, 5), 'step-5')
  assert.equal(C.stepClass(0.5, 1), 'step-3')
  for (const g of C.BIOME_GROUPS) assert.equal(C.biomeClass(g), `biome-${g}`)
  assert.equal(C.biomeClass('nowhere'), 'biome-other')
})
