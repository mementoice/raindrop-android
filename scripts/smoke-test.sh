#!/usr/bin/env bash
# Installs an APK on the running emulator, walks its main screens, and fails on any crash.
# Usage: scripts/smoke-test.sh <apk>
set -u
APK="$1"
PKG=com.dinesh.raindrop
OUT=smoke
mkdir -p "$OUT"

adb logcat -c
if ! adb install -r "$APK" > "$OUT/install.txt" 2>&1; then
  echo "::error title=Install failed::$(tr '\n' ' ' < "$OUT/install.txt")"
  exit 1
fi

python3 scripts/smoke_ui.py "$PKG" "$OUT"
status=$?

adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  # Put the crash on the run page, a line per annotation, so it can be read without the logs.
  grep -A25 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -40 | sed 's/^.*AndroidRuntime: //' | while IFS= read -r line; do
    echo "::error title=Crash::$line"
  done
  exit 1
fi
exit $status
