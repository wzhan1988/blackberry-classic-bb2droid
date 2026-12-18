# BlackBerry Classic (Q20) · LineageOS 18.1（bb2droid 0.2.2）准备说明

> 当前状态：本目录的环境和资源已准备好，**还没有连接或改动你的手机**。
> 从第 4 节开始需要手机在手；Root 会清空手机数据，请先看完第 6 节的风险说明。

> **设备检测更新（2026-12-18）**：照片显示这台手机是 **SQC100-5**，软件版本
> **10.3.3.2129**（通常对应 OS 10.3.3.3204，请下滑 About 页确认“OS 版本”）。
> 这**不是** bb2droid 官方支持的 SQC100-1 + BB10 10.3.3.3216 组合。第 4 节的 Root
> 流程不能直接照做：需要先升级到官方 10.3.3.3216，而且仍然属于未验证的 SQC100-5
> 路线，详见第 8 节。

## 效果预览

以下均为这台 **SQC100-5** 的实机截图（2026-12-18）：BB10 下的中文 Boot Chooser、
Android 11 中文化后的桌面与同文输入法，以及电池计量器读取失败的诊断现场。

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

## 1. 方案

这不是传统刷机：不写 boot 分区、不刷固件、不改 BB10。手机仍然先启动 BB10，由
Boot Chooser 停掉 QNX 后把 CPU 交给 Linux 内核，Android 11（LineageOS 18.1）
从 BB10 数据分区里的镜像文件启动（`--storage emmc`）。重启 Android 即回到 BB10。

完整方案来源：

- 说明页：<https://giannoccarol.github.io/roms/blackberry-classic/>
- 项目与安装文档：<https://github.com/giannoccarol/bb2droid>
- macOS 上刷 Root 的中文指南（本目录已 clone）：`bb10-macos-guide/`

## 2. 已准备的环境

| 项目 | 状态 |
|---|---|
| 主机 | macOS 26.7.4 arm64，磁盘可用 > 60 GiB |
| Python | 3.9.6（安装器只要求 3.8+，且只用标准库） |
| SSH | 系统 OpenSSH 10.5p1；已验证包含 `ssh-rsa`、`aes128-ctr`、`hmac-sha1`、`diffie-hellman-group14-sha1` |
| 7-Zip | `/opt/homebrew/bin/7zz`（已用来解固件） |
| 刷机工具 | `bb10mt 0.6.0.0 beta 4`（Apple Silicon 原生），启动正常 |
| 备用连接 | paramiko 3.5.1 已装到 `tools/pylibs`，供 `scripts/bbssh` 使用 |

## 3. 已下载 / 生成的资源

### 3.1 下载并校验

| 文件 | 大小 | 校验 |
|---|---|---|
| `downloads/bb2droid-classic-0.2.2-testkeys-standard-test-keys.zip` | 542,629,264 B | SHA-256 `7972b349…aec541f` 与发布页 `.sha256` 一致 |
| `downloads/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.7z` | 1,592,660,159 B | SHA-256 `bae7cd04…a3d57f8` 一致 |
| `downloads/autoroot/autoroot_v4.zip` | 23 MB | 来自 bb10.root.sx 的 AutoRoot v4 |
| 解压后的 release | 约 1.4 GB | `shasum -a 256 -c SHA256SUMS` 全部 OK |
| GPU 驱动（10 个文件） | 约 3.9 MB | 已由安装器自己的 SHA-256 表校验并缓存到 `bb2droid-config/cache/gpu-driver/` |

说明：Classic/Q20 使用与 Z30、Leap 相同的官方 10.3.3.3216 合并包，文件名里没有 SQC100 是正常的。

### 3.2 生成的 Root 材料

- 自己的 root 登录密钥：`keys/bb10_root_rsa`（RSA 4096，无口令）及 `.pub`。
  公钥已写入 `bb10-macos-guide/bb10-root/patchdata/var/etc/ssh/authorized_keys2`；
  AutoRoot 压缩包里作者公开的 key（`lc@t560`）已删除。
