# 电池“读取电池计量器时出现问题”诊断（2026-12-18）

手机：BlackBerry Classic，型号 SQC100-5（HW ID 0x9C00270A，BB10 boardinfo 名称 CLASSICVZWNC）
系统：Android 11（bb2droid 0.2.2，命令含 q20_batt=on,rt,adc q20_charge=on）

## 结论

不是电池没电，也不是 Android 设置本身的问题。Android 侧的电池 HAL 没有拿到任何
battery power_supply，所以电量显示“未知”，设置页提示“读取电池计量器时出现问题”。
根因在内核的 MAX17047/50 电量计读取：I2C3 上 0x36 从开机起就没有应答（NAK），
100% 的轮询都失败，因此 q20_batt 没有注册 battery power_supply，充电监控也因此
出于安全把 Android 下的充电停掉（“gauge not answering: charging off until reboot”）。

在 BB10 下电池状态正常（能显示电量 26% 并 CHARGING），重新从 BB10 交给 Android 后
同样的错误立刻复现，所以是 Android/内核侧在这台 SQC100-5 上读不到电量计，而不是
电池或充电器坏了。

## 关键证据

Android（adb root）：

    $ cat /proc/q20_batt
    q20_batt: on rt=1 adc=1 poll=10s polls=106; q20_thermal=on fuse=0; q20_chg=leave
    gauge: NONE bus=1 bb10_state=0 reads=106 errors=106 in_a_row=106 age_s=0 i2c_xfers=107 i2c_errors=107
    gauge-regs: status=0000 devname=0000 designcap=0000 config=0000 ...

    $ dmesg | grep -iE "q20: batt|gauge"
    q20: batt: gauge at 0x36 does not answer (-107)
    q20: batt: no gauge reading: no power_supply (Android keeps seeing no battery)
    q20: batt: gauge read failed (-107), 1 in a row
    q20: charge: FAILED: gauge not answering: charging off until reboot

    $ dumpsys battery
    present: false, level: 0, voltage: 0, temperature: 0

    logcat:
    W BatteryBroadcastRcvr: Problem reading the battery meter.
    E BatteryStatsService: Unable to load Power Hal or power.stats HAL

同时 PMIC ADC 和充电器仍然正常，说明电池本身有电、温度正常、识别为 Classic 电池：

    adc: ok ... temp=25.2C id ... classic=1 vbat ... 3801mV
    rt: ok ... batt_inserted=1 fastchg=0 ...
    android: online=1 status=3 health=0 present=1 (charger) capacity=0 (-) charging=0

在 Android 下接 USB 时电池电压从 3958 mV 降到约 3780 mV，充电已被停掉。

## BB10 侧

从 Android 执行 adb reboot 回到 BB10 后，root SSH 正常，BB10 电池状态对象：

    $ cat /pps/services/BattMgr/status
    BatteryInfo:json:{"BatteryState":"READY","BatteryStatus":{"BatteryPresent":"YES",
      "BatteryId":346,"StateOfBattery":"OK","StateOfCharge":26,"StateOfHealth":100}}
    ChargerInfo::CHARGING

再通过 SSH 执行 `boot-chooser.sh go` 重新交给 Android，结果电量计依然 NAK。
BB10 的板级 I2C 表（/proc/boot/libgetboardinfo.so.1）中 CLASSICVZWNC 仍把
fgauge 声明在 i2c3 0x36，与代码假设一致；但 Android 的 Linux 驱动在这台机器上
始终收不到它的 ACK。

## 影响与建议

- 当前 Android 下：电量显示未知、充电被安全禁用，不要长时间停留在 Android。
- 充电请留在 BB10（已重启回 BB10，当前约 26%，正在充电）。
- 如果要在 Android 下使用，需要内核侧进一步查：为什么 BB10 交给 Linux 后
  GSBI3/0x36 的电量计不再 ACK（variant 硬件差异、上电/复位、I2C 上拉或时钟等），
  仅靠设置或重启解决不了。该机型 SQC100-5 本身也不是 bb2droid 官方支持型号。
