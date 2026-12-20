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
`device/blackberry/classic/wifi/q20-firmware.txt` 中追加本机变体的 `wifi-cal` 行。

**重要（2026-12-20 实测）：不能只在 Android 里改 `/vendor`。**
eMMC 安装模式下 `/vendor` 是只读的 `dm-1`（`/vendor/etc/fstab.classic` 中 `ro`），
而且内核的 eMMC 写栅栏只允许写 `userdata` 与 `marker` 的 extent，
对 `vendor` 的写入会在回盘时被拒绝。`mount -o remount,rw /vendor` 后直接编辑，
修改只存在于页缓存中，当次启动内读写看似成功（`firmware-import` 也能读到新内容），
但重启后全部丢失，`/vendor/etc/q20-firmware.txt` 与 `/vendor/build.prop` 恢复原样。
因此下面这种临时做法只能用于当次启动验证，**不要当作持久化修复**：

```sh
# 仅当次启动有效，重启即丢失
mount -o remount,rw /vendor
# 追加 wifi-cal 04456394... 1831 行
sh /vendor/bin/q20-boot.sh firmware-import
sh /vendor/bin/q20-boot.sh wifi-mac
svc wifi enable
```

真正持久的做法是修改 `vendor` 镜像本身，二选一：

1. **源码重编**：应用补丁 0005 后重新构建 `vendor.img`，再用安装器
   `install --storage emmc` 写入（推荐，后续重建不会丢）。
2. **离线修改手机上的 `vendor.img`**（本次采用，在当前 dev 电话镜像上直接修）：

   - 从 Android 重启到 BB10：先写一次性标记再重启
     `sh /vendor/bin/q20-boot.sh marker next-bbos && reboot`；
   - 在 BB10 通过 root SSH 取出 `/var/bb2droid/emmc/vendor.img`（128 MiB）；
   - 在 Linux（如 ut24 VM）中 `mount -o loop vendor.img /mnt`，编辑
     `etc/q20-firmware.txt`（追加本机 `wifi-cal` 行）和 `build.prop`
     （`ro.vendor.q20.ril.data_default=on`），`sync` 后卸载并 `e2fsck -fn` 检查；
   - 通过 root SSH 用 **不截断的原地写**写回，保持 extent 不变：
     `dd of=/var/bb2droid/emmc/vendor.img ibs=65536 obs=1048576 conv=notrunc`
     （`vendor.img` 由 `emmc-map prepare` 以 in-place 模式创建，不截断覆盖不会移动块）；
   - 校验：`sha256-file` 与修改后的镜像一致，`emmc-map --offset 2883584 map ...`
     的输出与 `state/emmc.map` 逐字节相同，`emmc-map --offset 2883584 verify vendor.img`
     报 `differing=0 differing_whole=0`；
   - 在 BB10 执行 `sh /var/addons/bb2droid/data/boot-chooser.sh go` 回到 Android。

### 验证

- 重启后（不是改完当次）`getprop vendor.q20.firmware.wifi_cal` → `ok`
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

持久化：源码侧对应 `device/blackberry/classic/telephony/telephony.prop`（已包含在补丁 0005 中）。
手机上同样不能靠直接改 `/vendor/build.prop`（原因与第 1 节相同，写栅栏拒绝回盘，
重启后变回 `hold`）；需按第 1 节的离线修改 `vendor.img` 方法，把
`ro.vendor.q20.ril.data_default=hold` 改为 `on`，再用 `dd conv=notrunc` 原地写回。
保持默认开启后，开机即可按系统设置自动建立数据连接。
如需恢复 hold：`setprop vendor.q20.ril.data hold`。

注意：`ro.vendor.q20.ril.data_default=on` 会让开机第一分钟就开始建立数据连接
（上游默认 `hold` 正是为了避开开机初期的 A2/BAM 接管冲突）。若开机后出现
异常重启/不稳定，优先怀疑这一项，可先改回 `hold` 排查。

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
  emmc.map、sums）。重新刷入原始 release 镜像会覆盖本机离线改到 `vendor.img` 的
  WiFi/数据修复；重新构建时请应用 `patches/0005-...`。

## 6. 时间不同步（默认 NTP 服务器不可达）

- 现象：系统时间错误（实测慢约 3h40m），`auto_time=1` 但不会自动校正。
- 根因：Android 默认 NTP 服务器 `time.android.com`（解析到 216.239.35.8）在当前网络
  UDP/123 超时，logcat 有 `SntpClient: request time failed:
  java.net.SocketTimeoutException`；而 `ntp.aliyun.com` 可达。
