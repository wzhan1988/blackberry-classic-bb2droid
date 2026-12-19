# 修复说明（dev 电话镜像 / WiFi / 移动数据 / 语音 / 构建）

本文记录本轮在 BlackBerry Classic (Q20) 上使用 bb2droid LineageOS 18.1 dev 电话镜像时
定位并修复的问题、验证结果与注意事项。源码/补丁位于 `work/zh-source/`。

## 1. WiFi 打不开（bcmdhd NVRAM 下载失败）

### 现象与根因

- `wlan0` 存在但 `svc wifi enable` 后一直关闭；`dmesg` 报：
  - `_dhdsdio_download_firmware: dongle nvram file download failed`
  - `dhd_open : wl_android_wifi_on failed (-35)`
- `/mnt/vendor/q20-firmware/` 有 `bcmdhd_sta.bin`，但没有 `nvram_net.txt`；
  `getprop vendor.q20.firmware.wifi_cal` 为 `differs`。
- 本机固件区（`/dev/block/dm-3`，前 4096 字节为槽位表）中的 `wifi-cal` 为：

  ```text
  wifi-cal 04456394b09e2a887ddb8261d203038e254a4ba96afebaa79c3c2295ad4a7067 1831
  ```

  而镜像的 `q20-firmware.txt` 只列了 `classicrow_7` 变体
  （`87f76029ea4899fdf42819d473dad524ba968a509c17cff8f040a30c1c942225 1831`）。
  因哈希不匹配，`q20-boot.sh firmware-import` 拒绝导入校准文件，
  `wifi-mac` 也就没有生成 `/data/vendor/wifi/q20-nvram_net.txt` 和写入
  `nvram_path`，最终固件下载失败。

### 修复

源码侧（`patches/0005-device-tree-wifi-cal-and-data-default.patch`）在
`device/blackberry/classic/wifi/q20-firmware.txt` 中追加本机变体的 `wifi-cal` 行；
同步到手机 `/vendor/etc/q20-firmware.txt` 后执行：

```sh
mount -o remount,rw /vendor
# 追加 wifi-cal 04456394... 1831 行（补丁方式或直接编辑）
mount -o remount,rw /mnt/vendor/q20-firmware
# 从 /dev/block/dm-3 的 offset 409600 取 1831 字节到 nvram_net.txt，
# 或直接重新执行 q20-boot.sh firmware-import
sh /vendor/bin/q20-boot.sh firmware-import
sh /vendor/bin/q20-boot.sh wifi-mac
sync
```

之后启动 WiFi：

```sh
svc wifi enable
```

### 验证

- `getprop vendor.q20.firmware.wifi_cal` → `ok`
- `/mnt/vendor/q20-firmware/nvram_net.txt` 存在，`nvram_path` 指向
  `/data/vendor/wifi/q20-nvram_net.txt`
- `wlan0` 启动并自动连接已保存 WiFi，扫描列表正常，上网正常。
- 若更换到其他硬件变体的 Q20，请按相同方法检查 `/dev/block/dm-3` 槽位表头，
  把实际 `wifi-cal` 的哈希/大小加入 `q20-firmware.txt`；不要直接套用该哈希。

## 2. 移动数据默认打不开（dev RIL 的 data hold）

### 根因

- 日志：`Q20RIL: setup_data_call: data held (vendor.q20.ril.data /
  ro.vendor.q20.ril.data_default); answered with a temporary failure, retry in 60 s;
  nothing sent to the modem`
- 上游 dev RIL 默认把数据连接 hold 住（避免开机第一分钟 A2/BAM 接管与数据冲突），
  即使 APN 正常、`mobile_data=1`，`rmnet0` 也不会建立。

### 修复

临时放行（重启失效）：

```sh
setprop vendor.q20.ril.data on
svc data disable
svc data enable
```

持久化：把 `/vendor/build.prop` 中
`ro.vendor.q20.ril.data_default=hold` 改为 `on`，并 `sync`；
源码侧对应 `device/blackberry/classic/telephony/telephony.prop`（已包含在补丁 0005 中）。
保持默认开启后，开机即可按系统设置自动建立数据连接。
如需恢复 hold：`setprop vendor.q20.ril.data hold`。

### 验证

