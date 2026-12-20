// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The call history: the rows of the system call log (CallLog.Calls), filterable by outgoing,
// incoming and missed, newest first. Tapping a row opens the dial pad with that number.

package org.q20.volte;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class HistoryActivity extends Activity {
    private static final int ALL = -1;
    private static final int LIMIT = 500;

    private LinearLayout list;
    private TextView empty;
    private int filter = ALL;
    private Button[] tabs;
    private CallLogStore.Entry[] shown = new CallLogStore.Entry[0];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(build());
    }

    private View build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), 0);

        Button back = Ui.button(this, "返回", Ui.KEY, 12);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        head.addView(back, Ui.lp(Ui.dp(this, 66), Ui.dp(this, 30), 0f));

        TextView title = Ui.text(this, "通话记录", 16, Ui.TEXT);
        head.addView(title, Ui.lp(0, Ui.dp(this, 30), 1f));

        Button clear = Ui.button(this, "清空", Ui.KEY, 12);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        });
        head.addView(clear, Ui.lp(Ui.dp(this, 66), Ui.dp(this, 30), 0f));
        root.addView(head);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), 0);
        tabs = new Button[4];
        tabs[0] = tab("全部", ALL);
        tabs[1] = tab("去电", CallLog.Calls.OUTGOING_TYPE);
        tabs[2] = tab("来电", CallLog.Calls.INCOMING_TYPE);
        tabs[3] = tab("未接", CallLog.Calls.MISSED_TYPE);
        for (Button b : tabs) {
            bar.addView(b);
        }
        root.addView(bar, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 40), 0f));

        empty = Ui.text(this, "", 13, Ui.DIM);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 3f));
        return root;
    }

    private Button tab(String label, final int type) {
        Button b = Ui.button(this, label, Ui.KEY, 13);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                Ui.dp(this, 34), 1f);
        int m = Ui.dp(this, 3);
        p.setMargins(m, 0, m, 0);
        b.setLayoutParams(p);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                filter = type;
                load();
            }
        });
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        if (Ims.I.call) {
            finish();
        }
    }

    private void load() {
        int idx = filter == ALL ? 0 : filter == CallLog.Calls.OUTGOING_TYPE ? 1
                : filter == CallLog.Calls.INCOMING_TYPE ? 2 : 3;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackground(Ui.round(this, i == idx ? Ui.BLUE : Ui.KEY, 10));
        }
        shown = CallLogStore.query(this, filter, LIMIT);
        list.removeAllViews();
        if (shown.length == 0) {
            empty.setText(hasReadPermission() ? "暂无记录" : "缺少通话记录权限");
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setVisibility(View.GONE);
        for (CallLogStore.Entry e : shown) {
            list.addView(row(e));
        }
        CallLogStore.markAllSeen(this);
    }

    private boolean hasReadPermission() {
        return checkSelfPermission(android.Manifest.permission.READ_CALL_LOG)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private View row(final CallLogStore.Entry e) {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.round(this, Ui.CARD, 8));
        r.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));

        LinearLayout left = Ui.column(this);
        String name = e.name != null ? e.name : "";
        String number = e.number != null ? e.number : "";
        String top = name.length() > 0 ? name : (number.length() > 0 ? number : "未知号码");
        TextView main = Ui.text(this, top, 15, Ui.TEXT);
        main.setSingleLine(true);
        main.setEllipsize(TextUtils.TruncateAt.END);
        main.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        left.addView(main, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 22), 0f));

        StringBuilder sub = new StringBuilder(typeText(e.type));
        if (name.length() > 0 && number.length() > 0) {
            sub.append(" · ").append(number);
        }
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                .format(new Date(e.dateMs));
        sub.append(" · ").append(when);
        if (e.durationSec > 0) {
            sub.append(" · ").append(String.format(Locale.US, "%d:%02d",
                    e.durationSec / 60, e.durationSec % 60));
        }
        TextView detail = Ui.text(this, sub.toString(), 11,
                e.type == CallLog.Calls.MISSED_TYPE ? Ui.RED : Ui.DIM);
        detail.setSingleLine(true);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        detail.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        left.addView(detail, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 18), 0f));
        r.addView(left, Ui.lp(0, Ui.dp(this, 44), 1f));

        r.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDialer(e.number);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 58));
        lp.topMargin = Ui.dp(this, 5);
        r.setLayoutParams(lp);
        return r;
    }

    private static String typeText(int type) {
        if (type == CallLog.Calls.OUTGOING_TYPE) {
            return "去电";
        }
        if (type == CallLog.Calls.INCOMING_TYPE) {
            return "来电";
        }
        if (type == CallLog.Calls.MISSED_TYPE) {
            return "未接";
        }
        if (type == CallLog.Calls.REJECTED_TYPE) {
            return "已拒接";
        }
        return "通话";
    }

    private void openDialer(String number) {
        if (number == null || number.length() == 0) {
            return;
        }
        startActivity(new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_DIAL)
                .setData(Uri.parse("tel:" + Uri.encode(number)))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("清空通话记录")
                .setMessage("删除系统通话记录中的全部条目？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CallLogStore.clear(HistoryActivity.this);
                        load();
                    }
                })
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_CALL || keyCode == KeyEvent.KEYCODE_HEADSETHOOK)
                && shown.length > 0) {
            openDialer(shown[0].number);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
