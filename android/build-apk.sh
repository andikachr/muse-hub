#!/usr/bin/env bash
# Pipa build manual Muse Hub Android — 6 tahap, TANPA Gradle.
# Gradle tidak bisa dipakai di VM ini (daemon loopback korup), jadi APK
# dibangun langsung dari perkakas SDK: aapt2 -> javac -> d8 -> gabung dex
# -> zipalign -> apksigner. Skrip ini orisinal milik proyek ini.
#
# Nomor versi hidup di sini (VERSION_CODE / VERSION_NAME di bawah).
# Naikkan VERSION_CODE tiap kirim supaya instal timpa selalu naik.
set -euo pipefail
cd "$(dirname "$0")"

VERSION_CODE=9
VERSION_NAME="1.7.1"
PACKAGE="id.gegevision.musehub"

SDK="${ANDROID_SDK:-$HOME/workspace/tools/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJAR="$SDK/platforms/android-34/android.jar"
KEYSTORE="$(pwd)/debug.keystore"

B="build/manual"
OUT="app/build/outputs/apk/debug"
rm -rf "$B"
mkdir -p "$B/gen" "$B/classes" "$B/dex" "$OUT"

# Keystore debug tetap: dibuat sekali, dipakai semua versi (instal timpa aman).
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Muse Hub Debug,O=Gege Vision,C=ID" >/dev/null 2>&1
fi

echo "[1/6] aapt2 compile + link"
# Manifest sumber tanpa atribut package; suntik ke salinan kerja.
sed "s|<manifest |<manifest package=\"$PACKAGE\" |" \
    app/src/main/AndroidManifest.xml > "$B/AndroidManifest.xml"
"$BT/aapt2" compile --dir app/src/main/res -o "$B/res.zip"
"$BT/aapt2" link -o "$B/app-unsigned.apk" \
    -I "$AJAR" \
    --manifest "$B/AndroidManifest.xml" \
    --java "$B/gen" \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME" \
    "$B/res.zip"

echo "[2/6] javac"
find app/src/main/java "$B/gen" -name '*.java' > "$B/sources.txt"
javac --release 8 -encoding UTF-8 -cp "$AJAR" -d "$B/classes" @"$B/sources.txt"

echo "[3/6] d8"
(cd "$B/classes" && jar cf "../app-classes.jar" .)
"$BT/d8" --min-api 28 --lib "$AJAR" --output "$B/dex" "$B/app-classes.jar"

echo "[4/6] gabung classes.dex ke APK dasar"
python3 - "$B/app-unsigned.apk" "$B/dex/classes.dex" <<'PY'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
PY

echo "[5/6] zipalign"
"$BT/zipalign" -f 4 "$B/app-unsigned.apk" "$B/app-aligned.apk"

echo "[6/6] apksigner sign + verify"
"$BT/apksigner" sign \
    --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
    --out "$OUT/app-debug.apk" "$B/app-aligned.apk"
"$BT/apksigner" verify "$OUT/app-debug.apk"

echo "SELESAI: $OUT/app-debug.apk"
ls -la "$OUT/app-debug.apk"
