---
title: The museum
description: "A gallery with no owners for one-off trophies and each season's dragon egg: making one, plinths, the egg wall and putting items on display."
art: egg
audience: admins
sidebar:
  order: 8
---

A museum has no owners and no season, and each of its cells is a **plinth** that shows one item, display-only, forever. It's the home of one-off trophies, and of each season's dragon egg. Nothing becomes a museum on its own: you make each one.

## Making a museum

1. **Build it**, anywhere. A museum counts as Hall wherever it stands: it's protected, and no zone applies in it. It needn't touch the hub.
2. **Create it, mark its box and its entry:**

   ```text
   /hof museum create museum
   /hof gallery bounds museum
   /hof gallery entry museum
   ```

3. **Add plinths.** Look at the block an item should float over and run:

   ```text
   /hof museum plinth add museum
   ```

   That makes a plinth `museum:p1`. A typed position (`/hof museum plinth add museum 120 65 -40`) is where the item itself floats. The wand works too: `/hof cell new museum <id>`, two corners, then right-click a block and pick **trophy**, and **plaque** if you want the label somewhere else.

A gallery you made as a season's can be turned into a museum with `/hof gallery kind <gallery> museum`, and back with `/hof gallery kind <gallery> season <n>` (or `legacy <n>`), while nobody owns a cell in it.

## Visiting

`/museum` goes to the museum's entry, with the same checks as `/hof`; with several, `/museum <id>` picks one and `/museum list` lists them. `/museum leave` goes back, as `/hof leave` does. To put it on a button, make a [link](/docs/owners/links/) to it:

```text
/hof link add trophies to museum museum
```

Players click a plinth to see its item with its whole tooltip, and sneak and click for its card: the label, the season, who it came from and its story. Nothing can be taken from either.

## The egg wall

`/hof museum plinth egg museum <season>` puts a season's egg plinth on the block you look at. The wand's anchor menu in a museum offers **Egg plinth for Season N** too: a trophy anchor tagged with that season. Once the season's dragon falls, its plinth shows a copy of the egg labelled "Season 3 · slain by Alex", and when the season ends the season's awards are listed below it. A season with no dragon slayer shows the awards with no egg.

`/season end --dry-run` warns when no museum has an egg plinth for the season ending.

### Seasons from before Seasons

A season played before you installed Seasons has no recorded slayer, so its egg plinth stays empty. Record who it was, and the plinth shows the egg:

```text
/season firsts add 1 dragon Alex 2025-06-01
```

The date is optional. `/season firsts 1` lists what Season 1 has, and `/season firsts remove 1 dragon` takes it back. It works for any season before the one in progress, with `dragon`, `nether` or `end`.

The real egg goes to the player who slew the dragon, named "Season 3 Dragon Egg" with "Slain by Alex" under it, to keep, build with or show off in their base: each season's first dragon kill drops a new egg (`dragon.newEggEachSeason`), and Seasons hands it to the slayer with a fanfare, or to the Returned page of their vault if they can't take it. Once it's theirs, everyone hears who holds it, in chat and on Discord. `/season status` says beforehand whether the next kill drops an egg.

### Giving an egg again

A slayer whose egg went into the museum, or into their archive at the end of the season, can have another one. This gives a new egg, named for the season and its slayer, to the season's recorded slayer, or to the player you name:

```text
/season egg give 1
/season egg give 1 Alex
```

It goes into their inventory if they're online with room, and otherwise waits on the Returned page of their vault. The museum's copy is untouched. A season with no recorded slayer needs one first: `/season firsts add 1 dragon Alex`.

A dragon egg placed as a block loses its name, as any named block does, and it still teleports when someone hits it. An egg carried at the end of the season is archived with the rest of the inventory, so tell slayers to place theirs somewhere first.

## Putting items on display

Hold the item and run:

```text
/museum add museum:<plinth> [label]
```

The item goes into Seasons' store, journalled, and a display copy appears on the plinth with a plaque line: the label, the season and who put it there. `/museum remove museum:<plinth>` gives it back, whole or not at all.

For an item from an earlier season, say which season and whom it came from, so the plaque doesn't name the season in progress and you:

```text
/museum add museum:egg-s1 The original egg --season 1 --credit Alex
```

- A hand-placed item on an egg plinth is shown instead of the season's worked-out egg, such as the server's original dragon egg.
- Archived items can't go in with `/museum add`. A curator moves one from an archive with [curation](/docs/owners/curation/) instead, straight onto a plinth.
- Each add and removal is in the audit log.

## Stories, tours and boards

- **Stories.** `/museum story museum:p1 Found under the first trial chamber.` gives a plinth a story, which its card and the dashboard's museum page tell. With no text it takes the story away.
- **Tour.** `/hof museum tour museum` numbers the plinths with floating **Next** and **Back** links, in the order you made them; `/hof museum tour museum p2 p1 egg-s3` sets the order, and `/hof museum tour museum off` removes it. Run it again after adding plinths. They are ordinary links, so you can edit or move each one.
- **Board.** `/hof museum board museum 3` lists Season 3's firsts and awards on the block you look at, kept up to date as they're claimed. `/hof museum board museum 3 none` removes it. A board is text only: it holds no items.
