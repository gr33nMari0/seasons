---
title: Beside WorldGuard and CoreProtect
description: What to set in WorldGuard and CoreProtect so they and Seasons get along, and why a rollback in the Hall can double items.
art: shield
audience: admins
sidebar:
  order: 11
---

Seasons protects the Hall and the old world itself, and needs nothing from either plugin. Each needs one habit beside Seasons. `/season setup check` names any it finds installed.

## WorldGuard

Seasons stops anything it must in the Hall, whatever a region says. A region that stops movement can stop Seasons' own teleports, though: `/hof`, links and the way home.

- Leave the Hall out of your regions, or
- give the region over the Hall `passthrough allow`, and allow `entry`, `exit` and teleports there:

```text
/rg flag hall passthrough allow
/rg flag hall entry allow
/rg flag hall exit allow
```

Old-world zones work the same beside a region over the same land: whichever stops something first, it stays stopped.

## CoreProtect

**Never roll back inside the Hall.** Seasons moves things in the Hall itself: it moves cells' contents, clears cells and archives players. A rollback over the Hall can bring back blocks Seasons moved, and in older galleries, whose chests hold real items, it can bring items back too, so they would be in two places at once.

Roll back around the Hall instead, with a radius that stops short of it, or exclude it:

```text
/co rollback u:Griefer t:2h r:30
```

If someone did grief inside the Hall, ask Seasons instead: `/hof cell clear undo` and `/hof undo` put back what Seasons last changed, and `/hof hall check` finds anything wrong.

CoreProtect has no build for this game version yet; this applies once it does.
