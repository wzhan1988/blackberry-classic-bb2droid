# Android 系统镜像中文化（bb2droid / LineageOS 18.1）

> 说明：本文件记录的是通过 APK 资源注入/重签名实现的旧版中文化方案。
> 当前 dev 电话（telephony）镜像的源码构建版汉化、补丁与 WiFi/移动数据修复说明见
> [`../zh-source/README.md`](../zh-source/README.md) 与 [`../zh-source/fixes.md`](../zh-source/fixes.md)。

基于当前手机上的 `wifi-fix` 版本（已含 SystemUI 修复、Wi-Fi 修复），
只给系统镜像里**原本没有任何简体中文资源的应用**补上 `zh-rCN`：
应用名标签，以及默认启动器 Mora 10 Launcher 的全部界面文字。

## 中文化的应用（11 个）

| 应用 | 内容 | 签名（保持原样） |
|---|---|---|
| **Mora 10 Launcher** (`io.github.giannoccarol.mora10`) | 全部 192 条界面字符串，完整简体中文 | AOSP test platform key |
| **Local Contacts Backup** | 应用名：`本地联系人备份` | AOSP testkey |
| **Lineage Themes** | 应用名：`Lineage 主题` | AOSP testkey |
| **Module Metadata** | 应用名：`模块元数据` | AOSP testkey |
| **Bluetooth MIDI Service** | 应用名：`蓝牙 MIDI 服务` | AOSP test platform key |
| **Bookmark Provider** | 应用名：`书签提供程序` | AOSP testkey |
| **Android Shared Library** | 应用名：`Android 共享库` | AOSP test platform key |
| **PacProcessor** | 应用名：`PAC 处理器` | AOSP test platform key |
| **ProxyHandler** | 应用名：`代理处理程序` | AOSP test platform key |
| **Intent Filter Verification Service** | 应用名：`Intent 过滤器验证服务` | AOSP testkey |
| **Simple Device Configuration** | 应用名：`简易设备配置` | AOSP test platform key |

说明：

- 只新增 `res/values-zh-rCN/strings.xml`，没有改代码（`classes.dex` 与原型逐字节一致），
  资源 ID 全部保持不变。
- 签名按原 APK 的证书重签：原本使用 AOSP testkey 的继续用 testkey，原本使用
  AOSP platform test key 的继续用 platform test key，避免与已有用户数据或共享 UID 冲突。
- 基础应用（日历、图库、相机、设置、通讯录、电话、音乐、浏览器等）本来就有中文，
  未做改动；相机/计算器等少数应用的中文仍有部分缺项，属于“翻译不完整”，
  不在本次“没有中文”的范围内。

## 产物

- `release-fixed/` — 可直接交给 bb2droid 安装器的 release 文件夹
  （`system.img` 已替换 11 个 APK，`release.json` / `release-info.txt` 中的
  `system.img` SHA-256 已同步更新；其余文件与 `work/wifi-fix/release-fixed` 相同）
- `localized-apks/` — 11 个重新签名后的 APK
- `original-apks/` — 11 个原 APK，供回退/核对
- `translations/` — 新增的 `strings.xml` 原文
- `SHA256SUMS` — 上述 APK 和 `system.img` 的校验值

## 安装到手机

手机需在 BB10、已解锁，USB 连接且 root SSH 链已就绪：

```sh
cd "~/Downloads/BlackBerry Classic"
./scripts/bb2droid install --release work/zh-apps/release-fixed --storage emmc --without-app
```

安装器只替换 Android 的 system/vendor 镜像，**保留 Android 用户数据**。
装完在 Android 里把系统语言设为“简体中文”（设置 → 系统 → 语言和输入法 → 语言），
默认桌面、应用名就会显示中文。当前版本未加 `zh-rTW`；繁体中文用户看到的仍是英文。



## 实体键盘与简体拼音（Trime / 同文输入法）

