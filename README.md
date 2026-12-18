# BlackBerry Classic (Q20) · LineageOS 18.1 (bb2droid 0.2.2)

English | [简体中文](README.zh-CN.md)

Steps and solution notes for installing and booting Android 11 (LineageOS 18.1) from the
internal storage of a BlackBerry Classic with bb2droid, alongside BB10. Firmware, images,
APKs, private keys, and other large or sensitive files are not included in this repository.

> The officially supported combination is **SQC100-1 + BB10 10.3.3.3216**. Other models
> (including the SQC100-5 tested here) are untested. Confirm the model and OS version on
> the phone before proceeding and back up your data — rooting wipes user data.

## Implementation Steps

### 1. Prepare resources

- Download the bb2droid 0.2.2 release (testkeys / standard), the official BlackBerry
  10.3.3.3216 autoloader, and AutoRoot v4; links are under [Sources](#sources).
- Clone this repository with its submodules:

  ```bash
  git clone --recurse-submodules <this repository>
  # in an existing checkout
  git submodule update --init --recursive
  ```

- Generate your own root login key (private keys are never committed):

  ```bash
  ssh-keygen -t rsa -b 4096 -f keys/bb10_root_rsa -N ""
  ```

- Follow `bb10-macos-guide` to build the patched `.0.unsigned` image and the loader from the
  official autoloader with `bb10mt`, and write your public key into `authorized_keys2`.
- Put the bb2droid release in `bb2droid-0.2.2-testkeys-standard-test-keys/` and run
  `./scripts/verify.sh` to verify the resources.

### 2. Flash the root image

```bash
cd bb10-macos-guide/bb10-root
./bb10mt flash -r myloaders -i "build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.0.unsigned,build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.1.signed"
```

- Power off the phone, keep USB connected, and wait for the tool to detect it; about 4 minutes.
- **OS and radio must be flashed in the same command**; flashing only the OS can leave the
  phone unable to boot.
- If the phone is not on 10.3.3.3216, first restore it with `.0.signed` + `.1.signed`.
- If a flash fails, the same files with `-r myloaders` can restore the stock system.

### 3. Verify root

On first boot, open BlackBerry World once and wait about 2.5 minutes for AutoRoot to start.
Then, from the repository root:

```bash
./scripts/rootssh "id; ls /var/rootdata"
# fallback when the system ssh client cannot connect
./scripts/bbssh "id; ls /var/rootdata"
```

You should see `uid=0(root)` along with `use.root` and `use.sshd`.

### 4. Install bb2droid to internal storage

Keep the phone unlocked, the screen on, and USB connected:

```bash
./scripts/bb2droid status
./scripts/bb2droid install --release release --storage emmc
```

- `status` should report `root shell: yes`, `AutoRoot: found`, and firmware version 10.3.3.3216.
- Android userdata is 4 GiB by default; adjust it with `--userdata-gib N` (1–12).
- The installer only writes Android image files and does not modify the BB10 firmware;
  installation takes about 10 minutes.

### 5. Rehearse and boot Android

1. Open **Boot Chooser** on the BB10 home screen and tap **Start Android** to run a rehearsal.
2. After the rehearsal passes, run:

   ```bash
   ./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set armed 1"
   ```

3. Tap **Start Android** again. BB10 shuts down and Android starts after about 2–3 minutes.

Optional: start Android automatically at boot:

```bash
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh set auto 1"
```

### 6. Chinese UI and local fixes

`work/` holds the locally built fixes and localization artifacts:

| Item | Location |
|---|---|
| Simplified Chinese Boot Chooser | `dist/boot-chooser-zh/` |
| Simplified Chinese system apps | `work/zh-apps/` |
| SystemUI fix | `work/systemui-fix/` |
| Wi-Fi fix | `work/wifi-fix/` |
| Battery gauge diagnosis | `work/battery-check/diagnosis.md` |

Reinstall the localized release while keeping Android user data:

```bash
./scripts/bb2droid install --release work/zh-apps/release-fixed --storage emmc --without-app
```

### 7. Maintenance

```bash
# Update: run the same install again; userdata is kept
./scripts/bb2droid install --release release --storage emmc

# Uninstall bb2droid (root is not removed)
./scripts/bb2droid uninstall

# Stay on BB10 and disable the boot chooser
./scripts/rootssh "sh /var/addons/bb2droid/data/boot-chooser.sh disable"

# Re-verify all resources
./scripts/verify.sh
```

## Sources

- bb2droid project and installation documentation: <https://github.com/giannoccarol/bb2droid>
- BlackBerry Classic / bb2droid page: <https://giannoccarol.github.io/roms/blackberry-classic/>
- Internal storage installation documentation: <https://github.com/giannoccarol/bb2droid/blob/main/docs/emmc-install.md>
- macOS flashing and root guide: <https://github.com/7noemo/bb10-macos-guide>
- bb2droid upstream: <https://github.com/meowingwhitey/bb2droid>
- AutoRoot and BB10 root research: <https://bb10.root.sx/>, <https://bb10.root.sx/blog/autoroot-v4>
- AutoRoot firmware archive and setup-skip tips: <https://pb-appstore.netlify.app/resources>
- Trime input method: <https://github.com/osfans/trime>
- Android Open Source Project: <https://source.android.com/>
- LineageOS: <https://lineageos.org/>

## Solution

**Startup method**: This is not a traditional flash. It does not write the boot partition,
flash firmware, or modify BB10. The phone still boots BB10 first. The Boot Chooser stops QNX
and hands the CPU to the Linux kernel; Android 11 (LineageOS 18.1) then boots from image
files on BB10's data partition (`--storage emmc`). Rebooting Android returns to BB10.

**Root**: AutoRoot's default public key is replaced with a user-generated SSH public key,
and `use.root` is injected into the 10.3.3.3216 system image. SQC100-1 has no official
loader, so the SQC100-2 loader is borrowed.

**Android and local enhancements**:

- System, vendor, and userdata images live on BB10's internal storage via `--storage emmc`,
  so updates can keep user data.
- SystemUI crashes and Wi-Fi configuration are fixed, and Simplified Chinese resources are
  added to system apps.
- Static UI strings in the Boot Chooser are localized with Noto Sans CJK and DejaVu fonts.
- Trime is included by default with a Simplified Chinese Pinyin scheme and a hardware-keyboard
  candidate window.
- Battery gauge failures are diagnosed (MAX17047/50 gets no response on I2C3), and charging
  is limited accordingly.

<p align="center">
  <img src="docs/images/boot-chooser-zh.png" width="300" alt="Boot Chooser main screen in Simplified Chinese">
  <img src="docs/images/boot-chooser-settings-zh.png" width="300" alt="Boot Chooser settings in Simplified Chinese">
</p>
<p align="center">
  <img src="docs/images/android-home-zh.png" width="300" alt="Android home screen with localized system apps">
  <img src="docs/images/trime-pinyin.png" width="300" alt="Trime Simplified Chinese Pinyin candidates">
</p>
<p align="center">
  <img src="docs/images/battery-gauge-missing.png" width="300" alt="Battery page reporting that the battery gauge could not be read">
</p>

**Risks and limitations**:

- Rooting wipes the phone; a wrong image can leave it unbootable. The project has only been
  verified on one officially supported model.
- Android is `userdebug` with SELinux permissive, unencrypted userdata, and public AOSP test
  keys. **Do not store important data.**
- This release has no calls, SMS, mobile data, or GPS; the camera, earpiece/headset, suspend,
  notification LED, NFC, FM radio, and video output are not supported. Standby battery drain
  under Android is noticeable.
- Do not leave the phone charging under Android unattended. If a flash fails, the official
  `.signed` images can be used for recovery.

## Acknowledgements

This project only organizes and connects the community's work; none of the core work was
done in this repository. Special thanks to:

- **[giannoccarol/bb2droid](https://github.com/giannoccarol/bb2droid)** — the bb2droid 0.2.2
  release, installer, Boot Chooser, and installation documentation for the BlackBerry Classic;
  and to its upstream **[meowingwhitey/bb2droid](https://github.com/meowingwhitey/bb2droid)**
  and all contributors, whose work provides the BB10-to-Linux handoff, kernel, Boot Chooser,
  installer, and Android device tree. The full list is in bb2droid's
  [Credits & Acknowledgements](https://github.com/giannoccarol/bb2droid#credits--acknowledgements).
- **Oleksandr (bb10root) / [bb10.root.sx](https://bb10.root.sx/)** — BB10 root research,
  AutoRoot v4, and the `bb10mt` flashing tool; root access here depends entirely on this work.
- **[7noemo/bb10-macos-guide](https://github.com/7noemo/bb10-macos-guide)** — the Chinese
  guide and helper scripts for flashing and rooting on macOS.
- **AOSP and LineageOS** — Android 11 (LineageOS 18.1), its build and test-signing setup;
  **the Linux kernel community, Qualcomm, Sony, and followmsi** — the MSM8960 platform,
  drivers, and kernel base.
- **[Trime](https://github.com/osfans/trime) / Rime** — the GPL-3.0 Chinese input method used
  here; **Noto Sans CJK and DejaVu** — the fonts for the localized Boot Chooser UI.
- **All authors of BlackBerry 10 / Classic community material, firmware archives, and
  documentation**, including bb10.root.sx, pb-appstore, and CrackBerry.

This repository does not redistribute the third-party binaries mentioned above; the files and
screenshots only record preparing and experimenting with a personal device.
