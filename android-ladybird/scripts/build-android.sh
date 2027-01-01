#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPO_ROOT="$(cd "${PROJECT_DIR}/.." && pwd)"

ENABLE_ENGINE="${ENABLE_LADYBIRD_ENGINE:-false}"
BUILD_CORE="${BUILD_OPENBRO_CORE:-false}"
LADYBIRD_REF="${LADYBIRD_REF:-master}"

if [ "${BUILD_CORE}" = "true" ]; then
  echo "Building optional openbro-core Rust JNI library for arm64-v8a..."
  (cd "${REPO_ROOT}" && cargo ndk -t arm64-v8a --platform 28 -o android-ladybird/app/src/main/jniLibs build --release -p openbro-core)
fi

if [ "${ENABLE_ENGINE}" = "true" ]; then
  "${SCRIPT_DIR}/fetch-ladybird.sh" "${PROJECT_DIR}/third_party/ladybird" "${LADYBIRD_REF}"
fi

cd "${PROJECT_DIR}"
GRADLE_CMD="gradle"
if [ -x "./gradlew" ]; then
  GRADLE_CMD="./gradlew"
fi

"${GRADLE_CMD}" assembleDebug \
  -PenableLadybirdEngine="${ENABLE_ENGINE}" \
  -PladybirdSourceDir="${PROJECT_DIR}/third_party/ladybird" \
  -PladybirdRef="${LADYBIRD_REF}"