- 已从官方 10.3.3.3216 autoloader 构建打好补丁的镜像：

  `bb10-macos-guide/bb10-root/build/`

  | 文件 | 用途 |
  |---|---|
  | `Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.unsigned` | **要刷的 Root 系统镜像**（2.8 GB，含 `use.root` 和新 SSH 公钥） |
  | `Z30_10.3.03.3216_STA100-1-2-3-4-5-6.1.signed` | 原厂 radio，必须与上面的系统镜像同一条命令刷入 |
  | `Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.signed` | 原厂系统镜像，用于恢复官方 10.3.3.3216 |

  已验证：`.0.unsigned` 中有 `use.root`（2 处）和你的公钥标记 `bb2droid-classic`（1 处）；
  `.0.signed` 中两者都没有。bundle 中间文件和 `_os.exe/_radio.exe` 已删除。
- SQC100-1 的 loader：`bb10-macos-guide/bb10-root/myloaders/loader_9600270A-00.bin`。
  SQC100-1 的硬件 ID 是 `9600270A`；工具表里没有它，所以借用 SQC100-2（`9400270A`）
  的 LDR_00 loader 并改名。该文件与从官方 autoloader 的 `cap.exe` 中提取出的
  `loader_9400270A-00.bin` 字节相同（SHA-256 `108ab674…17e575ef`）。
- 已实测 `bb10mt batch` 成功生成上述镜像。

### 3.3 安装器配置与包装脚本

- `bb2droid-config/config`：`ssh_key=~/Downloads/BlackBerry Classic/keys/bb10_root_rsa`（权限 600）。
- `scripts/bb2droid`：自动设置 `BB2DROID_CONFIG_DIR`，调用 release 里的安装器。
- `scripts/rootssh`：用系统 `ssh` + 旧算法直接进 root shell。
- `scripts/bbssh`：系统 ssh 连不上时的 paramiko 备用方案。
- `scripts/bb10mt`：工具包装。
- `scripts/verify.sh`：重新校验所有资源（不碰手机）。

目录结构：

```
BlackBerry Classic/
├── README.md                     ← 本文件
├── bb10-macos-guide/             ← macOS 刷 Root 指南 + bb10-root 工具
├── bb2droid-0.2.2-testkeys-standard-test-keys/  ← ROM release + 安装器
├── bb2droid-config/              ← 安装器配置 + GPU 驱动缓存
├── downloads/                    ← ROM zip、固件 7z、AutoRoot v4
├── keys/                         ← 自己的 root SSH 密钥
├── scripts/                      ← 包装脚本
└── tools/                        ← 并行下载器、paramiko
```

## 4. 接下来的步骤（需要手机）

### 4.1 先确认机型和版本

必须是 **BlackBerry Classic SQC100-1**，系统 **BB10 10.3.3.3216**。
在手机上：设置 → 关于，查看型号和软件版本。

如果版本不是 10.3.3.3216，或不确定，先不要继续，先告诉我实际型号/版本。
本项目只支持这一组合；其他型号/版本即使刷入也可能无法启动或安装器拒绝。

### 4.2 刷 Root 前的准备

- 备份手机数据（Root 会清空用户分区）。
- 电量至少 50%，准备好能传数据的 USB 线，直接插 Mac 的 USB 口，不用 hub。
- 建议拔出 SIM 卡和 SD 卡；关闭「USB 大容量存储」。
- 记住锁屏密码，刷机过程中 BootROM 可能会问。

### 4.3 刷入 Root 镜像

先运行下面命令（它会停在等待设备）：

```bash
cd "~/Downloads/BlackBerry Classic/bb10-macos-guide/bb10-root"
./bb10mt flash -r myloaders -i "build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.unsigned,build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.1.signed"
```

然后：手机关机 → 保持 USB 线连接（或重新插上）→ 工具识别后开始刷。
日志应出现：

```
loader: myloaders/loader_9600270A-00.bin
Sending loader to device... [100%]
Running loader...
Flashing 2 files...
```

约 4 分钟。OS + radio 必须写在同一条命令里；只刷 OS 会导致手机不启动。
刷完前的红灯/黑屏是正常的；结尾的 `LIBUSB_ERROR_OTHER` 是设备重启断开 USB，可忽略。

> 如果手机当前不是 10.3.3.3216，不要直接刷 Root 镜像；可先用同一目录下的
> `.0.signed` + `.1.signed` 刷回官方 3216（同样带 `-r myloaders`，且同样两个文件一条命令）。

### 4.4 首次开机与 Root 验证

- 手机会重启，可能进入初始化向导。跳过方法见 `bb10-macos-guide/docs/03-flash.md`
  （屏幕阅读器三步电源键的技巧）；也可以看
  <https://pb-appstore.netlify.app/resources> 的 “Fix Stuck at WiFi Setup”。
