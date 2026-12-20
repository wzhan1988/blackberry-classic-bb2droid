// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The phone account of this app in Telecom. With it a call goes through
// android.telecom.ConnectionService: Telecom shows its own in-call screen (the one of the
// Dialer) and writes the system call log, while this app only carries the call to imsd.

package org.q20.volte;

import android.content.ComponentName;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.util.Log;

import java.util.Collections;

public final class TelecomBridge {
    static final String ACCOUNT_ID = "q20-ims";
    static final String EXTRA_CALL_ID = "org.q20.volte.extra.CALL_ID";

    private static PhoneAccountHandle handle;
    private static boolean registered;

    private TelecomBridge() {
    }

    /** Registers the account once. Safe to call from every entry point. */
    public static synchronized void init(Context ctx) {
        if (registered) {
            return;
        }
        TelecomManager tm = (TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) {
            return;
        }
        handle = new PhoneAccountHandle(
                new ComponentName(ctx.getApplicationContext(), Q20ConnectionService.class),
                ACCOUNT_ID);
        PhoneAccount account = PhoneAccount.builder(handle, "Q20 通话")
                .setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER)
                .setSupportedUriSchemes(Collections.singletonList("tel"))
                .setShortDescription("IMS 通话")
                .build();
        try {
            tm.registerPhoneAccount(account);
            registered = true;
            // A third-party account registers disabled; enabling and selecting it needs
            // MODIFY_PHONE_STATE, which the platform signature of this build gives.
            invoke(tm, "enablePhoneAccount", new Class<?>[]{PhoneAccountHandle.class, boolean.class},
                    handle, true);
            invoke(tm, "setUserSelectedOutgoingPhoneAccount",
                    new Class<?>[]{PhoneAccountHandle.class}, handle);
        } catch (Throwable t) {
            Log.w("TelecomBridge", "registerPhoneAccount: " + t);
        }
    }

    /** Calls a hidden TelecomManager method, when the system allows it. */
    private static void invoke(TelecomManager tm, String name, Class<?>[] types, Object... args) {
        try {
            java.lang.reflect.Method m = TelecomManager.class.getMethod(name, types);
            m.invoke(tm, args);
        } catch (Throwable t) {
            Log.w("TelecomBridge", name + ": " + t);
        }
    }

    static synchronized boolean isReady() {
        return registered;
    }

    static synchronized PhoneAccountHandle handle() {
        return handle;
    }

    /** Places a call through Telecom. False when Telecom cannot take it. */
    public static synchronized boolean placeCall(Context ctx, String number) {
        if (!registered || number == null || number.length() == 0) {
            return false;
        }
        TelecomManager tm = (TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) {
            return false;
        }
        Bundle extras = new Bundle();
        extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle);
        extras.putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, new Bundle());
        try {
            tm.placeCall(Uri.fromParts("tel", number, null), extras);
            return true;
        } catch (Throwable t) {
            Log.w("TelecomBridge", "placeCall: " + t);
            return false;
        }
    }

    /** Announces an incoming call to Telecom. False when Telecom cannot take it. */
    public static synchronized boolean addIncoming(Context ctx, String number, int callId) {
        if (!registered || number == null || number.length() == 0) {
            return false;
        }
        TelecomManager tm = (TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) {
            return false;
        }
        Bundle extras = new Bundle();
        extras.putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,
                Uri.fromParts("tel", number, null));
        extras.putInt(EXTRA_CALL_ID, callId);
        try {
            tm.addNewIncomingCall(handle, extras);
            return true;
        } catch (Throwable t) {
            Log.w("TelecomBridge", "addNewIncomingCall: " + t);
            return false;
        }
    }
}
