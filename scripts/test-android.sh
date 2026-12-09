#!/usr/bin/env bash
# Run EdgeKernel Android unit tests with JaCoCo coverage and a pass/fail summary.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ANDROID_DIR="${ROOT}/platforms/android"
MODULE_DIR="${ANDROID_DIR}/EdgeKernel"
RESULTS_DIR="${MODULE_DIR}/build/test-results/testDebugUnitTest"
COVERAGE_XML="${MODULE_DIR}/build/reports/coverage/test/debug/report.xml"
COVERAGE_HTML="${MODULE_DIR}/build/reports/coverage/test/debug/index.html"
LOG_DIR="${ROOT}/build/log/test"

# shellcheck source=test-summary.sh
source "${SCRIPT_DIR}/test-summary.sh"

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  printf '%s\n' "Usage: $(basename "$0")" >&2
  printf '%s\n' "  Runs :EdgeKernel:testDebugUnitTest + coverage report." >&2
  printf '%s\n' "  Prints pass/fail counts and line coverage summary." >&2
  exit 0
fi

mkdir -p "$LOG_DIR"
_ts="$(date +%Y%m%d_%H%M%S)"
_log="${LOG_DIR}/${_ts}_android.log"

cd "${ANDROID_DIR}"
set +e
./gradlew \
  :EdgeKernel:testDebugUnitTest \
  :lab:testDebugUnitTest \
  :app:testDebugUnitTest \
  :EdgeKernel:createDebugUnitTestCoverageReport \
  --no-daemon \
  "$@" 2>&1 | tee "$_log"
_gradle_rc="${PIPESTATUS[0]}"
set -e

print_android_summary "$RESULTS_DIR" "$COVERAGE_XML" "$_gradle_rc" "$COVERAGE_HTML" "$_log"
exit "$_gradle_rc"
