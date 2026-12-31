#!/usr/bin/env bash
# Factory verify step: Android lint.
set -euo pipefail
cd platforms/android && ./gradlew lint
