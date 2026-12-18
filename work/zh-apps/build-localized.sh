#!/bin/bash
set -euo pipefail
ROOT="$PWD"
APK_TOOL="$ROOT/work/systemui-fix/tools/apktool.jar"
APKSIGNER="$HOME/Library/Developer/Xamarin/android-sdk-macosx/build-tools/35.0.0/apksigner"
ZIPALIGN="$HOME/Library/Developer/Xamarin/android-sdk-macosx/build-tools/35.0.0/zipalign"
AAPT2="$HOME/Library/Developer/Xamarin/android-sdk-macosx/build-tools/35.0.0/aapt2"
KEY="$ROOT/work/systemui-fix/keys/platform.pk8"
CERT="$ROOT/work/systemui-fix/keys/platform.x509.pem"
OUT="$ROOT/work/zh-apps/builds"
APKS="$ROOT/work/zh-apps/apks"
TRANS="$ROOT/work/zh-apps/translations"
mkdir -p "$OUT"

build_one() {
  name="$1"; apk="$2"; trans="$3"
  dir="$OUT/$name"
  rm -rf "$dir"
  mkdir -p "$dir"
  java -jar "$APK_TOOL" d -f -s -o "$dir/decoded" "$APKS/$apk" >"$dir/decode.log" 2>&1
  mkdir -p "$dir/decoded/res/values-zh-rCN"
  cp "$TRANS/$trans/strings.xml" "$dir/decoded/res/values-zh-rCN/strings.xml"
  java -jar "$APK_TOOL" b -f -o "$dir/unsigned.apk" "$dir/decoded" >"$dir/build.log" 2>&1
  "$ZIPALIGN" -f -p 4 "$dir/unsigned.apk" "$dir/aligned.apk"
  "$APKSIGNER" sign --key "$KEY" --cert "$CERT" --out "$dir/signed.apk" "$dir/aligned.apk"
  "$APKSIGNER" verify --print-certs "$dir/signed.apk" >"$dir/verify.txt"
  grep -q "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8" "$dir/verify.txt"
  "$AAPT2" dump resources "$dir/signed.apk" >"$dir/resources.txt"
  grep -q "zh-rCN" "$dir/resources.txt"
  echo "OK $name $(stat -f%z "$dir/signed.apk") bytes"
}

build_one Mora10Launcher system_ext__priv-app__Mora10Launcher__Mora10Launcher.apk mora
build_one LineageThemesStub product__app__LineageThemesStub__LineageThemesStub.apk LineageThemesStub
build_one LocalContactsBackup product__app__LocalContactsBackup__LocalContactsBackup.apk LocalContactsBackup
build_one ModuleMetadata product__app__ModuleMetadata__ModuleMetadata.apk ModuleMetadata
build_one BluetoothMidiService system__app__BluetoothMidiService__BluetoothMidiService.apk BluetoothMidiService
build_one BookmarkProvider system__app__BookmarkProvider__BookmarkProvider.apk BookmarkProvider
build_one ExtShared system__app__ExtShared__ExtShared.apk ExtShared
build_one PacProcessor system__app__PacProcessor__PacProcessor.apk PacProcessor
build_one ProxyHandler system__priv-app__ProxyHandler__ProxyHandler.apk ProxyHandler
build_one StatementService system__priv-app__StatementService__StatementService.apk StatementService
build_one SimpleDeviceConfig system_ext__priv-app__SimpleDeviceConfig__SimpleDeviceConfig.apk SimpleDeviceConfig
