// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors

package org.bb2droid.hwtest;

import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Arrays;

/** Vibrator: short, long, pattern, four strengths (if the HAL has amplitude control) and two predefined effects. */
final class VibrationScreen extends Screen {
    private static final String[] LABELS = {
        "短振 40 ms", "长振 1 s", "节奏 ×3", "强度 25 %", "强度 50 %",
        "强度 75 %", "强度 100 %", "点击效果", "重击", "停止",
    };

    private final Vibrator vib;
    private final android.content.Context ctx;
    private TextView status;
    private View first;

    VibrationScreen(MainActivity a) {
        super(a);
        // The default vibrator, the same one VibratorManager.getDefaultVibrator() returns on Android 12;
        // VibratorManager itself does not exist on Android 11 (the fork's build), so it is not named here.
        vib = a.getSystemService(Vibrator.class);
        ctx = a;
    }

    @Override
    String title() {
        return "振动";
    }

    @Override
    String hint() {
        return "Alt+1…9、0：停止 · 返回：桌面";
    }

    @Override
    View build() {
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(6), Ui.dp(4), Ui.dp(6), Ui.dp(6));
        TextView info = Ui.mono(act, 13);
        info.setText(describe());
        col.addView(info);
        for (int r = 0; r < 5; r++) {
            LinearLayout row = Ui.row(act);
            for (int k = 0; k < 2; k++) {
                int i = r * 2 + k;
                TextView b = Ui.button(act, (i == 9 ? "0" : String.valueOf(i + 1)) + "  " + LABELS[i], v -> run(i));
                row.addView(b, Ui.cell());
                if (i == 0) first = b;
            }
            col.addView(row);
        }
        status = Ui.text(act, "请选择一个振动模式。", 15, Ui.ACCENT);
        status.setPadding(0, Ui.dp(6), 0, 0);
        col.addView(status);
        ScrollView sv = new ScrollView(act);
        sv.addView(col);
        return sv;
    }

    @Override
    View defaultFocus() {
        return first;
    }

    /** VibratorManager.getVibratorIds() on Android 12 and later, through reflection: Android 11 has no VibratorManager. */
    private String vibratorIds() {
        if (android.os.Build.VERSION.SDK_INT < 31) return "（Android 12 及以上）";
        try {
            Object vm = ctx.getSystemService(Class.forName("android.os.VibratorManager"));
            return Arrays.toString((int[]) vm.getClass().getMethod("getVibratorIds").invoke(vm));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "? (" + e.getClass().getSimpleName() + ")";
        }
    }

    private String describe() {
        if (vib == null || !vib.hasVibrator()) return "无振动器：hasVibrator() 为 false。请检查振动器 HAL。";
        StringBuilder b = new StringBuilder();
        b.append("振动器：是 · 振幅控制：").append(Ui.yes(vib.hasAmplitudeControl()));
        b.append("\n振动器 ID：").append(vibratorIds());
        int[] fx = vib.areEffectsSupported(VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK,
                VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_DOUBLE_CLICK);
        b.append("\n效果：点击 ").append(sup(fx[0])).append("，重击 ").append(sup(fx[1]))
                .append("，轻触 ").append(sup(fx[2])).append("，双击 ").append(sup(fx[3]));
        boolean[] pr = vib.arePrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK);
        b.append("\n原语：点击 ").append(Ui.yes(pr[0])).append("，轻触 ").append(Ui.yes(pr[1]));
        if (!vib.hasAmplitudeControl()) b.append("\n无振幅控制时，所有强度都会以最大强度振动。");
        return b.toString();
    }

    private static String sup(int s) {
        return s == Vibrator.VIBRATION_EFFECT_SUPPORT_YES ? "是" : s == Vibrator.VIBRATION_EFFECT_SUPPORT_NO ? "否" : "未知";
    }

    @Override
    boolean preKey(KeyEvent e) {
        int d = digit(e);
        if (d < 0) return false;
        run(d == 0 ? 9 : d - 1);
        return true;
    }

    private void run(int i) {
        if (vib == null) {
            status.setText("无振动器。");
            return;
        }
        if (i == 9) {
            vib.cancel();
            status.setText("已停止。");
            return;
        }
        VibrationEffect fx;
        String extra = "";
        switch (i) {
            case 0:
                fx = VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE);
                break;
            case 1:
                fx = VibrationEffect.createOneShot(1000, VibrationEffect.DEFAULT_AMPLITUDE);
                break;
            case 2:
                fx = VibrationEffect.createWaveform(new long[] {0, 120, 150, 120, 150, 400}, -1);
                break;
            case 7:
                fx = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK);
                break;
            case 8:
                fx = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK);
                break;
            default: {
                int pct = 25 * (i - 2);
                int amp = Math.max(1, Math.round(255 * pct / 100f));
                fx = VibrationEffect.createOneShot(600, amp);
                extra = Ui.f("，振幅 %d/255", amp) + (vib.hasAmplitudeControl() ? "" : "（无振幅控制：最大强度）");
            }
        }
        try {
            vib.vibrate(fx);
            status.setText(LABELS[i] + extra + " · " + Ui.clock(System.currentTimeMillis()));
        } catch (RuntimeException ex) {
            status.setText("vibrate() 失败：" + ex.getMessage());
        }
    }

    @Override
    void onHide() {
        if (vib != null) vib.cancel();
    }
}
