---
title: Languages
description: Show Seasons in each player's own language, in game and on the dashboard, add a translation, and keep your own wording.
art: map
audience: owners
sidebar:
  order: 17
---

Each player sees Seasons in their game's language, where your server has a translation for it, and in English otherwise. The dashboard does the same with the browser's language. The documentation stays in English.

## Add a translation

1. Copy `plugins/Seasons/messages.yml` to `plugins/Seasons/lang/de_de.yml`, named for the locale your players' game uses: `de_de`, `fr_fr`, `es_es`, `pt_br`.
2. Translate the lines you want. Leave out any you don't: those stay in English.
3. Keep every placeholder (`<name>`, `<season>`) and every click and hover as they are. Colours may change.
4. Run `/season reload`.

A player whose game is set to `de_at` gets `de_at.yml` if you have one, then another German file such as `de_de.yml`, then English.

For the dashboard, do the same with `plugins/SeasonsWeb/messages.yml` into `plugins/SeasonsWeb/lang/de_de.yml`, then `/web reload`. When the dashboard has languages besides English, it shows a language menu.

## When a line is wrong

`/season reload` and the startup log warn about a line that isn't in `messages.yml`, or that lost a placeholder or a link, and show English for it instead:

```text
lang/de_de.yml: status.header has placeholders or links [<version>], English has [<platform>, <version>]; English is shown
```

## Your own wording wins

A line you changed in `messages.yml`, such as a welcome that names your server, is shown as you wrote it to every player, whatever their language: a translation of the old wording would be wrong. Translate your changed line into `lang/` only if you also change it there.

## Turn it off

```text
/season config set messages.locale server
```

Everyone then sees `messages.yml`, as before 1.12.

## What stays in your server's language

Text in the world that everyone sees at once: plaques, Hall displays, link signs and floating text. Also Discord posts, the console and the log, and boss bars everyone shares. Chat, titles, books, menus and the dashboard follow each reader.

## Testing

Set your game's language to `en_xa` from a modded client, or open the dashboard with `?lang=en-XA`, to see every line accented and a third longer. It shows text that isn't translated yet, and text that would clip once it is.
