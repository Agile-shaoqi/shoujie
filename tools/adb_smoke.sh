#!/usr/bin/env bash
# Install the release APK on an attached device/emulator and run a repeatable launch smoke check.
# Usage: ADB=/path/to/adb tools/adb_smoke.sh [path/to/shoujie.apk]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
ADB="${ADB:-adb}"
APK="${1:-}"
if [ -z "$APK" ]; then
  VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' version.properties | tr -d '\r' | head -n 1)"
  APK="$ROOT/dist/shoujie-${VERSION_NAME}.apk"
fi
if [ ! -f "$APK" ]; then
  echo "APK not found: $APK" >&2
  exit 1
fi
OUT="${SMOKE_OUT:-$ROOT/design-review/qa/adb-smoke-$(date +%Y%m%d-%H%M%S)}"
mkdir -p "$OUT"

echo "[1/7] install $APK"
"$ADB" install -r -g "$APK" > "$OUT/install.log" 2>&1

echo "[2/7] cold-launch MainActivity"
"$ADB" shell am force-stop com.shoujie.app
"$ADB" logcat -c >/dev/null 2>&1 || true
"$ADB" shell am start -W -S -n com.shoujie.app/.MainActivity > "$OUT/launch.txt"
sleep 2

echo "[3/7] process and resumed activity"
"$ADB" shell pidof com.shoujie.app > "$OUT/pid.txt"
if [ ! -s "$OUT/pid.txt" ]; then
  echo "app process is not running after launch" >&2
  exit 1
fi
"$ADB" shell dumpsys activity activities > "$OUT/activities.txt"
if ! grep -q "ResumedActivity.*com.shoujie.app" "$OUT/activities.txt"; then
  echo "MainActivity is not resumed" >&2
  exit 1
fi

echo "[4/7] screenshot and accessibility tree"
"$ADB" exec-out screencap -p > "$OUT/home.png"
"$ADB" shell uiautomator dump /sdcard/shoujie-smoke.xml > "$OUT/uiautomator.txt" 2>&1 || true
"$ADB" pull /sdcard/shoujie-smoke.xml "$OUT/ui.xml" >/dev/null 2>&1 || true

echo "[5/7] memory snapshot"
"$ADB" shell dumpsys meminfo com.shoujie.app > "$OUT/meminfo.txt"

echo "[6/7] crash scan"
"$ADB" logcat -d -v brief > "$OUT/logcat.txt"
if grep -q "Process: com.shoujie.app," "$OUT/logcat.txt"; then
  echo "FATAL EXCEPTION for com.shoujie.app found in logcat" >&2
  exit 1
fi

echo "[7/7] pass"
echo "smoke output: $OUT"
grep -E "Status:|LaunchState:|TotalTime:|WaitTime:" "$OUT/launch.txt" || true
grep -E "TOTAL PSS:|TOTAL RSS:" "$OUT/meminfo.txt" | head -n 2 || true
