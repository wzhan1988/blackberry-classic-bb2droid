#!/bin/bash
set -euo pipefail
APKSIGNER="$HOME/Library/Developer/Xamarin/android-sdk-macosx/build-tools/35.0.0/apksigner"
for n in LineageThemesStub LocalContactsBackup ModuleMetadata BookmarkProvider StatementService; do
  d="work/zh-apps/builds/$n"
  "$APKSIGNER" sign --key work/zh-apps/testkey.pk8 --cert work/zh-apps/testkey.x509.pem --out "$d/signed.apk" "$d/aligned.apk"
  "$APKSIGNER" verify --print-certs "$d/signed.apk" > "$d/verify.txt"
  grep -q "a40da80a59d170caa950cf15c18c454d47a39b26989d8b640ecd745ba71bf5dc" "$d/verify.txt"
  echo "signed with testkey: $n"
done
