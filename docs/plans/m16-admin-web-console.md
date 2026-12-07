# M16: admin web console, with the link manager (plan)

Status: **proposed**, 2026-12-05. Release 2.0.0. Pillars: 1 (effortless operation), 3 (trust).

Admins juggle chat commands for work that's better on a big screen: reviewing every link, drawing zones on a map, checking the setup, editing `web.yml`. This milestone makes the dashboard the admin's console. It is a **major version**, because the spec's "the web is read-only" decision ends here, and it needs its own threat model in `docs/security-review.md`.

Two ways of working, so a server can choose how far to trust the web:

- **Commands to paste** (always available). The page builds a command, and an admin pastes it in game, where they see what will change and confirm. The web writes nothing. This is enough on its own for most servers.
- **Writes from the web** (opt-in, off by default, `web.yml` `console.writes: true`). The page sends the change through an authenticated write API, and the admin confirms it in game, or with a fresh confirmation the plugin asks for. CSRF protection, a separate permission for each kind of change, rate limits, and an audit entry for everything.

Either way the world changes on the server thread, journalled and undoable, exactly as the same command would.

The ops-and-`when` fix that was planned with the link manager ships first, as 1.8.1 (`docs/plans/patch-1.8.1-link-ops.md`).

## 1. The link manager

An admin page, `/admin/links`, for holders of a new grant `seasons.web.admin.links` (a child of `seasons.web.admin`).

**What it shows.** Every link, as a list and on the Hall map:
- its id and name;
- its destination, landing and pair;
- each trigger, with its kind (block, area or floating text, and `use`, `step` or `both`) and where it is relative to the hub, never in world coordinates;
- its style, as players see it;
- who may take it and when, in words ("Everyone, after Homecoming; ops any time");
- whether a locked zone covers where it leads.

Filters cover destination, who, when, and broken links (a landing or destination that no longer exists).

**What it edits.** Everything the in-game editor does, for one link or several at once:
1. the destination and landing;
2. the name and style, with a preview in Minecraft's font;
3. who may take it: everyone, ops or a permission node;
4. when: always, after Homecoming, a stage, players of a season, or `--strict`;
5. pairing, unpairing and two-way;
6. each trigger's kind, and removing a trigger.

Adding a trigger needs a block or area in the world, so it stays in game; the page shows the command to run while standing there.

**What it hands back** (paste mode):
- **A link code**, `/hof link paste SLK1-…`. It holds the changed fields of one or more links, compact (binary, base64url), versioned and checksummed, as M11's zone codes are. It carries a fingerprint of each link as the page saw it, so a paste is refused, with the difference, if the link changed in game since.
- **An access number**, for who-and-when only, short enough to type, in the spirit of Unix permission digits: `/hof link access <link…> 214`.
  - The first digit is who: `1` everyone, `2` ops, `3` permission.
  - The second is when: `0` always, `1` after Homecoming, `2` Frontier, `3` Open, `4` players of a season, which takes the season after a dot (`214.2`).
  - The third is flags added up: `1` strict, `2` hidden from the map.

  The page explains each digit, and so does tab completion. The words still work.

**In game,** a paste shows what will change, link by link, and applies it only on **Apply**, as one edit with an audit entry and `/hof undo`. A code can't place a block, move an item or reach beyond links.

**With writes on,** the page's **Apply** sends the same change. The plugin checks the fingerprints, applies it, and audits it under the admin's name.

## 2. The rest of the console

- **Zones on the map** (deferred from M11): draw and edit polygons on the dashboard's map, as a draft that locks nothing until it's confirmed. In paste mode it gives a zone code.
- **Over BlueMap,** using M13's BlueMap web addon and its message bridge, which resolves reading 396's spike:
  - click corners on BlueMap in 2D or 3D to draw a polygon, and drag them;
  - see the draft as a BlueMap area, as drafts already are, and its "covers" list (spawns, candidates, the Hall) beside it;
  - draw a box for a far-off build by clicking two corners, with the height range from the 3D view;
  - place and move named points and waypoints (`/hof point`, `/season marker`), and see a link's landing;
  - the same actions for the season picker's areas (moving the ring, excluding a region by hand).

  Every one of these ends as a code to paste, or, with `console.writes` on, an apply that's confirmed and audited. BlueMap only shows where the admin clicks; Seasons computes and checks the shapes.
- **Setup checklist**, with "fix it" buttons where a fix is a command.
- **`web.yml` editor**, with validation and the diff of what changes.
- **Hall overview for admins:** cells, owners, anchors missing, and the same map and plans as 1.8.0's, with actions such as assigning, gating and placeholders.
- **Live Hall controls,** once M14 exists: displays and cell moves, previewed on the plan.
- **Discord login for the dashboard** (moved from M13, questions 465): an optional sign-in with Discord beside the device code, once a player has linked their Discord account in game. It needs a Discord application whose client secret goes in Seasons Web's `secrets.yml`.

## 3. API and web

- **Seasons API 2.0:** read views for admin data (`hallLinks()` with fingerprints, zones' shapes for admins only, galleries' anchors), and a write port (`apply(Change, Actor)`) that the plugin validates, journals and audits. Every write kind has its own permission and its own scenario.
- **Web:** the `/admin/*` pages, `POST /api/v1/admin/apply` behind CSRF tokens and `console.writes`, and pure encoders (`linkcode.mjs`, `zonecode.mjs`) tested against the plugin's on shared vectors.

## Acceptance scenarios

- **A105.** In a browser, an admin changes three links' who and when and one link's style, and copies the code. The paste in game shows the change, **Apply** makes it, and `/hof undo` puts it back. A code for a link changed in game since is refused with the difference, and a truncated code is refused.
- **A106.** `/hof link access hub-s1 hub-s2 214.2` makes both links ops-only for players of Season 2, and strict. Tab completion explains each digit.
- **A113.** With `console.writes: true`, the same change applied from the page is audited under the admin. A request without its CSRF token is refused, and so is one from a player without the grant.
- **A114.** A zone drawn on the map is a draft until confirmed, and its code pastes in game.
- The full security review for writes.

## Spec amendments

- Seasons Web: the admin console. Commands to paste, always; writes from the web when `console.writes` is on, each confirmed and audited. This ends "read-only in v1"; record it in the decision log.
- Commands: `/hof link paste`, numbers for `/hof link access`.

## Slices

1. Link codes and access numbers in Java, `/hof link paste` with its preview, and the shared vectors.
2. The admin read views and `/admin/links` in paste mode.
3. Zones on the map in paste mode.
4. The write API behind `console.writes`, its threat model, and the scenarios.
5. The setup, `web.yml` and Hall consoles.
6. Docs: "The admin console", and the Links and Zones pages.
