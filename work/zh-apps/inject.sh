#!/bin/bash
set -euo pipefail
export DYLD_LIBRARY_PATH="$PWD/work/systemui-fix/tools/e2fsroot/e2fsprogs/1.47.4/lib:/opt/homebrew/lib"
D=work/systemui-fix/tools/e2fsroot/e2fsprogs/1.47.4/sbin/debugfs
IMG=work/zh-apps/release-fixed/system.img
OAT=/tmp/zh-apps-debugfs-commands.txt
: > "$OAT"
replace() {
  local name="$1" remote="$2"
  local src="work/zh-apps/builds/$name/signed.apk"
  [ -f "$src" ] || { echo "missing $src" >&2; exit 1; }
  {
    echo "rm $remote"
    echo "write $src $remote"
    echo "sif $remote mode 0100644"
    echo "sif $remote uid 0"
    echo "sif $remote gid 0"
    echo "ea_set $remote security.selinux u:object_r:system_file:s0"
  } >> "$OAT"
}
replace Mora10Launcher /system_ext/priv-app/Mora10Launcher/Mora10Launcher.apk
replace LineageThemesStub /product/app/LineageThemesStub/LineageThemesStub.apk
replace LocalContactsBackup /product/app/LocalContactsBackup/LocalContactsBackup.apk
replace ModuleMetadata /product/app/ModuleMetadata/ModuleMetadata.apk
replace BluetoothMidiService /system/app/BluetoothMidiService/BluetoothMidiService.apk
replace BookmarkProvider /system/app/BookmarkProvider/BookmarkProvider.apk
replace ExtShared /system/app/ExtShared/ExtShared.apk
replace PacProcessor /system/app/PacProcessor/PacProcessor.apk
replace ProxyHandler /system/priv-app/ProxyHandler/ProxyHandler.apk
replace StatementService /system/priv-app/StatementService/StatementService.apk
replace SimpleDeviceConfig /system_ext/priv-app/SimpleDeviceConfig/SimpleDeviceConfig.apk
cat "$OAT" | "$D" -w "$IMG" >/dev/null
echo "injected $(grep -c '^write ' "$OAT") apks"
