// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors

package org.bb2droid.hwtest;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TransportInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.InputDevice;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Radios and system facts. Wi-Fi shows on/off, connected and signal only: never SSID, BSSID, MAC or IP.
 * Bluetooth shows the adapter state only (no name or address, which would need BLUETOOTH_CONNECT).
 */
final class SystemScreen extends Screen {
    private static final String[][] FEATURES = {
        {"蓝牙", PackageManager.FEATURE_BLUETOOTH},
        {"蓝牙 LE", PackageManager.FEATURE_BLUETOOTH_LE},
        {"Wi-Fi", PackageManager.FEATURE_WIFI},
        {"NFC", PackageManager.FEATURE_NFC},
        {"GPS", PackageManager.FEATURE_LOCATION_GPS},
        {"通话", PackageManager.FEATURE_TELEPHONY},
        {"后置相机", PackageManager.FEATURE_CAMERA},
        {"前置相机", PackageManager.FEATURE_CAMERA_FRONT},
        {"麦克风", PackageManager.FEATURE_MICROPHONE},
        {"音频输出", PackageManager.FEATURE_AUDIO_OUTPUT},
        {"USB 主机", PackageManager.FEATURE_USB_HOST},
        {"多点触控", PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT},
        {"加速度计", PackageManager.FEATURE_SENSOR_ACCELEROMETER},
        {"陀螺仪", PackageManager.FEATURE_SENSOR_GYROSCOPE},
        {"指南针", PackageManager.FEATURE_SENSOR_COMPASS},
        {"光线", PackageManager.FEATURE_SENSOR_LIGHT},
        {"距离", PackageManager.FEATURE_SENSOR_PROXIMITY},
        {"Vulkan", PackageManager.FEATURE_VULKAN_HARDWARE_VERSION},
    };

