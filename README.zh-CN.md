# BlackBerry Classic (Q20) · LineageOS 18.1（bb2droid 0.2.2）

[English](README.md) | 简体中文

在 BlackBerry Classic 上，通过 bb2droid 在 BB10 内部存储中安装并启动 Android 11
（LineageOS 18.1）的步骤与方案记录。固件、镜像、APK、私钥等大文件与敏感材料不纳入仓库。

> 官方支持组合为 **SQC100-1 + BB10 10.3.3.3216**；其他型号（包括本机实测的 SQC100-5）
> 属于未验证路线。操作前请先在手机上确认型号和系统版本，并备份数据——Root 会清空用户分区。

## 实现步骤

### 1. 准备资源

- 下载 bb2droid 0.2.2 release（testkeys / standard）、BlackBerry 官方 10.3.3.3216 autoloader、
  AutoRoot v4；来源见下方「来源」。
- 克隆本仓库并拉取子模块：

  ```bash
  git clone --recurse-submodules <本仓库地址>
  # 已有仓库时
  git submodule update --init --recursive
  ```

- 生成自己的 root 登录密钥（私钥不入库）：

  ```bash
  ssh-keygen -t rsa -b 4096 -f keys/bb10_root_rsa -N ""
  ```

- 按 `bb10-macos-guide` 的流程，用 `bb10mt` 从官方 autoloader 生成打好 Root 补丁的
  `.0.unsigned` 镜像和 loader，并把公钥写入 `authorized_keys2`。
- 将 bb2droid release 放到 `bb2droid-0.2.2-testkeys-standard-test-keys/`，
  运行 `./scripts/verify.sh` 校验资源。

### 2. 刷入 Root 镜像

```bash
cd bb10-macos-guide/bb10-root
./bb10mt flash -r myloaders -i "build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.unsigned,build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.1.signed"
```

- 关机后保持 USB 连接，等待工具识别设备；约 4 分钟。
- **OS 和 radio 必须在同一条命令里刷入**，只刷 OS 会导致手机无法启动。
- 如果当前系统不是 10.3.3.3216，先用 `.0.signed` + `.1.signed` 刷回官方版本。
- 失败时可用同一组文件加 `-r myloaders` 恢复官方系统。

### 3. 验证 Root

手机首次开机后打开一次 BlackBerry World，等待 AutoRoot（约 2.5 分钟）启动；
然后在项目根目录执行：

```bash
./scripts/rootssh "id; ls /var/rootdata"
# 系统 ssh 连不上时
./scripts/bbssh "id; ls /var/rootdata"
```

正常应看到 `uid=0(root)` 以及 `use.root`、`use.sshd`。

### 4. 安装 bb2droid 到内部存储

保持手机解锁、屏幕亮着、USB 连接：

```bash
./scripts/bb2droid status
./scripts/bb2droid install --release release --storage emmc
```

- `status` 应显示 `root shell: yes`、`AutoRoot: found`，且固件版本为 10.3.3.3216。
- 默认 userdata 4 GiB，可用 `--userdata-gib N`（1–12）调整。
- 安装器只写入 Android 镜像文件，不改 BB10 固件；安装约 10 分钟。

### 5. 预演并启动 Android

1. 在 BB10 桌面打开 **Boot Chooser**，点 **Start Android**，先完成一次预演。
2. 预演通过后执行：

   ```bash
   ./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set armed 1"
   ```

3. 再次点 **Start Android**。BB10 关闭，约 2–3 分钟后进入 Android。

可选：开机自动进入 Android：

```bash
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set auto 1"
```

### 6. 中文界面与本地修复

`work/` 下保存了本地制作的修复与中文化产物：

| 内容 | 位置 |
|---|---|
| Boot Chooser 简体中文版 | `dist/boot-chooser-zh/` |
| Android 系统应用简体中文化 | `work/zh-apps/` |
| SystemUI 修复 | `work/systemui-fix/` |
| Wi-Fi 修复 | `work/wifi-fix/` |
| 电池计量器问题诊断 | `work/battery-check/diagnosis.md` |

重新安装中文化后的 release（保留 Android 用户数据）：

```bash
./scripts/bb2droid install --release work/zh-apps/release-fixed --storage emmc --without-app
```

### 7. 常用维护

```bash
# 更新：重跑同一条 install，userdata 会保留
./scripts/bb2droid install --release release --storage emmc

# 卸载 bb2droid（Root 不会撤销）
./scripts/bb2droid uninstall

# 留在 BB10、关闭 Boot Chooser
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh disable"

# 重新校验全部资源
./scripts/verify.sh
```

## 来源