> Trime 3.3.13：<https://github.com/osfans/trime>，GPL-3.0。这里只把它的默认方案改成
> 简体并用本机测试密钥重新签名后放入系统镜像；源码许可见上游仓库。

实体键盘本身的 `PM8922_keypad.kl` / `.kcm` 不需要增加“拼音键位”：它已经把每个键作为普通
Android 按键交给当前输入法。原来的系统只有 AOSP LatinIME（没有中文拼音），所以实体键盘
只能打拉丁字母。

已加入 **Trime（同文输入法）3.3.13，armeabi-v7a**：

- APK：`/system/product/app/Trime/Trime.apk`
- 原生库：`/system/product/lib/librime_jni.so`，应用目录下按系统应用惯例建立
  `lib/arm/librime_jni.so` 符号链接
- Rime 自带 `朙月拼音·简化字`（luna_pinyin_simp）方案和词典
- Trime 首次运行会在用户目录新建 `rime/default.custom.yaml`，而其代码里硬编码把
  `luna_pinyin` 写在第一位（繁体输出）。已修改 APK：
  - 把 `assets/shared/default.yaml` 的方案列表改为 `luna_pinyin_simp` 优先；
  - 把 `Rime.smali` 里生成 `default.custom.yaml` 的字符串也改成 `luna_pinyin_simp` 优先。
  这样新装或清数据后默认就是简体输出。
- 已把 Trime 的候选窗口模式默认值从“禁用”改为“系统默认”。使用实体键盘时虚拟键盘
  会自动收起，只显示候选词小窗；需要软键盘时点候选窗右上角的箭头即可切换。
- 新增一次性 init 服务：第一次启动 Android 时自动启用 Trime 并设为当前输入法。
  脚本只在确认 `settings secure default_input_method` 和 `enabled_input_methods` 已
  真正写入后才写 `/data/local/tmp/trime-ime-setup` 标记，之后不再覆盖用户选择。
- 当前系统设置 `show_ime_with_hard_keyboard=0`，实体键盘输入不会弹出软键盘。

## 当前手机实测（2026-12-18）

- 用实体 PM8922 键盘输入 `nihao`，候选窗显示 `你好`，方案为 `朙月拼音·简化字`；
- 候选词小窗显示，虚拟键盘自动收起；
- 当前输入法为同文输入法（Trime）；
- 当前手机的用户数据里已手动设置候选窗口模式和简体方案；release 里也已包含同样的
  默认值修复，以后重装或清数据后会直接使用简体候选模式。

使用：

1. 安装本 release 并首次启动 Android；
2. 在任意输入框用实体键盘直接输入拼音（如 `nihao`），用空格/数字或点触候选词；
3. 若没有自动切换，可到 设置 → 系统 → 语言和输入法 → 虚拟键盘 → 管理键盘，
   启用“同文输入法”，再把当前键盘切换为它；
4. 在 Trime 设置里可切换方案（默认已是“朙月拼音·简化字”）、调整候选栏和按键绑定；
5. 要改回纯英文输入，可在同一处把当前键盘改回 Android Keyboard (AOSP)。
   Trime 内也可用 Shift 临时输入西文。

注意：Trime 是重新签名后放入 system 的（为修改默认方案），之后不能直接用官方签名的
同版本 APK 覆盖安装；如需升级 Trime，应替换系统镜像里的 APK 并重新签名。

## 回退

把 `original-apks/` 里对应的 APK 换回 `system.img`（或重新安装
`work/wifi-fix/release-fixed`）即可。原始完整 release 仍在 `work/wifi-fix/release-fixed/`。

## 验证

已在主机上验证：

- 11 个 APK 的 `classes.dex` 与原型一致；
- 资源 ID 集合与原型完全一致；
- 每个 APK 都包含 `zh-rCN` 资源，`aapt2 dump resources` 能看到中文；
- 签名证书与原 APK 一致（platform 或 testkey）；
- 修改后的 release 通过 bb2droid 安装器自带的 `Release.verify()` 校验。
