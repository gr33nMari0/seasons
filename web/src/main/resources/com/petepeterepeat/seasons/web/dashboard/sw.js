// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The Seasons dashboard's service worker (M13): it shows the notifications a player turned on and
// opens the dashboard when one is tapped. It caches nothing and reads nothing else.
'use strict'

self.addEventListener('push', (event) => {
  let data = {}
  try {
    data = event.data ? event.data.json() : {}
  } catch {}
  const title = String(data.title || 'Seasons')
  const url = typeof data.url === 'string' && data.url.startsWith('/') ? data.url : '/'
  event.waitUntil(self.registration.showNotification(title, {
    body: String(data.body || ''),
    icon: '/app/design/art/logo-tile.svg',
    data: { url }
  }))
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const url = event.notification.data && event.notification.data.url ? event.notification.data.url : '/'
  event.waitUntil(self.clients.matchAll({ type: 'window' }).then((open) => {
    for (const c of open) {
      if (new URL(c.url).origin === self.location.origin && 'focus' in c) {
        c.navigate(url)
        return c.focus()
      }
    }
    return self.clients.openWindow(url)
  }))
})
