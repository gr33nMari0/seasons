// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Dashboards on a 12-column grid (M9): widgets never overlap or leave the grid, moving and resizing
// push others aside and close gaps, share codes and web.yml blocks round-trip, and storage is read
// safely whatever it holds.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { module } from './paths.mjs'

const L = await module('layout.mjs')

const noOverlaps = (items) => {
  for (const a of items) {
    assert.ok(a.x >= 0 && a.x + a.w <= L.COLUMNS, `${a.id} within the columns`)
    assert.ok(a.y >= 0, `${a.id} within the rows`)
    for (const b of items) {
      if (a === b) continue
      const hit = a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h
      assert.ok(!hit, `${a.id} and ${b.id} overlap`)
    }
  }
}

test('the default layout packs widgets in order, in their default sizes', () => {
  const items = L.place(['season', 'online', 'event-feed', 'map'])
  assert.deepEqual(items.map((i) => [i.id, i.x, i.y, i.w, i.h]), [
    ['season', 0, 0, 4, 4], ['online', 4, 0, 4, 5], ['event-feed', 8, 0, 4, 5], ['map', 0, 5, 8, 9]
  ])
  noOverlaps(items)
})

test('moving a widget onto others pushes them down; gaps close', () => {
  const start = L.place(['season', 'online', 'event-feed'])
  const moved = L.move(start, 'event-feed', 0, 0)
  noOverlaps(moved)
  const feed = moved.find((i) => i.id === 'event-feed')
  assert.deepEqual([feed.x, feed.y], [0, 0], 'the moved widget keeps where it was put')
  assert.ok(moved.find((i) => i.id === 'season').y >= 5, 'the season clock went below it')
  const minY = Math.min(...moved.filter((i) => i.id !== 'event-feed').map((i) => i.y))
  assert.ok(minY <= 5, 'nothing floats with a gap above it')
})

test('resizing is kept within the grid and the widget\'s smallest size', () => {
  const items = L.place(['season', 'map'])
  const wide = L.resize(items, 'season', 20, 1)
  const s = wide.find((i) => i.id === 'season')
  assert.equal(s.w, 12)
  assert.equal(s.h, L.SIZES.season.minH)
  assert.equal(s.x, 0)
  noOverlaps(wide)
  const off = L.move(items, 'map', 11, 0)
  assert.equal(off.find((i) => i.id === 'map').x, 4, 'a move past the edge stops at it')
})

test('adding finds a free spot; adding twice changes nothing; removing closes the gap', () => {
  let items = L.place(['season', 'online'])
  items = L.add(items, 'converter')
  noOverlaps(items)
  assert.equal(L.add(items, 'converter'), items)
  items = L.remove(items, 'season')
  assert.ok(!items.some((i) => i.id === 'season'))
  assert.equal(Math.min(...items.map((i) => i.y)), 0)
})

test('a share code round-trips, refuses junk and keeps widgets it doesn\'t know', () => {
  const dashboard = { name: 'Build night', items: L.move(L.place(['season', 'map', 'online']), 'online', 8, 0) }
  const code = L.encode(dashboard)
  assert.match(code, /^S1\.[A-Za-z0-9_-]+$/)
  const back = L.decode(code)
  assert.equal(back.name, 'Build night')
  assert.deepEqual(back.items, L.resolve(dashboard.items))
  for (const junk of ['', 'hello', 'S1.!!!', 'S1.' + btoa('{"i":[["<b>",0,0,4,3]]}'), 'S1.' + btoa('{"i":[["season","x",0,4,3]]}')]) {
    assert.equal(L.decode(junk), null, junk)
  }
  const unknown = L.decode(L.encode({ name: 'x', items: [{ id: 'audit-log', x: 0, y: 0, w: 8, h: 6 }] }))
  assert.equal(unknown.items[0].id, 'audit-log')
})

test('web.yml\'s screens block names widgets in reading order, by the spec\'s names', () => {
  const yml = L.toWebYml({ name: 'Second Screen!', items: L.place(['season', 'leaderboards', 'map']) })
  assert.equal(yml, 'screens:\n  second-screen:\n    layout: landscape\n    widgets: [season-clock, leaderboard, map]\n')
})

test('storage is read safely, whatever it holds', () => {
  assert.deepEqual(L.parseStore(null), { dashboards: [], active: null, screen: null })
  assert.deepEqual(L.parseStore('not json'), { dashboards: [], active: null, screen: null })
  const store = L.parseStore(JSON.stringify({
    dashboards: [{ id: 'd1', name: 'Mine', items: [{ id: 'season', x: 99, y: -5, w: 1, h: 99 }] }, { nope: true }],
    active: 'd1',
    screen: 'gone'
  }))
  assert.equal(store.dashboards.length, 1)
  assert.deepEqual(store.dashboards[0].items[0], { id: 'season', x: 9, y: 0, w: 3, h: 20 })
  assert.equal(store.active, 'd1')
  assert.equal(store.screen, null)
  assert.equal(L.newId(store), 'd2')
})

// M10 (L3): named sizes, the sizes each widget offers, default layouts for each kind of viewer and
// the second screen, and layouts saved by 1.4 kept as they were.

