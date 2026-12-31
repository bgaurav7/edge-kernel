#!/usr/bin/env bash
# Run EdgeKernel iOS unit tests on Simulator with code coverage and pass/fail summary.
#
# Core comes from its GitHub release; set EDGEKERNEL_CORE_PATH to test against a local checkout.
#
# Env overrides:
#   IOS_SIMULATOR_NAME — prefer this simulator name (must match xcodebuild destinations)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
PACKAGE_DIR="${ROOT}/platforms/ios/EdgeKernel"
SCHEME="EdgeKernelSDK"
PREFER_SIM_NAME="${IOS_SIMULATOR_NAME:-}"
RESULT_BUNDLE="${ROOT}/build/test-results/ios/EdgeKernel.xcresult"
LOG_DIR="${ROOT}/build/log/test"

# shellcheck source=test-summary.sh
source "${SCRIPT_DIR}/test-summary.sh"

usage() {
  printf '%s\n' "Usage: $(basename "$0")" >&2
  printf '%s\n' "  xcodebuild test with code coverage; prints pass/fail + coverage summary." >&2
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

if ! command -v xcodebuild >/dev/null 2>&1; then
  printf '%s\n' "xcodebuild not found; install Xcode." >&2
  exit 1
fi

pick_simulator() {
  local prefer_name="$1"
  local dest_lines line output attempt

  # CI runners sometimes list no simulator on the first ask.
  for attempt in 1 2 3; do
    output="$(xcodebuild -scheme "${SCHEME}" -showdestinations 2>&1 || true)"
    dest_lines="$(printf '%s\n' "$output" \
      | grep -F 'platform:iOS Simulator' \
      | grep -v placeholder \
      | grep -v 'error:' \
      | grep -F 'name:iPhone' || true)"
    [[ -n "$dest_lines" ]] && break
    [[ $attempt -lt 3 ]] && sleep "${SIM_RETRY_SECONDS:-20}"
  done

  if [[ -z "$dest_lines" ]]; then
    printf '%s\n' "No iPhone Simulator destinations for scheme ${SCHEME}. xcodebuild said:" >&2
    printf '%s\n' "$output" | tail -20 >&2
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

printf '%s\n' "Running sample app logic tests (SampleKit)"
_kit_log="${LOG_DIR}/${_ts}_samplekit.log"
(cd "${ROOT}/platforms/ios/SampleKit" && xcodebuild test -scheme SampleKit \
  -destination "platform=iOS Simulator,id=${SIM_UDID}" >"$_kit_log" 2>&1) || {
  _xcode_rc=1
  printf '%s\n' "SampleKit tests failed. Last lines of ${_kit_log}:" >&2
  grep -E 'error:|✘|Fatal|Crash|crash' "$_kit_log" | head -30 >&2 || true
  tail -40 "$_kit_log" >&2
}
printf '%s\n' "Building sample app (EdgeKernelSample) for iOS Simulator"
_samp_log="${LOG_DIR}/${_ts}_sample.log"
(cd "${ROOT}/platforms/ios" && xcodebuild build -project EdgeKernelSample.xcodeproj -scheme EdgeKernelSample \
  -destination "platform=iOS Simulator,id=${SIM_UDID}" >"$_samp_log" 2>&1) || {
  _xcode_rc=1
  printf '%s\n' "EdgeKernelSample build failed. Last lines of ${_samp_log}:" >&2
  tail -40 "${_samp_log}" >&2
}
printf '%s\n' "Running Lab logic tests (EdgeKernelLab)"
_lab_log="${LOG_DIR}/${_ts}_lab.log"
(cd "${ROOT}/platforms/ios/EdgeKernelLab" && xcodebuild test -scheme EdgeKernelLab \
  -destination "platform=iOS Simulator,id=${SIM_UDID}" >"$_lab_log" 2>&1) || {
  _xcode_rc=1
  printf '%s\n' "EdgeKernelLab tests failed. Last lines of ${_lab_log}:" >&2
  grep -E 'error:|✘|Fatal|Crash|crash' "$_lab_log" | head -30 >&2 || true
  tail -40 "$_lab_log" >&2
}
exit "$_xcode_rc"
