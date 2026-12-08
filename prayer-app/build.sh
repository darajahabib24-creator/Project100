#!/usr/bin/env bash
# Builds the prayer-times APK with the Android SDK build-tools (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"

ANDROID_HOME="${ANDROID_HOME:-/home/runner/android-sdk}"
BT="$ANDROID_HOME/build-tools/35.0.0"
PLAT="$ANDROID_HOME/platforms/android-34/android.jar"
BUILD=build
DIST=dist

mkdir -p "$DIST" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"
rm -f "$BUILD/unsigned.apk" "$BUILD/aligned.apk" "$BUILD/dex/classes.dex"

echo "[1/5] compiling resources and manifest"
"$BT/aapt2" compile res/layout/activity_main.xml res/layout/activity_quran.xml res/layout/activity_reader.xml res/values/arrays.xml res/drawable/ic_notification.xml \
  -o "$BUILD/resources.zip"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" -I "$PLAT" \
  --manifest AndroidManifest.xml \
  -R "$BUILD/resources.zip" --auto-add-overlay \
  --java "$BUILD/gen" --min-sdk-version 26 --target-sdk-version 34 -A assets

echo "[2/5] compiling Java"
find src -name '*.java' > "$BUILD/sources.txt"
find "$BUILD/gen" -name 'R.java' >> "$BUILD/sources.txt"
javac -source 11 -target 11 -classpath "$PLAT" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[3/5] converting to DEX"
"$BT/d8" --lib "$PLAT" --min-api 26 --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "[4/5] packaging and aligning"
( cd "$BUILD" && zip -q -j unsigned.apk dex/classes.dex )
"$BT/zipalign" -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[5/5] signing"
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -v -keystore debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Debug, OU=Mobile, O=Dev, L=London, C=GB" >/dev/null
fi
"$BT/apksigner" sign \
  --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out "$DIST/prayer-times.apk" "$BUILD/aligned.apk"

echo
echo "Built: $DIST/prayer-times.apk"
"$BT/apksigner" verify --print-certs "$DIST/prayer-times.apk" | head -4
