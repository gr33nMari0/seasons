# Progress

Where each milestone stands. A milestone is done when its acceptance scenarios pass in CI (see Milestones in `docs/spec.md`). What comes next, in order, is in `docs/plans/roadmap.md`.

| Milestone | State | Scenarios passing in CI |
| --- | --- | --- |
| M0 Skeleton | Done (#1, review fixes #7) | Empty scenario, NBT neutrality |
| M1 Core rollover | Done (#8, #9, #10) | A1 to A15, A20, A21, A40, A46, A47, A50, A51 (A6's zone lock with M3) |
| M2 Hall protection | Done (#11, #12) | A22 to A29, A44 (its no-build half with M3), A9 widened |
| M3 Old world | Done (#13, #15, #16, #18) | A16 to A19, A30 to A36, A41, A45; A30, A32, A33, A35 and A41 again for the `outside`, `y-above` and `y-below` shapes |
| M4 Season extras | Done (#22, #23, #24) | A37 to A39, A42; A6, A9, A13 and A14 widened |
| M5 Cell tooling | Done (#25) | No lettered scenarios of its own (the spec's milestone list gives it none); A30, A41 and A51 widened, and its own `m5-*` |
| Post-M5 Hub, links and decoration | Done (#26) | A52 to A59; A4, A6, A20, A23 and A41 widened |
| Post-M5 Setting up the Hall | Done (#27) | A60 to A76; A26, A41, A53, A54, A55 and A58 widened; `m2-access-gate` changed |
| Security fixes | Done (#28) | `sec-*` (H1 to H3, M1 to M3 of `docs/security-review.md`); A7, A36 and the vault crash scenarios pass as before |
| M6 Public release | Done (#29), released as 1.0.0 (#30) | A43, `m6-metrics-off`; the full suite; see M6, below |
| Post-M6 Server log | Done (#33), released as 1.1.0 | `log-startup`, `log-milestones`; A43 widened; see Post-M6, below |
| M7 Seasons Web | Done: part 1 (web server and API, #36), part 2 (dashboard, second screen, connect page, #37), released as 1.2.0 | A48, A49; `m7-*`; see M7 part 1 and part 2, below |
| M8 Reliable links | Done (#40), released as 1.3.0 | A77 to A95; A54, A58, A63, A64, A67, A68 and m5-wand widened; see M8, below |
| M9 Dashboard and docs design overhaul | Done (#42, #43, #44), released as 1.4.0 | Site and docs checks in `site/test`; `m9-*`; see M9, below |
| 1.4.1 Hall fixes | Done (#47), released as 1.4.1 | A96 to A98; A71 widened; see 1.4.1, below |
| 1.4.2 Release fixes | Released as 1.4.2 | The Pages workflow on current actions; `m5-wand-zone` waits for the zone sweep before teleporting |
| M10 Rich dashboard and web operations | Done (#49, #51, #52), released as 1.5.0 (plan in `docs/plans/m10-rich-dashboard.md`), for 1.5.0: part 1, web operations; part 2, layout and look; part 3, rich data | `m10-web-reload`, `m10-web-check`, `m10-web-upgrade`, `m10-admin-audit`, `m10-layout`, `m10-biomes`, `m10-firsts`, `m10-history`; see M10, below |
| M11 Setup wizard, zone tools, Hall and museum fixes | Done (#55, #56, #57, #58), released as 1.6.0 (plan in `docs/plans/m11-setup-and-hall.md`). Drawing zones on the dashboard's map moves to M15 | `m11-hall-policy`, `m11-exchange`, `m11-placeholder`, `m11-cell-kit`, `m11-museum`, `m11-zone-draw`, `m11-zone-suggest`, `m11-setup`, `m11-sandbox`, and `m11-alts` (1.6.2); see M11, below |
| 1.5.1 Docs deploy fix | Released as 1.5.1 | `pages.yml` builds and deploys in separate jobs and waits for the artifact; `release.yml` calls it after the GitHub Release |
| 1.6.1 Mounts at login | Released as 1.6.1 (#60) | What a player leaves riding comes back with them |
| 1.6.2 Alts and returning players | Released as 1.6.2 (#61) | `m11-alts`; unit tests for alts, returning players, placeholders and ender chests in cells |
| 1.7.0 Event night | Released as 1.7.0 (#66) | A99 to A101; see 1.7.0, below |
| 1.8.0 What's coming | Released as 1.8.0 (#67) | A102, A103; see 1.8.0, below |
| 1.8.1 Links for ops, dependencies | Released as 1.8.1 (plan in `docs/plans/patch-1.8.1-link-ops.md`) | A104 (`a104-link-ops-anytime`); unit: `LinkWhenTest`; Dependabot #62 to #65 applied with the verification metadata refreshed |
| 1.8.2 The Hall at Homecoming | Released as 1.8.2 (plan in `docs/plans/patch-1.8.2-hall-at-homecoming.md`; readings in `docs/questions.md` 428 to 435) | A105 to A109 (`a105-bare-cells-at-homecoming`, `a106-in-progress-figure`, `a107-deal-by-hand`, `a108-hof-anywhere-after-homecoming`, `a109-clear-and-undo`); unit: `DefaultLayoutTest`, `CellDealTest`, `HallVisitsTest` |
| 1.8.3 Hall fixes | Released as 1.8.3: in-progress figures for offline owners; dashboard names for cells assigned by UUID | unit: `CellDealTest` (`anOfflineOwnersCellStillShowsTheirFigureWhileTheSeasonIsPlayed`, `aCellAssignedByUuidToSomeoneSeasonsHasNoRecordOfIsNamedOnTheDashboard`) |
| 1.8.4 Free play | Released as 1.8.4 (plan in `docs/plans/patch-1.8.4-free-play.md`; readings in `docs/questions.md` 437 to 444): late players wait for final decorating, free play's welcome and status, exits from the selection, the named dragon egg and `/season egg give` | A129 to A131 (`a129-free-play`, `a130-final-decorating`, `a131-exit-from-selection`), A39 updated; unit: `CellDealTest`, `DragonTest`, `MuseumTest` |
| M12 Season recaps, history and export | Released as 1.9.0 (#75; plan in `docs/plans/m12-recaps-and-history.md`) | A132 to A134; see M12, below |
| M13 Votes, events and the season picker | Released as 1.10.0 (#76; plan in `docs/plans/m13-votes-and-season-picker.md`; readings 453 to 474) | A115 to A123; see M13, below |
| M14 The live Hall | Built for 1.11.0 (plan in `docs/plans/m14-live-hall.md`; readings 476 to 482) | A135 to A142, A43 widened; see M14, below |
| M15 Reach | Built for 1.12.0 | A143 to A149; A140 widened |
| 1.12.1 Display look | Released as 1.12.1 (plan in `docs/plans/patch-1.12.1-display-look.md`; readings 493 to 496): displays' facing and size, moving them with the wand, podium figures without their own name tags | A150 (`a150-display-look`); unit: `HallDisplaysTest` |
| 1.10.1 Review of M13, and the seams | Released as 1.10.1 (plan and findings in `docs/plans/patch-1.10.1-review.md`; reading 475): prunes safe against a crash while backing up, notifications only to browsers' push services, BlueMap's redraw behind `MapPublisher`, `docs/architecture.md` | unit: `PruneTest`, `PushTest`, `BlueMapPublisherTest`, `WebTest`, `ArchitectureTest`; `m10-biomes` made race-free |

Before the first beta, branch `m3-finish` built what was left within M0 to M3 scope (see Finishing M0 to M3, below; readings in `docs/questions.md` 165 to 177).

Test infrastructure: the faster scenario suite (#14) runs every scenario on every pull request in four CI shards, on shared servers reset and checked for leaks between scenarios, with the scenario clock and sync barrier in place of waits; the old one-server-per-scenario mode runs nightly (ADR 0003, questions 114 to 121).

## M1

**Part 1: season state** (#8). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A1 reminders at 7d, 1d, 1h, 10m in chat and on Discord; nothing ends at the planned time | `testkit/bots/scenarios/a01-reminders.mjs`; unit: `RemindersTest`, `SeasonsTest#remindersGoToChatAndDiscordOnceEach`, `DiscordWebhooksTest` |
| A2 10-minute boss-bar countdown, cancel, `--now`, second end refused | `a02-end-countdown.mjs`; unit: `SeasonMachineTest`, `SeasonsTest#theCountdownShowsABar…`, `#endNowSkipsTheCountdown` |
| A40 broken YAML reload keeps the old config and reports file, line, message, to whoever ran it, the other online admins and the console | `a40-reload.mjs` (a second op bot, and the server log); unit: `ConfigLoaderTest`, `SeasonsTest#reloadSwapsEverythingOrNothing`, `#aFailedReloadAlsoReachesTheOtherAdminsAndTheLog` |
| A47 (first half) `/season init 2` once, a second init refused | `a47-init.mjs`; unit: `SeasonMachineTest`, `SeasonsTest#initRecordsTheSeasonOnce…` |
| State survives a restart; a countdown is cancelled by one; reminders aren't resent | `m1-state-restart.mjs` (two sessions); unit: `SeasonsTest#aRestart…`, `SeasonStoreTest`, `JournalTest`, `JournalRecoveryTest` |

Built: the state machine (Active with Frontier and Open, Ending as countdown then archiving, Intermission, the Launch and Homecoming transitions), `season.json`, the journal and recovery framework, config records with validation and atomic reload, `messages.yml`, `/season init`, `schedule end`, `end`, `cancel`, `status`, `info`, `reload`, `validate`, the Discord reminder sender. `/season end` reaches the Intermission through `RolloverArchiver`, wired to `StubArchiver`, which moves nothing.

**Part 2: archiving** (#9). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A4 (part 2's half) end state: everyone online archived (inventory, ender chest, XP, advancements, vault), then cleared and reset | `a04-end-state.mjs`; unit: `ArchivingTest#theEndArchivesEveryoneOnlineIntoTheSeason`, `#archivingAgainTakesNothing` |
| A5 (part 2's half) catch-up: an offline player is archived at login, then enters the new season after launch | `a05-catch-up.mjs`; unit: `ArchivingTest#anOfflinePlayerIsArchivedAtLogin…`, `LoginPlanTest` |
| A6 (part 2's half) `/season launch`: refused without a spawn or while anyone online isn't archived, `--dry-run`, everyone online teleported to the new spawn with title, sound and fireworks, deaths objective, announcement (the zone lock: M3 part 1) | `a06-launch.mjs`; unit: `SeasonsTest`, `LoginPlanTest` |
| A7 a crash at each step (file written, `ARCHIVE_STARTED`, `VAULT_SEALED`, reset, `ARCHIVE_DONE`) ends with every item exactly once | `a07-crash-*.mjs` (five, two sessions each); unit: `ArchivingTest#aCrashAtAnyStepEndsWithEveryItemExactlyOnce`, `#recoveryStopsIfTheInventory…`, `JournalRecoveryTest` |
| A8 the archive view: paged, view only, nothing can be taken by any click type, the off-hand swap included | `a08-archive-view.mjs` (opened through the scenario hooks, ADR 0003); unit: `ArchivePagesTest`, `PaperMenusTest` |
| A9 tripwire: an archived item found in the world is deleted, audited and logged | `a09-tripwire.mjs`; unit: `PaperPortsTest` |
| A10 archive files are NBT neutral | `NbtNeutralityTest` (archive samples from the testkit) |
| A11 (part 2's half) `/season unarchive` restores items and advancements, refused over a full inventory, `--force` keeps what was in the way | `a11-unarchive.mjs`; unit: `ArchivingTest#unarchiveRestoresAndKeeps…` |
| A12 (part 2's half) advancements archived with the completed / visible count, the screen empty afterwards, restored without announcements | `a12-advancements.mjs` |
| A15 (part 2's half) the furthest block placed from 0,0, in `/season status` | `a15-furthest-block.mjs`; unit: `FurthestBlockTest`, `ArchivingTest#theFurthestBlockCounts…` |
| A47 (second half) players from before Seasons are archived into the init season | `ArchivingTest#aPlayerFromBeforeSeasons…`, `m1-archive-commands.mjs` |
| `/season archive`, `spawn set`, `reprocess` | `m1-archive-commands.mjs` (two sessions) |
| Review fixes: nothing leaves the player before the clear (cursor and grid), archive files never overwritten, unarchive never re-archived into an older season, launch waits for unarchived players, players held at login | unit: `ArchivingTest#aCrashAtAnyStep…` (with a cursor item), `#aFailedWriteLeavesEverything…`, `#aJoiningPlayerIsHeld…`, `#unarchivingDuringALaterSeason…`, `#unarchivingAnOlderSeason…`, `#anArchiveFileIsMovedAside…`, `PaperPortsTest#settling…` |

A13 (firsts) and A14 (season card): built in part 4, below (questions 27).

Built: `Archiver` and `Unarchiver` with journal recovery at every step, archive and vault files, `/season launch`, `spawn set`, `archive`, `unarchive`, `reprocess`, login catch-up, season entry (safe teleport, immunity, celebration, statistics baseline), the furthest-block tracker, the paged archive view, a minimal tripwire (pickup and inventory-close checks, a 30-second sweep; delete, audit, warn; the admin webhook is M4), and the scenario hooks (ADR 0003). `StubArchiver` is gone.

Movement spike (folded into A5, A6, A15): server-side teleports of bots work through ViaBackwards; a bot's own block placement is dropped, so A15 places blocks with the test plugin's `/scenario place`, which fires the same `BlockPlaceEvent` (ADR 0001, ADR 0003).

**Part 3: the Hall** (#10). Passing end to end on Paper 26.3, with `./gradlew build scenarioTest` green:

| Scenario | Test |
| --- | --- |
| A3 cells lock at the end of the countdown, before anyone is archived: owners in their cell switch to adventure first | `a03-lock-before-archive.mjs` |
| A4 (Hall half) everyone ends in their own cell | `a04-end-state.mjs` |
| A5 (Hall half) a player archived at login in the Intermission lands in their cell, figure drawn | `a05-catch-up.mjs` |
| A8 the archive view opens from the archive anchor | `a08-archive-view.mjs` (`/scenario use`; the hook is gone from it) |
| A11 (Hall half) unarchive removes the figure and plaque; archiving again draws them | `a11-unarchive.mjs` |
| A12 (Hall half) the plaque shows "completed / visible" | `a12-advancements.mjs` |
| A15 (Hall half) blocks placed in the Hall don't count | `a15-furthest-block.mjs` |
| A20 random assignment when the window opens (by itself 7 days before the planned end), and at login for late players | `a20-assignment.mjs` |
| A21 `/hof swap` by both within 60 s; refused outside the window and with yourself | `a21-swap.mjs` |
| A46 `decorating.afterArchive`: owners build in their own cell only, until it locks; launch locks at once; building outside the Hall is untouched | `a46-after-archive.mjs`, `a46-launch-locks.mjs`; the window survives a restart and `/season decorate close` ends it: `m1-decorating-restart.mjs` (two sessions); unit: `SeasonStoreTest#theDecoratingWindowRoundTrips` |
| A47 (Hall half) Season 1 imported, then Season 2's gallery filled by the first rollover | `a47-init.mjs` |
| A50 `/hof import`: dry run report, one record with every stack, a gear page then one page per chest, a mannequin in the head's skin, archive anchors opening their chest's page, trophies; undo puts every item back exactly | `a50-import.mjs`; unit: `ImportPagesTest` |
| A51 a cell with no head or a stranger's head is flagged and skipped until `/hof cell assign` | `a51-import-owner.mjs` |
| An import crash after the record is written, and after the cell is emptied, is finished at startup with every item once | `m1-import-crash-started.mjs`, `m1-import-crash-cleared.mjs` (two sessions each) |
| Galleries and cells by command, their rules, a hand edit picked up by reload, a broken one refused | `m1-hall-commands.mjs`; unit: `GalleryFilesTest` |

Built: gallery files (`galleries/<id>.yml`, validated on load and reload), `/hof gallery create|bounds|entry|exit|info`, `/hof cell new|bounds|anchor|unanchor|assign|unassign|info`, `/hof swap`, `/hof reconcile`, `/hof restore`, `/hof import [cell] [--dry-run]` and `/hof import undo`, `/season decorate open|close`, the decorating window in `season.json`, random assignment, game modes and building rules in the Hall, mannequin figures in the archived skin and gear, plaques, imported trophies, archive anchors and figures opening the archive view at a page, and journalled imports (`IMPORT_*` kinds, crash points `IMPORT_STARTED` and `IMPORT_CLEARED`). Decisions: `docs/questions.md` 36 to 48, and 49 to 54 from the review.

Review fixes: a cell changed between the import's scan and its clear stops that cell and changes nothing; `/season unarchive` refuses imported records; leaving the Hall puts back survival only for players Seasons switched, remembered across restarts; the import never writes a gallery that breaks the rules, and anchors a double chest at a half inside the cell. Unit: `ArchivingTest#aChestEmptiedAfterTheScan…`, `#anImportTakesTheCellsItems…`, `#anImportThatWouldWriteABrokenGallery…`, `#anImportedRecordIsNeverUnarchived`, `#leavingTheHallPutsBackSurvival…`.

Known limits: test bots stand still and send no movement packets, and can't place blocks themselves (ADR 0001); M2/M3's walking, flying and pearl scenarios need a Mineflayer that speaks the server's version.

**Part 4: season firsts and the season card** (#10). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A13 the first to an advancement is broadcast and posted to Discord, the second isn't; the Nether and a rare item are firsts too; `/season firsts` lists them | `a13-firsts.mjs`; unit: `FirstsAndCardTest#theFirstToEachMilestone…`, `#nothingIsAFirstOnceTheSeasonHasEnded`, `SeasonStoreTest#seasonFirstsRoundTrip…` |
| A14 the season card: highlights, firsts, furthest block and every General-tab statistic as the season's difference; it opens as a book from the plaque anchor | `a14-season-card.mjs` (card lines through the scenario hooks, ADR 0003); unit: `FirstsAndCardTest#theSeasonCardHas…`, `#theCardOpensFromThePlaqueAnchorAsABook` |
| A broken gallery file at startup is left out alone; status and joining admins are told; end and launch wait for a reload that fixes it | `m1-gallery-left-out.mjs` (two sessions); unit: `FirstsAndCardTest#aBrokenGalleryIsLeftOut…`, `#aGalleryBrokenDuringTheIntermission…` |

Built: season firsts for advancements, the Nether, the End, diamonds, elytras and `firsts.rareItems`, kept in `season.json`, broadcast and posted to Discord once each; `/season firsts`; the season card as a book from the plaque anchor; block counts with the statistics baseline; galleries left out at startup. Decisions: `docs/questions.md` 55 to 61. The dragon slayer first, awards and the egg wall are M4.


## M2

**Part 1: visiting the Hall** (#11). Passing end to end on Paper 26.3, with `./gradlew build scenarioTest` green:

| Scenario | Test |
| --- | --- |
| A26 `/hof` within 3 blocks of any bed, a straw bed included, and by sneak-clicking a bed with an empty hand; refused with the reason with a monster near, after damage in the last 10 s, while falling or gliding, in lava, by the rate limit, and on a spot return safety would turn down (magma) | `a26-hof-entry.mjs`; unit: `HallVisitsTest#aBedNearbyTakes…`, `#eachCheckRefusesWithItsReasonInOrder`, `#sneakClickingABed…`, `#aSpotReturnSafetyWouldTurnDown…`, `#aFailedTeleportKeepsNoSavedSpot…` |
| A27 leaving the Hall by walking, being pushed, falling or a pearl returns the player to their saved spot | `a27-sealing.mjs`: a real pearl; walking, pushing and falling are stand-ins (`/scenario move`, ADR 0003) that fire `PlayerMoveEvent` with no teleport event, differing only in where the player goes, since the server sees all three the same way; stepping out and straight back in one tick is caught only by the move event, which shows it is wired. Real client movement is unverified until Mineflayer speaks 26.3 (ADR 0001); unit: `HallVisitsTest#leavingTheBoundsByAnyRouteReturnsThem`, `#seasonsOwnTeleportsOutAreNotLeaving`, `#betweenSeasonsLeavingReturnsToTheHallEntry`, `#walkingInSavesWhereTheyCameFrom` |
| A28 lava on the saved spot: the bed; the bed unsafe too: the nearest safe block within 8; nothing safe: the season spawn | `a28-return-fallbacks.mjs`; unit: `HallVisitsTest#anUnsafeSpotFallsBack…` |
| A29 a creeper at the saved spot sends the player to their bed | `a29-creeper.mjs`; unit: `HallVisitsTest#aCreeperAtTheSavedSpot…` |
| A44 (sitting half) a visitor sits on a cushion in someone else's cell, and on nothing else in the Hall | `a44-cushion-sit.mjs`; unit: `HallVisitsTest#insideNothingIsDropped…` |
| The saved spot survives logging out and a restart; arrival immunity; the game mode they left in comes back | `m2-hof-restart.mjs` (two sessions); unit: `HallVisitsTest#theSavedSpotSurvivesARestart` |
| No drops, pickups, pearls or chorus fruit inside; an exit anchor takes a visitor back; a pearl from outside can't land inside | `m2-hall-sealing.mjs` |

Built: `/hof` (alias `/halloffame`), `/hof <season>`, `/hof <player>`, `/hof leave`, sneak-clicking a bed; the entry checks (`EntryChecks`) with the new `hof.entry` keys `onGround`, `noHazards`, `cooldown` and `rateLimit`; the saved return (position, dimension, yaw, pitch and game mode) in the player record, written before the teleport; return safety (`ReturnSafety`) with the bed, nearby and spawn fallbacks; arrival immunity; sealing (`HallVisits`): leaving the bounds by a move, a teleport or anything the 500 ms sweep notices returns the player, exit anchors, no drops, pickups, pearls, chorus fruit or riding, cushions as seats, and `seasons.hof.bypass`. Decisions: `docs/questions.md` 62 to 75 (73 to 75 from the review: `/hof` refuses a spot return safety would turn down, `/hof leave` only inside the Hall, stale saved spots dropped).

**Part 2: protecting the Hall** (#12). Passing end to end on Paper 26.3 (A44's no-build half came with M3 part 1):

| Scenario | Test |
| --- | --- |
| A22 during decorating the owner places a chest in their cell and opens the real one (and puts diamonds in by shift-click); another player sees a view-only copy and every click takes nothing; a chest with something in it doesn't break, an emptied one does | `a22-cell-container.mjs`; unit: `HallRulesTest#onlyTheDecoratingOwnerOpensTheRealContainerAndEveryoneElseACopy`, `#onlyListedContainersGoInACellAndOnlyEmptyOnesBreak` |
| A23 no hopper, dropper, dispenser, crafter or hopper minecart can be placed in the Hall, by an owner decorating either; a hopper and a hopper minecart under Hall chests pull nothing, while a hopper outside the Hall does | `a23-no-hoppers.mjs`; unit: `HallRulesTest#noHopperDropperDispenserCrafterOrEnderChestGoesInTheHall` |
| A24 after the lock the owner's chest opens as a copy for the owner and everyone else, and still does after a restart | `a24-lock-view-only.mjs` (two sessions); unit: `HallRulesTest#onlyTheDecoratingOwnerOpensTheRealContainer…` |
| A25 a visitor walks into another's cell in adventure mode and can't break, place, take from a chest, pot, item frame or armour stand, pull a lever, open a lectern or edit a sign; a fence gate opens; in creative mode too; each refusal is audited | `a25-walk-in.mjs` (walking by the `/scenario move` stand-in, ADR 0003; frames and stands clicked and hit by the bot itself); unit: `HallRulesTest#visitorsOpenDoorsAndUseNothingElse`, `#entitiesAreDecorationOnlyForTheirDecoratingOwner`, `#refusalsAreAuditedOnceARunWithTheCountAfter` |
| A44 (building half) a visitor can't place or break a cushion in someone else's cell but can sit on one; the owner places and breaks them while decorating, and not once locked | `a44-cushion-build.mjs`; `a44-cushion-sit.mjs` stays; unit: `HallRulesTest#entitiesAreDecorationOnlyForTheirDecoratingOwner` |
| A9 (widened) archived copies in an item frame, on an armour stand and in a Hall chest are deleted and audited when their chunk loads | `a09-tripwire.mjs` |
| The world's side: TNT outside and inside the Hall breaks no Hall block, frame or stand and hurts nobody; fire, a piston, flowing water and a dispenser can't cross the edge, each with a control outside that does change | `m2-hall-world-rules.mjs`; unit: `HallRulesTest#nothingCrossesIntoTheHallByItself`, `#noLavaAnywhereAndWaterOnlyForTheOwner`; MockBukkit: `PaperHallGuardTest` |
| Reconciliation: when a cell's chunk loads again, a figure moved out of its cell is drawn again and the moved one removed, and a stray display removed; `/hof reconcile` puts back changed gear and then finds nothing to do; each repair is audited | `m2-reconcile.mjs`; unit: `HallRulesTest#reconciliationOnChunkLoad…`, `#reconciliationFixesAFiguresGear`, `#reconciliationStaysWithinItsBudgetEachTick`, `#aDisplayFarFromItsCellIsRemovedWhenItsChunkLoads` |
| After their archive (`decorating.afterArchive` at its default 15 minutes) an owner still builds, but their stash opens as a copy, a broken block drops nothing and they carry nothing (questions 87) | `m2-after-archive-keeps.mjs`; unit: `HallRulesTest#afterTheirArchiveAnOwnerArrangesTheirCellButTakesNothingOut` |
| A double chest can't be made across the Hall's edge or a cell's; one already across the Hall's edge opens as a copy from outside and feeds no hopper, while the same pair outside the Hall does (questions 88) | `m2-double-chest.mjs`; unit: `HallRulesTest#aDoubleChestNeverReachesAcrossACellOrTheHallsEdge` |

Built: `HallRules` (deny by default for every player intent in the Hall, and `HallGuard` for changes nobody makes), `HallAudit` (`hall-blocked` and `hall-bypass` entries, repeats within 10 s counted), the `Reconciler` (on entities loading, every 5 minutes for loaded cells, and `/hof reconcile`; about 1 ms a tick), and on Paper `PaperHallGuard` plus the new intents in `PaperEvents`: buckets, fire, bone meal, entity placing, using and breaking, container opens swapped for view-only copies, no damage in the Hall but from `/kill` and the void, and the tripwire over entities and Hall containers as chunks load and over hoppers. Decorating owners pick up in their own cell before the season ends; after their archive they take nothing out of it. Double chests stay on one side of every cell's edge and the Hall's (`PaperChests`). The test plugin gains `/scenario open`, `place-entity` and `hit`, a block state for `place` and `drops` for `break` (ADR 0003). Decisions: `docs/questions.md` 76 to 86, and 87 to 89 from the review.

## M3

**Part 1: zones and Homecoming** (#13). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A30 no walking, flying, riding, pearl, chorus fruit or portal into a locked base zone, and no new portal made inside it; put back where they stood, dismounted and not gliding, with a title and action bar; a bypass holder walks in | `a30-no-entry.mjs` (walking and flying by `/scenario move`, riding a boat by `ride`, chorus fruit and portals by `chorus`, `portal` and `portal-pair`, ADR 0003; a real pearl); `a30-real-portal.mjs` (a real nether portal trip, from the Nether to an old portal inside the base); unit: `ZonesTest#everyRouteIntoABlockedZoneIsRefusedWithAMessage`, `#bypassHoldersGoWhereTheyLike`, `#aPlayerArrivingInABlockedZoneThroughAPortalGoesBackAtOnce` |
| A31 a flight 40,000 blocks from spawn isn't stopped | `a31-far-flight.mjs`; unit: `ZonesTest#nothingCrossesABlockedOrNoBuildZonesEdgeByItself` |
| A32 the nether roof is open above `old-nether` drawn with `--max-y 127`: walking and building at y 128; refused below | `a32-nether-roof.mjs`; unit: `ZoneShapesTest#maxYIsInclusiveSoTheNetherRoofStaysOpen` |
| A33 `/season unlock homecoming`: every zone to its after-unlock mode (off, and no-build for one) at once, title, broadcast, Discord post, fireworks at the spawn; a zone locked again on its own before it opens too; refused a second time; a restart keeps it and doesn't celebrate again | `a33-homecoming.mjs` (two sessions); unit: `ZonesTest#homecomingSwitchesEveryZoneInOneTick` (no tick passes between the command and every zone's new mode), `#homecomingOpensZonesLockedAgainOnTheirOwnAndLetsThemBeLockedAfter`, `#aRestartAfterHomecomingKeepsTheZonesOpenAndDoesNotCelebrateAgain` |
| A34 in a no-build zone: walk in, open a chest and take bread, press a farm's button; no placing, breaking, buckets or lighting TNT; no hitting an armour stand or a frame's item; an explosion breaks nothing and sets off no TNT | `a34-no-build.mjs`; unit: `ZonesTest#noBuildRefusesBuildingButNotUsing`, `#hittingOrReelingInAnythingInsideFromTheEdgeIsRefused`; MockBukkit: `PaperZoneGuardTest#anExplosionBreaksNothingInside` |
| A35 from the edge of a blocked zone: no breaking, placing, opening, buckets or levers inside, no hitting an armour stand or a frame's item there, no picking up an item lying just inside (one just outside is picked up); pistons, hoppers both ways, water, lava and TNT don't cross, each with a control outside that does change; a bypass holder may | `a35-edge.mjs`; unit: `ZonesTest#nothingInsideABlockedZoneIsTouchedFromOutsideItsEdge`, `#nothingCrossesABlockedOrNoBuildZonesEdgeByItself`, `#anItemLyingInABlockedZoneIsNotPickedUpFromOutsideItsEdge`, `#hittingOrReelingInAnythingInsideFromTheEdgeIsRefused`; MockBukkit: `PaperZoneGuardTest` (with `#aPlayersHitPickupOrCatchOutsideTheHallIsAskedAboutWhereTheThingIs`) |
| A45 every route into the old-world circle refused before Homecoming; after it, a stack of Season 1 bricks taken from an old chest and built with, and part of an old wall broken and rebuilt | `a45-homecoming-build.mjs` (`/scenario place … consume` takes the brick from the stack) |
| A6 (zone half) a zone drawn in the Intermission stops nobody; launch locks it | `a06-launch.mjs` |
| A41 (spawn half) `/season zone add` and `/season spawn set` refuse a spawn in a zone; a hand edit loads with a warning; `/season end --dry-run` names the zone; launch is refused until the zone goes | `a41-dry-run.mjs`; unit: `ConfigLoaderTest#aSpawnInsideAZoneLoadsWithAWarningAndABrokenZoneDoesNot`, `ZonesTest#zoneCommandsEditTheLiveSeasonsFileAndRefuseAZoneAroundTheSpawn` |
| A44 (no-build half) no cushion placed or broken in a no-build zone | `a34-no-build.mjs` |
| The zone commands: add, list, mode, after, remove, each refusal, `/season unlock` and `lock` one zone, the season file, a hand edit reloaded, a broken zone and one in a dimension the server doesn't have refused, every edit, unlock, lock and refused entry in the audit log | `m3-zone-commands.mjs`; unit: `ZoneFilesTest`, `ZonesTest#oneZoneUnlocksAndLocksAgainOnItsOwn`, `#refusedEntriesUnlocksHomecomingAndZoneEditsAreAudited`, `ConfigLoaderTest#aZoneInADimensionTheServerDoesntHaveIsAProblem` |
| Logging in inside a blocked zone sends a player to the spawn; a zone drawn around someone online puts them back outside | `m3-login-inside.mjs`; unit: `ZonesTest#aPlayerFoundInsideWithNowhereOutsideToGoIsSentToTheSpawn`, `#theSweepPutsPlayersBackWhereTheyLastStoodOutside`, `#theSweepChecksATenthOfThePlayersEachRun` |
| Announce mode: once per player per zone per day, to chat and Discord | `m3-announce.mjs`; unit: `ZonesTest#enteringAnAnnounceZoneIsBroadcastOncePerDay` |
| Unlock conditions: a zone opens on its date; Homecoming comes with the dragon's death | `m3-unlock-conditions.mjs`; unit: `UnlockConditionsTest`, `ZonesTest#conditionsUnlockZonesAndBringHomecoming`, `SeasonStoreTest#zonesUnlockedOnTheirOwnAndMilestonesRoundTripAndEndWithTheSeason` |

Built: the zone model (`zone/`: `Zone`, `ZoneShape` box and cylinder, `ZoneMode`, `UnlockCondition`, `ZoneFiles`) in each season's file with `homecoming.unlock`; `ZoneState` in `season.json` (zones unlocked or locked on their own, the dragon's death, players who reached the End); `Zones`, which works out the zones in force from the files and the state (indexed by chunk), refuses entry on moves, teleports, portals and vehicle moves, runs the sweep (every 50 ms, a tenth of the players each time), refuses changes across a blocked zone's edge and building in no-build zones, announces entries, checks unlock conditions once a second and runs Homecoming; `ZoneCommands` (`/season zone add|mode|after|remove|list`, `/season unlock homecoming|<zone>`, `/season lock <zone>`); spawn checks in `/season spawn set`, `/season end --dry-run`, launch and on load; `zones.announceToDiscord` in config.yml; and on Paper `PaperZoneGuard` (a listener of its own beside the Hall's, rather than one guard for both: the Hall stops everything inside it, zones only what crosses an edge) with portal, vehicle and dragon events in `PaperEvents`. The test plugin gains `move … fly`, `place … consume`, `ride`, `chorus`, `portal`, `portal-pair`, `bucket`, `ignite` and `permit`, and the bots read Paper's action bar (ADR 0003). Decisions: `docs/questions.md` 90 to 108, and 109 to 113 from the review.

**Part 2: the ender vault and pets** (#15). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A16 `/pet add` works on the player's own tamed wolf, and is refused on a wild wolf, a villager, someone else's cat and a donkey with a chest (registered once the chest comes off); also a pet out of reach, one already registered, `pets.maxPerPlayer`, "Wolf" and "Wolf 2" for unnamed wolves, `/pet list` and `/pet remove`, and registration closed after the end; a pet inside a locked zone refused from outside its edge until Homecoming | `a16-pet-add.mjs`, `a16-pet-zone-edge.mjs`; unit: `PetsTest#onlyTheirOwnTamedAnimalsWithoutChestsCanBeRegistered`, `#registrationClosesWhenTheSeasonEnds`, `#aPetInsideALockedZoneCantBeRegisteredFromOutsideItsEdge` |
| A17 after launch a registered wolf whose chunk had unloaded (its last known position updated by the unload) arrives beside its owner at the new spawn; an owner offline at launch gets their cat at first login after catch-up; a pet on a lead, one in a boat and one inside a zone launch locks travel too, unleashed and dismounted; registrations clear; `/season status` shows none waiting | `a17-pet-travel.mjs`; unit: `PetsTest#petsTravelAtLaunchAndAtFirstLoginAfterIt`, `#aPetRegisteredThisSeasonWaitsForTheNext`, `#registrationsSurviveARestart` |
| A18 a registered donkey given a chest stays behind with it, and the owner is told why; a horse's saddle and armour travel with it | `a18-chested-stays.mjs`; unit: `PetsTest#petsTravelAtLaunchAndAtFirstLoginAfterIt` |
| A19 a registered wolf killed is reported to its owner at once and dropped; a cat killed while its owner is offline is reported at their next login; a wolf whose chunk unloads isn't reported and still travels; a parrot that lands on its owner's shoulder isn't reported, stays registered and comes with them; one removed unseen (`/scenario forget-pet`, ADR 0003) is reported as not found at travel time | `a19-pet-died.mjs`; unit: `PetsTest#aDeathIsReportedAtOnceOrAtNextLoginAndAnUnloadIsNot`, `#aParrotOnItsOwnersShoulderStaysRegisteredAndComesWithThem`, `#aRemovalThatIsntADeathKeepsTheRegistrationUntilTravel` |
| A36 before Homecoming `/vault` is read-only and no click type (left, right, shift, number key, off-hand swap, drops, drag, double-click, shift from the player's own inventory) moves anything; the Returned page can be taken from at once; after Homecoming everything comes out, a music disc and the dragon egg included; with a full inventory the item stays in the vault and nothing is dropped; nothing can be put in; withdrawals survive a restart; between seasons the vault is read-only again, the new page first | `a36-vault.mjs` (two sessions); unit: `VaultTest#beforeHomecomingTheVaultIsReadOnly`, `#afterHomecomingEverythingCanBeWithdrawnOnce`, `#aFullInventoryLeavesTheItemInTheVault`, `#theReturnedPageCanBeWithdrawnFromAtOnce`, `#betweenSeasonsTheVaultIsReadOnlyAgain`, `#anEmptyVaultSaysSo` |
| A crash at each step of a withdrawal (`VAULT_WITHDRAW` journalled, the item out of the vault file, the item given and saved) ends with the item exactly once, in the vault or on the player | `m3-vault-crash-started.mjs`, `m3-vault-crash-persisted.mjs`, `m3-vault-crash-given.mjs` (two sessions each); unit: `VaultTest#aCrashMidWithdrawalLeavesTheItemExactlyOnce` |
| A withdrawal that fails part-way while the server runs on puts the item back at once; open withdrawals from one page are told apart by id | unit: `VaultTest#aWithdrawalThatFailsBeforeTheGivePutsTheItemBackAtOnce`, `JournalRecoveryTest#vaultWithdrawalsFromOnePageAreToldApartByTheirIds` |
| `/season unarchive` after a withdrawal gives back the vault page as it is now, not the archived ender chest | unit: `VaultTest#unarchivingAfterAWithdrawalRestoresThePageAsItIsNow` |

Built: the vault (`vault/Vault`: `/vault`, the layout of season pages and the Returned page, the per-click withdrawal queue and transaction, recovery for `VAULT_WITHDRAW`, `returnItem` for M4's curator returns and eggs), `VaultFiles` reading pages, withdrawing with history, rolling back and adding returns; the withdraw-only menu (`Menus#openWithdraw`) and whole-stack giving (`Inventories#give`) on Paper; `/season unarchive` restoring the vault page as it is now. Pets (`pet/Pets`: `/pet add|list|remove`, last known positions, deaths and removals, notices for offline owners, travel, the waiting count in `/season status`), pets and notices in the player record, and on Paper the `seasons:pet` mark, `EntitiesUnloadEvent` and `EntityRemoveFromWorldEvent` with the removal reason, loading a pet's chunk with a ticket, and unleashing, dismounting and teleporting it. Travel is hooked into `SeasonEntry` (launch and login catch-up) and into the end of every login's catch-up. The test plugin gains `vault-return`, `tame`, `chest`, `leash` and `forget-pet` (ADR 0003). Decisions: `docs/questions.md` 122 to 135, and 136 to 139 from the review.

**Part 3: BlueMap, spawn candidates and shared waypoints** (#16, race fixes #17). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A41 (in full) `/season end --dry-run` reports a cell shortfall (one cell for two players), a spawn beyond 24,000 blocks of 0, 0 (set with a warning that reload repeats) and a spawn inside a zone; neither the spawn nor a spawn candidate goes inside a zone by command, either way round, and a hand edit that puts a candidate inside one loads with a warning | `a41-dry-run.mjs`; unit: `SpawnCommandsTest#aSpawnBeyondTheStrongholdsIsSetWithAWarningThatTheDryRunRepeats`, `#neitherTheSpawnNorACandidateGoesInsideAZone`, `ConfigLoaderTest#aSpawnBeyond24000BlocksFromTheOriginIsAWarning`, `#spawnCandidatesLoadAndOneInsideAZoneIsAWarning` |
| `/season spawn candidate add`, `remove` and `list` edit the next season's file and keep the rest of it; the list gives each one's distance from 0, 0 and says which is the spawn; `/season spawn set <candidate>`; each refusal; a hand edit picked up by reload; every edit audited; after launch the candidates are the next season's | `m3-spawn-candidates.mjs`; unit: `SpawnCommandsTest#candidatesGoInTheNextSeasonsFileAndAreListedWithTheirDistance`, `#eachRefusal`, `#everyEditIsAudited`, `ConfigLoaderTest#aCandidateWithABadNamePositionOrDimensionIsAProblem` |
| `/season marker add` and `remove`: waypoints in `markers.yml`, removed by name ignoring case, names kept as plain text; each refusal; a hand edit picked up by reload and a broken one refused; every edit audited; without BlueMap `/season status` says so and the commands work all the same | `m3-markers.mjs`; unit: `MarkerCommandsTest`, `ConfigLoaderTest#waypointsLoadFromMarkersYmlAndABrokenOneIsAProblem` |
| The Seasons marker set on a real BlueMap: before launch the next season's candidates, the Hall at its entry, a museum and the waypoint sets, and no zone or spawn; from launch the spawn, no candidates, each locked zone as an area on its own dimension's maps with the Hall cut out of the one around it; the same markers again after `/bluemap reload`; at Homecoming the locked areas go and a zone that becomes no-build is shown as one; an emptied waypoint set goes; `/season status` counts the markers | `m3-bluemap.mjs` (`// @plugins bluemap`, ADR 0004); unit: `MapModelsTest`, `MapServiceTest`, `BlueMapPublisherTest` (against a stand-in for BlueMap's API: every map of a dimension, publishing again after a reload, taking down what's gone and leaving other plugins' sets, escaped details, nothing left after closing) |
| Seasons without BlueMap | every scenario server but `m3-bluemap`'s has no BlueMap, so the whole suite runs without it |
| A command edit that doesn't take is put back (review of #16): beside a hand edit not yet reloaded, or with another file broken, a zone, spawn, candidate or waypoint edit leaves its file as it was, is not audited, and says why as `/season reload` would | `m3-markers.mjs`; unit: `MarkerCommandsTest#anEditThatDoesntTakeIsPutBackAndNotAudited`, `SpawnCommandsTest#anEditThatDoesntTakeIsPutBackAndNotAudited`, `ZonesTest#aZoneEditThatDoesntTakeIsPutBackAndNotAudited` |
| A broken `markers.yml` at startup is left out and nothing else is (review of #16): the zones stay locked, `/season status` and admins joining hear about it, the marker commands refuse, a reload fails until it is fixed | `m3-markers-left-out.mjs` (two sessions); unit: `MarkerCommandsTest#aBrokenMarkersFileIsLeftOutAtStartupAndNothingElse`, `ConfigLoaderTest#aBrokenMarkersFileIsLeftOutAtStartupButStopsAReload` |

Built: spawn candidates in each season's file (`spawnCandidates`), validated and written by command, with `/season spawn candidate add|remove|list` and `/season spawn set [candidate]` in a new `SpawnCommands`; the 24,000-block warning (`SeasonFile#beyondStrongholds`) on spawn set, candidate add, load and the end dry run; one edit path for command edits (`ConfigEdits`: write, reload every file, swap in, audit), which the zone, spawn and marker commands share, so setting the spawn is now audited; shared waypoints (`map/Waypoints`, `config/WaypointFiles`, `<world>/seasons/markers.yml`) and `/season marker add|remove` (`map/MarkerCommands`); the map (`map/MapModel`, `MapModels`) and `MapService`, which publishes it when the files or the season state change; `Zones#inForce`; build heights on the `World` port; the `MapPublisher` port with `/season status` saying where it stands; and in `integrations/bluemap` the `BlueMapPublisher`, wired by `PaperMaps` only when BlueMap is installed. The scenario suite gains `// @plugins <name>` for a scenario that needs an optional plugin on a server of its own, BlueMap pinned for test servers only, and the test plugin's `/scenario bluemap` (ADR 0004). From the review: `ConfigEdits` puts a file back when its edit doesn't take, `markers.yml` is left out at startup like a broken gallery (`ConfigSnapshot#markersLeftOut`), and config problems are worded by `ConfigProblem#describe` wherever an edit reports one. Decisions: `docs/questions.md` 140 to 151, and 152 and 153 from the review.

**Part 4: the outside and height shapes, the frontier border and `/season config get|set`** (#18). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A30 and A35 for an `outside` zone: a frontier circle around the spawn refuses walking, flying, riding, a real pearl, chorus fruit and a portal across its edge, putting the player back inside; nothing beyond it is broken or built from inside, and water spreads inside but not across; a long flight inside the circle isn't stopped; logging in beyond it sends a player to the spawn; with the circle unlocked on its own, an `outside box` around it holds; Homecoming opens both (A33) | `m3-outside-zone.mjs`; unit: `ZonesTest#everyShapeKeepsTheSameEntryEdgeSweepAndPortalRules`, `ZoneShapesTest#anOutsideCircleIsExactlyWhatTheCylinderLeavesOut`, `#anOutsideBoxHoldsEveryColumnBeyondItAtEveryHeight`, `#anOutsideShapeDoesntReachChunksWhollyInsideIt` |
| A30, A35 and A32 for `y-above` and `y-below`: every route up into a sky zone refused; nothing placed in the sky or broken in a floor zone from between them; water poured above a hole flows down to the floor zone and no further; the nether roof left open above `y-below 127` | `m3-height-zones.mjs`; unit: `ZonesTest#everyShapeKeepsTheSameEntryEdgeSweepAndPortalRules`, `ZoneShapesTest#heightZonesIncludeTheirYAcrossTheWholeDimension` |
| A41 for the new shapes: `/season zone add` refuses an `outside` circle or box that leaves the spawn or a candidate beyond it, and a height zone holding either; the spawn and a candidate can't go beyond a frontier; a hand edit that leaves the spawn beyond one loads with a warning and launch is refused | `a41-dry-run.mjs`, `m3-shape-commands.mjs`; unit: `ZonesTest#zoneCommandsDrawEveryShapeAndRefuseOneThatWouldHoldTheSpawn`, `ConfigLoaderTest#aSpawnOrCandidateBeyondAnOutsideZoneOrInAHeightZoneLoadsWithAWarning` |
| The new shapes by command and by hand: each drawn, listed and written to the season file; malformed ones refused, by command and by reload with the key path; every edit audited | `m3-shape-commands.mjs`; unit: `ZoneFilesTest#theOutsideAndHeightShapesRead`, `#whatCommandsWriteReadsBackTheSame`, `#brokenZonesSayWhere` |
| On a real BlueMap an `outside` zone is the world with its circle and the Hall cut out, placed at its centre; a `y-above` zone isn't shown; the frontier goes at Homecoming | `m3-bluemap.mjs`; unit: `MapModelsTest#anOutsideZoneIsAnAreaToTheWorldsEdgeWithItsInsideAsAHole`, `#heightZonesAreNotShown`, `BlueMapPublisherTest#anOutsideZoneIsTheWorldWithItsInsideAsAHoleAndSitsAtItsFrontier` |
| The frontier border: off by default; turned on by `/season config set zones.frontierBorder true`, a player inside a locked outside circle is sent the square around it while the world's border stays as it was; the Hall, the Nether and the bypass take it away and coming back brings it back; Homecoming takes it away | `m3-frontier-border.mjs` (the bots read the border packets); unit: `ZonesTest#theFrontierBorderIsShownAroundABlockingOutsideCircleOnlyWhenTurnedOn`, `#aNoBuildOrAnnounceFrontierHasNoBorderSinceItCanBeCrossed` |
| `/season config get` and `set`: a setting and a section shown; set written in place (the file otherwise byte for byte the same), in force at once and audited; a list; a missing key added under its section; each refusal leaves the file alone and unaudited; a broken hand edit not yet reloaded makes set fail and is put back; webhook URLs never shown or set, nor a key pasted into config.yml, and the URL is in no reply, audit entry or server log line; only config admins | `m3-config.mjs`; unit: `ConfigCommandsTest`, `YamlEditsTest` |

Built: `ZoneShape.OutsideCircle`, `OutsideBox`, `YAbove` and `YBelow`, with `reaches` in place of the shape bounds, so the chunk index skips an outside zone in chunks wholly inside it; reading and writing them in season files (`ZoneFiles`) and drawing them with `/season zone add`; `MapModel.Outline.Beyond` and its BlueMap area; the frontier border (`zone/FrontierBorder`, `Players#showBorder`, `zones.frontierBorder`) kept by the zone sweep; `/season config get|set` (`config/ConfigCommands`), with `ConfigSnapshot#settings` holding each setting as written and `config/YamlEdits` writing one value in place with SnakeYAML (ADR 0005), through `ConfigEdits`, which now gives the reason inside an exception's wrappers. Decisions: `docs/questions.md` 154 to 163.

After #18 opened: CI caught a race in `m3-frontier-border` (a trip to the Nether and back between two sweeps left the player with the world's border, which the game sends on every change of dimension, while Seasons thought it had sent the frontier's); a change of dimension now forgets the border sent and works it out again at once (`ZonesTest#aTripToAnotherDimensionAndBackBetweenSweepsBringsTheBorderBackAtOnce`). Map Link is identified as thebuildcraft/MapLink, and what it reads and draws, its `maxChunkArea` limit included, is in `docs/questions.md` 164.

From the review of #18: Map Link's source (thebuildcraft/MapLink at 595f7f4) shows it imports BlueMap's points and areas, not only player positions, and leaves out areas larger than its `maxChunkArea`; questions 143, 158, 159 and 164 now say what it does and are decided, and the spec edit naming it is taken out of this branch (the owner makes it in the Docs original). An `outside` zone is now a ring on the map, reaching `max(2 × radius, 5000)` blocks beyond its circle or box (`MapModel.Outline.Beyond#around`; `MapModelsTest#anOutsideZoneIsARingWithItsInsideAsAHole`, `#aRingReachesTwiceTheRadiusBeyondItsInsideAndAtLeast5000Blocks`, `BlueMapPublisherTest#anOutsideZoneIsARingWithItsInsideAsAHoleAndSitsAtItsFrontier`, `m3-bluemap`). Height zones stay off the map, by the owner's decision (159). The secret refusal says a URL typed into the command is in the server log and should be rotated (163, `m3-config`). New end-to-end checks: an elytra and a pearl route in `m3-height-zones` (the pearl into the floor zone, since a thrown pearl can't climb into the sky), a chest and a bucket across the frontier in `m3-outside-zone`, and a death and respawn in `m3-frontier-border`, which found that a player respawning inside the square kept the world's border: a respawn now sends the frontier's again at once (`Milestones#respawned`, from `PlayerPostRespawnEvent`; `ZonesTest#aRespawnInsideTheFrontierBringsTheBorderBackAtOnce`).


## Finishing M0 to M3

**Before the first beta** (branch `m3-finish`). An audit of M0 to M3's scope against the spec's milestones, command, permission and config tables, `docs/questions.md` and the code found twelve things unbuilt or built only in part (questions 165). Passing end to end on Paper 26.3:

| Item | Test |
| --- | --- |
| A gallery's own `assignment`, `access`, `renderer` and `decorating` times, each falling back to config.yml (questions 166) | unit: `GalleryFilesTest#aGallerysOwnSettingsReadAndWriteBack`, `#unsetSettingsComeFromConfigYml`, `#aBadSettingSaysWhere`, `HallRulesTest#aGallerysOwnAfterArchiveDecidesItsOwnersTime`; the scenarios below set them by hand edit |
| Access mode `bounds`: a visitor walking or teleported into a cell is refused and audited; the owner walks in while decorating and is moved to the gallery entry when the window closes; `/hof <owner>` lands at the gallery entry; a bypass holder walks in (168) | `m2-access-bounds.mjs`; unit: `HallVisitsTest#aBoundsCellRefusesEveryoneButItsDecoratingOwner`, `#theSweepMovesAnyoneInsideABoundsCellToTheGalleryEntry`, `#hofToAPlayerInABoundsGalleryLandsAtTheGalleryEntry`, `ConfigLoaderTest#everyAccessModeLoads` |
| Access mode `gate`: the gate plane is `cells.gateBlock` while the cell is locked and air while its owner may decorate it; the owner inside when it shuts goes to the gallery entry; nobody breaks or builds in it; a gate changed behind Seasons' back is put back and audited; still shut after a restart; a crash right after `GATE_SET` is journalled is set right at startup; never set over a chest (it keeps its items, admins are told); a plane may not cover an anchor, the entry, an exit or the launch button; a gate that won't stay set is left alone until a reload (169) | `m2-access-gate.mjs`, `m1-gate-crash.mjs` (two sessions each); unit: `GatesTest` |
| `/hof claim [cell]` and `claim` assignment: players are told to claim when the window opens; a named cell or the one they stand in; each refusal; whoever never claims gets a free cell when archived; claims audited (167) | `m1-claim.mjs`; unit: `ClaimTest` |
| The armour-stand figure: arms, every slot locked, invulnerable, in the player's head, the helmet on a trophy anchor; a visitor takes nothing from it; without mannequins every figure falls back (170) | `m1-armour-stand.mjs`; unit: `FiguresTest#anArmourStandGalleryDrawsTheFallbackWithTheHelmetOnATrophy`, `#withoutMannequinsFiguresFallBack` |
| A cell's figure pose; reconciliation draws again a figure of the wrong kind or pose, and a crouching mannequin needs nothing after a restart (171) | `m1-armour-stand.mjs` (two sessions; the bot reads the pose players see); unit: `FiguresTest#aMannequinKeepsItsHelmetAndTakesItsCellsPose`, `#aFigureOfTheOtherRendererIsDrawnAgain`, `GalleryFilesTest#aCellsPoseReadsAndABadOneSaysWhere` |
| The launch button: `/hof gallery launch`; outside the Intermission it says why; refused and audited for players without `seasons.admin.season`; two presses within 10 seconds launch, one after 10 seconds asks again (172) | `m1-launch-button.mjs`; unit: `LaunchButtonTest` |
| `/season audit [player]`: the last 10 entries, oldest first, across the month boundary, only a player's with a name; config admins only (173) | `m3-audit.mjs`; unit: `AuditLogTest` |
| `/season info` gives the archive status: archived into a season, or waiting to be (174) | `m1-archive-commands.mjs`; unit: `ArchivingTest#infoGivesTheArchiveStatus` |
| config.yml names items the server knows, and a gate block that is solid, doesn't fall and holds nothing; `launch.requireManual: false` is refused (175, 176) | `m3-config.mjs`; unit: `ConfigLoaderTest#unknownItemsAreProblemsWithTheirPath`, `#requireManualFalseIsRefused` |
| The last valid position is kept in the player record; a player who logs in inside a blocked zone still goes to the season spawn, as the spec says (177) | `m3-login-inside.mjs` (two sessions); unit: `ZonesTest#theLastValidPositionIsKeptInTheRecordButLoggingInInsideGoesToTheSpawn` |

Built: `Gallery.Settings` and `FigureRenderer`, read and written by `GalleryFiles`; `HallService#mayBeIn`, `#galleryEntry` and `#inGate`, with `HallVisits` refusing entry to a `bounds` cell and its sweep moving people out; `hall/Gates` with the `GATE_SET` journal kind and crash point, `cells.gateBlock` and `World#setBlocks`; `HallService#claim` and `/hof claim`; `Figure.Kind` and a figure's pose, `Displays#drawnAs`, and the armour stand in `PaperDisplays`; a gallery's `launch` block, `/hof gallery launch` and the two-press button; `AuditLog#recent` and `/season audit`; the archive line of `/season info`; `World#isItem` and `#isGateBlock` for config checks, `World#holdsContents` for gates; `PlayerRecord#lastValid`. Decisions: `docs/questions.md` 165 to 177.

## M4

**Part 1: the dragon egg and the museum** (branch `m4-dragon-museum`). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A37 after launch a player places four end crystals and the game respawns the dragon, the previously-killed flag untouched; the first kill of the season gives the egg to the slayer, taken off the portal as it appears, with a title for everyone, fireworks over the portal, a broadcast, a Discord post and the dragon slayer first; the final blow (an arrow) beats more damage dealt; a Season 2 dragon that died with no player involved leaves its egg on the portal unannounced, and that egg is left alone; a second kill in the season gives no egg and no fanfare | `a37-dragon-egg.mjs`; unit: `DragonTest#theFinalBlowMakesTheSlayerOverMoreDamage`, `#onlyTheSeasonsFirstKillCounts`, `#aDragonNobodyHurtLeavesItsEggOnThePortalUnannounced`, `#theEggIsTakenOffThePortalAndGivenToTheSlayer`, `#anEggAlreadyOnThePortalIsLeftAlone`, `#launchClearsThePreviouslyKilledFlag` |
| A38 with a full inventory the egg goes to the slayer's Returned page and is taken from there before Homecoming; a slayer who left before the egg appeared finds it there; a crystal a player sets off is their final blow | `a38-egg-returned.mjs`; unit: `DragonTest#aFullInventorySendsTheEggToTheReturnedPage`, `#aSlayerWhoLeftFindsTheEggOnTheReturnedPage` |
| A39 at season end the season's egg plinth shows a dragon egg with "Season 3 · slain by Pat", a copy tagged as archived; a season without a slayer shows nothing; reconciliation keeps it and draws it again; the end dry run warns while the season has no egg plinth | `a39-egg-wall.mjs`; unit: `MuseumTest#atSeasonEndTheEggPlinthShowsTheEggAndTheSlayer`, `#anEggPlinthWithSomethingPutThereByHandKeepsIt`, `#theDryRunWarnsWithoutAnEggPlinth`, `GalleryFilesTest#anEggPlinthReadsAndWritesBackAndOnlyATrophyCanBeOne`, `#onlyAMuseumHasEggPlinthsAndOnlyOnePerSeason` |
| The slayer by most damage when no player dealt the final blow; `dragon.eggTo: portal` leaves the egg with the fanfare; `dragon.newEggEachSeason: false` leaves the flag at launch | `m4-slayer-rules.mjs`; unit: `DragonTest#withNoPlayerFinalBlowTheMostDamageMakesTheSlayer`, `#aTieGoesToWhoeverHitFirst`, `#damageToAnotherDragonDoesNotCount`, `#withEggToPortalTheEggStaysButTheSlayerIsAnnounced`, `#aKillWithTheFlagSetDropsNoEggButIsAnnounced`, `#withoutANewEggEachSeasonLaunchLeavesTheFlag`, `#anUnloadedEndGetsTheFlagClearedWhenItLoads`, `#anEggThatNeverAppearsIsReported`, `#nothingCountsOutsideTheSeasonsPlay` |
| The damage dealt survives a restart mid-fight | `m4-dragon-restart.mjs` (two sessions); unit: `DragonTest#theDamageDealtSurvivesARestart` |
| The egg exactly once after a crash at `EGG_JOURNALLED`, `EGG_CLEARED` and `EGG_RETURNED`, with the End saved to disk while the egg stood on the portal, so the halt rolls it back: off the portal, on the slayer's Returned page, and the flag set (questions 196) | `m4-egg-crash-journalled.mjs`, `m4-egg-crash-cleared.mjs`, `m4-egg-crash-returned.mjs` (two sessions each); unit: `DragonTest#aCrashWithTheEggOffThePortalPutsItOnTheReturnedPage`, `#aCrashBeforeTheEggLeftThePortalTakesItAtStartup`, `#aCrashWithTheEggOnTheReturnedPageLeavesItThere`, `#aCrashThatRollsTheEndBackIsPutRightAtStartup`, `#onceTheEndIsSavedAnEggPutOnThePortalIsLeftAlone`, `#aCleanStopCountsAsTheEndSaved` |
| The egg frozen on the portal from the kill until it is taken; an egg that left the portal before Seasons took it gives the vault none (questions 195) | unit: `DragonTest#theEggIsGuardedFromTheKillUntilItIsTaken`, `#anEggThatLeftThePortalBeforeItWasTakenGivesNone` |
| A museum plinth with a change a crash left open takes no other until it settles (questions 197); each egg plinth in a cell of several trophy anchors shows its own egg (questions 198) | unit: `MuseumTest#aPlinthACrashLeftUnsettledTakesNoOtherChangeUntilItSettles`, `#eachEggPlinthInACellShowsItsOwnEgg` |
| `/museum add <anchor> [label]` takes the held item and shows a tagged copy with "label · Season · credit"; the runbook's original egg on the first egg plinth; refused without an item, for an unknown anchor, an archived item and a plinth already holding something; `/museum remove` gives it back or keeps it while the inventory is full; audited; still there after a restart | `m4-museum.mjs` (two sessions); unit: `MuseumTest#addTakesTheHeldItemAndShowsItWithAPlaque`, `#withoutALabelThePlaqueHasTheSeasonAndCredit`, `#addIsRefusedWithEachReason`, `#removeGivesTheItemBackOrKeepsItWhileTheInventoryIsFull` |
| `/museum add` exactly once after a crash at `MUSEUM_STORED` (the op keeps it) and at `MUSEUM_TAKEN` (the museum has it) | `m4-museum-crash-stored.mjs`, `m4-museum-crash-taken.mjs` (two sessions each); unit: `MuseumTest#aCrashBeforeTheItemIsTakenLeavesItWithTheOp`, `#aCrashAfterTheItemIsTakenLeavesItInTheMuseum` |

Built: `DragonState` in `season.json` (the fight's tally, the season's first kill and where its egg went, a flag reset waiting for the End); `dragon/Dragon`, which clears the flag at launch with `dragon.newEggEachSeason`, tracks damage, chooses the slayer, runs the fanfare and records the dragon slayer first, watches the exit portal for the egg and hands it over through the vault (`EGG_DELIVERED`, then the Returned page under `egg-s<season>`, then the vault's own withdrawal), and finishes a hand-over a crash interrupted; `Vault#deliver` and references on the Returned page; on Paper `PaperDragonEvents` (damage by causing player, the death's final blow, the End loading) and the egg on `PaperDragonFight`. The museum: egg plinths (`egg: <season>`) in gallery files and their rules; `MuseumFiles` (`museum.yml`, `data/museum/`); `Museum` with `/museum add|remove` as journalled transactions (`MUSEUM_STARTED`, `MUSEUM_DONE`) and their recovery, plinth plans drawn by reconciliation, and the egg wall at season end; the end dry run's egg plinth warning; `Inventories#isArchived`. The test plugin gains `/scenario dragon info|respawn|hurt|crystal`, four crash points and `returned=` on the record line (ADR 0003); the dragon scenarios are the suite's first isolated ones. Decisions: `docs/questions.md` 178 to 194.

**Part 2: stats, season cards and awards** (branch `m4-stats-awards`). Most of Stats, season cards and awards was built in M1 part 4 (firsts, the card, baselines) and the deaths objective with launch; this part adds what was left. None of M4's own scenarios (A37 to A39 from part 1, A42 with curation) is this part's; it widens three M1 scenarios and adds its own. Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A14 (widened) the card lists the player's awards, and the dragon credit for the slayer | `a14-season-card.mjs` (Furthest builder for a block 500 blocks out); unit: `AwardsTest#theCardListsAwardsAndTheDragonCredit`, `#computedOnceAndKeptAcrossARestart` |
| A13 (widened) at the Intermission, the firsts are recapped: the Nether by name, the rest counted per player, in chat and in the Discord post with the awards | `a13-firsts.mjs`; unit: `AwardsTest#computedOnceAndKeptAcrossARestart` |
| A6 (widened) one deaths objective per season: a death counts in `seasons_deaths_s3`, the next launch puts `_s4` at zero in its slot and keeps `_s3` off the screen; `deaths.display` moves it at once to the sidebar or below names, `none` takes it off, anything else is refused | `m4-deaths-display.mjs` (the bot reads the display slots from the packets); unit: `LaunchSequenceTest#eachLaunchMakesItsOwnDeathsObjective`, `ConfigLoaderTest#deathsDisplayIsOneOfFour` |
| Awards at season end: a tie on deaths shared; nobody Deepest pockets or Dragon slayer at 0; trophies in award order on each winner's trophy anchors; the award line on the plaque and the card; the museum's Season 2 plaque lists the winners with no egg; one broadcast and one Discord post; `/season firsts` lists them | `m4-awards.mjs`; unit: `AwardsTest#tiesShareTheAward`, `#aZeroBestWinsNothing`, `#eachMeasure`, `#importedArchivesTakeNoPart` |
| Awards kept: a restart neither announces nor works them out again; a player offline at season end and archived later at login with more deaths takes the award, announced as a change, and the trophy moves to their cell; an archive that changes nothing is quiet; reconciliation draws a removed trophy again | `m4-awards-restart.mjs` (two sessions); unit: `AwardsTest#computedOnceAndKeptAcrossARestart`, `#aLateArchiveIsCountedAndOneThatChangesNothingIsQuiet`, `SeasonStoreTest#awardsRoundTripAndOutliveTheirSeason` |
| A crash after the awards are saved: the restart draws, announces and copies them, and the next restart is quiet; the dragon slayer wins before they are archived | unit: `AwardsTest#aRestartFinishesWhatACrashLeftUndone`, `#theSlayerWinsBeforeTheyAreArchived` |
| The award list: an award of the server's own by hand edit, named after its id; a default turned off; `/season config get|set` on award settings; a bad measure, an unknown item and an id that isn't a slug refused with the key path | `m4-awards-config.mjs`; unit: `ConfigLoaderTest#awardsLoadAndBadOnesSayWhere`, `YamlEditsTest#anAwardsSettingIsSetInsideItsFlowMappingOrAddedAsANewAward` |
| Archives carry the player's firsts and awards; a version 2 archive still reads; an update rewrites only the honours tag, every other tag as it was; a damaged archive is named and left out | unit: `ArchiveFilesTest` |
| An armour-stand cell's helmet keeps the first trophy anchor and the awards take the next | unit: `FiguresTest#awardTrophiesTakeAnchorsAfterTheHelmet` |

Built: the `awards` section of config.yml (`SeasonsConfig.Award`, `config/AwardMeasure`), validated with `deaths.display`, and award settings reachable by `/season config`; `season/Awards`, which works the awards out when the Intermission begins (`SeasonService#onIntermission`, and at startup), saves them in `season.json` (`SeasonAwards`), draws them, copies them into the winners' archives (`ArchiveFiles#all`, `#update`, `ArchiveRecord.Honours`, format-version 3) and announces them with the firsts recap (`Announcer#broadcast(List)`, `#discord(List)`); the archiver copies each player's firsts and awards; trophies and the plaque line in `HallRenderer`, the season plaque in `Museum`, the Awards section and dragon credit on `SeasonCard`, the awards in `/season firsts`; `World#item` for trophies; `LaunchSequence#showDeaths`, run again on reload, with earlier seasons' objectives taken off the screen. The test plugin gains `/scenario stat` (ADR 0003). Decisions: `docs/questions.md` 199 to 213.

After #23 opened: CI failed the reset after `m3-vault-crash-started`'s halt with an `EOFException`, as a local run had once after `m3-shape-commands`. The test plugin copies each chunk the first time it loads, to put it back between scenarios; a crash scenario's halt mid-copy left half a copy, which the next reset couldn't read. Copies are now written beside their place and moved in whole (`ScenarioWorld#keepPristine`).

Review of #23: a late archive counts toward the season's awards, worked out again with the list they were first worked out with and announced as a change (`Archiver#onArchived`, `SeasonAwards#counted`); the dragon slayer award comes from the season's own firsts, so a slayer offline at the end, or a launch while the awards are read, no longer loses it; what is left after the awards are saved is kept as `pending` in `season.json` and finished at startup (`Awards#start`); copying into archives rewrites only the `honours` tag (`ArchiveFiles#updateHonours`); a damaged archive is left out and named to admins instead of stopping the awards (`ArchiveFiles.SeasonArchives`). Questions 212 and 213.

**Part 3: curation and Discord** (branch `m4-curation-discord`). M4's last scenario, A42, is this part's; with it every M4 acceptance scenario has an end-to-end test. Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A42 every curation action needs a reason, writes an audit entry and tells the owner: `/hof curate`, a click on an item, an action and the reason typed in chat, where nobody else sees it; cancelling leaves the item. Return puts it on the owner's Returned page, Take in the curator's inventory without the archived tag, Museum straight onto a free plinth with "Season 2 · Owner", Destroy into the recycle bin with an id. Each audited with the item's snapshot, owner, season, slot, destination, curator and reason; the online owner told at once with the reason; the admin webhook gets all of it and the public channel a line without the reason; no post can ping anyone | `a42-curate.mjs`; unit: `CurationTest#everyActionNeedsAReasonAndCancellingLeavesTheItem`, `#returnPutsItOnTheReturnedPageAndEveryoneIsToldTheirPart`, `#takeGivesTheRealItemOrPutsItBackWhenTheInventoryIsFull`, `#museumPutsItStraightOnAFreePlinthWithAPlaque`, `#destroyKeepsItThirtyDaysAndUndoPutsItBack` |
| A42 with the owner offline: a return waits on the Returned page; the return, a destroy and its undo are told at the next login, in order, with the reasons; the Returned page is withdrawn from during the Intermission | `a42-curate-offline.mjs`; unit: `CurationTest#anOfflineOwnerIsToldAtTheirNextLogin` |
| The curator view: by command, by sneak-clicking the archive anchor and the figure; a plain click, or no `seasons.curate.view`, opens the archive view; no click moves anything, in the view or the action menu; an op is offered every action, one node only its action, view alone none; an unknown player or season is refused; without the node `/hof curate` isn't there | `m4-curate-view.mjs`; unit: `CurationTest#theViewShowsTheArchiveAndAClickOffersTheActions`, `#eachNodeOffersItsOwnActionAndViewAloneOffersNone`, `#unknownPlayersAndSeasonsAreRefused`, `#sneakClickingAFigureOpensTheCuratorViewAndAPlainClickTheArchiveView` |
| Rollbacks: Take with a full inventory and a plinth taken while the reason is asked for leave the item in the archive, audited as refused; destroying the helmet draws the figure again without it; `curate.requireReason: false` runs the action as soon as it is chosen, "no reason given" | `m4-curate-rollback.mjs`; unit: `CurationTest#aPlinthTakenWhileTheReasonIsAskedForLeavesTheItem`, `#withoutARequiredReasonChoosingIsEnough`, `#aSlotThatChangedSinceTheViewOpenedMovesNothing`, `#actionsOneAfterAnotherEachRun`, `#anUnansweredQuestionTimesOut` |
| Undo: a destroyed helmet waits in the bin through a restart and comes back to its slot and the figure, audited; a second undo, an unknown id and one 30 days old are refused, the bin letting the last go | `m4-curate-undo.mjs` (two sessions); unit: `CurationTest#theRecycleBinLetsGoAfterThirtyDays` |
| A Take stopped at `CURATE_JOURNALLED`, `CURATE_REMOVED` and `CURATE_DELIVERED` leaves the sword exactly once, settled when the curator is back and audited as recovered; the other three actions at each step likewise | `m4-curate-crash-journalled.mjs`, `m4-curate-crash-removed.mjs`, `m4-curate-crash-delivered.mjs` (two sessions each); unit: `CurationTest#aTakeStoppedOnceJournalledLeavesTheItemInTheArchive`, `#aTakeStoppedOnceRemovedPutsTheItemBack`, `#aTakeStoppedOnceDeliveredStands`, `#eachActionStoppedPartWaySettlesWithTheItemExactlyOnce` |
| Import undo and curation never both have an item: an undo is refused while a curation of the record runs, and while a curation a crash left open waits for its curator; once it settles, the undo puts back what the record holds (questions 225) | `m4-curate-import-undo.mjs` (two sessions); unit: `CurationTest#anImportUndoIsRefusedWhileACurationOfTheRecordRuns`, `#anImportUndoIsRefusedWhileACrashLeftACurationOfTheRecordOpen` |
| Discord: the season's end and the launch posted to the public channel once each, in order, after a 500 and a 429 (retried after the wait asked for), the launch with no coordinates; a tripwire hit goes only to the admin webhook (A9 widened), season posts never do | `m4-discord.mjs`; unit: `DiscordPostsTest`, `DiscordWebhooksTest#retriesWhenRateLimitedAndKeepsOrder`, `#eachWebhookHasItsOwnLane`, `#givesUpAfterTheLastRetry`, `#aPostAfterCloseIsDropped` |
| The admin webhook gets a reconciliation repair and a recovery run (a `/museum add` a crash stopped, settled when the op is back), none on the public channel; without an admin webhook no alert is posted | `m4-admin-webhook.mjs` (two sessions); unit: `AdminAlertsTest`, `JournalRecoveryTest#theReporterHearsHowEachAttemptEnded`, `DiscordPostsTest#withoutAnAdminWebhookAlertsPostNothing` |
| Webhook URLs come from `secrets.yml` or the environment, which overrides it, and are never shown | unit: `ConfigLoaderTest#theEnvironmentOverridesTheSecretsFile`, `#webhooksMustBeHttpsAndAreNeverQuoted`, `ConfigCommandsTest#secretsAreNeverShownOrSetAndNeitherIsAnythingElseInTheFile`; the scenario harness can't set a server's environment |
| Archive slots: each item the view shows knows its slot; changing one works the content hash out again; a record is rewritten in place keeping its `DataVersion` | unit: `ArchivePagesTest#eachShownItemKnowsItsSlotInTheRecord`, `#changingASlotChangesTheHashAsArchivingWould`, `#slotKeysReadBack`, `ArchiveFilesTest#aRewriteChangesTheRecordInPlaceAndKeepsItsDataVersion` |

Built: `curate/Curation` (the command under `/hof`, the view, the action and plinth menus, the reason prompt taken from chat, the transaction queued per curator, recovery, undo and the hourly purge) and `curate/CurateFiles` (`data/curate/` while a curation runs, `data/recycle/` for 30 days); `ArchiveSlot`, `ArchivePages#slots`, `ArchiveRecord#item` and `#with`, `ArchiveFiles#rewrite`; `Museum#freePlinths`, `#placeCurated` and `#holds`; `Vault#returnItem` with a reference; `HallService#bindCuration` for sneak-clicks; `curate.requireReason`; the `seasons.curate.*` nodes; three crash points; and on Paper choice menus, closing a menu, `AsyncChatEvent` input and sneaking on figure clicks (`Menus#openChoice`, `#close`, `Events#chat`, `ChatInput`, `Intent.UseDisplay#sneaking`). Discord: the end and launch posts; `announce/AdminAlerts`, fed by the tripwire, reconciliation, journal recovery (`JournalRecovery.Reporter`) and curation; a sender lane per webhook in `DiscordWebhooks`. The bots' webhook receiver serves a path per webhook and can fail on purpose (ADR 0003). Decisions: `docs/questions.md` 214 to 225.

## M5

**Cell tooling** (branch `m5-cell-tooling`). The spec's milestone list gives M5 no lettered scenario, so this part widens three that the wand touches and adds its own. Tagging by command is unchanged: `m1-hall-commands`, `m3-zone-commands`, `m3-shape-commands`, `a50-import` and `a41-dry-run` pass as before. Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| The wand: `/hof wand` for Hall admins only; sneaking, a left and a right click make a selection, shown with its size; a wand click breaks and opens nothing; after `/hof cell new` the first selection inside the gallery becomes the cell's bounds, once, refused over another cell, and no later selection (nor one after `/hof cell info`) moves it; bounds that would leave an anchor outside are refused; one reaching outside stays a selection, which `/hof cell bounds` then refuses as the command does; `/hof gallery bounds` with no corners takes it; a plain right click opens the anchor menu, and each of the six types lands on the clicked block (archive, plaque) or in front of the face clicked (the rest), facing the admin; the file reads as the same anchors tagged by command; "remove" only where there is an anchor; outside every cell refused; a museum's menu offers an egg plinth for a season without one; a wand held by a non-admin, and a plain blaze rod, are just items; the selection is gone after a relog | `m5-wand.mjs`; unit: `WandTest` (every case above, with `#theWandCellTakesOneSelectionOnlyAndNeverMovesBoundsItHas` and `#newBoundsMustHoldEveryAnchorTheCellHas`), MockBukkit: `PaperWandTest#onlyAMarkedWandIsAWand`, `#aWandClickIsRaisedWithItsSideAndTakenOver`, `#onlyTheMainHandCountsAndItsOffHandTwinIsTakenOverToo`, `#aClickTheCoreLetsGoIsAnOrdinaryClick` |
| A30 and A41 widened: `/season zone add <id> box` with no corners takes the selection in its dimension (a Nether one too) and keeps a player out; typed corners win; `outside box` takes the selection's x and z; a box around the spawn refused; with no selection, or a half one left by a corner in another dimension, it asks for corners and names the wand | `m5-wand-zone.mjs`; unit: `ZonesTest#aBoxWithNoCornersTakesTheWandSelectionInItsDimension`, `WandTest#aCornerInAnotherDimensionStartsANewSelection` |
| A51 widened: the Season 1 cells' bounds are set with the wand, as the import steps say | `a51-import-owner.mjs` |
| Template capture: markers saved by a real structure block in SAVE mode as `seasons:booth` and found by name, each marker an anchor (the archive marker anchoring the barrel under it), the markers air and no structure block left; a file of that name in `templates/` wins; refused, nothing changed, with no figure marker, two plaques, one gate corner, an unknown `seasons:` marker, an archive marker over nothing, a chest holding items, a hopper, a chest with a loot table, a dropped item, a spawner; an unknown name lists the templates | `m5-template-capture.mjs`; unit: `StampTest#eachTemplateRefusal` (spawner and hopper minecarts too), `#templatesAreFoundInTheFolderThenSavedStructuresThenTheJar` |
| `/hof stamp`: three alcoves side by side from where the admin stands, every block as the template has it, a cell each with its footprint and anchors; `--step 0 0 8`; `--rotate 90`, `180` and `270` with every anchor on the block the game put its marker on (the barrel, the wall, air where each marker stood) and the yaw turned; a copy over a cell, outside the gallery (copy 2 of 2 too, so copy 1 isn't placed either) or over a build, a bad `--rotate` or `--step`, an unknown option or gallery each change nothing; audited; stamped cells handed out, drawn at season end with the figure turned as stamped, the barrel opening the archive view | `m5-stamp.mjs`; unit: `StampTest#copiesStandSideBySideWithTheirMarkersAsAnchorsAndAir`, `#aStepSpacesTheCopiesAndARotationTurnsThemAndTheirAnchors`, `#aCopyOutsideTheGalleryOverACellOrOverABuildChangesNothing`, `StampPlanTest` |
| A stamp stopped at `STAMP_STARTED` (nothing placed) and at `STAMP_PLACED` (copies placed and saved, the gallery file not written) is finished at startup: each copy once, no marker left, both cells written, nothing waiting in the journal; a template's entities (an item frame) once per copy too | `m5-stamp-crash-started.mjs`, `m5-stamp-crash-placed.mjs`, `m5-stamp-crash-entities.mjs` (two sessions each); unit: `StampTest#aStampACrashInterruptedIsFinishedAtStartupFromItsPlan` (entities counted by the copy's mark), `StampPlanTest` (the plan's `format-version`) |
| The templates in the jar: `alcove` and `plinth` stamp with no `templates/` folder, a file of the same name overrides one, and a plinth stamped in the museum takes `/museum add` | `m5-default-templates.mjs`; unit: `DefaultTemplatesTest` (the committed files are the generator's, in the jar's resources, at 26.3's data version, and pass the rules for both gallery kinds) |

Built: `hall/Wand` (selections, the wand cell, the anchor menu, egg plinths in museums), `hall/Selection`, `hall/CellEdits` (bounds and anchor edits shared by the commands and the wand), `Intent.UseWand` decided before anything else, `wand.item` in config.yml, `/hof wand`, and `/hof cell bounds`, `/hof gallery bounds` and `/season zone add … box` and `outside box` with no corners; templates: the `Templates` port and `TemplateScan`, `hall/Template` with its rules, `hall/TemplateLibrary` (`templates/`, then a structure block's `seasons:` save, then the jar), `hall/StampPlan` (the game's rotation, the default step, the saved plan) and `hall/Stamper` (`/hof stamp` with `--step` and `--rotate`, checks before any change, journalled as `STAMP_STARTED` and `STAMP_DONE` with the plan under `data/stamps/`, copies a tick apart, markers to air, the dimension saved before the gallery file, recovery, audit); the `alcove` and `plinth` templates generated from code in core's tests (`DefaultTemplates`, `./gradlew :core:writeDefaultTemplates`) and packed into the jar; on Paper the marked wand item, wand clicks raised from `PlayerInteractEvent` with their off-hand twin dropped, the action bar, and `PaperTemplates` through the `StructureManager`. The test plugin's `/scenario use` takes `left` and `face=` (ADR 0003). Decisions: `docs/questions.md` 226 to 238.

Review of #25: the wand cell takes one selection, only for a cell just made and without bounds, and bounds never leave an anchor outside (a gallery file the next start would leave out); templates refuse loot tables, dropped items, pick-up arrows and spawners; every entity a stamp places carries the copy's mark, so recovery replaces rather than doubles them; the stamp plan has a `format-version` and both stamp files are written atomically. Then a stamp holds its gallery from its checks until its cells are written (and, if it stops, until recovery finishes it), so no cell, bounds or gallery point can change under it: `StampTest#whileAStampRunsItsGalleryCantChangeUnderIt`, `#aStampThatStopsKeepsItsGalleryHeldUntilRecoveryFinishesIt`. Decisions: `docs/questions.md` 239 to 242.

On the way, 26.3 turned out to name a structure palette's block under `id` and its state under `properties`: a file claiming 26.3's data version with the old `Name` and `Properties` reads as air and isn't upgraded, which the first scenario run caught.

## Post-M5: hub, links and decoration

**The Hall as a place to visit** (branch `post-m5-hof-preparation`). The owner changed the spec for this part: the Hall is a hub plus wings, left freely, with links between the hub and each season's spawn, doorway gates that shut only on purpose, and decoration by builders (spec, decision log; readings in `docs/questions.md` 243 to 259). Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A52 Two wand corners mark the hub; the Hall spawn is refused before a hub and outside it; plain `/hof` is refused with no Hall spawn, not sent to a gallery's entry, and lands at the Hall spawn in adventure mode; walking from the hub down the wing and back changes nothing; a visitor and an op in survival can't change anything in the hub | `a52-hub.mjs`; unit: `HubTest#plainHofAlwaysLandsAtTheHallSpawn`, `#theHubCantOverlapAGalleryAndHoldsTheSpawn`, `#hallYmlReadsBackAsWritten` |
| A53 Walking or falling out outside the Intermission just leaves, survival back and nothing saved; `always` returns to the saved spot; during the Intermission, back to the Hall spawn | `a53-free-leaving.mjs`; unit: `HubTest#eachSealingMode` |
| A54 Links: one at Season 3's spawn takes a player to the Hall with no bed, its click taken over, and `/hof leave` returns them to it; its block can't be broken; one into the locked base is refused before Homecoming and works after; one to Season 3's spawn takes them there in survival; a pressure plate link works | `a54-links.mjs`; unit: `HubTest#linksLeadToTheHallASeasonsSpawnOrASpot` |
| A55 A doorway gate is open by default; an admin shuts one cell's and a gallery's; it waits while a visitor is in the cell; an owner opens and shuts their own, an admin opens it; in `bounds` mode an owner isn't moved out when the window closes | `a55-gates-no-moves.mjs`; unit: `GatesTest#aGateIsOpenUnlessShutOnPurpose`, `#aShuttingGateWaitsForAnEmptyCell` |
| A56 With `launch.setWorldSpawn: false` the world spawn stays in the hub; a first-time joiner after launch and a bedless respawn arrive in the hub in adventure mode, and `/hof leave` takes them to Season 3's spawn | `a56-world-spawn-hub.mjs`; unit: `LaunchSequenceTest#launchKeepsTheWorldSpawnWhenToldTo`, `HubTest#arrivingWithNoSpotLeavesForTheSeasonSpawn` |
| A57 A 7-wide doorway gate beside a cell is accepted and survives new bounds by command and wand; bounds two blocks off, a corner away from the cell, and a hand edit putting one there are refused | `a57-doorway-gate.mjs`; unit: `GatesTest#aGateCornerMaySitInTheDoorwayBesideItsCell`, `WandTest#boundsKeepADoorwayGate` |
| A58 `/hof hall check` reports no hub or spawn, a wing across a gap, no entry, cells without bounds or a figure, an odd-sized cell, links leading nowhere or on air, with each gallery's counts, then "All clear." once fixed | `a58-hall-check.mjs`; unit: `HubTest#theCheckReportsWhatDoesntFitTogether` |
| A59 A creative builder and a bypass holder place a crafting table, hopper and ender chest in the hub; an op in survival can't; reconciliation leaves them; a visitor can't use or break them; an owner decorates only their own cell | `a59-decoration.mjs`; unit: `HubTest#creativeBuildersBuildInTheHubAndSurvivalOpsDont` |
| A4 widened: `archive.arrival: hub` wakes everyone at the Hall spawn | `a04-arrival-hub.mjs`; unit: `HubTest#archivingSendsEveryoneToTheHallSpawnWithArrivalHub` |
| A20 widened: a cell assigned before the window is kept, and an `ordered` wing deals the rest in order | `a20-chosen-cells.mjs`; unit: `HubTest#aCellAssignedBeforeTheWindowIsKept` |
| A41 widened: the spawn and a candidate are refused inside the Hall, a hand edit is warned about on reload and reported by the dry run, and launch is refused | `a41-dry-run.mjs`; unit: `HubTest#aSpawnInsideTheHallIsRefusedAndWarnedAbout` |
| A15: a block placed in the hub isn't the furthest block | unit: `HubTest#theHubIsHallForBuildingAndFurthestBlocks` |
| Quick tagging: `/hof cell new <gallery>` makes c1, c2, c3, each taking its selection and the wand's figure from the cell's floor | `hof-cell-tagging.mjs`; unit: `HubTest#cellNewWithoutAnIdTakesTheNextFree`, `WandTest#theCellsFloorFindsTheCellForAFigure`, `#inTheHallButInNoCellTheMenuOffersALinkAndADoorwayGate` |

Scenarios written before the hub keep their behaviour by setting it: `hallToVisit` marks a hub beside its gallery and sets `hof.sealed: always` (a26 to a29, a44, m2-hall-*, m2-hof-restart, m3-frontier-border), `gateGallery` sets `cells.gates: auto` and `cells.moveOut: true` (m2-access-gate, m1-gate-crash), m2-access-bounds sets `cells.moveOut: true`, a25 turns `hof.creativeBuilds` off, and m5-wand's click between cells now opens the link menu.

Built: `hall/HallLayout` and `hall/HallFiles` (`<world>/seasons/hall.yml`: hub, Hall spawn, exits, links), loaded and checked with the galleries (`GalleryRules.check(HallLayout, …)`), left out at startup when broken; the Hall as hub plus galleries (`ConfigSnapshot#inHall`), so protection, zones' exemption, furthest blocks and the map's cut-outs take in the hub; `HallVisits` with the Hall spawn, `hof.sealed`, `hof.leaveWithoutSpot`, links (clicked or stood on) and arrivals by respawn; `Zones#lockedFor`; doorway gates, `cells.gates` and `cells.moveOut` in `Gates`, `GalleryRules` and `CellEdits`; builders in `HallRules`; `HallCheck`; the `/hof hall`, `/hof link`, `/hof gate`, `/hof cell gate`, `/hof gallery gate` commands and `/hof cell new` with no id; the wand's Hall menu; `launch.setWorldSpawn`, `archive.arrival`, spawns refused inside the Hall, and first-time joiners kept in a Hall at the world spawn (`SeasonEntry#welcome`). No new Paper API. Decisions: `docs/questions.md` 243 to 259.

## Post-M5: setting up the Hall

**Setting up the Hall** (branch `post-m5-hall-setup`). The owner asked for this part after setting up a test Hall by hand (spec, decision log; readings in `docs/questions.md` 261 to 284). Built in eight slices, each with its scenarios passing before the next:

1. Command foundations: positions typed absolute, relative, local or `here`, boxes as two positions or `sel`; suggestions on every argument; help from the command trees with a test that every node has text; next-step hints (264 to 268).
2. Visiting: `hof.entry.requireBed`, the `bedDistance` bound, `seasons.hof.anywhere`, `seasons.hof.roam`, admin teleports (261 to 263, 271).
3. Lists, info and removal everywhere, `/hof list` and `locate`, spawn and schedule show and clear, `/season players` and `list` (265, 269, 270).
4. The wand: modes, `/hof sel`, the action bar, outlines (272, 273, 276).
5. Fixing cells: swap, move, rename, redefine, remove, `/hof undo`; rows (274, 275, 277).
6. The Hall's shapes: areas for entries, exits, links and the Hall spawn; gates over decoration; plaque size (278 to 280).
7. Legacy galleries and armour stands (281, 282).
8. `/season reset` and records ahead of the season (283, 284).

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A60 `requireBed: false` lets `/hof` work with no bed while a monster still refuses it; with it on, an op uses `/hof` with no bed, just after damage, a player without `seasons.hof.anywhere` is refused, and the rate limit holds for the op; `bedDistance 17` is refused | `a60-hof-anywhere.mjs`; unit: `HallVisitsTest#anywhereHoldersSkipEveryCheckButTheRateLimit`, `#withoutTheBedRuleOnlyTheOtherChecksApply`, `ConfigLoaderTest#bedDistanceIsZeroToSixteen` |
| A61 during the Intermission a player given `seasons.hof.roam` (`/scenario permit`) walks out, takes a link out and uses `/hof leave`, and stays out, and an op moved out by `/tp` stays out and adds a spawn candidate where they stand; a player without the node is brought back and can't take the link; launch moves everyone, roamers included, to the new spawn | `a61-intermission-roam.mjs`; unit: `HallVisitsTest#roamersAreNeverHeldInTheHall` |
| A62 `/season spawn set at 193 -60 110`, `candidate add west ~-20 ~ ~`, `candidate move`, `^ ^ ^10`, `here`, a zone box from relative corners, `/hof hall spawn ~1 ~ ~ 90`, `/hof hall hub ~-2 ~-1 ~-5 ~9 ~10 ~5`, a cell's bounds, the gallery entry and an anchor relative to the admin, each where typed; a typed spawn in a zone or the Hall refused; a box of three words refused; the console's `~` refused and its absolute position works; a candidate named `1abc` refused | `a62-positions.mjs`; unit: `PositionArgumentsTest` |
| A63 tab completion for galleries, cells (`season-2:`), online and known offline players, templates, candidates and `at`, links, zones and their modes, gate states, anchor types, `~`, `here` and `sel`, and config paths a level at a time with no `secrets`; a player without the nodes is offered none of the admin commands | `a63-tab-complete.mjs` (Mineflayer's `tabComplete`) |
| A64 `/hof help cell`, `help cell row` with its count's range and every option, `help cell bounds`, `/hof help` and `/season help` with each argument's type and choices; `/hof cell` alone and `/hof cell bogus`; a player sees only their own commands; next steps after `gallery create`, `cell new` and `/season end`, only to the admin, and none with `admin.hints: false`; console help as plain text | `a64-help.mjs`; unit: `HelpTest` (every command node has its help text in messages.yml, usage lines, unknown words, what a player sees, hints) |
| A65 `/hof list`, `gallery list`, `cell list free|owned`, `cell info`; an owned cell and gallery can't be removed, others are and their file goes; `hall info`, `hall exit list`, `link info`, `link move`; `zone info` and `--replace`; `spawn show|clear`; candidates; waypoints `--at`, `move`, `list`; `schedule show|clear`; `/season players` and `list`; `/hof locate` a player, gallery, link and the sender; removals and moves audited, and the spawn, candidates and the schedule set and cleared | `a65-crud.mjs`; unit: `HallCrudTest` |
| A66 `/hof tp hub`, `gallery`, `cell`, `player` and `link`, and `/season tp candidate`, by a monster with no bed; `/hof leave` returns from the Hall; landing on a link's block doesn't take it; during the Intermission an op (who holds `seasons.hof.roam` by default) goes out to a candidate and an admin without the node is refused and stays; after launch a waypoint in a locked zone is refused | `a66-admin-tp.mjs` |
| A67 block mode takes the block clicked, `place` mode the block against the face; swap-hands toggles it without swapping and the action bar says so; the action bar names the wand's cell; `/hof sel pos1 ~ ~-1 ~` and `pos2 ~4 ~6 ~8` set a new cell's bounds; `sel info`, `clear` | `a67-wand-place.mjs`; `m5-wand.mjs` and `m5-wand-zone.mjs` pass as before; unit: `WandTest#placeModeTakesTheBlockAgainstTheFace`, `#selCommandsFollowTheSameRules` |
| A68 holding the wand shows the hub, gallery, cells, gate, entries, exit and link as outline entities and labels; a visitor sees none; the wand's cell named on the action bar; a half selection drawn; reconciliation keeps them; putting the wand away, `/hof show on|off` and logging out; after a restart no block display is left | `a68-outlines.mjs` (two sessions; the bots count the display entities they are sent); unit: `OutlinesTest` |
| A69 `/hof cell swap` puts two cells' places back, ids and owners kept; `move` with its anchors, refused outside the gallery; `rename`; `redefine` with the anchors left outside listed and taken off; `/hof undo` puts them back and is refused after another admin's edit; `remove`; a cell archived into is refused without `--force`, and with it the figure stands at its new anchor | `a69-cell-fixes.mjs`; unit: `HallUndoTest#swapExchangesPlacesNotIdsOrOwners`, `#moveRenameAndUndo`, `#undoIsRefusedOnceSomeoneElseChangedTheFile` |
| A70 a 7 × 6 × 7 selection and `/hof cell row season-3 4 --across +z 3 --like c1`: seven outlined boxes, `confirm` writes c2 to c8 numbered from the hub outwards alternating sides, sharing one-block walls, c1's anchors on each, mirrored on the far side; one `/hof undo` takes them back; a row over another cell or outside the gallery refused whole; a preview dropped after 60 seconds | `a70-cell-rows.mjs`; unit: `HallUndoTest#aRowIsPreviewedThenWrittenAndUndoneInOne` |
| A71 sneak-scrolling with the wand at a plaque grows and shrinks its text with the held slot unchanged, and not sneaking changes the slot; `/hof cell plaque` and `/hof gallery plaque`, the cell's own size winning; 0.2 and 5 refused; the size kept through reconciliation and a restart | `a71-plaque-scale.mjs` (two sessions; the size read with `/data`); unit: `AreasTest#areasAndPlaqueSizesReadAndWriteBack` |
| A72 a boxed Hall spawn spreads three arrivals at least a block apart; a boxed gallery entry; a doorway-plane exit and a ceiling-hole exit each send a player passing through back; a flight through a sky-frame link area lands at the Hall spawn | `a72-areas.mjs`; unit: `AreasTest#aMoveAcrossAThinPlaneTriggersIt`, `#hallYmlReadsAreas` |
| A73 a gate over an archway of stairs, a lantern and a chest of diamonds shuts filling only air and opens clearing only iron bars, the archway and the chest as built; iron bars as decoration in the open plane are reported by `/hof hall check` | `a73-decorated-gate.mjs`; unit: `GatesTest#aGateOnlyFillsAirAndOnlyClearsItsOwnBlock` |
| A74 a legacy Season 1 gallery of a barrier-sealed cell with a chest of diamonds and an armour stand in gear, and a legacy gallery of Season 2: no figure anchors asked for, not counted in the dry run, never assigned, nothing drawn; a visitor and a creative builder open the chest as a copy, the builder can't break it or take the stand's gear; `/season end` and `launch` fill the Season 2 gallery beside them; `/hof hall check` lists them as legacy; `/hof import --dry-run` still reads it | `a74-legacy-gallery.mjs`; unit: `HallRulesTest#aLegacyGallerysItemsAreViewOnlyForBuildersToo` |
| A75 an owner decorating and a creative builder place an armour stand; a visitor can't; a dispenser in the hub can't | `a75-place-armour-stand.mjs` (failed before the fix) |
| A76 `/season reset` refused for a non-op holding every Seasons node and during a countdown; for an op: the warnings with counts, `confirm`, then "nope" typed cancels; again with DELETE: a zip of the folder, a legacy chest's view-only copy closed before Seasons stops, `reset-pending` gone once done, the figure gone, survival given back, the files gone but the hub and the cells without owners (`--keep-hall`), Seasons stopped; after a restart `/season init 1` works and the cells are there | `a76-reset.mjs` (two sessions, `@isolated`); unit: `ResetTest` (with `#seasonsMenusCloseAndSeasonsStopsBeforeTheDisplaysGo`, `#anInterruptedResetIsFinishedAtTheNextStart`) |
| A26 widened: the defaults are unchanged | `a26-hof-entry.mjs` passes as before; `a60-hof-anywhere.mjs` |
| A41 widened: typed and relative spawns and candidates are refused inside a zone or the Hall | `a62-positions.mjs`; `a41-dry-run.mjs` passes as before |
| A53 widened: a roamer isn't brought back during the Intermission | `a61-intermission-roam.mjs`; `a53-free-leaving.mjs` passes as before; unit: `HallVisitsTest#roamersAreNeverHeldInTheHall` |
| A54 widened: a link with an area and no block | `a72-areas.mjs`; `a54-links.mjs` passes as before |
| A55 widened: shutting and opening touch only air and the gate block | `a73-decorated-gate.mjs`; `a55-gates-no-moves.mjs` and `a57-doorway-gate.mjs` pass as before; `m2-access-gate.mjs` now has the gate shut around a chest in its plane instead of waiting for it (questions 280) |
| A58 widened: legacy galleries, a gate plane holding its own block | `a74-legacy-gallery.mjs`, `a73-decorated-gate.mjs`; `a58-hall-check.mjs` passes as before |
| Records ahead of the season are reported in `/season status` and to admins joining (questions 284) | unit: `ResetTest#aRecordArchivedBeyondTheSeasonIsReported` |

Built: `command/Positions`, `Words`, `Suggester` and `CommandHelp` (help, unknown words and next steps over every registered tree, decorating it before registration; `CommandNode#merge` joins trees from several classes), `CommandSuggestions`; `SpawnCommands` gains `set at`, `show`, `clear`, `candidate move` and `/season tp`; `MarkerCommands` gains `--at`, `move` and `list`; `ZoneCommands` gains `info` and `--replace`; `SeasonCommands` gains `schedule show|clear`, `players` and `list`; `HallVisits` gains `seasons.hof.anywhere`, `seasons.hof.roam`, `adminGo`, exit and link areas with crossing on a move's line; `HallLists`, `CellFixes`, `CellRows`, `PlaqueScale` and `HallOutlines` in `hall/`; `HallService` gains landing in areas, undo and gallery removal; `Gallery.Areas`, `Gallery.Kind.LEGACY`, anchor areas and scales, link areas, read and written by `GalleryFiles` and `HallFiles`; `Gates` sets only a plane's own blocks; `HallRules` keeps legacy galleries' items; `ResetCommand`; config `hof.entry.requireBed`, `wand.outlines`, `admin.hints`; and on Paper suggestions, `PaperOutlines`, the wand's swap-hands and scroll, scaled text displays, the armour stand spawn fix, operators, objectives and Seasons stopping itself. The test plugin gains `/scenario console`, `swap-hands` and `scroll`, and `place-entity` spawns a creature with the game's own reason (ADR 0003). No new dependency: the reset's zip is `java.util.zip`. New Paper API is in `docs/paper-api.md`.

## Security fixes

**The security review's High and Medium findings** (branch `security-fixes`; `docs/security-review.md`, readings in `docs/questions.md` 285 to 288). Each scenario was written first and failed before its fix.

Passing end to end on Paper 26.3:

| Finding | Scenario | Test |
| --- | --- | --- |
| H1 an anvil's, stonecutter's and villager's inputs are archived with a full inventory and an item on the cursor; nothing is handed back after the clear | `sec-workstation-inputs.mjs` | unit: `ArchivingTest#whatAMenuHandsBackAfterTheClearGoesIntoTheRecordNotThePlayer`, `PaperInventoriesTest` |
| M1 XP orbs mending a worn chestplate during the archive no longer fail it; commands wait while held, an admin's excepted | `sec-hold-mending.mjs` | unit: `IntentRouterTest` |
| H3 an emptied inventory after a crash before `ARCHIVE_CLEARING` isn't taken as cleared; a crash after it still finishes; a vault page whose archive is open can't be withdrawn from | `sec-empty-after-crash.mjs` (two sessions); `a07-crash-*` pass as before | unit: `ArchivingTest#anEmptyInventoryBeforeTheClearWasJournalledIsNotTakenAsCleared`, `#aCrashAfterTheClearWasJournalledFinishesWithAnEmptyInventory`, `VaultTest#aPageWhoseArchiveIsStillOpenCantBeWithdrawnFrom` |
| H2 an archive that fails after the vault is sealed is put back (no page, no open operation), the player held with their commands waiting, and archived on the retry; a player busy at the end is held, admins told, and archived once free | `sec-failed-archive-contained.mjs`, `sec-busy-at-end.mjs` | unit: `ArchivingTest#aFailedArchiveIsPutBackAndThePlayerHeldUntilItGoesThrough`, `#aPlayerBusyAtTheEndIsHeldAndArchivedOnceFree`, `#aStuckRecoveryIsRestartedFromWhatThePlayerCarriesNow`, `#aStuckRecoveryIsntRestartedWhileThePlayerCarriesNothing`; `JournalRecoveryTest#anAbortedArchiveIsClosed` |
| M2 200 vault clicks with a full inventory journal nothing and give nothing | `sec-vault-flood.mjs` | unit: `VaultTest#aBurstOfClicksWithAFullInventoryJournalsNothing`, `JournalRecoveryTest#eachPlayersOpenOperationsFollowTheJournalAsItChanges` |
| M3 a tagged copy in a bundle is taken out at the sweep, the bundle and its stick kept; a tagged shulker box can't be placed and is deleted | `sec-tripwire-nested.mjs` | unit: `ArchivedTagTest` |

Built: workstation inputs in `PaperInventories` (`inputSlots`, settle, loose, clear) and the late-items check in `Archiver`; the `PickupExperience`, `WearItem` and `RunCommand` intents and their Paper events, denied by `IntentRouter` while a player is held; `ARCHIVE_CLEARING` and `ARCHIVE_ABORTED` in the journal (`Operation#closes`), recovery that accepts an empty inventory only after the clear and seals the vault page again when the player matches, `Archiver#abort`, pending players in `ArchiveHold` retried by `LoginService` every 10 s, `archive.stuck` after 6 tries, `/season reprocess <player> --restart`; `Inventories#fits`, the bounded click queue and throttled notices in `Vault`, the open-operation index in `JournalRecovery`; `ArchivedTag` (tagging and stripping inside bundles and shulker boxes), the placement refusal and the purge of any container opened. Test hooks: `/scenario act-at`, `hold`, `release`, `workstation`, `cursor`, `tagged`, and `place … held` (`ScenarioHooks#armAction`, `#haltNow`, `#hold`, `#release`; `CrashPoints#halted`, so a test's halt never runs the put-back).

Departures from the review's fix plan: the failed-archive scenario changes the inventory with `/scenario act-at` rather than switching the M1 fix off; launch keeps refusing only while an online player is unarchived (a pending player who leaves is held again at their next login); the journal is still compacted only at launch (questions 288). The review's Low items (L1 to L7) wait for a later branch.

## M6

**Public release** (branch `m6-release`; readings in `docs/questions.md` 289 to 294, ADR 0006, ADR 0003's M6 amendment). Each scenario and unit test was written first and failed before its code.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A43 with 20 bots, 30 zones and a full rollover (end, Intermission, launch, a minute of the Frontier, Homecoming), Seasons adds under 1 ms a tick on average and drawing displays never more than 5 ms to a tick, measured by the tick meter, with Paper's bundled spark profiling alongside | `a43-performance.mjs` (`@isolated`); unit: `TickMeterTest`, `DrawQueueTest` |
| No scenario server reports to bStats: it is off for every plugin before each boot | `m6-metrics-off.mjs`; unit: `UsageChartsTest` |
| Every setting is described, and the bundled `config.yml`, `secrets.template.yml` and `docs/config.md` are generated from the descriptions | unit: `ConfigReferenceTest` |

Built:

- **A43.** `scenario/TickMeter`, `MeteredDisplays`, the meter in `ScenarioScheduler` and `ScenarioHooks#meter`; `/scenario perf warm|start|stop` in the test plugin (`ScenarioPerf`). Drawing cells now goes through `hall/DrawQueue`, a display at a time within 2 ms a tick (the clearing and the figure together), a cell's steps before the next cell's; reconciliation looks again at a cell once its draw is done. `m4-admin-webhook` waits for the Intermission's award redraw before changing a figure. Before that, A43 measured 2.4 ms a tick on average and a 65 ms tick of drawing; now about 0.4 ms and 2 to 3 ms. Scenario servers take 40 players, and a scenario can set its own timeout.
- **bStats.** Shaded and relocated into both jars: Seasons as 35499 with `usage/UsageCharts` (`PaperMetrics`), Seasons Web as 35500. `runServer` and the scenario shard turn bStats off before every boot.
- **Config reference.** A Configurate `@Comment` on every setting of `SeasonsConfig` and `Secrets`; `ConfigReference` (a build tool in the core's tests) and `./gradlew :core:configReference` write the bundled files and `docs/config.md`.
- **CI.** A `newest-api` job compiles against `paperApiNewest` (`-PpaperApi`), required by the `build` check.
- **Publishing.** `release.yml` uploads its jars, then publishes the Seasons jar to Hangar (`io.papermc.hangar-publish-plugin`) and Modrinth (Minotaur) from jobs of their own, with `HANGAR_API_TOKEN` and `MODRINTH_TOKEN`; a version with a hyphen is a beta.
- **Docs.** A README for server owners; building, layout and releasing in CONTRIBUTING.

Release targets: Hangar `gr33nMari0/SeasonsMC` (Release and Beta channels) and Modrinth `seasonsmc`, with both secrets set on the repository (questions 292). Nothing has been published yet: the first tag will be the first upload.

## Post-M6: server log

**Rich, quiet server logs** (branch `server-logging`; reading in `docs/questions.md` 295). Each scenario and unit test was written first and failed before its code.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| Every Seasons line is labelled `[Seasons]`; a fresh start writes a summary of at most 10 lines ending "Ready in", with setup problems pointing at `/hof hall check`; `/season info` says Seasons is idle; `/seasons` is an alias; init and reload each log a line | `log-startup.mjs`; unit: `StartupSummaryTest` |
| A season's turn (init, end with four players, launch, Homecoming) logs one line per milestone, one archive summary and no line naming a player, with no warnings and at most 15 lines | `log-milestones.mjs` |
| A43's whole run (20 players, 22 cells, 30 zones) writes at most 20 Seasons lines | `a43-performance.mjs` |
| Repeated warnings are throttled with a count of those left out; debug areas switch on and off; webhooks are named without their token | unit: `LogThrottleTest`, `DiscordWebhooksTest` |

Built:

- **One logger.** `core/log/SeasonsLog` (named `Seasons`, debug areas), `DebugArea` and `LogThrottle`; every core and integrations class logs through it. `logging.startupSummary` and `logging.debug` in `SeasonsConfig`, regenerated into `config.yml` and `docs/config.md`; the live config sets the debug areas.
- **Startup summary.** `StartupSummary`, filled at the end of `Seasons.start()`.
- **Milestones.** Lines in `SeasonCommands` (init, end, cancel, reload), `SeasonService` (one archive summary: `RolloverArchiver#archive` now returns the stacks archived), `LaunchSequence`, `Zones`, `LoginService`, `Curation`, `Dragon` and `Seasons.stop()`; `BlueMapPublisher` says when BlueMap is hooked.
- **Quiet.** `Reconciler` logs a pass's repairs in one line; `Tripwire` and `DiscordWebhooks` throttle; `Announcer#adminsNote` tells admins without a log line; logins, archives, zone refusals, Hall interactions, Discord posts, map publishes and command runs are debug lines.
- **Commands.** `/seasons` alias; `info.idle` in `messages.yml`.

## M7 part 1: web server and API

**Seasons Web's server, login and API** (branch `m7-web-api`; readings in `docs/questions.md` 296 to 302, ADR 0003's M7 amendment). Each scenario and unit test was written first and failed before its code.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A48, API half: without a login the season, who's online (area, never coordinates), the event feed, the map link and the Hall answer, leaderboards are refused and a profile is its summary; with one, every response is `private, no-store` and profiles, leaderboards and archived gear as text answer | `a48-public-dashboard.mjs`; unit: `VisibilityTest`, `WebTest`, `ItemTextTest` |
| A49: behind a trusted proxy each `CF-Connecting-IP` has its own 5 device codes a minute; from an untrusted address the header is ignored | `a49-proxy-client-ip.mjs`; unit: `ClientIpTest`, `RateLimiterTest` |
| Off by default: `web.yml` written with `enabled: false` and `127.0.0.1:8019`, nothing listening, `/web` says so | `m7-web-off.mjs`; unit: `WebConfigTest` |
| Every line players read is in Seasons Web's `messages.yml`, device names and "seen" times included; `/web privacy` failures point to the log rather than repeating an exception | `m7-sessions.mjs`, `m7-privacy.mjs`; unit: `SmallPartsTest`, `WebTest` |
| Bind rules: beyond localhost only with an https `public-url`; an http one refused; the port is the owner's; a port in use reported | `m7-web-bind.mjs`; unit: `WebConfigTest` |
| `/.well-known/seasons.json`: name, versions, API version, features, login methods, CORS `*`, no cookie | `m7-well-known.mjs` |
| Device-code login: 8 characters with no look-alikes, only the asking browser collects, `__Host-` HttpOnly Secure SameSite=Strict cookies, no token in bodies, only hashes stored, single use, wrong codes limited and audited | `m7-device-login.mjs`; unit: `DeviceCodesTest`, `SessionStoreTest`, `WebTest` |
| Codes expire after 5 minutes | `m7-device-expiry.mjs`; unit: `DeviceCodesTest` |
| `/web sessions` and `/web logout [id\|all]`, audited; sessions end after 30 days; a logout, or an admin node taken away, holds while the device is making requests, in memory and in `sessions.json` | `m7-sessions.mjs`; unit: `SessionStoreTest` |
| Seasons API outside `>=1.2 <2.0`, including a Seasons from before 1.2 that has no `apiVersion()`: Seasons Web disables itself and says which version it needs | unit: `SmallPartsTest` |
| Every endpoint at each access level; `seasons.web.admin` for health, never from op alone | `m7-access-levels.mjs`; unit: `WebTest` |
| Per-field visibility from `web.yml`, and `public: false` | `m7-visibility.mjs`; unit: `VisibilityTest` |
| `/web privacy` hides and shows a player on leaderboards; it and sessions survive a restart | `m7-privacy.mjs` (2 sessions); unit: `PrivacyTest`, `BoardsTest` |
| The event stream: joins, firsts, phase changes and announce-zone entries; keep-alives every 30 s; streams capped per visitor | `m7-event-stream.mjs`; unit: `EventHubTest`, `ApiEventsTest` |
| CSP (frames only from the map's address and Spotify, never framed), nosniff, no referrer, HSTS; http links left out; labels plain | `m7-security-headers.mjs`; unit: `WebConfigTest`, `SmallPartsTest` |
| Per-visitor and per-account rate limits with 429 and Retry-After, free again after a minute | `m7-rate-limits.mjs`; unit: `RateLimiterTest`, `WebTest` |

Built:

- **Seasons API 1.2.** The season, who's online, profiles, galleries, archives as text, leaderboards, waypoints, an event feed (`api.event.SeasonsEvent`) and the leaderboard privacy flag. In Seasons, `core/snapshot` (`ApiService`, `ApiEvents`, `ItemText`, `Regions`, `SeasonViews`, `Boards`, `SkinUrl`): the season looked at every second, who's online every `api.refresh` and at joins and leaves, views read on a worker. `Players#presence` and `Statistics#stored` in the ports, with their Paper side; `privacy.leaderboardHidden` in the player record; `api.refresh` and `api.afkAfter` in `config.yml`.
- **Seasons Web.** `WebSettings` and `SettingsFile` (Configurate, shaded and relocated), `WebConfig` (bind and public-url rules, links, frame origins), `Visibility`, `ClientIp`, `RateLimiter`, `DeviceCodes`, `SessionStore`, `Audit`, `FileWriter`, `EventHub`, `Routes`, `WebServer` (JDK `HttpServer` on virtual threads), `WebCommands` and `PaperWebCommands`, `Web` and `SeasonsWebPlugin` (API version check, admin check, health sampler).
- **Tests.** `WebScenarioHooks` and `OffsetClock`; `/scenario web reload`; a web port per shard; `lib/web.mjs`.

Left for part 2: the dashboard page, second-screen mode, the connect page, the museum browser and season history, Seasons Web on Hangar and Modrinth.

## M7 part 2: the dashboard and the connect page

**The dashboard page, second-screen mode and the public site** (branch `m7-dashboard`; plan in `docs/plans/m7-dashboard.md`; readings in `docs/questions.md` 303 to 316; ADR 0007). The scenarios were written first, then the code. With A48's page half, both of M7's scenarios pass, so M7 is done.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A48, page half (A48 in full with part 1's API half): a visitor's page shows the season clock, who's online with dimension and region, the feed (a join arriving live), the map framed from its own address and Season 2's Hall, with no leaderboards, only Alex's profile summary and no coordinates anywhere; logged in by the code the page shows, leaderboards appear and Alex's profile shows full statistics and the sword as "Edge, Diamond Sword, Sharpness V"; every answer to a request carrying the session is `private, no-store` | `a48-public-dashboard.mjs` (Chromium through the tunnel); unit: `AssetsTest`, `WebTest#thePageSettingsSayWhatThisViewerMaySee`; JS: `format.test.mjs` |
| A49 | unchanged (`a49-proxy-client-ip.mjs`); every browser scenario also reaches Seasons Web through the tunnel's `CF-Connecting-IP` |
| The live widgets: countdowns to the planned end and a dated Homecoming by the server's clock (the browser's an hour fast), the end's countdown when it starts, who's online, the deaths board after a death with the viewer's row marked, the feed with a first, an announce-zone entry and a phase change, Spotify's embed and each link | `m7-dashboard-live.mjs`; unit: `ApiReferenceTest#homecomingIsPlanned…`, `WebTest#theSeasonSaysWhenHomecomingIsPlanned…`; JS: `clock.test.mjs`, `format.test.mjs` |
| Reference pages: season history (both seasons, the one now marked, its players), the Hall browser by season, the museum's trophy with its label, season and credit, the zones in force and Homecoming in words, waypoints with Nether coordinates by floor division, and the converter both ways with negative numbers | `m7-dashboard-reference.mjs`; unit: `ApiReferenceTest`, `WebTest#historyAndTheMuseum…`; JS: `convert.test.mjs` |
| Profiles: Alex's season card with every statistic in words, the first Alex won, the cell linking to the gallery; gear as text with enchantments in roman numerals (a book's stored one too), a trim and a stack's count, each with our own icon; a visitor sees Sam's summary until `profiles: public`; `/web privacy` shows on Alex's leaderboard | `m7-dashboard-profile.mjs`; JS: `format.test.mjs`, `page.test.mjs` (icons) |
| Player-written text stays text: an item named `<img src=x onerror=alert(1)>`, a waypoint and a link label with markup show as written, make no element and run no script | `m7-dashboard-text.mjs`; JS: `page.test.mjs` (no code that parses HTML) |
| Visibility on the page: a hidden region, map (as a link too) and players-only feed are left out and never asked for, public leaderboards shown, the feed appears once logged in; `public: false` shows only the login | `m7-dashboard-visibility.mjs`; unit: `WebTest#aHiddenMapIsNoLinkEither`, `VisibilityTest` |
| The map framed when its CSP names the dashboard; a card linking to it with `X-Frame-Options: DENY`, `frame-ancestors` naming another site, or nothing answering; a frame that never loads gives way to the card after 10 s | `m7-dashboard-map.mjs` (stand-in maps); unit: `FramingTest`, `WebConfigTest#theMapIsTheFirstFramedLink` |
| Logging in on the page in Chromium and WebKit without a reload, no cookie readable by script; an expired code offers a new one; `/web logout all` sends the page back to the public view with a notice | `m7-dashboard-login.mjs` |
| Admin widgets: health, Sam waiting to be archived, the audit log without positions, for `seasons.web.admin` only, not for an op alone | `m7-dashboard-admin.mjs`; unit: `ApiReferenceTest#pendingPlayers…`, `#anAuditEntryWithoutItsDetails`, `WebTest#historyAndTheMuseumArePublicAndTheAdminListsAreForAdmins` |
| Second-screen mode in WebKit at iPad sizes: web.yml's widgets in order (an unknown one a load warning), dark, large type, nothing to scroll; a join, a leave and a restart of Seasons Web followed with no reload; the wake lock asked for on load and again on coming back into view; without the API it says so; upright, it asks to be turned | `m7-second-screen.mjs`; unit: `WebConfigTest#screens…`; JS: `wake.test.mjs`, `stream.test.mjs` |
| The page keeps the security rules on every route, logged in or not: no CSP violation, script error or request to another site; its files typed, with ETags and 304s, and nothing else served | `m7-dashboard-csp.mjs`; unit: `AssetsTest` (no image or texture in the jar), `WebTest#thePageAndItsFiles…` |
| The connect page end to end: served from its own address, given the dashboard's, it names the server and lands on its dashboard, where logging in works | `m7-connect.mjs` |
| The public site: addresses accepted and refused with reasons; only a Seasons instance accepted and a dashboard on another site never followed; the flow in Chromium and WebKit (an instance, not https, junk, not Seasons, no answer, a timeout, `?server=`); a CSP on every page, nothing from another site, every link resolving | `site/test/address.test.mjs`, `instance.test.mjs`, `connect.spec.mjs`, `site.spec.mjs` (`npm test`, the `site` job in `build.yml`) |

Built:

- **Seasons API 1.3.** `SeasonSummary`, `MuseumView`, `PendingPlayer`, `AuditEntry`, `SeasonView#plannedHomecoming`; in Seasons, `core/snapshot/ApiReference` (pure) behind `ApiService#seasons`, `museum`, `pending` and `audit`.
- **Seasons Web.** `Assets` (the page's files from the jar), `Framing` and `MapProbe`, `screens:` in `WebSettings` checked by `WebConfig`, the five new endpoints and `plannedHomecoming` in `Routes`, `dashboard.*` in `messages.yml`, `Messages#section`.
- **The page.** Plain HTML, CSS and ES modules in `web/src/main/resources/.../dashboard/`, no build step: `app.mjs` (routes, refresh, stream, second screen), `live.mjs` and `pages.mjs` (widgets), `login.mjs`, `format.mjs`, `items.mjs`, `convert.mjs`, `clock.mjs`, `stream.mjs`, `wake.mjs`, `dom.mjs` (text nodes only), `icons.svg` (ours). `:web:jsTest` runs their unit tests with `node --test` under `check`.
- **The public site.** `site/public` (home, `connect/`), `site/test`, `.github/workflows/pages.yml`, and a `site` job required by the `build` check.
- **Tests.** ADR 0007: Playwright 1.65.0 (test-only) with Chromium and WebKit; `testkit/bots/lib/tunnel.mjs` (an HTTPS proxy adding `CF-Connecting-IP`, stand-in maps, a static site) and `lib/browser.mjs`; CI installs and caches the browsers. Timings for the new scenarios in `testkit/scenario-timings.json`.

Different from the plan: the egg wall is checked by `ApiReferenceTest` rather than a scenario (a dragon kill by a player needs a full End fight), and AFK, shown from part 1's flag, by part 1's scenarios rather than a new one; a CORS refusal isn't a case of its own in `connect.spec.mjs`, since Playwright answers stubbed requests as CORS allows (it fails the fetch as no answer does); the site's tests run with `npm test` in their own CI job rather than a Gradle task.

The public site's address is `seasonsmc.petepeterepeat.com` (`site/public/CNAME`). Needs the owner: switch the repository's Pages source to "GitHub Actions" (until then `pages.yml` fails at its deploy step), set the same custom domain in the Pages settings, and point a DNS-only `CNAME seasonsmc → gr33nMari0.github.io` at it in Cloudflare.

## M8: reliable links

**Links from anywhere to anywhere, the wand anywhere, anchors and boxes edited in place** (branch `m8-reliable-links`, #40; plan in `docs/plans/m8-reliable-links.md`; readings in `docs/questions.md` 317 to 334; ADR 0003's M8 amendment). Each scenario was written before its code and failed first.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A77 A sign, a button, a door and a lever made links are taken only by a click, never by standing in, on or walking into them; the click is taken over; a plate fires underfoot; a one-block area fires on walking in; a `both` tile fires both ways | `a77-click-only-triggers.mjs` |
| A78 Far from the Hall and in the Nether, the wand's menu makes a button a link to the Hall at once; a block put aside is taken by `/hof link add`; a trigger clicked with the wand makes no second link; `seasons.admin.hof` alone gets the menu | `a78-wand-anywhere.mjs`; unit: `WandTest#outsideTheHallTheMenuOffersLinks`, `#aPendingTriggerIsTakenByLinkAdd`, `#aTriggerOpensItsEditor` |
| A79 Links from x y z, `~`, `here`, `sel` and a point to a spot, `here`, a point, a link's landing (beside its trigger), Season 3's spawn, the Hall, a gallery and `return`, each by `/hof link go`, and by their triggers | `a79-link-combinations.mjs` |
| A80 A sign, a button and a doorway on one link; `--two-way` and the partner's trigger; arriving beside the other button, not on it; remove refused while paired, `unpair`, `pair`, `remove --both` | `a80-link-shapes.mjs` |
| A81 Seasons 1 and 2's spawns recorded (Season 1's inside the locked base), Season 3 and 5 and the Hall refused; a two-way link to Season 1's spawn refused before Homecoming, taken after it, and back to the hub with no bed | `a81-past-season-spawns.mjs` |
| A82 Link signs given, placed glowing with their lines as a trigger, clicked to the Hall; unbreakable for a visitor; a builder gets the sign back and the trigger goes; refused without `seasons.link.place` | `a82-link-items.mjs` |
| A83 Points added, moved, listed, renamed, gone to and removed; rename rewrites links leading to it; removals refused while used, `--force`; `info` with name, triggers and access; lists by destination and nearness; undo; audited by id | `a83-links-crud.mjs` |
| A84 The admin's sneak-click opens the editor and takes nothing; a visitor's takes the link; save changes destination, name and access (in links.yml and audited); lead here; a button after the node is gone refused | `a84-link-editor.mjs` (through `/scenario dialog`); unit: `WandTest#aTriggerOpensItsEditor` |
| A85 Sign lines gold and bold, mixed colours, glowing without ink and dull again; a click tag stripped; a hand-written sign untouched; refused without `seasons.link.text.style` | `a85-link-text-style.mjs`; unit: `SelectionFacesTest#onlyStyleTagsSurvive` |
| A86 A floating text clicked to its link; walking through and left clicks only once set; scale and a styled line; one text and one hitbox after a restart and `/hof reconcile` | `a86-floating-text-links.mjs` (two sessions); unit: `LinksMigrationTest#linkTextsAreDrawnOnce` |
| A87 A command block's `@p`, `@a[distance=..5.5]` and `@e[type=pig]`; a hurt player refused into the Hall by default, sent with `--checks none`; a player without the node can't send | `a87-command-block-links.mjs` |
| A88 The Hall and a season's spawn open to a plain player, a point link op-only; the link's own node, the wildcard and a group's node; `when played` | `a88-link-permissions.mjs` |
| A89 A left-click takes the gallery's box with its east face; sneak-scrolls and a step of 10; apply once, undo; into the hub refused, cancel; expand, contract, shift; a link's area and a point's box | `a89-nudge-faces.mjs`; unit: `SelectionFacesTest` |
| A90 The Hall spawn, a Hall exit, a gallery's entry and exit from the wand's menu on a block, and three of them from the selection; a visitor lands at the new spawn and leaves by the new exit | `a90-entries-exits-wand.mjs` |
| A91 A 1.2 `hall.yml` with seven links copied once into `links.yml`, `hall.yml` byte for byte as it was, the startup line, buttons and signs click-only, plates, tiles and areas as before; the report, `trigger kind` and `done`; a visitor in the Hall across the restart goes home | `a91-links-upgrade.mjs` (two sessions); unit: `LinksMigrationTest` |
| A92 `/hof 1` at a legacy gallery, "no entry yet" with the next step for an op, Season 7 has none, `/hof tp gallery`, still out of the draw | `a92-visit-legacy-gallery.mjs`; unit: `HubTest#aSeasonsLegacyGalleryIsVisitable`, `#aGalleryWithoutAnEntrySaysSo`, `#legacyGalleriesStayOutOfTheDraw` |
| A93 A link edit leaves `hall.yml` alone, a hub edit keeps its frozen link; a frozen link changed as the previous jar would is reported by the check, imported, undone and forgotten; the 1.2 forms word for word, a stone tile firing underfoot; `seasons.admin.hof` alone runs link commands | `a93-links-downgrade.mjs` (two sessions); unit: `LinksMigrationTest#writesCarryTheFrozenLinksThroughWithNoSchemaVersionChange`, `#theCheckReportsLinksLeadingNowhereAndChangedOldLinks` |
| A94 Labels for a cell's figure, archive, plaque, trophy and entry, a link's trigger and landing and a point; none for a visitor; the wand cell's line lists what it has; gone with the wand | `a94-anchor-markers.mjs` |
| A95 A figure picked up, turned and put down, undone; the second of two archives moved, the first staying; outside and another cell refused; a left click puts one back; `cell anchors`, `anchor move` and `unanchor #1` | `a95-anchor-drag.mjs` |
| A54, A61, A72 widened: their 1.1-form links work as before; A54 reads links.yml | `a54-links.mjs`, `a61-intermission-roam.mjs`, `a72-areas.mjs` |
| A67, A68, m5-wand widened: the wand cell's line lists its anchors; the menu in a cell offers a link, and outside cells and the Hall a link to the Hall at once | `a67-wand-place.mjs`, `a68-outlines.mjs`, `m5-wand.mjs` |

Built: `hall/HallLayout` (links with triggers, access, conditions, landings and pairs; points; `hall.yml`'s frozen links and the upgrade note), `LinksFiles` (`links.yml`), `LinkService` (destinations, landings, access, the trigger index by chunk, the upgrade), `LinkCommands` (the new grammar, triggers, pairs, points, signs, floating text, send, the upgrade commands), `LinkWorld` (link signs, a builder breaking a link block, floating texts drawn from `links.yml`, the editor on a sneak-click), `LinkEditor` (the form and its buttons), `LinkText` (style tags only), `BoxEdits` (nudging faces), `AnchorDrag` (moving anchors); `HallVisits` takes links by their triggers and check levels; `HallService` writes `hall.yml` and `links.yml` each only when their own parts change; the wand's link menu anywhere, Move and box picking; outlines for every anchor, trigger, landing, point, edited face and held anchor; `/season spawn record` and `clear [season]`; `/hof <season>` for legacy galleries; ports: `BlockInfo#interactable`, `World#writeSignLine`, `#glowSign`, `Displays#spawnLinkText`, `#spawnHitbox`, `Inventories#giveLinkItem`, `Menus#openForm`, `CommandSource#select`; intents `PlaceLinkItem`, `EditSign`, `HitDisplay`, `WandDrop`. On Paper: dialogs, interaction hitboxes, sign text, link signs, `Bukkit#selectEntities`, new permissions in `paper-plugin.yml`. Test plugin: `/scenario dialog`, `/scenario unpermit`; scenario servers allow command blocks.

Different from the plan:

- `hof.links.returnToLink` stays where it is rather than moving to `links.returnToLink` (questions 320); the arrival grace is off by default and links use `/hof`'s rate limit (321).
- Copied plates and tripwire are `both`, not `step`: they fired on a click in 1.1 too (319).
- A93 doesn't start the previous release's jar: it checks what that jar reads (`hall.yml` left as it was, its links carried through Hall edits, no schema bump) and simulates its edit; a two-jar scenario needs the released jar on the scenario servers, which they don't fetch.
- Exits don't take trigger kinds, since a kind in `hall.yml` is a key the previous Seasons can't read (326); a link to `return` is a clickable exit.
- The wand's Move waits for a click rather than timing out, and doesn't carry the block under an anchor or drag gate corners; sneak-scrolling a floating text's size, nudging zone boxes and the anchors' facing arrows were left for later (330 to 332). The unused settings for them aren't in config.yml.
- Per-link permission nodes aren't registered one by one with the server; the static ones are declared in `paper-plugin.yml` (322). A88 checks access through Bukkit attachments, as LuckPerms reaches plugins, not with LuckPerms installed.
- A43's widening (200 links and 600 triggers) wasn't added: triggers are looked up by chunk (`LinkService#blockAt`), areas and texts scanned as before.

## On hold

Within M0 to M3 nothing is on hold: what was left is built (Finishing M0 to M3, above). These wait for later milestones, each placed there by the spec's milestone list or by `docs/questions.md`:

| Item | Milestone | Why then |
| --- | --- | --- |
| The `DragonSlain` API event (seasons-api has no events yet) | M4 | Milestone list; questions 194 |
| Recovering `--force` displaced items in the curator view | Later | Questions 23 and 221: no command of the spec's opens a displaced file |
| Seasons Web on Hangar and Modrinth | M7 | Questions 292 |
| Fabric and NeoForge adapters; Bedrock players through Geyser | Later | Milestone list ("Later: Seasons Adapters") |

## M9: dashboard and docs design overhaul

**One design for the site, the docs and the dashboard; full public docs; finding a dashboard from the game address; rich previews; customisable dashboards** (plan in `docs/plans/m9-design-overhaul.md`; readings in `docs/questions.md` from 335; ADRs 0008 to 0011). Delivered in three pull requests rather than the plan's nine, because the site, the docs and discovery link to each other and the dashboard's parts share one settings file:

| Pull request | Phases | Checks |
| --- | --- | --- |
| `m9-design` (#42) | 0, design foundation | `site/test/design.test.mjs` (WCAG AA for every token pair), `theme.spec.mjs` (the theme rule in Chromium and WebKit) |
| `m9-site` | 1 to 4 and 8: the site, generated references, the docs, discovery, the rules for agents | `site/test`: strict CSP, links, previews, axe on every page, generic content, docs coverage against the code, the connect flow against stubbed DNS; `SiteReferenceTest`, `WebCommandReferenceTest`, `DiscoveryTest`; `m7-connect`, `m9-discovery` |
| `m9-dashboard` | 5 to 7: the dashboard's look, help, previews and layouts | `WebTest` (preview tags, pictures, hidden players, short links), `WebConfigTest`, `layout.test.mjs`, `help.test.mjs`, `page.test.mjs`; `m9-dashboard` (login page, Help, theme, layout editing, a shared layout's unavailable widget) and every `m7-*` scenario |

The public site is published at each release tag (`pages.yml`), so the docs describe the version people can download.

## 1.4.1: Hall fixes

**Cells that take in their walls, late returners' cells and plaque text that clipped into walls** (the parts of `docs/plans/m11-setup-and-hall.md` marked 1.4.1: H1, H2's diagnosis and fix, H4; readings in `docs/questions.md` 339 to 346). Branch `hall-fixes-patch`.

Passing end to end on Paper 26.3:

| Scenario | Test |
| --- | --- |
| A96 Two cells selected from the outside: the bounds warning, `/hof hall check`, an owner decorating refused on the walls, floor and roof but breaking what they placed, `/hof cell shrink` previewed and confirmed, again with nothing to do, `/hof undo`, then `/hof gallery shrink` for both | `a96-cell-walls.mjs`; unit: `CellWallsTest` |
| A97 Two players from before `/season init`, away until the season ended: one back in the Intermission and one after launch each get a free cell and a figure there; a figure anchor moved redraws the figure at once | `a97-late-returners.mjs`; unit: `LateReturnersTest` |
| A98 A plaque on a wall block in front of its north face, fixed, full size; one in a three-block nook shrunk to fit, listed by `/hof hall check`; one with no facing given north from its open side and listed so; one on the floor floating and turning as before | `a98-plaque-fit.mjs`; unit: `PlaqueFitTest` |
| A71 widened: a new gallery plaque size draws the plaques again | `a71-plaque-scale.mjs` |

Built: `CellWalls` (wall faces, the walls kept per decorating window), `CellShrink` (`/hof cell shrink`, `/hof gallery shrink`), `cells.protectShell` in `HallRules`, `HallService.ensureArchivedCell` and the redraw on a changed cell (`bindRedraw`), `PlaqueFit` (placement, fitting and the guessed facing), the anchor's `facing` in gallery files, `/hof cell plaque <cell> facing`, fixed text displays (`Displays#spawnText(…, fixed)`).

**H2's cause.** A player Seasons had no record for, who had played before `/season init`, was archived into the init season at their next login, but earning a cell asked for play time Seasons had seen in that season, which was none, so no cell was handed out and no figure drawn. At TheRanch that was everyone who hadn't logged in between installing Seasons in Season 2 and the rollover. Players with a record who were merely offline at the end were never affected.

Different from the plan:

- The wall warning needs two faces or more (questions 341): bounds that take in only their floor are common and not warned about, though `cells.protectShell` still keeps the owner off that floor.
- Shell protection only refuses breaking; placing and using are as before (342).
- Placeholder figures, `/hof why` and the cell CRUD stay for 1.6 as planned; museum plinth plaques keep their old placement (344).

## M10: rich dashboard and web operations

Plan in `docs/plans/m10-rich-dashboard.md`; readings in `docs/questions.md` from 347. Three pull requests, as the plan has them.

### Part 1: web operations (branch `m10-web-ops`)

O1 to O4, the hosting docs (§D), scrolling lists (L2), and from R9 the admin permission split and the paged audit log.

| Scenario | Test |
| --- | --- |
| `/web reload` names what changed, the dashboard shows it at once and a device stays logged in; a broken web.yml isn't applied and the dashboard keeps running; `enabled: false` is applied; a player has no such command | `m10-web-reload.mjs`; unit: `WebTest#reloadAppliesWhatChecksOutAndKeepsRunningOtherwise` |
| `/web check` behind the tunnel: an unknown setting and the one meant, missing settings, the public-url reaching this dashboard, the proxy trusted with its header, no game addresses, no map; the proxy not trusted; no public-url; nothing changed; a player has no such command | `m10-web-check.mjs`; unit: `WebTest#theCheckSeesItsOwnRequestArriveThroughTheProxy` (discovery, SRV) |
| An older web.yml with the admin's notes: the startup log, `--dry-run` changing nothing, the upgrade's backup and each setting added with its comments, nested ones in their section, every admin line kept; nothing missing after, and nothing to add again | `m10-web-upgrade.mjs` (two sessions); unit: `YamlUpgradeTest` |
| `seasons.web.admin.audit` alone: the audit log and not health or pending; the 1.4 shape, paging back with no overlap, the kind and player filters, a bad limit; the log scrolls in its card as a labelled region and loads older entries; `seasons.web.admin` shows health | `m10-admin-audit.mjs`; unit: `AuditLogTest` (cursors through one instant, filters, older months), `VisibilityTest#eachAdminWidgetNeedsItsOwnPart`, `SessionStoreTest#grantsAreKeptAndA14AdminFlagMeansEveryPart` |

Built: `Grants` (the widget children of `seasons.web.admin` on sessions), `SettingsAudit` (missing, unknown and `[fill me]` settings), `YamlUpgrade` (adding settings to web.yml as text), `WebCheck` and `SelfCheck` (the check, and its own request seen arriving), `Web#reloadChecked`; in the core `AuditLog#page` and its cursor; Seasons API 1.5's `AuditQuery` and `AuditPage`; the dashboard's `scrolling` lists; the docs' Addresses and hosting group.

Different from the plan:

- `bind` applies on `/web reload` too, since the listener starts again; nothing waits for a restart (348).
- `/web check` looks DNS up through the same DNS-over-HTTPS resolvers as the discovery check, not the JDK's resolver (349).
- `/web upgrade` adds settings as text, without a YAML library, and doesn't comment out removed settings, since none have been removed (351). messages.yml isn't upgraded.
- No startup message to admins as they join: the hint is in the log and in `/web reload`'s reply (352).
- The hosting docs are a sidebar group of their own at `/docs/hosting/`, and the old page is a hidden link to its new place rather than a redirect (355).
- The audit log's search and filters on the page wait for part 3, with the rest of R9; the API already takes them.

### Part 2: layout and look (branch `m10-layout`)

L1, L3 to L5 and the chart modules; readings 356 to 368.

| Scenario | Test |
| --- | --- |
| The framed map fills its card's body at phone, iPad portrait, iPad landscape and desktop sizes in both themes, taller than wide on a phone; nothing runs off sideways; axe finds nothing serious in either theme; full screen on and off; the pop-out link | `m10-layout.mjs`; unit: `layout.test.mjs` |
| A tip opens on hover, closes with Escape, opens on focus and closes on blur, and a tap opens and closes it on a touch screen | `m10-layout.mjs` |
| Leaderboards as bars in the palette, read as a list of name and value with the bars hidden from screen readers | `m10-layout.mjs`; unit: `charts.test.mjs` |
| The editor offers the map exactly its sizes and Extra large makes it 12 wide, announced | `m10-layout.mjs`; unit: `layout.test.mjs` (sizes, minimums) |
| An admin's default layout starts with an admin widget, and memory is a ring that says its share | `m10-layout.mjs`; unit: `layout.test.mjs` (default layouts, second screen, 1.4 layouts kept) |
| Every chart colour stands out 3:1 on both card surfaces in both themes, the categorical colours differ and the steps grow | `site/test/design.test.mjs` |

Built: `charts.mjs` (sparkline, bars, stacked bars, area, ring and tiles, with their geometry tested in Node), `tooltip.mjs`, named sizes and default layouts in `layout.mjs`, the editor's size menu, the map's tools, the chart tokens in `design/tokens.css`, and 17 pixel icons in `design/icons.svg`.

Different from the plan:

- The map's view is remembered only when the map is on the dashboard's own address: browsers keep another site's frame address to themselves (356).
- Bars carry their numbers in their own list rather than a hidden table (364).
- Only the leaderboards and server health use charts in this part; the other kinds wait for part 3's data (365).
- The icons are in `design/icons.svg` with the others, not a `design/icons` folder (366).
- The demo dashboard (L6) waits for 1.5.x (368).

### Part 3: rich data (branch `m10-data`)

R1 to R9 and the API additions; readings 369 to 386.

| Scenario | Test |
| --- | --- |
| The public catalogue is the server's advancements, with Adventuring Time's biomes as its criteria and no recipe unlocks; Alex's biomes, granted, show to Alex with the counts; Sam sees only the counts; a visitor nothing; an admin everything; everyone's counts carry no biome; Alex offline still reads, from the game's file; `/web privacy` hides Sam's counts from Alex but not from Sam; on the page the explorer's summary, a tile per biome, the visited ticked, **To go** hiding them, and the checklists | `m10-biomes.mjs`; unit: `WebTest#aPlayerSeesTheirOwnProgressAndOnlyOthersCounts`, `WebTest#theCatalogueAndTheFirstsBoardArePublic`, `data.test.mjs` (biome groups, names) |
| The firsts board: Stone Age claimed by Alex with its title, Acquire Hardware, the Nether and the first diamond up for grabs, the total and the claims per player, none for a season never played; on the page as Sam the headline, **Up for grabs**, a pin to My goals kept in the browser with a share code; Sam claims it and the board and the goal update live; the share code carries the goals to Alex's browser | `m10-firsts.mjs`; unit: `data.test.mjs` (goals, share codes, what counts as done) |
| Three samples an hour apart in daily files; online counts public with no names, 24 busiest hours, a bad range refused; Alex's history to Alex, by profiles to Sam, not to a visitor, hidden from Sam by `/web privacy` but not from Alex or an admin; TPS over time for an admin; the Hall's floor plan in blocks from the wing's corner, none for a season with no Hall; the notices, an expired one gone; the server at a glance's charts, My season's sparklines and the floor plan on the page; `history.enabled: false` samples nothing and hides the charts | `m10-history.mjs`; unit: `WebTest#theHistorySamplesAndChartsWhoWasOnline`, `WebTest#theHeadlineStatsAreSecondsBlocksAndCounts`, `WebTest#noticesComeDownAtTheirUntil`, `PlansTest`, `data.test.mjs` (columns) |
| The audit log's kind filter asks the API, a player with nothing shows none, the search narrows what's loaded; refused interactions by kind for the audit grant and not for a player | `m10-admin-audit.mjs` |

Built: Seasons API 1.5's `AdvancementCatalogue`, `PlayerAdvancements`, `FirstClaim` and `HallPlan`, with `catalogue()`, `advancements(uuid)`, `allAdvancements()`, `firsts(season)` and `hallPlan(season)`; in the core the `Advancements` port's catalogue, biomes and progress (online, and offline from the game's file), and `Plans`; in Seasons Web `History` (the history store), `DataRoutes` (the rich data endpoints), notices and history in web.yml, nine visibility keys, and the scenario hook `/scenario web sample`; on the dashboard `data.mjs` (the explorer, checklists, firsts board, My goals, My season, server at a glance, notices), `biomes.mjs`, `goals.mjs`, a column chart, the Hall's floor plan, health charts and the audit log's filters.

Different from the plan:

- No spike was needed for names: titles come from the server, criteria are put in words (369).
- Everyone's counts have their own endpoint, `GET /api/v1/advancements/progress` (371).
- Bonus biomes are named but not tracked: the game doesn't record them (374).
- The headline stats are the General tab's; blocks placed and mined and diamonds wait for an API that carries them (376). No separate season summary: the archive is it (377). My season compares stats with last season, not advancements (378).
- The server at a glance names who reached the Nether and the End first rather than counting everyone who has (381).
- The admin setup checklist waits for M11's wizard; `/web check` gives it in game (384).
- Zones on the map and their legend stay as the rules widget has them: locked zones are already BlueMap areas.
- The scenarios grant criteria with `/advancement` rather than walk a bot through biomes, which a flat test world doesn't have.


## M11: setup wizard, zone tools, Hall and museum fixes

Plan in `docs/plans/m11-setup-and-hall.md`; readings in `docs/questions.md` from 387. The Hall fixes H1, H4 and the diagnosis of H2 shipped in 1.4.1.

### Part 1: the Hall (branch `m11-hall`)

H2's placeholders, cell CRUD and `/hof why`, H3 and H5; readings 387 to 391.

| Scenario | Test |
| --- | --- |
| Strict as installed: no lever, lectern or boat; allowed in the hub and only there; a bare lectern takes no book; a boat is sat in and stays in the Hall | `m11-hall-policy.mjs`; unit: `HallPolicyTest` (each place, the strict list, lecterns, boats) |
| No dropping as installed or in a wing; with trading on, dropped in the hub and picked up by another; left at the countdown, given back, and nothing dropped after | `m11-exchange.mjs`; unit: `HallPolicyTest` (Homecoming, rolled off, restarts, quitting, the Returned page) |
| A placeholder for an owner away at the end, bare; `/hof why` and `/hof player`; its card; the login swaps it for one real figure in their gear | `m11-placeholder.mjs`; unit: `HallPolicyTest` (off, by hand, cards, each missing step) |
| `/hof kit` only in the owner's own cell while decorating; the reminders; the preview; moving the figure and placing a missing archive; refused in another cell; taken back on leaving | `m11-cell-kit.mjs`; unit: `HallPolicyTest` |

### Part 2: the museum (branch `m11-museum`)

M1 to M3; readings 392 and 393.

| Scenario | Test |
| --- | --- |
| A museum made by command away from the hub, with a plinth, an egg plinth, a board and a tour; `/museum` with the bed check, its list and `/museum leave`; a plinth's view with nothing to take and its card; `/hof gallery kind` both ways; a link to the museum | `m11-museum.mjs`; unit: `MuseumTest` (refusals, stories, the tour's links, boards, kinds, visits), `ApiReferenceTest` (stories) |

Also fixed: an egg plinth's plaque kept the text it had at the season's end and never gained the awards.

### Part 3: zones (branch `m11-zones`)

Z1, Z2, Z4 and Z3's codes; readings 394 to 397.

| Scenario | Test |
| --- | --- |
| A polygon walked corner by corner with the command and the wand; a draft on BlueMap that locks nothing; confirmed; a draft around the spawn never confirmed; a square minus a circle; a group; codes; walked into after launch | `m11-zone-draw.mjs` (with BlueMap); unit: `ZoneToolsTest` (geometry, nesting, codes, marks), `ZonesTest` (drafts, groups) |
| A circle and an outline around the explored land, and by time spent, without generating any | `m11-zone-suggest.mjs`; unit: `ZoneToolsTest` |
| A43 with a polygon and a difference among the zones | `a43-performance.mjs` |

Different from the plan: drawing on the dashboard's map waits for M15 (396).

### Part 4: setup (branch `m11-setup`)

S1 to S7; readings 398 to 404.

| Scenario | Test |
| --- | --- |
| In Setup nothing ends or launches; the wizard's steps; a checkpoint at each; a stamped cell rolled back, refused while a block was changed; finishing only once nothing fails; nothing to go back to after a season ends | `m11-setup.mjs`; unit: `SetupTest` (a fresh install, an existing one, every step, files, settings and the season put back, blocks, past players, presets and upgrades) |
| Imports say `--backed-up` | `a50-import.mjs`, `a51-import-owner.mjs` and the import crash scenarios |
| The dashboard's checklist | `WebTest`, `VisibilityTest` (the new grant) |

Built: `setup/` (`Setup`, `SetupState`, `SetupWizard`, `SetupCommands`, `SetupChecks`, `Checkpoints`, `BlockLog`, `Presets`), `ConfigUpgrade` and `YamlUpgrade` in the core, and the dashboard's Setup widget. Clicks in messages now take placeholders, filled in only with ids, positions and codes.

### Part 5: the practice world (branch `m11-sandbox`)

P; reading 405.

| Scenario | Test |
| --- | --- |
| The practice world built from its templates with Seasons' commands, nothing wrong in its Hall, a rollover in it, and nothing of a player's in what is packed | `m11-sandbox.mjs`; unit: `SandboxTemplatesTest` |

Built: `templates/sandbox/`, `:core:writeSandboxTemplates`, `:testkit:sandboxZip` and the release workflow's sandbox job, which attaches the zip to the GitHub Release.

### After the code review

Ten findings over the whole milestone, all fixed with a test each where a unit test can reach them:

- Checkpoints keep their blocks as points of one log, so taking one again never loses an earlier one's.
- A rollback undoes exactly the cells imported since, by what the checkpoint's galleries say, stopped and crash-finished imports included.
- An item read back from the world goes back only by the vault, under its own id; a menu's overflow stays in the world until the vault has it.
- `/season setup past` never passes over a season still to be archived.
- A blocked zone is refused from another zone of its group, and a group's conditions open it as one.
- A museum's tour leaves another's alone, whatever their ids; a shape's area counts ground between any heights.

## 1.7.0: the End event, Homecoming after the dragon, and past seasons (branch `feat/dragon-and-unlock-events`)

Readings 412 to 418.

| Scenario | Test |
| --- | --- |
| A99: the End locked with `--in the_end`, a real end portal refused with the zone's message, a countdown with its broadcast, bar and seconds, then Go and the portal open | `a99-end-unlock.mjs`; unit: `ZonesTest` (countdowns shown, outlasting a restart, skipped, stopped, Homecoming's, the End drawn from elsewhere) |
| A100: Homecoming a minute after the dragon, announced with a bar while the old world waits, then by itself | `a100-homecoming-after-dragon.mjs`; unit: `ZonesTest` (skipped with `--now`, a restart during the wait), `UnlockConditionsTest`, `ZoneFilesTest` |
| A101: the status line before the kill, and who holds the egg after it | `a37-dragon-egg.mjs` (widened); unit: `DragonTest` (the flag cleared again when the End comes back with it, left set after the kill) |
| Past seasons' firsts filling their egg plinths; an older trophy's season and credit | unit: `MuseumTest` |
| The end credits reset with the other resets, or kept | unit: `ArchivingTest` |

## 1.8.0: what's coming, decorating at Homecoming, ranked cells and the Hall map (branch `feat/whats-next-1.8.0`)

Readings 419 to 426.

| Scenario | Test |
| --- | --- |
| A102: Homecoming after the dragon brings decorating, cells ranked by deaths with the best nearest the hub | `a102-decorating-at-homecoming.mjs`; unit: `RankedCellsTest` (by play time, by another measure, with Homecoming, a shortfall in status), `UpcomingTest` |
| A103: the banner, the Rules and zones widget, the glance and a toast in a browser; the Hall page on the season being played, its plan flat with the hub, under the Hall map | `a103-dashboard-coming.mjs`; JS: `next.test.mjs` (words for every moment, the banner's pick, toasts, turning a plan); unit: `ApiEventsTest` (the new events) |

## M12: season recaps, history and export (1.9.0, branch `docs/plan-m12`)

Plan: `docs/plans/m12-recaps-and-history.md`, approved by the owner 2026-12-07 with recaps shared unless a player opts out, the recap a book that opens, and yearbook figures for everyone but players who keep theirs private. Readings 445 to 452.

| Scenario | Test |
| --- | --- |
| A132: the summary at the Intermission, recaps announced and opened as a book with no item, `/season recap` for yours and another's, `/web recap private` refusing others but not an admin, `/season history`, `/season summary rebuild` | `a132-recap-at-intermission.mjs`; unit: `RecapsTest` (summaries, ranks and totals, the card line, a late player joining, privacy kept across a restart, history and records across two seasons, a change and a server record, the upgrade writing a missing summary) |
| A133: the recap page logged in, another's while shared and gone once private, a visitor asked to log in, the History page, axe in both themes and on a phone | `a133-recap-page.mjs`; JS: `recap.test.mjs` (spread, records, careers, comparisons, ordinals, units) |
| A134: Download my data, once an hour and only your own; a bundle that verifies; a yearbook served by the dashboard, loading nothing from elsewhere, a private player named without figures | `a134-export-and-yearbook.mjs`; unit: `RecapsTest` (a bundle's files, a changed byte failing verify, names outside the exports folder refused) |

Built: `core/history/` (`Figures`, `SummaryFiles`, `Summaries`, `Recaps`, `HistoryService`, `Bundles`), Seasons API 1.9 (`SeasonFigures`, `RecapView`, `figures()`, `recap()`, `setRecapHidden()`, `RecapsReady`), and in Seasons Web `RecapRoutes`, `Yearbook`, `/web recap`, `/web yearbook`, recap previews and the dashboard's `recap.mjs` (the recap page, seasons side by side, records and careers).

Different from the plan: careers, records and comparisons are worked out in the browser from `GET /api/v1/figures`, so there's no `career` endpoint; the yearbook is written by Seasons Web (`/web yearbook`), which holds the design files it copies, not by `/season yearbook`.

## M13: votes, events and the season picker (1.10.0, branch `m13-votes-and-picker`)

Plan: `docs/plans/m13-votes-and-season-picker.md`, built on the owner's go-ahead (2026-12-08). Readings 453 to 470. Spec amended: Season picker and Votes sections, the seed as a secret, ballots and pins the first web writes, the out-of-scope exception for pruning, `game` in season files, the decision log and scenarios A115 to A123. ADR 0013 records Web Push with the JDK only.

| Scenario | Test |
| --- | --- |
| A115: a seed set in secrets.yml; the picker, pins, a vote and Discord; the seed in no response, post or log line, in any encoding; detection never writes secrets.yml | `a115-seed-secret.mjs`; unit: `PickerTest#theSeedLeavesTheServerNowhere…` |
| A116: a phone-sized player view and the presenter view; a pin near Season 2 warned, a green one with its stronghold; votes live on the presenter; a moderator starts and ends the vote from the dashboard; the winner shown; axe on the phone view | `a116-picker-browsers.mjs`; JS: `picker.test.mjs` (the QR code read back, the map's coordinates, the BlueMap bridge's checks); unit: `PickerTest#aPinNearAPastSeasonIsWarned…`, `WebTest#writesNeedALoginAndTheSessionsCsrfToken` |
| A117: `/season pick`, `pick vote`, `pick accept` and `--confirm`: the candidate, the spawn, the stronghold, the drafted zone | `a117-pick-in-game.mjs`; unit: `PickerTest#acceptingTheWinner…` |
| A118: a winner far from every stronghold, bypassed with a reason, accepted; the bypass audited | `a118-bypass.mjs`; unit: `PickerTest#aWinnerFarFromEveryStronghold…` |
| A119: with BlueMap, the Season picker marker set with land, strongholds and pins, gone when the picker closes; the web addon in BlueMap's web root, talking only to the dashboard's address | `a119-bluemap-picker.mjs`; JS: `picker.test.mjs` (messages from any other address refused) |
| A120: a verdict anywhere at once with no preview; suggestions prepared after the version is confirmed; a preview ready and one over budget, within the budget | `a120-overview-and-budget.mjs`; unit: `PickerTest#suggestionsArePrepared…`, `#aPinAnywhereInTheRing…` |
| A121: previews on one version, the server on another: the warning in `/season status` and the launch dry run, and launch goes ahead | `a121-version-warning.mjs` (the scenario-only `scenario-game-version.txt`) |
| A122: the dry run keeps a built chunk and its neighbours; confirmed, at the next start the losing previews' chunks are pruned, the build stays and the backup is there | `a122-prune.mjs`; unit: `PruneTest` (real region files: the plan, a changed chunk skipped, a crash put back from the backup and run again, the margin not spreading) |
| A123: `/season version set` and `show`, the picker's red areas, a start on a new version appending to the season played only | `a123-versions.mjs`; unit: `PickerTest#versionsAreBackdated…` |
| Votes, announcements, calendar and notifications | unit: `PickerTest#aCustomVotePasses…`, `TallyTest`, `PushTest` (a message decrypted as a browser does, the VAPID signature, the .ics feed and its reminders) |

Built: `core/picker/` (`SeedSecret`, `PickerState`, `PickerMap`, `Survey`, `Suggestions`, `Previews`, `Tally`, `PickerService`, `PickerCommands`, `Votes`, `Versions`, `RegionFiles`, `PrunePlan`, `Pruner`, `PruneRunner`), `Announcements`, `PickerLayer` and the world port's picker calls, the Paper bootstrap (`SeasonsBootstrap`), the BlueMap picker set and web addon (`Addon`, `seasons-picker.js`), Seasons API 1.10, and in Seasons Web `PickerRoutes`, `Push`, `Calendar`, CSRF tokens, request bodies for writes, the dashboard's `picker.mjs`, `pickmap.mjs`, `qr.mjs`, `bridge.mjs`, `votes.mjs`, `notify.mjs`, `sw.js` and the app manifest.

Different from the plan: Discord login moves to M16 (questions 465); the coarse biome map is drawn on the dashboard's own map rather than as an image on BlueMap (457); Seasons generates previews itself and uses Chunky only for the accepted spawn (456); the presenter's 2D/3D and focus are moderator cues kept in memory (469). Scenario servers can say where strongholds are (`scenario-strongholds.txt`), since their flat world has none.

## M14

The live Hall, for 1.11.0 (plan in `docs/plans/m14-live-hall.md`; readings in `docs/questions.md` 476 to 482).

| Scenario | Test |
| --- | --- |
| A135 dealt at first join, the live figure in the owner's gear within 5 s, online then last seen, the archive at the end | `a135-live-gallery.mjs`; unit: `LiveHallTest` |
| A136 the live view for a player who played the season, nothing after `/hof privacy inventory off` or while away, nothing taken | `a136-live-view.mjs`; unit: `LiveHallTest#theLiveViewFollowsPrivacy` |
| A137 contents swapped exactly (a chest's items, an armour stand's gear, an item frame's item), owners too, `/hof undo` back | `a137-swap-contents.mjs`; unit: `CellMovesTest` |
| A138 a crash after both cells are written and before `CELL_MOVE_DONE`: both as before, every item once | `a138-move-crash.mjs` (two sessions, `CELL_MOVE_WRITTEN`); unit: `CellMovesTest#aMoveACrashCutShortIsRolledBackFromBothSnapshots` |
| A139 `/hof gallery order … by rank`, its dry run, and no ordering by itself while the window is open | `a139-order-by-rank.mjs`; unit: `CellMovesTest#aGalleryKeptInRankOrderIsOrderedDailyButNeverWhileDecoratingIsOpen` |
| A140 a podium in order, redrawn when the third passes the second, a hidden player left off; a mob-kills leaderboard | `a140-podium-and-leaderboard.mjs`; unit: `HallDisplaysTest` |
| A141 a counter of diamonds mined; a display area protects its podium's block | `a141-counter-and-area.mjs`; unit: `HallDisplaysTest` |
| A142 a showcase follows the ranking with no block changed and deals its cells at the end | `a142-showcase.mjs`; unit: `HallDisplaysTest#aShowcaseShowsTheLeadersAndDealsThemItsCellsAtTheEnd` |
| A43 widened: a live gallery of 22 cells dealt at first join and ten displays in the hub, every bot near | `a43-performance.mjs` |

Built: `CellMoves` (whole-cell snapshots with entities, the journalled swap, the check against the snapshots, the world saved before `CELL_MOVE_DONE`, recovery from both snapshots, undo), `GalleryOrder` (ordering, shifting, `order: rank` daily and at the window's opening and closing), `LiveHall` (live figures, plaques and views, snapshots at quit, privacy, away), `Measures` (one measure model with typed statistics and their baselines), `HallDisplays` (six kinds of display, display areas, showcases), the `World` and `Statistics` port methods behind `CELL_MOVES` and `TYPED_STATISTICS`, and their Paper implementations.

Found while building, on Paper: a structure placed over a filled chest's position dropped the chest's items, and a moved cell's armour stand was cancelled by Seasons' own Hall spawn guard. The move's check against its snapshots caught both and put the cells back; both cells are now emptied before either is written, and the guard lets a move's own placement through.

## M15

Reach, for 1.12.0 (plan in `docs/plans/m15-reach.md`; readings in `docs/questions.md` 483 to 492). M14's carried-over work came first.

| Scenario | Test |
| --- | --- |
| A140 widened: each of two players near a leaderboard sees one line of their own, not the other's | `a140-podium-and-leaderboard.mjs`; unit: `HallDisplaysTest#eachViewerSeesTheirOwnLineUnderALeaderboardAndNobodyElseDoes` |
| A143 the live Hall on the dashboard: online, last seen, no status after `/hof privacy online off`, the podium on the Hall map, "See it in the Hall", My season's switches, axe | `a143-live-hall-dashboard.mjs`; unit: `WebTest#theHallPlanShowsLiveStatusesAndAPlayerChangesTheirOwnLivePrivacy` |
| A144 PlaceholderAPI's `/papi parse` of the season, phase, stage, countdown, rank and top; a hidden player left out | `a144-placeholders.mjs`; unit: `SeasonReachTest` |
| A145 LuckPerms contexts: the open stage at Homecoming, a zone on entering and leaving, no relog | `a145-contexts.mjs`; unit: `SeasonReachTest#theZonePlaceholderIsOffUnlessTurnedOnAndContextsFollowTheZones` |
| A146 Seasons' markers on squaremap and on Pl3xMap, named in `/season status` | `a146-maps-squaremap.mjs`, `a146-maps-pl3xmap.mjs`; unit: `SquaremapPublisherTest` |
| A147 the pseudo-locale in game and on the dashboard, English beside it, a changed line as written | `a147-languages.mjs`; unit: `MessagesLocaleTest`, `WebTest#theDashboardsTextsFollowTheLanguageItAsksFor` |
| A148 `SeasonEnded` with the season's awards, to a subscribed plugin | `a148-season-ended.mjs`; unit: `ApiEventsTest#theEndCarriesTheAwardsOnce` |
| A149 beside WorldGuard: `/hof`, the Hall's protection, and the setup check's advice | `a149-worldguard.mjs`; unit: `CoexistenceTest` |

Built: from M14's review, measures cached by season (N3), live gear from six slots (`Inventories#equipment`, N5), each viewer's own leaderboard line (`ViewerLines`, `Displays#spawnTextFor`, N2), `HallDisplays`' command tree and file split out (N7), and the dashboard part (N1: `liveCells`, `hallDisplays`, `livePrivacy` and `setLivePrivacy` in Seasons API 1.12, the Hall page's statuses, the Hall map's displays, leaderboards' links, My season's switches). Then `core.reach` (`SeasonFacts`, `Reach`, `SeasonPlaceholders`, `SeasonContexts`) with PlaceholderAPI's expansion and LuckPerms' calculator; `SeasonEnded`; squaremap and Pl3xMap publishers over `FlatMap` and `FlatPublisher`, every installed map at once (`MapPublishers`), the map named (D4); languages (`Message#in`, `lang/<locale>.yml`, the pseudo-locale, the check that a translation keeps placeholders and links; the dashboard's `?lang=` and language menu); advisories for WorldGuard and CoreProtect.

Found while building: an English reader fell back to the pseudo-locale as "the same language" (a unit test caught it); `SeasonEnded` was missed when the state already named the next season at the Intermission, and again in CI when a season was recorded and ended within one second, so it now tracks which seasons' ends were told rather than comparing two looks (A148 caught both); asking for placeholders' boards every second without PlaceholderAPI made new Hall displays start from standings up to 30 s old (A140 caught it); the Hall map's SVG was marked as an image while holding links (axe, in A143); twenty bots arriving at a leaderboard drew twenty viewer lines in one tick, 10.6 ms of drawing (A43, in the full suite), so at most three are drawn a tick now (3.6 ms after); WorldEdit's and squaremap's Modrinth version numbers name other loaders' builds too, so their Paper builds are pinned by id.

Not built, and why: Dynmap (no Paper build for 26.x) and a CoreProtect scenario (no 26.3 build); the 100-player synthetic performance scenario and the fake scheduler (N6) stay on the maintenance track; `HallDisplays`' command handlers are still in it.
