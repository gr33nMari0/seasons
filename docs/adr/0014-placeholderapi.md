# 14. PlaceholderAPI, compiled against and never shipped

Date: 2026-12-08 · Status: accepted

## Context

M15 gives scoreboards, tab lists and chat plugins `%seasons_...%` placeholders: the phase, countdowns, firsts, a player's cell and their numbers. Nearly every such plugin reads placeholders through PlaceholderAPI, whose expansions extend its `PlaceholderExpansion` class. PlaceholderAPI is licensed GPL-3.0; Seasons is PolyForm Noncommercial. The owner decided (M15 plan, decision 5) to link against it the way most closed and source-available plugins do, and to have the licence wording checked alongside the FAQ's.

## Decision

- `me.clip:placeholderapi` 2.12.3 is a `compileOnly` dependency of `integrations` and the Paper adapter, from PlaceholderAPI's own repository (`repo.extendedclip.com`, limited to the `me.clip` group), without its transitive dependencies. Nothing of it is in Seasons' jar; the server's own PlaceholderAPI provides it at run time.
- `integrations/placeholderapi/SeasonsExpansion` is the only class that extends it. The adapter's `PaperReach` loads it behind a nested class, only when the PlaceholderAPI plugin is installed, so a server without it never touches its classes. `paper-plugin.yml` declares PlaceholderAPI as an optional dependency, loaded first, on Seasons' classpath.
- Every answer comes from `core.reach.SeasonPlaceholders`, which is platform-free and reads one snapshot (`SeasonFacts`), so the expansion holds no state and never waits.
- Test servers install PlaceholderAPI's plugin, pinned as `placeholderapi-plugin`, only for the scenario that asks for it (ADR 0004's `@plugins`).

## Consequences

- A PlaceholderAPI update is a version bump; A144 fails if the expansion no longer registers.
- If the licence check finds a problem, the expansion can move to a separate add-on jar under PlaceholderAPI's licence with no change to the core: it is one class over a platform-free interface.
