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
import android.view.KeyEvent;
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
                rejectCall();
            }
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f);
        rl.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
        buttons.addView(reject, rl);

        Button answer = Ui.button(this, "接听", Ui.GREEN, 18);
        answer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                answerCall();
            }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f);
        al.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
        buttons.addView(answer, al);
        root.addView(buttons);
        return root;
    }

    private void answerCall() {
        Ims.I.answer();
        startActivity(new Intent(this, InCallActivity.class));
        finish();
    }

    private void rejectCall() {
        Ims.I.reject();
        finish();
    }

    /**
     * The call key answers and the end key rejects, so that a call can be taken without the
     * touch screen. The keys are the same ones the dial pad and the call screen handle.
     */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_CALL || keyCode == KeyEvent.KEYCODE_HEADSETHOOK
                || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            answerCall();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENDCALL || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            rejectCall();
            return true;
        }
        return super.onKeyDown(keyCode, event);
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
