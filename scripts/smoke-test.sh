#!/usr/bin/env bash
# Installs an APK on the running emulator, walks its main screens, and fails on any crash.
# Usage: scripts/smoke-test.sh <apk> [demo|api|api-empty]
set -u
APK="$1"
MODE="${2:-demo}"
PKG=com.dinesh.raindrop
OUT="smoke/${SMOKE_PREFIX:-}$MODE"
mkdir -p "$OUT"

# A clean install each time, so one run's sign-in never carries into the next.
adb uninstall "$PKG" > /dev/null 2>&1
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
  grep -E "FATAL|Fatal signal|F DEBUG|beginning of crash|ANR in|SurfaceFlinger.*(abort|crash|died)|system_server|Watchdog|died|lowmemorykiller|E OpenGLRenderer|E RenderThread|Process .* has died|Start proc|$PKG" \
    "$OUT/logcat-stream.txt" | tail -n 120
  echo "--- last lines ---"
  tail -n 60 "$OUT/logcat-stream.txt"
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
