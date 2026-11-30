#!/usr/bin/env bash
set -euo pipefail

echo "============================================"
echo "  Farhang Najafi - Android APK Builder"
echo "============================================"

if ! command -v gradle >/dev/null 2>&1; then
  echo "[ERROR] Gradle not found in PATH. Open this project in Android Studio or install Gradle 8.9 + JDK 17."
  exit 1
fi

gradle :composeApp:assembleDebug :composeApp:assembleRelease

echo ""
echo "[SUCCESS] Android APKs generated at:"
echo "  composeApp/build/outputs/apk/debug/"
echo "  composeApp/build/outputs/apk/release/"
