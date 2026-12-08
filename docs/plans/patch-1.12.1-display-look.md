# 1.12.1: fixed displays, display sizes, and moving displays with the wand (patch plan)

Status: **built** for 1.12.1, 2026-12-09; **approved** by the owner the same day ("add both, and add movement with the hof wand"), with section 4 added while it was built. Readings in `docs/questions.md` 493 to 496. A patch after 1.12.0 and before M16. Pillars: 1 (effortless operation), 2 (a companion players return to).

## The idea (owner)

A Hall display's text always turns to face whoever reads it, and it is always drawn at one size. An owner building a hub wants a leaderboard that reads like a sign on a wall, facing one way, and wants a big clock over the entrance or a small counter on a desk. And moving a display means typing `/hof display move` while looking at a block, where everything else in the Hall moves with the wand.

## What it does

### 1. Facing

A display's text either turns to its reader (`viewer`, as today and the default) or keeps the way the display faces (`fixed`), like a sign. The way a display faces is set when it is added (towards the admin) and by `/hof display turn`, as today.

```text
/hof display add kills leaderboard mob-kills --facing fixed
/hof display set kills facing fixed
/hof display set kills facing viewer
```

A viewer's own line under a leaderboard follows the board's facing and size.

### 2. Size

`--scale <0.25 to 4>` (1 by default) sizes a display's text. The text grows up from where it stands, so a bigger board's bottom line stays where it was. A podium's figures stay life size; its names and title take the scale.

```text
/hof display add clock clock --scale 2.5
/hof display set clock scale 0.75
```

`displays.yml` keeps `facing: fixed` and `scale: 2.5` only when they aren't the default, so files from 1.11 and 1.12 read unchanged. `/hof display info` and `list` say both.

### 3. Moving a display with the wand

Right-clicking with the wand on the block a display stands on, or a block next to it, opens the Hall's wand menu as today, with two more choices for the nearest display:

- **Move display \<id\>**: picks it up. While held, an outline shows where it would stand: white where it may go (in the Hall, not in a cell), red where not. Sneak and scroll turns it a quarter a step. A right-click puts it down on the block clicked; a left-click puts it back.
- **Turn display \<id\>**: as `/hof display turn`.

Each is one change that `/hof undo` takes back, as the commands are. Leaving the server drops what an admin held, where it was.

### 4. A podium's figures without name tags (owner, while building)

A podium's mannequins showed their own name tag and the game's "NPC" label under the podium's text, which names them already. They're drawn without either now. The title stands above the first place's text, higher the bigger the text. Podium text takes the display's facing and size like any other.

## Not in this patch

- Scaling a podium's figures (Paper's scale attribute isn't on the `Figure` port; it can come with M17's platform work).
- A per-display text background or glow (link texts have them; nobody asked for them on displays).

## Spec amendment

`docs/spec.md`, Live displays, **Placing**: `/hof display add` takes `[--facing viewer|fixed] [--scale N]`, `/hof display set <id> facing|scale <value>` changes them, and the wand's Hall menu on a display moves or turns it.

## Acceptance

- **A150** (`a150-display-look`): a podium's figures show no name tag of their own; a leaderboard added with `--facing fixed --scale 2` is drawn as a fixed text display at scale 2; `set` changes it back to `viewer` and `1`; `/hof undo` restores it. From the wand's menu on its block an admin picks it up, turns it, puts it down two blocks away, and the file has its new position and yaw; a drop in a cell is refused; a left click puts a held display back.
- Unit tests: `HallDisplaysTest` covers parsing, `set`, the file's round trip and defaults, and the wand's pick-up, turn, place and cancel.

## Docs

The live Hall guide (Displays in the Hall), the generated command reference, `since.json` entries for `--facing`, `--scale`, `/hof display set` and the wand's display choices, messages, CHANGELOG `[1.12.1]`.
