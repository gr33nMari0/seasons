# Architecture: the seams, and how to build on them

For contributors and agents who will build a map integration (M15) or a platform adapter (M17, M18). `docs/spec.md` decides the architecture (Architecture and engineering standards; Multi-platform design); this page explains how the code keeps it, where it doesn't yet, and what to run so a new integration or adapter breaks nothing that works today. If this page and the spec disagree, the spec wins and this page is fixed.

`ArchitectureTest` (in `core`) checks the rules marked **(checked)** on every build, and fails if a port is added to `Platform` without a row here.

Written for 1.10.1, 2026-12-08; brought up to date for 1.12.0 (M15), the same day.

## Modules and what may depend on what

| Module | Holds | May depend on |
| --- | --- | --- |
| `api` | Seasons API: read-only views, a few player actions, events. What Seasons Web and other plugins use | Java and JSpecify only **(checked)** |
| `core` | Every rule: the season machine, archiving and the journal, the Hall, zones, the picker, votes, config and messages. Defines the ports | `api`, Configurate, SnakeYAML, Gson, SLF4J. No game or platform package **(checked)** |
| `integrations` | BlueMap, squaremap and Pl3xMap (`MapPublisher`), Discord (`Webhooks`), PlaceholderAPI and LuckPerms (over `core.reach`), the list of plugins Seasons warns about (`coexistence`) | `core`, and each integration's own API as `compileOnly` |
| `adapters/paper` | The Paper Seasons Adapter: every port on Paper, listeners, Brigadier, packaging | `core`, `integrations`, Paper API |
| `web` | Seasons Web: HTTP, logins, the dashboard | `api` only, plus Paper for its entry point and `/web` commands (two files) |
| `testkit` | The scenario suite (Mineflayer bots, Node) and the Paper test plugin that drives it | Nothing at run time |

Seventy-eight thousand lines of `core` sit behind seven and a half thousand of adapter. That ratio is the point: a new platform rewrites the small side.

## The seams

Everything the core needs from outside comes through one of these. Each is an interface the core owns.

### Platform ports

`core.port.Platform` is the record an adapter hands the core at startup. Every component is an interface in `core.port` **(checked)**, so a test, a fake or a new platform can supply it.

| Port | What it does | Paper adapter | Notes for a new adapter |
| --- | --- | --- | --- |
| `Capabilities` | What this adapter can do; the core degrades without it | `SeasonsPlugin.CAPABILITIES` | Declare honestly; `/season status` lists gaps |
| `Players` | Online players, profiles and skins, game mode, health, XP, effects, messages, titles | `PaperPlayers` | Text arrives as MiniMessage strings from `messages.yml` |
| `Inventories` | Read, clear and restore what a player carries; read containers; as neutral item records; since M15 `equipment` (the six worn and held slots) | `PaperInventories`, `PaperItemCodec` | Items are vanilla item NBT with a `DataVersion` (rule 1, below) |
| `Advancements` | Advancements and progress; revoke and restore | `PaperAdvancements` | Recipe unlocks are never visible |
| `World` | Blocks, chunks, dimensions, spawn; since M13 seeds, biomes, strongholds, generation; since M14 a box taken and placed whole, entities included and turned (`captureWhole`, `placeWhole`, `emptyForMove`, `decorationIn`) | `PaperWorld` | Several M13 methods have silent defaults: see D3. The M14 methods throw unless `CELL_MOVES` is declared |
| `Entities` | Entities by id: where, moving them, owners | `PaperEntities` | |
| `Displays` | Figures, text and item displays, books, each tagged; since M15 `spawnTextFor`, a text display one player alone sees | `PaperDisplays`, `PaperOutlines` | Without `MANNEQUINS`, figures fall back to armour stands |
| `Menus` | View-only and withdraw-only menus, every click refused | `PaperMenus` | Every shown item is a tagged throwaway copy (A8) |
| `Commands` | Registers the command trees the core describes | `PaperCommands` (Brigadier) | The tree, permissions and help come from the core |
| `Permissions` | Permission checks | `PaperPermissions` | Node defaults live in the adapter's packaging |
| `Events` | Platform events in, the core's decisions out | `PaperEvents`, `PaperHallGuard`, `PaperZoneGuard`, `PaperDragonEvents` | Rule 3: no rule lives here |
| `Scheduler` | Run for a player, an entity, a place, globally, later, off-thread | `PaperScheduler` | Rule 2: the core never assumes a thread |
| `DragonFight` | Previously-killed flag, exit portal | `PaperDragonFight` | |
| `Statistics` | A player's statistics, online or from disk; since M14 typed statistics (`typed`, `storedTyped`) | `PaperStatistics` | The typed ones throw unless `TYPED_STATISTICS` is declared |
| `Storage` | Where config and world data live | `PaperStorage` | |
| `Imports` | `/hof import`: a hand-built cell's contents, out and back | `PaperImports` | |
| `Templates` | Cell templates as vanilla structure files | `PaperTemplates` | |
| `DroppedItems` | Items dropped in the hub to trade, marked and kept | `PaperDroppedItems` | |

