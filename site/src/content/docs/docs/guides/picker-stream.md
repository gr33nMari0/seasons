---
title: Streaming the picker night
description: "A checklist for presenting the season picker on a Discord stream: the presenter view, the moderator panel on another screen, and the order of the night."
art: tree
audience: owners
sidebar:
  order: 6
---

The season picker works best as an event: you share your screen on a Discord stream, everyone joins from their phone, and a moderator runs the vote. This is the checklist. How the picker works is in [Picking the next season's spawn](/docs/guides/spawn-picking/).

## Set up

- The picker is open (`/season pick open`) and the suggestions' previews are ready (`/season pick status`).
- The dashboard has an https `public-url`, so the QR code and the link work from phones. Players need to be logged in: show them the login steps a day before.
- On the streaming computer, open **/screen/picker** in a browser, full screen. It's large, dark and has no controls, so nothing private shows on the stream. It never shows where anyone is in game.
- On another screen or a phone, open **/admin/picker**, logged in as a moderator (`seasons.picker.moderate`). Every control is here.
- Optional: players turn on notifications from the picker page, so they hear when the vote opens and when it's about to close.

## The night

1. Show the presenter view. Its QR code and short link take players to **/pick**.
2. Give everyone a few minutes to explore and pin. The presenter view lists the pins as they arrive, with their verdicts.
3. On the panel, start a shortlist round with a timer. The presenter view counts it down and shows who has voted, by name, never what they chose.
4. End it (or let the timer). The shortlisted pins render in 3D; with BlueMap, switch the presenter to **3D map** on the panel (without it, the presenter stays on the flat map) and **Focus** a pin to fly over it. **Follow every pin** goes back to touring them all.
5. Start the final, ranked if you like. Close it; the winner shows on the presenter view and goes to Discord.
6. In game, accept it: `/season pick accept`, then `/season pick accept --confirm`.
7. Afterwards: check the drafted zone, and plan pruning the losing previews with `/season prune candidates --dry-run`.

## If something goes wrong

- A tie: break it on the panel (**Tie-break** on a pin), or start a final between the tied pins.
- Players voting in Discord chat: enter their tally on the panel (**Discord votes**); it's marked as by moderator.
- The budget ran out: **Set budget** on the panel raises it; pins over budget stay on the flat map.
