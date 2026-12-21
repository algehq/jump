#!/usr/bin/env bash
# Reads and validates the Jump version fields from the app sources.
#
#   .github/version.sh name           print versionName from app/build.gradle
#   .github/version.sh code           print versionCode from app/build.gradle
#   .github/version.sh const          print JumpApp.VERSION
#   .github/version.sh check [x.y.z]  verify all sources + CHANGELOG agree
set -euo pipefail

cd "$(dirname "$0")/.."

app_version() {
  awk -F'"' '/^[[:space:]]*versionName[[:space:]]/ { print $2; exit }' app/build.gradle
}

version_code() {
  awk '/^[[:space:]]*versionCode[[:space:]]/ { print $2; exit }' app/build.gradle
}

java_version() {
  awk -F'"' '/public static final String VERSION =/ { print $2; exit }' \
    app/src/main/java/dev/alge/jump/JumpApp.java
}

cmd="${1:-}"
case "$cmd" in
  name) app_version ;;
  code) version_code ;;
  const) java_version ;;
  check)
    expected="${2:-}"
    name="$(app_version)"
    code="$(version_code)"
    const="$(java_version)"
    if [ -z "$name" ] || ! [[ "$name" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
      echo "::error::app/build.gradle versionName is missing or not X.Y.Z ('$name')"
      exit 1
    fi
    if ! [[ "$code" =~ ^[0-9]+$ ]]; then
      echo "::error::app/build.gradle versionCode is missing or not a number ('$code')"
      exit 1
    fi
    if [ "$const" != "$name" ]; then
      echo "::error::JumpApp.VERSION ('$const') does not match app/build.gradle versionName ('$name')"
      exit 1
    fi
    if [ -n "$expected" ] && [ "$name" != "$expected" ]; then
      echo "::error::Tag is v$expected but app/build.gradle versionName is $name"
      exit 1
    fi
    notes="$(bash .github/release-notes.sh "$name" | tr -d '[:space:]')"
    if [ -z "$notes" ]; then
      echo "::error::CHANGELOG.md has no (or an empty) '## [$name]' section"
      exit 1
    fi
    echo "Version $name (versionCode $code) matches app/build.gradle, JumpApp.VERSION and CHANGELOG.md"
    ;;
  *)
    echo "usage: $0 name|code|const|check [x.y.z]" >&2
    exit 2
    ;;
esac
