#!/usr/bin/env bash
set -euo pipefail

# Clones ONLY official upstream LadybirdBrowser/ladybird (no third-party Android ports).
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
DEST="${1:-${PROJECT_DIR}/third_party/ladybird}"
REF="${2:-${LADYBIRD_REF:-master}}"
REPO_URL="https://github.com/LadybirdBrowser/ladybird.git"

if [ -d "${DEST}/.git" ]; then
  echo "Updating existing upstream Ladybird checkout at ${DEST} -> ${REF}"
  git -C "${DEST}" fetch --depth 1 origin "${REF}"
  git -C "${DEST}" checkout --detach FETCH_HEAD
else
  mkdir -p "$(dirname "${DEST}")"
  echo "Cloning ${REPO_URL} (ref: ${REF}) into ${DEST}"
  git clone --depth 1 --branch "${REF}" "${REPO_URL}" "${DEST}" || {
    git clone --depth 1 "${REPO_URL}" "${DEST}"
    git -C "${DEST}" fetch --depth 1 origin "${REF}"
    git -C "${DEST}" checkout --detach FETCH_HEAD
  }
fi

COMMIT="$(git -C "${DEST}" rev-parse HEAD)"
echo "${COMMIT}" > "${PROJECT_DIR}/third_party/.ladybird-commit"
echo "Upstream Ladybird ready at commit ${COMMIT}"
