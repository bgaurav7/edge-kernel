#!/usr/bin/env bash
# Factory verify step: unit tests on both platforms.
set -euo pipefail
bash scripts/test-android.sh
bash scripts/test-ios.sh
