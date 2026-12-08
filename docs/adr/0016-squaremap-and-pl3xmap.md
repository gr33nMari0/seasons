# 16. squaremap and Pl3xMap behind the map seam

Date: 2026-12-08 · Status: accepted

## Context

M15 puts Seasons' markers on the map plugins servers run besides BlueMap. A spike on 2026-12-08 checked each for a Paper build on Minecraft 26.3 and an API: squaremap (1.4.4, MIT, API on Maven Central) and Pl3xMap (26.3-557, MIT, API published only through Modrinth's Maven) have both; Dynmap has no Paper build for any 26.x drop, so it waits for a later release, as the plan says.

## Decision

- `xyz.jpenilla:squaremap-api` 1.4.4 and `maven.modrinth:pl3xmap` 26.3-557 (without its transitive dependencies) are `compileOnly` in `integrations` and the Paper adapter. Modrinth's Maven is an exclusive repository for the `maven.modrinth` group only.
- Each map has a `MapPublisher` in `integrations/<map>/`, shaped as `BlueMapPublisher`: one thread, the latest model only, everything escaped. The adapter's `PaperMaps` publishes to every supported map installed (decision 3), each behind a nested class.
- Test servers install each pinned plugin (`squaremap-plugin`, `pl3xmap-plugin`) only for the scenarios that ask for them.

## Consequences

- A map plugin update is a version bump. The season picker's 3D addon stays BlueMap's; on these maps the picker shows as markers and the dashboard's own picker map does the rest.
- Dynmap is re-checked at every drop (M17's drop check).
