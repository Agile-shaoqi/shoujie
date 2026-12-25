#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

SDK="${ANDROID_SDK:-/usr/lib/android-sdk}"
if [ ! -d "$SDK/platforms" ] && [ -d "/d/AndroidSdk/platforms" ]; then
  SDK="/d/AndroidSdk"
fi
if command -v cygpath >/dev/null 2>&1; then
  SDK="$(cygpath -u "$SDK")"
fi
BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
PLATFORM_JAR="$SDK/platforms/android-33/android.jar"
AAPT2="${AAPT2:-$BUILD_TOOLS/aapt2.exe}"
if [ -z "${AIDL:-}" ]; then
  AIDL="$BUILD_TOOLS/aidl.exe"
  if [ ! -x "$AIDL" ]; then
    AIDL="$(ls -d "$SDK"/build-tools/*/aidl.exe 2>/dev/null | sort -V | tail -n 1 || true)"
  fi
fi
ZIPALIGN="${ZIPALIGN:-$BUILD_TOOLS/zipalign.exe}"
APKSIGNER="${APKSIGNER:-$BUILD_TOOLS/apksigner.bat}"
PYTHON="${PYTHON:-python3}"
KEYSTORE="${SHOUJIE_KEYSTORE:-$ROOT/keystore.jks}"
KEY_ALIAS="${SHOUJIE_KEY_ALIAS:-shoujie}"
KEY_PASS="${SHOUJIE_KEY_PASS:-}"
if [ ! -f "$KEYSTORE" ]; then
  echo "Keystore not found: $KEYSTORE" >&2
  echo "Set SHOUJIE_KEYSTORE and SHOUJIE_KEY_PASS, or use the original keystore in the project root." >&2
  exit 1
fi
if [ -z "$KEY_PASS" ]; then
  if ! KEY_PASS="$("$PYTHON" "$ROOT/tools/signing_store.py" --print-password 2>/dev/null)"; then
    echo "Signing password is not configured for this Windows user." >&2
    echo "Run: \"$PYTHON\" tools/signing_store.py --store-password" >&2
    echo "CI / other machines: set SHOUJIE_KEY_PASS (and optionally SHOUJIE_KEYSTORE, SHOUJIE_KEY_ALIAS)." >&2
    exit 1
  fi
fi
VERSION_FILE="$ROOT/version.properties"
if [ ! -f "$VERSION_FILE" ]; then
  echo "version.properties not found" >&2
  exit 1
fi
VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' "$VERSION_FILE" | tr -d '\r' | head -n 1)"
VERSION_CODE="$(sed -n 's/^VERSION_CODE=//p' "$VERSION_FILE" | tr -d '\r' | head -n 1)"
if [ -z "$VERSION_NAME" ] || ! [[ "$VERSION_NAME" =~ ^[0-9A-Za-z._-]+$ ]]; then
  echo "version.properties has invalid VERSION_NAME" >&2
  exit 1
fi
if ! [[ "$VERSION_CODE" =~ ^[0-9]+$ ]]; then
  echo "version.properties has invalid VERSION_CODE" >&2
  exit 1
fi
APK_NAME="shoujie-${VERSION_NAME}.apk"
R8_JAR="${R8_JAR:-$ROOT/tools/r8.jar}"
if [ ! -f "$R8_JAR" ] && [ -f "/root/workspace/tools/r8.jar" ]; then
  R8_JAR=/root/workspace/tools/r8.jar
fi
SHIZUKU_API_JAR="$ROOT/libs/shizuku/shizuku-api-13.1.5.jar"
SHIZUKU_PROVIDER_JAR="$ROOT/libs/shizuku/shizuku-provider-13.1.5.jar"
SHIZUKU_AIDL_JAR="$ROOT/libs/shizuku/shizuku-aidl-13.1.5.jar"
SHIZUKU_SHARED_JAR="$ROOT/libs/shizuku/shizuku-shared-13.1.5.jar"

