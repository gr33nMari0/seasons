# 1.10.1: review of M13 (1.10.0), and the seams for map and platform independence (patch plan)

Status: **built**, released as 1.10.1. Asked for by the owner (2026-12-08): a feature completeness, security, code quality and maintainability review of M13 as released in 1.10.0, sorted into must fix and nice to fix; every must fix fixed; and better documentation and tests of the seams, so a map integration (M15) or a platform adapter (M17, M18 and 3.0.0) can be built without breaking what works today. No spec decision changes. One reading is recorded in `docs/questions.md` (475).

## How it was reviewed

At `f14f6f2` (main after #76, tagged v1.10.0), with CI green on main and the 1.10.0 release published.

- **Feature completeness:** the M13 plan and the spec's Season picker and Votes sections against `docs/progress.md`, the acceptance scenarios A115 to A123 and their CI results, and the nightly runs since.
- **Security:** M13's new attack surface, as a logged-in player with a browser and patience would see it: the first web writes (pins, ballots, the moderator panel), the BlueMap addon's cross-origin login and its token, the bridge between the dashboard and the framed map, Web Push, the calendar feed, the seed as a secret, and what player-chosen text reaches BlueMap's HTML.
- **Integrity:** the one M13 feature that edits the world's files, pruning, against the trust pillar: journal before every world change, every step recoverable.
- **Seams:** every import and string by which the core could depend on a game, platform, map or plugin; the ports' documentation; how today's behaviour is tested and whether a new adapter could prove it keeps it.
- **Code quality:** size and shape of the M13 classes, duplicated logic, clocks, error handling.

## Must fix (all fixed in 1.10.1)

| Id | Area | Finding | Fix | Test |
| --- | --- | --- | --- | --- |
| R1 | Integrity (high) | A prune journalled `PRUNE_STARTED` before copying the backup, and recovery copied the backup over the world whenever a prune was open. A crash or power cut while copying left a part-copied backup, which the next start copied over intact region files: chunks of real land lost. The copies weren't flushed to disk either, so a power cut could keep the cleared region and lose its backup | Copies are atomic and flushed (`AtomicFiles#copy`); a new `PRUNE_BACKED_UP` line is journalled only once every copy is on disk, and nothing in the world changes before it. Recovery puts the backup back only after `PRUNE_BACKED_UP`; before it, the world was never touched, so the partial backup is set aside (`-partial`) and nothing is put back. Restores are atomic copies too | `PruneTest#aCrashWhileBackingUpNeverPutsAPartialCopyOverTheWorld` |
| R2 | Integrity (low) | A prune that finished, wrote its result into `prune.json` and lost power before journalling `PRUNE_DONE` was rolled back at the next start, while `prune.json` still said it was done | Recovery sees the result already names that backup, and journals `PRUNE_DONE` instead of rolling back | `PruneTest#aPruneThatFinishedButWasntRecordedAsDoneIsNotPutBack` |
| R3 | Security (medium) | Web Push took any public-looking https address as a device's endpoint, and Seasons Web posted to it on every notification. A logged-in player could subscribe a host name that resolves inside the server's network (`127.0.0.1.nip.io`, a cloud metadata name) on any port: blind server-side request forgery from the server | Endpoints must be https on port 443, with no user name, on the host of a browser's push service or a subdomain of one (Google, Mozilla, Apple, Microsoft). Checked when subscribing, when loading saved subscriptions (older ones elsewhere are dropped) and again before each send | `PushTest#onlyAPushServicesHttpsAddressIsTaken`, `#aSavedSubscriptionToAnythingButAPushServiceIsForgotten` |
| R4 | Security (low) | The notification keys' private half was written to `plugins/SeasonsWeb/secrets.yml` with the default permissions, readable by every user on a shared host | The file is made owner-only (`rw-------`) where the file system has POSIX permissions | `PushTest#theNotificationKeysAreReadableByTheirOwnerOnly` |
| R5 | Map independence | After a prune the core checked for BlueMap by name and ran `bluemap update …` as a console command: map-specific code in the core, and a command string where the spec asks for typed API | `MapPublisher#redraw(dimension, bounds)`, a no-op by default; `BlueMapPublisher` implements it with BlueMap's `RenderManager#scheduleMapUpdateTask` for the regions touched, on its own thread | `BlueMapPublisherTest#aRedrawUpdatesTheRegionsItTouchesOnEveryMapOfThatWorldOnly`, `#regionsAreTheGamesRegionFilesAnAreaTouches`; `ArchitectureTest` |
| R6 | Seams | Nothing stopped the core from importing a platform package, naming another plugin, or adding a port without saying what an adapter must do; there was no guide for adapter or map authors | `docs/architecture.md`: the modules, every port and seam with its contract, the scorecard of what's agnostic and the numbered debts (D1 to D8), how to add a map integration or an adapter, and which scenarios and unit tests guard each feature. `ArchitectureTest` enforces it | `ArchitectureTest` (five rules, checked to fail on a planted violation) |
| R7 | Test reliability | The nightly fresh-mode run went red on `m10-biomes`: Alex is a live bot, so the game can award the biome Alex stands in between two reads, and the scenario compared counts exactly | The admin's view must hold every biome Alex had, by name. The full suite before pushing also caught `m10-layout` reading the full-screen button's state before its `fullscreenchange` event had landed; it now waits for it | `m10-biomes`, `m10-layout` |

Also done, though not a must: a picker-only session (the BlueMap addon's) is accepted only from the `Authorization` header, and a cookie holding one is no session at all, so the writes that skip the CSRF check for the addon can never ride on a cookie (`WebTest#theMapsAddonLogsInWithACodeAndItsTokenReachesOnlyThePicker`). The token was never set as a cookie, so this closes a door that had no way in.

## Nice to fix (not in 1.10.1)

| Id | Area | Finding | Suggested |
| --- | --- | --- | --- |
| N1 | Seams (D2) | The core starts Chunky's pre-generation with `World#pluginEnabled("Chunky")` and `World#console("chunky …")` | A `Pregenerator` seam in `integrations` using Chunky's API; `ArchitectureTest` allows only Chunky until then |
| N2 | Seams (D3) | M13's `World` methods have defaults, some made up (`surface` answers 64), so an adapter that forgets them compiles and the picker shows wrong land | Make them abstract, or declare them through `Capability` so `/season status` lists the gap |
| N3 | Seams (D4) | The startup summary and three `messages.yml` lines say "BlueMap" for any web map | Give `MapPublisher` a name when M15 adds a second map |
| N4 | Seams (D5, D6) | The scenario test plugin and Seasons Web's entry point are Paper code | Port them with the next adapter; documented in `docs/architecture.md` |
| N5 | Testing | No reusable contract tests for ports: a new adapter can prove itself only through the end-to-end suite. The Paper adapter's M13 `World` methods (strongholds, computed biomes, surface, generation) are covered by scenarios only | Before M17, a `testFixtures` set of abstract port tests the Paper adapter and the next one both run |
| N6 | Maintainability (D7) | `Seasons`, `HallService`, `LinkCommands`, `HallCommands`, `SeasonCommands` and `PickerService` are 1,800 to 2,500 lines each, mostly wiring and command handling | Split by feature when next touched, behaviour unchanged |
| N7 | Code quality | `PruneRunner`'s journal stamps lines with `Instant.now()` rather than its `Clock`, and `AtomicFiles`' backups do the same | Pass the clock |
| N8 | Robustness | Push sends one virtual thread per device with no backoff for a push service's 429 | Back off per push service host when one answers 429 |

## Feature completeness

M13 is complete as its plan and the spec's amended sections describe it: every acceptance scenario, A115 to A123, has its scenario and passed in CI on main (#76), alongside the unit tests listed in `docs/progress.md`. The plan's four recorded differences stand as decided (Discord login moves to M16, readings 465; the biome map is drawn by the dashboard, 457; Seasons generates previews itself and uses Chunky only for the accepted spawn, 456; the presenter's cues are kept in memory, 469). Checked and sound, beyond the fixes above:

- The dashboard's bridge to the framed map passes on only the picker's own paths, by exact pattern, with the viewer's CSRF token, and hears only the framed map's own address.
- The BlueMap addon builds every element with text nodes, never HTML; a pin's name reaches BlueMap only as a label (escaped by BlueMap) or as escaped detail.
- The addon's login needs a `/web link` code typed in game, is allowed only from the framed map's address, and its token has no grants and reaches only the picker's and votes' paths.
- Every API write (`pickerPin`, `vote`, …) runs on the server thread through `onServer`.
- The calendar feed escapes text as RFC 5545 asks and folds its lines.
- Every BlueMap marker's detail is escaped HTML.
