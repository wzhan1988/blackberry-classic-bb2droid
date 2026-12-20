// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The dial pad: the state of the IMS link on top, the number, the keys and the call button.
// A tel: intent (VIEW or DIAL) fills the number in.

package org.q20.volte;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity implements Ims.Listener {
    private static final String[] KEYS = {
            "1", "2", "3",
            "4", "5", "6",
            "7", "8", "9",
            "*", "0", "#",
    };

    private TextView status;
    private TextView numberView;
    private Button callButton;
    private Button backToCall;
    private final StringBuilder number = new StringBuilder();
    private int openedCallId;
    private long seenErrorAt;
    private boolean callKeyDown;
    private boolean callKeyLong;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(build());
        Ims.I.start();
        TelecomBridge.init(this);
        startService(new Intent(this, ImsService.class));
        handleIntent(getIntent());
    }

    private View build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 10), 0);
        status = Ui.text(this, "", 12, Ui.DIM);
        status.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        head.addView(status, Ui.lp(0, Ui.dp(this, 26), 1f));
        backToCall = Ui.button(this, "返回通话", Ui.BLUE, 12);
        backToCall.setVisibility(View.GONE);
        backToCall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCallUi();
            }
        });
        LinearLayout.LayoutParams blp = Ui.lp(Ui.dp(this, 84), Ui.dp(this, 26), 0f);
        blp.setMargins(Ui.dp(this, 6), 0, 0, 0);
        head.addView(backToCall, blp);

        Button history = Ui.button(this, "记录", Ui.KEY, 12);
        history.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, HistoryActivity.class));
            }
        });
        LinearLayout.LayoutParams hlp = Ui.lp(Ui.dp(this, 58), Ui.dp(this, 26), 0f);
        hlp.setMargins(Ui.dp(this, 6), 0, 0, 0);
        head.addView(history, hlp);
        root.addView(head);

        numberView = Ui.text(this, "", 30, Ui.TEXT);
        numberView.setSingleLine(true);
        numberView.setGravity(Gravity.CENTER);
        root.addView(numberView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 52), 0f));

        LinearLayout pad = Ui.column(this);
        pad.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        for (int r = 0; r < 4; r++) {
            LinearLayout row = Ui.row(this);
            for (int c = 0; c < 3; c++) {
                final String k = KEYS[r * 3 + c];
                Button b = Ui.key(this, k, 20);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        type(k);
                    }
                });
                row.addView(b);
            }
            pad.addView(row, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        root.addView(pad, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = Ui.row(this);
        bottom.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 10));
        Button del = Ui.button(this, "删除", Ui.KEY, 15);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (number.length() > 0) {
                    number.deleteCharAt(number.length() - 1);
                    showNumber();
                }
            }
        });
        del.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                number.setLength(0);
                showNumber();
                return true;
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 1f);
        dlp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        bottom.addView(del, dlp);

        callButton = Ui.button(this, "拨号", Ui.GREEN, 18);
        callButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dial();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 2f);
        clp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        bottom.addView(callButton, clp);
        root.addView(bottom);
        return root;
    }

    private void type(String k) {
        if (number.length() >= 32) {
            return;
        }
        number.append(k);
        showNumber();
    }

    private void showNumber() {
        if (number.length() == 0) {
            numberView.setText("输入号码");
            numberView.setTextColor(Ui.dimColor(Ui.TEXT));
        } else {
            numberView.setText(number);
            numberView.setTextColor(Ui.TEXT);
        }
        callButton.setEnabled(number.length() > 0);
        callButton.setTextColor(number.length() > 0 ? Ui.TEXT : 0x99FFFFFF);
    }

    private void dial() {
        String n = number.toString().trim();
        if (n.length() == 0) {
            return;
        }
        if (!Ims.I.isConnected()) {
            toast("IMS 守护进程未运行");
            return;
        }
        if (!Ims.I.isRegistered()) {
            toast("IMS 未注册，无法通话");
            return;
        }
        if (Ims.I.call) {
            toast("已有一路通话");
            openCallUi();
            return;
        }
        if (TelecomBridge.placeCall(this, n)) {
            // Telecom takes the call: its in-call screen and call log replace the screens of
            // this app
            number.setLength(0);
            showNumber();
            return;
        }
        if (!Ims.I.dial(n)) {
            toast("发送失败");
            return;
        }
        openedCallId = 0;
    }

    private void openCallUi() {
        if (Ims.I.isIncoming()) {
            startActivity(new Intent(this, IncomingActivity.class));
        } else if (Ims.I.call) {
            startActivity(new Intent(this, InCallActivity.class));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        Uri u = intent.getData();
        if (u == null) {
            return;
        }
        String s = u.getSchemeSpecificPart();
        if (s == null || s.length() == 0) {
            return;
        }
        int cut = s.indexOf(';');
        if (cut > 0) {
            s = s.substring(0, cut);
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '0' && c <= '9') || c == '*' || c == '#') {
                b.append(c);
            } else if (c == '+' && b.length() == 0) {
                b.append(c);
            }
        }
        if (b.length() > 0) {
            number.setLength(0);
            number.append(b);
            showNumber();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ims.I.addListener(this);
        refresh();
        if (!TelecomBridge.isReady() && Ims.I.isIncoming() && Ims.I.callId != openedCallId) {
            openedCallId = Ims.I.callId;
            startActivity(new Intent(this, IncomingActivity.class));
        }
    }

    @Override
    protected void onPause() {
        Ims.I.removeListener(this);
        super.onPause();
    }

    @Override
    public void onImsChanged() {
        refresh();
        if (!TelecomBridge.isReady() && Ims.I.call && !Ims.I.isIncoming()
                && Ims.I.callId != openedCallId) {
            openedCallId = Ims.I.callId;
            startActivity(new Intent(this, InCallActivity.class));
        }
        if (Ims.I.errorAt != seenErrorAt) {
            seenErrorAt = Ims.I.errorAt;
            if (Ims.I.lastError.length() > 0) {
                toast("操作失败：" + errText(Ims.I.lastError));
            }
        }
    }

    private static String errText(String reason) {
        if ("not_registered".equals(reason)) {
            return "IMS 未注册";
        }
        if ("busy".equals(reason)) {
            return "忙";
        }
        if ("emergency_not_supported".equals(reason)) {
            return "紧急号码需走电路域";
        }
        if ("bad_number".equals(reason)) {
            return "号码格式";
        }
        if ("not_sent".equals(reason)) {
            return "无法发送";
        }
        return reason;
    }

    private void refresh() {
        String s;
        int color;
        if (!Ims.I.isConnected()) {
            s = "未连接 imsd";
            color = Ui.RED;
        } else if ("registered".equals(Ims.I.regState)) {
            s = "已注册 IMS";
            if ("up".equals(Ims.I.dataCall)) {
                s += " · 数据已连接";
            } else {
                s += " · 数据未连接";
            }
            color = Ui.GREEN;
        } else if ("registering".equals(Ims.I.regState)) {
            s = "注册中…";
            color = Ui.AMBER;
        } else {
            s = "未注册";
            if (!"none".equals(Ims.I.regReason) && !"starting".equals(Ims.I.regReason)) {
                s += " · " + reasonText(Ims.I.regReason);
            }
            color = Ui.RED;
        }
        status.setText(s);
        status.setTextColor(color);

        backToCall.setVisibility(Ims.I.call ? View.VISIBLE : View.GONE);
        if (Ims.I.call) {
            backToCall.setText("返回通话");
        }
        showNumber();
    }

    private static String reasonText(String r) {
        if ("ims_data_call_down".equals(r)) {
            return "IMS 数据断开";
        }
        if ("refresh_failed".equals(r) || "register_failed".equals(r)) {
            return "注册被拒";
        }
        if ("interface_address_lost".equals(r) || "address_changed".equals(r)) {
            return "地址变化";
        }
        if ("terminated_by_network".equals(r)) {
            return "网络注销";
        }
        if ("daemon_down".equals(r)) {
            return "守护停止";
        }
        if ("deregistered".equals(r)) {
            return "已注销";
        }
        return r;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            type(String.valueOf((char) ('0' + keyCode - KeyEvent.KEYCODE_0)));
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            type("*");
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_POUND) {
            type("#");
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            if (number.length() > 0) {
                number.deleteCharAt(number.length() - 1);
                showNumber();
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            dial();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CALL || keyCode == KeyEvent.KEYCODE_HEADSETHOOK) {
            // short press dials, long press redials the last outgoing call; onKeyUp and
            // onKeyLongPress decide which
            if (event.getRepeatCount() == 0) {
                callKeyDown = true;
                callKeyLong = false;
                event.startTracking();
            }
            return true;
        }
        char c = event.getNumber();
        if (c >= '0' && c <= '9') {
            type(String.valueOf(c));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL || keyCode == KeyEvent.KEYCODE_HEADSETHOOK) {
            callKeyDown = false;
            callKeyLong = true;
            redial();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL || keyCode == KeyEvent.KEYCODE_HEADSETHOOK) {
            boolean wasDown = callKeyDown;
            callKeyDown = false;
            if (wasDown && !callKeyLong) {
                if (number.length() == 0) {
                    redial();
                } else {
                    dial();
                }
            }
            callKeyLong = false;
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    /** Fills the number of the last outgoing call and dials it. */
    private void redial() {
        String last = CallLogStore.lastNumber(this, CallLog.Calls.OUTGOING_TYPE);
        if (last.length() == 0) {
            toast("没有去电记录");
            return;
        }
        number.setLength(0);
        number.append(last);
        showNumber();
        dial();
    }
}
