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
    remote="/sdcard/Android/data/$package/files/ui-evidence"
    if adb -s "$serial" shell test -d "$remote"; then
      adb -s "$serial" pull "$remote" "build/ui-evidence/$package" || true
    else
      echo "No optional UI evidence directory for $package."
    fi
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
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  :app:connectedUiTestAndroidTest :presentation:connectedDebugAndroidTest --continue
bash ./gradlew --no-daemon :data:testDebugUnitTest \
  --tests com.lastpaycheck.data.simulation.LongGameSimulationTest --rerun \
  :data:assembleDebugAndroidTest
data_apk="$(find data/build/outputs/apk/androidTest/debug -name '*.apk' -print -quit)"
[[ -f "$data_apk" ]] || exit 1
adb -s "$serial" install -r -t "$data_apk"
adb -s "$serial" shell run-as com.lastpaycheck.data.test mkdir -p files/qa21
for profile in economical worker cars arrears; do
  for day in 7 14 21 30 60; do
    name="simulation-$profile-$day.json"
    checkpoint="data/build/reports/gameplay23/$name"
    [[ -s "$checkpoint" ]] || { echo "Missing simulation checkpoint: $checkpoint"; exit 1; }
    adb -s "$serial" shell "run-as com.lastpaycheck.data.test sh -c 'cat > files/qa21/$name'" < "$checkpoint"
  done
done
bash ./gradlew --no-daemon :data:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=com.lastpaycheck.data.local
