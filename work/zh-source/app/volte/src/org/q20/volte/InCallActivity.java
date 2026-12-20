// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The call screen: what the call is doing, for how long, and the six buttons. The DTMF pad
// replaces the buttons while it is open.

package org.q20.volte;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class InCallActivity extends Activity implements Ims.Listener {
    private static final String[] DTMF = {
            "1", "2", "3",
            "4", "5", "6",
            "7", "8", "9",
            "*", "0", "#",
    };

    private TextView numberView;
    private TextView stateView;
    private TextView detailView;
    private TextView timerView;
    private Button muteButton;
    private Button speakerButton;
    private Button holdButton;
    private Button hangupButton;
    private LinearLayout actions;
    private LinearLayout dtmfPad;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean finishing;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateTimer();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(build());
    }

    private View build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 12));

        numberView = Ui.text(this, "", 26, Ui.TEXT);
        numberView.setSingleLine(true);
        root.addView(numberView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 40), 0f));

        stateView = Ui.text(this, "", 15, Ui.GREEN);
        root.addView(stateView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 24), 0f));

        timerView = Ui.text(this, "", 13, Ui.DIM);
        root.addView(timerView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 20), 0f));

        detailView = Ui.text(this, "", 11, Ui.DIM);
        root.addView(detailView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        actions = Ui.column(this);

        LinearLayout row1 = Ui.row(this);
        muteButton = action("静音", Ui.KEY);
        muteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.setMute(!Ims.I.mute);
            }
        });
        row1.addView(muteButton, cell());

        speakerButton = action("免提", Ui.KEY);
        speakerButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.setSpeaker(!"speaker".equals(Ims.I.output));
            }
        });
        row1.addView(speakerButton, cell());

        Button pad = action("键盘", Ui.KEY);
        pad.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPad(true);
            }
        });
        row1.addView(pad, cell());
        actions.addView(row1, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54), 0f));

        LinearLayout row2 = Ui.row(this);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 54));
        r2.topMargin = Ui.dp(this, 8);
        holdButton = action("保持", Ui.KEY);
        holdButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.setHold(!"held".equals(Ims.I.callState));
            }
        });
        row2.addView(holdButton, cell());

        hangupButton = action("挂断", Ui.RED);
        hangupButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.hangup();
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 2f);
        hlp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        row2.addView(hangupButton, hlp);
        actions.addView(row2, r2);
        root.addView(actions);

        dtmfPad = Ui.column(this);
        dtmfPad.setVisibility(View.GONE);
        for (int r = 0; r < 4; r++) {
            LinearLayout row = Ui.row(this);
            for (int c = 0; c < 3; c++) {
                final String k = DTMF[r * 3 + c];
                Button b = Ui.key(this, k, 16);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Ims.I.dtmf(k);
                    }
                });
                row.addView(b);
            }
            dtmfPad.addView(row, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        LinearLayout hide = Ui.row(this);
        Button close = Ui.button(this, "收起键盘", Ui.KEY, 13);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPad(false);
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 34));
        clp.topMargin = Ui.dp(this, 4);
        hide.addView(close, clp);
        dtmfPad.addView(hide);

        root.addView(dtmfPad, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private Button action(String label, int color) {
        Button b = Ui.button(this, label, color, 15);
        return b;
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        p.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        return p;
    }

    private void showPad(boolean on) {
        actions.setVisibility(on ? View.GONE : View.VISIBLE);
        dtmfPad.setVisibility(on ? View.VISIBLE : View.GONE);
        detailView.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ims.I.addListener(this);
        finishing = false;
        handler.post(tick);
        if (!Ims.I.call) {
            finish();
            return;
        }
        refresh();
    }

    @Override
    protected void onPause() {
        Ims.I.removeListener(this);
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public void onImsChanged() {
        refresh();
    }

    private void refresh() {
        if (Ims.I.isIncoming()) {
            startActivity(new Intent(this, IncomingActivity.class));
            finish();
            return;
        }
        if (!Ims.I.call) {
            ended();
            return;
        }
        String num = Ims.I.number;
        if (num == null || num.length() == 0) {
            num = "未知号码";
        }
        numberView.setText(num);

        String st = Ims.I.callState;
        String text;
        int color = Ui.GREEN;
        if ("dialing".equals(st)) {
            text = "正在拨号…";
            color = Ui.AMBER;
        } else if ("alerting".equals(st)) {
            text = "对方振铃…";
            color = Ui.AMBER;
        } else if ("held".equals(st)) {
            text = "已保持";
            color = Ui.AMBER;
        } else if ("active".equals(st)) {
            text = "通话中";
        } else {
            text = st;
        }
        stateView.setText(text);
        stateView.setTextColor(color);

        StringBuilder d = new StringBuilder();
        if ("amr-wb".equals(Ims.I.codec)) {
            d.append("AMR-WB");
        } else if ("amr".equals(Ims.I.codec)) {
            d.append("AMR");
        }
        if (Ims.I.remoteHold) {
            if (d.length() > 0) {
                d.append(" · ");
            }
            d.append("对方已保持");
        }
        if ("speaker".equals(Ims.I.output)) {
            if (d.length() > 0) {
                d.append(" · ");
            }
            d.append("免提");
        }
        if (Ims.I.mute) {
            if (d.length() > 0) {
                d.append(" · ");
            }
            d.append("已静音");
        }
        detailView.setText(d.toString());

        muteButton.setText(Ims.I.mute ? "取消静音" : "静音");
        muteButton.setBackground(Ui.round(this, Ims.I.mute ? Ui.BLUE : Ui.KEY, 10));
        speakerButton.setText("speaker".equals(Ims.I.output) ? "听筒" : "免提");
        speakerButton.setBackground(Ui.round(this, "speaker".equals(Ims.I.output) ? Ui.BLUE : Ui.KEY, 10));
        holdButton.setText("held".equals(st) ? "恢复" : "保持");
        holdButton.setBackground(Ui.round(this, "held".equals(st) ? Ui.BLUE : Ui.KEY, 10));
        updateTimer();
    }

    private void ended() {
        if (finishing) {
            return;
        }
        finishing = true;
        stateView.setText("通话已结束" + (causeText(Ims.I.lastCause).length() > 0
                ? " · " + causeText(Ims.I.lastCause) : ""));
        stateView.setTextColor(Ui.DIM);
        hangupButton.setEnabled(false);
        muteButton.setEnabled(false);
        speakerButton.setEnabled(false);
        holdButton.setEnabled(false);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                finish();
            }
        }, 1500);
    }

    private void updateTimer() {
        if (Ims.I.callStartMs == 0 || !"active".equals(Ims.I.callState) && !"held".equals(Ims.I.callState)) {
            timerView.setText("");
            return;
        }
        long s = (System.currentTimeMillis() - Ims.I.callStartMs) / 1000;
        timerView.setText(String.format("%02d:%02d", s / 60, s % 60));
    }

    private static String causeText(String cause) {
        if (cause == null || cause.length() == 0 || "none".equals(cause)) {
            return "";
        }
        if ("local_hangup".equals(cause)) {
            return "已挂断";
        }
        if ("remote_hangup".equals(cause)) {
            return "对方挂断";
        }
        if ("busy".equals(cause)) {
            return "对方忙";
        }
        if ("declined".equals(cause)) {
            return "已拒接";
        }
        if ("not_found".equals(cause)) {
            return "号码不存在";
        }
        if ("unavailable".equals(cause)) {
            return "无法接通";
        }
        if ("forbidden".equals(cause)) {
            return "呼叫被拒绝";
        }
        if ("timeout".equals(cause)) {
            return "无应答";
        }
        if ("no_answer".equals(cause)) {
            return "无人接听";
        }
        if ("missed".equals(cause)) {
            return "未接来电";
        }
        if ("rejected".equals(cause)) {
            return "呼叫失败";
        }
        if ("registration_lost".equals(cause)) {
            return "IMS 注册丢失";
        }
        if ("media_timeout".equals(cause) || "media_failed".equals(cause)) {
            return "媒体中断";
        }
        return "呼叫失败";
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_ENDCALL) {
            Ims.I.hangup();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