- 修复（无需改镜像，保存在 userdata 的设置数据库，重启保持）：

  ```sh
  settings put global ntp_server ntp.aliyun.com
  settings put global auto_time 1
  ```

  时区保持 `persist.sys.timezone=Asia/Shanghai`。
- 验证：设置后立即同步正确；重启后 `settings get global ntp_server` 仍为
  `ntp.aliyun.com`，`date` 显示正确时间。

## 7. 拔掉 USB 线仍显示充电 / USB 调试

- 根因同 `work/battery-check/fix.md` 的「USB VBUS 同步」：之前手机运行的 telephony 测试
  内核构建时间早于 VBUS 同步代码，不含 `q20_usb_set_vbus()` / `q20b_usb_sync()`。
- 修复：用更新后的 `board-q20-usb.c`、`board-q20-batt.c` 重新编译
  `q20_android_test_defconfig`，生成 `work/kernel-build/bundle-telephony-vbus/boot.bundle`
  （sha256 `342008d8cd2f26b93c9dc4512edf38c01603c58ded12224f5bafe67c6bd30188`，size `5566932`）。
  重启进 BB10（`marker next-bbos` + reboot；不要按住音量下键，那会跳过 autostart hook。
  若 Mac 侧 `en8/en9` 为 inactive 且没有 `169.254.0.2`，保持 BB10 开机并拔插一次 USB 线，
  让 NCM 链路重新协商；之后确认 root v4 通知并用 root SSH），用 root SSH 覆盖
  `/var/addons/bb2droid/state/boot.bundle`，并把 `/var/addons/bb2droid/data/sums` 的
  `bundle=` 行更新为 `342008...:5566932`，再 `boot-chooser.sh go`。
- 验证：`cat /proc/version` 为 `#3 SMP PREEMPT Sun Dec 20 02:21:45 CST 2026`；
  拔线后 dmesg 出现 `q20: usb: VBUS gone`、`q20: batt: usb online 0`，插回出现
  `VBUS present`、`usb online 1`；充电和 USB 调试通知随拔插消失/恢复。
  后续的最终版内核 #4（`bundle-telephony-ccadc`）已包含本修复。

## 8. 插电但显示「未充电」/ 硬件测试电流与充电计数为 `?`

- 现象：USB 已连接但 Android 停在 93%「未充电」；硬件测试-电池页「电流 `?`、
  充电计数 `?`、充电中 否」。
- 根因：没有电量计芯片，旧代码只能用加载电压（`VDD_MAX - 50 mV` 两次）判满，
  带载时内阻抬压导致电池未充满就误停并进入 rest；同时 power_supply 的
  `CURRENT_NOW/CURRENT_AVG/CHARGE_COUNTER` 都读不到电量计而返回 0。
- 修复：`board-q20-batt.c` 无电量计分支改用 PMIC CCADC 实时电流
  （`q20f.cc_ma`），要求 `10 mA < 电流 < 125 mA` 且电压 `>= VDD_MAX - 50 mV`
  连续两次才判满；`POWER_SUPPLY_PROP_CURRENT_NOW/CURRENT_AVG` 回退到 CCADC 电流，
  `CHARGE_COUNTER/CHARGE_FULL` 按 2515 mAh 换算。
- 新内核 bundle：`work/kernel-build/bundle-telephony-ccadc/boot.bundle`
  （sha256 `4bb8489552ae1a8257e9555bafe8876bf35215cfb8af3e981d9825e4784e704a`，
  size `5569020`），已写入 `state/boot.bundle` 并更新 `data/sums` 的 `bundle=`。
- 验证：内核 `#4 SMP PREEMPT Sun Dec 20 05:52:14 CST 2026`；启动后接管充电，
  CCADC 电流 193→11 mA，120 s 时 `cell 4315 mV` 判定 end of charge 并进入 rest；
  `capacity=100`、Android `status=FULL level=100`、`Charge counter=2515000`，
  `current_now` 约 1 mA。

## 9. 刷内核 bundle 的注意事项（pathtrust）

- BB10 每次启动后，`/var/addons/bb2droid/data/` 下的工具必须等 AutoRoot 把
  `data/trusted` 注册进 pathtrust 后才能执行；**注册前直接执行 `sha256-file` 会让它
  在整个本次启动内被永久拒绝（EPERM）**，随后 boot-chooser 会报
  `sha256 unreadable`、无法切换 Android。
