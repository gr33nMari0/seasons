// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The dashboard's one tooltip (M10, L4). A trigger is a button, so the keyboard reaches it: focus
// shows its tip and moving on hides it; a mouse shows it while over the trigger; a tap on a touch
// screen opens and closes it; Escape closes it. The tip's text is its trigger's description
// (aria-describedby), so a screen reader reads it with the trigger, shown or not. The tip is placed
// next to its trigger through the CSSOM (--tip-x, --tip-y), never an inline style, and is fixed to
// the window so a scrolling card never cuts it off.
import { el, px } from './dom.mjs'

let ids = 0
const open = new Set()

/** Closes every tip that's open. */
export function closeAll () {
  for (const t of [...open]) t.hide()
}

function place (trigger, tip) {
  const r = trigger.getBoundingClientRect()
  const width = Math.min(288, window.innerWidth - 32)
  const x = Math.max(16, Math.min(r.left, window.innerWidth - width - 16))
  const below = r.bottom + 6
  tip.style.setProperty('--tip-x', `${Math.round(x)}px`)
  tip.style.setProperty('--tip-y', `${Math.round(below)}px`)
  tip.style.setProperty('--tip-w', `${Math.round(width)}px`)
  // Above the trigger when there's no room below it.
  const h = tip.offsetHeight
  if (below + h > window.innerHeight - 8 && r.top - h - 6 > 8) tip.style.setProperty('--tip-y', `${Math.round(r.top - h - 6)}px`)
}

/**
 * Attaches a tip to a trigger (a button or other focusable element) and returns the trigger.
 *
 * @param text what the tip says, from messages.yml (app.t)
 */
export function attachTip (trigger, text) {
  const id = `tip-${++ids}`
  const tip = el('span', { class: 'tip', id, role: 'tooltip', hidden: true }, text)
  trigger.dataset.tip = id
  trigger.setAttribute('aria-describedby', [trigger.getAttribute('aria-describedby'), id].filter(Boolean).join(' '))
  const state = {
    show () {
      if (!tip.isConnected) (trigger.closest('.widget') ?? document.body).append(tip)
      for (const other of [...open]) if (other !== state) other.hide()
      tip.hidden = false
      open.add(state)
      place(trigger, tip)
    },
    hide () {
      tip.hidden = true
      open.delete(state)
    }
  }
  let pointer = null
  let before = false
  trigger.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') state.show() })
  trigger.addEventListener('pointerleave', (e) => { if (e.pointerType === 'mouse' && document.activeElement !== trigger) state.hide() })
  trigger.addEventListener('pointerdown', (e) => { pointer = e.pointerType; before = !tip.hidden })
  trigger.addEventListener('focus', () => { if (!pointer) state.show() })
  trigger.addEventListener('blur', () => { pointer = null; state.hide() })
  trigger.addEventListener('click', (e) => {
    e.preventDefault()
    if (pointer === 'mouse') {
      state.show()
    } else if (pointer) {
      // A tap: open what was closed, close what was open.
      if (before) state.hide()
      else state.show()
    } else if (tip.hidden) {
      state.show()
    } else {
      state.hide()
    }
    pointer = null
  })
  trigger.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !tip.hidden) { e.stopPropagation(); state.hide() } })
  // The tip goes with its trigger: kept in the trigger's card, or the page while it isn't in one.
  queueMicrotask(() => { if (!tip.isConnected) trigger.after(tip) })
  return trigger
}

/**
 * A label with a tip: the label and a small (i), as one button.
 *
 * @param label what the button shows
 * @param text what the tip says
 */
export function tipped (label, text, cls = null) {
  return attachTip(el('button', { type: 'button', class: ['tip-trigger', cls] }, label, px('info')), text)
}

document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeAll() })
window.addEventListener('scroll', closeAll, { passive: true, capture: true })
window.addEventListener('resize', closeAll)
document.addEventListener('pointerdown', (e) => {
  for (const t of [...open]) if (!e.target.closest?.('.tip-trigger, .tip')) t.hide()
})
