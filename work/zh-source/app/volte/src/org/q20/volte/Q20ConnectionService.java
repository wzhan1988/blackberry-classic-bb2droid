// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The ConnectionService Telecom binds for this app's phone account. Calls go to imsd through
// Q20Connection; Telecom keeps the in-call screen and the call log.

package org.q20.volte;

import android.net.Uri;
import android.telecom.Connection;
import android.telecom.ConnectionRequest;
import android.telecom.ConnectionService;
import android.telecom.DisconnectCause;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;

public class Q20ConnectionService extends ConnectionService {
    @Override
    public void onCreate() {
        super.onCreate();
        TelecomBridge.init(this);
    }

    @Override
    public Connection onCreateOutgoingConnection(PhoneAccountHandle account,
            ConnectionRequest request) {
        Q20Connection c = new Q20Connection(false, number(request.getAddress()));
        c.setAddress(request.getAddress(), TelecomManager.PRESENTATION_ALLOWED);
        c.setConnectionCapabilities(Connection.CAPABILITY_SUPPORT_HOLD | Connection.CAPABILITY_MUTE);
        if (!Ims.I.isConnected() || !Ims.I.isRegistered()) {
            c.fail(DisconnectCause.ERROR, "IMS 未注册");
            return c;
        }
        if (Ims.I.call) {
            c.fail(DisconnectCause.BUSY, "已有一路通话");
            return c;
        }
        c.setInitializing();
        c.setDialing();
        c.dial();
        return c;
    }

    @Override
    public Connection onCreateIncomingConnection(PhoneAccountHandle account,
            ConnectionRequest request) {
        Q20Connection c = new Q20Connection(true, number(request.getAddress()));
        c.setAddress(request.getAddress(), TelecomManager.PRESENTATION_ALLOWED);
        c.setConnectionCapabilities(Connection.CAPABILITY_SUPPORT_HOLD | Connection.CAPABILITY_MUTE);
        c.setRinging();
        return c;
    }

    @Override
    public void onCreateOutgoingConnectionFailed(PhoneAccountHandle account,
            ConnectionRequest request) {
        android.util.Log.w("Q20ConnectionService", "outgoing connection failed");
    }

    @Override
    public void onCreateIncomingConnectionFailed(PhoneAccountHandle account,
            ConnectionRequest request) {
        android.util.Log.w("Q20ConnectionService", "incoming connection failed");
    }

    private static String number(Uri address) {
        if (address == null) {
            return "";
        }
        String s = address.getSchemeSpecificPart();
        return s == null ? "" : s;
    }
}
