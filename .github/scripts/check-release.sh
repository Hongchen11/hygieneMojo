#!/usr/bin/env bash
# finds everything that would make a release fail or go wrong, before anything is published.
# a version on maven central can't be changed or deleted
#   check-release.sh <version>
set -euo pipefail

version=$1
problems=0
problem() { echo "::error::$1"; problems=$((problems + 1)); }

if ! [[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  problem "\"$version\" is not a version such as 0.8.0"
  exit 1
fi

pom() { python3 -c "
import xml.etree.ElementTree as e
print(e.parse('pom.xml').getroot().find('{http://maven.apache.org/POM/4.0.0}$1').text)"; }

[ "$GITHUB_REF" = refs/heads/main ] || problem "Start the release from main, not from $GITHUB_REF"

[ "$(pom version)" = "$version" ] || problem "pom.xml has the version $(pom version), not $version"

[ "$(sed -n '/^  version:/,/default:/s/.*default: //p' action.yml)" = "$version" ] ||
  problem "The default version in action.yml is not $version"

grep -qE "^## \[${version//./\\.}\] - [0-9]{4}-[0-9]{2}-[0-9]{2}$" CHANGELOG.md ||
  problem "CHANGELOG.md has no section \"## [$version] - <date>\""

left=$(find changelog.d -type f ! -name README.md)
[ -z "$left" ] || problem "These entries aren't in CHANGELOG.md yet: ${left//$'\n'/, }"

passed=$(gh api -X GET "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/check-runs" -f check_name='CI passed' \
  --jq 'any(.check_runs[]; .conclusion == "success")')
[ "$passed" = true ] || problem "CI hasn't passed for $GITHUB_SHA"

! gh api "repos/$GITHUB_REPOSITORY/git/ref/tags/v$version" > /dev/null 2>&1 || problem "The tag v$version already exists"

artifact=$(pom groupId | tr . /)/$(pom artifactId)
status=$(curl -s -o /dev/null -w '%{http_code}' --retry 3 \
  "https://repo.maven.apache.org/maven2/$artifact/$version/$(pom artifactId)-$version.pom")
[ "$status" = 404 ] || problem "Maven Central answered $status for $version, expected 404 for a new version"

[ "$problems" = 0 ] || exit 1
echo "$version can be released"
