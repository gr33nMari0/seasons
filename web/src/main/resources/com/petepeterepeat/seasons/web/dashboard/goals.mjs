// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// My goals (M10 plan, R4): what a player pins from the explorer, the checklists and the firsts
// board, kept in this browser only (nothing is saved on the server), with a share code that
// carries them to another browser. Pure, so Node's test runner checks it.

/** Where this browser keeps the goals: per dashboard, as browsers keep storage per site. */
export const GOALS_KEY = 'seasons.goals.v1'

/** The most goals kept, so a share code stays short enough to paste. */
export const MAX_GOALS = 40

const KINDS = ['first', 'advancement', 'biome']

/** One goal made whole, or null: { kind, id, label }. */
function clean (g) {
  if (!g || !KINDS.includes(g.kind) || typeof g.id !== 'string' || !g.id || g.id.length > 120) return null
  return { kind: g.kind, id: g.id, label: String(g.label ?? g.id).slice(0, 80) }
}

/** The goals a stored text holds; none if it's missing or unreadable. */
export function parseGoals (text) {
  try {
    const list = JSON.parse(text ?? '[]')
    return Array.isArray(list) ? dedupe(list.map(clean).filter(Boolean)) : []
  } catch {
    return []
  }
}

export const serialiseGoals = (goals) => JSON.stringify(goals.map(clean).filter(Boolean))

const keyOf = (g) => `${g.kind} ${g.id}`

function dedupe (goals) {
  const seen = new Set()
  return goals.filter((g) => !seen.has(keyOf(g)) && seen.add(keyOf(g))).slice(0, MAX_GOALS)
}

export const pinned = (goals, g) => goals.some((x) => keyOf(x) === keyOf(g))

/** Pins a goal, or unpins it if it's pinned. */
export function toggle (goals, g) {
  const one = clean(g)
  if (!one) return goals
  return pinned(goals, one) ? goals.filter((x) => keyOf(x) !== keyOf(one)) : dedupe([...goals, one])
}

/** Goals from two lists, those of the first first. */
export const merge = (a, b) => dedupe([...a, ...b])

/** A share code: the goals as URL-safe base64 of [kind, id, label] triples. */
export function shareCode (goals) {
  const json = JSON.stringify(goals.map((g) => [KINDS.indexOf(g.kind), g.id, g.label]))
  const bytes = new TextEncoder().encode(json)
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

/** The goals a share code holds, or null if it isn't one. */
export function fromShareCode (code) {
  try {
    const b64 = String(code).trim().replace(/-/g, '+').replace(/_/g, '/')
    const binary = atob(b64 + '='.repeat((4 - (b64.length % 4)) % 4))
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0))
    const list = JSON.parse(new TextDecoder().decode(bytes))
    if (!Array.isArray(list)) return null
    return dedupe(list.map(([k, id, label]) => clean({ kind: KINDS[k], id, label })).filter(Boolean))
  } catch {
    return null
  }
}

/**
 * Whether a goal is done, and how: 'done' (yours), 'claimed' (a first someone has), or null.
 *
 * @param progress your own progress, { advancements: { id: { done, awarded } } }, or null
 * @param firsts the firsts board, { claimed: [{ key, player }] }, or null
 * @param me your uuid
 */
export function state (goal, { progress = null, firsts = null, me = null } = {}) {
  if (goal.kind === 'first') {
    const claim = firsts?.claimed?.find((f) => f.key === goal.id)
    if (!claim) return null
    return claim.player?.uuid === me ? 'done' : 'claimed'
  }
  if (goal.kind === 'advancement') return progress?.advancements?.[goal.id]?.done ? 'done' : null
  if (goal.kind === 'biome') {
    const time = progress?.advancements?.['minecraft:adventure/adventuring_time']
    return time?.awarded?.includes(goal.id) ? 'done' : null
  }
  return null
}
