# Shared helpers for test-android.sh and test-ios.sh (source, do not execute).
# shellcheck shell=bash

_print_rule() {
  printf '%s\n' '────────────────────────────────────────────────────────'
}

print_test_banner() {
  local platform="$1"
  _print_rule
  printf ' %s — CortexKernel unit tests\n' "$platform"
  _print_rule
}

# Summarize Gradle JUnit XML (TEST-*.xml) in a directory.
# Sets: _SUM_TESTS _SUM_FAILURES _SUM_ERRORS _SUM_SKIPPED _SUM_PASSED
summarize_junit_xml_dir() {
  local dir="$1"
  _SUM_TESTS=0
  _SUM_FAILURES=0
  _SUM_ERRORS=0
  _SUM_SKIPPED=0
  local f t fail err s
  shopt -s nullglob
  for f in "${dir}"/TEST-*.xml; do
    t="$(sed -n 's/.*<testsuite[^>]* tests="\([0-9]*\)".*/\1/p' "$f" | head -1)"
    fail="$(sed -n 's/.*<testsuite[^>]* failures="\([0-9]*\)".*/\1/p' "$f" | head -1)"
    err="$(sed -n 's/.*<testsuite[^>]* errors="\([0-9]*\)".*/\1/p' "$f" | head -1)"
    s="$(sed -n 's/.*<testsuite[^>]* skipped="\([0-9]*\)".*/\1/p' "$f" | head -1)"
    _SUM_TESTS=$((_SUM_TESTS + ${t:-0}))
    _SUM_FAILURES=$((_SUM_FAILURES + ${fail:-0}))
    _SUM_ERRORS=$((_SUM_ERRORS + ${err:-0}))
    _SUM_SKIPPED=$((_SUM_SKIPPED + ${s:-0}))
  done
  shopt -u nullglob
  _SUM_PASSED=$((_SUM_TESTS - _SUM_FAILURES - _SUM_ERRORS - _SUM_SKIPPED))
}

# Root JaCoCo LINE counter from report.xml (last LINE counter in file).
# Sets: _COV_LINE_PCT _COV_LINE_COVERED _COV_LINE_TOTAL (empty if unavailable)
summarize_jacoco_line() {
  local xml="$1"
  _COV_LINE_PCT=""
  _COV_LINE_COVERED=""
  _COV_LINE_TOTAL=""
  [[ -f "$xml" ]] || return 0
  local line missed covered total
  line="$(grep -oE '<counter type="LINE" missed="[0-9]+" covered="[0-9]+"/>' "$xml" | tail -1 || true)"
  [[ -n "$line" ]] || return 0
  missed="$(sed -n 's/.*missed="\([0-9]*\)".*/\1/p' <<<"$line")"
  covered="$(sed -n 's/.*covered="\([0-9]*\)".*/\1/p' <<<"$line")"
  total=$((missed + covered))
  if [[ "$total" -gt 0 ]]; then
    _COV_LINE_COVERED="$covered"
    _COV_LINE_TOTAL="$total"
    _COV_LINE_PCT="$(awk "BEGIN { printf \"%.2f\", 100 * $covered / $total }")"
  fi
}

print_android_summary() {
  local results_dir="$1"
  local coverage_xml="$2"
  local gradle_rc="$3"
  local coverage_html="$4"
  local log_file="${5:-}"

  summarize_junit_xml_dir "$results_dir"
  summarize_jacoco_line "$coverage_xml"

  local status="PASSED"
  if [[ "$gradle_rc" -ne 0 || "$_SUM_FAILURES" -gt 0 || "$_SUM_ERRORS" -gt 0 ]]; then
    status="FAILED"
  fi

  print_test_banner "Android"
  printf ' Status:     %s\n' "$status"
  printf ' Tests:      %s total — %s passed, %s failed, %s errors, %s skipped\n' \
    "$_SUM_TESTS" "$_SUM_PASSED" "$_SUM_FAILURES" "$_SUM_ERRORS" "$_SUM_SKIPPED"
  if [[ -n "$_COV_LINE_PCT" ]]; then
    printf ' Coverage:   %s%% lines (%s/%s)\n' \
      "$_COV_LINE_PCT" "$_COV_LINE_COVERED" "$_COV_LINE_TOTAL"
    printf ' Report:     %s\n' "$coverage_html"
  else
    printf ' Coverage:   (report not generated)\n'
  fi
  [[ -n "$log_file" ]] && printf ' Log:        %s\n' "$log_file"
  _print_rule
  printf '\n'

  if [[ "$status" == "FAILED" && -d "$results_dir" ]]; then
    local f
    shopt -s nullglob
    for f in "${results_dir}"/TEST-*.xml; do
      grep -qE '<failure|<error' "$f" 2>/dev/null || continue
      printf ' Failures in %s:\n' "$(basename "$f")"
      grep -oE 'name="[^"]*".*' "$f" | grep -E 'failure|error' | head -20 || true
    done
    shopt -u nullglob
  fi
}