- 进入桌面后，按指南建议打开一次 **BlackBerry World**；AutoRoot 的 root 链每次开机约
  2.5 分钟后才启动。
- 等通知栏出现 root 成功提示。Mac 上的 USB 网卡应出现 `169.254.0.1` 设备侧地址。

验证 root SSH（在项目根目录执行）：

```bash
cd "~/Downloads/BlackBerry Classic"
./scripts/rootssh "id; ls /var/rootdata"
```

如果 `rootssh` 长时间连不上，可试备用方案：

```bash
./scripts/bbssh "id; ls /var/rootdata"
```

正常会看到 `uid=0(root)` 以及 `use.root`、`use.sshd`。

### 4.5 安装 bb2droid 到内部存储

保持 USB 连接、手机解锁、屏幕亮着。先只读检查：

```bash
cd "~/Downloads/BlackBerry Classic"
./scripts/bb2droid status
```

必须看到 `root shell: yes`、`AutoRoot: found`、固件版本为 10.3.3.3216，并确认剩余空间
足够（约 5.5 GiB）。如果显示 `AutoRoot: NOT FOUND`，在手机上以 root 建目录后重试：

```bash
./scripts/rootssh "mkdir -p /var/addons && chmod 755 /var/addons"
./scripts/bb2droid status
```

确认无误后安装（约 10 分钟）：

```bash
./scripts/bb2droid install --release release --storage emmc
```

默认 Android userdata 为 4 GiB，可用 `--userdata-gib N`（1–12）调整。
安装器会使用已缓存的 GPU 驱动，无需联网；安装过程中不要锁屏或拔线。

### 4.6 预演、arm、启动 Android

1. 在 BB10 桌面打开 **Boot Chooser**，点 **Start Android**。新安装处于预演模式，
   它走完步骤但不真正切换，跑完会恢复原状。
2. 预演通过后，在项目根目录执行：

   ```bash
   ./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set armed 1"
   ```

3. 再次在 Boot Chooser 里点 **Start Android**。BB10 会关闭，约 2–3 分钟后进入 Android。
   首次启动可能更久（格式化/优化）。

### 4.7 可选：开机自动进入 Android

这个 release 的 Boot Chooser 默认 `boot_dialog=1`、`auto=0`。打开自动启动：

```bash
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set auto 1"
```

之后每次 BB10 开机倒计时结束后自动进 Android。要回到 BB10：
在 Android 重启菜单里选 **Restart to BB10**，或暂时执行
`./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh disable"`。

## 5. 常用维护

```bash
# 更新：用新 release 重跑同一条 install，userdata 会保留
./scripts/bb2droid install --release release --storage emmc

# 卸载 bb2droid（root 不会撤销）
./scripts/bb2droid uninstall

# 留在 BB10、关闭 boot chooser
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh disable"

# 重新校验全部资源
./scripts/verify.sh
```

更新后 Boot Chooser 会回到预演模式，需要重新预演并 `set armed 1`。

## 6. 风险与当前功能限制

- **Root 会清空手机**，刷错镜像可能导致无法开机；项目只在一台 SQC100-1 验证过。
- Android 版本是 `userdebug`、SELinux permissive、userdata 不加密、使用公开 AOSP 测试密钥，
  **不要放重要数据**。
- 当前 release **没有通话/短信/移动数据/GPS**（紧急电话也不行），相机不可用，
  earpiece/headset 不可用，suspend 未实现（Android 下待机耗电明显），通知 LED/NFC/FM/视频输出未支持。
- 充电控制较新，**不要在无人看管时让手机在 Android 下充电**。
- 如果刷机中途失败，可用 `build/` 里的原厂 `.0.signed` + `.1.signed` 尝试恢复；
  但任何刷机操作都有风险。
- `patch.txt` 默认保留了 `sys.appworld`；不要把它加进 `removeapp`，否则 AutoRoot v4 的提权链会失效。

## 7. 参考

- 说明页与安装步骤：<https://giannoccarol.github.io/roms/blackberry-classic/>
- bb2droid 安装文档：<https://github.com/giannoccarol/bb2droid/blob/main/docs/install.md>
- 内部存储说明：<https://github.com/giannoccarol/bb2droid/blob/main/docs/emmc-install.md>
- AutoRoot 文档：<https://bb10.root.sx/blog/autoroot-v4>
- macOS 中文刷机指南（本地）：`bb10-macos-guide/README.md`

