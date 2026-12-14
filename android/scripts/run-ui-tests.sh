#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-$(adb devices | awk '$1 ~ /^emulator-/ && $2 == "device" {print $1; exit}')}"
[[ "$serial" == emulator-* ]] || { echo "An emulator is required; physical devices are excluded."; exit 1; }
export ANDROID_SERIAL="$serial"
[[ "$(adb -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || exit 1
mkdir -p build/ui-evidence
collect_evidence() {
  adb -s "$serial" logcat -d -v threadtime > build/ui-evidence/logcat.txt || true
  for package in com.lastpaycheck.uitest com.lastpaycheck.presentation.test; do
    adb -s "$serial" pull "/sdcard/Android/data/$package/files/ui-evidence" "build/ui-evidence/$package" || true
  done
}
trap collect_evidence EXIT
bash ./gradlew --no-daemon -PuiTestBuild :app:installUiTest :presentation:assembleDebugAndroidTest
presentation_apk="$(find presentation/build/outputs/apk/androidTest/debug -name '*.apk' -print -quit)"
[[ -f "$presentation_apk" ]] || exit 1
adb -s "$serial" install -r -t "$presentation_apk"
adb -s "$serial" shell pm revoke com.lastpaycheck.uitest android.permission.CAMERA || true
adb -s "$serial" shell pm clear-permission-flags com.lastpaycheck.uitest android.permission.CAMERA user-set user-fixed
bash ./gradlew --no-daemon -PuiTestBuild \
  :app:connectedUiTestAndroidTest :presentation:connectedDebugAndroidTest --continue
bash ./gradlew --no-daemon :data:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=com.lastpaycheck.data.local
