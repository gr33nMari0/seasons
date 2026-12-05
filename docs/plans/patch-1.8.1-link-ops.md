# 1.8.1: ops pass any link's `when`, and dependencies brought up to date (patch plan)

Status: **built**, released as 1.8.1. An ASAP patch, before M12. Pillars: 1 (effortless operation).

## The problem

`LinkService.refused` checks two things in turn:
1. who may take a link: everyone, ops or a permission;
2. its `when`: `always`, `after-homecoming`, a stage, or players of a season.

The second check applies to everyone. So an op is refused a link set to `after-homecoming` before Homecoming, though `access: op` would let them through. Admins can't walk their own links to test them, and builders can't use the hub's links to get to work.

## The fix

- **New setting `hof.links.opsSkipWhen`, default `true`.** Ops, and holders of a new node `seasons.link.anytime` (default op), take any link whatever its `when`. The node lets a LuckPerms group of builders do the same without op.
- **Per link, `/hof link when <link> … --strict`** makes even ops wait, for a link that must stay shut, such as one whose landing isn't built yet. It's kept in `links.yml` as `strict: true`.
- **Unchanged:** a link into land locked for that player is still refused unless they hold `seasons.zone.bypass`. That's the zone's rule, not the link's.
- **The refusal says which rule refused** ("not yet: after Homecoming", "locked land"), so an op knows which to change.
- **The editor's Test button** sends the admin along, and now says when only their op status let them through: "Players can't take this until Homecoming".
- **`/hof link info` and the editor** show "ops any time" or "strict".

## Dependencies: every Dependabot PR resolved

The patch also clears the open Dependabot PRs, so 1.8.1 starts the next milestone from a clean slate. As of 2026-12-05:

| PR | Bump | Kind |
| --- | --- | --- |
| #62 | `com.google.errorprone:error_prone_core` 2.52.0 → 2.53.0 | Build: static analysis |
| #63 | Gradle wrapper 9.9.1 → 9.9.3 | Build |
| #64 | `com.diffplug.spotless` 8.11.0 → 8.12.0 | Build: formatting |
| #65 | `org.mockbukkit.mockbukkit:mockbukkit-v26.3` 4.120.0 → 4.126.1 | Tests |

- **One branch.** Apply all four on the patch's branch, together with anything Dependabot opens before the patch ships. Each goes in its own commit with the PR number. The wrapper is regenerated with `./gradlew wrapper --gradle-version 9.9.3`, which updates the checksum, not just a hand edit.
- **Fix what breaks.**
  - New Error Prone checks: fix the code, or suppress with a comment saying why.
  - Spotless's formatting: apply it in a commit of its own.
  - MockBukkit API changes in the tests.
- **Run everything:** the full build and the full scenario suite, before pushing.
- **Close the PRs.** Once the patch merges, close each Dependabot PR with a comment linking the patch PR. Dependabot sees the version already on `main` and closes them itself; anything it doesn't, close by hand.
- **Record it.** No new dependency is added, so no ADR is needed. Bumps are listed under "Dependencies" in the CHANGELOG.
- **Dependabot alerts are disabled for this repository** (the API answers "Dependabot alerts are disabled"), so there are no alerts to resolve. The owner may want to turn on alerts and security updates in the repository's Security settings. Once on, any open alert is resolved in this patch too, and a CI job can fail when one is left open.

## Tests

- **Unit, `LinkServiceTest`:**
  - an op passes `after-homecoming`, `stage` and `played` before they hold;
  - a player doesn't;
  - `--strict` stops the op;
  - `opsSkipWhen: false` stops the op;
  - a non-op with `seasons.link.anytime` passes;
  - locked land still refuses all of them without `seasons.zone.bypass`.
- **Scenario A104:** the same, in game, through a link sign and a pressure plate.

## Docs and spec

- **Spec, Links,** "Who may take a link, and when": add "Ops, and holders of `seasons.link.anytime`, take any link whatever its `when`, unless the link is `--strict` (`hof.links.opsSkipWhen`)". Add a decision-log line.
- **The Links page:** the rule, `--strict`, and the new node.
- **`since.json`:** `seasons.link.anytime`.
- **Generated references:** commands, permissions and config.
- **CHANGELOG** for 1.8.1, with the dependency bumps.
