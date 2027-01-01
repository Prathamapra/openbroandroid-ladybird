#!/usr/bin/env bash
set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage: ./scripts/release.sh <patch|minor|major|prerelease|X.Y.Z[-prerelease]> [prerelease_id]"
  exit 1
fi

INPUT="$1"
PREID="${2:-beta}"

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "Error: must be run inside a git repository."
  exit 1
fi

if [ -n "$(git status --porcelain)" ]; then
  echo "Error: working tree has uncommitted changes. Commit or stash them first."
  exit 1
fi

CORE_CARGO="crates/openbro-core/Cargo.toml"
ANDROID_GRADLE="android/app/build.gradle.kts"

CURRENT_VERSION=$(awk '
  /^\[package\]/ { in_pkg=1; next }
  /^\[/ { in_pkg=0 }
  in_pkg && /^version[[:space:]]*=/ {
    gsub(/.*"/, ""); gsub(/".*/, ""); print; exit
  }
' "$CORE_CARGO")

if [ -z "$CURRENT_VERSION" ]; then
  echo "Error: could not read current version from $CORE_CARGO."
  exit 1
fi

SEMVER_RE='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*)?(\+[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*)?$'

if ! [[ "$CURRENT_VERSION" =~ $SEMVER_RE ]]; then
  echo "Error: current version '$CURRENT_VERSION' in $CORE_CARGO is not valid SemVer."
  exit 1
fi

BASE="${CURRENT_VERSION%%-*}"
BASE="${BASE%%+*}"
IFS='.' read -r MAJOR MINOR PATCH <<< "$BASE"
PRE=""
if [[ "$CURRENT_VERSION" == *-* ]]; then
  PRE="${CURRENT_VERSION#*-}"
  PRE="${PRE%%+*}"
fi

case "$INPUT" in
  major)
    VERSION="$((MAJOR + 1)).0.0"
    ;;
  minor)
    VERSION="${MAJOR}.$((MINOR + 1)).0"
    ;;
  patch)
    if [ -n "$PRE" ]; then
      VERSION="${MAJOR}.${MINOR}.${PATCH}"
    else
      VERSION="${MAJOR}.${MINOR}.$((PATCH + 1))"
    fi
    ;;
  prerelease)
    if [[ "$PRE" == "${PREID}."* ]]; then
      NUM="${PRE##*.}"
      if [[ "$NUM" =~ ^[0-9]+$ ]]; then
        VERSION="${MAJOR}.${MINOR}.${PATCH}-${PREID}.$((NUM + 1))"
      else
        VERSION="${MAJOR}.${MINOR}.${PATCH}-${PREID}.1"
      fi
    else
      VERSION="${MAJOR}.${MINOR}.$((PATCH + 1))-${PREID}.1"
    fi
    ;;
  *)
    CLEAN="${INPUT#v}"
    if ! [[ "$CLEAN" =~ $SEMVER_RE ]]; then
      echo "Error: '${INPUT}' is not a valid SemVer version (example: 1.0.0 or 1.1.0-beta.1)."
      exit 1
    fi
    VERSION="$CLEAN"
    ;;
esac

TAG="v${VERSION}"
TODAY=$(date -u +%Y-%m-%d)

awk -v ver="$VERSION" '
  /^\[package\]/ { in_pkg=1; print; next }
  /^\[/ { in_pkg=0; print; next }
  in_pkg && !done && /^version[[:space:]]*=/ {
    sub(/"[^"]+"/, "\"" ver "\"")
    done=1
  }
  { print }
' "$CORE_CARGO" > "${CORE_CARGO}.tmp" && mv "${CORE_CARGO}.tmp" "$CORE_CARGO"

awk -v ver="$VERSION" '
  /versionCode[[:space:]]*=[[:space:]]*[0-9]+/ {
    match($0, /[0-9]+/)
    code = substr($0, RSTART, RLENGTH) + 1
    $0 = substr($0, 1, RSTART - 1) code substr($0, RSTART + RLENGTH)
  }
  /versionName[[:space:]]*=/ {
    if (match($0, /"[^"]+"[[:space:]]*$/)) {
      $0 = substr($0, 1, RSTART) ver substr($0, RSTART + RLENGTH - 1)
    }
  }
  { print }
' "$ANDROID_GRADLE" > "${ANDROID_GRADLE}.tmp" && mv "${ANDROID_GRADLE}.tmp" "$ANDROID_GRADLE"

PREV_TAG=$(git describe --tags --abbrev=0 --match "v[0-9]*" 2>/dev/null || true)
if [ -n "$PREV_TAG" ]; then
  COMMITS=$(git log "${PREV_TAG}..HEAD" --no-merges --pretty=format:"- %s (%h)" | grep -v '\[skip ci\]' || true)
else
  COMMITS=$(git log --no-merges --pretty=format:"- %s (%h)" | grep -v '\[skip ci\]' || true)
fi
if [ -z "$COMMITS" ]; then
  COMMITS="- Maintenance and release update"
fi

ENTRY=$(printf "## [%s] - %s\n\n%s\n" "$VERSION" "$TODAY" "$COMMITS")
if [ -f "CHANGELOG.md" ]; then
  if ! grep -q "^## \[${VERSION}\]" CHANGELOG.md; then
    awk -v entry="$ENTRY" '
      !inserted && /^## \[/ {
        print entry
        print ""
        inserted=1
      }
      { print }
      END {
        if (!inserted) {
          print ""
          print entry
        }
      }
    ' CHANGELOG.md > CHANGELOG.md.tmp && mv CHANGELOG.md.tmp CHANGELOG.md
  fi
else
  printf "# Changelog\n\n%s\n" "$ENTRY" > CHANGELOG.md
fi

git add "$CORE_CARGO" "$ANDROID_GRADLE" CHANGELOG.md
git commit -m "chore(release): ${TAG} [skip ci]"
git tag -a "${TAG}" -m "openbro ${TAG}"

echo "Created Android release commit and tag ${TAG}."
echo "Push with: git push origin main --tags"
