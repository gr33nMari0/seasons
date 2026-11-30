---
title: Practise on the sandbox
description: "Download a small world with a hub, a finished wing, an empty one, a museum and an old base, and run your first rollover on it."
art: chest
audience: owners
sidebar:
  order: 1
---

Run a whole season on a world nothing depends on before you do it for real. The practice world has:

- a **hub** with its Hall spawn set;
- a **finished wing** for Season 1, with eight cells;
- an **empty wing** of the same shape on the other side, for you to mark;
- a **museum** with a plinth and two egg plinths;
- an **old base** at 60, 60, to draw a zone around.

## Get it

1. Download `SeasonsSandbox-<version>.zip` from the [latest release](https://github.com/gr33nMari0/seasons/releases/latest).
2. Make a Paper server with the Seasons jar, start it once and stop it.
3. Delete its `world` folder, put the zip's `world` folder there, and start it.

## Your first rollover

1. `/season setup` starts the wizard. Choose **A new server**, the preset you'd use, and Season **1**. The Hall and the museum are there already, so pick **It's ready** and **No museum** when it asks, and **Skip** what you don't need.
2. **Draw a zone.** Go to 60, 60, run `/season zone draw old-base` and `/season zone corner` at each corner of the house, then `/season zone done` and `/season zone confirm`.
3. **Pick a spawn.** `/tp 3000 ~ 3000`, then `/season spawn set`.
4. `/season setup finish`.
5. **Decorate.** `/season decorate open` gives you a cell. `/hof locate` says where you are; go to your cell and run `/hof kit`.
6. **End it.** Put on some armour and carry a few things. `/season end --dry-run` says what would happen; `/season end --now` does it. You wake in your cell, with your figure in front of you.
7. **Launch.** `/season launch`. You're at the new spawn with nothing, and the old base is locked: walk into it and see.
8. **Homecoming.** `/season unlock homecoming`, and everything old is open.

A friend or two, or a second account, make it a better rehearsal: log one out before the end and see their placeholder, then back in to see them archived.

## Then mark the empty wing

Make it Season 2's: `/hof gallery create season-2 2`, select it with the wand from its outer corners, `/hof gallery bounds season-2`. Select the inside of one cell and repeat it: `/hof cell new season-2`, two corners, then place its anchors with the wand. `/hof cell row season-2 4` makes the rest of that side. `/hof hall check` says what's left.

To start over, stop the server and put the zip's world back.
