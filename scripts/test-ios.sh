#!/usr/bin/env bash
# Run CortexKernel iOS unit tests on Simulator with code coverage and pass/fail summary.
#
# Prereq: cortexkernel-core xcframeworks — cd ../cortexkernel-core && make platform i
#
# Env overrides:
#   IOS_SIMULATOR_NAME — prefer this simulator name (must match xcodebuild destinations)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
CORE_ROOT="${CORE_ROOT:-$(cd "${ROOT}/../cortexkernel-core" 2>/dev/null && pwd || true)}"
PACKAGE_DIR="${ROOT}/platforms/ios/CortexKernel"
SCHEME="CortexKernel"
PREFER_SIM_NAME="${IOS_SIMULATOR_NAME:-}"
RESULT_BUNDLE="${ROOT}/build/test-results/ios/CortexKernel.xcresult"
LOG_DIR="${ROOT}/build/log/test"

# shellcheck source=test-summary.sh
source "${SCRIPT_DIR}/test-summary.sh"

usage() {
  printf '%s\n' "Usage: $(basename "$0")" >&2
  printf '%s\n' "  xcodebuild test with code coverage; prints pass/fail + coverage summary." >&2
  printf '%s\n' "  Prerequisites: cortexkernel-core make platform i" >&2
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

if [[ -z "${CORE_ROOT}" || ! -d "${CORE_ROOT}" ]]; then
  printf '%s\n' "cortexkernel-core not found. Set CORE_ROOT or clone as sibling of cortexkernel." >&2
  exit 1
fi

if ! command -v xcodebuild >/dev/null 2>&1; then
  printf '%s\n' "xcodebuild not found; install Xcode." >&2
  exit 1
fi

xcframeworks="${CORE_ROOT}/platforms/ios/XCFrameworks"
if [[ ! -d "$xcframeworks" ]] || [[ -z "$(find "$xcframeworks" -maxdepth 1 -name '*.xcframework' 2>/dev/null | head -1)" ]]; then
  printf '%s\n' "Missing xcframeworks under ${xcframeworks}" >&2
  printf '%s\n' "Run: cd cortexkernel-core && make platform i" >&2
  exit 1
fi

pick_simulator() {
  local prefer_name="$1"
  local dest_lines line

  dest_lines="$(xcodebuild -scheme "${SCHEME}" -showdestinations 2>/dev/null \
    | grep -F 'platform:iOS Simulator' \
    | grep -v placeholder \
    | grep -v 'error:' \
    | grep -F 'name:iPhone' || true)"

  if [[ -z "$dest_lines" ]]; then
    printf '%s\n' "No iPhone Simulator destinations for scheme ${SCHEME}." >&2
    return 1
  fi

  line=""
  if [[ -n "$prefer_name" ]]; then
    line="$(printf '%s\n' "$dest_lines" | grep -F "name:${prefer_name}" | head -1 || true)"
    if [[ -z "$line" ]]; then
      line="$(printf '%s\n' "$dest_lines" | grep -F "${prefer_name}" | head -1 || true)"
    fi
    if [[ -z "$line" ]]; then
      printf '%s\n' "No destination named '${prefer_name}'; using first iPhone Simulator." >&2
    fi
  fi
  if [[ -z "$line" ]]; then
    line="$(printf '%s\n' "$dest_lines" | head -1)"
  fi

  SIM_UDID="$(printf '%s' "$line" | grep -oE 'id:[0-9A-Fa-f-]{36}' | head -1 | cut -d: -f2)"
  SIM_NAME="$(printf '%s' "$line" | sed -n 's/.*name:\([^,}]*\).*/\1/p' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"

  if [[ -z "$SIM_UDID" ]]; then
    printf '%s\n' "Could not parse simulator id from: ${line}" >&2
    return 1
  fi
}

cd "${PACKAGE_DIR}"
pick_simulator "${PREFER_SIM_NAME}" || exit 1

mkdir -p "$LOG_DIR" "$(dirname "$RESULT_BUNDLE")"
rm -rf "$RESULT_BUNDLE"
_ts="$(date +%Y%m%d_%H%M%S)"
_log="${LOG_DIR}/${_ts}_ios.log"

printf '%s\n' "Running iOS tests on Simulator: ${SIM_NAME} (${SIM_UDID})"

xcrun simctl boot "${SIM_UDID}" 2>/dev/null || true

set +e
xcodebuild test \
  -scheme "${SCHEME}" \
  -destination "platform=iOS Simulator,id=${SIM_UDID}" \
  -enableCodeCoverage YES \
  -resultBundlePath "${RESULT_BUNDLE}" \
  "$@" 2>&1 | tee "$_log"
_xcode_rc="${PIPESTATUS[0]}"
set -e

print_ios_summary "$RESULT_BUNDLE" "$_xcode_rc" "$_log"
exit "$_xcode_rc"
