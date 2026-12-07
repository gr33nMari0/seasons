// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The Seasons picker's BlueMap addon (M13), written here by Seasons. When this map is framed by
// the Seasons dashboard, it tells the dashboard where the map was clicked and where the camera is,
// posting only to the dashboard's own address, and it takes messages only from that address and
// only from the frame's parent. Opened on its own, it does nothing.
//
// Messages to the dashboard: { source: 'seasons-bluemap', version: 1, type, ... }
//   ready                      the addon is listening
//   click   { x, z }           a block on the map was clicked (long-pressed on a phone)
//   camera  { x, z, distance, view }   where the camera is, at most a few times a second
// Messages from the dashboard: { source: 'seasons-dashboard', version: 1, type, ... }
//   fly     { x, z, distance? }        move the camera over a spot
//   view    { view: 'flat' | 'perspective' | 'free' }
//   verdict { x, z, title, lines: [text] }   a popup at a spot, plain text only
//   clear                      take the popup down
(function () {
  'use strict'
  var ORIGIN = '__SEASONS_DASHBOARD_ORIGIN__'
  var VERSION = 1
  if (!ORIGIN || window.parent === window) return

  function app () { return window.bluemap }
  function post (type, data) {
    var message = { source: 'seasons-bluemap', version: VERSION, type: type }
    for (var key in data) message[key] = data[key]
    window.parent.postMessage(message, ORIGIN)
  }

  var popup = null
  function clear () {
    if (popup && popup.parentNode) popup.parentNode.removeChild(popup)
    popup = null
  }
  function show (title, lines) {
    clear()
    popup = document.createElement('div')
    popup.className = 'seasons-picker-popup'
    var heading = document.createElement('strong')
    heading.textContent = String(title || '')
    popup.appendChild(heading)
    ;(Array.isArray(lines) ? lines : []).slice(0, 8).forEach(function (line) {
      var p = document.createElement('p')
      p.textContent = String(line)
      popup.appendChild(p)
    })
    document.body.appendChild(popup)
  }

  function camera () {
    var bm = app()
    var controls = bm && bm.mapViewer && bm.mapViewer.controlsManager
    if (!controls || !controls.position) return null
    return { x: Math.round(controls.position.x), z: Math.round(controls.position.z), distance: Math.round(controls.distance || 0) }
  }

  window.addEventListener('message', function (event) {
    if (event.origin !== ORIGIN || event.source !== window.parent) return
    var m = event.data
    if (!m || m.source !== 'seasons-dashboard' || m.version !== VERSION) return
    var bm = app()
    var controls = bm && bm.mapViewer && bm.mapViewer.controlsManager
    if (m.type === 'fly' && controls && isFinite(m.x) && isFinite(m.z)) {
      controls.position.x = Number(m.x)
      controls.position.z = Number(m.z)
      if (isFinite(m.distance)) controls.distance = Number(m.distance)
    } else if (m.type === 'view' && bm) {
      if (m.view === 'flat' && bm.setFlatView) bm.setFlatView()
      else if (m.view === 'perspective' && bm.setPerspectiveView) bm.setPerspectiveView()
      else if (m.view === 'free' && bm.setFreeFlight) bm.setFreeFlight()
    } else if (m.type === 'verdict') {
      show(m.title, m.lines)
    } else if (m.type === 'clear') {
      clear()
    }
  })

  function hook () {
    var bm = app()
    if (!bm || !bm.events) { setTimeout(hook, 500); return }
    bm.events.addEventListener('bluemapMapInteraction', function (event) {
      var detail = event.detail || {}
      var hit = detail.hit || (detail.data && detail.data.hit)
      var point = hit && hit.point
      if (!point) return
      post('click', { x: Math.floor(point.x), z: Math.floor(point.z) })
    })
    var last = ''
    setInterval(function () {
      var at = camera()
      if (!at) return
      var bmNow = app()
      at.view = bmNow && bmNow.appState && bmNow.appState.controls ? String(bmNow.appState.controls.state || '') : ''
      var key = JSON.stringify(at)
      if (key !== last) { last = key; post('camera', at) }
    }, 400)
    post('ready', {})
  }
  hook()
})()
