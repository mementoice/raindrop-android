#!/usr/bin/env bash
# Installs an APK on the running emulator, walks its main screens, and fails on any crash.
# Usage: scripts/smoke-test.sh <apk> [demo|api|api-empty]
set -u
APK="$1"
MODE="${2:-demo}"
PKG=com.dinesh.raindrop
OUT="smoke/${SMOKE_PREFIX:-}$MODE"
mkdir -p "$OUT"

# A clean install each time, so one run's sign-in never carries into the next. Wait for the
# emulator first: if it dropped off adb, the uninstall would quietly do nothing.
adb wait-for-device
adb uninstall "$PKG" > /dev/null 2>&1
if adb shell pm list packages "$PKG" | grep -q "$PKG"; then
  echo "::error title=Uninstall failed ($MODE)::The old copy of the app is still installed"
  exit 1
fi
adb logcat -c
if ! adb install "$APK" > "$OUT/install.txt" 2>&1; then
  echo "::error title=Install failed ($MODE)::$(tr '\n' ' ' < "$OUT/install.txt")"
  exit 1
fi

# Stream the log while the walk runs: if the phone itself restarts, `logcat -d` afterwards comes
# back empty, but the stream keeps everything up to the moment it went down.
adb logcat -v threadtime -b main,system,crash > "$OUT/logcat-stream.txt" 2>&1 &
logpid=$!

python3 scripts/smoke_ui.py "$PKG" "$OUT" "$MODE"
status=$?
kill "$logpid" 2> /dev/null

if [ "$status" -ne 0 ]; then
  # Logs can't always be downloaded, so put what matters on the job's own log.
  echo "::group::Why it stopped ($MODE)"
  log="$OUT/logcat-stream.txt"
  echo "--- crash lines ---"
  grep -E "beginning of crash|Fatal signal|F DEBUG|FATAL|ANR in|Watchdog:|WATCHDOG|lowmemorykiller|Process $PKG .* has died|Killing [0-9]+:$PKG|SurfaceFlinger.*(abort|fatal)|libc +: " "$log" | head -n 80
  # If Android itself restarted, show what happened just before it came back up.
  restart=$(grep -n -m1 -E "Entered the Android system server|SystemServerTiming: InitBeforeStartServices" "$log" | cut -d: -f1)
  if [ -n "$restart" ]; then
    echo "--- the 150 lines before Android restarted (line $restart) ---"
    head -n "$((restart - 1))" "$log" | grep -v ApkAssets | tail -n 150
  else
    echo "--- last lines ---"
    tail -n 80 "$log"
  fi
  echo "::endgroup::"
fi

adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  # Put the whole crash on the run page as one annotation, so it can be read without the logs.
  trace=$(grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60 | sed 's/^.*AndroidRuntime: //' \
    | sed ':a;N;$!ba;s/%/%25/g;s/\r//g;s/\n/%0A/g')
  echo "::error title=Crash (${SMOKE_PREFIX:-}$MODE)::$trace"
  exit 1
fi
exit $status
