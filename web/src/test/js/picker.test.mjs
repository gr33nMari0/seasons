// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The season picker's pure parts (M13): the QR code, read back here by a small decoder; the map's
// coordinates; and the BlueMap bridge's checks on who a message is from. Drawing the views is
// checked in a real browser by the a116 scenario.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { module } from './paths.mjs'

const { qr } = await module('qr.mjs')
const M = await module('pickmap.mjs')
const P = await module('bridge.mjs')

const MASKS = [
  (x, y) => (x + y) % 2 === 0,
  (x, y) => y % 2 === 0,
  (x, y) => x % 3 === 0,
  (x, y) => (x + y) % 3 === 0,
  (x, y) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2 === 0,
  (x, y) => ((x * y) % 2) + ((x * y) % 3) === 0,
  (x, y) => (((x * y) % 2) + ((x * y) % 3)) % 2 === 0,
  (x, y) => (((x + y) % 2) + ((x * y) % 3)) % 2 === 0
]

/** Reads a single-block, version 1 to 3, byte-mode symbol back to its text. */
function decode (m) {
  const size = m.length
  const version = (size - 17) / 4
  let bits = 0
  for (let i = 0; i <= 5; i++) bits |= (m[i][8] ? 1 : 0) << i
  bits |= (m[7][8] ? 1 : 0) << 6
  bits |= (m[8][8] ? 1 : 0) << 7
  bits |= (m[8][7] ? 1 : 0) << 8
  for (let i = 9; i < 15; i++) bits |= (m[8][14 - i] ? 1 : 0) << i
  const format = bits ^ 0x5412
  assert.equal(format >>> 13, 0, 'error correction level M')
  const mask = (format >>> 10) & 7
  const fixed = Array.from({ length: size }, () => new Array(size).fill(false))
  const mark = (x0, y0, w, h) => { for (let y = y0; y < y0 + h; y++) for (let x = x0; x < x0 + w; x++) if (x >= 0 && y >= 0 && x < size && y < size) fixed[y][x] = true }
  mark(0, 0, 9, 9); mark(size - 8, 0, 8, 9); mark(0, size - 8, 9, 8)
  mark(6, 0, 1, size); mark(0, 6, size, 1)
  if (version >= 2) { const a = 4 * version + 10; mark(a - 2, a - 2, 5, 5) }
  const out = []
  for (let right = size - 1; right >= 1; right -= 2) {
    if (right === 6) right = 5
    for (let vert = 0; vert < size; vert++) {
      for (let j = 0; j < 2; j++) {
        const x = right - j
        const y = ((right + 1) & 2) === 0 ? size - 1 - vert : vert
        if (!fixed[y][x]) out.push(m[y][x] !== MASKS[mask](x, y))
      }
    }
  }
  const read = (at, n) => { let v = 0; for (let i = 0; i < n; i++) v = (v << 1) | (out[at + i] ? 1 : 0); return v }
  assert.equal(read(0, 4), 0b0100, 'byte mode')
  const length = read(4, 8)
  const bytes = []
  for (let i = 0; i < length; i++) bytes.push(read(12 + i * 8, 8))
  return new TextDecoder().decode(Uint8Array.from(bytes))
}

test('a QR code carries the link and reads back', () => {
  for (const text of ['https://seasons.example.com/pick', 'https://a.example/pick', 'HELLO']) {
    const m = qr(text)
    assert.ok([21, 25, 29].includes(m.length), `small enough for ${text}`)
    assert.equal(decode(m), text)
  }
})

test('a QR code has its finder patterns and the dark module', () => {
  const m = qr('https://seasons.example.com/pick')
  const size = m.length
  for (const [cx, cy] of [[3, 3], [size - 4, 3], [3, size - 4]]) {
    assert.ok(m[cy][cx], 'the centre is dark')
    assert.ok(!m[cy][cx + 2], 'the ring inside is light')
    assert.ok(m[cy][cx + 3], 'the edge is dark')
  }
  assert.ok(m[size - 8][8])
})

test('longer links take a larger version, up to the limit', () => {
  assert.ok(qr('https://seasons.example.com/' + 'x'.repeat(150)).length > 29)
  assert.throws(() => qr('x'.repeat(400)), RangeError)
})

test('the map turns world blocks into the canvas and back', () => {
  const view = { cx: 100, cz: -50, scale: 0.5, width: 800, height: 600 }
  assert.deepEqual(M.toScreen(view, 100, -50), [400, 300])
  assert.deepEqual(M.toWorld(view, 400, 300), [100, -50])
  assert.deepEqual(M.toWorld(view, ...M.toScreen(view, 1234, -987)), [1234, -987])
  assert.equal(M.fitScale(26000, 520, 800), 0.01)
  assert.deepEqual(M.decodeRow([-1, 2, 0, 3, 1, 1]), [-1, -1, 0, 0, 0, 1])
})

test('only the framed map\'s own address, from the frame, in the bridge\'s format, is heard', () => {
  const frame = { contentWindow: {} }
  const ok = { source: frame.contentWindow, origin: 'https://map.example.com', data: { source: 'seasons-bluemap', version: 1, type: 'click', x: 1, z: 2 } }
  assert.ok(P.fromAddon(ok, frame, 'https://map.example.com'))
  assert.ok(!P.fromAddon({ ...ok, origin: 'https://evil.example' }, frame, 'https://map.example.com'))
  assert.ok(!P.fromAddon({ ...ok, source: {} }, frame, 'https://map.example.com'))
  assert.ok(!P.fromAddon({ ...ok, data: { ...ok.data, version: 2 } }, frame, 'https://map.example.com'))
  assert.ok(!P.fromAddon({ ...ok, data: { ...ok.data, source: 'other' } }, frame, 'https://map.example.com'))
  assert.deepEqual(P.toAddon('fly', { x: 5, z: 6 }), { source: 'seasons-dashboard', version: 1, type: 'fly', x: 5, z: 6 })
})
