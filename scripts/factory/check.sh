#!/usr/bin/env bash
# Factory verify step: build.
set -euo pipefail
cd platforms/android && ./gradlew assembleDebug
./gradlew :app:assembleRelease
