#!/bin/bash
set -euo pipefail
export DYLD_LIBRARY_PATH="$PWD/work/systemui-fix/tools/e2fsroot/e2fsprogs/1.47.4/lib:/opt/homebrew/lib"
D=work/systemui-fix/tools/e2fsroot/e2fsprogs/1.47.4/sbin/debugfs
IMG=work/zh-apps/release-fixed/system.img
CMDS=/tmp/trime-debugfs-commands.txt
: > "$CMDS"
# directories
for d in /system/product/app/Trime /system/product/app/Trime/lib /system/product/app/Trime/lib/arm; do
  {
    echo "mkdir $d"
    echo "sif $d mode 040755"
    echo "sif $d uid 0"
    echo "sif $d gid 0"
    echo "ea_set $d security.selinux u:object_r:system_file:s0"
  } >> "$CMDS"
done
# apk
{
  echo "write work/zh-apps/ime/trime-zh.apk /system/product/app/Trime/Trime.apk"
  echo "sif /system/product/app/Trime/Trime.apk mode 0100644"
  echo "sif /system/product/app/Trime/Trime.apk uid 0"
  echo "sif /system/product/app/Trime/Trime.apk gid 0"
  echo "ea_set /system/product/app/Trime/Trime.apk security.selinux u:object_r:system_file:s0"
} >> "$CMDS"
# native library
{
  echo "write work/zh-apps/ime/librime_jni.so /system/product/lib/librime_jni.so"
  echo "sif /system/product/lib/librime_jni.so mode 0100644"
  echo "sif /system/product/lib/librime_jni.so uid 0"
  echo "sif /system/product/lib/librime_jni.so gid 0"
  echo "ea_set /system/product/lib/librime_jni.so security.selinux u:object_r:system_lib_file:s0"
} >> "$CMDS"
# app lib dir symlink -> product/lib (same layout as LatinIME)
{
  echo "symlink /system/product/app/Trime/lib/arm/librime_jni.so /system/product/lib/librime_jni.so"
  echo "sif /system/product/app/Trime/lib/arm/librime_jni.so mode 0120644"
  echo "sif /system/product/app/Trime/lib/arm/librime_jni.so uid 0"
  echo "sif /system/product/app/Trime/lib/arm/librime_jni.so gid 0"
  echo "ea_set /system/product/app/Trime/lib/arm/librime_jni.so security.selinux u:object_r:system_file:s0"
} >> "$CMDS"
# init service and script
{
  echo "write work/zh-apps/ime/trime-ime.rc /system/etc/init/trime-ime.rc"
  echo "sif /system/etc/init/trime-ime.rc mode 0100644"
  echo "sif /system/etc/init/trime-ime.rc uid 0"
  echo "sif /system/etc/init/trime-ime.rc gid 0"
  echo "ea_set /system/etc/init/trime-ime.rc security.selinux u:object_r:system_file:s0"
  echo "write work/zh-apps/ime/trime-ime-setup.sh /system/etc/trime-ime-setup.sh"
  echo "sif /system/etc/trime-ime-setup.sh mode 0100644"
  echo "sif /system/etc/trime-ime-setup.sh uid 0"
  echo "sif /system/etc/trime-ime-setup.sh gid 0"
  echo "ea_set /system/etc/trime-ime-setup.sh security.selinux u:object_r:system_file:s0"
} >> "$CMDS"
cat "$CMDS" | "$D" -w "$IMG" >/dev/null
echo "injected Trime"
