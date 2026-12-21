#!/usr/bin/env bash
# Prints the CHANGELOG.md section for a version, e.g. "0.7.0".
# Used by .github/workflows/release.yml to fill the GitHub release body.
set -euo pipefail

version="${1:?usage: release-notes.sh <version>}"
awk -v heading="## [$version]" '
  index($0, heading) == 1 { found = 1; next }
  found && /^## \[/ { exit }
  found { print }
' CHANGELOG.md | sed -e '1{/^$/d;}' -e '${/^$/d;}'