- bb2droid 项目与安装文档：<https://github.com/giannoccarol/bb2droid>
- BlackBerry Classic / bb2droid 说明页：<https://giannoccarol.github.io/roms/blackberry-classic/>
- 内部存储安装文档：<https://github.com/giannoccarol/bb2droid/blob/main/docs/emmc-install.md>
- macOS 刷机与 Root 指南：<https://github.com/7noemo/bb10-macos-guide>
- bb2droid 上游：<https://github.com/meowingwhitey/bb2droid>
- AutoRoot 与 BB10 Root 研究：<https://bb10.root.sx/>、<https://bb10.root.sx/blog/autoroot-v4>
- AutoRoot 固件归档与初始化跳过技巧：<https://pb-appstore.netlify.app/resources>
- 同文输入法 Trime：<https://github.com/osfans/trime>
- Android Open Source Project：<https://source.android.com/>
- LineageOS：<https://lineageos.org/>

## 解决方案

**启动方式**：不是传统刷机，不写 boot 分区、不刷固件、不改 BB10。手机仍先启动 BB10，
由 Boot Chooser 停止 QNX，把 CPU 交给 Linux 内核；Android 11（LineageOS 18.1）从
BB10 数据分区里的镜像文件启动（`--storage emmc`）。重启 Android 即回到 BB10。

**Root**：用自己生成的 SSH 公钥替换 AutoRoot 默认公钥，并将 `use.root` 注入
10.3.3.3216 系统镜像；SQC100-1 缺少官方 loader，借用 SQC100-2 的 loader。

**Android 与本地增强**：

- 通过 `--storage emmc` 把 system/vendor/userdata 放到 BB10 内部存储，保留用户数据升级。
- 修复 SystemUI 崩溃与 Wi-Fi 配置；补充系统应用的简体中文资源。
- 将 Boot Chooser 界面静态文字中文化，使用 Noto Sans CJK / DejaVu 字体。
- 默认集成 Trime 同文输入法及简体拼音方案，适配实体键盘候选窗。
- 诊断电池计量器读取失败（MAX17047/50 在 I2C3 无应答），并据此限制充电。

<p align="center">
  <img src="docs/images/boot-chooser-zh.png" width="300" alt="Boot Chooser 简体中文主界面">
  <img src="docs/images/boot-chooser-settings-zh.png" width="300" alt="Boot Chooser 简体中文设置页">
</p>
<p align="center">
  <img src="docs/images/android-home-zh.png" width="300" alt="Android 桌面与中文化的系统应用">
  <img src="docs/images/trime-pinyin.png" width="300" alt="同文输入法简体拼音与候选词">
</p>
<p align="center">
  <img src="docs/images/battery-gauge-missing.png" width="300" alt="电池页面提示读取电池计量器时出现问题">
</p>

**风险与限制**：

- Root 会清空手机；刷错镜像可能无法开机。项目只在一台官方支持机型上验证过。
- Android 为 `userdebug`、SELinux permissive、userdata 不加密、使用公开 AOSP 测试密钥，
  **不要存放重要数据**。
- 当前 release 没有通话/短信/移动数据/GPS，相机、耳机、suspend、通知 LED/NFC/FM/
  视频输出未支持；Android 下待机耗电明显。
- 不要在无人看管时让手机在 Android 下充电；刷机中途失败可用官方 `.signed` 镜像恢复。

## 鸣谢

本项目只是把社区的成果整理并串起来，核心工作都不是本仓库完成的。特别感谢：

- **[giannoccarol/bb2droid](https://github.com/giannoccarol/bb2droid)** ——
  BlackBerry Classic 的 bb2droid 0.2.2 发布包、安装器、Boot Chooser 和安装文档；
  也感谢其上游 **[meowingwhitey/bb2droid](https://github.com/meowingwhitey/bb2droid)** 及所有贡献者，
  BB10→Linux 交接、内核、Boot Chooser、安装器和 Android 设备树都来自他们的工作。
  完整名单见 bb2droid 的
  [Credits & Acknowledgements](https://github.com/giannoccarol/bb2droid#credits--acknowledgements)。
- **Oleksandr（bb10root）/ [bb10.root.sx](https://bb10.root.sx/)** ——
  BB10 Root 研究、AutoRoot v4 和 `bb10mt` 刷机工具；本项目能拿到 root 全靠这些工作。
- **[7noemo/bb10-macos-guide](https://github.com/7noemo/bb10-macos-guide)** ——
  macOS 上刷机与 Root 的中文指南及配套脚本。
- **AOSP 与 LineageOS** —— Android 11（LineageOS 18.1）及其构建、测试签名体系；
  **Linux 内核社区、Qualcomm、Sony 与 followmsi** —— MSM8960 平台、驱动与内核基础。
- **[同文输入法 Trime](https://github.com/osfans/trime) / Rime** ——
  本项目使用的 GPL-3.0 中文输入法；**Noto Sans CJK 与 DejaVu** ——
  Boot Chooser 中文化与界面字体。
- **所有 BlackBerry 10 / Classic 社区的资料、固件归档与文档作者** ——
  包括 bb10.root.sx、pb-appstore、CrackBerry 等。

本仓库不重新分发上述第三方二进制；相关文件与本机截图仅用于记录个人设备的准备和实验过程。
