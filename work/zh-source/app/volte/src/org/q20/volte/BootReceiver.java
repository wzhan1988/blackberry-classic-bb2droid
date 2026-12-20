// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// Start the link when the phone has booted, so that a call can come in without the app having
// been opened.

package org.q20.volte;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent i = new Intent(context, ImsService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }
}
