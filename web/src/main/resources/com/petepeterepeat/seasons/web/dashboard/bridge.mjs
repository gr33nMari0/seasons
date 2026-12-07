// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The messages between the dashboard and Seasons' BlueMap addon (M13): the dashboard only hears
// the framed map, from its own address, in this format; and it only posts to that address. The
// addon's side is integrations/.../bluemap/seasons-picker.js. Pure, so Node's test runner checks it.

/** The messages between this page and the BlueMap addon carry this version. */
export const BRIDGE_VERSION = 1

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
