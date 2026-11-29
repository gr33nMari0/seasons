// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The rich data widgets' pure parts (M10, R1 and R4): biome groups and names, My goals' storage,
// share codes and what counts as done, and the busiest hours' columns. Drawing them is checked in
// a real browser by the m10-biomes, m10-firsts and m10-history scenarios.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { module } from './paths.mjs'

const B = await module('biomes.mjs')
const G = await module('goals.mjs')
const C = await module('charts.mjs')

test('each biome has its climate group, and one this file doesn\'t know is other', () => {
  assert.equal(B.biomeGroup('minecraft:ice_spikes'), 'snowy')
  assert.equal(B.biomeGroup('minecraft:desert'), 'warm')
  assert.equal(B.biomeGroup('minecraft:deep_dark'), 'cave')
  assert.equal(B.biomeGroup('minecraft:basalt_deltas'), 'nether')
  assert.equal(B.biomeGroup('example:moon'), 'other')
  assert.equal(B.words('minecraft:old_growth_pine_taiga'), 'Old Growth Pine Taiga')
  assert.equal(B.words('minecraft:husbandry/balanced_diet'), 'Balanced Diet')
  assert.equal(B.bare('minecraft:ice_spikes'), 'ice_spikes')
})

const iron = { kind: 'first', id: 'advancement:minecraft:story/smelt_iron', label: 'Acquire Hardware' }
const desert = { kind: 'biome', id: 'minecraft:desert', label: 'Desert' }

test('pinning toggles a goal, once each, and storage that doesn\'t read holds none', () => {
  let goals = G.toggle([], iron)
  goals = G.toggle(goals, desert)
  goals = G.toggle(goals, desert)
  assert.deepEqual(goals, [iron])
  assert.deepEqual(G.parseGoals(G.serialiseGoals([iron, iron, desert])), [iron, desert])
  assert.deepEqual(G.parseGoals('{not json'), [])
  assert.deepEqual(G.parseGoals(JSON.stringify([{ kind: 'nonsense', id: 'x' }])), [])
  assert.deepEqual(G.toggle([], { kind: 'first', id: '' }), [])
  const many = Array.from({ length: 60 }, (_, i) => ({ kind: 'biome', id: `minecraft:b${i}`, label: `B${i}` }))
  assert.equal(G.merge(many, []).length, G.MAX_GOALS)
})

test('a share code carries the goals, names and all, and anything else is no code', () => {
  const code = G.shareCode([iron, { ...desert, label: 'Désert ★' }])
  assert.match(code, /^[A-Za-z0-9_-]+$/)
  assert.deepEqual(G.fromShareCode(code), [iron, { ...desert, label: 'Désert ★' }])
  assert.equal(G.fromShareCode('not a code!'), null)
  assert.equal(G.fromShareCode(''), null)
})

test('a first is done when you claimed it and claimed when someone else did; a biome when visited', () => {
  const firsts = { claimed: [{ key: iron.id, player: { uuid: 'sam' } }] }
  assert.equal(G.state(iron, { firsts, me: 'sam' }), 'done')
  assert.equal(G.state(iron, { firsts, me: 'alex' }), 'claimed')
  assert.equal(G.state(iron, { firsts: { claimed: [] }, me: 'alex' }), null)
  const progress = { advancements: { 'minecraft:adventure/adventuring_time': { done: false, awarded: ['minecraft:desert'] }, 'minecraft:story/mine_stone': { done: true } } }
  assert.equal(G.state(desert, { progress }), 'done')
  assert.equal(G.state({ kind: 'biome', id: 'minecraft:jungle', label: 'Jungle' }, { progress }), null)
  assert.equal(G.state({ kind: 'advancement', id: 'minecraft:story/mine_stone', label: 'Stone Age' }, { progress }), 'done')
  assert.equal(G.state(desert, {}), null)
})

test('columns share the width, tallest at full height, none below the floor', () => {
  const cols = C.columns([0, 5, 10, -2], 40, 20, 0)
  assert.deepEqual(cols.map((c) => c.x), [0, 10, 20, 30])
  assert.deepEqual(cols.map((c) => c.h), [0, 10, 20, 0])
  assert.ok(cols.every((c) => c.y + c.h === 20), 'every column stands on the floor')
  assert.deepEqual(C.columns([], 40, 20), [])
})
