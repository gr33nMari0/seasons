// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// A134 (M12). A player downloads their own data as a zip, once an hour, and nobody else's; an admin
// writes a Seasons bundle of the season that verify accepts; and /web yearbook writes the season's
// yearbook, which the dashboard serves, loading nothing from another site, with a player who keeps
// their recaps private named but without their figures.
import { SECOND, assert } from '../lib/context.mjs'
import { dashboard } from '../lib/browser.mjs'
import { WebClient, login, uuid } from '../lib/web.mjs'

export default {
  name: 'a134-export-and-yearbook',
  async run (ctx) {
    const admin = await ctx.admin()
    const alex = await ctx.join('Alex')
    const sam = await ctx.join('Sam')
    await dashboard(ctx, admin)
    await ctx.command(admin, '/season init 2', /^Recorded Season 2 /)
    const ready = ctx.waitForMessages(alex, /^Season 2's recaps are ready\./, 60 * SECOND)
    await ctx.command(admin, '/season end --now', /^Ending Season 2 now/)
    await ready
    await ctx.command(sam, '/web recap private', /^Your season recaps are now private/)

    // Alex's own data, once an hour; not Sam's.
    const client = new WebClient(ctx)
    await login(ctx, alex, client)
    assert((await client.get(`/api/v1/players/${uuid('Sam')}/export`)).status === 403, 'not someone else\'s')
    const zip = await client.get(`/api/v1/players/${uuid('Alex')}/export`)
    assert(zip.status === 200 && zip.headers.get('content-type') === 'application/zip', `a zip: ${zip.status}`)
    assert(/attachment; filename="seasons-Alex\.zip"/.test(zip.headers.get('content-disposition') ?? ''), 'downloaded as a file')
    assert((await client.get(`/api/v1/players/${uuid('Alex')}/export`)).status === 429, 'once an hour')

    // A bundle of the season, checked.
    const done = await ctx.command(admin, '/season export 2', /^Wrote plugins\/Seasons\/exports\/seasons-s2-/, 30 * SECOND)
    const name = /seasons-s2-[0-9-]+\.zip/.exec(done)[0]
    await ctx.command(admin, `/season export verify ${name}`, /is whole: \d+ files match their checksums\./, 30 * SECOND)

    // The yearbook.
    await ctx.command(admin, '/web yearbook 2', /^Wrote Season 2's yearbook: \d+ pages/, 30 * SECOND)
    const index = await client.get('/yearbook/2/')
    assert(index.status === 200 && /Season 2 yearbook/.test(index.text), `the yearbook's page: ${index.status}`)
    assert(!/(src|href)="(https?:)?\/\//.test(index.text), 'nothing loaded from another site')
    const samPage = await client.get(`/yearbook/2/players/${uuid('Sam')}.html`)
    assert(samPage.status === 200 && /keeps their figures private/.test(samPage.text), 'Sam is named, without figures')
    const alexPage = await client.get(`/yearbook/2/players/${uuid('Alex')}.html`)
    assert(alexPage.status === 200 && /The season in figures/.test(alexPage.text), 'Alex\'s figures are in it')
    assert((await client.get('/yearbook/2/../../web.yml')).status === 404, 'nothing outside the yearbook')
    assert((await client.get('/yearbook/2/style.css')).status === 200, 'its styles')
  }
}