- `settings get global mobile_data` → `1`
- `ip addr show rmnet0` 获得运营商内网地址，`ping 223.5.5.5` 成功。
- 旧 userdata 初次启动时 `telephony.db` 可能只有 Emergency APN；新镜像自带
  `/system/product/etc/apns-conf.xml`，APN 载入后当前 APN 列表可见中国移动 APN。
  如仍无 APN，可在 设置→移动网络→接入点名称 重置为默认。

## 3. 为什么能收发短信、能上网，但打不了电话

- Q20 硬件/固件不支持 VoLTE；LTE 下语音通话需要 CSFB 回落到 2G/GSM。
- 实测 modem 状态：LTE 已注册、`cs=attached`、`ps=attached`、`domain=cs_ps`，
  但强制 GSM（停 RIL → `/data/local/tmp/qmi-query mode -d /dev/smdcntl0 gsm`
  → 启 RIL）后约 80 秒内搜不到任何 2G 服务，随后恢复 `auto` 20 秒内 LTE 重新注册。
- 结果：短信（LTE/SGs）和数据正常；呼出停在 `DIALING`、呼入提示无法接通/关机；
  同一地点、同一 SIM 在 BB10 下也无法打电话，因此是本地 2G 语音回落不可用，
  不是本次 Android/RIL 改动造成的。
- 测试用途的 boot bundle 已在 `q20_modem_allow` 中带上 `mode`，便于用上述 QMI
  命令切换网络模式验证；`q20_modem_allow=wms,voice,mode`。
- 注意：不要测试紧急呼叫（测试 RIL 会拒绝或不可用）。

## 4. Apple Silicon 构建 host ART 工具失败（MAP_32BIT）

- 现象：x86_64 host `dex2oatd`/`dex2oatd64` 在 Rosetta/QEMU 下因
  `dchecked_integral_cast<unsigned int, unsigned long>` abort；根因是
  模拟环境不执行 `MAP_32BIT`。
- 修复：在 `art/libartbase/base/mem_map.cc` 的 `MapInternal()` 中，对
  `low_4gb && addr == nullptr` 不再只依赖 `MAP_32BIT`，改为从 16 MiB 开始按
  16 MiB 步长尝试低 4 GiB hint 地址，失败则 unmap 后重试，保证返回地址低于 4 GiB。
- 补丁：`patches/0001-art-low4gb-workaround.patch`（在源码根目录 `git apply -p1`）。

## 5. 本机 dev 电话镜像 / 测试 bundle 概要

- 镜像构建：`BB2DROID_FLAVOUR=dev Q20_WITH_TELEPHONY=true Q20_STORAGE=emmc`；
  产物在 `/Volumes/BB2DROID/out-dev-telephony-emmc/`（system/vendor/ramdisk/boot.bundle）。
- 测试内核：`q20_android_test_defconfig`，开启 `CONFIG_Q20_MODEM=y`、
  `CONFIG_SND_SOC_VOICE=y`、内置 busybox initramfs、`CONFIG_DEVMEM=y`；
  含自定义电池驱动。内核 cmdline 含
  `q20_modem=data q20_modem_allow=wms,voice,mode q20_audio_voice=on androidboot.q20.modem=on`。
- boot bundle：使用本机 eMMC map debug ramdisk；参数 pmem-base `0xbfefb000`、
  park-base `0xbff7b000`；已裁剪非关键参数使命令行 ≤ 1024 字节。
- USB：dev 电话 bundle 使用 `androidboot.q20.usb=acm`，只有 ACM 串口 root shell
  （macOS `/dev/cu.usbmodemQ20LINEAGE1`），没有 adb/MTP。串口 shell 输入会被转小写，
  命令和 URL 需全小写；长命令建议拆行走串口脚本。
- 已验证：内核节点 `/dev/qmi0..2`、`/dev/smdcntl0..9`、`/dev/smd*`、
  `/dev/rmnet_mux_ctrl` 存在；SIM `LOADED`、LTE `46000`、语音/数据注册 `IN_SERVICE`、
  `VOICE,SMS,VIDEO` + `DATA` 可用；短信收发、移动数据、WiFi 正常；语音因本地无 2G 不可用。
- 旧文件备份：`/Volumes/BB2DROID/backup-phone-before-telephony/`（旧 boot.bundle、
  emmc.map、sums）。重新刷入原始 release 镜像会丢失本机 `/vendor` 上直接做的
  WiFi/数据修复；重新构建时请应用 `patches/0005-...`。