- 正确流程：上传 `state/boot.bundle`、更新 `data/sums` 后先只查询
  `/proc/boot/pathtrust -t /var/addons/bb2droid/data/sha256-file` 返回 0，再运行
  `sh boot-chooser.sh status/go`；若已误触导致本次启动被拦截，需要重启 BB10
  （`sh boot-chooser.sh restart` 或彻底断电）清除拦截。
- 打包新 bundle：应使用 `/private/tmp/bb2droid-upstream` 完整仓库的
  `bb10/loader/make-boot-bundle.sh`；若 `bb10/payload/out/payload.bin` 丢失，可用上一版
  `boot.blob` 把 `[0x1c, 0x200)` 清零还原成模板。当前测试内核需显式传
  `make ... CC=arm-linux-gnueabi-gcc zImage`，否则 `gcc-wrapper.py` 的 Python 2 语法在
  VM 的 Python 3.12 下会失败。

## 10. 无通知但 LED 一直闪红灯

- 现象：Android 没有任何通知，顶部 LED 仍持续红色闪烁。
- 根因：电话版自定义 boot 配置的 cmdline 漏了 `q20_led=on`，内核 LED 驱动
  （`CONFIG_Q20_LED=y`，patch 0186）不接管，BB10 留下 `0x12D 0x07` 的红灯闪烁
  状态一直保留，Android lights HAL 也没有 `red/green/blue` 节点可用。
- 修复：在 telephony boot 配置里加入 `q20_led=on`；原 cmdline 已 1023 字节超限，
  去掉非关键的 `androidboot.q20.headless=0` 后为 987 字节。
- 新 bundle：`work/kernel-build/bundle-telephony-ccadc-led/boot.bundle`
  （sha256 `bf10e9729d3e23d6af5867fd5604f9502ff32cdd33a35fe2555c866d643e6c34`，
  size `5569004`，配置文件 `bundle-telephony-ccadc/telephony-dev-emmc-led.json`），
  已刷入 `state/boot.bundle` 并更新 `data/sums`。
- 验证：`/proc/cmdline` 含 `q20_led=on`，内核仍为 `#4 ... 05:52:14`；dmesg
  `q20: led: probe ... gates cleared ok`；`/sys/class/leds/` 出现 `red/green/blue`，
  三者 `brightness` 均为 0，红灯熄灭。

## 11. 按键灯用户开关（总开关 / 超时 / 亮度 / 触摸联动）

- 内核 `board-q20-input.c` 的 `q20_kbl_store` 原只支持启动参数 `off`，运行时写 `off` /
  `touch=off` 会失败。新内核补上运行时 `off` 与 `touch=on|off`，复用原有 `auto`、
  `secs=`、`level=`、`hal`。
  新 bundle：`work/kbl/boot.bundle`
  （sha256 `972c8e281f6f81667b63c3d34606b951c6dfb14d8a807b7a0b874919faa2d2a3`，
  size `5567324`，内核 `#5 SMP PREEMPT Sun Dec 20 06:52:32 CST 2026`）。
- `vendor.img` 离线修改（`~/Downloads/q20-vendor-work/vendor-kbl.img`，
  sha256 `bea50c809ed9d0e8c7bc3457fe46ca2ba318e5c31f532a8df6c9e17be6c73368`，
  原始 `vendor-fixed.img` 备份在 `work/kbl/orig` 与 `~/Downloads/q20-vendor-work/`）：
  - `q20-keys.sh` 增加 `build_kbl` / `apply_kbl`：读
    `persist.q20.kbl.enabled|secs|level|touch`；`enabled=0` 写
    `off secs=… level=… touch=…`，否则写 `secs=… level=… touch=… auto`；
    空属性默认 `enabled=1 secs=5 level=255 touch=on`。
  - `init.classic.rc` 增加 4 条 `on property:persist.q20.kbl.*=*` 触发
    `start q20-keys-apply`。
- Q20Keys：`work/kbl/Q20Keys-kbl.apk`（`versionName=11-kbl`，`versionCode=31`，
  sha256 `f425725980d5f60670741523ccb0be1eb1e3cb3e85856b5c22059a4d0c4a9a79`），
  列表顶部新增“键盘灯 / 点亮时长 / 亮度 / 触摸屏幕点亮键盘”四行。
- 写入手机步骤：BB10 root SSH 覆盖 `/var/addons/bb2droid/state/boot.bundle` 并更新
  `data/sums` 的 `bundle=`；用 `dd of=/var/bb2droid/emmc/vendor.img ibs=65536
  obs=1048576 conv=notrunc < vendor-kbl.img` 原地写回（extent 不变，`boot-chooser.sh
  status` 显示 `emmc map ok`）；`boot-chooser.sh go` 回 Android。
