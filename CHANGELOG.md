# Changelog

Every behaviour change gets an entry. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and both plugins use [semantic versioning](https://semver.org/).

## [Unreleased]

## [1.12.1] - 2026-12-09

### Added

- A Hall display's text can face one way like a sign (`--facing fixed`) instead of turning to whoever reads it, and can be drawn at any size from 0.25 to 4 (`--scale`). `/hof display set <id> facing|scale <value>` changes either, and `/hof undo` takes it back. A viewer's own line under a leaderboard takes the board's facing and size.
- The wand moves Hall displays: right-click the block a display stands on and choose **Move display** to pick it up, sneak and scroll to turn it, and right-click where it goes (left-click puts it back). **Turn display** turns it a quarter.

### Fixed

- A podium's figures no longer show their own name tag and "NPC" label as well as the podium's text: the podium's text names them. Its title stands higher the bigger its text, so it never overlaps the places.

## [1.12.0] - 2026-12-08

### Added

- The live Hall on the dashboard: the Hall page shows each live cell's owner as its plaque does (online, away or last seen), the Hall map shows display areas and displays, a leaderboard a Hall display shows says "See it in the Hall" with the command that takes you there, and My season has your live cell's three privacy switches, as `/hof privacy`.
- A leaderboard in the Hall shows each player near it one line of their own, which nobody else sees: their place in the top, their place below it, or their number while they hide from the leaderboards.
- PlaceholderAPI: `%seasons_...%` placeholders for the season, phase, stage, day, countdowns, what's coming, zones' unlocks, firsts, a player's cell, and any measure's number, rank and top players (`placeholders.measures`). Players hidden with `/web privacy` are left out; `%seasons_zone%` is off unless `placeholders.playerZone` is on.
- LuckPerms contexts `seasons-phase`, `seasons-stage` and `seasons-zone`, so a permission can depend on the season; they apply at once, without a relog.
- squaremap and Pl3xMap get Seasons' markers as BlueMap does, the season picker's layer included; Seasons publishes to every supported map installed.
- Languages: each player sees Seasons in their game's language, and the dashboard in the browser's, from translations in `lang/<locale>.yml` beside each `messages.yml`. A line the server changed is shown as written to everyone. `messages.locale: server` turns it off. The pseudo-locale `en_xa` tests text for translation.
- `/season setup check` says what to set beside WorldGuard and CoreProtect.
- Seasons API 1.12: the `SeasonEnded` event with the season's awards, and `liveCells`, `hallDisplays`, `livePrivacy` and `setLivePrivacy`.

### Changed

- `/season status` and the startup summary name the web map in use, or say that none of BlueMap, squaremap or Pl3xMap is installed.
- Hall displays' standings are kept per season, so a display never shows the last season's just after a launch.
- A live figure reads only what its owner wears and holds, not their whole inventory.

## [1.11.0] - 2026-12-08

### Changed

- The world is saved to disk, and the save waited for, before an import, a stamp or a cell move is journalled as done.

### Added

- Cells' contents move: `/hof cell contents swap` swaps two cells' blocks, containers and what's in them, decoration (item frames, armour stands, paintings, cushions, items on the floor), anchors and owners; `/hof cell contents move` moves one into an empty cell; `/hof gallery shift` moves a run along by one; `/hof gallery order <gallery> by rank|name|first-join` reorders a gallery's owned cells, the best nearest the hub. Doorways that face apart turn the contents. Each move is journalled and checked, and one a crash cut short is put back exactly at the next start. `/hof undo` and `/hof cell contents undo` put the last one back.
- Live cells: while a season is played, an owned cell shows its owner as they are now, in their current gear, with a plaque saying whether they're online or when they were last seen, their play time and firsts, and a view-only copy of what they carry. It is the new default figure (`cells.inProgressFigure: live`). `hof.live.figure`, `inventory` and `online` say who sees what, and each player turns their own down with `/hof privacy`; `seasons.hof.live.hide`, vanish and locked land show a player as away.
- `cells.dealAt: first-join` gives each player a cell when they first play the season, rather than when decorating opens.
- Hall displays: `/hof display add` puts a podium of the top three as figures, a leaderboard, a counter, a race, a firsts board or a season clock in the hub, a gallery, a museum or a display area (`/hof area add`, which counts as Hall). They measure play time, deaths, distance, mob kills, any General-tab statistic, diamonds and debris, typed statistics such as `mined:diamond_ore` or `killed:zombie`, firsts, awards and advancements, for this season, all seasons or a finished one, and leave players hidden from the leaderboards off.
- Showcase galleries: `/hof gallery showcase <gallery> <measure>` makes a gallery's cells show the season's leaders as live figures, nearest the hub first; at the season's end each cell is dealt to the player it shows.
- `cells.rankBy` takes every measure the displays do.
- A gallery with `order: rank` is kept in rank order by itself, once a day at `cells.orderAt`, and when the decorating window opens and closes; never while it is open unless `cells.orderWhileOpen` is on. `cells.moveEntities: false` refuses cells holding decoration entities.

## [1.10.1] - 2026-12-08

### Fixed

- A prune cut short by a crash or power cut while its backup was being copied could, at the next start, copy the unfinished backup over the world's region files. The backup is now written and flushed in full before anything in the world changes, and a prune cut short before then puts nothing back. A prune that finished just before a crash is no longer undone.
- Notifications are sent only to the push services browsers use (Google's, Mozilla's, Apple's and Microsoft's), on the usual https port. Before, any public https address was taken, which could aim Seasons Web at addresses on the server's own network. Saved subscriptions to any other address are dropped.
- Seasons Web's `secrets.yml`, which holds the notification keys, is readable by the server's user only.

### Changed

- After a prune, BlueMap is asked through its API to draw the pruned regions again, rather than by a console command.
- The BlueMap addon's picker-only login is accepted only as the addon sends it, never as a cookie.

## [1.10.0] - 2026-12-08

### Added

- The season picker: choosing the next season's spawn together. `/season pick open` opens it; players pin spots and vote on the dashboard (`/pick`) or in game (`/season pick`, `pick here`, `pick vote`). Its map is drawn on the server and never from the seed: past seasons' land and the locked zones in red, good land in green, the strongholds and a coarse biome map. Any spot gets a verdict, "Good start" or warnings such as "Too close to Season 2's land"; warnings never stop a pin or a vote.
- Rounds of voting run by moderators (`seasons.picker.moderate`): a single vote, or a shortlist then a final, one vote each or ranked choice, timed, with ties broken by a runoff or a moderator. Moderators rename, merge and remove pins, bypass a pin's warnings with an audited reason, and enter Discord-chat tallies as votes by moderator. The moderator panel is at `/admin/picker` (`seasons.web.admin.picker`).
- The presenter view, `/screen/picker`: large, dark and with no controls, for streaming on Discord, with live vote counts, who's voting, the round's countdown and a QR code drawn in the browser to join from a phone.
- `/season pick accept` makes the winner the next season's spawn candidate and, with `--confirm`, its spawn, records the nearest stronghold and drafts the ending season's old-world zone from the land players spent time in. Discord hears when the picker opens, each shortlist and the result.
- Suggestions and previews: Seasons suggests good starts around the ring, and generates a small preview around each (and around shortlisted pins) so BlueMap can show them in 3D, a few chunks a tick within a chunk budget (`picker.previewBudget`).
- With BlueMap, a `Season picker` marker set, and the whole season picker inside BlueMap: land, biomes, the ring, strongholds and pins drawn in BlueMap's scene so they scale with the map in flat and 3D; click to see a spot's verdict and pin it, click a pin for its card and vote. Framed in the dashboard it uses the dashboard's login; on its own, players log in with a `/web link` code to a picker-only session. It talks only to the dashboard's address. BlueMap is recommended, never required: `/pick` opens on the dashboard's own map and switches to BlueMap only once its addon answers, so another map plugin, or none, still gets the full picker on the dashboard.
- Game versions per season: recorded at launch and on each new version, backdated with `/season version set`, shown by `/season version show`. A launch on another version than the winning preview's is warned about, never refused.
- Pruning candidates' land nobody chose: `/season prune candidates|area … --dry-run` shows what would go and what is kept, `/season prune confirm` carries it out at the next start, before the world loads, with a backup and a journal. Only untouched chunks go.
- Group votes: `/season vote start end|homecoming|spawn|custom`, with a quorum, a deadline and anonymous or open ballots, voted in game or on the dashboard's votes widget. A passed vote offers its command to an admin and never runs it.
- Scheduled announcements in config.yml's `announcements`, and an events calendar in web.yml's `events`, on the dashboard with an `.ics` feed at `/calendar.ics` and reminders in game.
- Notifications: the dashboard installs as an app, and players turn on notifications per device for the picker opening, votes closing, Homecoming and the calendar (web.yml `push`, an https public-url needed).
- The seed is a secret: `seed` in secrets.yml wins over the world's own and is never overwritten; neither leaves the server in any response, post or log.
- Seasons API 1.10: `picker()`, `pickerVerdict()`, `pickerSurvey()`, `pickerPin()`, `pickerUnpin()`, `pickerVote()`, `pickerModerate()`, `votes()`, `vote()`, `dashboard()`, and the events `PickerOpened`, `PinAdded`, `VoteCast`, `VoteClosed` and `PickerChanged`. New permissions `seasons.picker`, `seasons.picker.moderate`, `seasons.vote`, `seasons.vote.run` and `seasons.web.admin.picker`; visibility keys `picker`, `votes` and `calendar`.

### Changed

- Pins and ballots are the dashboard's first writes: logged-in players only, each with a CSRF token from the dashboard, rate limited and audited. Everything else stays read-only.

## [1.9.0] - 2026-12-07

### Added

- Season summaries: when a season's awards are worked out, Seasons writes its summary to `data/summaries/s<n>.json` and keeps it for good. It holds every player's headline figures with their rank, their cell, firsts and awards, and the season's dates, dragon and totals. A late player is added when they're archived, and an upgrade writes a summary for every finished season with archives. `/season summary rebuild <season>` writes one again.
- Season recaps: a player's season in a few cards, picked by fixed rules from the summaries. At the Intermission, chat and Discord say the recaps are ready, and each player's recap opens as a book. Nothing is given. `/season recap [season] [player]` opens one again; the season card gets a line from it; `recaps.openBook` and `recaps.announce` turn the book and the announcement off.
- `/web recap private|public`: recaps are shared with logged-in players by default; `private` keeps a player's recaps, and their figures in yearbooks, to themselves and the admins.
- The dashboard's recap page, `/recap/<season>[/<uuid>]`: the cards as a deck, where the player sits among the season's players, and every figure with its rank. A shared recap gets its own preview image when `recaps` is public.
- History across seasons: on the History page, the finished seasons side by side with a chart for any figure and a figure-by-figure comparison of two seasons, and all-time records with the runners-up; on each profile, a career with totals, bests, each figure by season and every recap. In game, `/season history` and `/season records`.
- **Download my data**: a zip of a player's own seasons, figures, recaps and archived gear, once an hour.
- Seasons bundles: `/season export <season|all>` writes a checksummed zip of Seasons' own files as a backup of record, and `/season export verify` checks one (`seasons.admin.export`).
- Yearbooks: `/web yearbook <season>` writes a static site of a finished season that loads nothing from another site, and the dashboard serves it at `/yearbook/<season>/` (`seasons.web.admin.yearbook`).
- New endpoints `GET /api/v1/figures`, `/api/v1/players/{uuid}/recap/{season}` and `/api/v1/players/{uuid}/export`; the `recaps` event; the `recaps` and `records` visibility keys; and in Seasons API 1.9, `figures()`, `recap()`, `setRecapHidden()` and `RecapsReady`.

## [1.8.4] - 2026-12-07

### Added

- Long seasons with free play and final decorating. With `decorating.lateCells: final`, a player who first plays after decorating opened waits for a cell until **final decorating**, while everyone who played before keeps their cell open as a work in progress. With `decorating.finalStarts: before-end`, final decorating starts `decorating.finalBefore` (7 days) before the planned end: it's announced in chat and on Discord, everyone still without a cell is dealt one by rank, and owners are reminded that what they leave in their cell's containers stays on display. It starts once, and at once if the planned end is closer. The defaults (`login`, `none`) keep the old behaviour.
- `/season decorate final [--dry-run]` starts final decorating now, and `/season decorate deal --late` deals the waiting players without starting it. `/season decorate status` lists who is waiting and when final decorating starts.
- Free play: after Homecoming on such a server, `/season info`, `/season status` and the dashboard name the season "free play", and a player's first join welcomes them to it. What's coming, in game and on the dashboard, counts down to final decorating. `GET /api/v1/season` gains `decorating.stage` and `decorating.finalAt`, and Seasons API's `SeasonView` gains `decorating()`.
- The dragon egg is named for its season, "Season 3 Dragon Egg", with "Slain by" its slayer under it. `/season egg give <season> [player]` gives a new one to a season's recorded slayer, or to another player, for example to replace one that went into the museum.

### Changed

- A season's egg plinth in the museum shows its copy of the egg from the moment the dragon falls, not only once the season has ended. The season's awards join it at the end.

### Fixed

- Bare `/hof hall exit`, `/hof hall spawn`, `/hof gallery entry <gallery>` and `/hof gallery exit <gallery>` took the block you looked at even when you had a wand selection. They now take the selection, so an exit can be an opening such as a hole in the hub's roof. `here` still means the block you stand in, and says how to use the selection instead.

## [1.8.3] - 2026-12-07

### Fixed

- While a season is played, a cell whose owner was offline wasn't drawn or repaired, and the server log warned "Can't read the record for cell …; not reconciled". The in-progress figure now uses the owner's skin from their profile when they are offline.
- A cell assigned by UUID to someone Seasons has no record of yet showed that UUID as its owner on the dashboard and the Hall map. It now shows the name the server knows them by, as the plaque in game does.

## [1.8.2] - 2026-12-06

### Fixed

- Cells with bounds but no figure anchor were never dealt, so when decorating opened, by itself at Homecoming or by hand, nobody got a cell and nothing had warned beforehand. Just before cells are dealt, each one without a figure is now brought up to the default layout (`cells.defaultLayout: auto`): a cell nobody has ever owned, with no anchors, is cleared and laid out with every anchor but the gate, the figure in the middle facing the doorway, the plaque behind and above it, an archive and a trophy either side and the entry inside the doorway; any other keeps its blocks and anchors and gains only those it lacks. Cells with a figure are dealt as they were built, and `/hof cell layout` adds what they lack. A template's name stamps that template where it fits, and `none` keeps the old rule. A cell holding anything clearing would lose is left alone, and admins are told. Every change to a cell is journalled after a snapshot, rolled back if a crash cuts it short, and can be undone.
- In a ranked gallery, players already waiting when decorating opened were handed cells as they came by once cells became free, not by rank. They are now dealt by rank with the next deal.

### Added

- `/season decorate status`: the window, how cells go out, who has none, and what will go wrong, with a click to each fix. `/season status`, `/season reload`, `/hof hall check`, `/season end --dry-run` and the start of Homecoming's countdown warn too.
- `/season decorate deal`, `undeal [--all]` and `redeal`, each with `--dry-run`: deal now, take back cells nobody has touched since they were dealt, and deal them again in order. Opening the window again offers a deal when anyone is waiting.
- `/hof cell layout <cell|gallery>` (shown first, then `confirm`), `/hof cell clear <cell>` and `/hof cell clear undo [cell]`, also through `/hof undo`, and `/hof gallery render <gallery>`.
- While a season is played, an owned cell shows its owner's figure in their skin with a plaque saying the season is in progress (`cells.inProgressFigure: skin`; `none` turns it off).
- `hof.entry.anywhere` (`never`, `after-homecoming` or `always`): when everyone skips `/hof`'s entry checks but the rate limit.

### Changed

- After Homecoming, `/hof` works from anywhere by default (`hof.entry.anywhere: after-homecoming`). Set it to `never` to keep the checks.

## [1.8.1] - 2026-12-05

### Fixed

- An op was refused a link whose `when` wasn't met yet, such as `after-homecoming` before Homecoming, though they may take it: admins couldn't walk their own links to test them. Ops, and holders of the new `seasons.link.anytime`, now take any link whatever its `when`, and are told when players can't yet. `/hof link when <link> <condition> --strict` makes ops wait too, and `hof.links.opsSkipWhen: false` brings back the old behaviour. Who may take a link, and locked land, still apply.

### Dependencies

- Error Prone 2.53.0, MockBukkit 4.126.1, Spotless 8.12.0 and the Gradle wrapper 9.9.3 (Dependabot #62 to #65), with the dependency verification metadata refreshed.

## [1.8.0] - 2026-12-05

### Added

- `decorating.opens`: `before-end` (as before), `homecoming` or `manual`. With `homecoming`, the decorating window opens the moment Homecoming happens. Opening it, by itself or by command, now tells everyone in chat and on Discord.
- `cells.assignment: ranked` and `cells.rankBy` (`play-time`): the best on the leaderboard gets the cell nearest the hub, the next best the next nearest.
- What's coming, said the same way in game and on the dashboard: `/season info` and a line when players join say when Homecoming comes (such as "15 minutes after the dragon falls"), when decorating opens and when the season ends.
- `/season status` warns while there aren't cells enough for everyone who played.
- The dashboard's banner along the top counts down to the next thing coming, and toasts say when a zone opens, a countdown starts, Homecoming comes, decorating opens, the dragon dies and who holds the egg. Visibility key `next`.
- The Rules and zones widget shows each zone's dimension, what it stops, what it becomes and when it opens, with a live countdown, then Homecoming and decorating.
- A map of the whole Hall on the Hall of Fame page: the hub and every gallery and museum where they stand, each linking to its plan.
- Seasons API 1.8: what's coming (`SeasonView.upcoming()`), each zone's details and when it opens, `hallMap()`, the hub's place in a hall plan, and the events `ZoneUnlocked`, `CountdownStarted`, `DecoratingOpened` and `EggHeld`. `GET /api/v1/hall/map`.
- Docs: Decorating and cells, Running an event night, and Unlock conditions pages; the owners' pages in the order a season runs.

### Fixed

- The dashboard said "No Homecoming planned yet", and the rules "when the group votes", when Homecoming was set to come after the dragon or by any condition but a date.
- A season's floor plan whose hallway runs north to south was drawn as a thin vertical strip; every plan now lies flat, the end nearest the hub on the left, with the hub marked.
- The Hall of Fame page opened on the newest gallery, such as one built ahead for next season, instead of the season being played.

## [1.7.0] - 2026-12-05

### Added

- `/season unlock <zone|group|homecoming> --countdown 10s`: a countdown everyone sees, with a broadcast and Discord post, a boss bar and the last ten seconds as titles, then the unlock and, for a zone, a "Go!". It outlasts a restart. `--now` unlocks at once and `--cancel` stops it, as does `/season lock`.
- Homecoming, or a zone, can wait a while after the season's dragon is killed: `dragonKilled: 15m`, or `/season zone until homecoming dragon 15m`. When the dragon dies everyone hears how long, sees a bar, and admins are told `/season unlock homecoming --now` skips the wait.
- `/season zone until <zone|homecoming> <condition>` sets when a zone or Homecoming unlocks by itself, and `/season zone message <zone> <text|none>` what a player kept out reads.
- `/season zone add … --in <dimension>` draws a zone in another dimension, or from the console, such as an End-wide lock for a server-wide opening: `/season zone add end y-above -64 --in the_end --now`.
- `zones.countdownBar` (15m): how long before a zone or Homecoming unlocks by itself everyone sees the countdown bar. `0s` shows none.
- Once the season's dragon egg is the slayer's, everyone hears, and Discord is told, who holds it.
- `/season status` says whether the dragon's next kill drops an egg, and how many end gateways the fights have opened.
- `resets.credits` (`reset`): archiving resets the end credits, so each season's first trip home from the End plays them again. `keep` leaves the game's own rule.
- `/season firsts add <season> dragon|nether|end <player> [time]` and `remove`, for seasons played before Seasons: a past season's recorded slayer fills its museum egg plinth. `/season firsts <season>` lists any season's.
- `/museum add … --season <n> --credit <name>` gives a trophy from an earlier season its own season and credit on the plaque.

### Fixed

- A season's first dragon kill could drop no egg after a restart. The game doesn't always save the previously-killed flag that launch clears, so the End came back with it set; Seasons now clears it again whenever the End loads before the season's first kill.

## [1.6.2] - 2026-12-01

### Added

- `/season alt add <alt> <main>`, `remove` and `list`: link a person's other accounts to their main one. An alt keeps its own items, archive, vault and pets, and has no cell, awards, firsts or place on the leaderboards; its archives open from the main account's cells.
- `/season returning set <player> <season>`, `clear` and `list`: which season a player away since before Seasons played last. Their login archives what they carry into it, instead of the season `/season init` recorded.
- `/hof cell placeholder` takes a player Seasons has no record of, by name or UUID, so someone who hasn't returned can be seen in their cell. `/hof cell assign`, `/hof why` and `/hof player` find them by name too.
- `cells.showVault`: `owner` or `everyone` adds the ender chest sealed with an archive to its cell's archive view, view-only and as it was at the season's end. `never`, as installed, changes nothing.

### Fixed

- `/hof why` says when no cell can be given because the unowned ones have no figure anchor, instead of that none is free.
- `/hof cell placeholder` no longer refuses a player only recorded with `/season setup past`.
- A player from before Seasons whose first archive didn't go through is archived at a later try or login, instead of going on to the next season with everything they carried.

## [1.6.1] - 2026-11-30

### Fixed

- What a player is riding when they leave is there when they come back. Since 1.0.0, on every server after `/season init`, the boat, horse, happy ghast or other mount was deleted as they logged in, with anything else riding it; so was a cushion they left sitting on in the Hall. A mount still saved with a player who hasn't logged in since they left comes back with them.

## [1.6.0] - 2026-11-30

### Added

- A Setup phase for new servers, with a wizard: `/season setup` goes through eleven steps as a dialog or numbered lines, and nothing is archived, ended or launched until `/season setup finish`. Servers that have run Seasons count as set up.
- Checkpoints and rollback while setting up: `/season setup checkpoint` and `/season setup rollback` bring back Seasons' files and the blocks it placed, undoing imports first, and refuse where a player has changed one since.
- `/season setup check`: every check in one list, each with what fixes it, and on the dashboard as the Setup widget (`seasons.web.admin.checklist`). `GET /api/v1/admin/setup` and Seasons API 1.6's `setup()`.
- Presets: `/season config preset friendly|strict|minimal`. A new install starts Friendly.
- `/season config check` and `/season config upgrade`: what config.yml and messages.yml lack or don't know, and adding it with its comments.
- `/season setup past` records who played a season before Seasons.
- `/hof import --dry-run` lists each flagged cell with a click that goes there.
- A practice world, `SeasonsSandbox-<version>.zip`, with each release: a hub, a finished wing, an empty one, a museum and an old base to try Seasons on. The docs' [practice guide](https://seasonsmc.petepeterepeat.com/docs/guides/practice/) walks through a rollover on it.
- `hof.interactions`: which harmless things visitors may use in the Hall, and where: bells and note blocks, boats and minecarts, lectern books, buttons and levers, doors, cushions and crafting tables. As installed it is what 1.5 allowed.
- `hof.exchange`: trading in the hub. `after-homecoming` or `always` lets players drop and pick up items on the hub's floor; what nobody takes goes back to whoever dropped it, and nothing crosses a rollover.
- Placeholder figures: a player not archived yet has a figure in their skin and an "Arriving soon" plaque in their cell until they log in (`cells.placeholder`). `/hof cell placeholder` shows one for someone who will never return, and `/hof cell card` writes on an imported or placeholder cell's plaque and card.
- `/hof why <cell|player>` says which step drawing a cell lacks and what to run, `/hof player <name>` lists a player's cells across seasons, and `/hof cell render <cell>` draws one cell now.
- `/hof kit` (`seasons.hof.kit`): while they decorate, owners place and move their own figure, plaque, archive and entry, with a preview of their figure only they see. `cells.requiredAnchors` lists what they are reminded of before the cell locks.
- Museums by command: `/hof museum create`, `plinth add`, `plinth egg`, `board` and `tour`, and `/hof gallery kind` turns a gallery into a museum or back. A museum can stand anywhere, and `/hof hall check` no longer warns about one that doesn't touch the hub.
- `/museum [id]` visits a museum, `/museum list` lists them and `/museum leave` goes back; links can lead to `museum [id]`. Clicking a plinth shows its item with its whole tooltip, and sneaking its card with the story `/museum story` gives it. The dashboard's museum page tells the stories.
- Zone shapes: `polygon` (up to 64 corners), `union` and `difference` of other zones. Draw a polygon by walking its corners (`/season zone draw`, `corner`, `back`, `done`), with the wand, or between named points and waypoints.
- `/season zone suggest` drafts a circle or an outline around the land players have explored, or only the land they spent time in.
- Zone groups (`/season zone group`): they unlock, lock, announce and appear on BlueMap as one.
- `/season zone code` and `/season zone paste` carry a shape from one zone or server to another.
- `/season zone info` says how much ground a zone covers and whether a spawn, a candidate or the Hall is in it.
- Seasons API 1.6: the story of each museum trophy and egg.
- Admins are told when a player back after the season ended is given a cell.

### Changed

- `/hof import` needs `--backed-up`, and takes a checkpoint first.
- `/season zone add` makes a draft: on BlueMap, and locking nothing until `/season zone confirm`. `--now` puts it in force at once, as before.

### Fixed

- An egg plinth's plaque lists the season's awards once they are worked out, instead of keeping the text it had when the season ended.
- An empty list in config.yml is kept as empty instead of being read as the default.
- A crafting grid or a similar menu closing in the Hall into a full inventory no longer loses what doesn't fit: it goes on the player's Returned page.

## [1.5.1] - 2026-11-29

### Fixed

- The public site and docs publish at every release again. The Pages workflow builds and deploys in separate jobs and waits until the site's artifact is listed, and the release workflow publishes the docs once the GitHub Release exists. The site for 1.5.0 didn't publish from its tag.

## [1.5.0] - 2026-11-29

### Added

- `/web reload` applies `web.yml` and `messages.yml` without a restart and names what changed. A `web.yml` with a problem isn't applied: the dashboard keeps running as it was and the reply lists what's wrong.
- `/web check` tests `web.yml` (unknown settings with the one you probably meant, missing ones, values still `[fill me]`) and how players reach your dashboard: it fetches your `public-url` from outside and sees it arrive, says where requests come from and whether the proxy's header comes with them, and checks the discovery records, your game addresses' DNS records and the map, each with what to do.
- `/web upgrade` adds the settings your `web.yml` lacks after an update, with their defaults and explanations, keeping a backup and every line you wrote; `--dry-run` lists them first. The startup log says when any are missing.
- Admin widgets one at a time: `seasons.web.admin.audit`, `.health` and `.players` each show one admin widget, and `seasons.web.admin` still shows them all. `seasons.web.admin.reload` and `.setup` (ops by default) run the new commands.
- The audit log, the event feed and the players waiting scroll inside their cards instead of running down the page, and the audit log's **Older entries** loads the page before. `GET /api/v1/admin/audit` takes `limit`, `before`, `kind` and `player`, and answers with a `next` cursor.
- Seasons API 1.5: `audit(AuditQuery)`, a page of the audit log by cursor, kind and player.
- The dashboard's map fills its card on phones, iPads and desktops, is taller than it is wide on a phone, and has a full-screen button and a link to open it on its own. When the map is on the dashboard's own address, the dashboard remembers where you left it.
- Widget sizes: pick Small, Medium, Large, Extra large or Tall from a widget's menu while editing a layout. Each widget offers only the sizes it can fill.
- New default layouts: the season clock and a large map first for players, and the admin widgets first for admins. The second screen puts the map on the left and fills every row. Layouts saved by 1.4 are kept as they were.
- Tooltips explain how each leaderboard counts, how each award is won and what each first is. They work with a mouse, a tap and the keyboard.
- Leaderboards are drawn as bars, and server health shows memory as a ring, in a new chart palette that reads in both themes. Pixel icons for biome groups, mob types and advancement tabs join the design.
- The biome explorer: a tile for each biome Adventuring Time needs, grouped by climate, ticked once you've been, with a hint on where to find each and how far the leader has got. The list is the server's own, so a new drop's biomes show without an update.
- Checklists for every advancement with more than one step, closest first, with what's still to go.
- The season firsts board: every first claimed, up for grabs and yours, with how many are claimed and by whom, lit up live as they're claimed.
- My goals: pin biomes, checklists and firsts with ☆, kept in your browser, ticked off when done, and carried to another device with a link.
- My season: play time, distance, deaths and mobs killed with a week's trend and last season's figure, plus your advancements, cell, firsts and awards.
- Server at a glance: players online over the last day or week, the busiest hours in your time, and the season's progress, Homecoming, the dragon and the first to the Nether and the End.
- Notices: pin a rollover party or a build contest to the dashboard with `notices` in `web.yml`, each taken down at its `until`.
- The Hall of Fame shows each wing as a floor plan, its cells as tiles with their owners.
- History: Seasons Web samples who was online, with server health, and each online player's headline stats into small daily files kept for 90 days (`history.enabled`, `history.keep`, `history.sample`). Counts only, never positions. Server health charts TPS and tick time from it.
- The audit log filters by kind and by player and searches what's shown, and counts the interactions the Hall and the zones refused lately.
- New visibility keys: `biomes`, `checklists`, `firsts`, `goals`, `my-season`, `server-glance`, `notices`, and `progress.counts` (others' counts, players by default) and `progress.criteria` (which biomes and steps, admins by default). A player always sees their own, and `/web privacy` now hides their counts and history from other players too.
- Web API: `GET /api/v1/advancements`, `/advancements/progress`, `/players/{uuid}/advancements`, `/players/{uuid}/history`, `/firsts`, `/history/online`, `/hall/{season}/plan` and `/admin/refused`.
- Seasons API 1.5: `catalogue()`, `advancements(uuid)`, `allAdvancements()`, `firsts(season)` and `hallPlan(season)`.
- New docs: [Addresses and hosting](https://seasonsmc.petepeterepeat.com/docs/hosting/records/), the DNS records you need and each way to put the dashboard and map on HTTPS, starting with a reverse proxy on your own machine, then game-server hosts, Cloudflare Tunnel and other tunnels, and how to read `/web check`.

## [1.4.2] - 2026-11-28

### Fixed

- The public docs publish reliably at each release again. The Pages workflow uses the current Pages actions, after 1.4.1's first publish failed to find the site it had just uploaded.
- A wand-zone acceptance scenario no longer fails at random on a freshly wiped server.

## [1.4.1] - 2026-11-28

### Added

- Cells whose bounds take in their walls, floor and roof (selected from the outside) are warned about as you set them and listed by `/hof hall check`. `/hof cell shrink <cell>` and `/hof gallery shrink <gallery>` move the walls out of the bounds, previewed as outlines, then `confirm`; `/hof undo` puts them back.
- `cells.protectShell` (on by default): an owner decorating can't break a wall, floor or roof their cell's bounds take in, only what they placed themselves.
- `/hof cell plaque <cell> facing <side|auto>`: which side of its block a plaque's text stands on. The wand sets it from the side you click, and `/hof cell anchors` shows it.

### Fixed

- Players who played before `/season init` and were away until the season ended got no cell or figure when they came back. They now get a free cell and their figure, during the Intermission or after the next launch.
- Moving, adding or removing a cell's anchors, or changing its bounds, now redraws that cell at once, without `/hof reconcile`.
- A plaque's text no longer clips into walls: on a wall block it stands just in front of the face, fixed; floating plaques stop turning where they'd turn into a wall; and text too wide for its space shrinks to fit, down to 0.25, with `/hof hall check` saying so. Plaques without a facing get one guessed from their block's open side, once.
- `/hof cell move` keeps an entry anchor's area and a plaque's size, and `/hof cell row --like` copies a plaque's size and facing.

## [1.4.0] - 2026-11-25

### Added

- A new public site and full docs at [seasonsmc.petepeterepeat.com](https://seasonsmc.petepeterepeat.com): install, your first season (a checklist you can tick off), running a server, guides (regenerating the End, importing a hand-built Hall, picking a spawn, troubleshooting), a players' guide, and every command, permission and setting, generated from the code and searchable. Light and dark themes that follow your device, and a rich preview when any page is shared.
- The dashboard, redesigned: Seasons' pixel look in dark and parchment light (following your device), a login page that shows the code large with a countdown, layouts that fit phones, tablets and wide screens, and a Help page with the players' guides plus your own `help.links` and `help.rules` from `web.yml`.
- Your own dashboards: choose Edit layout to drag, resize, add and remove widgets (or move them with the keyboard), keep several, show one on `/screen` on that device, and share a layout as a code. Admins can copy a layout as `web.yml`'s `screens:` block. Layouts stay in your browser.
- Rich link previews: a shared dashboard link unfurls with a picture of the season, a player's card (only what anyone may see; nothing for players hidden with `/web privacy`), a gallery or the museum. `previews:` in `web.yml` turns them or players' skins off. `/p/<name>` links to a player's profile.
- Seasons API 1.4: `playerId(name)`.
- Find your server's dashboard from the address you play on: type `play.example.com` on the connect page and land on its Seasons Web dashboard, or be told whether the server runs Seasons Web or is offline. List your game addresses under `game-addresses` in `web.yml` and publish the DNS record `/web discovery` prints; `/web discovery check` checks it. `seasons.web.discovery` (ops by default) runs them.

### Fixed

- `/hof help` and `/season help` show every word of each argument's description: several link commands lost words that looked like formatting tags.

## [1.3.0] - 2026-11-24

### Added

- Hall links, reworked (M8): a link leads to the Hall, any season's spawn, a named point (`/hof point`), another link (`--two-way` makes a pair), a gallery's entry or back where you came from, and can have any number of triggers: blocks, areas and floating text. `/hof link add <id> from <source> to <destination>`, with `from`, `trigger`, `landing`, `pair`, `rename`, `name`, `access`, `when`, `go` and `send`.
- The wand makes links anywhere, in any world: right-click a block for the link menu, or put it aside for the next `/hof link add`. In the Hall it also sets the Hall spawn, exits and a gallery's entry from a block or the selection.
- The link editor: sneak-right-click a trigger as a link admin (or click it with the wand) for a form to change where it leads, its name and who may take it, test it or remove it.
- Link signs (`/hof link item`), styled sign lines (`/hof link sign … line|glow`) and floating text links (`/hof link text`), in MiniMessage colours and decorations; click and hover tags are stripped.
- Who may take a link: everyone, ops, or holders of a permission node (`seasons.link.use.<id>`, a wildcard or any LuckPerms group's), and when: after Homecoming, in a stage, or by players of a season.
- `/hof link send <selector> <link>` for command blocks: `@p`, `@a[distance=..5]` and the like, players only.
- `/season spawn record <season>` records a past season's spawn, for links to it.
- The wand shows every anchor in its colour with a label, says what the wand cell has and lacks, picks an anchor up from its menu (Move) to turn and put down elsewhere in its cell, and edits any box's faces: left-click a box, sneak-scroll its face, `/hof sel apply`. `/hof sel edit|face|expand|contract|shift|step|apply|cancel`, `/hof cell anchors`, `anchor move` and `unanchor … #n`.
- `links:` in config.yml, and `wand.nudge` and `wand.anchors`.

### Changed

- A block link fires only when clicked, unless it is a pressure plate or tripwire or set to fire underfoot (`step` or `both`): standing on a button or sign no longer takes it.
- Links live in `<world>/seasons/links.yml`. On the first start, the links in `hall.yml` are copied there once: buttons, signs, doors and levers become click-only, everything else fires as before (`links.upgrade.keepStepping: all` keeps every one as it was), and everyone may still take them. `hall.yml` is left as it was, so going back to 1.2 is swapping the jar. `/hof link upgrade report` lists what changed, and admins are reminded until one runs `/hof link upgrade done`.
- `/hof <season>` visits a legacy gallery when its season has no other with an entry, and says when a season's gallery has no entry yet.
- A gallery's bounds can't be set over the hub.
- `/hof link go` takes a link only within 6 blocks of one of its triggers; link admins can take any link from anywhere.
- Placing a link sign and breaking a link block follow the Hall's and the zones' rules, like any other block.

### Upgrading from 1.2

Back up the world folder, swap the jar, read the startup line and `/hof link upgrade report`, click each link once and stand on each plate, put `both` back (`/hof link trigger kind <id> 1 both`) on any link meant to be walked onto, then `/hof link upgrade done`. To go back, stop, put the 1.2 jar back and start: it reads `hall.yml`'s links as they were at the upgrade.

## [1.2.0] - 2026-11-24

### Added

- Seasons Web serves its API (M7 part 1): turn it on with `enabled: true` in `plugins/SeasonsWeb/web.yml`. It listens on `127.0.0.1:8019` by default (any port you choose), behind a Cloudflare Tunnel or HTTPS proxy, and refuses to listen beyond localhost without an https `public-url`. It offers `/.well-known/seasons.json`, the season, who's online, the Hall, profiles, leaderboards, waypoints, links, server health for `seasons.web.admin`, and a live event stream, each with a visibility setting in `web.yml`.
- Logging in to the dashboard with a code: `/web link <code>`, with `/web sessions`, `/web logout [id|all]` and `/web privacy` to hide yourself from leaderboards.
- Seasons API 1.2: snapshots of the season and who's online, profiles, galleries, archived gear as text, leaderboards, waypoints and events, for Seasons Web and other plugins.
- `api.refresh` and `api.afkAfter` in `config.yml`.
- The Seasons Web dashboard (M7 part 2): one page for phones, iPads and second monitors, with the season clock and its countdowns, who's online, leaderboards, the live event feed, the embedded BlueMap (a link when the map can't be framed), the Hall of Fame browser, the museum, season history, rules and zones, shared waypoints, an Overworld and Nether coordinate converter, links with Spotify's embed, and for `seasons.web.admin` server health, players waiting to be archived and the audit log. Logging in shows a code to type with `/web link`. Profiles show every season card, statistic and award, and archived gear as text.
- Second-screen mode at `/screen`: a landscape layout for an iPad on a stand, dark with large type, kept up to date and awake. `screens:` in `web.yml` sets its widgets and their order.
- The public site, with a connect page that finds a server's dashboard from its address, published by GitHub Pages from `site/`.
- Seasons API 1.3: season history, the museum, players waiting to be archived, the audit log without details, and when Homecoming is planned. Seasons Web needs Seasons API 1.3.
- New `web.yml` visibility keys: `museum`, `history`, `converter`, `pending-players`, `audit-log`.

## [1.1.0] - 2026-11-23

### Added

- A startup summary in the server log: the version, the season and its planned end, the Hall of Fame, the journal and player records, Discord and BlueMap, and whether setup needs attention. `logging.startupSummary: false` turns it off.
- One log line for each season milestone: a season recorded, the end and its countdown, everyone archived (one line, not one per player), a player archived at login, the launch, zone unlocks and Homecoming, reloads, curation, the dragon kill, Hall repairs and shutdown. A line when BlueMap is hooked.
- `logging.debug` in `config.yml` switches on detailed lines for chasing a problem, per area: `hall`, `archive`, `zones`, `discord`, `maps` or `commands`.
- `/seasons` works as an alias of `/season`, and `/season info` on a server with no season says Seasons is idle until `/season init`.

### Changed

- Every Seasons log line is labelled `[Seasons]`; some were labelled with a Java class name.
- Repeated warnings are throttled: a tripwire hit at most once a minute per player, and a failing Discord webhook at most once every five minutes, each with a count of those left out. Discord retries, logins and other per-player detail are debug lines only.
- Notes to admins that need nothing done, such as the spawn loading at launch, no longer go to the server log as warnings.

## [1.0.0] - 2026-11-22

### Added

- bStats metrics (M6): Seasons reports as SeasonsMC (35499) and Seasons Web as SeasonsMC Web (35500), with Seasons' anonymous charts: whether Seasons Web is installed, the cell assignment mode, the cell access mode and how many seasons the server has run. No player names, coordinates or addresses. `enabled: false` in `plugins/bStats/config.yml` turns bStats off for every plugin.
- A configuration reference, `docs/config.md`, generated from the code with the bundled `config.yml`'s comments (M6).
- Releases are published to Hangar and Modrinth as well as GitHub Releases; a version with a hyphen is a beta (M6).

- The hub (post-M5): `/hof hall hub` marks the Hall's centre with two wand corners, and `/hof hall spawn` sets the Hall spawn in it, where plain `/hof` always lands. Both live in the world's `seasons/hall.yml` with the Hall's exits (`/hof hall exit`) and links. The Hall is the hub plus every gallery, so walking between the hub and its wings is staying in the Hall, and the hub is protected, exempt from zones and cut out of them on the map. Nothing writes `hall.yml` while it is left out after a failed load, the wand's link included.
- Links: `/hof link add <id> [hall|season <n>] [x y z]` makes any block (a button, a sign, a pressure plate) a link to the Hall spawn, a season's spawn or a spot set with `/hof link to`; clicking it, or stepping on it, takes the player there. A link to the Hall needs no bed; a link into locked land is refused until it opens; links out of the Hall wait during the Intermission. Link blocks outside the Hall are protected like Hall blocks. A link block outside the Hall stays when the block holding it up is broken; `/hof leave` back onto a pressure plate link doesn't take it again until the player steps off; standing on a link does nothing while the player is being archived.
- `hof.sealed` (default `intermission`): leaving the Hall by walking, falling or another plugin's teleport just leaves, except during the Intermission; `always` keeps the old behaviour. `hof.leaveWithoutSpot: season-spawn` sends `/hof leave` with no saved spot to the season's spawn, as after a respawn at a Hall spawn that is the world spawn. `launch.setWorldSpawn: false` keeps the world spawn at launch. `archive.arrival: hub` wakes everyone at the Hall spawn at season end instead of their cell.
- Gates in a cell's doorway: a gate's corners may sit just outside the cell's bounds. With `cells.gates: open` (the default) a gate is open until shut by an admin (`/hof cell gate`, `/hof gallery gate`) or its owner (`/hof gate`, `seasons.hof.gate`); `auto` keeps the old behaviour. A gate waits for its cell to be empty before it shuts, and with `cells.moveOut: false` (the default) nobody is moved out of a cell. A gate waits while any part of a player is in its cell or plane, checked again just before the blocks are set.
- Builders: players in creative mode build anywhere in the Hall as bypass holders do (`hof.creativeBuilds`), any block included; decoration stays as placed and does nothing for visitors.
- `/hof hall check` reports wings that don't touch the hub, odd-sized cells, galleries without an entry, cells without bounds or a figure, and links leading nowhere, with each gallery's cells and free cells. `/hof cell new <gallery>` with no id takes the next free `c<n>`. The wand offers a link, and a gate corner beside a cell, on blocks in the Hall outside every cell, and finds a cell from its floor.

- The wand (M5): `/hof wand` gives Hall admins a marked `wand.item` (default `blaze_rod`). Sneaking, a left click and a right click select two corners: after `/hof cell new` the first selection becomes that new cell's bounds (once; the wand never moves bounds a cell has), and `/hof cell bounds`, `/hof gallery bounds` and `/season zone add <id> box` or `outside box` with no corners take it, in its dimension. New cell bounds that would leave one of its anchors outside are refused. A plain right click on a block in a cell opens a menu of anchors to put there, with an egg plinth in a museum. A wand click never breaks, opens or uses a block.
- Templates and stamping (M5): build a cell with structure blocks in DATA mode as `seasons:figure`, `archive`, `plaque`, `trophy`, `entry` or `gate` markers (an archive marker stands on the block it anchors) and save it with a structure block as `seasons:<name>`, or drop a `.nbt` into the world's `seasons/templates/`. `/hof stamp <template> <gallery> <count> [--step x y z] [--rotate 0|90|180|270]` checks every copy, then places them where only air was, turns the markers into anchors of new cells, turned with the copy, and journals the stamp so a crash finishes it at startup. Templates holding items (a loot table, a dropped item or a pick-up arrow counts) or blocks the Hall doesn't allow (spawners included) are refused, and a copy placed again in recovery replaces its own entities rather than doubling them. Two templates ship in the jar: `alcove` and `plinth`. While a stamp runs, and until recovery finishes one that stopped, its gallery's bounds, entry, exits, launch button and cell bounds can't change and no cell can be made in it.
- Curation (M4 part 3): `/hof curate <player> <season>`, or sneak-clicking a cell's archive anchor or figure, opens the curator view of one archive, every click refused as in the archive view. A click on an item offers the actions the curator holds a node for (`seasons.curate.view`, `.museum`, `.return`, `.take`, `.destroy`, ops by default, or `seasons.curate.*` for a curator group): put it on a free museum plinth with a plaque crediting its owner, return it to the owner's Returned page, take it without the archived tag, or destroy it into the recycle bin for 30 days, where `/hof curate undo <id>` puts it back in its slot. The curator types the reason in chat, which nobody else sees (`curate.requireReason`, default true).
- Each curation is a journalled transaction (`CURATE_STARTED`, `CURATE_DONE`) with the item kept aside until it is delivered: a full inventory or a plinth taken since puts it back, and a crash at any step leaves it exactly once. Each is audited with the item's snapshot, owner, season, slot, destination, curator and reason, posted to the admin webhook, told to the owner in-game (at their next login if offline) and posted, without the reason, to the public channel. The figure is drawn again without gear taken from it.
- Discord: the season's end and the launch are posted to the public channel. The admin webhook gets tripwire hits, reconciliation repairs, recovery runs and curation actions, gathered two seconds at a time into one post. Each webhook has its own sender thread and queue, so one Discord rate-limits never holds up the other.
- A dragon egg every season (M4 part 1). With `dragon.newEggEachSeason`, launch clears the End's previously-killed flag, or does so when the End loads if it isn't loaded then. Seasons tracks every player who damages the End's dragon, by whoever caused the damage, arrows and crystals included. The season's first kill makes its slayer the player behind the final blow, or else whoever dealt the most damage; with nobody, the egg stays on the portal as in vanilla. The slayer gets a fanfare (a title and sound for everyone, fireworks over the exit portal, a broadcast, a Discord post) and the "slew the ender dragon" season first.
- The egg is taken off the exit portal as it appears and given to the slayer, or kept on the Returned page of their vault if their inventory is full or they have left. Each step is journalled (`EGG_DELIVERED`) and a crash at any of them is finished at startup. `dragon.eggTo: portal` leaves it on the portal.
- The museum: `/museum add <anchor> [label]` puts the op's held item on a museum plinth, shown as a copy with "label · Season · credit"; `/museum remove <anchor>` gives it back. Both are journalled (`MUSEUM_STARTED`, `MUSEUM_DONE`), recovered after a crash and audited. Plinths are museum cells with a trophy anchor, kept in `museum.yml` and `data/museum/`.
- The dragon egg is frozen on the exit portal from the kill until Seasons takes it, so nobody can click, push or blow it away in between; an egg that leaves the portal anyway is reported and the slayer is given none, rather than a second egg. After a crash, Seasons sets the End's previously-killed flag again and takes off an egg the vault already holds, since the End can roll back to before both.
- `/museum add` and `remove` are refused on a plinth whose last change a crash interrupted, until recovery settles it.
- A museum cell can have several trophy anchors, such as an egg wall: each egg plinth shows its own season's egg.
- The egg wall: a museum trophy anchor with `egg: <season>` shows that season's dragon egg with "Season 3 · slain by Alex" once the season has ended. `/season end --dry-run` warns when the season has no egg plinth.

### Changed

- Displays are drawn a few at a time, within 2 ms a tick, so a rollover no longer draws every cell in one tick (A43). A cell being drawn again keeps its figure throughout.
- The bundled `config.yml` describes every setting on its own line, with its choices; nested settings such as `hof.entry` and `wand.outlines` are written as sections rather than one-line maps. Defaults are unchanged, and existing files keep working.

### Security

- Archiving takes what sits in an open anvil's, stonecutter's, smithing table's, grindstone's, enchanting table's, loom's, cartography table's, beacon's or villager's input slots, with the cursor and crafting grid; before, a full inventory and an item on the cursor kept such a menu open, and closing it after the clear handed its inputs back for the new season. Anything that still turns up in the inventory after the clear goes into the record, never back to the player, and is audited as `late-items` (security review H1).
- While a player is held for archiving, unarchiving, a vault withdrawal or a curation, XP orbs stay on the ground, nothing they carry is mended or worn down, and their commands (another plugin's included) are refused, unless they hold `seasons.admin.season`; any of these could change the inventory between the copy and the clear and fail the archive (security review M1).
- Archiving journals `ARCHIVE_CLEARING` just before it clears a player, and crash recovery takes an empty inventory as already cleared only after that entry; before, emptying the inventory into a chest after a failed archive let recovery mark it done while the vault held a copy of the ender chest. A vault page whose archive is still open can't be withdrawn from (security review H3).
- An archive that stops before the clear while the server runs on is put back at once: its vault page removed, `ARCHIVE_ABORTED` journalled and its file moved aside, so the ender chest never exists twice. A player whose archive fails, or who is busy when it reaches them, is no longer let go with everything they carry: they are held as pending and archived again every 10 seconds until it goes through; admins hear once, and again if it is stuck after 6 tries. Before, a busy player was skipped at season end without a word (security review H2).
- Vault clicks: a click whose item wouldn't fit is refused before anything is journalled or written, at most one withdrawal runs and one waits per player, and the messages and audit entries a burst of clicks causes are limited. Before, every click with a full inventory journalled and rewrote the vault file twice and wrote an audit line, so click spam could fill the disk and stall Seasons' writes, the season's end included. Looking up a player's open operations no longer reads the whole journal on the server thread (security review M2).
- The tripwire looks inside bundles and shulker boxes: copies shown in the archive view, the vault and on figures are tagged inside too; a tagged copy inside an untagged bundle or shulker box is taken out of it at the next check, the rest kept; an archived copy can never be placed as a block; and any container opened is checked as the player opens it (security review M3).
- A vault that only ever had items handed back to its Returned page now records the game's `DataVersion` like any other, so it opens with a plain NBT reader (found by `sec-vault-flood`).
- `/season reprocess <player> --restart` puts back a stuck archive whose player's inventory neither matches nor is empty, and archives them afresh from what they carry now.

## [1.0.0-beta.1] - 2026-11-20

### Added

- Finishing M0 to M3 (#19). A gallery file may set its own `assignment`, `access`, `renderer` and `decorating` (`lockAtEnd`, `afterArchive`); whatever it leaves out comes from `config.yml`.
- Access mode `bounds`: only a cell's owner, while they may decorate it, goes into the cell, by any route; anyone else found inside goes to the gallery's entry, and `/hof <player>` lands there. Refusals are audited.
- Access mode `gate`: a cell's two gate anchors mark a plane that is `cells.gateBlock` (default `iron_bars`) while the cell is locked and air while its owner may decorate it, each change journalled (`GATE_SET`) first. A gate is never set over a block with contents or over an anchor, and one that doesn't stay set is left alone and admins are told.
- `/hof claim [cell]` and `claim` assignment: during the window, a player who played the season claims a free cell by name or by standing in it; anyone who never claims gets a free cell when archived. Claims are audited.
- The armour-stand figure (`renderer: armour-stand`, or a platform without mannequins): arms, every slot locked, the player's head in the archived skin, the helmet on a trophy anchor. A cell may set its figure's `pose`.
- The launch button: `/hof gallery launch <gallery> [at|none]`; an admin presses it twice within 10 seconds during the Intermission to launch.
- `/season audit [player]` shows the last 10 audit entries; `/season info` shows the player's archive status.
- `config.yml` must name items the server knows, and a gate block that is solid, doesn't fall and holds nothing.

- More zone shapes (M3 part 4): `outside` (everything beyond a circle or a box, at every height), `y-above` and `y-below` (everything from a height up, or up to it, across the whole dimension), in season files and by `/season zone add <id> outside circle <radius>` (centred where the admin stands), `outside box <x1> <z1> <x2> <z2>`, `y-above <y>` and `y-below <y>`. They keep every rule box and cylinder zones have: entry by any route, the edge, the sweep and portals. The spawn and every spawn candidate must sit outside every zone, which for an `outside` zone means inside its circle or box. Season files naming these shapes are no longer refused.
- On BlueMap an `outside` zone is shown as a ring around its circle or box, reaching `max(2 × radius, 5000)` blocks beyond it, with the circle or box cut out; `y-above` and `y-below` zones aren't shown, since they would cover the whole map. Map Link copies BlueMap's areas onto Xaero's maps, but leaves out any larger than its `maxChunkArea` (questions 164).
- `zones.frontierBorder` (off by default): each player inside a locked `outside` circle sees a world border of their own, the square around the circle, visual only. Players in the Hall, in another dimension or holding `seasons.zone.bypass` see the world's border, which is never changed. It is sent again at once after a change of dimension or a respawn, when the game sends the world's own.
- `/season config get <path>` shows a setting of `config.yml` as it is in force, or every setting in a section; `/season config set <path> <value>` writes the value back into `config.yml` in place, keeping every other line and every comment except those between the items of a block list it replaces, adds a missing key under its section, and is validated, reloaded, put back if it doesn't take, and audited like every other command edit. Webhook URLs are never shown or set by command, and the refusal says that one typed into the command is now in the server log and should be rotated; nothing in `config.yml` but its settings is shown.

- BlueMap (M3 part 3): when BlueMap is installed, Seasons publishes a `Seasons` marker set to every map of each world: the spawn of every season that has launched, the next season's spawn candidates until it launches, the Hall where `/hof` lands, each museum, and every zone in force as an area styled by what it stops now (locked, no-build or announced), with the Hall cut out of it. Homecoming, launch and every edit change the map within a second, and everything is published again whenever BlueMap reloads. Without BlueMap nothing changes, and `/season status` says whether BlueMap is installed and how many markers it shows.
- Spawn candidates: `/season spawn candidate add <name>` marks where the admin stands as a candidate for the next season's spawn, `remove <name>` takes one away and `list` shows each with its distance from 0, 0 and which is the spawn. `/season spawn set <candidate>` sets the spawn to one, from the console too. Neither the spawn nor a candidate can be inside a zone, and `/season zone add` refuses a zone around either.
- An overworld spawn more than 24,000 blocks from 0, 0 is set with a warning that strongholds may be out of reach, which `/season reload`, `/season validate` and `/season end --dry-run` repeat.
- Shared waypoints: `/season marker add <set> <name>` saves the admin's position as a waypoint in `<world>/seasons/markers.yml`, shown on BlueMap as a marker set of its own, and `/season marker remove <set> <name>` takes it off; names are plain text, told apart ignoring case. A hand edit takes effect on `/season reload`. A `markers.yml` that fails to load at startup is left out, as a broken gallery file is, and nothing else is: the zones still load, `/season status` and admins joining hear about it, and the marker commands refuse until it is fixed and reloaded.
- Setting the spawn, spawn candidates and waypoints are audited as config changes, with the old value, the new one and who.

- The ender vault (M3 part 2): `/vault` shows the ender chests sealed at each rollover, one page per season with the newest first, then a Returned page. Season pages are read-only until Homecoming and withdraw-only after it, for everything, collectibles included; between seasons they are read-only again. The Returned page can be taken from at once. Each left or shift click on an item is one journalled transaction (`VAULT_WITHDRAW`, `VAULT_WITHDRAW_DONE`): the item leaves the vault file, then is given whole; with no room it stays in the vault, a failure part-way puts it back at once, and a crash part-way is settled at the player's next login. Nothing can be put in. Withdrawals are audited.
- Pets: `/pet add` registers the tamed animal a player looks at within 5 blocks (their own, without a chest, up to `pets.maxPerPlayer`), `/pet list` shows each with where it was last seen, and `/pet remove <name>` takes one off. When the owner reaches the next season's spawn, at launch or at their first login after it, each pet is found (its chunk loaded without stalling the tick), unleashed, dismounted and brought beside them; one carrying a chest stays behind, and the owner hears about each. A registered pet that dies is reported at once, or at the owner's next login, and dropped; one removed any other way is settled at travel, and a parrot on its owner's shoulder stays registered and comes with them. A pet inside a locked zone can't be registered from outside its edge before Homecoming. `/season status` shows pets still to travel.

- Zones over the old world (M3 part 1), kept in each season's file and in force from that season's launch. `/season zone add <id> cylinder <radius> [--max-y <y>] [--min-y <y>]` draws a circle around where the admin stands, and `/season zone add <id> box <x1> <y1> <z1> <x2> <y2> <z2>` a box; `/season zone mode`, `after`, `remove` and `list` change and show them. A new zone is `block` until Homecoming and `off` after it. The Hall is never in a zone.
- Block mode: nobody gets into a locked zone by walking, flying, riding, ender pearls, chorus fruit or portals, and a new nether portal is never made inside one. A player found inside (logged in there, ridden in, or in a zone drawn or locked around them) is put back where they last stood outside, or at the season spawn, dismounted, stopped and told why. From outside the edge nothing inside can be broken, placed, opened, used or emptied into, and pistons, hoppers, liquids, fire, growth, dispensers and explosions can't cross it; inside, nothing burns or is exploded. Holders of `seasons.zone.bypass` are exempt. Refusals are audited as `zone-blocked`.
- No-build mode: players walk in, open containers, use doors, buttons and levers, and trade, but can't place or break blocks, use buckets, place or break item frames, paintings, armour stands and cushions, or light TNT; explosions and fire there break and burn nothing. Announce mode broadcasts a player's first entry each day, and posts it to Discord with `zones.announceToDiscord`.
- Unlock conditions for zones and Homecoming: `manual` (the default), `date`, `after` launch, `dragonKilled`, `playersReachedEnd`, and `any` or `all` of them. `/season unlock <zone>` and `/season lock <zone>` override a zone's condition.
- Homecoming: `/season unlock homecoming`, or its condition coming true, switches every zone to its after-unlock mode in the same tick, with a title and a sound for everyone online, a broadcast, a Discord post and fireworks at the spawn, once.
- Review of #13: a player's hit on anything in a zone is decided wherever it is, so from a blocked zone's edge, or in a no-build zone, nobody knocks the item out of a frame or breaks an armour stand, a minecart or a boat; items lying in a blocked zone can't be picked up from outside it, nor reeled out with a fishing rod. Homecoming opens every zone, those locked again on their own included. A zone in a dimension the server doesn't have is refused on load. Refused entries, Homecoming, one zone unlocked or locked, and every zone edit (path, old and new value, who) go to the audit log. A player who arrives in a blocked zone through a portal is put back at once.
- The spawn must sit outside every zone: `/season zone add` and `/season spawn set` refuse otherwise, a season file that puts it inside one loads with a warning, `/season end --dry-run` names the zone, and `/season launch` is refused until one of them moves.

- Hall protection (M2 part 2). Inside a gallery nothing changes unless an owner is decorating their own cell, or a player holds `seasons.hof.bypass`. Visitors walk into any cell in adventure mode, open containers as view-only copies, sit on cushions and open wooden doors, trapdoors and fence gates, and change nothing else: no blocks, item frames, armour stands, cushions, buckets, signs, lecterns or levers. During the window an owner opens their own containers for real and picks up what they break in their cell; after the lock their containers open as copies for them too. Hoppers, droppers, dispensers, crafters, ender chests, hopper minecarts and lava never go in the Hall, nor any container not on `cells.containers`, and a container must be empty to break. Explosions, fire, pistons, flowing water, dispensers, hoppers, growth, mob spawning and projectiles can't change the Hall, and nothing in it takes damage but from `/kill` and the void.
- Refused Hall interactions and bypass edits are written to the audit log (`hall-blocked`, `hall-bypass`), a repeat within 10 seconds counted rather than written again.
- After their archive, in `decorating.afterArchive`, an owner still arranges their cell but takes nothing out of it: their containers open as view-only copies, broken blocks drop nothing, nothing is picked up, and armour stands and item frames keep what they hold.
- A chest can't join another into a double chest across a cell's edge or the Hall's; a double chest already across one opens as a view-only copy and no hopper moves items through it.
- Reconciliation: when a Hall chunk's entities load, every 5 minutes while loaded, and on `/hof reconcile`, each cell's figure, plaque and trophies are compared with its record; missing ones are drawn, stray ones removed (one of the cell's own moved out of it too) and changed gear put back, within about 1 ms a tick, each repair audited.
- The tripwire also finds archived copies in item frames, on armour stands and other entities, on the ground and in Hall containers as their chunks load, and in hoppers anywhere.

- Season firsts (M1 part 4): the first player each season to complete each advancement, reach the Nether or the End, or carry a diamond, an elytra or an item on `firsts.rareItems` is announced in chat and on Discord, once, and kept in `season.json`. `/season firsts` lists them.
- The season card: right-clicking a cell's plaque anchor opens a book with the player's highlights (play time, deaths, kills, distance travelled, diamonds and ancient debris mined, blocks placed and mined, advancements, furthest block, where they ended), their season firsts and every General-tab statistic as the season's difference. No item is involved.
- A gallery file that can't be loaded at startup is left out on its own instead of sending every file back to the defaults. `/season status` shows it, admins are told as they join, and `/season end` and `/season launch` are refused until it is fixed and `/season reload` succeeds.
- The Hall of Fame (M1 part 3): galleries, cells and anchors in `<world>/seasons/galleries/<id>.yml`, validated on load and on `/season reload`, and tagged by command with `/hof gallery create|bounds|entry|exit|info` and `/hof cell new|bounds|anchor|unanchor|assign|unassign|info`.
- The decorating window, kept in `season.json`: it opens `decorating.opensBefore` (7 days) before the planned end or with `/season decorate open`, which hands everyone who played the season a random free cell and tells them which; later players get one at login or when archived. `/hof swap <player>` swaps cells when both ask within 60 seconds. Owners are in survival in their own cell while they may decorate, and everyone else in the Hall is in adventure and can't build. Cells lock at the end of the countdown, before anyone is archived; owners then get `decorating.afterArchive` (15 minutes) after their archive, until `/season decorate close` or launch.
- Displays: archived players are sent to their cell, where a mannequin wears their archived gear in that season's skin and a plaque shows "completed / visible" advancements. Archive anchors and figures open the archive view; every interaction with a display is cancelled, and the items displays show are tagged copies. `/hof reconcile <gallery>` and `/hof restore <player> <season>` redraw them, and `/season unarchive` removes them.
- `/hof import <gallery> [cell] [--dry-run]` turns hand-built Season 1 cells into archive records: one page per container, a mannequin in the player head's skin, trophies from item frames, and the containers kept as empty archive anchors. The dry run writes `import-<gallery>.txt` and flags cells whose owner isn't clear until `/hof cell assign`. Each cell is journalled and checked, and stops without changing anything if the cell changed since the scan; `/hof import undo <gallery> [cell]` puts every item back where it was. `/season unarchive` refuses imported records.
- `/season end --dry-run` reports a Hall cell shortfall; `/season info` shows your cell.
- Archiving (M1 part 2): at `/season end` every online player's inventory, armour, off hand, cursor and crafting grid, ender chest (sealed in the vault by default), XP, advancements (with completed / visible counts), statistics since the season began, furthest block, final position and skin go into `data/archives/s<n>/<uuid>.dat`, vanilla NBT with its DataVersion. They are then cleared and reset: XP, effects, fire, the respawn point and every advancement except recipe unlocks (all per `resets`), with full health and hunger. A player being archived can't do anything until it finishes, and a player who logs in can't do anything until their catch-up and any recovery have run. Cursor and crafting-grid items go back into the inventory first; whatever doesn't fit stays on the player until the inventory is cleared, and is archived as overflow. An existing archive file is never overwritten: it is moved aside as `<uuid>.superseded-<ms>.dat`.
- Every archive step is journaled after an fsync, and a crash at any step is finished when the player next logs in, so each item ends up exactly once. An inventory that neither matches the archive nor is empty is left alone and reported in `/season status`.
- Login catch-up: a player who missed the end, or a whole season, is archived into the last season they played at their next login; after launch they then go straight to the new spawn. Players from before Seasons was installed are archived into the season `/season init` recorded.
- `/season launch [--dry-run]` (from the Intermission, once `/season spawn set` has set the next season's spawn): sets the world spawn, resets the dragon flag, creates the `seasons_deaths_s<n>` objective, and brings everyone online to the spawn in survival with a title, a sound, a firework (which never hurts anyone) and 5 s of immunity (`hof.arrivalImmunity`). Players who were offline go there at their next login. A crash part-way through is finished at startup. Launch is refused while anyone online isn't archived into the season that ended or has an archive waiting for recovery.
- `/season archive <player>`, `/season unarchive <player> <season> [--force]` and `/season reprocess <player>`. Unarchive needs an empty inventory unless forced; anything in the way is kept in a displaced-items file in the archive format. An unarchived season is never archived again on its own once the player has entered a later season, and unarchiving an older season leaves later archives alone.
- The archive view: a read-only, paged view of an archive; every click type is refused.
- The tripwire: an archive-view copy found in a real inventory or on the ground is deleted within 30 s, logged and audited.
- The audit log (`audit/YYYY-MM.jsonl`) and player records (`data/players/<uuid>.json`).
- The furthest block placed from 0,0 this season in `/season status`, with archived and still-to-archive player counts.
- Season lifecycle (M1 part 1): Active (Frontier and Open stages), Ending (countdown, then archiving) and Intermission, kept in `<world>/seasons/data/season.json` and resumed after a restart. A restart during the end countdown cancels it and tells admins.
- `/season init <season>` records the season in progress on a server that has never run Seasons; refused once any season is recorded.
- `/season schedule end <time>` sets the planned end (ISO time with a time zone) in `seasons/<n>.yml`. Reminders go out at 7 days, 1 day, 1 hour and 10 minutes before it, in chat and on Discord; nothing ends at the planned time unless `schedule.autoEnd` is on.
- `/season end [--dry-run] [--now]` starts the boss-bar countdown (`schedule.endCountdown`, 10 minutes by default), or skips it, archives every online player, then reaches the Intermission.
- `/season cancel` stops the countdown before archiving starts.
- If `season.json` can't be saved when a season moves to archiving, nobody is archived and admins are told to fix it, restart and run `/season end` again.
- `/season status` shows the phase, planned end (server time and UTC), countdown, journal health and startup config problems; `/season info` shows players the phase and planned end.
- `config.yml` with every setting and its default, `secrets.yml` for webhook URLs (or the `SEASONS_DISCORD_WEBHOOK` and `SEASONS_ADMIN_WEBHOOK` environment variables), and validation. `/season reload` swaps every file in at once or keeps the previous config and reports file, line and message; `/season validate` only checks. A failed reload is also reported to the other online admins and the server log.
- The journal (`data/journal.log`): append-only, fsynced before the change it covers, with a checksum per line, damaged-line repair, compaction and a crash-recovery framework that later milestones plug into.
- Discord webhook sender: posts in order on its own thread with backoff, never pings anyone, never logs the URL.
- Scenario harness: one fresh server per scenario, scenarios with several sessions and a restart between them, and an https webhook receiver.
- M0 skeleton: Gradle build with Java 25, Error Prone, NullAway and Spotless; the `api`, `core`, `integrations`, `adapters/paper`, `web` and `testkit` modules.
- The core's ports, implemented by the Paper adapter, with declared adapter capabilities.
- `/season status` (ops): plugin version, season, and any adapter capability gaps. Text comes from `messages.yml`.
- `paper-plugin.yml` for Seasons and Seasons Web, with every permission node and its default.
- Scenario harness: `./gradlew scenarioTest` starts Paper with run-paper and drives it with Mineflayer bots; the NBT neutrality test opens item data written by the adapter with a plain NBT reader.
- Build and release workflows, Dependabot.

### Changed

- Plain `/hof` lands at the Hall spawn and is refused without one, rather than at the newest gallery's entry. A season spawn or spawn candidate inside the Hall is refused by the commands, warned about on reload and in the end dry run, and stops launch.
- A zone, spawn, spawn candidate or waypoint edit by command that doesn't take (the files then fail to load, say because of another file's unreloaded hand edit) puts its file back as it was, so it never takes effect later unaudited, and the admin hears the reason worded as `/season reload` words it.
- `/season unarchive` restores a sealed ender chest from its vault page as it is now, so nothing withdrawn since comes back twice, and holds the player from before it reads the page, so no withdrawal can slip in between.
- `launch.requireManual: false` is refused on load, since nothing launches by itself: launch is by `/season launch` or the launch button.
- A player who logs in inside a blocked zone goes to the season spawn; where they last stood outside every blocked zone is kept in their record.
