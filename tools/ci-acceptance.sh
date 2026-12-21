#!/usr/bin/env bash
# Runs the instrumented tests on the booted emulator and gathers the evidence into ci-out/.
# am instrument is used on purpose: Gradle's connected tests uninstall the app between runs,
# which would make the "reopen after closing" test meaningless.
set -uo pipefail
package=com.montajpro.studio
out=ci-out
mkdir -p "$out"

adb wait-for-device
# A slow emulator raises "isn't responding" dialogs for system processes, which cover the screen
# under test. They are hidden; the app's own hangs are still caught from the log below.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
adb install -r -g app/build/outputs/apk/debug/app-x86_64-debug.apk || exit 1
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
# The product is Arabic first, so it is tested in Arabic (right to left).
# AppCompat syncs its stored language over the system's on the very first launch, which would
# undo the setting, so the app is opened once before the language is chosen.
adb shell am start -W -n "$package/.MainActivity"
sleep 10
adb shell am force-stop "$package"
adb shell cmd locale set-app-locales "$package" --locales ar
adb shell cmd locale get-app-locales "$package"

adb logcat -c
adb logcat -v time > "$out/logcat.txt" &
logcat_pid=$!

failed=0
run() {
  adb shell am force-stop "$package"
  adb shell am instrument -w -e class "$package.$1" "$package.test/androidx.test.runner.AndroidJUnitRunner" 2>&1 |
    tee "$out/$1.txt"
  if ! grep -q '^OK (' "$out/$1.txt"; then
    echo "::error::$1 failed"
    failed=1
  fi
}

run EditingScenarioTest
run ReopenTest
run GestureTest
run ShaderTest
run LookAndTextTest
run MixTransitionTest
run FootballRenderTest
run FootballStudioTest
run TemplateFlowTest
run TacticStudioTest
run PlayerTrackingTest
# Talks to the real services of the free library, so it needs the runner's internet connection.
run FreeLibraryTest
# Fetches real recitations, so this one needs the connection too.
run QuranFlowTest
run NavigationTest
run GifMediaTest
run PanelScrollTest
run TacticBoardTest
run ProToolsTest
run TacticPhotoTest

adb exec-out run-as "$package" tar -c -C files screenshots > "$out/screenshots.tar" &&
  tar -xf "$out/screenshots.tar" -C "$out"
rm -f "$out/screenshots.tar"
adb pull /sdcard/Movies/MontajPro "$out/exported" || true
adb shell getprop ro.build.version.sdk > "$out/device-api.txt"

kill "$logcat_pid" 2>/dev/null
grep -E 'Acceptance|PlayerTracking|onnx|MontajMix|AndroidRuntime|FATAL|ANR in|MontajExport|StockHttp|StockCatalog|StockDownloader|StockViewModel|StockPreview|Preview|Transformer|Codec.*(Error|error)' "$out/logcat.txt" \
  > "$out/logcat-highlights.txt" || true
if grep -q "ANR in $package" "$out/logcat.txt"; then
  echo "::error::The app stopped responding during the tests"
  failed=1
fi
# The full log is large and mostly the system's own noise.
tail -n 20000 "$out/logcat.txt" > "$out/logcat-tail.txt"
rm -f "$out/logcat.txt"

exit "$failed"