- 验证：新内核 `#5`，`sys.boot_completed=1`；运行时 `setprop persist.q20.kbl.enabled 0`
  → `off ... now 0`，恢复 1 → `auto ... now 255`；`secs=10 level=128 touch=off` →
  `auto secs=10 touch=off level=128 now 128`，`writes` 递增且 `errors 0`；
  Q20Keys UI 显示“开启 / 5 秒 / 100% / 开启”。注意串口脚本会把命令转小写，
  `am start -n org.q20.keys/.MainActivity` 需用 `printf` 转义大写字母。

## 12. BB10 进 root 后 USB 网卡仍 inactive（Mac 侧）

- 现象：BB10 已出 root v4 通知、USB 已枚举为 `0FCA:8017` 且出现 `en8/en9`，但两者
  `status: inactive`、`media: autoselect (none)`，没有 `169.254.0.2`，SSH 超时。
- 原因/修复：Mac 侧 NCM 链路未重新协商；保持 BB10 开机并**拔插一次 USB 线**即可。拔插后
  `en8` 变为 active 并拿到 `169.254.0.2/30`，SSH 立即恢复。
- 教训：不要按音量下键开机——该键同时是 autostart hook 的跳过键，会跳过 AutoRoot 链；
  即使按了，在 BB10 解锁后手动打开 BlackBerry World 也能重新触发 root 链。
  另：判断 USB 是否连接要用 `ioreg -p IOUSB` 看 `BlackBerry`，`system_profiler` 在本机
  可能返回空，不能作为“未连接”的依据。

## 13. IMS/VoLTE：让 imsd 守护进程在 IPv6 下工作（通话接入的基础）

### 背景

`tools/ims-probe` 的 `ims-call` 手工验证过电信 VoLTE（注册 + 通话），但真正接入 Android
电话框架要用的是守护进程 `imsd`：它保持注册、收发呼叫，并由 Unix socket
（`/data/local/modem/imsd.sock`）接受命令，upstream 明确把它定位为“Android 侧 IMS 服务
的对话方”。电信 IMS 是 IPv6-only，而 `imsd` 原本拒绝 IPv6，所以先补齐这部分。

### 补丁内容（`patches/0006-ims-probe-ipv6-daemon.patch`）

在 `tools/ims-probe/` 根目录 `git apply -p1`。三处改动：

- `imsd.c`：不再拒绝 `-6`；`main` 在解析参数后用 `v6 = O.want6 || O.pcscf_is6` 提前确定
  地址族（否则首次注册前的 `env_peek()` 走 IPv4 分支，永远报 `ims_data_call_down`）。
- `imsd.c`：`env_peek()` 除 `STATE=up` / `IFACE=` 外同时解析 `IPV6=`，`v6` 时与
  `E.ip6` 比较（`E.ip6` 未就绪时只要求文件里有地址）；新增 `iface_has6()`
  （`getifaddrs`），`env_watch()` 在 IPv6 下用它判断 `interface_address_lost`。
- `ims-common.h`、`ims-call.c`：2026-12-20 上一轮的 IPv6 补丁（IPv6 的 XFRM SA/policy、
  `-6`、SDP `IN IP6`、IPv6 RTP/RTCP、200 OK 后取 P-Associated-URI 作为公共 IMPU、
  CS_INVITING 阶段对 UPDATE 回 200），一并归档在本补丁里。

### 构建与部署

```sh
cd tools/ims-probe
BB2DROID_NDK_BIN=/private/tmp/android-ndk-r23c/toolchains/llvm/prebuilt/darwin-x86_64/bin ./build.sh
```

部署走 WiFi + toybox `nc`（比串口快，几秒完成）：手机侧
`(nc -l -p 5566 > /data/local/tmp/imsd.new) &`，Mac 侧
`nc -w 8 <手机IP> 5566 < out/imsd`，再 `mv`/`chmod 755`。串口 shell 会把输入转小写，
命令全用小写。

### 实测（2026-12-20，SQC100-5 + 电信 46011）

- IMS PDN 重新拉起：`qmi-query-ims data -d /dev/smdcntl1 -a ims -I -f 6 -i rmnet1 -H 600
  -o /data/local/modem/qmi-ims.env &`，得到新的 `IPV6` 与 `PCSCF6`（profile 14）。
