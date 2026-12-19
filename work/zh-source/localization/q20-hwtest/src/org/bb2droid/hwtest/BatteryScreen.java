// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors

package org.bb2droid.hwtest;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** BatteryManager broadcast and properties, PowerManager thermal status and headroom, and the kernel thermal zones. */
final class BatteryScreen extends Screen {
    private final BatteryManager bm;
    private final PowerManager pm;
    private TextView big;
    private TextView detail;
    private TextView thermal;
    private Intent last;
    private long lastAt;
    private int thermalStatus = -1;
    private long thermalAt;
    private BroadcastReceiver rx;
    private PowerManager.OnThermalStatusChangedListener tl;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            render();
            act.handler.postDelayed(this, 2000);
        }
    };

    BatteryScreen(MainActivity a) {
        super(a);
        bm = a.getSystemService(BatteryManager.class);
        pm = a.getSystemService(PowerManager.class);
    }

    @Override
    String title() {
        return "电池与温度";
    }

    @Override
    View build() {
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(8));
        big = Ui.text(act, "—", 34, Ui.TEXT);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(big);
        detail = Ui.mono(act, 14);
        col.addView(detail);
        col.addView(Ui.section(act, "温度"));
        thermal = Ui.mono(act, 14);
        col.addView(thermal);
        ScrollView sv = new ScrollView(act);
        sv.setFocusable(true); // lets the trackpad scroll it
        sv.setDefaultFocusHighlightEnabled(false);
        sv.addView(col);
        return sv;
    }

    @Override
    void onShow() {
        rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                last = i;
                lastAt = System.currentTimeMillis();
                render();
            }
        };
        Intent sticky = act.registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) {
            last = sticky;
            lastAt = System.currentTimeMillis();
        }
        if (pm != null) {
            thermalStatus = pm.getCurrentThermalStatus();
            thermalAt = System.currentTimeMillis();
            tl = s -> {
                thermalStatus = s;
                thermalAt = System.currentTimeMillis();
                render();
            };
            pm.addThermalStatusListener(act.getMainExecutor(), tl);
        }
        act.handler.post(tick);
    }

    @Override
    void onHide() {
        act.handler.removeCallbacks(tick);
        if (rx != null) act.unregisterReceiver(rx);
        rx = null;
        if (pm != null && tl != null) pm.removeThermalStatusListener(tl);
        tl = null;
    }

    private void render() {
        if (detail == null) return;
        StringBuilder b = new StringBuilder();
        if (last == null) {
            big.setText("无电池广播");
        } else {
            int level = last.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = last.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = scale > 0 && level >= 0 ? level * 100 / scale : -1;
            int status = last.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            big.setText((pct >= 0 ? pct + " %" : "? %") + "  " + status(status));
            big.setTextColor(pct < 0 ? Ui.DIM : pct <= 15 ? Ui.BAD : pct <= 30 ? Ui.WARN : Ui.GOOD);
            int mv = last.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            int temp = last.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            b.append(Ui.f("电量       %d/%d", level, scale));
            b.append(Ui.f("\n电压       %s", mv > 0 ? Ui.f("%.3f V", mv / 1000.0) : "?"));
            b.append(Ui.f("\n温度       %s", temp != Integer.MIN_VALUE ? Ui.f("%.1f °C", temp / 10.0) : "?"));
            b.append("\n健康       ").append(health(last.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)));
            b.append("\n接入       ").append(plugged(last.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)));
            b.append("\n存在       ").append(Ui.yes(last.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false)));
            String tech = last.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
            b.append(" · ").append(tech != null && !tech.isEmpty() ? tech : "技术 ?");
            b.append("\n低电       ").append(Ui.yes(last.getBooleanExtra(BatteryManager.EXTRA_BATTERY_LOW, false)));
        }
        if (bm != null) {
            b.append("\n电流       ").append(microAmps(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)))
                    .append(" 当前，").append(microAmps(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE))).append(" 平均");
            int cc = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            int cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            b.append("\n充电计数   ").append(cc > 0 && cc != Integer.MAX_VALUE ? Ui.f("%d mAh", cc / 1000) : "?")
                    .append(" · 容量 ").append(cap >= 0 && cap != Integer.MIN_VALUE ? cap + " %" : "?");
            b.append("\n充电中     ").append(Ui.yes(bm.isCharging()));
            long left = bm.computeChargeTimeRemaining();
            if (left > 0) b.append(Ui.f(" · 充满还需 %d 分钟", left / 60000));
        }
        b.append("\n更新时间   ").append(lastAt > 0 ? Ui.clock(lastAt) : "—").append("（电池广播）");
        detail.setText(b);

        StringBuilder t = new StringBuilder();
        if (pm != null) {
            t.append("状态       ").append(thermal(thermalStatus)).append(" 自 ").append(Ui.clock(thermalAt));
            float hr = pm.getThermalHeadroom(10);
            t.append("\n余量       ").append(Float.isNaN(hr) ? "不支持" : Ui.f("%.2f（1.0 = 降频）", hr));
            t.append("\n省电模式   ").append(Ui.yes(pm.isPowerSaveMode())).append(" · 空闲 ").append(Ui.yes(pm.isDeviceIdleMode()))
                    .append(" · 交互 ").append(Ui.yes(pm.isInteractive()));
        }
        int shown = 0;
        int misses = 0;
        for (int i = 0; i < 40 && misses < 3; i++) {
            String type = Ui.read("/sys/class/thermal/thermal_zone" + i + "/type");
            if (type == null) {
                misses++;
                continue;
            }
            String raw = Ui.read("/sys/class/thermal/thermal_zone" + i + "/temp");
            String temp = "?";
            if (raw != null) {
                try {
                    long v = Long.parseLong(raw);
                    temp = Ui.f("%.1f °C", Math.abs(v) > 500 ? v / 1000.0 : (double) v);
                } catch (NumberFormatException ignored) {
                    temp = raw;
                }
            }
            t.append(Ui.f("\n区域 %-2d %-18s %s", i, type.length() > 18 ? type.substring(0, 18) : type, temp));
            shown++;
        }
        if (shown == 0) t.append("\n内核温度区：无法读取");
        thermal.setText(t);
    }

    private static String microAmps(int ua) {
        if (ua == Integer.MIN_VALUE || ua == 0) return "?";
        return Ui.f("%d mA", ua / 1000);
    }

    static String status(int s) {
        switch (s) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "充电中";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "放电中";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "未充电";
            case BatteryManager.BATTERY_STATUS_FULL: return "已充满";
            default: return "未知";
        }
    }

    static String health(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "良好";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "过热";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "损坏";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "电压过高";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "故障";
            case BatteryManager.BATTERY_HEALTH_COLD: return "过冷";
            default: return "未知";
        }
    }

    static String plugged(int p) {
        if (p == 0) return "否（电池供电）";
        StringBuilder b = new StringBuilder();
        if ((p & BatteryManager.BATTERY_PLUGGED_AC) != 0) b.append("AC ");
        if ((p & BatteryManager.BATTERY_PLUGGED_USB) != 0) b.append("USB ");
        if ((p & BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0) b.append("无线 ");
        return b.length() == 0 ? "? (" + p + ")" : b.toString().trim();
    }

    static String thermal(int s) {
        switch (s) {
            case PowerManager.THERMAL_STATUS_NONE: return "正常";
            case PowerManager.THERMAL_STATUS_LIGHT: return "轻微";
            case PowerManager.THERMAL_STATUS_MODERATE: return "中等";
            case PowerManager.THERMAL_STATUS_SEVERE: return "严重";
            case PowerManager.THERMAL_STATUS_CRITICAL: return "紧急";
            case PowerManager.THERMAL_STATUS_EMERGENCY: return "紧急";
            case PowerManager.THERMAL_STATUS_SHUTDOWN: return "关机保护";
            default: return "未知";
        }
    }
}
