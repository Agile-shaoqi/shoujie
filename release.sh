#!/usr/bin/env bash
# One entry point for a local manifest or a GitHub release.
#   ./release.sh             build + tests + local APK verification/latest.json
#   ./release.sh --publish   all of the above + GitHub publish + live verification
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

usage() {
  echo "用法 / Usage: ./release.sh [--local | --publish]"
  echo "  (default)   构建、全量逻辑测试、校验 APK 并生成 dist/latest.json"
  echo "  --publish   再上传 GitHub Release（先通过 ./release.sh 确认测试和校验通过）"
}

MODE="local"
case "${1:-}" in
  ""|--local) ;;
  --publish) MODE="publish" ;;
  -h|--help) usage; exit 0 ;;
  *) usage >&2; exit 2 ;;
esac
if [ "$#" -gt 1 ]; then
  usage >&2
  exit 2
fi

# apksigner.bat on Windows launches java through JAVA_HOME. If the caller only
# has javac on PATH, derive JAVA_HOME; keep the common local JDK as a fallback.
JAVA_HOME_POSIX=""
if [ -n "${JAVA_HOME:-}" ]; then
  if command -v cygpath >/dev/null 2>&1; then
    JAVA_HOME_POSIX="$(cygpath -u "$JAVA_HOME")"
  else
    JAVA_HOME_POSIX="$JAVA_HOME"
  fi
elif command -v javac >/dev/null 2>&1; then
  JAVAC_REAL="$(readlink -f "$(command -v javac)" 2>/dev/null || command -v javac)"
  JAVA_HOME_POSIX="$(cd "$(dirname "$JAVAC_REAL")/.." && pwd)"
elif [ -x "/d/MCLDownload/ext/jre-v64-220420/jdk17/bin/java.exe" ]; then
  JAVA_HOME_POSIX="/d/MCLDownload/ext/jre-v64-220420/jdk17"
fi
if [ -n "$JAVA_HOME_POSIX" ]; then
  if command -v cygpath >/dev/null 2>&1; then
    export JAVA_HOME="$(cygpath -w "$JAVA_HOME_POSIX")"
  else
    export JAVA_HOME="$JAVA_HOME_POSIX"
  fi
  export PATH="$JAVA_HOME_POSIX/bin:$PATH"
fi

PY="${PYTHON:-python3}"

# Build first: run-logic-tests.sh compiles and runs against build/classes.
./build.sh
./tests/run-logic-tests.sh
if [ "$MODE" = "publish" ]; then
  "$PY" tools/release_github.py --publish
else
  "$PY" tools/release_github.py --manifest-only
fi
