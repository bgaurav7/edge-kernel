#!/usr/bin/env bash
# Tests for check-clean-resolve.sh. Uses stub gradlew and swift, so no network, Xcode or Android SDK needed.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CHECK="${SCRIPT_DIR}/check-clean-resolve.sh"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

fail=0
pass_count=0

# stub <name> <exit code> <output line...>: a fake gradlew that prints the lines and exits.
stub() {
  local name="$1" code="$2"
  shift 2
  local path="${TMP}/${name}"
  { printf '#!/usr/bin/env bash\n'; printf 'cat <<"OUT"\n%s\nOUT\n' "$(printf '%s\n' "$@")"; printf 'exit %s\n' "$code"; } >"$path"
  chmod +x "$path"
  printf '%s' "$path"
}

settings_ok="${TMP}/settings-ok.kts"
printf 'repositories { google()\n mavenCentral() }\n' >"$settings_ok"
settings_local="${TMP}/settings-local.kts"
printf 'repositories { mavenLocal()\n google() }\n' >"$settings_local"

central="$(stub central 0 \
  '+--- io.github.bgaurav7.edgekernel:edge-kernel-core:0.1.0' \
  '+--- io.github.bgaurav7.edgekernel:edge-kernel-ai:0.1.0')"
included="$(stub included 0 \
  '+--- io.github.bgaurav7.edgekernel:edge-kernel-core:0.1.0 -> project :edge-kernel-core-build:EdgeKernelCore')"
broken="$(stub broken 1 'Could not find io.github.bgaurav7.edgekernel:edge-kernel-core:0.9.9.')"
unresolved="$(stub unresolved 0 \
  '+--- io.github.bgaurav7.edgekernel:edge-kernel-core:0.9.9 FAILED')"
nocore="$(stub nocore 0 '+--- androidx.core:core-ktx:1.17.0')"

# expect <pass|fail> <description> <env assignments...> -- (runs the check with them)
expect() {
  local want="$1" desc="$2"
  shift 2
  local rc=0
  env -u EDGEKERNEL_CORE_PATH "$@" bash "$CHECK" "${PLATFORM:-android}" >"${TMP}/out.log" 2>&1 || rc=$?
  if { [[ "$want" == pass ]] && [[ $rc -eq 0 ]]; } || { [[ "$want" == fail ]] && [[ $rc -ne 0 ]]; }; then
    pass_count=$((pass_count + 1))
  else
    printf 'FAIL: %s (wanted %s, exit %s)\n' "$desc" "$want" "$rc"
    sed 's/^/  | /' "${TMP}/out.log"
    fail=1
  fi
}

expect pass "resolves from Maven Central" GRADLEW="$central" SETTINGS_FILE="$settings_ok"
expect fail "an included build satisfies the dependency" GRADLEW="$included" SETTINGS_FILE="$settings_ok"
expect fail "the version does not exist" GRADLEW="$broken" SETTINGS_FILE="$settings_ok"
expect fail "dependency printed FAILED but Gradle exited 0" GRADLEW="$unresolved" SETTINGS_FILE="$settings_ok"
expect fail "no edge-kernel module in the graph" GRADLEW="$nocore" SETTINGS_FILE="$settings_ok"
expect fail "settings read mavenLocal" GRADLEW="$central" SETTINGS_FILE="$settings_local"
expect fail "override env var is set" GRADLEW="$central" SETTINGS_FILE="$settings_ok" EDGEKERNEL_CORE_PATH=/tmp/core

# iOS: a stub swift prints the dependency tree that `show-dependencies --format json` gives.
pbx_ok="${TMP}/ok.pbxproj"
printf 'relativePath = EdgeKernel;\n' >"$pbx_ok"
pbx_local="${TMP}/local.pbxproj"
printf 'relativePath = ../../../edge-kernel-core/platforms/ios/EdgeKernelCore;\n' >"$pbx_local"
sw_release="$(stub sw_release 0 '"url": "https://github.com/bgaurav7/edge-kernel-core",' '"version": "0.1.0",')"
sw_path="$(stub sw_path 0 '"url": "/work/edge-kernel-core/platforms/ios/EdgeKernelCore",' '"version": "unspecified",')"
sw_broken="$(stub sw_broken 1 'error: no versions match')"

PLATFORM=ios
expect pass "iOS: core comes from the release" SWIFT="$sw_release" PBXPROJ="$pbx_ok"
expect fail "iOS: core resolved from a local path" SWIFT="$sw_path" PBXPROJ="$pbx_ok"
expect fail "iOS: resolution fails" SWIFT="$sw_broken" PBXPROJ="$pbx_ok"
expect fail "iOS: sample project points at a local core" SWIFT="$sw_release" PBXPROJ="$pbx_local"
expect fail "iOS: override env var is set" SWIFT="$sw_release" PBXPROJ="$pbx_ok" EDGEKERNEL_CORE_PATH=/tmp/core

if [[ $fail -ne 0 ]]; then
  exit 1
fi
printf 'check-clean-resolve: %s cases passed\n' "$pass_count"
