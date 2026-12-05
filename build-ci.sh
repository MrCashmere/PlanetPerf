#!/usr/bin/env bash
# PlanetPerf — no-Gradle APK build for GitHub Actions (Ubuntu)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
BT_VERSION="${BT_VERSION:-35.0.0}"
BT="$SDK/build-tools/$BT_VERSION"
AJAR="$SDK/platforms/android-35/android.jar"
VERSION="${VERSION:-v2.1}"

if [[ -z "$SDK" || ! -f "$AJAR" ]]; then
  echo "::error::Android SDK not found. Set ANDROID_HOME and install platforms;android-35."
  exit 1
fi
if [[ ! -x "$BT/aapt2" ]]; then
  echo "::error::Android build-tools $BT_VERSION not found at $BT"
  exit 1
fi
if ! command -v zip >/dev/null 2>&1; then
  echo "::error::zip is required."
  exit 1
fi

STAGE="${RUNNER_TEMP:-/tmp}/planetperf-build"
BUILD="$STAGE/build"
OUT="$ROOT/out"
rm -rf "$STAGE"
mkdir -p "$BUILD/stubs" "$BUILD/classes" "$BUILD/dex" "$OUT"

echo "== 1/6 compile Xposed stubs =="
mapfile -t STUBS < <(find "$ROOT/stubs/de" -name '*.java' -print)
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options \
  -bootclasspath "$AJAR" -d "$BUILD/stubs" "${STUBS[@]}"

echo "== 2/6 compile app =="
mapfile -t SOURCES < <(find "$ROOT/src/io" -name '*.java' -print)
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options \
  -bootclasspath "$AJAR" -classpath "$BUILD/stubs" -d "$BUILD/classes" "${SOURCES[@]}"

echo "== 3/6 aapt2 =="
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/base.apk" \
  -I "$AJAR" --manifest "$ROOT/AndroidManifest.xml" \
  -A "$ROOT/assets" "$BUILD/res.zip"

echo "== 4/6 d8 =="
mapfile -t CLASSES < <(find "$BUILD/classes" -name '*.class' -print)
"$BT/d8" --release --min-api 26 --lib "$AJAR" --output "$BUILD/dex" "${CLASSES[@]}"

echo "== 5/6 assemble =="
cp "$BUILD/base.apk" "$BUILD/app.unsigned.apk"
zip -q -j "$BUILD/app.unsigned.apk" "$BUILD/dex/classes.dex"
"$BT/zipalign" -f 4 "$BUILD/app.unsigned.apk" "$BUILD/app.aligned.apk"

echo "== 6/6 sign =="
KEYSTORE="$STAGE/release.keystore"
KS_PASS="planetperf"
KEY_ALIAS="planetperf"
KEY_PASS="planetperf"

if [[ -n "${ANDROID_KEYSTORE_BASE64:-}" ]]; then
  printf '%s' "$ANDROID_KEYSTORE_BASE64" | base64 -d > "$KEYSTORE"
  KS_PASS="${ANDROID_KEYSTORE_PASSWORD:?ANDROID_KEYSTORE_PASSWORD is required}"
  KEY_ALIAS="${ANDROID_KEY_ALIAS:-planetperf}"
  KEY_PASS="${ANDROID_KEY_PASSWORD:-$KS_PASS}"
elif [[ "${REQUIRE_RELEASE_SIGNING:-false}" == "true" ]]; then
  echo "::error::Tag releases require ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD secrets."
  exit 1
else
  echo "::warning::No signing secrets set; using an ephemeral CI key. This APK is for testing only."
  keytool -genkeypair -keystore "$KEYSTORE" -alias planetperf \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass planetperf -keypass planetperf \
    -dname "CN=PlanetPerf CI, OU=Mod, O=Open, L=NA, S=NA, C=CN"
fi

FINAL="$OUT/PlanetPerf-${VERSION}.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --out "$FINAL" "$BUILD/app.aligned.apk"
"$BT/apksigner" verify --print-certs "$FINAL"

echo "== done =="
echo "output: $FINAL"
