// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors

package org.bb2droid.hwtest;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.PowerManager;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The holster magnet works a hall switch that the kernel reports as SW_LID. Apps cannot read switches, so this
 * screen keeps a time list of what the switch causes: screen off and on (and keyboard/navigation config changes).
 * The list is filled by MainActivity's receiver for as long as the app is open, on any screen.
 */
final class LidScreen extends Screen {
    private static final ArrayList<String> LOG = new ArrayList<>();
    private static long lastWall;
    private static LidScreen live;

    private TextView state;
    private TextView list;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            act.handler.postDelayed(this, 1000);
        }
    };

    LidScreen(MainActivity a) {
        super(a);
    }

    static String actionName(String action) {
        if (Intent.ACTION_SCREEN_OFF.equals(action)) return "息屏";
        if (Intent.ACTION_SCREEN_ON.equals(action)) return "亮屏";
        if (Intent.ACTION_USER_PRESENT.equals(action)) return "解锁";
        return String.valueOf(action);
    }

    static void record(String what) {
        long now = System.currentTimeMillis();
        String gap = lastWall == 0 ? "" : "  (+" + duration(now - lastWall) + ")";
        LOG.add(0, Ui.clock(now) + "  " + what + gap);
        while (LOG.size() > 60) LOG.remove(LOG.size() - 1);
        lastWall = now;
        if (live != null) live.refresh();
    }

    static void configChanged(Configuration a, Configuration b) {
        if (a.hardKeyboardHidden != b.hardKeyboardHidden) {
            record("硬键盘" + (b.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_YES ? "已隐藏" : "可用"));
        }
        if (a.navigationHidden != b.navigationHidden) {
            record("导航" + (b.navigationHidden == Configuration.NAVIGATIONHIDDEN_YES ? "已隐藏" : "可用"));
        }
        if (a.keyboard != b.keyboard) record("键盘类型 " + b.keyboard);
    }

    private static String duration(long ms) {
        if (ms < 1000) return ms + " ms";
        if (ms < 60_000) return Ui.f("%.1f 秒", ms / 1000.0);
        return Ui.f("%d 分 %02d 秒", ms / 60_000, (ms / 1000) % 60);
    }

    @Override
    String title() {
        return "保护套";
    }

    @Override
    String hint() {
        return "C：清除 · 返回：桌面";
    }

    @Override
    View build() {
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(8));
        col.addView(Ui.text(act, "皮套磁铁驱动的是霍尔开关（SW_LID）。应用无法直接读取该开关，因此本列表会记录应用打开期间它触发的动作："
                + "把手机放入皮套再取出，每次都应新增一条「息屏」/「亮屏」。"
                + "若没有新增记录，说明保护套信号没有传到 Android。", 13, Ui.DIM));
        state = Ui.mono(act, 14);
        state.setPadding(0, Ui.dp(6), 0, Ui.dp(4));
        col.addView(state);
        list = Ui.mono(act, 14);
        col.addView(list);
        ScrollView sv = new ScrollView(act);
        sv.setFocusable(true); // lets the trackpad scroll it
        sv.setDefaultFocusHighlightEnabled(false);
        sv.addView(col);
        return sv;
    }

    @Override
    void onShow() {
        live = this;
        act.handler.post(tick);
    }

    @Override
    void onHide() {
        if (live == this) live = null;
        act.handler.removeCallbacks(tick);
    }

    @Override
    boolean preKey(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_C) return false;
        if (down(e)) {
            LOG.clear();
            lastWall = 0;
            refresh();
        }
        return true;
    }

    private void refresh() {
        if (list == null) return;
        PowerManager pm = act.getSystemService(PowerManager.class);
        Display d = act.getDisplay();
        Configuration c = act.getResources().getConfiguration();
        state.setText("当前屏幕 " + (pm != null && pm.isInteractive() ? "亮屏（可交互）" : "息屏")
                + " · 显示 " + (d != null ? displayState(d.getState()) : "?")
                + "\n硬键盘 " + (c.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO ? "可用" : "已隐藏")
                + " · " + LOG.size() + " 条事件");
        StringBuilder b = new StringBuilder();
        for (String s : LOG) b.append(s).append('\n');
        list.setText(b);
    }

    private static String displayState(int s) {
        switch (s) {
            case Display.STATE_ON: return "亮屏";
            case Display.STATE_OFF: return "息屏";
            case Display.STATE_DOZE: return "微亮(DOZE)";
            case Display.STATE_DOZE_SUSPEND: return "微亮挂起(DOZE_SUSPEND)";
            case Display.STATE_ON_SUSPEND: return "亮屏挂起(ON_SUSPEND)";
            case Display.STATE_VR: return "VR";
            default: return "未知";
        }
    }
}
