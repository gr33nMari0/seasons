# 1.8.4: free play with a final decorating week, exits from the selection, and the dragon egg (patch plan)

Status: **built** 2026-12-07, approved by the owner with section 4 added. Readings in `docs/questions.md` 437 to 444. A patch after 1.8.3 and before M12, for how TheRanch runs the rest of Season 3. Pillars: 2 (a companion players return to), 1 (effortless operation), 3 (trust).

## The idea (owner)

Season 3 at TheRanch becomes a long, casual season. The dragon is dead, Homecoming has come, and decorating opened with it. Season 4 may be 6 to 12 months away.

- **Free play after Homecoming.** The season carries on casually for as long as it takes. Anyone who joins now is welcomed to Season 3's free play: the dragon has fallen, Homecoming has opened the old world, and they can play as they like.
- **Season 3's players keep decorating all along.** Whoever was dealt a cell at Homecoming keeps it open the whole time, as a work-in-progress Hall of Fame cell: a base and a design to come back to, even if they only played the first two weeks. Only a cell's owner can change it.
- **Players who join later get a cell in the final week.** Someone who first plays after the cells were dealt gets no cell during free play. They're dealt one when final decorating starts, a week before the planned end, and they decorate then. Until an end is planned, nothing is scheduled.
- **Cells go by rank when they're dealt.** The Homecoming deal ranks Season 3's players then. The final week deals the remaining cells, nearest the hub first, by rank among those dealt then.
- **All of it is configurable.** The defaults keep today's behaviour; this is how TheRanch wants to run it.

Separately: **a Hall exit can be a plane taken from the wand's selection,** for example an opening in the hub's roof. Today bare `/hof hall exit` and `/hof hall exit here` take a block, even when there's a selection.

## Decided (owner, 2026-12-07)

- **Free play is the Open stage,** not a new phase. Phases, stages, zones, the rollover and the API's `PhaseChanged` are unchanged. Free play is the name players see in the Open stage, and the welcome says "Season 3 free play".
- **The window never closes between Homecoming and the end.** One window, open from Homecoming to the end, with cells changed only by their owners, as today. There is no "closed" free play.
- **Late players wait for the final week.** A player who first plays after the window opened is dealt nothing until final decorating starts (`decorating.lateCells: final`).
- **Final decorating starts `decorating.finalBefore` before the planned end** (7 days). It deals every player without a cell, by rank, and is announced. With no end planned, it isn't scheduled.
- **Ranking when dealt is right.** Early players keep the cells nearest the hub. Late players get what's left.
- **The roof is just an exit area.** The fix is that the selection is used; how an elytra flight behaves through it is unchanged.

## Notes

- **A cell holds things safely for a long time.** During the window an owner can put items in their cell's chests and take them out again, and nobody else can touch them. For a season of months, that makes a cell a safe store. That's accepted on a friends' server: only the owner's own items go in, nothing is copied, and it's no different from today's window, only longer.
- **Items left in cell containers at the end stay on display forever** (as today). The final-week announcement and its reminders tell owners with items in their cell's containers, by name, to take out what they want to keep.
- **Players waiting at Homecoming are not late.** Under 1.8.2, someone who played before the window opened, and was left without a cell because none was free, is dealt by the next deal, by rank. They're still Season 3's players and can be dealt by `/season decorate deal` during free play. "Late" means only a player whose first play this season came after the window opened.
- `cells.minPlaytime` still applies at the final deal, so a server can keep cells for people who really played.

## The fix

### 1. Late cells wait for final decorating

