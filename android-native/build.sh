#!/usr/bin/env bash
set -euo pipefail

# Repeatable pure Android SDK build for ledger · kakeibo (no Gradle/Maven required)
# Requirements: JDK 11+, Android SDK build-tools (34/35+), platform android-34/35+, keytool

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"

# Auto-detect build-tools and platform jar if defaults aren't present
if [[ -n "${BUILD_TOOLS_DIR:-}" ]]; then
  BT="$BUILD_TOOLS_DIR"
elif [[ -d "$SDK/build-tools/35.0.0" ]]; then
  BT="$SDK/build-tools/35.0.0"
else
  LATEST_BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -n1 || true)"
  BT="$LATEST_BT"
fi

if [[ -n "${ANDROID_JAR:-}" ]]; then
  AJAR="$ANDROID_JAR"
elif [[ -f "$SDK/platforms/android-35/android.jar" ]]; then
  AJAR="$SDK/platforms/android-35/android.jar"
else
  AJAR="$(find "$SDK/platforms" -mindepth 2 -maxdepth 2 -name "android.jar" 2>/dev/null | sort -V | tail -n1 || true)"
fi

VERSION="${1:-1.0.1}"
OUT_DIR="$ROOT/build"
KS="${KEYSTORE_PATH:-$OUT_DIR/ledger-debug.jks}"
KS_PASS="${KEYSTORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
KEY_ALIAS="${KEY_ALIAS:-ledgerkey}"

for tool in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" javac keytool python3; do
  if ! command -v "$tool" >/dev/null 2>&1 && [[ ! -x "$tool" ]]; then
    echo "Missing required tool: $tool" >&2
    exit 1
  fi
done

if [[ -z "$AJAR" || ! -f "$AJAR" ]]; then
  echo "Missing Android platform jar under $SDK/platforms" >&2
  exit 1
fi

echo "Using build-tools: $BT"
echo "Using android.jar: $AJAR"

rm -rf "$OUT_DIR/res.zip" "$OUT_DIR/base.apk" "$OUT_DIR/unsigned.apk" "$OUT_DIR/aligned.apk" \
       "$OUT_DIR/gen" "$OUT_DIR/classes" "$OUT_DIR/dex"
mkdir -p "$OUT_DIR/gen" "$OUT_DIR/classes" "$OUT_DIR/dex"

echo "1/6 Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT_DIR/res.zip"

LINK_ARGS=(
  -I "$AJAR"
  --manifest "$ROOT/AndroidManifest.xml"
  --min-sdk-version 26
  --target-sdk-version 34
  --version-name "$VERSION"
  --java "$OUT_DIR/gen"
  --auto-add-overlay
  -o "$OUT_DIR/base.apk"
)
if [[ -n "${VERSION_CODE:-}" ]]; then
  LINK_ARGS+=(--version-code "$VERSION_CODE")
fi

echo "2/6 Linking resources & generating R.java..."
"$BT/aapt2" link "${LINK_ARGS[@]}" "$OUT_DIR/res.zip"

echo "3/6 Compiling Java sources (target bytecode 11)..."
find "$ROOT/src" "$OUT_DIR/gen" -name "*.java" > "$OUT_DIR/sources.txt"
javac --release 11 -cp "$AJAR" -d "$OUT_DIR/classes" @"$OUT_DIR/sources.txt"

echo "4/6 Converting bytecode to DEX with d8..."
"$BT/d8" --release --min-api 26 --lib "$AJAR" --output "$OUT_DIR/dex" \
  $(find "$OUT_DIR/classes" -name "*.class")

echo "5/6 Packaging & zipaligning APK..."
cp "$OUT_DIR/base.apk" "$OUT_DIR/unsigned.apk"
python3 - <<PYEOF
import zipfile
with zipfile.ZipFile("$OUT_DIR/unsigned.apk", "a") as z:
    z.write("$OUT_DIR/dex/classes.dex", "classes.dex", compress_type=zipfile.ZIP_STORED)
PYEOF
"$BT/zipalign" -f -p 4 "$OUT_DIR/unsigned.apk" "$OUT_DIR/aligned.apk"

if [[ ! -f "$KS" ]]; then
  echo "Generating local debug keystore at $KS..."
  keytool -genkeypair -keystore "$KS" -storepass "$KS_PASS" -alias "$KEY_ALIAS" \
    -keypass "$KEY_PASS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Ledger Kakeibo,O=Ledger,C=IN" >/dev/null 2>&1
fi

OUT_APK="$OUT_DIR/ledger-kakeibo-v${VERSION}.apk"
echo "6/6 Signing APK (V1 + V2 + V3) -> $OUT_APK"
"$BT/apksigner" sign \
  --ks "$KS" \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" \
  --min-sdk-version 26 \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$OUT_DIR/aligned.apk"

"$BT/apksigner" verify --min-sdk-version 21 "$OUT_APK"
"$BT/zipalign" -c 4 "$OUT_APK"
ls -lh "$OUT_APK"
echo "Done: $OUT_APK"