test('every widget offers named sizes, each at least its smallest', () => {
  for (const [id, s] of Object.entries(L.SIZES)) {
    const names = L.sizesFor(id)
    assert.ok(names.length >= 2, `${id} offers at least two sizes`)
    for (const name of names) {
      const p = L.PRESETS[name]
      assert.ok(p, `${id}: ${name} is a size`)
      assert.ok(p.w >= s.minW && p.h >= s.minH, `${id}: ${name} isn't smaller than ${id} allows`)
    }
  }
  assert.deepEqual(Object.keys(L.PRESETS), ['s', 'm', 'l', 'xl', 'tall'])
  assert.ok(!L.sizesFor('map').includes('s'), 'the map is never small')
  assert.ok(L.sizesFor('audit-log').includes('tall'), 'a long list can be tall')
})

test('setting a size gives the widget that size, and a size it doesn\'t offer changes nothing', () => {
  const items = L.place(['season', 'map', 'online'])
  const big = L.setSize(items, 'map', 'xl')
  const map = big.find((i) => i.id === 'map')
  assert.deepEqual([map.w, map.h], [L.PRESETS.xl.w, L.PRESETS.xl.h])
  noOverlaps(big)
  assert.equal(L.sizeName(map), 'xl')
  assert.equal(L.setSize(items, 'map', 's'), items, 'the map has no small size')
  assert.equal(L.setSize(items, 'map', 'huge'), items)
  assert.equal(L.sizeName({ id: 'season', w: 5, h: 7 }), null, 'a size dragged by hand has no name')
})

test('the default layouts: players, admins, and only what a viewer may see, with no gaps', () => {
  const all = () => true
  const player = L.defaultLayout('player', all)
  noOverlaps(player)
  assert.deepEqual(player.slice(0, 2).map((i) => i.id), ['season', 'map'], 'the clock and the map come first')
  assert.ok(!player.some((i) => ['server-health', 'pending-players', 'audit-log'].includes(i.id)), 'no admin widgets for players')
  const map = player.find((i) => i.id === 'map')
  assert.ok(map.w >= 8 && map.h >= 7, 'the map is large')

  const admin = L.defaultLayout('admin', all)
  noOverlaps(admin)
  for (const id of ['server-health', 'pending-players', 'audit-log']) assert.ok(admin.some((i) => i.id === id), `admins see ${id}`)
  assert.equal(admin.find((i) => i.id === 'audit-log').y, 0, 'the admin widgets come first')

  const noMap = L.defaultLayout('player', (id) => id !== 'map' && id !== 'leaderboards')
  noOverlaps(noMap)
  assert.ok(!noMap.some((i) => i.id === 'map'))
  assert.equal(Math.min(...noMap.map((i) => i.y)), 0, 'what is left rises to the top')
  assert.equal(noMap.find((i) => i.id === 'online').y, 0, 'the online list moves up beside the clock')
})

test('the second screen: the map large on the left, the rest filling each row edge to edge', () => {
  const items = L.screenLayout(['season', 'online', 'leaderboards', 'event-feed', 'map', 'links'])
  noOverlaps(items)
  const map = items.find((i) => i.id === 'map')
  assert.deepEqual([map.x, map.y, map.w, map.h], [0, 0, 6, 2])
  const rows = new Map()
  for (const i of items) for (let y = i.y; y < i.y + i.h; y++) rows.set(y, (rows.get(y) ?? 0) + i.w)
  for (const [y, width] of rows) assert.equal(width, L.COLUMNS, `row ${y} is filled`)
  const three = L.screenLayout(['season', 'online', 'event-feed'])
  assert.deepEqual(three.map((i) => [i.x, i.y, i.w, i.h]), [[0, 0, 4, 1], [4, 0, 4, 1], [8, 0, 4, 1]])
  assert.deepEqual(L.screenLayout([]), [])
})

test('a layout saved by 1.4 is read as it was, and saved again with this version', () => {
  const old = JSON.stringify({
    dashboards: [{ id: 'd1', name: 'Mine', items: [{ id: 'season', x: 0, y: 0, w: 4, h: 4 }, { id: 'map', x: 4, y: 0, w: 8, h: 9 }, { id: 'gone-widget', x: 0, y: 4, w: 4, h: 3 }] }],
    active: 'd1',
    screen: null
  })
  const store = L.parseStore(old)
  assert.deepEqual(store.dashboards[0].items.map((i) => [i.id, i.x, i.y, i.w, i.h]), [
    ['season', 0, 0, 4, 4], ['map', 4, 0, 8, 9], ['gone-widget', 0, 4, 4, 3]
  ], 'positions and sizes kept; a widget this version lacks is kept too')
  const saved = JSON.parse(L.serialise(store))
  assert.equal(saved.v, L.STORE_VERSION)
  assert.deepEqual(L.parseStore(L.serialise(store)), store, 'saving and reading again changes nothing')
  const tiny = L.parseStore(JSON.stringify({ dashboards: [{ id: 'd1', name: 'x', items: [{ id: 'map', x: 0, y: 0, w: 2, h: 2 }] }] }))
  const m = tiny.dashboards[0].items[0]
  assert.deepEqual([m.w, m.h], [L.SIZES.map.minW, L.SIZES.map.minH], 'a widget smaller than it may be grows to its smallest')
})
