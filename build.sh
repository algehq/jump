#!/bin/bash
# Build Jump Browser (debug), install it on the connected phone and launch it.
set -e
cd "$(dirname "$0")"
export ANDROID_HOME="$HOME/.local/android/sdk"
export GRADLE_USER_HOME="$HOME/.local/android/gradle-home"
D="adb -s 192.168.68.102:5555"
./gradlew --no-daemon -q :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk Jump-debug.apk
if [ "$1" != "--no-install" ]; then
  $D install -r Jump-debug.apk | tail -1
  $D shell am force-stop dev.alge.jump
  $D logcat -c -b crash
  $D shell am start -n dev.alge.jump/.MainActivity >/dev/null
  sleep "${2:-2.5}"
  $D exec-out screencap -p > .re/live/jump_current.png
  $D logcat -d -b crash -t 60 | tail -30
fi
