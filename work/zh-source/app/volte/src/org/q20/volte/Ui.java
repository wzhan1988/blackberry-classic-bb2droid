// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The few pieces of view code the three activities share. No layout files, no resources: the
// screens are built here so that the APK is one dex, one vector and one manifest.

package org.q20.volte;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF0B0F14;
    static final int CARD = 0xFF161C24;
    static final int KEY = 0xFF1F2731;
    static final int KEY_DOWN = 0xFF2B3644;
    static final int TEXT = 0xFFF2F5F8;
    static final int DIM = 0xFF8B97A6;
    static final int GREEN = 0xFF1FA463;
    static final int RED = 0xFFD93B3B;
    static final int BLUE = 0xFF2F6FD0;
    static final int AMBER = 0xFFC98A18;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(Context c, int color, float dp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(c, dp));
        return d;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }

    static Button button(Context c, String s, int color, float sp) {
        Button b = new Button(c);
        b.setText(s);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTextColor(TEXT);
        b.setAllCaps(false);
        b.setMinHeight(0);
        b.setMinWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setFocusable(false);
        b.setBackground(round(c, color, 10));
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        return b;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.weight = weight;
        return p;
    }

    /** A key of the dial pad or of the DTMF pad: fills its cell with a margin. */
    static Button key(Context c, String label, float sp) {
        Button b = button(c, label, KEY, sp);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        int m = dp(c, 3);
        p.setMargins(m, m, m, m);
        b.setLayoutParams(p);
        return b;
    }

    static void pad(View v, int dp) {
        int p = dp(v.getContext(), dp);
        v.setPadding(p, p, p, p);
    }

    static int dimColor(int color) {
        return Color.argb(90, Color.red(color), Color.green(color), Color.blue(color));
    }
}
