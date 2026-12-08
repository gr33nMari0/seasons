// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// QR codes drawn in the browser (M13), for the presenter's "join from your phone" link: no
// third-party service sees the address. Byte mode, error correction level M, versions 1 to 10
// (up to 213 bytes), the mask with the lowest penalty, as ISO/IEC 18004 describes. Pure, so
// Node's test runner checks it.

// Per version 1..10 at level M: error correction codewords per block, and the number of blocks.
const ECC_PER_BLOCK = [0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26]
const BLOCKS = [0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5]
const ALIGNMENT = [[], [], [6, 18], [6, 22], [6, 26], [6, 30], [6, 34], [6, 22, 38], [6, 24, 42], [6, 26, 46], [6, 28, 50]]

/** How many data modules a version has once the patterns are placed. */
function rawModules (version) {
  let result = (16 * version + 128) * version + 64
  if (version >= 2) {
    const n = Math.floor(version / 7) + 2
    result -= (25 * n - 10) * n - 55
    if (version >= 7) result -= 36
  }
  return result
}

const dataCodewords = (v) => Math.floor(rawModules(v) / 8) - ECC_PER_BLOCK[v] * BLOCKS[v]

// Reed-Solomon over GF(256), polynomial 0x11D.

function multiply (x, y) {
  let z = 0
  for (let i = 7; i >= 0; i--) {
    z = (z << 1) ^ ((z >>> 7) * 0x11d)
    z ^= ((y >>> i) & 1) * x
  }
  return z & 0xff
}

function divisor (degree) {
  const result = new Array(degree).fill(0)
  result[degree - 1] = 1
  let root = 1
  for (let i = 0; i < degree; i++) {
    for (let j = 0; j < result.length; j++) {
      result[j] = multiply(result[j], root)
      if (j + 1 < result.length) result[j] ^= result[j + 1]
    }
    root = multiply(root, 0x02)
  }
  return result
}

function remainder (data, div) {
  const result = new Array(div.length).fill(0)
  for (const b of data) {
    const factor = b ^ result.shift()
    result.push(0)
    div.forEach((coef, i) => { result[i] ^= multiply(coef, factor) })
  }
  return result
}

/** The data codewords with error correction, interleaved as the symbol holds them. */
function codewords (data, version) {
  const blocks = BLOCKS[version]
  const ecc = ECC_PER_BLOCK[version]
  const raw = Math.floor(rawModules(version) / 8)
  const shortBlocks = blocks - (raw % blocks)
  const shortLength = Math.floor(raw / blocks)
  const div = divisor(ecc)
  const all = []
  for (let i = 0, k = 0; i < blocks; i++) {
    const length = shortLength - ecc + (i < shortBlocks ? 0 : 1)
    const block = data.slice(k, k + length)
    k += length
    const check = remainder(block, div)
    if (i < shortBlocks) block.push(0)
    all.push(block.concat(check))
  }
  const out = []
  for (let i = 0; i < all[0].length; i++) {
    all.forEach((block, j) => {
      if (i !== shortLength - ecc || j >= shortBlocks) out.push(block[i])
    })
  }
  return out
}

/** The text's bytes with mode, count, terminator and padding, for the smallest version it fits. */
function encode (text) {
  const bytes = Array.from(new TextEncoder().encode(text))
  for (let version = 1; version <= 10; version++) {
    const countBits = version < 10 ? 8 : 16
    const capacity = dataCodewords(version) * 8
    const needed = 4 + countBits + bytes.length * 8
    if (needed > capacity) continue
    const bits = []
    const put = (value, length) => { for (let i = length - 1; i >= 0; i--) bits.push((value >>> i) & 1) }
    put(0b0100, 4)
    put(bytes.length, countBits)
    for (const b of bytes) put(b, 8)
    put(0, Math.min(4, capacity - bits.length))
    put(0, (8 - (bits.length % 8)) % 8)
    for (let pad = 0xec; bits.length < capacity; pad ^= 0xec ^ 0x11) put(pad, 8)
    const data = []
    for (let i = 0; i < bits.length; i += 8) data.push(bits.slice(i, i + 8).reduce((a, b) => (a << 1) | b, 0))
    return { version, data }
  }
  throw new RangeError('Too long for a QR code here')
}

/**
 * A QR code for text, as a square grid of booleans (true is dark), with no quiet zone.
 */