- `imsd -6 -d /dev/smdcntl2 -e /data/local/modem/qmi-ims.env -i rmnet1
  -u /data/local/modem/imsd.sock`：初始 REGISTER 1329 B 走 TCP → 401
  （AKAv1-MD5）→ AKA 成功 → 4 SA/4 policy → 受保护 REGISTER 1636 B → 200 OK，
  `registration state=registered`。
- `imsd -X dial -c number.txt`：`dialing` → `alerting`（amr-wb）→ `active` →
  对方挂断 `remote_hangup`，通话 19.5 s；`rtp sent=465 recv=1339 lost=0`，
  音频 11 个控件全部设置成功、结束后全部还原。即守护进程路径的 VoLTE 语音已打通。

### 注意事项

- **IMS PDN 必须是活的**：`qmi-query` 被 kill 后 `rmnet1` 上仍留着旧 IPv6 地址，但
  bearer 已经没了（`ping6` 报 Network is unreachable），此时 UDP/TCP 注册都只会超时。
  先重启 `qmi-query-ims`，确认 `qmi-ims.env` 的 `IPV6`/`PCSCF6` 是新的再启动 `imsd`。
- **传输方式用默认 auto**：`-T udp` 时 INVITE 约 1914 B > MTU，`dial` 返回
  `reason=not_sent`；默认 auto 会因报文过长自动改走 TCP，实测新的 P-CSCF 上 TCP 正常。
- 200 OK 里没给 `Expires`、`expires_from=expires_header` 解得 `expires=0`，守护进程仍
  按自己的定时续注册；后续长时间挂机需观察是否提前重注册。
- 目前仍是命令行驱动：`imsd -X dial|answer|hangup|audio|volume|dtmf`。下一步是把这些
  socket 命令接到 Android 电话框架（自管理 ConnectionService 的应用，或 vendor 里用
  init 起 `imsd`），再做 IMS 短信（SIP MESSAGE）。

## 14. 开机自启 IMS 把 SIM 读成 CARD_IO_ERROR（没信号、没数据）

### 现象

vendor 里加了 `q20-imsd`（init 起 `q20-imsd.sh` → `qmi-query-ims` + `imsd`）后，
开机 Android 起来**完全没有信号**：

- `dumpsys telephony.registry`：`mVoiceRegState=1(OUT_OF_SERVICE)`、`mChannelNumber=-1`；
- `gsm.sim.state` 先 `CARD_IO_ERROR`，随后 `ABSENT`；
- 移动数据也没有（`rmnet0` 无地址），`qmi-query-ims` 报 `call_end_reason=3 generic_no_service`。

手动 `stop q20-imsd` + `kill` 掉 `qmi-query-ims`/`imsd`，再 `stop/start ril-daemon`，
`gsm.sim.state` 立刻回到 `LOADED`，LTE 与数据恢复。

### 根因

RIL 先拥有 modem 和 SIM。`qmi-query-ims` 打开 `/dev/smdcntl1`、`imsd` 打开
`/dev/smdcntl2`（UIM，AKA 用）的时机如果早于 RIL 读完卡，RIL 的 UIM 读取就会失败，
卡变 `CARD_IO_ERROR` → `ABSENT`，整机进入无服务状态。脚本原来在
`sys.boot_completed=1` 后立刻启动，正好踩在这个窗口里。

### 修复

`/vendor/bin/q20-imsd.sh` 改为按顺序等待，全部满足才启动 IMS：

1. `sys.boot_completed=1`；
2. `gsm.sim.state=LOADED`（RIL 已读完卡）；
3. `rmnet0` 拿到 IPv4 地址（PS 已附着，IMS 下行也从这块网卡进来）；
4. 之后才起 `qmi-query-ims` 与 `imsd`；循环里如果 `gsm.sim.state` 不是 `LOADED` 就
   只等待、不拉起任何进程。

脚本同时修了一个 shell 陷阱：`wait_for [ "$(getprop ...)" = "1" ]` 里的 `$(...)` 只在
调用时求值一次，条件永远不成立，脚本会一直“waiting for the boot”。改为显式 `while`
循环；`wait_for sim_ready` / `wait_for has_data` 传函数名则在每轮重新求值，是正确的。

### 验证（冷启动，不是手动拉起）

BB10 → `boot-chooser.sh go` 冷启动后，不做任何人工干预：

- `gsm.sim.state=LOADED`，`rmnet0` 有 `10.20.x.x` 地址，`gsm.operator` 为 `46011`；
- `imsd.log` 里脚本先打印 `waiting for the boot` → `waiting for the SIM` →
  `waiting for the data call` → `starting: sim=LOADED ... data=up`；
- `IMSD registration state=registered reason=none`，App `org.q20.volte` 自动连上 socket。

