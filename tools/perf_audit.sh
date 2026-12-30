#!/usr/bin/env bash
# Repeatable cold-start, memory, frame and idle-battery audit for a connected device.
# Usage: ADB=/path/to/adb tools/perf_audit.sh [seconds=30]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
ADB="${ADB:-adb}"
SECONDS_TO_WATCH="${1:-30}"
OUT="${PERF_OUT:-$ROOT/design-review/qa/perf-audit-$(date +%Y%m%d-%H%M%S)}"
mkdir -p "$OUT"

echo "[1/6] cold starts (3 runs)"
for i in 1 2 3; do
  "$ADB" shell am force-stop com.shoujie.app
  "$ADB" shell am start -W -S -n com.shoujie.app/.MainActivity > "$OUT/launch-$i.txt"
  sleep 1
done

echo "[2/6] memory snapshot"
"$ADB" shell dumpsys meminfo com.shoujie.app > "$OUT/meminfo.txt"

echo "[3/6] frame stats (idle + two swipes)"
"$ADB" shell dumpsys gfxinfo com.shoujie.app reset >/dev/null 2>&1 || true
"$ADB" shell input swipe 540 1600 540 800 350 || true
sleep 1
"$ADB" shell input swipe 540 800 540 1600 350 || true
sleep 1
"$ADB" shell dumpsys gfxinfo com.shoujie.app > "$OUT/gfxinfo.txt"

echo "[4/6] idle battery watch for ${SECONDS_TO_WATCH}s"
"$ADB" shell dumpsys batterystats --reset >/dev/null 2>&1 || true
sleep "$SECONDS_TO_WATCH"
"$ADB" shell dumpsys batterystats com.shoujie.app > "$OUT/batterystats.txt"

echo "[5/6] crash scan"
"$ADB" logcat -d -v brief > "$OUT/logcat.txt"
if grep -q "Process: com.shoujie.app," "$OUT/logcat.txt"; then
  echo "FATAL EXCEPTION for com.shoujie.app found" >&2
  exit 1
fi

echo "[6/6] summary"
{
  echo "# Shoujie performance audit ($(date '+%Y-%m-%d %H:%M:%S'))"
  echo
  echo "## Cold start"
  grep -hE "TotalTime:|WaitTime:" "$OUT"/launch-*.txt || true
  echo
  echo "## Memory"
  grep -E "TOTAL PSS:|TOTAL RSS:|Java Heap:|Native Heap:" "$OUT/meminfo.txt" | head -n 8 || true
  echo
  echo "## Frames"
  grep -E "Total frames rendered:|Janky frames:|50th percentile:|90th percentile:|95th percentile:|99th percentile:" "$OUT/gfxinfo.txt" | head -n 8 || true
  echo
  echo "## Battery / wakelocks"
  grep -E "Estimated power use|Capacity:|Screen on:|Uid u0a.*com.shoujie|Wake lock|background" "$OUT/batterystats.txt" | head -n 18 || true
  echo
  echo "Raw output: $OUT"
} > "$OUT/summary.md"
cat "$OUT/summary.md"
