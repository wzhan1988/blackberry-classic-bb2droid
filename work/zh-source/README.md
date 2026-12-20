# Q20 dev 电话镜像：汉化源码、补丁与修复记录

本目录保存 BlackBerry Classic (Q20) 上 LineageOS 18.1 dev 电话（telephony）镜像的
本轮定制源码、补丁与修复说明。原先 [`../zh-apps/`](../zh-apps/README-zh.md)
中的方案是对已有 APK 做资源注入/重签名；本目录则是从 Lineage 源码直接构建并安装
（`Mora10Launcher`、`Q20Keys`、`Q20HwTest`）。

源码基线：LineageOS 18.1 + bb2droid device tree（`device/blackberry/classic`）。

## 目录内容

```text
work/zh-source/
├── README.md                      本文件
├── fixes.md                       修复说明（WiFi 校准、移动数据、语音结论、ART 构建修复等）
├── localization/
│   ├── mora10/
│   │   ├── tools/strings.py
│   │   └── app/src/main/res/values-zh-rCN/strings.xml
│   ├── q20-keys/
│   │   └── res/values-zh-rCN/strings.xml
│   └── q20-hwtest/
│       ├── AndroidManifest.xml
│       ├── res/values/strings.xml
│       ├── res/values-zh-rCN/strings.xml
│       └── src/org/bb2droid/hwtest/*.java
├── device-tree/
│   ├── wifi/q20-firmware.txt
│   └── telephony/telephony.prop
└── patches/
    ├── 0001-art-low4gb-workaround.patch
    ├── 0002-mora10-zh-rCN.patch
    ├── 0003-q20-hwtest-zh-rCN.patch
    ├── 0004-q20-keys-zh-rCN.patch
    ├── 0005-device-tree-wifi-cal-and-data-default.patch
    └── 0006-ims-probe-ipv6-daemon.patch
```

## 汉化内容

### 1. Mora 10 Launcher

- 位置：`packages/apps/Mora10Launcher`（上游 `giannoccarol/mora-10-launcher`）
- 基准版本：**0.7.5**（上游 `6a7c7f7`，versionCode 70500）
- 修改 `tools/strings.py`：保留原英文/意大利文表，新增简体中文表 `ZH`（608 条，
  `tools/strings.py` 现在同时生成 `values-zh-rCN/strings.xml`）。
- 新增 `app/src/main/res/values-zh-rCN/strings.xml`。
- 覆盖桌面/小部件/活动窗口提示、信息中心（含标记、稍后、静音、合并、诊断）、搜索与
  交给应用、设置、快捷方式、壁纸等全部界面字符串。
- 完整修改文件见 `localization/mora10/`，补丁见 `patches/0002-mora10-zh-rCN.patch`。
- 单独构建（无 Lineage 树时）：在启动器源码根目录执行
  `./gradlew :app:assembleRelease`（需临时移走 `app/src/release/AndroidManifest.xml`，
  以免 Play 版清单移除 priv-app 权限），再用平台测试密钥
  `work/systemui-fix/keys/platform.{pk8,x509.pem}` 对产物 `zipalign` + `apksigner`；
  已构建并安装的产物为 `work/zh-apps/localized-apks/Mora10Launcher-0.7.5-zh.apk`。

### 2. Q20 keys（Q20 按键设置）

- 位置：`device/blackberry/classic/keysapp`
- 新增 `res/values-zh-rCN/strings.xml`，应用名改为 **Q20 按键设置**；
  6 个按键名称和 18 个动作选项全部翻译。
- 完整新增文件见 `localization/q20-keys/`，补丁见 `patches/0004-q20-keys-zh-rCN.patch`。

### 3. Q20 Hardware Test（Q20 硬件测试）

- 位置：`device/blackberry/classic/hwtest-app`
- `AndroidManifest.xml`：`android:label="@string/app_name"`，`versionCode` 升为 2；
  新增 `res/values/strings.xml`（默认英文）与 `res/values-zh-rCN/strings.xml`
  （应用名 **Q20 硬件测试**）。
- 14 个 Java 源文件的界面文字全部汉化：主界面以及传感器、键盘、触控板、触摸、
  振动、显示、电池与温度、音频、无线与系统、保护套共 10 个子页面，包含按钮、
  状态文字、统计标签、提示语与判定结果。
- 保留物理键名（`Shift`/`Alt`/`Sym` 等）、技术缩写/品牌（`Bluetooth`/`Wi-Fi`/
  `CPU`/`RAM` 等）与单位（`Hz`/`dBFS`/`°C`/`ms` 等）；格式占位符数量与顺序保持不变。
- `MainActivity.ITEMS` 增加第三列英文首字母，`Alt+字母` 快捷入口在标题汉化后仍可用。
- 完整修改文件见 `localization/q20-hwtest/`，补丁见 `patches/0003-q20-hwtest-zh-rCN.patch`。

## 应用补丁

在 Lineage 源码根目录（例如 Colima VM 内的 `/mnt/lima-colima/lineage-18.1`）
依次执行：

```sh
cd /mnt/lima-colima/lineage-18.1
git apply -p1 /path/to/work/zh-source/patches/0001-art-low4gb-workaround.patch
git apply -p1 /path/to/work/zh-source/patches/0002-mora10-zh-rCN.patch
git apply -p1 /path/to/work/zh-source/patches/0003-q20-hwtest-zh-rCN.patch
git apply -p1 /path/to/work/zh-source/patches/0004-q20-keys-zh-rCN.patch
git apply -p1 /path/to/work/zh-source/patches/0005-device-tree-wifi-cal-and-data-default.patch
```

也可以直接按 `localization/`、`device-tree/` 下的路径覆盖/复制到源码树。
补丁 0001 用于在 Apple Silicon 上用 x86_64 模拟环境构建 host ART 工具；
补丁 0005 用于源码重建时保留本机的 WiFi 校准项并默认允许移动数据，详见
[`fixes.md`](fixes.md)。

## 构建与安装

dev 电话镜像构建配置（在构建容器/VM 中）：

```sh
export BB2DROID_FLAVOUR=dev
export Q20_WITH_TELEPHONY=true
export Q20_STORAGE=emmc
source build/envsetup.sh
lunch lineage_classic-userdebug
m -j2 Mora10Launcher Q20Keys Q20HwTest
```

产物路径（`out/target/product/classic/`）：

- `system/system_ext/priv-app/Mora10Launcher/Mora10Launcher.apk`
- `vendor/app/Q20Keys/Q20Keys.apk`
- `vendor/app/Q20HwTest/Q20HwTest.apk`

本机当前测试 boot bundle 使用 `androidboot.q20.usb=acm`，没有 adb；可通过
WiFi 把 APK `curl` 到 `/data/local/tmp/`，再在 root 串口 shell 中安装：

```sh
curl -s -o /data/local/tmp/app.apk http://<host>:<port>/app.apk
pm install -r /data/local/tmp/app.apk
```

安装后重启对应应用（或 `am force-stop <package>` 后按 Home）即可看到中文界面。
> 注意：经 Q20 dev 串口输入的命令会被转为小写，文件名/URL 请全部使用小写。