### 另外两条可用通道（USB 网卡再掉线时不必拔插）

- **BB10 的 WiFi SSH**：BB10 连上 WiFi 后 `./scripts/rootssh` 指向它在 WiFi 上的地址
  （例如 `192.168.5.89`）即可，读写 `vendor.img`、`boot-chooser.sh go` 都正常；
- **Android 无线调试**：设置里打开「无线调试」，Mac 上 `adb pair` + `adb connect`，
  `adb root` 可拿到 `uid=0`，能直接看 `dumpsys`、改 `/data`、重启服务。

两者都不依赖那个容易 inactive 的 USB 网卡（见第 12 节）。


## 15. IMS 短信（SMS over IMS）：`sms send` 与收短信

### 背景

CS 短信被 modem 拒绝（`Q20RIL: send_sms: refused (qmi error 56)`），
`ImsSmsDispatcher isAvailable: up=false`，所以短信只能走 IMS：SIP `MESSAGE` +
`Content-Type: application/vnd.3gpp.sms`，正文是 TS 24.011 的 RP 消息包着 TS 23.040 的
TPDU（TS 24.341）。`imsd` 已经保持注册、有受保护的端口和安全协商，短信接在它上面。

### 改动

- `ims-call.c`：新增一个事务种类 `K_MESSAGE`（重传、超时与原语相同）和回调
  `hk_message`；`respond()` 现在可以回二进制正文和非 SDP 的 `Content-Type`
  （RP-ACK 用）。
- `ims-common.h`：REGISTER 的 Contact 加 `+g.3gpp.smsip`（24.341 5.3.2.2，网络据此
  才允许把短信投递给这个注册）；只加在 REGISTER，不加在 INVITE/SUBSCRIBE 的 Contact。
- `imsd.c`：
  - `sms send number=N text=T [smsc=S] [uri=U]`：RP-DATA（MS→网络）+ SMS-SUBMIT
    （TP-DCS 00 七位字母表、相对有效期 24 小时、号码在 TP-DA），RP-DA 是短信中心。
    MESSAGE 的 Request-URI/To 默认 `tel:S;phone-context=<home domain>`，可用 `uri=` 覆盖。
    文本按控制 socket 的规矩转义（空格 `%20`，其它非可打印 ASCII 用 `%XX`）。
  - 收到 `MESSAGE`：RP-DATA（网络→MS）里的 SMS-DELIVER 解出号码与文本，回 200，
    发 `sms state=received from=... text=...` 事件，再回一个带 RP-ACK 的 MESSAGE 给
    网络的地址（P-Asserted-Identity），带 `In-Reply-To` 与同一个 RP-Message Reference。
    网络的 RP-ACK/RP-ERROR（提交报告）回 200，只打印 `IMSD sms report=ack|error`。
  - `202 Accepted` → `sms state=sent`，其它最终应答 → `state=failed sip_status=`；
    同一时间只发一条。
- README 的 socket 协议、事件表和“没有做”的清单同步更新（UCS2/中文、长短信拼接未做）。

### 主机测试

`hosttest/fake_mt.py` 增加 `on_message`（202）与 `sms_deliver()`；
`test_imsd.py` 的 `test_short_messages_sent_and_received` 断言两件事，字节级：

- 发出的 MESSAGE：`tel:+86...;phone-context=<home domain>`，正文
  `00 00 00 08 91 ... 18 11 00 0b 81 ... 00 00 a7 0b e8 32 ...`（RP-DATA + SMS-SUBMIT
  + 七位打包的 “hello world”）；
- 收到的 MESSAGE：回 200、事件 `sms state=received from=+861... text=hi`、回程 RP-ACK
  正文 `02 04`，Request-URI 是网络地址。

顺带修了两处上一轮 IPv6 改动留下的旧断言（`-6`、`-p [::1]` 现在是被接受的选项，
不再是 usage 错误）。`test_ims_reg.py` 里 `test_ipv6_pcscf_from_pco_stops_after_the_challenge`
仍按旧行为期望 `rc=13`（现在 IPv6 注册能走通），这一条尚未更新。

### 部署与实测

`/data/local/tmp/imsd`（sha256 `0d8774c5…`，790732 B，两次构建逐字节相同）推到手机，
按 `q20-imsd.sh` 的参数手动拉起，`registration state=registered`。

实测（电信 46011，短信中心 `+8613334262200`）：

