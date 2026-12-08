---
title: Votes, announcements and the calendar
description: "Group votes in game and on the dashboard with a quorum and a deadline, scheduled announcements, and an events calendar with reminders and notifications."
art: hourglass
audience: owners
sidebar:
  order: 16
---

A season format runs on group decisions: when to end, when Homecoming comes, where the next season starts. Seasons runs those votes for you, in game and on the dashboard, and posts the results to Discord. **A passed vote offers its command to an admin; it never runs it.**

## Starting a vote

Admins with `seasons.vote.run` (ops by default):

```text
/season vote start end 2026-12-20T19:00+11:00 2026-12-27T19:00+11:00
/season vote start homecoming now 1h 1d
/season vote start custom Build contest theme? | Castles | Ships | Gardens
/season vote start spawn
```

- `end` takes the dates to choose between; if it passes, admins are offered `/season schedule end <time>` to click.
- `homecoming` takes `now` or waits such as `1h`; a passed vote offers `/season unlock homecoming --now` or `--countdown`.
- `custom` takes a question and options separated by `|`.
- `spawn` opens the [season picker](/docs/guides/spawn-picking/).

Each vote has a quorum and a deadline: `votes.quorum` (3) and `votes.deadline` (1 day) by default, or `--quorum 5` and `--for 2d`. Ballots are anonymous unless `votes.anonymous: false`, `--open` says otherwise for one vote, and `--anonymous` the other way round. A vote that closes with fewer ballots than its quorum, or tied, doesn't pass.

`/season vote close <id>` closes a vote now and counts it; `/season vote cancel <id>` drops it without counting.

## Voting

Players (`seasons.vote`, everyone by default) see the open votes with `/season vote`, as clickable options, and vote with `/season vote <id> <option>`, by number or name. On the dashboard the **Votes** widget does the same for logged-in players, with live counts. A player can change their vote until it closes; an alt votes through its main account. Ten minutes before a vote closes everyone is reminded.

## Scheduled announcements

The season-end reminders, for any message. In `config.yml`:

```yaml
announcements:
  build-contest:
    at: "2026-12-14T19:00+11:00"
    repeat: 7d
    before: [1d, 1h]
    text: "Build contest judging in the Hall!"
    discord: true
```

At each time, and each reminder before it, the text goes out in chat, and to Discord with `discord: true`. `repeat: 0s` says it once. A time missed while the server was down is skipped, not sent late.

## The events calendar

Events go in Seasons Web's `web.yml`:

```yaml
events:
  - { title: "Season picker night", start: "2026-12-19T19:00+11:00", text: "Pick the next spawn together.", remind: [1d, 1h, 10m] }
```

The **Events** widget on the dashboard lists them with a countdown, and **Add to your calendar** links the `.ics` feed at `/calendar.ics`, which phones' calendars can follow. Each `remind` and the start are announced in game, and sent as a notification to players who turned them on.

## Notifications

The dashboard installs as an app on phones and computers. A logged-in player turns notifications on for each device with **Notify me** (on the picker page and the Events widget), and off again with the same button. They hear when the season picker opens, when a vote or the picker's round is about to close, Homecoming, and the calendar's events.

Notifications need an https `public-url`. In `web.yml`, `push.enabled: false` turns them off and `push.contact` says how push services can reach you (a `mailto:` or an https address; the public-url by default). The keys are made the first time, in `plugins/SeasonsWeb/secrets.yml`: keep it private, and don't change them, or everyone's notifications stop.

Seasons Web sends notifications only to the push services browsers use: Google's (Chrome, Edge on Android and other Chromium browsers), Mozilla's (Firefox), Apple's (Safari) and Microsoft's (Edge on Windows). A subscription to any other address is refused, so nobody can use notifications to make your server send requests inside your own network. Seasons Web makes the keys' file readable by the server's user only.
