#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
PY="${PYTHON:-python3}"
SDK="${ANDROID_SDK:-/usr/lib/android-sdk}"
if [ ! -d "$SDK/platforms" ] && [ -d "/d/AndroidSdk/platforms" ]; then
  SDK="/d/AndroidSdk"
fi
CP_SEP=":"
if command -v cygpath >/dev/null 2>&1; then
  # Windows JDK needs ';' between classpath entries and native paths.
  SDK="$(cygpath -u "$SDK")"
  PLATFORM="$(cygpath -w "$SDK/platforms/android-33/android.jar")"
  CP_SEP=";"
else
  PLATFORM="$SDK/platforms/android-33/android.jar"
fi
if [ ! -d build/classes ]; then
  echo "build/classes missing; run ./build.sh first" >&2
  exit 1
fi
rm -rf build/test-classes && mkdir -p build/test-classes
javac --release 8 -encoding UTF-8 -classpath "build/classes${CP_SEP}$PLATFORM" -d build/test-classes tests/*.java
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" RecurrenceTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" BackupCryptoTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" IcsCodecTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" GrowthTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" SessionRecoveryTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" QuietModeTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" PowerPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" GrowthGoalPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" ReviewInsightPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" NextUpgradePolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" PlanCarryPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" FocusBoundaryPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" YearBookPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" RoutineDayPolicyTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" com.shoujie.app.AutoBackupTest
java -cp "build/test-classes${CP_SEP}build/classes${CP_SEP}$PLATFORM" com.shoujie.app.UpdatePolicyTest
"$PY" tests/test_migration.py
"$PY" tests/release_tool_test.py
"$PY" tests/ui_audit.py
"$PY" tests/translation_audit.py
"$PY" tests/design_audit.py
"$PY" tests/visual_polish_test.py
"$PY" tests/growth_asset_check.py
