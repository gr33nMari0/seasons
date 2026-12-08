// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The messages between the dashboard and Seasons' BlueMap addon (M13). The addon draws the season
// picker inside BlueMap; framed here, it asks this page, which holds the login, to make its picker
// requests. This page only hears the framed map, from the map's own address, in this format; only
// posts to that address; and only passes on requests for the picker's own paths. The addon's side
// is integrations/.../bluemap/seasons-picker.js. Pure, so Node's test runner checks it.

/** The messages between this page and the BlueMap addon carry this version. */
export const BRIDGE_VERSION = 2

/** Whether a message is one the addon sent, from the framed map's own address. */
export function fromAddon (event, frame, mapOrigin) {
  const m = event.data
  return Boolean(frame && event.source === frame.contentWindow && event.origin === mapOrigin &&
    m && m.source === 'seasons-bluemap' && m.version === BRIDGE_VERSION)
}

/** A message to the addon. */
export function toAddon (type, data = {}) {
  return { source: 'seasons-dashboard', version: BRIDGE_VERSION, type, ...data }
}

const READS = [/^\/api\/v1\/picker$/, /^\/api\/v1\/picker\/status$/, /^\/api\/v1\/picker\/biomes$/, /^\/api\/v1\/picker\/verdict\?x=-?\d{1,8}&z=-?\d{1,8}$/]
const WRITES = [/^\/api\/v1\/picker\/pins$/, /^\/api\/v1\/picker\/pins\/[a-z0-9]{1,8}\/remove$/, /^\/api\/v1\/picker\/ballot$/]

/** Whether this page passes on an addon's request: the picker's own paths, and nothing else. */
export function allowedRequest (method, path) {
  if (typeof path !== 'string') return false
  if (method === 'GET') return READS.some((r) => r.test(path))
  if (method === 'POST') return WRITES.some((r) => r.test(path))
  return false
}
