# 15. LuckPerms' API for permission contexts

Date: 2026-12-08 · Status: accepted

## Context

Seasons only ever called `hasPermission`, so LuckPerms needed no declaration (spec, Plugin setup). M15 adds contexts (`seasons-phase`, `seasons-stage`, `seasons-zone`) so a permission can depend on the season, and LuckPerms takes contexts only from a `ContextCalculator` registered through its API.

## Decision

- `net.luckperms:api` 5.5 (MIT, Maven Central) is a `compileOnly` dependency of `integrations` and the Paper adapter; nothing of it ships. `paper-plugin.yml` declares LuckPerms as an optional dependency, loaded first, on Seasons' classpath.
- `integrations/luckperms/SeasonsContexts` is the calculator. It reads `core.reach.SeasonContexts`, which answers from one immutable snapshot at once on any thread, as LuckPerms requires. Seasons signals LuckPerms when a player's zones change, and for everyone when the phase or stage does, so a change applies without a relog.
- Test servers install LuckPerms' plugin, pinned as `luckperms-plugin`, only for A145.

## Consequences

- The spec's line "LuckPerms needs no declaration" changes: it is an optional dependency now, for contexts only. Permission checks still go through Bukkit, so any permissions plugin works as before.