# Parse xcresult test summary (xcresulttool JSON-ish output).
# Args: xcresult bundle path. Sets _IOS_* variables.
summarize_xcresult_tests() {
  local bundle="$1"
  local raw
  _IOS_RESULT="Unknown"
  _IOS_PASSED=0
  _IOS_FAILED=0
  _IOS_SKIPPED=0
  _IOS_TOTAL=0
  [[ -d "$bundle" ]] || return 1
  raw="$(xcrun xcresulttool get test-results summary --path "$bundle" 2>/dev/null)" || return 1
  _IOS_RESULT="$(sed -n 's/.*"result" : "\([^"]*\)".*/\1/p' <<<"$raw" | head -1)"
  _IOS_PASSED="$(sed -n 's/.*"passedTests" : \([0-9]*\).*/\1/p' <<<"$raw" | head -1)"
  _IOS_FAILED="$(sed -n 's/.*"failedTests" : \([0-9]*\).*/\1/p' <<<"$raw" | head -1)"
  _IOS_SKIPPED="$(sed -n 's/.*"skippedTests" : \([0-9]*\).*/\1/p' <<<"$raw" | head -1)"
  _IOS_TOTAL="$(sed -n 's/.*"totalTestCount" : \([0-9]*\).*/\1/p' <<<"$raw" | head -1)"
  _IOS_PASSED="${_IOS_PASSED:-0}"
  _IOS_FAILED="${_IOS_FAILED:-0}"
  _IOS_SKIPPED="${_IOS_SKIPPED:-0}"
  _IOS_TOTAL="${_IOS_TOTAL:-0}"
}

# CortexKernel target line coverage from xcresult (excludes test target).
summarize_xcresult_coverage() {
  local bundle="$1"
  _IOS_COV_LINE=""
  [[ -d "$bundle" ]] || return 0
  _IOS_COV_LINE="$(xcrun xccov view --report --only-targets "$bundle" 2>/dev/null \
    | awk '$2 == "CortexKernel" { printf "%s %s", $4, $5; exit }' || true)"
}

print_ios_summary() {
  local bundle="$1"
  local xcode_rc="$2"
  local log_file="${3:-}"

  summarize_xcresult_tests "$bundle" || true
  summarize_xcresult_coverage "$bundle"

  local status="PASSED"
  if [[ "$xcode_rc" -ne 0 || "$_IOS_FAILED" -gt 0 || "$_IOS_RESULT" == "Failed" ]]; then
    status="FAILED"
  fi

  print_test_banner "iOS"
  printf ' Status:     %s' "$status"
  [[ -n "$_IOS_RESULT" && "$_IOS_RESULT" != "Unknown" ]] && printf ' (xcresult: %s)' "$_IOS_RESULT"
  printf '\n'
  printf ' Tests:      %s total — %s passed, %s failed, %s skipped\n' \
    "$_IOS_TOTAL" "$_IOS_PASSED" "$_IOS_FAILED" "$_IOS_SKIPPED"
  if [[ -n "$_IOS_COV_LINE" ]]; then
    printf ' Coverage:   %s (CortexKernel target)\n' "$_IOS_COV_LINE"
  else
    printf ' Coverage:   (unavailable — enable code coverage on test run)\n'
  fi
  printf ' Report:     %s\n' "$bundle"
  [[ -n "$log_file" ]] && printf ' Log:        %s\n' "$log_file"
  _print_rule
  printf '\n'
}
