# Boot Chooser 简体中文界面（本地构建）

这是 bb2droid 的 Boot Chooser 应用的本地简体中文版本，针对 BlackBerry Classic 构建。
不改动原英文源码、原英文测试和原英文构建；只新增本地化层和中文构建目录。

## 产物

- `boot-chooser-zh.bar` — 可安装的开发模式 BAR
  - SHA-256：`216400df61d6cebe0474a06368da413ca24f932a5b4e0dbf26c3df07fcbc401e`
  - Package-Name：`org.bb2droid.bootchooser`
  - Package-Id：`testDev_bootchooser0e27d4af`（与原版相同，安装时会覆盖既有应用，不会变成第二个图标）
  - 应用版本：`1.2.0.3`（未改动）
- `screenshots/sheet.png` 及 14 张主机渲染截图（720×720）
- `fallback/boot-chooser-original-release.bar` — 原英文版 BAR，用于回退

## 已中文化的内容

应用自己绘制的所有静态界面文字，包括：

- 主界面、状态、下一步启动计划、操作按钮
- 进度页的 8 个步骤、计时、结果、取消/返回/完成按钮
- 设置页（默认系统、自动启动、倒计时、跳过键、开机时选择、重置）
- 详情页标签
- “工作原理”整页帮助文本
- 开机选择页、确认弹窗、提示横幅、重试/刷新等

中文字形由 Noto Sans CJK SC Regular/Bold 生成；拉丁字母和符号仍用 DejaVu Sans 2.33。
中文版使用按 UTF-8 字符边界换行的 `gfx_zh.c`，避免长中文文本在行尾出现 `?`。

## 尚未翻译 / 仍为英文的内容

以下文字不是应用里的静态界面，而是 boot chooser 服务通过 PPS 状态写入的数据；应用会原样显示：

- `last`（例如 `12-07 00:11 rehearsal-ok bundle=...`）
- `readywhy`、`why`、`todo`、`notice`、`ch_why`
- `log`（进度页底部日志）
- `bundle`、`tools`、`lock` 等技术状态值

另外：

- 产品名 `Android`、`BB10` 保留原样。
- 桌面图标和系统应用列表里的应用名仍是 **Boot Chooser**。BB10 BAR 打包脚本对 `Application-Name`
  校验为 ASCII，且说明非 ASCII 名称在设备上未验证，因此没有改 manifest；应用内部标题是“启动选择器”。

## 验证结果

- 中文界面主机测试：`ui-test PASS=48 FAIL=0`，14 张截图全部生成。
- 原项目主机测试（用最新中文 BAR 做第 2 节的包校验，第 3 节仍测英文源码）：
  `app-test PASS=71 FAIL=0`。
- 构建时的静态检查均通过：无 SDK 代码进入链接、解释器为 `/usr/lib/ldqnx.so.2`、
  仅依赖 `libc.so.3`、无特权指令。

已在手机上安装并启动：安装器返回 `CHOOSER app OK`；随后通过 PPS 启动，`/var/addons/bb2droid/state/app.fg` 心跳已更新，应用在前台运行。

实际体验：桌面图标名仍是 **Boot Chooser**；应用内界面为中文。由 boot chooser 服务提供的动态状态/日志仍为英文。

## 构建

依赖已放在本工作目录的 `build-deps/` 下：BB10 SDK 目标 sysroot（来自预构建工具链镜像）、
Homebrew LLVM 23、arm-unknown-linux-gnueabi GNU ld 2.45、DejaVu 2.33、Noto Sans CJK SC 和带 Pillow 的 venv。

```sh
cd "~/Downloads/BlackBerry Classic"
python3 build-deps/zh/translate_ui.py \
  bb2droid-src/bb10/boot-chooser-app/ui.c build-deps/zh/ui_zh.c
./build-deps/zh/build-zh.sh
./build-deps/zh/hosttest-zh.sh
```

原英文基线可单独重建和测试：

```sh
./build-deps/build-app-local.sh
PATH="$PWD/build-deps/venv/bin:$PATH" sh bb2droid-src/bb10/boot-chooser-app/hosttest.sh
```

## 安装（会替换手机上的 Boot Chooser 应用）

要求：手机在 BB10，已解锁；root SSH 链可用。重启过 BB10 时，先打开一次 BlackBerry World，
等约 2.5–3 分钟让 root 链和 boot chooser 服务起来。

当前 `bb2droid-src/bb10/boot-chooser-app/out/boot-chooser.bar` 已经是中文 BAR，`.sha256` 匹配；
`install.sh` 会通过手机上的 stock installer 替换同一个 Package-Id 的应用，并重启 boot chooser 服务。

```sh
cd "~/Downloads/BlackBerry Classic/bb2droid-src"
BB2DROID_SSH="~/Downloads/BlackBerry Classic/scripts/rootssh" \
  sh bb10/boot-chooser-app/install.sh
```

成功后应看到末行 `CHOOSER app OK ...`，并记录应用的 gid。安装后在 BB10 桌面点 Boot Chooser 图标，
即可看到中文界面（顶部标题为“启动选择器”）。

## 回退到原英文版

原英文 BAR 已保存在 `backup/boot-chooser-original-release.bar`（也放在本交付目录的 `fallback/` 下），
SHA-256 为 `06cd0f10bdc2674fd205910741541b6554793850eb95c676733000f4c9c59835`。

```sh
cd "~/Downloads/BlackBerry Classic"
cp backup/boot-chooser-original-release.bar \
  bb2droid-src/bb10/boot-chooser-app/out/boot-chooser.bar
(cd bb2droid-src/bb10/boot-chooser-app/out && \
  shasum -a 256 boot-chooser.bar > boot-chooser.bar.sha256)
cd bb2droid-src
BB2DROID_SSH="~/Downloads/BlackBerry Classic/scripts/rootssh" \
  sh bb10/boot-chooser-app/install.sh
```

Boot Chooser 服务本身不是这个应用；即使中文应用异常，服务和自动启动逻辑也不受影响。
通过上述 SSH/安装方式可恢复原英文 UI。

## 字体与许可

- DejaVu Sans 2.33：来自 mapnik 仓库中的 `dejavu-fonts-ttf-2.33` 目录，已与项目
  `dejavu-2.33.sha256` 逐文件核对。
- Noto Sans CJK SC Regular/Bold：来自 `notofonts/noto-cjk`，SHA-256 已固定在
  `build-deps/zh/make-font-zh.py` 中。
- 两套许可一并放入 BAR 的 `FONT-LICENSE.txt`（DejaVu 许可 + SIL Open Font License 1.1）。

只在本地制作和使用；仓库的贡献规则要求代码和消息为英文，本中文变体不准备提交上游。
