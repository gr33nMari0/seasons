// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// The season picker in scenarios (M13): two past seasons with spawns, a coarse map so the survey
// is quick, and the dashboard's picker API with its CSRF token.
import { SECOND, assert } from './context.mjs'
import { WebClient, login } from './web.mjs'

/** Seasons 1 and 2 on record with spawns, Season 2 being played, and a coarse, quick map. */
export async function twoSeasons (ctx, admin, { picker = {}, secrets = '' } = {}) {
  const settings = { resolution: 512, previewBudget: 400, preview: 64, ...picker }
  ctx.writeFile('plugins/Seasons/config.yml', 'schema-version: 1\npicker:\n' + Object.entries(settings).map(([k, v]) => `  ${k}: ${v}\n`).join(''))
  if (secrets) ctx.writeFile('plugins/Seasons/secrets.yml', `schema-version: 1\n${secrets}`)
  // The scenario world is flat, with no strongholds: these stand in for the generator's.
  ctx.writeFile('plugins/Seasons/scenario-strongholds.txt', '17000 3000\n0 -19000\n-17000 -12000\n20000 15000\n')
  // Before /season init, which makes the season's file only if there is none.
  ctx.writeFile('world/dimensions/minecraft/overworld/seasons/seasons/1.yml', 'schema-version: 1\nseason: 1\nspawn: { dimension: "minecraft:overworld", pos: [-18000, 70, 0], yaw: 0 }\n')
  ctx.writeFile('world/dimensions/minecraft/overworld/seasons/seasons/2.yml', 'schema-version: 1\nseason: 2\nspawn: { dimension: "minecraft:overworld", pos: [0, 70, 18000], yaw: 0 }\n')
  await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
  await ctx.command(admin, '/season reload', /^Reloaded /)
  await ctx.command(admin, '/season spawn show 2', /^Season 2's spawn: 0, 70, 18000/)
}

/** Resolves once `check()` is true, asking again every half second; rejects after `timeoutMs`. */
export function until (ctx, check, timeoutMs = 30 * SECOND, what = 'the condition') {
  return ctx.eventually(async () => {
    if (!(await check())) throw new Error(`not yet: ${what}`)
    return true
  }, timeoutMs)
}

/** Opens the picker and waits for its map's survey, strongholds and all. */
export async function openPicker (ctx, admin) {
  await ctx.command(admin, '/season pick open', /^The picker for Season 3 is open\./)
  await ctx.command(admin, '/season pick status', /^Picker map: surveyed: \d+ strongholds/, 5 * SECOND)
    .catch(() => until(ctx, async () => /surveyed: \d+ strongholds/.test(await ctx.command(admin, '/season pick status', /^Picker map: /)), 120 * SECOND, 'the survey'))
}

/** A player logged in on the dashboard, with the token writes need. */
export async function player (ctx, bot) {
  const client = new WebClient(ctx)
  await login(ctx, bot, client)
  const config = await client.get('/api/v1/dashboard')
  const csrf = config.json.viewer.csrf
  assert(csrf, 'a CSRF token for a player')
  const json = (body) => ({ headers: { 'Content-Type': 'application/json', 'X-Seasons-CSRF': csrf }, body: JSON.stringify(body) })
  return {
    client,
    csrf,
    view: async () => (await client.get('/api/v1/picker')).json,
    verdict: async (x, z) => (await client.get(`/api/v1/picker/verdict?x=${x}&z=${z}`)).json,
    pin: (x, z, name) => client.post('/api/v1/picker/pins', json({ x, z, name })),
    vote: (choices) => client.post('/api/v1/picker/ballot', json({ choices })),
    moderate: (action, args = []) => client.post('/api/v1/admin/picker', json({ action, args })),
    post: (path, body) => client.post(path, json(body))
  }
}

/** The middle of the first patch of good land the picker shows. */
export function goodSpot (view) {
  const patch = view.patches.find((p) => p[0] === 'good')
  assert(patch, `some good land: ${JSON.stringify(view.patches.slice(0, 5))}`)
  return [Math.round((patch[1] + patch[3]) / 2), Math.round((patch[2] + patch[4]) / 2)]
}

/** The middle of the first patch far from every stronghold, if the ring has one. */
export function farSpot (view) {
  const patch = view.patches.find((p) => p[0] === 'far')
  return patch ? [Math.round((patch[1] + patch[3]) / 2), Math.round((patch[2] + patch[4]) / 2)] : null
}
