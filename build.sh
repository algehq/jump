#!/bin/bash
# Build Jump Browser (debug), install it on a phone and launch it.
#
# Usage: ./build.sh [--no-install] [--serial HOST:PORT] [delay-seconds]
#
# There is no default device: the target comes from --serial, from ADB_SERIAL or
# ANDROID_SERIAL in the environment, or from adb itself when exactly one device is
# connected.
set -e
cd "$(dirname "$0")"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/android/sdk}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.local/android/gradle-home}"

no_install=0
serial="${ADB_SERIAL:-${ANDROID_SERIAL:-}}"
delay=2.5

usage() {
  cat <<'EOF'
Usage: ./build.sh [--no-install] [--serial HOST:PORT] [delay-seconds]

  --no-install       build the debug APK only
  --serial HOST:PORT device address; also read from ADB_SERIAL / ANDROID_SERIAL
  delay-seconds      wait before the screenshot (default 2.5)

Examples:
  ./build.sh --serial HOST:PORT
  ANDROID_SERIAL=HOST:PORT ./build.sh --no-install
EOF
}

while [ $# -gt 0 ]; do
  case "$1" in
    --no-install) no_install=1 ;;
    --serial|-s)
      if [ $# -lt 2 ] || [ -z "$2" ]; then
        echo "--serial needs a device address (HOST:PORT)" >&2
        exit 2
      fi
      shift
      serial="$1"
      ;;
    --serial=*) serial="${1#*=}" ;;
    -h|--help) usage; exit 0 ;;
    [0-9]*) delay="$1" ;;
    *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
  esac
  shift
done

if [ -n "$serial" ]; then
  export ANDROID_SERIAL="$serial"
fi

adb_() {
  if [ -n "$serial" ]; then adb -s "$serial" "$@"; else adb "$@"; fi
}

./gradlew --no-daemon -q :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk Jump-debug.apk

if [ "$no_install" -eq 0 ]; then
  adb_ install -r Jump-debug.apk | tail -1
  adb_ shell am force-stop dev.alge.jump
  adb_ logcat -c -b crash
  adb_ shell am start -n dev.alge.jump/.MainActivity >/dev/null
  sleep "$delay"
  mkdir -p .re/live
  adb_ exec-out screencap -p > .re/live/jump_current.png
  adb_ logcat -d -b crash -t 60 | tail -30
fi
