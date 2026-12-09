#!/usr/bin/env bash
# Run the Maestro flows against the installed sample app.
# Install and stage the model first: scripts/run-sample-ios.sh or run-sample-android.sh.
#
# Usage: scripts/maestro-sample.sh ios|android [flow.yaml ...]
# Env: MAESTRO_MISSING_MODEL=1 also runs missing-model.yaml last. It clears app data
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
  flows=("${ROOT}/maestro/tabs.yaml" "${ROOT}/maestro/chat.yaml" "${ROOT}/maestro/tools-decline.yaml" "${ROOT}/maestro/tools-allow.yaml")
  # iOS only: Android crashes at startup without the model (AppContainer), so there is no message to check.
  if [[ "${MAESTRO_MISSING_MODEL:-}" == 1 ]]; then
    [[ "$platform" == ios ]] || { echo "MAESTRO_MISSING_MODEL is iOS only for now." >&2; exit 2; }
    flows+=("${ROOT}/maestro/missing-model.yaml")
  fi
fi

maestro --platform "$platform" test "${flows[@]}"
