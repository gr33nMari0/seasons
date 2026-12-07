#!/usr/bin/env bash
# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
# Posts a release to #releases on the Seasons Discord through a webhook, with its CHANGELOG.md
# section (.github/workflows/release.yml). Pings are kept for feature releases: a version ending in
# .0 (1.9.0, 2.0.0) pings the Release Pings role, a fix (1.9.1) is posted quietly, and a pre-release
# (with a hyphen) isn't posted at all. Without DISCORD_RELEASES_WEBHOOK it does nothing, so forks
# release as before. DISCORD_RELEASE_ROLE is the role's id; without it nothing is pinged.
# Usage: .github/scripts/discord-release.sh <version> [--dry-run]
set -euo pipefail
export LC_ALL=C.UTF-8

version=$1
dry=${2:-}
repo=https://github.com/gr33nMari0/seasons
site=https://seasonsmc.petepeterepeat.com
icon=https://raw.githubusercontent.com/gr33nMari0/seasons/main/docs/images/icon.png

if [[ $version == *-* ]]; then
  echo "$version is a pre-release: not posted"
  exit 0
fi
if [ -z "${DISCORD_RELEASES_WEBHOOK:-}" ] && [ "$dry" != --dry-run ]; then
  echo "No DISCORD_RELEASES_WEBHOOK: not posted"
  exit 0
fi

# The version's section of the changelog, with its headings and bullets in Discord's Markdown.
notes=$(awk -v head="## [$version]" 'index($0, head) == 1 { found = 1; next } found && /^## \[/ { exit } found' CHANGELOG.md |
  sed -e 's/^### \(.*\)$/**\1**/' -e 's/^- /• /')
if [ -z "$notes" ]; then
  echo "CHANGELOG.md has no section for $version" >&2
  exit 1
fi
links="**[Release notes and downloads]($repo/releases/tag/v$version)** · [Hangar](https://hangar.papermc.io/gr33nMari0/SeasonsMC) · [Modrinth](https://modrinth.com/project/seasonsmc) · [Upgrading]($site/docs/start/upgrading/)"
# An embed's description holds 4096 characters.
room=$((4000 - ${#links}))
if [ ${#notes} -gt $room ]; then
  notes="${notes:0:$room}"
  notes="${notes% *} …"
fi

content=''
roles='[]'
if [[ $version == *.0 ]] && [ -n "${DISCORD_RELEASE_ROLE:-}" ]; then
  content="<@&$DISCORD_RELEASE_ROLE> Seasons $version is out."
  roles="[\"$DISCORD_RELEASE_ROLE\"]"
fi

payload=$(jq -n \
  --arg content "$content" \
  --argjson roles "$roles" \
  --arg title "Seasons $version" \
  --arg url "$repo/releases/tag/v$version" \
  --arg description "$notes"$'\n\n'"$links" \
  --arg icon "$icon" \
  --arg site "$site" \
  --arg time "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
  '{
    username: "Seasons",
    avatar_url: $icon,
    content: $content,
    allowed_mentions: { parse: [], roles: $roles },
    embeds: [{
      title: $title, url: $url, description: $description, color: 15119394, timestamp: $time,
      author: { name: "Seasons", icon_url: $icon, url: $site },
      footer: { text: "Seasons · seasonsmc.petepeterepeat.com", icon_url: $icon }
    }]
  }')

if [ "$dry" = --dry-run ]; then
  echo "$payload"
  exit 0
fi
curl --fail-with-body -sS -H 'Content-Type: application/json' --data-binary "$payload" "$DISCORD_RELEASES_WEBHOOK?wait=true" > /dev/null
echo "Posted $version to Discord${content:+, with a ping}"
