// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// A call to the phone: the number, "answer" and "reject". It is shown over the lock screen, and
// the notification of ImsService is what brings it up when the screen was off.

package org.q20.volte;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class IncomingActivity extends Activity implements Ims.Listener {
    private TextView numberView;
    private TextView hintView;
    private int callId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        setContentView(build());
        callId = Ims.I.callId;
    }

    private View build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setGravity(Gravity.CENTER);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));

        TextView label = Ui.text(this, "来电", 16, Ui.GREEN);
        root.addView(label, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        numberView = Ui.text(this, "", 32, Ui.TEXT);
        numberView.setSingleLine(true);
        root.addView(numberView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 48), 0f));

        hintView = Ui.text(this, "", 12, Ui.DIM);
        root.addView(hintView, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout buttons = Ui.row(this);
        Button reject = Ui.button(this, "拒接", Ui.RED, 18);
        reject.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.reject();
                finish();
            }
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f);
        rl.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
        buttons.addView(reject, rl);

        Button answer = Ui.button(this, "接听", Ui.GREEN, 18);
        answer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ims.I.answer();
                startActivity(new Intent(IncomingActivity.this, InCallActivity.class));
                finish();
            }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f);
        al.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
        buttons.addView(answer, al);
        root.addView(buttons);
        return root;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ims.I.addListener(this);
        refresh();
    }

    @Override
    protected void onPause() {
        Ims.I.removeListener(this);
        super.onPause();
    }

    @Override
    public void onImsChanged() {
        refresh();
    }

    private void refresh() {
        String num = Ims.I.number;
        if (num == null || num.length() == 0) {
            num = "未知号码";
        }
        if ("restricted".equals(Ims.I.presentation)) {
            num = "号码隐藏";
        }
        numberView.setText(num);
        hintView.setText("IMS 来电");
        if (!Ims.I.call || Ims.I.callId != callId || !"incoming".equals(Ims.I.callState)) {
            if (Ims.I.call && !"incoming".equals(Ims.I.callState)) {
                startActivity(new Intent(this, InCallActivity.class));
            }
            finish();
        }
    }
}