## 8. 本机是 SQC100-5 时的实验路线（未验证）

照片显示这台手机是 **SQC100-5**（硬件 ID 应为 `9C00270A`），软件版本
**10.3.3.2129**，大概率对应 OS 10.3.3.3204；请到 设置 → 关于 下滑确认“OS 版本”。
bb2droid 官方只测试过 SQC100-1 + 10.3.3.3216，README 明确写着其他 Classic 型号
“Not supported, not tested”。安装器本身不检查型号名，只校验 `/proc/boot/bide-msm8x60`
和 `trustzone-msm8x60` 是否为 10.3.3.3216 的两个文件；因此升级到 3216 后有尝试空间，
但风险和不确定项比 SQC100-1 高得多。

已额外准备：

- `bb10-macos-guide/bb10-root/myloaders/loader_9C00270A-00.bin`
  （同样借用 SQC100-2 的 LDR_00，已与官方 cap.exe 提取物做 SHA-256 比对）。
- 原厂 10.3.3.3216 的 `.0.signed` 和 `.1.signed` 已在 `bb10-macos-guide/bb10-root/build/`。

建议流程（每一步都会清空数据，风险自负）：

1. 备份手机。
2. **先升级到官方 10.3.3.3216**（本机目前不是 3216）：

   ```bash
   cd "~/Downloads/BlackBerry Classic/bb10-macos-guide/bb10-root"
   ./bb10mt flash -r myloaders -i "build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.signed,build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.1.signed"
   ```

   刷完让手机启动；如果出现初始化向导，可按 `bb10-macos-guide/docs/03-flash.md`
   跳过，或至少确认能进入 3216 系统后再关机。
3. 再按第 4.3 节刷 Root 镜像（`.0.unsigned` + `.1.signed`，同一条命令、带 `-r myloaders`）。
4. 后续按第 4.4–4.6 节验证 root、安装 bb2droid。

需要特别留意：

- 刷完 3216 后先运行 `scripts/bb10mt info`，确认手机报告的硬件 ID 是 `9C00270A`。
  如果不是，先停下，把输出发过来，需要重新做 loader 映射。
- SQC100-5 从未被该项目运行过；可能无法启动 Android，或出现硬件差异问题。
- Wi-Fi 校准文件可能不是安装器认识的版本；安装器会跳过未知文件，结果是 Android
  下可能没有 Wi-Fi（见 bb2droid `docs/install.md`）。
- 安装器仍会按 SQC100-1 + 3216 的固件哈希检查；只要升级到 3216 后这两个文件一致，
  它不会因为型号是 SQC100-5 而拒绝。

## 9. 仓库与数据管理

本目录已初始化为 git 仓库（`main` 分支）。为避免把几十 GB 的下载/解包镜像提交进去，
仓库只跟踪**文本类项目资料**：说明文档、脚本、配置、补丁/诊断记录和校验清单。

- 子模块：`bb10-macos-guide/`（上游 `7noemo/bb10-macos-guide`）和
  `bb2droid-src/`（上游 `giannoccarol/bb2droid`），只记录各自的 commit 指针。
- 已忽略：`downloads/`、`build-deps/`、`logs/`、`.cache/`、`tools/pylibs/`、
  bb2droid release 目录、`bb2droid-config/logs/`，以及 `*.img`、`*.apk`、`*.bar`、
  `*.zip`、`*.7z`、`*.log` 等二进制/运行期文件；`work/` 下只保留少量说明、
  脚本和补丁记录。
- `keys/bb10_root_rsa` 等私钥**不纳入版本控制**，只跟踪 `.pub` 公钥；需要时按
  README 第 3 节重新生成。
- 说明文档与脚本里的本机路径使用 `~` / `$HOME`，不包含本机用户名。
- `bb2droid-config/known_hosts`（设备 SSH host key）属于运行期材料，已忽略；
  首次连接手机时由 `scripts/rootssh` 自动写入。
- 大文件均可用 `scripts/verify.sh` 和各目录里的 `SHA256SUMS` 重新校验。

首次克隆后拉取子模块：

```bash
git submodule update --init --recursive
```

## 10. 鸣谢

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
  包括 bb10.root.sx、pb-appstore、CrackBerry 等，具体出处见第 7 节与
  `bb10-macos-guide/README.md` 的致谢。

本仓库不重新分发上述第三方二进制；相关文件与本机截图仅用于记录个人设备的准备和实验过程。
