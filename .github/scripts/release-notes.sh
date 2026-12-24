#!/usr/bin/env bash
# prints the section of one version from CHANGELOG.md, with links that also work on the release page
#   release-notes.sh <version>
set -euo pipefail

version=$1
files=https://github.com/${GITHUB_REPOSITORY:?}/blob/v$version

notes=$(awk -v heading="## [$version] " '
  /^## \[/ { inside = index($0, heading) == 1; next }
  inside' CHANGELOG.md | sed -E "s#\]\(([A-Za-z_.-]+\.(md|xml|asc)|LICENSE)#](${files}/\1#g")

# without the empty lines around it
notes=$(sed -e '/./,$!d' <<< "$notes")
if [ -z "$notes" ]; then
  echo "CHANGELOG.md has no section for $version" >&2
  exit 1
fi
echo "$notes"