### The other seams

| Seam | Interface | Implementations | Contract |
| --- | --- | --- | --- |
| Web map | `core.map.MapPublisher` | `BlueMapPublisher`, `SquaremapPublisher`, `Pl3xMapPublisher` (both over `FlatPublisher` and `core.map.FlatMap`), `MapPublishers` (every map installed), `MapPublisher.NONE` | Takes the latest `MapModel` (and the picker's `PickerLayer`) on the server thread and returns at once; publishes on its own thread and again when the map reloads; `redraw` after Seasons changes world files itself; never stalls the tick |
| Placeholders and permission contexts (M15) | `core.reach.Reach` keeps `SeasonFacts`; `SeasonPlaceholders` and `SeasonContexts` read it | `SeasonsExpansion` (PlaceholderAPI), `SeasonsContexts` (LuckPerms), wired by the adapter's `PaperReach` | Read from any thread, as often as asked: one immutable snapshot swapped in by the server thread, never a port call or a wait |
| Languages (M15) | `core.message.Message` carries each language's template; `Message#in(locale)` | The adapter resolves each message for its reader as it sends (`PaperText#render(Message, CommandSender)`) | The core never asks a player's language; world text, Discord and the console stay in the server's |
| Discord | `core.announce.Webhooks` | `DiscordWebhooks` | Posts off the server thread with backoff; the seed is scrubbed from everything first (`SeedSecret`) |
| Other plugins and Seasons Web | `api.SeasonsApi` | `core.Seasons` | Reads are snapshots; writes (`pickerPin`, `vote`, …) run on the server thread through `onServer` and answer with a future |
| Scenario hooks | `core.scenario.ScenarioHooks` | Only with `-Dseasons.scenario=true` (ADR 0003) | Never present on a real server |
| Files | `core.store.AtomicFiles`, `SerialWriter`, the journals | (core) | Platform-neutral already |

### Rules every adapter keeps

These are the spec's six (Multi-platform design), with where the code enforces each.

1. **Neutral data on disk.** Archives, vaults and records hold vanilla item NBT with a `DataVersion`. `NbtNeutralityTest` opens every archive the scenario suite writes with a plain NBT reader. A server can change platform and keep its Hall.
2. **The core never assumes a thread.** Work goes through `Scheduler`. Writes from the web come in through `SeasonsApi` and hop to the server thread there.
3. **Decisions, not events.** `Events`, `HallGuard` and `ZoneGuard` turn a platform event into an intent and apply the answer. The protection rules are in `core.guard`, `core.zone` and `core.hall` once.
4. **Capabilities, declared.** `Capability` lists what may be missing. Anything not in it is required.
5. **One scenario suite.** The scenarios drive the server only through bots and commands; an adapter is done when it passes them all.
6. **Shared libraries only where they span platforms:** Configurate, Adventure (MiniMessage text), Brigadier.

## Scorecard: what's agnostic today, and what isn't yet

### Successes

- **The core has no game or platform import.** Not Bukkit, Paper, Adventure, Mojang, BlueMap, Fabric or NeoForge **(checked)**. Even the game's own formats it needs (region files for pruning, NBT for archives) are read by its own small readers (`RegionFiles`, `store.nbt`).
- **The API is plain Java** **(checked)**, so Seasons Web's logic and any other plugin's use of Seasons is the same on every platform.
- **Seasons Web is nearly platform-free.** Of its 66 files, only `SeasonsWebPlugin` and `PaperWebCommands` touch Paper.
- **Maps are optional and swappable.** Without BlueMap Seasons runs with `MapPublisher.NONE`, and the season picker's full map is drawn by the dashboard itself; BlueMap's 3D picker is an addition that switches in only once its addon answers. Since 1.10.1 no BlueMap command is issued from the core (D1, fixed).
- **A fake platform runs the whole core.** `FakePlatform` (core tests) implements every port in memory, so all of `core`'s 107 test classes run without a server.
- **Scenarios are black-box.** They see only what a player or admin sees, so they test behaviour, not the adapter's code.

### Debts

Numbered so code comments can point here. "Fixed" means fixed in the release named.

| Id | Debt | Why it matters | Next step |
| --- | --- | --- | --- |
| D1 | The core asked BlueMap to redraw pruned regions with a `bluemap update` console command, after checking the plugin by name | Map-specific code in the core; a command string, not typed API | **Fixed in 1.10.1**: `MapPublisher#redraw`, implemented by `BlueMapPublisher` with BlueMap's `RenderManager` |
| D2 | The core starts Chunky's pre-generation with `World#pluginEnabled("Chunky")` and `World#console("chunky …")` (`PickerService`) | Another plugin named from the core; a command string; no equivalent on Fabric or NeoForge without Chunky's own port | A `Pregenerator` seam in `integrations` (Chunky's API), with none as the default. `ArchitectureTest` allows Chunky alone and fails on any new name |
| D3 | M13's `World` methods (`seed`, `computedBiome`, `nearestStronghold`, `chunkGenerated`, `generateChunk`, `surface`, `tickMillis`, `gameVersion`) have defaults, some made up (`surface` answers 64) | A new adapter compiles without them and the picker quietly shows wrong land | Make them abstract, or add a `Capability` for each group so `/season status` says what's missing |
| D4 | The startup summary and a few `messages.yml` lines named BlueMap (`map-none`, `map-waiting`, `map-published`) | Read wrong once a second map integration existed | **Fixed in 1.12.0**: `MapPublisher#name`, said by `/season status` and the startup summary |
| D5 | The scenario suite's test plugin (`testkit/src/main/java`, `/scenario …`) is Paper code | A new platform must port it before it can run the suite | Port it with the adapter; its commands are listed in ADR 0003 and `docs/paper-api.md` |
| D6 | Seasons Web's entry point and `/web` commands are Paper code | A new platform needs its own two files | Port them; nothing else in `web` changes |
| D7 | Several classes are very large (`Seasons` 2,500 lines, `HallService`, `LinkCommands`, `HallCommands`, `SeasonCommands`, `PickerService` 1,800 to 2,400, `HallDisplays` 1,100) | Slow to change safely; most of their size is wiring and command handling | Split by feature when next touched, without behaviour changes. 1.12.0 moved `HallDisplays`' command tree and file out (`HallDisplayCommands`, `DisplaysFile`); its handlers are next |
| D8 | Pruning reads and edits region files by path, assuming the vanilla Anvil layout | True on every Java platform today; a platform that moves dimension folders must give the right folder | The prune plan records the folder the adapter gave (`PrunePlan#folder`); keep it that way |

## Adding a map integration

1. Implement `MapPublisher` in `integrations/<map>/`, with a `name()`. Copy `BlueMapPublisher`'s shape: one executor thread, take only the latest model, publish again on the map's reload, escape everything the map shows as HTML. A 2D map can extend `FlatPublisher` and draw `FlatMap`'s shapes, as squaremap's and Pl3xMap's do.
2. Implement `picker(Optional<PickerLayer>)` if the map can draw the season picker, `addon(Optional<String>)` if it can host a web addon, and `redraw` if it doesn't notice world changes made on disk.
3. Add it in the adapter (`PaperMaps`), which publishes to every map installed through `MapPublishers`, and leaves out one whose plugin is missing or the wrong version. Keep the map's classes behind a nested class so nothing loads them when the map isn't installed.
4. Test it against a fake of the map's API, as `BlueMapPublisherTest` does, and add a scenario on a server with the map installed, as `m3-bluemap` and A119 do (ADR 0004).
5. List every call into the map's API in `docs/paper-api.md` under its own heading.

## Adding a platform adapter

1. Create `adapters/<platform>/` depending on `core` and `integrations`. Implement every port in the table above, and declare `Capabilities`.
2. Turn the platform's events into the same intents `PaperEvents` produces. Compare with `PaperEvents`, `PaperHallGuard` and `PaperZoneGuard` event by event: each Paper event there is a hole if the new platform has no counterpart. Declare `FULL_PROTECTION_COVERAGE` only if other mods can't change the world unseen.
3. Read and write items as vanilla NBT with the game's own codec and data fixer, so the archives the Paper adapter wrote load unchanged.
4. Port the two Seasons Web files (D6) and the scenario test plugin (D5).
5. Run, in this order: `./gradlew build` (the core's tests are platform-free and must still pass untouched); `NbtNeutralityTest` on the new adapter's archives; then the whole scenario suite against a server of the new platform. The spec's rule: an adapter is done when it passes the whole suite on its supported versions.
6. List every platform API the adapter calls in a `docs/<platform>-api.md`, as `docs/paper-api.md` does for Paper.

Never change a scenario to make a new adapter pass. A scenario that can't run on the platform is a capability the adapter lacks; say so in `Capabilities` and in the scenario.

## What guards today's behaviour

Three layers, all in CI on every pull request (`build.yml`); the scenarios also run nightly on fresh servers (`nightly.yml`).

| Layer | Where | What it proves | Runs against |
| --- | --- | --- | --- |
| Unit | `core/src/test` (107 classes), `integrations`, `web`, `adapters/paper` (MockBukkit) | Rules, state machines, journals and crash recovery, config, the API's answers | `FakePlatform`; the Paper adapter's own tests use MockBukkit |
| Boundary | `ArchitectureTest` | The module rules above, ports as interfaces, this page in step with `Platform` | Source files |
| End to end | `testkit/bots/scenarios` (255 files) | Every acceptance scenario in the spec, as players and admins see it | A real server, bots, browsers for the dashboard |

The behaviours an adapter must keep, by the spec's groups of acceptance scenarios (A-numbers are `testkit/bots/scenarios/aNN-*.mjs`; the `mN-*` and `sec-*` files widen them):

| Feature | Scenarios | Key unit tests | Ports most exercised |
| --- | --- | --- | --- |
| Ending and launch | A1 to A6, A46, A47 | `SeasonMachineTest`, `SeasonsTest`, `LoginPlanTest` | `Players`, `Scheduler`, `World` |
| Archive integrity (items exactly once) | A7 (five crash points), A8 to A11, `sec-*` | `ArchivingTest`, `JournalRecoveryTest`, `NbtNeutralityTest`, `ArchivePagesTest` | `Inventories`, `Menus`, `Events` |
| Advancements and stats | A12 to A15 | `FurthestBlockTest`, `AwardsTest` | `Advancements`, `Statistics` |
| Pets | A16 to A19 | `PetsTest` | `Entities` |
| Hall and cells | A20 to A25, A44, A45, A48 to A51, A96 to A98, A102, A105 to A109, A129 to A131 | `CellDealTest`, `CellWallsTest`, `DefaultLayoutTest`, `HallVisitsTest` | `Displays`, `Events` (`HallGuard`), `Templates`, `Imports` |
| Visiting the Hall | A26 to A29 | `HallVisitsTest` | `Players`, `Events` |
| Old world and Homecoming | A30 to A36, A99 to A101, A103 | `ZonesTest`, `ZoneShapesTest`, `DragonTest` | `Events` (`ZoneGuard`), `DragonFight`, `World` |
| Dragon egg and museum | A37 to A39 | `MuseumTest`, `DragonTest` | `Displays`, `DragonFight` |
| Configuration and admin | A40 to A42 | `ConfigLoaderTest`, `ConfigReferenceTest` | `Commands`, `Storage` |
| Hub, links and decoration | A52 to A59, A77 to A95, A104 | `LinkWhenTest`, `LinkReachTest`, `LinksMigrationTest`, `WandTest` | `Events`, `Displays`, `World` |
| Setting up the Hall | A60 to A76 | `WandTest`, `DefaultTemplatesTest`, `ZoneToolsTest` | `World`, `Displays`, `Templates` |
| Recaps and history (M12) | A132 to A134 | `RecapsTest` | `Statistics`, `Storage` |
| Season picker, votes, pruning (M13) | A115 to A123 | `PickerTest`, `TallyTest`, `PruneTest`, `PushTest` | `World` (M13 methods, D3), `MapPublisher` |
| Live Hall, cell moves, displays (M14) | A135 to A142, A43 widened | `CellMovesTest`, `LiveHallTest`, `HallDisplaysTest` | `World` (whole boxes), `Statistics` (typed), `Displays`, `Menus` |
| Reach (M15): the live Hall on the dashboard, placeholders, contexts, maps, languages | A140 widened, A143 to A149 | `SeasonReachTest`, `MessagesLocaleTest`, `ApiEventsTest`, `SquaremapPublisherTest`, `WebTest` | `Displays` (per viewer), `Inventories#equipment`, `MapPublisher` |
| Performance | A43 | | `Scheduler` |

## Keeping this page honest

- `ArchitectureTest` fails when a port is added to `Platform` without a row in the ports table, when `core` or `api` imports a game or platform package, when a port stops being an interface, or when the core names a plugin other than those in D2 through `World#pluginEnabled` or `World#console`.
- Mark a debt fixed here in the same pull request that fixes it, and update its test allowance.