export function qr (text) {
  const { version, data } = encode(text)
  const size = version * 4 + 17
  const modules = Array.from({ length: size }, () => new Array(size).fill(false))
  const fixed = Array.from({ length: size }, () => new Array(size).fill(false))
  const set = (x, y, dark) => { modules[y][x] = dark; fixed[y][x] = true }

  // Finder patterns and separators.
  for (const [cx, cy] of [[3, 3], [size - 4, 3], [3, size - 4]]) {
    for (let dy = -4; dy <= 4; dy++) {
      for (let dx = -4; dx <= 4; dx++) {
        const x = cx + dx
        const y = cy + dy
        if (x < 0 || y < 0 || x >= size || y >= size) continue
        const d = Math.max(Math.abs(dx), Math.abs(dy))
        set(x, y, d !== 2 && d !== 4)
      }
    }
  }
  // Timing patterns.
  for (let i = 0; i < size; i++) {
    if (!fixed[6][i]) set(i, 6, i % 2 === 0)
    if (!fixed[i][6]) set(6, i, i % 2 === 0)
  }
  // Alignment patterns.
  const at = ALIGNMENT[version]
  for (const ay of at) {
    for (const ax of at) {
      if ((ax === 6 && ay === 6) || (ax === 6 && ay === at[at.length - 1]) || (ay === 6 && ax === at[at.length - 1])) continue
      for (let dy = -2; dy <= 2; dy++) {
        for (let dx = -2; dx <= 2; dx++) set(ax + dx, ay + dy, Math.max(Math.abs(dx), Math.abs(dy)) !== 1)
      }
    }
  }
  // Reserve the format areas, and the dark module.
  const formatSpots = (bits) => {
    for (let i = 0; i <= 5; i++) set(8, i, ((bits >>> i) & 1) !== 0)
    set(8, 7, ((bits >>> 6) & 1) !== 0)
    set(8, 8, ((bits >>> 7) & 1) !== 0)
    set(7, 8, ((bits >>> 8) & 1) !== 0)
    for (let i = 9; i < 15; i++) set(14 - i, 8, ((bits >>> i) & 1) !== 0)
    for (let i = 0; i < 8; i++) set(size - 1 - i, 8, ((bits >>> i) & 1) !== 0)
    for (let i = 8; i < 15; i++) set(8, size - 15 + i, ((bits >>> i) & 1) !== 0)
    set(8, size - 8, true)
  }
  formatSpots(0)
  // Version information, from 7 up.
  if (version >= 7) {
    let rem = version
    for (let i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1f25)
    const bits = (version << 12) | rem
    for (let i = 0; i < 18; i++) {
      const dark = ((bits >>> i) & 1) !== 0
      const a = size - 11 + (i % 3)
      const b = Math.floor(i / 3)
      set(a, b, dark)
      set(b, a, dark)
    }
  }
  // The codewords, in the zigzag.
  const all = codewords(data, version)
  let i = 0
  for (let right = size - 1; right >= 1; right -= 2) {
    if (right === 6) right = 5
    for (let vert = 0; vert < size; vert++) {
      for (let j = 0; j < 2; j++) {
        const x = right - j
        const upward = ((right + 1) & 2) === 0
        const y = upward ? size - 1 - vert : vert
        if (!fixed[y][x] && i < all.length * 8) {
          modules[y][x] = ((all[i >>> 3] >>> (7 - (i & 7))) & 1) !== 0
          i++
        }
      }
    }
  }
  // The mask with the lowest penalty.
  const masks = [
    (x, y) => (x + y) % 2 === 0,
    (x, y) => y % 2 === 0,
    (x, y) => x % 3 === 0,
    (x, y) => (x + y) % 3 === 0,
    (x, y) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2 === 0,
    (x, y) => ((x * y) % 2) + ((x * y) % 3) === 0,
    (x, y) => (((x * y) % 2) + ((x * y) % 3)) % 2 === 0,
    (x, y) => (((x + y) % 2) + ((x * y) % 3)) % 2 === 0
  ]
  const apply = (mask) => {
    for (let y = 0; y < size; y++) {
      for (let x = 0; x < size; x++) if (!fixed[y][x] && masks[mask](x, y)) modules[y][x] = !modules[y][x]
    }
  }
  const format = (mask) => {
    const value = (0 << 3) | mask // level M is 00
    let rem = value
    for (let k = 0; k < 10; k++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537)
    return ((value << 10) | rem) ^ 0x5412
  }
  let best = 0
  let lowest = Infinity
  for (let mask = 0; mask < 8; mask++) {
    apply(mask)
    formatSpots(format(mask))
    const p = penalty(modules)
    if (p < lowest) { lowest = p; best = mask }
    apply(mask)
  }
  apply(best)
  formatSpots(format(best))
  return modules
}

/** The standard's penalty for a symbol, lower is easier to read. */
function penalty (m) {
  const size = m.length
  let result = 0
  const line = (get) => {
    let run = 1
    for (let i = 1; i < size; i++) {
      if (get(i) === get(i - 1)) {
        run++
        if (run === 5) result += 3
        else if (run > 5) result++
      } else run = 1
    }
  }
  for (let y = 0; y < size; y++) line((x) => m[y][x])
  for (let x = 0; x < size; x++) line((y) => m[y][x])
  for (let y = 0; y < size - 1; y++) {
    for (let x = 0; x < size - 1; x++) {
      const c = m[y][x]
      if (c === m[y][x + 1] && c === m[y + 1][x] && c === m[y + 1][x + 1]) result += 3
    }
  }
  const pattern = [true, false, true, true, true, false, true, false, false, false, false]
  const reversed = [...pattern].reverse()
  for (let y = 0; y < size; y++) {
    for (let x = 0; x + 11 <= size; x++) {
      const row = (p) => p.every((v, k) => m[y][x + k] === v)
      const col = (p) => p.every((v, k) => m[x + k][y] === v)
      if (row(pattern) || row(reversed)) result += 40
      if (col(pattern) || col(reversed)) result += 40
    }
  }
  let dark = 0
  for (const row of m) for (const v of row) if (v) dark++
  const total = size * size
  result += Math.floor(Math.abs(dark * 20 - total * 10) / total) * 10
  return result
}
