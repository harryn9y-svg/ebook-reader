#!/usr/bin/env bash
# Runs both checks even if the first one fails, so one run shows everything.
set -uo pipefail
mkdir -p emulator-results
failed=0
adb install -r app/build/outputs/apk/beta/app-beta.apk || exit 1
# The speech engine used by the check lives in the test app.
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
# Messages about the system itself would cover the app. The checks look for crashes and hangs in the log.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure tts_default_synth com.ann.ebookreader.test
adb shell appops set com.ann.ebookreader MANAGE_EXTERNAL_STORAGE allow
adb push app/src/samples/assets/samples /sdcard/Download/Sach > /dev/null
python3 .github/scripts/try_app.py emulator-results || failed=1
python3 .github/scripts/try_more.py emulator-results || failed=1
adb uninstall com.ann.ebookreader
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell am instrument -w com.ann.ebookreader.test/androidx.test.runner.AndroidJUnitRunner | tee emulator-results/tests.txt
grep -q '^OK (' emulator-results/tests.txt || failed=1
exit $failed
