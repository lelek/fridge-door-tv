#!/bin/bash
# Build, install, and make the app the TV's screensaver.
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
adb install -r fridge-door-tv.apk
# TCL's TclAppBoot refuses to bind the dream unless the app may auto-start; other TVs reject this app op.
adb shell appops set net.gebarowski.fridgedoor APP_AUTO_START allow 2>/dev/null || true
adb shell settings put secure screensaver_components net.gebarowski.fridgedoor/.AmbientDream
adb shell settings put secure screensaver_enabled 1
echo "installed; start it now with: adb shell am start -n net.gebarowski.fridgedoor/.PreviewActivity"