    private TextView radios;
    private TextView system;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            radios.setText(radios());
            act.handler.postDelayed(this, 2000);
        }
    };

    SystemScreen(MainActivity a) {
        super(a);
    }

    @Override
    String title() {
        return "无线与系统";
    }

    @Override
    View build() {
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(8), Ui.dp(8));
        col.addView(Ui.section(act, "无线（每 2 秒刷新）"));
        radios = Ui.mono(act, 13);
        col.addView(radios);
        col.addView(Ui.section(act, "系统"));
        system = Ui.mono(act, 13);
        system.setText(system());
        col.addView(system);
        ScrollView sv = new ScrollView(act);
        sv.setFocusable(true); // lets the trackpad scroll it
        sv.setDefaultFocusHighlightEnabled(false);
        sv.addView(col);
        return sv;
    }

    @Override
    void onShow() {
        act.handler.post(tick);
    }

    @Override
    void onHide() {
        act.handler.removeCallbacks(tick);
    }

    private String radios() {
        PackageManager pm = act.getPackageManager();
        StringBuilder b = new StringBuilder();
        b.append("蓝牙       ");
        BluetoothManager bm = act.getSystemService(BluetoothManager.class);
        BluetoothAdapter ad = bm != null ? bm.getAdapter() : null;
        if (ad == null) {
            b.append(pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ? "无适配器" : "不存在");
        } else {
            try {
                b.append(btState(ad.getState()));
            } catch (SecurityException e) {
                b.append("状态需要权限");
            }
        }
        b.append("\nWi-Fi      ");
        WifiManager wm = act.getSystemService(WifiManager.class);
        if (wm == null) {
            b.append("不存在");
        } else {
            b.append(wifiState(wm.getWifiState()));
            ConnectivityManager cm = act.getSystemService(ConnectivityManager.class);
            Network n = cm != null ? cm.getActiveNetwork() : null;
            NetworkCapabilities nc = n != null ? cm.getNetworkCapabilities(n) : null;
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                b.append(" · 已连接");
                b.append(nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? " · 互联网正常" : " · 未检测互联网");
                TransportInfo ti = nc.getTransportInfo();
                int rssi = Integer.MIN_VALUE;
                if (ti instanceof WifiInfo) {
                    WifiInfo wi = (WifiInfo) ti;
                    rssi = wi.getRssi();
                    b.append(Ui.f("\n           %d MHz (%s) · 链路 %d Mbps · %s", wi.getFrequency(), wi.getFrequency() > 4900 ? "5 GHz" : "2.4 GHz",
                            wi.getLinkSpeed(), standard(wi.getWifiStandard())));
                }
                if (rssi == Integer.MIN_VALUE || rssi <= -127) rssi = nc.getSignalStrength();
                if (rssi != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && rssi > -127) {
                    int lvl = wm.calculateSignalLevel(rssi);
                    b.append(Ui.f("\n           信号 %d dBm · 强度 %d/%d %s", rssi, lvl, wm.getMaxSignalLevel(), bars(lvl, wm.getMaxSignalLevel())));
                }
            } else {
                b.append(" · 未连接");
            }
        }
        b.append("\n特性       ");
        int col = 0;
        for (String[] f : FEATURES) {
            String item = (pm.hasSystemFeature(f[1]) ? "+" : "-") + f[0];
            if (col + item.length() + 1 > 44) {
                b.append("\n          ");
                col = 0;
            }
            b.append(' ').append(item);
            col += item.length() + 1;
        }
        return b.toString();
    }

    private static String bars(int lvl, int max) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 1; i <= max; i++) s.append(i <= lvl ? '#' : '.');
        return s.append(']').toString();
    }

    private String system() {
        StringBuilder b = new StringBuilder();
        b.append("型号       ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" (").append(Build.DEVICE).append(')');
        b.append("\nSoC        ").append(buildField("SOC_MANUFACTURER")).append(' ').append(buildField("SOC_MODEL")).append(" · 主板 ").append(Build.BOARD);
        b.append("\nAndroid    ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(") · 补丁 ")
                .append(Build.VERSION.SECURITY_PATCH);
        b.append("\n构建       ").append(Build.DISPLAY);
        b.append("\n           ").append(Build.TYPE).append(' ').append(Build.TAGS);
        b.append("\n内核       ").append(System.getProperty("os.version"));
        b.append("\nABI        ").append(String.join(" ", Build.SUPPORTED_ABIS));
        int cores = Runtime.getRuntime().availableProcessors();
        b.append("\nCPU        ").append(cores).append(" 个核心在线");
        String online = Ui.read("/sys/devices/system/cpu/online");
        if (online != null) b.append(" (").append(online).append(')');
        for (int i = 0; i < 8; i++) {
            String max = Ui.read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            String cur = Ui.read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            String gov = Ui.read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_governor");
            if (max == null && cur == null) continue;
            b.append(Ui.f("\n  CPU%d     %s / %s MHz · %s", i, mhz(cur), mhz(max), gov != null ? gov : "?"));
        }
        ActivityManager am = act.getSystemService(ActivityManager.class);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            b.append("\nRAM        ").append(Ui.mb(mi.totalMem)).append(" 总计 · ").append(Ui.mb(mi.availMem)).append(" 可用")
                    .append(mi.lowMemory ? " · 内存偏低" : "");
            b.append("\n           应用堆 ").append(am.getMemoryClass()).append(" MB（大堆 ").append(am.getLargeMemoryClass()).append(" MB）");
            b.append(" · GLES ").append(am.getDeviceConfigurationInfo().getGlEsVersion());
        }
        StatFs st = new StatFs(Environment.getDataDirectory().getPath());
        b.append("\n/data      ").append(Ui.mb(st.getTotalBytes())).append(" 总计 · ").append(Ui.mb(st.getAvailableBytes())).append(" 可用");
        DisplayMetrics dm = act.getResources().getDisplayMetrics();
        Display d = act.getDisplay();
        android.graphics.Rect wb = act.getWindowManager().getMaximumWindowMetrics().getBounds();
        b.append(Ui.f("\n屏幕       %d×%d px · %d dpi · %.0f×%.0f dp", wb.width(), wb.height(), dm.densityDpi,
                wb.width() / dm.density, wb.height() / dm.density));
        if (d != null) b.append(Ui.f(" · %.1f Hz", d.getRefreshRate()));
        Configuration c = act.getResources().getConfiguration();
        b.append(Ui.f(" · 字体 %.2f", c.fontScale));
        b.append("\n输入       键盘 ").append(c.keyboard == Configuration.KEYBOARD_QWERTY ? "qwerty" : String.valueOf(c.keyboard))
                .append(c.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO ? "（展开）" : "（收起）")
                .append(" · 导航 ").append(nav(c.navigation))
                .append(" · 触摸 ").append(c.touchscreen == Configuration.TOUCHSCREEN_FINGER ? "手指" : String.valueOf(c.touchscreen));
        b.append("\n输入设备");
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice dev = InputDevice.getDevice(id);
            if (dev == null || dev.isVirtual()) continue;
            b.append("\n  ").append(dev.getName()).append(" · ").append(sources(dev));
        }
        b.append("\n运行时间    ").append(uptime(SystemClock.elapsedRealtime()));
        return b.toString();
    }

    private static String sources(InputDevice d) {
        StringBuilder b = new StringBuilder();
        int s = d.getSources();
        if ((s & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) {
            b.append(d.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC ? "键盘 " : "按键 ");
        }
        if ((s & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) b.append("方向键 ");
        if ((s & InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN) b.append("触摸屏 ");
        if ((s & InputDevice.SOURCE_TRACKBALL) == InputDevice.SOURCE_TRACKBALL) b.append("轨迹球 ");
        if ((s & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) b.append("鼠标 ");
        return b.length() == 0 ? Ui.f("0x%x", s) : b.toString().trim();
    }

    private static String nav(int n) {
        switch (n) {
            case Configuration.NAVIGATION_NONAV: return "无";
            case Configuration.NAVIGATION_DPAD: return "方向键";
            case Configuration.NAVIGATION_TRACKBALL: return "轨迹球";
            case Configuration.NAVIGATION_WHEEL: return "滚轮";
            default: return "?";
        }
    }

    private static String mhz(String khz) {
        if (khz == null) return "?";
        try {
            return String.valueOf(Long.parseLong(khz) / 1000);
        } catch (NumberFormatException e) {
            return khz;
        }
    }

    private static String uptime(long ms) {
        long s = ms / 1000;
        return Ui.f("%d 小时 %02d 分 %02d 秒", s / 3600, (s / 60) % 60, s % 60);
    }

    private static String btState(int s) {
        switch (s) {
            case BluetoothAdapter.STATE_ON: return "开";
            case BluetoothAdapter.STATE_OFF: return "关";
            case BluetoothAdapter.STATE_TURNING_ON: return "正在开启";
            case BluetoothAdapter.STATE_TURNING_OFF: return "正在关闭";
            default: return "状态 " + s;
        }
    }

    private static String wifiState(int s) {
        switch (s) {
            case WifiManager.WIFI_STATE_ENABLED: return "开";
            case WifiManager.WIFI_STATE_DISABLED: return "关";
            case WifiManager.WIFI_STATE_ENABLING: return "正在开启";
            case WifiManager.WIFI_STATE_DISABLING: return "正在关闭";
            default: return "未知";
        }
    }

    private static String standard(int s) {
        switch (s) {
            case 1: return "旧版 a/b/g";  // ScanResult.WIFI_STANDARD_LEGACY
            case 4: return "802.11n";       // WIFI_STANDARD_11N
            case 5: return "802.11ac";      // WIFI_STANDARD_11AC
            case 6: return "802.11ax";      // WIFI_STANDARD_11AX
            default: return "标准 ?";
        }
    }

    /** Build.SOC_MANUFACTURER and Build.SOC_MODEL exist from Android 12; on Android 11 (the fork's build) Build.HARDWARE stands in. */
    private static String buildField(String name) {
        try {
            return String.valueOf(Build.class.getField(name).get(null));
        } catch (ReflectiveOperationException e) {
            return name.equals("SOC_MODEL") ? Build.HARDWARE : "-";
        }
    }

}
