#!/usr/bin/env bash
# Muse Multi Mobile — manual APK build pipeline (no Gradle).
#
# Kenapa manual? Di VM ini koneksi loopback TCP proses Java diintersep
# runtime (klien membaca banner "muse:..."), sehingga protokol
# client<->daemon Gradle selalu korup. Pipeline ini hanya memakai
# operasi berkas lokal: javac -> d8 -> aapt2 -> zipalign -> apksigner.
#
# Prasyarat (terpasang di ~/workspace/tools/):
#   - JDK 17 (apt openjdk-17-jdk-headless)
#   - Android SDK: platforms/android-34, build-tools/34.0.0
#   - libs/webkit-classes.jar  (dari androidx.webkit:webkit:1.11.0 AAR,
#     https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/1.11.0/webkit-1.11.0.aar)
#   - libs/annotation.jar      (androidx.annotation:annotation:1.2.0)
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJAR="$SDK/platforms/android-34/android.jar"
B="build-manual"
OUT_NAME="MuseMulti-Mobile-v0.1.apk"

mkdir -p "$B/classes" "$B/dex" libs

echo "== javac =="
find app/src/main/java -name '*.java' > "$B/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 \
  -cp "$AJAR:libs/webkit-classes.jar:libs/annotation.jar" \
  -d "$B/classes" @"$B/sources.txt"

echo "== d8 =="
jar cf "$B/app-classes.jar" -C "$B/classes" .
"$BT/d8" --lib "$AJAR" --classpath libs/annotation.jar \
  --output "$B/dex" "$B/app-classes.jar" libs/webkit-classes.jar

echo "== aapt2 link =="
"$BT/aapt2" link -o "$B/app-unsigned.apk" \
  -I "$AJAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --rename-manifest-package com.gegevision.musemulti \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 1 --version-name 0.1

echo "== add classes.dex =="
(cd "$B/dex" && python3 -c "
import zipfile
z = zipfile.ZipFile('../app-unsigned.apk', 'a', zipfile.ZIP_DEFLATED)
z.write('classes.dex', 'classes.dex')
z.close()
")

echo "== zipalign =="
"$BT/zipalign" -f -p 4 "$B/app-unsigned.apk" "$B/app-aligned.apk"

echo "== sign (debug key) =="
KS="$B/debug.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$B/$OUT_NAME" "$B/app-aligned.apk"

echo "== verify =="
"$BT/apksigner" verify --print-certs "$B/$OUT_NAME" | head -4
"$BT/aapt2" dump badging "$B/$OUT_NAME" | head -4
ls -la "$B/$OUT_NAME"
echo "DONE: $B/$OUT_NAME"
