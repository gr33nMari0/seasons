# 12. Accessibility checks for the dashboard in the scenarios

Date: 2026-11-28 · Status: accepted

## Context

ADR 0010 runs axe on every page of the public site. The Seasons Web dashboard is drawn by script against a live server, so the site's tests can't reach it. The M10 layout work (`docs/plans/m10-rich-dashboard.md`) makes the dashboard denser (charts, tooltips, named sizes), and it should be held to the same standard as the site.

## Decision

Add **`@axe-core/playwright`** 4.14.0 (MPL-2.0), the same version the site uses, to the scenario bots (`testkit/bots`), pinned exactly. The dashboard scenarios run it in both themes and fail on any serious or critical violation, leaving out the framed map, which is BlueMap's page.

## Consequences

- Nothing ships: it runs only in the scenario suite.
- One more package for the bots' `npm ci`; it's already in the site's lockfile, so nothing new is trusted.
