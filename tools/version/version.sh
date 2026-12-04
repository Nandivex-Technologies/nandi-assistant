#!/usr/bin/env bash
# The app's version lives in android/version.properties and its notes in android/release-notes.txt.
#   version.sh check <base-ref>   a pull request that changes the app must raise the version and write new notes
#   version.sh tag                on main: tag a version that has not been released yet, and print "tag=vX.Y.Z"
set -euo pipefail

PROPERTIES=android/version.properties
NOTES=android/release-notes.txt
# What ends up in the APK. Tests and the notes alone do not need a release.
APP=(android ':!android/app/src/test' ':!android/app/src/androidTest' ":!$NOTES")

fail() { echo "::error::$1" >&2; exit 1; }
value() { sed -n "s/^$1=//p" "$PROPERTIES" | tr -d '[:space:]'; }
# 1.2.3 becomes 10203, the same rule as the app's version code.
number() { local a b c; IFS=. read -r a b c <<< "$1"; echo $((10#$a * 10000 + 10#$b * 100 + 10#$c)); }
valid() { [[ $1 =~ ^[0-9]+\.[0-9]{1,2}\.[0-9]{1,2}$ ]]; }
latest() { git tag -l 'v[0-9]*.[0-9]*.[0-9]*' --sort=-version:refname | head -1; }

VERSION=$(value versionName)
MIN=$(value minVersion)
valid "$VERSION" || fail "versionName in $PROPERTIES must look like 1.2.3 (minor and patch below 100), not '$VERSION'."
if [ -n "$MIN" ]; then
  valid "$MIN" && [ "$(number "$MIN")" -le "$(number "$VERSION")" ] || fail "minVersion must be empty or a version up to $VERSION."
fi
grep -q '[^[:space:]]' "$NOTES" || fail "$NOTES is empty. Write what is new in $VERSION."

higher_than_latest() {
  local last
  last=$(latest)
  [ -z "$last" ] || [ "$(number "$VERSION")" -gt "$(number "${last#v}")" ] ||
    fail "The app changed, so raise versionName in $PROPERTIES above ${last#v} (it is $VERSION)."
}

case "${1:-}" in
  check)
    BASE=${2:?base ref}
    if git diff --quiet "$BASE...HEAD" -- "${APP[@]}"; then
      echo "The app is unchanged, so no new version is needed."
      exit 0
    fi
    higher_than_latest
    ! git diff --quiet "$BASE...HEAD" -- "$NOTES" || fail "Write what is new in $VERSION in $NOTES."
    echo "Merging this releases $VERSION."
    ;;
  tag)
    TAG="v$VERSION"
    if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
      # A second run on the tagged commit starts its release again, in case the first start failed.
      if [ "$(git rev-parse "$TAG^{commit}")" = "$(git rev-parse HEAD)" ]; then echo "tag=$TAG"; exit 0; fi
      git diff --quiet "$TAG" HEAD -- "${APP[@]}" || fail "The app changed after $TAG but the version was not raised, so nothing was released."
      echo "$VERSION is already released." >&2
      exit 0
    fi
    higher_than_latest
    MESSAGE=$(cat "$NOTES")
    [ -z "$MIN" ] || MESSAGE+=$'\n'"min-version: $MIN"
    git tag -a "$TAG" --cleanup=whitespace -m "$MESSAGE"
    git push -q origin "refs/tags/$TAG"
    echo "tag=$TAG"
    ;;
  *) fail "Use: version.sh check <base-ref> | tag" ;;
esac
