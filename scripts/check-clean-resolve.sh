#!/usr/bin/env bash
# Check that the SDK resolves edge-kernel-core the way users do, with empty caches and no local
# override: Android from Maven Central, iOS from the GitHub release. Fails if anything resolves
# from a local path.
#
# Usage: check-clean-resolve.sh [android|ios]   (default: android; iOS needs macOS)
#
# Env (for tests): GRADLEW, SETTINGS_FILE, SWIFT, PBXPROJ.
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

platform="${1:-android}"
[[ "$platform" == android || "$platform" == ios ]] || die "unknown platform: ${platform}"

# 1. No local override is active.
if [[ -n "${EDGEKERNEL_CORE_PATH:-}" ]]; then
  die "EDGEKERNEL_CORE_PATH is set; unset it to test what users get"
fi

if [[ "$platform" == ios ]]; then
  PBXPROJ="${PBXPROJ:-${ROOT}/platforms/ios/EdgeKernelSample.xcodeproj/project.pbxproj}"
  if grep -q 'relativePath = .*edge-kernel-core' "$PBXPROJ"; then
    die "${PBXPROJ} points at a local core"
  fi
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  swiftpm=("${SWIFT:-swift}" package --package-path "${ROOT}/platforms/ios/EdgeKernel"
    --scratch-path "${tmp}/scratch" --cache-path "${tmp}/cache")
  # resolve downloads the release zips and checks their checksums.
  "${swiftpm[@]}" resolve >"${tmp}/resolve.log" 2>&1 || { tail -20 "${tmp}/resolve.log" >&2; die "SwiftPM could not resolve"; }
  "${swiftpm[@]}" show-dependencies --format json >"${tmp}/deps.json" 2>"${tmp}/deps.err" || { cat "${tmp}/deps.err" >&2; die "could not list dependencies"; }
  grep -q '"url": "https://github.com/bgaurav7/edge-kernel-core"' "${tmp}/deps.json" || die "core did not come from the GitHub release"
  printf 'check-clean-resolve: iOS OK (empty SwiftPM cache, no override)\n'
  exit 0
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
printf 'check-clean-resolve: iOS not checked here (run with: ios)\n'