- 先用一条无效地址（`uri=tel:1;phone-context=a`）做零费用路由探测：网络回
  `202 Accepted`，随后 `IMSD sms report=error`（SMSC 拒绝 RP-DATA），说明 SIP 通道、
  `application/vnd.3gpp.sms`、安全协商和报告回路都正常。
- 再发真实号码：`sms send number=19526293428 text=hello smsc=+8613334262200`
  → `ok cmd=sms id=2` → `sms id=2 state=sent sip_status=202` → 随后
  `IMSD sms report=ack`。默认的 `tel:<短信中心>;phone-context=<home domain>` 形式被
  电信接受，短信已提交成功。

### 固化进 vendor 镜像

在 BB10 里把手机上的 `/var/bb2droid/emmc/vendor.img` 拉回本机（`rootssh 'cat …'`），
用 `e2tools` 直接改镜像（不需要 Linux VM）：

```
e2cp -P 755 -O 0 -G 0 out/imsd vendor-ims.img:/bin/imsd
```

`e2fsck -fn` 干净（450 个文件、12004 块，比原来多 17 块），再用
`dd of=/var/bb2droid/emmc/vendor.img ibs=65536 obs=1048576 conv=notrunc` 原地写回，
`sha256-file` 与 `emmc-map --offset 2883584 verify` 都通过（镜像 sha256 `269e64…`）。
冷启动后 `/vendor/bin/imsd` 是新的，`q20-imsd.sh` 自动拉起并注册，`sms` 命令可用。

注意两点：

- 写镜像、`boot-chooser.sh go` 必须在 BB10 里做；中途不要按音量键，否则开机选择器
  会停在 BB10（看起来像“切不过去”，其实镜像没问题）。
- 这轮连续重启后 modem 一度停在 GSM、`REG_DENIED`，`rmnet0` 没有地址，开机脚本
  因此一直等待；**断电重启（不是 reboot）** 后 LTE 与数据恢复，`imsd` 自动起来。

### 下一步

- 收短信：网络投递的 `MESSAGE` 会回 200、发 `sms state=received` 事件并回 RP-ACK，
  已由主机测试覆盖；真机收到需要别人给这台 Q20 发一条（号码待确认）。
- 把 `sms` 命令接到 Android 短信界面/自建 App（`sms send` 已可用）。

## 16. 接入官方电话框架：Telecom 通话账号（ConnectionService）

目标：通话界面、来电界面和通话记录都由 LineageOS 官方的 Dialer/Telecom 负责，
`app/volte` 只做 IMS 后端。

### 结构

- `TelecomBridge`：注册一个 `CAPABILITY_CALL_PROVIDER` 的 PhoneAccount
  （`org.q20.volte/.Q20ConnectionService`），并把它启用、设为默认呼出账号。
- `Q20ConnectionService` / `Q20Connection`：Telecom 的通话接口，把拨出、接听、
  拒接、挂断、保持、DTMF、音频路由转到 `imsd` 的 socket 命令。
- `ImsService`：来电时改为 `TelecomManager.addNewIncomingCall`，不再弹自研的全屏
  来电页；通话结束不再自己写 CallLog（由 Telecom 写，避免重复）。
- 自研的拨号页/通话页保留，只在 Telecom 不可用时兜底。

### 两个必须的额外条件

1. **账号默认是 disabled 的**：AOSP `PhoneAccountRegistrar` 只给 SIM 账号默认启用，
   第三方账号要 `enablePhoneAccount` + `setUserSelectedOutgoingPhoneAccount`，
   两个都是 `MODIFY_PHONE_STATE` 的隐藏接口。所以 APK 必须用平台密钥签名
   （`work/systemui-fix/keys/platform.pk8`，`build.sh` 的 `PLATFORM_PK8/PLATFORM_CERT`），
   并放开隐藏 API：`settings put global hidden_api_policy 1`（userdebug 生效、持久化）。
   缺一不可，否则 `defaultOutgoing` 会一直是 Telephony，拨号仍走 SIM。
2. **重装 app 后 `imsd.sock` 属主过期**：`q20-imsd.sh` 启动 imsd 时按
   `/data/system/packages.list` 里的 UID chown socket（0660）。重装后 UID 变化，
   旧 socket 仍属旧 UID，app 会报 `Ims: link: IOException: Permission denied`。
   处理：`kill $(pidof imsd)` 让服务脚本重启 imsd，或重启一次 Android。

### 实测（2026-12-20）

- `dumpsys telecom`：`defaultOutgoing = org.q20.volte/.Q20ConnectionService`，
  账号 `[X]` 启用。
