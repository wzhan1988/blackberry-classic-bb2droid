#!/bin/sh
# SPDX-License-Identifier: Apache-2.0
# Copyright The bb2droid Authors
#
# Builds out/q20-volte.apk from this directory: aapt2 links the manifest and the one vector,
# javac compiles the sources, d8 makes the dex, zipalign and apksigner finish it. No gradle.
#
#   ANDROID_SDK=/path/to/sdk ./build.sh
#
# The SDK needs build-tools (aapt2, d8, zipalign, apksigner) and one platform's android.jar.
# The key is the one in keys/, made on the first run; it is a development key, nothing else.

set -e
here=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK:-/tmp/android-sdk}
BT=$(ls -d "$SDK"/android-* 2>/dev/null | while read -r d; do [ -x "$d/aapt2" ] && echo "$d"; done | head -1)
JAR=$(ls "$SDK"/android-*/android.jar 2>/dev/null | head -1)
JAVAC=${JAVAC:-javac}
KEYTOOL=${KEYTOOL:-keytool}
[ -n "$BT" ] || { echo "no build-tools under $SDK" >&2; exit 1; }
[ -n "$JAR" ] || { echo "no android.jar under $SDK" >&2; exit 1; }

out=${OUT:-/tmp/q20-volte-build}
rm -rf "$out"
mkdir -p "$out/compiled" "$out/gen" "$out/classes" "$out/dex" "$here/out"

"$BT/aapt2" compile --dir "$here/res" -o "$out/compiled/res.zip"
"$BT/aapt2" link -o "$out/unsigned.apk" \
    --manifest "$here/AndroidManifest.xml" \
    -I "$JAR" \
    --java "$out/gen" \
    --min-sdk-version 26 --target-sdk-version 30 \
    "$out/compiled/res.zip"

find "$here/src" "$out/gen" -name '*.java' -print0 > "$out/sources"
xargs -0 "$JAVAC" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" \
    -d "$out/classes" < "$out/sources"

"$BT/d8" --release --lib "$JAR" --min-api 26 --output "$out/dex" \
    $(find "$out/classes" -name '*.class')

(cd "$out/dex" && zip -q -X "$out/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"

ks="$here/keys/q20-volte.jks"
if [ -n "$PLATFORM_PK8" ] && [ -n "$PLATFORM_CERT" ]; then
    "$BT/apksigner" sign --key "$PLATFORM_PK8" --cert "$PLATFORM_CERT" \
        --out "$here/out/q20-volte.apk" "$out/aligned.apk"
else
    if [ ! -f "$ks" ]; then
        mkdir -p "$here/keys"
        "$KEYTOOL" -genkeypair -keystore "$ks" -alias q20 -keyalg RSA -keysize 2048 \
            -validity 10000 -storepass q20volte -keypass q20volte \
            -dname "CN=Q20 VoLTE, OU=dev, O=bb2droid, C=CN" >/dev/null 2>&1
    fi

    "$BT/apksigner" sign --ks "$ks" --ks-pass pass:q20volte --key-pass pass:q20volte \
        --out "$here/out/q20-volte.apk" "$out/aligned.apk"
fi
"$BT/apksigner" verify "$here/out/q20-volte.apk"
ls -l "$here/out/q20-volte.apk"
