#!/usr/bin/env bash
# AndroidNSExporter build without Gradle:
# aapt2 + javac + d8 + zipalign + apksigner.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android-sdk}}"
BT_VERSION="${BUILD_TOOLS_VERSION:-android-37.0}"
BT="$SDK/build-tools/$BT_VERSION"
PLATFORM_VERSION="${ANDROID_PLATFORM:-android-36}"
PLATFORM="$SDK/platforms/$PLATFORM_VERSION/android.jar"

# On ARM Linux the x86_64 SDK tools need qemu. Export QEMU="" to force native.
if [ -z "${QEMU+x}" ]; then
    case "$(uname -m)" in
        aarch64|arm64) QEMU="qemu-x86_64-static" ;;
        *) QEMU="" ;;
    esac
fi
if [ -n "$QEMU" ]; then
    AAPT2="$QEMU $BT/aapt2"
    ZIPALIGN="$QEMU $BT/zipalign"
else
    AAPT2="$BT/aapt2"
    ZIPALIGN="$BT/zipalign"
fi

BUILD="$ROOT/build"
DIST="$ROOT/dist"
VERSION="0.9.2"
OUT="$DIST/AndroidNSExporter-$VERSION.apk"

KEYSTORE="${KEYSTORE:-$HOME/.android/androidnsexporter.p12}"
KS_STORE_PASS_FILE="${KS_STORE_PASS_FILE:-$HOME/.android/androidnsexporter.storepass}"
KS_KEY_PASS_FILE="${KS_KEY_PASS_FILE:-$HOME/.android/androidnsexporter.keypass}"
ALIAS="${KS_ALIAS:-androidnsexporter}"

if [ ! -f "$KEYSTORE" ]; then
    echo "Keystore not found: $KEYSTORE" >&2
    echo "Set KEYSTORE, KS_STORE_PASS_FILE and KS_KEY_PASS_FILE." >&2
    exit 1
fi
if [ ! -f "$KS_STORE_PASS_FILE" ] || [ ! -f "$KS_KEY_PASS_FILE" ]; then
    echo "Signing password files not found. Set KS_STORE_PASS_FILE and KS_KEY_PASS_FILE." >&2
    exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$DIST"

echo "== compile resources =="
$AAPT2 compile --dir "$ROOT/res" -o "$BUILD/resources.zip"

echo "== link resources + manifest =="
$AAPT2 link \
    -I "$PLATFORM" \
    --manifest "$ROOT/AndroidManifest.xml" \
    --java "$BUILD/gen" \
    -o "$BUILD/app-unaligned.apk" \
    "$BUILD/resources.zip"

echo "== compile Java =="
javac -source 8 -target 8 -bootclasspath "$PLATFORM" -d "$BUILD/classes" \
    $(find "$ROOT/src" "$BUILD/gen" -name '*.java')

echo "== dex =="
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$BUILD/dex" \
    $(find "$BUILD/classes" -name '*.class')

echo "== package =="
cp "$BUILD/app-unaligned.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -u "$BUILD/unsigned.apk" classes.dex)

echo "== align =="
$ZIPALIGN -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "== sign =="
"$BT/apksigner" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$ALIAS" \
    --ks-pass "file:$KS_STORE_PASS_FILE" \
    --key-pass "file:$KS_KEY_PASS_FILE" \
    --out "$OUT" \
    "$BUILD/aligned.apk"

echo "== verify =="
"$BT/apksigner" verify --verbose --print-certs "$OUT"

echo "OK: $OUT"
