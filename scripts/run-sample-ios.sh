#!/usr/bin/env bash
# Build/install the EdgeKernel iOS sample on device or Simulator.
# The sample gets core from its GitHub release; edge-kernel-core is only needed for the model files.
#
# Env overrides:
#   IOS_SIMULATOR_NAME  — exact simulator name, e.g. "iPhone 17 Pro"
#   IOS_DEVICE_UDID     — use this physical device UDID
#   IOS_USE_SIMULATOR=1 — force Simulator
#   DEVELOPMENT_TEAM    — Apple Team ID (or IOS_DEVELOPMENT_TEAM)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
CORE_ROOT="${CORE_ROOT:-$(cd "${ROOT}/../edge-kernel-core" 2>/dev/null && pwd || true)}"
PROJECT="${ROOT}/platforms/ios/EdgeKernelSample.xcodeproj"
PBXPROJ="${PROJECT}/project.pbxproj"
SCHEME="EdgeKernelSample"
BUNDLE_ID="io.github.bgaurav7.edgekernel.sample"
DERIVED="${ROOT}/build/ios-sample"
PREFER_SIM_NAME="${IOS_SIMULATOR_NAME:-}"

MODEL_ID="${MODEL_ID:-gemma-4-e2b}"
MODEL_FILES="${MODEL_FILES:-gemma-4-E2B-it.litertlm}"
MODELS_ROOT="${MODELS_ROOT:-${CORE_ROOT}/third_party/models}"
SOURCE_MODEL="${MODELS_ROOT}/${MODEL_ID}/${MODEL_FILES}"
MODEL_BASENAME="$(basename "${MODEL_FILES}")"
IOS_MODEL_SUBDIR="Documents/litertlm"