- `am start -a android.intent.action.CALL -d tel:19526293428` → Telecom 建立
  `TC@1 state=DIALING`（`tpac=org.q20.volte`）→ `state=ACTIVE`，通话 19 s，
  按 `KEYCODE_ENDCALL` 后 `DISCONNECTED`。
- 前台是官方 `com.android.dialer/com.android.incallui.InCallActivity`，
  免提/静音按钮驱动 Telecom 的 CallAudioState（日志可见 EARPIECE→SPEAKER、
  MUTE_ON），并在 `onCallAudioStateChanged` 里同步到 imsd。
- 系统 CallLog 自动新增 `number=19526293428, type=2, duration=19`（去电）。
- 待验证：来电（需要另一部手机拨入）、通话音频实听、重启后账号是否自动恢复。

## 17. 通话中麦克风不收音（听筒正常）

### 现象

VoLTE 通话听筒正常，但对方听不到本机声音；`imsd.log` 在通话结束时
`IMSD audio capture=ok ... peak=` 很低（异常那次 peak=2493，接近底噪），
`encoded frames=... speech=57`，DTX 下几乎没有语音帧发出。

### 排查结论（逐项）

1. 权限：与麦克风无关。本机音频由 `imsd` 直接读 ALSA 送 RTP，不经过
   `AudioRecord`，所以 app 不需要 `RECORD_AUDIO`；`dumpsys audio` 也没有
   recorder 被拒的记录。
2. 输入设备/路由：`/data/local/modem/audio.txt` 的 capture 11 项在通话开始时
   由 imsd 写入成功（`controls_set=11 controls_failed=0`），采集帧数正常
   （`frames=192320` 说明 PCM 在持续读），只是信号电平极低。
3. 音量/静音：`dumpsys audio` 显示 `mic mute FromApi=false`，排除系统级默认静音。
4. 第三方软件：设备上没有任何音频管理类 app（`pm list packages` 只有
   `soundpicker`）。
5. 硬件：正常说话时 `capture peak=14750`（满幅 32768 的 45%），硬件无故障。

### 根因（已用抓包证明：不在手机侧）

早期怀疑"通话中按了静音，HAL 把 `DEC3 Volume` 写成 0"——已排除：
`Voice_Tx Mixer SLIM_0_TX_Voice=0` 写进 audio.txt（`controls_set=12`）后问题不变。

在 `rmnet1` 上抓 RTP/SIP 并解码，得到以下硬证据：

1. 采集：双方安静时 `capture peak=1341`，说话时 8506～14750，跟随语音变化。
2. 上行 RTP：设备 → 对端稳定每 20ms 一包，`46190 → 26230`（与 SDP 完全一致），
   `amr_pack` 输出 `f1 44 ...` = CMR=15 + TOC(F=0,FT=2,Q=1) + 32B，即合法的
   AMR-WB 12.65k 带宽高效帧，与 answer 的 `octet-align=0;mode-set=0,1,2` 一致。
3. SDP：offer/answer 均为 `a=sendrecv`、`m=audio 46190 RTP/AVP 115 119`、
   `c=IN IP6 240e:f8:f805::10`，方向、端口、编解码都对。
4. 把上行负载解成 WAV（`work/q20-audio-debug/q20-uplink.wav`）能听到本机说话声，
   RMS 578、峰值 7958，确认发出去的就是用户语音。

所以手机侧的采集、编码、打包、端口协商、发送全部正常；对方完全听不到，
问题落在电信 IMS 媒体面/对端的转发与解码，不在 Q20 本地。

### 修复

UI 侧只保留必要改动（不要向 imsd 发 `audio output=`/`mute`，否则会打断声卡路由；
裸 `audio` 命令也会返回 `bad_output`）。音频链路的补救方向：

- 关 DTX（`imsd -n`）后重测，排除网络对 SID/NO_DATA 帧的处理差异。
- 换移动/联通卡或换对端号码复测，确认是否为电信这条 IMS 链路的单向限制。
- 若确认是网络侧，需要走运营商侧或改用 CS 回落（本机无 2G 覆盖，暂不可行）。

### 验证方法

```
# 抓 SDP + RTP（root）
tcpdump -i rmnet1 -w /data/local/tmp/all.pcap
# 看端口与方向
strings all.pcap | grep -a -E 'm=audio|a=sendrecv'
# 解码上行/下行（脚本见会话记录，按 BE: CMR(4)+TOC(5)+数据）
```

`imsd.log` 中 `IMSD audio capture=ok ... peak=` 随说话升高即说明采集正常；
`rtp sent` 与抓包包数应大致相等，否则才是发送侧问题。
