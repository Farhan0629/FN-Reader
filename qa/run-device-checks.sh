#!/bin/sh
# Emulator only. Installs the debug build and fails if any device check fails.
set -e
sh gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w app.fnreader.app.test/app.fnreader.checks.DeviceChecks | tee device-checks.txt
# Screens rendered from the synthetic test books, for a visual check.
adb pull /sdcard/Android/data/app.fnreader.app/cache previews || true
grep -q "PASS " device-checks.txt
! grep -qE "FAIL |Process crashed|INSTRUMENTATION_FAILED" device-checks.txt