usage() {
  printf '%s\n' "Usage: $(basename "$0")" >&2
  printf '%s\n' "  Build sample, install on device if available else Simulator; launch; stream logs." >&2
  printf '%s\n' "  Prerequisites: model downloaded in edge-kernel-core." >&2
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then usage; exit 0; fi

if [[ -z "${CORE_ROOT}" || ! -d "${CORE_ROOT}" ]]; then
  printf '%s\n' "edge-kernel-core not found. Set CORE_ROOT or clone as sibling of edge-kernel." >&2
  exit 1
fi

if ! command -v xcodebuild >/dev/null 2>&1; then
  printf '%s\n' "xcodebuild not found; install Xcode." >&2
  exit 1
fi

PHYS_UDID=""
PHYS_NAME=""

detect_physical_ios_destination() {
  PHYS_UDID=""
  PHYS_NAME=""
  if [[ -n "${IOS_DEVICE_UDID:-}" ]]; then
    PHYS_UDID="${IOS_DEVICE_UDID}"
    PHYS_NAME="device ${IOS_DEVICE_UDID}"
    return 0
  fi
  local line
  line="$(xcodebuild -project "${PROJECT}" -scheme "${SCHEME}" -showdestinations 2>/dev/null \
    | grep -F '{ platform:iOS,' \
    | grep -v 'iOS Simulator' \
    | grep -v placeholder \
    | grep -v 'error:' \
    | head -1 || true)"
  [[ -z "$line" ]] && return 1
  PHYS_UDID="$(printf '%s' "$line" | grep -oE 'id:[0-9A-Fa-f-]{8,}' | head -1 | cut -d: -f2)"
  PHYS_NAME="$(printf '%s' "$line" | sed -n 's/.*name:\([^,}]*\).*/\1/p' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
  [[ -n "$PHYS_UDID" ]]
}

effective_dev_team() {
  printf '%s' "${DEVELOPMENT_TEAM:-${IOS_DEVELOPMENT_TEAM:-}}"
}

project_has_development_team() {
  [[ -f "$PBXPROJ" ]] && grep -qE 'DEVELOPMENT_TEAM = [A-Za-z0-9]{10};' "$PBXPROJ"
}

can_sign_for_device() {
  [[ -n "$(effective_dev_team)" ]] || project_has_development_team
}

# UDID/name must come from xcodebuild destinations (simctl can list stale devices).
xcodebuild_iphone_sim_destinations() {
  xcodebuild -project "${PROJECT}" -scheme "${SCHEME}" -showdestinations 2>/dev/null \
    | grep -F 'platform:iOS Simulator' \
    | grep -v placeholder \
    | grep -v 'error:' \
    | grep -F 'name:iPhone' || true
}

diagnose_missing_ios_destinations() {
  local raw missing_sdk
  raw="$(xcodebuild -project "${PROJECT}" -scheme "${SCHEME}" -showdestinations 2>&1 || true)"
  missing_sdk="$(printf '%s\n' "$raw" | grep -oE 'iOS [0-9.]+ is not installed' | head -1 || true)"
  if [[ -n "$missing_sdk" ]]; then
    printf '%s\n' "ERROR: ${missing_sdk} in this Xcode install." >&2
    printf '%s\n' "Install it: Xcode → Settings → Platforms → iOS → Get, or run:" >&2
    printf '%s\n' "  xcodebuild -downloadPlatform iOS" >&2
    return 0
  fi
  if ! xcrun simctl list runtimes 2>/dev/null | grep -q 'iOS'; then
    printf '%s\n' "ERROR: No iOS Simulator runtime is installed (xcrun simctl list runtimes is empty)." >&2
    printf '%s\n' "Install iOS in Xcode → Settings → Platforms, then retry make dev i." >&2
    return 0
  fi
  printf '%s\n' "No iPhone Simulator destinations from xcodebuild for scheme ${SCHEME}." >&2
  printf '%s\n' "Open ${PROJECT} in Xcode and confirm the scheme supports iOS Simulator." >&2
}

pick_simulator() {
  local prefer_name="$1"
  local dest_lines line

  SIM_UDID=""
  SIM_RESOLVED_NAME=""

  dest_lines="$(xcodebuild_iphone_sim_destinations)"
  if [[ -z "$dest_lines" ]]; then
    diagnose_missing_ios_destinations >&2
    return 1
  fi

  line=""
  if [[ -n "$prefer_name" ]]; then
    line="$(printf '%s\n' "$dest_lines" | grep -F "name:${prefer_name}" | head -1 || true)"
    if [[ -z "$line" ]]; then
      line="$(printf '%s\n' "$dest_lines" | grep -F "${prefer_name}" | head -1 || true)"
    fi
    if [[ -z "$line" ]]; then
      printf '%s\n' "No xcodebuild destination named '${prefer_name}'; using first iPhone Simulator." >&2
    fi
  fi
  if [[ -z "$line" ]]; then
    line="$(printf '%s\n' "$dest_lines" | head -1)"
  fi

  SIM_UDID="$(printf '%s' "$line" | grep -oE 'id:[0-9A-Fa-f-]{36}' | head -1 | cut -d: -f2)"
  SIM_RESOLVED_NAME="$(printf '%s' "$line" | sed -n 's/.*name:\([^,}]*\).*/\1/p' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"

  if [[ -z "$SIM_UDID" ]]; then
    printf '%s\n' "Could not parse simulator id from xcodebuild destination: ${line}" >&2
    return 1
  fi
}

run_on_simulator() {
  pick_simulator "${PREFER_SIM_NAME}" || exit 1

  printf '%s\n' "Using Simulator: ${SIM_RESOLVED_NAME} (${SIM_UDID})"

  xcrun simctl boot "${SIM_UDID}" 2>/dev/null || true
  xcrun simctl bootstatus "${SIM_UDID}" -b
  open -a Simulator 2>/dev/null || true

  rm -rf "${DERIVED}"
  mkdir -p "${DERIVED}"

  xcodebuild \
    -project "${PROJECT}" \
    -scheme "${SCHEME}" \
    -configuration "${CONFIGURATION:-Debug}" \
    -destination "platform=iOS Simulator,id=${SIM_UDID}" \
    -derivedDataPath "${DERIVED}" \
    build

  local app
  app="$(find "${DERIVED}/Build/Products" -maxdepth 2 -name "*.app" -path "*iphonesimulator*" | head -1 || true)"
  if [[ -z "$app" || ! -d "$app" ]]; then
    printf '%s\n' "Built app not found under ${DERIVED}/Build/Products/*iphonesimulator*/" >&2
    exit 1
  fi

  if [[ ! -f "${SOURCE_MODEL}" ]]; then
    printf '%s\n' "ERROR: LiteRT model not found at ${SOURCE_MODEL}" >&2
    printf '%s\n' "Download it first: cd edge-kernel-core && make download-model" >&2
    exit 1
  fi

  xcrun simctl install "${SIM_UDID}" "${app}"

  local container
  container="$(xcrun simctl get_app_container "${SIM_UDID}" "${BUNDLE_ID}" data)"
  if [[ -z "${container}" || ! -d "${container}" ]]; then
    printf '%s\n' "ERROR: could not resolve Simulator app data container for ${BUNDLE_ID}" >&2
    exit 1
  fi

  mkdir -p "${container}/${IOS_MODEL_SUBDIR}"
  cp "${SOURCE_MODEL}" "${container}/${IOS_MODEL_SUBDIR}/${MODEL_BASENAME}"
  printf '%s\n' "Model staged: ${container}/${IOS_MODEL_SUBDIR}/${MODEL_BASENAME}"

  # EdgeMMEval is staged when the dataset repo sits beside the SDK (or EDGE_MMEVAL points at it). Skipped when absent.
  local mmeval="${EDGE_MMEVAL:-${ROOT}/../edge-mmeval}"
  if [[ -f "${mmeval}/data/test/metadata.jsonl" ]]; then
    mkdir -p "${container}/Documents/edgemmeval"
    cp -R "${mmeval}/data/test/." "${container}/Documents/edgemmeval/"
    printf '%s\n' "EdgeMMEval staged from ${mmeval}"
  fi

  xcrun simctl launch "${SIM_UDID}" "${BUNDLE_ID}" >/dev/null

  exec command log stream --style compact --predicate 'process == "EdgeKernelSample"' --level debug
}

run_on_physical_device() {
  local udid="$1"
  local name="${2:-$1}"

  printf '%s\n' "Using physical device: ${name} (${udid})"

  rm -rf "${DERIVED}"
  mkdir -p "${DERIVED}"

  local team
  team="$(effective_dev_team)"
  local -a xb=(
    xcodebuild
    -project "${PROJECT}"
    -scheme "${SCHEME}"
    -configuration Debug
    -destination "platform=iOS,id=${udid}"
    -derivedDataPath "${DERIVED}"
    -allowProvisioningUpdates
  )
  [[ -n "$team" ]] && xb+=(DEVELOPMENT_TEAM="${team}")
  xb+=(build)
  "${xb[@]}"

  local app
  app="$(find "${DERIVED}/Build/Products/Debug-iphoneos" -maxdepth 1 -name "*.app" -type d 2>/dev/null | head -1 || true)"
  if [[ -z "$app" || ! -d "$app" ]]; then
    app="$(find "${DERIVED}/Build/Products" -type d -name "*.app" | grep -E 'iphoneos' | head -1 || true)"
  fi
  if [[ -z "$app" || ! -d "$app" ]]; then
    printf '%s\n' "Built app not found under ${DERIVED}/Build/Products/*iphoneos*/" >&2
    exit 1
  fi

  if [[ ! -f "${SOURCE_MODEL}" ]]; then
    printf '%s\n' "ERROR: LiteRT model not found at ${SOURCE_MODEL}" >&2
    printf '%s\n' "Download it first: cd edge-kernel-core && make download-model" >&2
    exit 1
  fi

  xcrun devicectl device install app --device "${udid}" "${app}"
  xcrun devicectl device copy to \
    --device "${udid}" \
    --source "${SOURCE_MODEL}" \
    --destination "${IOS_MODEL_SUBDIR}/${MODEL_BASENAME}" \
    --domain-type appDataContainer \
    --domain-identifier "${BUNDLE_ID}"

  printf '%s\n' "Model staged on device: ${IOS_MODEL_SUBDIR}/${MODEL_BASENAME}"

  exec xcrun devicectl device process launch \
    --device "${udid}" \
    --console \
    --activate \
    --terminate-existing \
    "${BUNDLE_ID}"
}

if [[ "${IOS_USE_SIMULATOR:-}" == "1" ]]; then
  run_on_simulator
elif detect_physical_ios_destination; then
  if can_sign_for_device; then
    run_on_physical_device "${PHYS_UDID}" "${PHYS_NAME}"
  else
    printf '%s\n' "Connected iOS device found, but no signing team is configured." >&2
    printf '%s\n' "  Set DEVELOPMENT_TEAM or configure Team in Xcode for EdgeKernelSample." >&2
    printf '%s\n' "Falling back to Simulator." >&2
    run_on_simulator
  fi
else
  printf '%s\n' "No physical iOS device in xcodebuild destinations; using Simulator."
  run_on_simulator
fi
