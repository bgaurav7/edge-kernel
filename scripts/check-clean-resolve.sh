#!/usr/bin/env bash
# Check that the SDK resolves edge-kernel-core the way users do: from Maven Central, with an
# empty Gradle home and no local override. Fails if anything resolves from a local path.
#
# Android only. The iOS check (fresh SwiftPM cache, release zips) is not implemented yet and
# is reported as NOT RUN.
#
# Env (for tests): GRADLEW, SETTINGS_FILE.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${ROOT}/platforms/android"
GRADLEW="${GRADLEW:-${ANDROID_DIR}/gradlew}"
SETTINGS_FILE="${SETTINGS_FILE:-${ANDROID_DIR}/settings.gradle.kts}"

die() {
  printf 'check-clean-resolve: FAIL: %s\n' "$*" >&2
  exit 1
}

# 1. No local override is active.
if [[ -n "${EDGEKERNEL_CORE_PATH:-}" ]]; then
  die "EDGEKERNEL_CORE_PATH is set; unset it to test what users get"
fi

# 2. The build never reads mavenLocal.
if grep -q 'mavenLocal' "$SETTINGS_FILE"; then
  die "${SETTINGS_FILE} uses mavenLocal"
fi

# 3. Resolve with an empty Gradle home, so nothing comes from a cache.
gradle_home="$(mktemp -d)"
trap 'rm -rf "$gradle_home"' EXIT
log="${gradle_home}/resolve.log"

set +e
(cd "$ANDROID_DIR" && GRADLE_USER_HOME="$gradle_home" "$GRADLEW" --console=plain \
  :EdgeKernel:dependencies --configuration debugRuntimeClasspath) >"$log" 2>&1
rc=$?
set -e

if [[ $rc -ne 0 ]]; then
  tail -20 "$log" >&2
  die "Gradle could not resolve the dependencies (exit ${rc})"
fi

# `dependencies` exits 0 even when a module cannot be resolved; it prints FAILED instead.
if grep -q 'FAILED' "$log"; then
  grep 'FAILED' "$log" >&2
  die "a dependency did not resolve"
fi

# 4. Core came from a repository, not from an included build.
if grep -q 'edge-kernel-core:.*-> project' "$log" || grep -q 'project :edge-kernel-core-build' "$log"; then
  die "core resolved from an included build"
fi
if ! grep -q 'io.github.bgaurav7.edgekernel:edge-kernel-' "$log"; then
  die "no edge-kernel module in the dependency graph"
fi

printf 'check-clean-resolve: Android OK (empty Gradle home, no override)\n'
printf 'check-clean-resolve: iOS NOT RUN (check not implemented yet)\n'
