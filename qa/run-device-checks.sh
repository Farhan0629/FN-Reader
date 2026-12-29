#!/bin/sh
# Emulator only. Installs the debug build and fails if any device check fails.
set -e
sh gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w app.fnreader.app.test/app.fnreader.checks.DeviceChecks | tee device-checks.txt
# Screens rendered from the synthetic test books, for a visual check.
adb pull /sdcard/Android/data/app.fnreader.app/cache previews || true
# Show the test names on the run page, where they can be read without downloading.
grep -oE "(PASS|FAIL) .*" device-checks.txt | cut -c1-200 | awk '{printf "%s%%0A",$0}' | sed 's/^/::notice title=Device checks::/'
echo
grep -q "PASS " device-checks.txt
! grep -qE "FAIL |Process crashed|INSTRUMENTATION_FAILED" device-checks.txt
