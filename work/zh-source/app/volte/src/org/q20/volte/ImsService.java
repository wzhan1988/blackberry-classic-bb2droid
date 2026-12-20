// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The foreground service that owns the link to imsd, keeps it up (Ims reconnects by itself), and
// turns an incoming call into a full-screen notification. It is started at boot.

package org.q20.volte;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.CallLog;

public class ImsService extends Service implements Ims.Listener {
    static final String CH_SERVICE = "service";
    static final String CH_CALL = "incoming";
    static final int N_SERVICE = 1;
    static final int N_CALL = 2;

    private NotificationManager nm;
    private boolean wasIncoming;
    private Ringtone ringtone;
    private long loggedEndMs;

    @Override
    public void onCreate() {
        super.onCreate();
        TelecomBridge.init(this);
        nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel svc = new NotificationChannel(CH_SERVICE, "通话服务",
                NotificationManager.IMPORTANCE_LOW);
        svc.setShowBadge(false);
        svc.setSound(null, null);
        nm.createNotificationChannel(svc);
        NotificationChannel call = new NotificationChannel(CH_CALL, "来电",
                NotificationManager.IMPORTANCE_HIGH);
        call.setSound(null, null);
        call.enableVibration(false);
        call.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(call);

        Ims.I.start();
        Ims.I.addListener(this);
        startForeground(N_SERVICE, serviceNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Ims.I.removeListener(this);
        stopRingtone();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private PendingIntent mainIntent() {
        Intent i = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent callIntent() {
        Intent i = new Intent(this, IncomingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification serviceNotification() {
        String text;
        if (!Ims.I.isConnected()) {
            text = "未连接 IMS 守护进程";
        } else if (Ims.I.isRegistered()) {
            text = Ims.I.call ? callWord() : "已注册 · 待机";
        } else if ("registering".equals(Ims.I.regState)) {
            text = "注册中…";
        } else {
            text = "未注册";
        }
        return new Notification.Builder(this, CH_SERVICE)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle("Q20 通话")
                .setContentText(text)
                .setContentIntent(mainIntent())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build();
    }

    private Notification callNotification() {
        String num = Ims.I.number;
        if (num == null || num.length() == 0) {
            num = "未知号码";
        }
        if ("restricted".equals(Ims.I.presentation)) {
            num = "号码隐藏";
        }
        return new Notification.Builder(this, CH_CALL)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle("来电")
                .setContentText(num)
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setShowWhen(false)
                .setFullScreenIntent(callIntent(), true)
                .setContentIntent(callIntent())
                .build();
    }

    private String callWord() {
        String s = Ims.I.callState;
        if ("dialing".equals(s)) {
            return "正在拨号";
        }
        if ("alerting".equals(s)) {
            return "对方振铃";
        }
        if ("incoming".equals(s)) {
            return "来电";
        }
        if ("active".equals(s)) {
            return "通话中";
        }
        if ("held".equals(s)) {
            return "已保持";
        }
        return "通话";
    }

    @Override
    public void onImsChanged() {
        boolean incoming = Ims.I.isIncoming();
        if (incoming && !wasIncoming) {
            if (!(TelecomBridge.isReady()
                    && TelecomBridge.addIncoming(this, Ims.I.number, Ims.I.callId))) {
                // no phone account in Telecom: the app shows the call itself
                nm.notify(N_CALL, callNotification());
                startRingtone();
            }
        } else if (!incoming && wasIncoming) {
            nm.cancel(N_CALL);
            stopRingtone();
        }
        wasIncoming = incoming;
        logFinishedCall();
        nm.notify(N_SERVICE, serviceNotification());
    }

    /**
     * One row of the system call log per call that ended while this service was up. The service
     * is started at boot and kept alive, so a call finished with every screen closed is still
     * recorded. lastEndMs changes once per call.
     */
    private void logFinishedCall() {
        // A call that went through Telecom is written to the call log by Telecom itself.
        if (TelecomBridge.isReady()) {
            return;
        }
        long end = Ims.I.lastEndMs;
        if (end <= 0 || end == loggedEndMs) {
            return;
        }
        loggedEndMs = end;
        String number = Ims.I.lastNumber;
        if (number == null || number.length() == 0) {
            return;
        }
        int type;
        if ("mt".equals(Ims.I.lastDirection)) {
            type = Ims.I.lastAnswered ? CallLog.Calls.INCOMING_TYPE : CallLog.Calls.MISSED_TYPE;
        } else {
            type = CallLog.Calls.OUTGOING_TYPE;
        }
        long date = end - Ims.I.lastDurationSec * 1000;
        CallLogStore.record(this, number, type, date, Ims.I.lastDurationSec);
    }

    private void startRingtone() {
        stopRingtone();
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            Ringtone r = RingtoneManager.getRingtone(this, uri);
            if (r != null) {
                if (Build.VERSION.SDK_INT >= 28) {
                    r.setLooping(true);
                }
                r.play();
                ringtone = r;
            }
        } catch (Throwable ignored) {
        }
    }

    private void stopRingtone() {
        Ringtone r = ringtone;
        ringtone = null;
        if (r != null) {
            try {
                r.stop();
            } catch (Throwable ignored) {
            }
        }
    }
}
