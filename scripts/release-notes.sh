#!/usr/bin/env sh
# Prints the CHANGELOG section for one version, without the heading itself.
set -eu

version="${1:?usage: release-notes.sh <versionName>}"

awk -v ver="$version" '
  $0 ~ "^## \\[" ver "\\]" { found = 1; next }
  found && /^## \[/ { exit }
  found { print }
' CHANGELOG.md
