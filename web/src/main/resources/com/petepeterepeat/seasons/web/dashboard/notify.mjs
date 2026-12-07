// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Notifications (M13): the dashboard installs as an app, and a logged-in player may turn on
// notifications for this device: the season picker opening, a vote about to close, Homecoming and
// the calendar's events. Off by default, and off again with one tap. The page asks the browser's
// own push service; the server only ever sees the subscription.
import { get, send } from './api.mjs'
import { el } from './dom.mjs'

/** A base64url string as bytes, for the browser's subscribe call. */
export function keyBytes (text) {
  const padded = text.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - (text.length % 4)) % 4)
  const raw = atob(padded)
  return Uint8Array.from(raw, (c) => c.charCodeAt(0))
}

function supported () {
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window
}

async function registration () {
  return navigator.serviceWorker.register('/sw.js', { scope: '/' })
}

/** A button that turns this device's notifications on or off; null when they can't be had. */
export function notifyButton (app) {
  if (app.viewer().kind !== 'player' || !supported()) return null
  const button = el('button', { type: 'button', class: 'button small', data: { action: 'notify' }, 'aria-pressed': 'false', hidden: true }, app.t('notify.turn-on'))
  const status = el('span', { class: 'quiet small', role: 'status' })
  const node = el('span', { class: 'notify' }, button, status)
  let key = null
  const show = (on) => {
    button.setAttribute('aria-pressed', String(on))
    button.textContent = app.t(on ? 'notify.turn-off' : 'notify.turn-on')
  }
  ;(async () => {
    const r = await get('/api/v1/push')
    if (r.status !== 200 || !r.json?.enabled || !r.json.key) return
    key = r.json.key
    button.hidden = false
    const reg = await navigator.serviceWorker.getRegistration('/')
    const sub = reg ? await reg.pushManager.getSubscription() : null
    show(Boolean(sub))
  })().catch(() => {})
  button.addEventListener('click', async () => {
    try {
      const reg = await registration()
      const existing = await reg.pushManager.getSubscription()
      if (existing) {
        await send('/api/v1/push/unsubscribe', { endpoint: existing.endpoint }, app.viewer().csrf)
        await existing.unsubscribe()
        show(false)
        status.textContent = app.t('notify.turned-off')
        return
      }
      if ((await Notification.requestPermission()) !== 'granted') {
        status.textContent = app.t('notify.denied')
        return
      }
      const sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(key) })
      const r = await send('/api/v1/push/subscribe', sub.toJSON(), app.viewer().csrf)
      if (r.status === 200) {
        show(true)
        status.textContent = app.t('notify.turned-on')
      } else {
        await sub.unsubscribe()
        status.textContent = app.t('notify.failed')
      }
    } catch {
      status.textContent = app.t('notify.failed')
    }
  })
  return node
}
