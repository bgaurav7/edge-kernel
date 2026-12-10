#!/usr/bin/env bash
# Run the Maestro flows against the installed sample app.
# Install and stage the model first: scripts/run-sample-ios.sh or run-sample-android.sh.
#
# Usage: scripts/maestro-sample.sh ios|android [flow.yaml ...]
# Build the app in Release first with CONFIGURATION=Release (iOS) to check the optimized build.
# Env: MAESTRO_DEVICE=<udid or adb serial> picks the device when several are attached.
#      MAESTRO_MISSING_MODEL=1 also runs missing-model.yaml last. It clears app data
#      and so removes the staged model.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
platform="${1:-}"
[[ "$platform" == ios || "$platform" == android ]] || { echo "Usage: $(basename "$0") ios|android [flow.yaml ...]" >&2; exit 2; }
shift
command -v maestro >/dev/null || { echo "maestro not found: https://docs.maestro.dev/getting-started/installing-maestro" >&2; exit 1; }

if [[ $# -gt 0 ]]; then
  flows=("$@")
else
  flows=("${ROOT}/maestro/tabs.yaml" "${ROOT}/maestro/chat.yaml" "${ROOT}/maestro/structured.yaml" "${ROOT}/maestro/vision.yaml" "${ROOT}/maestro/audio.yaml" "${ROOT}/maestro/planner.yaml" "${ROOT}/maestro/group-chat.yaml" "${ROOT}/maestro/performance.yaml" "${ROOT}/maestro/backends.yaml" "${ROOT}/maestro/accuracy.yaml" "${ROOT}/maestro/edgemmeval.yaml" "${ROOT}/maestro/history.yaml" "${ROOT}/maestro/tools-decline.yaml" "${ROOT}/maestro/tools-allow.yaml")
  [[ "${MAESTRO_MISSING_MODEL:-}" == 1 ]] && flows+=("${ROOT}/maestro/missing-model.yaml")
fi

maestro --platform "$platform" ${MAESTRO_DEVICE:+--device "$MAESTRO_DEVICE"} test "${flows[@]}"