rm -rf build
mkdir -p build/gen build/classes build/dex build/apk dist

echo "[1/8] compile resources"
"$AAPT2" compile --dir src/main/res -o build/res.zip

echo "[2/8] link resources"
"$AAPT2" link \
  -I "$PLATFORM_JAR" \
  --manifest src/main/AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 23 \
  --target-sdk-version 33 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  -o build/base-unsigned.apk \
  build/res.zip

echo "[3/8] compile aidl"
AIDL_SRC="src/main/aidl"
AIDL_GEN="build/gen"
AIDL_INPUT="src/main/aidl/com/shoujie/app/IAccessibilityRepair.aidl"
if command -v cygpath >/dev/null 2>&1; then
  # Windows build-tools aidl rejects forward slashes in -I paths.
  AIDL_SRC="$(cygpath -w "$AIDL_SRC")"
  AIDL_GEN="$(cygpath -w "$AIDL_GEN")"
  AIDL_INPUT="$(cygpath -w "$AIDL_INPUT")"
fi
"$AIDL" -I "$AIDL_SRC" -o "$AIDL_GEN" "$AIDL_INPUT"

echo "[4/8] compile java"
find src/main/java build/gen -name '*.java' > build/sources.txt
# Windows javac needs native paths and ';' separators. Convert each entry
# separately: cygpath -p mangles a colon-separated list on this setup.
JAVAC_CLASSPATH=""
for jar in "$PLATFORM_JAR" "$SHIZUKU_API_JAR" "$SHIZUKU_PROVIDER_JAR" "$SHIZUKU_AIDL_JAR" "$SHIZUKU_SHARED_JAR"; do
  if command -v cygpath >/dev/null 2>&1; then
    jar="$(cygpath -w "$jar")"
    CP_SEP=";"
  else
    CP_SEP=":"
  fi
  JAVAC_CLASSPATH="${JAVAC_CLASSPATH:+$JAVAC_CLASSPATH$CP_SEP}$jar"
done
javac --release 8 -encoding UTF-8 \
  -classpath "$JAVAC_CLASSPATH" \
  -d build/classes \
  @build/sources.txt

echo "[5/8] dex"
jar cf build/classes.jar -C build/classes .
java -cp "$R8_JAR" com.android.tools.r8.D8 \
  --min-api 23 \
  --lib "$PLATFORM_JAR" \
  --output build/dex \
  build/classes.jar "$SHIZUKU_API_JAR" "$SHIZUKU_PROVIDER_JAR" "$SHIZUKU_AIDL_JAR" "$SHIZUKU_SHARED_JAR"

echo "[6/8] package"
cp build/base-unsigned.apk build/combined-unsigned.apk
# Add dex without unpacking/repacking: repacking would deflate resources.arsc,
# which Android 11+ rejects (resources.arsc must remain uncompressed and aligned).
for dex in build/dex/classes*.dex; do
  "$PYTHON" tools/apkzip.py add-file build/combined-unsigned.apk "$dex" "$(basename "$dex")"
done
if [ -d src/main/assets ]; then
  "$PYTHON" tools/apkzip.py add-dir build/combined-unsigned.apk src/main/assets assets
fi

echo "[7/8] align and sign"
"$ZIPALIGN" -f -p 4 build/combined-unsigned.apk build/aligned.apk
export SHOUJIE_SIGN_PASS_IMPORT="$KEY_PASS"
unset KEY_PASS
"$APKSIGNER" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:SHOUJIE_SIGN_PASS_IMPORT \
  --key-pass env:SHOUJIE_SIGN_PASS_IMPORT \
  --out "dist/${APK_NAME}" \
  build/aligned.apk
unset SHOUJIE_SIGN_PASS_IMPORT

echo "[8/8] verify"
"$APKSIGNER" verify --verbose "dist/${APK_NAME}"
ls -lh "dist/${APK_NAME}"
