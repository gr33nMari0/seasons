# Contributing to Seasons

Thanks for helping. Please read this before opening a pull request. To talk about an idea or a change first, use `#dev-chat` or `#feature-ideas` on [the Seasons Discord](https://discord.gg/fJrpUPu32H).

## Licence grant

Seasons is source-available under the PolyForm Noncommercial License 1.0.0, and Peter Woodhead keeps the copyright so he can grant commercial licences. **By submitting a contribution (code, documentation or anything else) you agree that Peter Woodhead may use, change, relicense and sublicense it on any terms, including commercial terms**, and you confirm you have the right to grant that. Contributions are accepted only on that basis.

## Building

You need JDK 25 (Temurin) and Node 24. On macOS: `brew install --cask temurin@25 && brew install node`. On Nix: `nix develop`.

```bash
./gradlew build                       # compile, unit tests, both jars
./gradlew :adapters:paper:runServer   # Paper 26.3 in adapters/paper/run/ with both plugins installed
./gradlew scenarioTest                # Paper servers plus Mineflayer bots run the acceptance scenarios
./gradlew scenarioTest -Pscenarios=a33-homecoming,m3-*   # just those scenarios
./gradlew :core:configReference       # regenerate config.yml's comments and docs/config.md
./gradlew commandReference permissionReference   # regenerate the docs' command and permission references
cd site && npm ci && npm run dev      # the public site and docs at http://localhost:4321
cd site && npm run build && npm test  # build the site as Pages does, then its tests
```

The jars land in `adapters/paper/build/libs/Seasons-<version>.jar` and `web/build/libs/SeasonsWeb-<version>.jar`. `scenarioTest` runs the scenarios in shards side by side, each shard on one Paper server that is reset between scenarios; `-PscenarioIsolation=fresh` gives every scenario a server of its own instead. Server logs and results land in `testkit/build/scenario-results/`, timings in `build/reports/scenario-timings.md`. The dev server and the scenario servers never report to bStats: both turn it off before every boot.

```
api/                 Seasons API (seasons-api): public, platform-neutral
core/                all season logic; plain Java, no Minecraft imports; owns the ports
adapters/paper/      the Paper Seasons Adapter: implements the ports with public Paper API
integrations/        BlueMap and Discord, each enabled only when present
web/                 the Seasons Web plugin, with the dashboard page in its resources
site/                the public site and docs (Astro and Starlight), published by GitHub Pages at each release
design/              the design shared by the site, the docs and the dashboard: tokens, fonts, icons, art
testkit/             the test plugin and the Mineflayer scenario suite (testkit/bots)
buildSrc/            the build logic that runs scenario shards
docs/                spec, architecture.md, config reference, paper-api.md, questions.md, adr/
```

The full design is in [docs/spec.md](docs/spec.md). [docs/architecture.md](docs/architecture.md) explains the seams that keep the core free of any one platform or map: the ports, what's agnostic and what isn't yet, how to add a map integration or a platform adapter, and which tests guard today's behaviour. `ArchitectureTest` keeps it in step with the code.

## How to work

- `docs/spec.md` is the source of truth. If something is ambiguous, note it in `docs/questions.md`.
- Branch from `main`, keep commits small with [conventional messages](https://www.conventionalcommits.org/), and open a pull request. The `build` check must pass.
- While working, run the unit tests and the scenarios you touch: `./gradlew build` and `./gradlew scenarioTest -Pscenarios=a33-homecoming,m3-*` (one scenario takes well under a minute). Run the full suite, `./gradlew build scenarioTest`, once before pushing; it runs in shards side by side and takes a few minutes. `./gradlew spotlessApply` fixes formatting and adds the licence header. The dashboard and connect page scenarios drive Chromium and WebKit through Playwright (docs/adr/0007); `scenarioTest` installs them, and `cd site && npm ci && npm test` runs the public site's tests.
- Scenarios share a server, reset between them; a reset that leaves something behind fails the scenario before it. Don't sleep in a scenario: move Seasons' clock with `ctx.advance`, end quiet windows with `ctx.quiet` and `ctx.sync`, and wait game ticks with `ctx.sync(admin, bots, ticks)` (ADR 0003). A scenario the reset truly can't serve gets `// @isolated <reason>`. The order is shuffled; a failure prints the seed to repeat it with `-PscenarioSeed=<n>`, and `-PscenarioIsolation=fresh` runs every scenario on a server of its own. After adding scenarios, refresh `testkit/scenario-timings.json` with `./gradlew :testkit:updateScenarioTimings` after a full run.
- Every source file starts with `// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0`.
- Public Paper API only, and list every Paper API you call in `docs/paper-api.md`.
- Player-facing text goes in `messages.yml`. Settings are Configurate records in `core/.../config/SeasonsConfig.java`, each component described by a `@Comment`; after changing one, run `./gradlew :core:configReference`, which writes the bundled `config.yml` and `docs/config.md` from them.
- Add a changelog entry for every behaviour change.
- Update the public docs in the same pull request (see `AGENTS.md`): the page under `site/src/content/docs/docs/` that explains the change, the regenerated references, and `site/src/data/since.json` for anything new. `npm test` in `site/` checks the docs against the code, links, previews and accessibility. Preview with `npm run dev`.
- No new dependency without a short record in `docs/adr/`. After any dependency change (Dependabot pull requests included), refresh `gradle/verification-metadata.xml` with `./gradlew --write-verification-metadata sha256 build scenarioTest` and commit it. Run it with an empty Gradle cache (`GRADLE_USER_HOME=$(mktemp -d)`) so it records everything CI will download.

## Releasing

Set `version` in `gradle.properties` (for example `1.0.0`, or `1.1.0-beta.1` for a beta), move the changelog's Unreleased entries under that version, merge to `main` and wait for the build to pass. Then `git tag v1.0.0 && git push origin v1.0.0`. `release.yml` attaches both jars and `SHA256SUMS` to a GitHub Release, then publishes the Seasons jar to Hangar and Modrinth with that version's changelog section (ADR 0006). A version with a hyphen is a pre-release on GitHub, the `Beta` channel on Hangar and a beta on Modrinth. The Hangar project (`hangarProject` in `gradle.properties`, with a `Beta` channel) and the Modrinth project (`modrinthProject`) must exist, and the repository needs the secrets `HANGAR_API_TOKEN` and `MODRINTH_TOKEN`. A failed store upload can be re-run on its own from the workflow run. Once the GitHub Release exists, `release.yml` also publishes the public site and docs (it calls `pages.yml`), so they describe the version people can download. Building and deploying the site are separate jobs, so a failed deploy can be re-run on its own. To republish a docs fix between releases, run `pages.yml` by hand from the release tag (`gh workflow run pages.yml --ref v1.0.0`). Finally it posts the release to `#releases` on the community Discord with its changelog section (`.github/scripts/discord-release.sh`): a feature release such as `1.9.0` pings the Release Pings role, a fix is posted without a ping, and a pre-release isn't posted. It needs the secret `DISCORD_RELEASES_WEBHOOK` (the channel's webhook URL) and the variable `DISCORD_RELEASE_ROLE` (the role's id); without the secret it does nothing. Afterwards set the version to the next `-SNAPSHOT`.

## Store pages

The store pages come from the repository. `docs/listing/hangar.md` is Hangar's main page and `docs/listing/modrinth.md` is Modrinth's description; they differ only in the badges at the top and the card at the bottom. `docs/listing/modrinth.json` holds Modrinth's summary, categories, links, licence, icon and gallery, and the pictures are in `docs/images/` (the descriptions show the banner from there, on `main`). `listing.yml` syncs both stores whenever these change on `main`, or when run by hand (`gh workflow run listing.yml`). A Modrinth gallery image is uploaded only if no image has its title yet, so to replace one, delete it on Modrinth and run the workflow. Hangar's API takes only pages, so on Hangar the icon (`docs/images/icon.png`), summary, keywords and links are set in the project's settings by hand. The Hangar key needs the "edit page" permission as well as "create version", and the Modrinth token needs "write projects".

## Reporting dupes or exploits

Never in a public issue. See [SECURITY.md](SECURITY.md).