**Settings** (`config.yml`, Configurate records; the defaults keep today's behaviour):

```yaml
decorating:
  opens: homecoming      # unchanged: before-end, homecoming or manual
  opensBefore: 7d        # unchanged
  lateCells: login       # new: login (today: dealt at their next login) or final (dealt when final decorating starts)
  finalStarts: none      # new: none, or before-end (final decorating starts finalBefore before the planned end); the plan's `final`, renamed (questions 437)
  finalBefore: 7d        # new
  lockAtEnd: true
  afterArchive: 15m
```

TheRanch: `opens: homecoming`, `lateCells: final`, `final: before-end`, `finalBefore: 7d`.

**How it runs:**

| Moment | By itself | What players see |
| --- | --- | --- |
| Homecoming | The window opens; everyone who played the season is dealt a cell by rank (as 1.8.2) | Broadcast and Discord, as today |
| Free play | The window stays open. Owners decorate their cells whenever they like, and their in-progress figures stay up. A player who first plays now is dealt nothing | The welcome (section 2); `/season info` and the dashboard say "Season 3 free play" |
| `/season schedule end <time>` | Final decorating is on the calendar | What's coming, the banner and Discord count down to it |
| `finalBefore` before the planned end | Final decorating starts: every player without a cell is dealt one, by rank among them, nearest free cell first | Broadcast and Discord: "Final decorating has started: Season 3 ends in 7 days." Newly dealt players are told their cell. Owners with items in cell containers are reminded (Notes) |
| From then to the end | A player who first plays now is dealt at their login, as today | |
| The end | As today: countdown, archive, `afterArchive`, lock. The end countdown deals anyone still without a cell, as today | |

Rules:

- **Final decorating starts once.** If the planned end moves later after it has started, it doesn't start again or undo its deal. If the end is planned closer than `finalBefore`, it starts at once.
- **Moving or cancelling the end before then** moves or cancels final decorating with it.
- **With `final: none` and `lateCells: final`,** late players are dealt at the end countdown or by hand. A warning at load says so.
- **A restart keeps everything.** Whether final decorating has started is kept in `data/season.json` beside the window's state. A start that fell due while the server was down happens at the next start, after the world loads, with its broadcast.
- **With the window shut,** for example after an admin's `/season decorate close`, final decorating opens it again, as `/season decorate open` would.

**By hand** (as 1.8.2: every step that runs by itself can be seen, run again, rewound and finished; `seasons.admin.hof`; audit-logged):

| Command | Does |
| --- | --- |
| `/season decorate status` | Adds the stage (free play or final), when final decorating starts, the late players waiting for a cell, and owners with items in cell containers |
| `/season decorate final [--dry-run]` | Starts final decorating now, as it starts by itself. Rewound with `/season decorate undeal` |
| `/season decorate deal [--late] [--dry-run]` | As 1.8.2, dealing Season 3's waiting players. `--late` also deals the late players, without starting final decorating |

### 2. Free play in game and on the dashboard

On servers with `lateCells: final`, the Open stage is named free play until final decorating starts. Other servers see today's text.

- **Welcome** (`messages.yml`):
  - A late player's first join: `<gold>Welcome to Season 3 free play!</gold> The dragon fell on 23 November and Homecoming opened the old world. Build, explore and play as you like. You'll get a cell in the Hall of Fame for final decorating, the week before the season ends.`
  - A late player's later joins: `<gold>Season 3 free play.</gold>` then what's coming, as today.
  - An owner's joins: `<gold>Season 3 free play.</gold> Your cell is <cell>: /hof takes you there to decorate.` then what's coming.
- **What's coming** gains final decorating: "Final decorating starts <time> (in <left>)" once an end is planned. With no end, it's shown in `/season info` and on the dashboard as "Final decorating starts 7 days before the end, once an end is planned", and left out of the join message (questions 420).
- **`/season info`** and **`/season status`** show the stage as "Open · free play", then "Open · final decorating".
- **Dashboard:** the season clock and banner say "Free play", then count down to final decorating. `GET /api/v1/season` gains `decorating.stage` (`free-play` or `final`) and `decorating.finalAt`, both additive.
- **Discord:** final decorating's start is posted through the existing announcement settings.
- No new API event. `DecoratingOpened` stays for the window's opening; a `DecoratingFinal` event can come with M15's events.

### 3. Exits, entries and the Hall spawn take the selection

- **Bare `/hof hall exit` uses the wand's selection** when the admin has a complete one, and says so: "Exit area 3 × 1 × 3 at …, from your selection". It's refused, as today, if the area is outside the hub or over 32 blocks a side. With no selection it takes the block looked at, as now. `/hof hall exit sel` is unchanged.
- **`here` means where you stand:** the block, or with a size, a box (as today). When there's a selection, the reply adds "You have a selection: `/hof hall exit sel` uses it", so a stale selection never decides by itself where `here` goes.
- **The same rule for every command that takes a block or a box:** `/hof hall spawn`, `/hof gallery entry` and `/hof gallery exit`. The wand's menu already offers block or selection (A90).
- **Tab completion** offers `sel` when there's a selection.

### 4. The dragon egg (added at approval)

The owner: the slayer not keeping the egg is anticlimactic. It should be given to the player and shown in the museum. The player's egg is labelled for its season and slayer, so they can build with it, such as in their base, while a copy stands in the museum. A command gives a season's egg again, such as the Season 1 egg to its slayer.

- **The slayer's egg is named:** "Season 3 Dragon Egg", lore "Slain by Alex" (`dragon.egg-name`, `dragon.egg-lore`).
- **The museum shows a copy from the kill,** not only from the season's end. The season's awards join it at the end.
- **`/season egg give <season> [player]`** gives a new named egg to the season's recorded slayer, or another player: on their vault's Returned page, then into their inventory if online with room. Refused with no recorded slayer (`/season firsts add` first). Audit-logged.
- Unchanged: an egg carried at the end is archived with the inventory, and a placed egg block loses its name. The docs say so.
- Acceptance: A39 gains the named egg, the plinth from the kill and a give; unit tests in `DragonTest` and `MuseumTest`.

## Spec amendments (on approval)

- **Season lifecycle, the decorating window:** `decorating.lateCells` and `decorating.final`/`finalBefore`, with the rules in section 1. With `lateCells: final`, the Open stage is named free play until final decorating starts.
- **Assignment:** a player whose first play came after the window opened is dealt at their next login (`lateCells: login`), or when final decorating starts (`final`). `/season decorate final` and `deal --late`.
- **Access and decorating:** final decorating reminds owners that what is in their cell's containers at the end stays there on display.
- **Hub and galleries:** a command taking a block or a box uses the wand's selection when given no position and one is complete; `here` is always where you stand.
- **Commands, config, dashboard and API:** as above.
- **Decision log:** "Long seasons: the window stays open from Homecoming, players who join later are dealt a cell in final decorating, the week before the end (1.8.4)", Peter.

## Acceptance scenarios

- **A129.** With `opens: homecoming`, `lateCells: final`, `final: before-end` and `finalBefore: 7d`: the dragon dies, Homecoming comes, and the two players who played are dealt cells by rank and decorate. A third player first joins: they're welcomed to Season 3 free play and get no cell; an owner can still decorate, and the late player can't enter or change any cell. `/season schedule end` in 30 days puts final decorating on the dashboard, 23 days out. When it starts, the late player is dealt the nearest free cell and decorates, a fourth player first joining then is dealt at login, and the end archives everyone as today.
- **A130.** A restart across final decorating's start makes it start at the next start, once, with one broadcast. An end planned 3 days out starts it at once. Moving the end later after it starts doesn't start it again. `/season decorate final --dry-run` lists who would be dealt. `deal --late` deals the late player without starting it, and `undeal` takes a final deal back.
- **A131.** With a selection in the hub's roof, bare `/hof hall exit` makes an exit area of the selection, and passing through it is leaving. `here` takes the block stood in and points at `sel`. With no selection, bare `exit` takes the block looked at. The same holds for `hall spawn` and a gallery's `entry` and `exit`.
- **Defaults unchanged.** A20, A102, A105 and A107 still pass.

## Docs (same PR)

- `site/.../owners/decorating.md` and `guides/event-night.md`: long seasons with free play and final decorating, with a generic example ("Example SMP").
- The Hall setup guide: exits, entries and the Hall spawn from the selection, with a roof opening as the example.
- Generated references (`./gradlew commandReference permissionReference configReference`), `since.json` for `lateCells`, `final`, `finalBefore`, `/season decorate final`, `deal --late` and the API fields, and a CHANGELOG line.

## Order of work

1. The selection fix (section 3), on its own commit: small, and wanted now for the hub's roof.
2. Late cells and final decorating (section 1): settings, the hold on late deals, the start with its state and restart, and the commands. A129 and A130.
3. Free play's welcome, info, status, dashboard and API (section 2).
4. Docs and references, then the full suite, then the release.

## Runbook for TheRanch after release

1. Set `decorating.lateCells: final`, `decorating.final: before-end` and `decorating.finalBefore: 7d`, then `/season reload`. Cells already dealt stay dealt, and the window stays open.
2. `/season decorate status` lists anyone who first played after Homecoming and already has a cell, from before the patch. They keep it.
3. Make the roof exit: select the opening with the wand, then `/hof hall exit`.
4. When Season 4's date is set, run `/season schedule end <time>`. Final decorating then starts by itself a week before.
