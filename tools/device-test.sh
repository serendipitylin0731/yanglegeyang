#!/usr/bin/env bash
# Only the project's debug application on the specified test emulator is reset.
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${1:?Specify the ID of a dedicated test emulator}"
[[ "$serial" == emulator-* ]] || { echo "Expected an emulator ID" >&2; exit 2; }
shift
if [[ -n "${ANDROID_HOME:-}" ]]; then export PATH="$ANDROID_HOME/platform-tools:$PATH"; fi
device=(adb -s "$serial")
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest "$@"
"${device[@]}" install -r app/build/outputs/apk/debug/app-debug.apk
"${device[@]}" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
"${device[@]}" shell pm clear com.cloudmeadow.game.debug
mkdir -p build/device-checks
for phase in difficulty play claim resume assets manage reopen pasture music layouts; do
  # The remaining phases form one continuous playthrough starting from a new profile.
  if [[ "$phase" == play ]]; then "${device[@]}" shell pm clear com.cloudmeadow.game.debug; fi
  "${device[@]}" shell am force-stop com.cloudmeadow.game.debug
  "${device[@]}" shell am instrument -w -e phase "$phase" \
    com.cloudmeadow.game.debug.test/com.cloudmeadow.game.GameInstrumentation \
    | tee "build/device-checks/$phase.txt"
  grep -q "PASS $phase" "build/device-checks/$phase.txt"
done
