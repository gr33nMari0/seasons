---
title: Set up Seasons
description: "The setup wizard: answer a few questions, check everything, and go back to any checkpoint if you change your mind."
art: chest
audience: owners
sidebar:
  order: 2
---

A fresh install starts in **Setup**. Nothing is archived, no season ends or launches, and no zone is in force until you finish, so you can try things. Run:

```text
/season setup
```

In game it opens a dialog; in the console, and wherever a dialog can't show, it prints the same step as numbered lines. It asks one to three things a step, says whether each choice changes nothing or can be undone, and does it or hands you the command. Close it whenever you like: it goes on where it stopped.

## The steps

| Step | What it asks |
| --- | --- |
| Welcome | A new server, one partway through a season, or one that ran seasons by hand |
| Preset | Friendly, Strict or Minimal (see [Presets](#presets)) |
| Season number | Which season you're playing now |
| Past seasons | Turn hand-built Halls into archives, keep them as they are, or none |
| Hall of Fame | Build your own, paste cells from a template, or tag what you've built |
| Museum | Whether to make one |
| Old world | How old land is protected; it drafts a circle around what's been explored |
| Next spawn | Mark candidates now or later |
| Players' things | Ender chests, pets and the dragon egg |
| Integrations | What's connected: BlueMap, Discord, Seasons Web |
| Review | Runs the checks and finishes |

In the console, `/season setup choose 2` picks the second choice, `/season setup choose init 2` answers with a number, `/season setup skip` skips a step and `/season setup step hall` goes to any step. `/season setup next` says the one next thing to do.

Prefer to do it by hand? [Your first season](/docs/start/first-season/) lists every command.

## Presets

| Preset | For | What it sets |
| --- | --- | --- |
| **Friendly** | Groups that trust each other; what a new install starts with | Bells, boats, lectern books, doors and cushions work everywhere in the Hall, levers and crafting tables in the hub, and players trade in the hub after Homecoming |
| **Strict** | Larger or public servers | Nothing in the Hall works for visitors but doors and cushions, and no trading |
| **Minimal** | Trying Seasons out | Strict's Hall, ender chests kept, pets off |

A preset only writes settings, and you can change each one afterwards. `/season config preset friendly --dry-run` shows what it would change, `/season config preset friendly` writes it, at any time.

## Checks

`/season setup check` lists everything: the season, the Hall, the museum, zones, spawns, the files and integrations. Each line passes, is worth a look, or must be fixed, and says what to run. With Seasons Web, the **Setup** widget shows the same list to holders of `seasons.web.admin.checklist`.

`/season setup finish` ends Setup. It's refused while anything must be fixed, and if something is worth a look it lists it and asks for `/season setup finish confirm`. From then on the normal rules apply.

## Checkpoints

The wizard takes a checkpoint the first time you choose something at each step. `/season setup checkpoint <name>` takes one yourself, and with no name lists them. A checkpoint holds Seasons' settings and Seasons Web's, the Hall, zones, spawns and the season, and every block Seasons itself places after it: stamps and gates. It never holds a secret, and never anything with items or players in it.

```text
/season setup rollback before-hall --dry-run
/season setup rollback before-hall
/season setup rollback confirm
```

Imports made since are undone first. If someone changed a block Seasons placed, or put something in it, the rollback stops and lists where. Your own building is never touched. Rollbacks work until a season ends or launches; after you finish, the last checkpoint is kept for 30 days.

## Trying zones

Zones are only drawn while you set up. `/season setup enforce on` puts this season's zones in force so you can walk into one; `/season setup enforce off` stops it.

## A server that ran seasons before

Say who played an earlier season with `/season setup past 1 Alex Sam`, and where it started with `/season spawn record 1`, so links and history know. Players need to have joined since you installed Seasons. Nobody is archived into a past season because of it.

## Setting up again

`/season setup reopen` goes back to Setup, for server operators, while no season has ended or launched. On a server set up before 1.6, `/season setup` is a checklist you can go through at any time.
