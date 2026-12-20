// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// The link to imsd: one Unix stream socket, lines of words and key=value. This class holds what
// the daemon last told us (registration, the one call, the audio settings), sends commands and
// tells every listener, on the main thread, that something changed.

package org.q20.volte;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class Ims {
    public static final String SOCKET_PATH = "/data/local/modem/imsd.sock";

    /** The one instance: every activity and the service see the same state. */
    public static final Ims I = new Ims();

    public interface Listener {
        void onImsChanged();
    }

    private final Object lock = new Object();
    private final ArrayList<Listener> listeners = new ArrayList<Listener>();
    private final Handler main = new Handler(Looper.getMainLooper());

    private volatile LocalSocket sock;
    private volatile OutputStream out;
    private volatile boolean connected;
    private volatile boolean started;
    private volatile long seq;

    // registration
    public volatile String regState = "unregistered";
    public volatile String regReason = "starting";
    public volatile int expires;
    public volatile String dataCall = "down";
    public volatile String emergency = "";

    // the one call
    public volatile boolean call;
    public volatile int callId;
    public volatile String callState = "none";
    public volatile String direction = "mo";
    public volatile String number = "";
    public volatile String presentation = "unknown";
    public volatile String cause = "none";
    public volatile int sipStatus;
    public volatile boolean remoteHold;
    public volatile String codec = "none";
    public volatile long callStartMs;

    // audio
    public volatile String output = "earpiece";
    public volatile int volume = -1;
    public volatile boolean mute;

    // the last call that ended
    public volatile long lastEndMs;
    public volatile String lastCause = "none";
    public volatile int lastSipStatus;
    public volatile String lastNumber = "";
    // what the system call log needs: whether it was answered and how long it lasted
    public volatile String lastDirection = "mo";
    public volatile boolean lastAnswered;
    public volatile long lastDurationSec;

    // the last refusal, for a toast
    public volatile String lastError = "";
    public volatile long errorAt;

    private Ims() {
    }

    public boolean isConnected() {
        return connected;
    }

    public boolean isRegistered() {
        return "registered".equals(regState);
    }

    public boolean isIncoming() {
        return call && "incoming".equals(callState);
    }

    public void start() {
        if (started) {
            return;
        }
        started = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "ims-link");
        t.setDaemon(true);
        t.start();
    }

    private void loop() {
        long wait = 1000;
        while (true) {
            LocalSocket s = null;
            try {
                s = new LocalSocket();
                s.connect(new LocalSocketAddress(SOCKET_PATH,
                        LocalSocketAddress.Namespace.FILESYSTEM));
                sock = s;
                out = s.getOutputStream();
                connected = true;
                wait = 1000;
                notifyListeners();
                send("status");
                readLoop(s.getInputStream());
            } catch (Throwable t) {
                // dropped: close and connect again
                android.util.Log.w("Ims", "link: " + t);
            }
            connected = false;
            out = null;
            if (sock != null) {
                try {
                    sock.close();
                } catch (IOException ignored) {
                }
                sock = null;
            }
            lost();
            try {
                Thread.sleep(wait);
            } catch (InterruptedException ignored) {
            }
            if (wait < 5000) {
                wait += 1000;
            }
        }
    }

    /** The daemon went away: no call, no registration. */
    private void lost() {
        call = false;
        callState = "none";
        callStartMs = 0;
        regState = "unregistered";
        regReason = "daemon_down";
        expires = 0;
        notifyListeners();
    }

    private void readLoop(InputStream in) throws IOException {
        byte[] buf = new byte[1024];
        ByteArrayOutputStream line = new ByteArrayOutputStream(256);
        int n;
        while ((n = in.read(buf)) > 0) {
            for (int i = 0; i < n; i++) {
                byte b = buf[i];
                if (b == '\n') {
                    String s = new String(line.toByteArray(), StandardCharsets.UTF_8).trim();
                    line.reset();
                    if (s.length() > 0) {
                        handleLine(s);
                    }
                } else if (b != '\r' && line.size() < 2048) {
                    line.write(b);
                }
            }
        }
        throw new IOException("closed");
    }

    private static String get(Map<String, String> kv, String k, String dflt) {
        String v = kv.get(k);
        return v != null ? v : dflt;
    }

    private static int getInt(Map<String, String> kv, String k, int dflt) {
        String v = kv.get(k);
        if (v == null) {
            return dflt;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return dflt;
        }
    }

    private void handleLine(String text) {
        String[] w = text.split(" ");
        if (w.length == 0 || w[0].length() == 0) {
            return;
        }
        String ev = w[0];
        Map<String, String> kv = new HashMap<String, String>();
        for (int i = 1; i < w.length; i++) {
            int e = w[i].indexOf('=');
            if (e > 0) {
                kv.put(w[i].substring(0, e), percentDecode(w[i].substring(e + 1)));
            }
        }
        if ("registration".equals(ev)) {
            regState = get(kv, "state", regState);
            regReason = get(kv, "reason", "none");
            expires = getInt(kv, "expires", 0);
        } else if ("datacall".equals(ev)) {
            dataCall = get(kv, "state", dataCall);
        } else if ("emergency".equals(ev)) {
            emergency = get(kv, "numbers", emergency);
        } else if ("audio".equals(ev)) {
            output = get(kv, "output", output);
            String v = get(kv, "volume", "unset");
            volume = "unset".equals(v) ? -1 : getInt(kv, "volume", -1);
            mute = "on".equals(get(kv, "mute", "off"));
        } else if ("call".equals(ev)) {
            onCall(kv);
        } else if ("error".equals(ev)) {
            lastError = get(kv, "reason", "error");
            errorAt = System.currentTimeMillis();
        } else if ("ok".equals(ev)) {
            // an answer to a command
        }
        notifyListeners();
    }

    private void onCall(Map<String, String> kv) {
        int id = getInt(kv, "id", callId);
        String st = get(kv, "state", callState);
        String num = get(kv, "number", "");
        if ("ended".equals(st)) {
            if (call && id == callId) {
                lastCause = get(kv, "cause", "none");
                lastSipStatus = getInt(kv, "sip_status", 0);
                lastNumber = num.length() > 0 ? num : number;
                direction = get(kv, "direction", direction);
                lastEndMs = System.currentTimeMillis();
                lastDirection = direction;
                lastAnswered = callStartMs > 0;
                lastDurationSec = lastAnswered ? Math.max(0, (lastEndMs - callStartMs) / 1000) : 0;
            }
            callId = id;
            call = false;
            callState = "ended";
            number = num.length() > 0 ? num : number;
            callStartMs = 0;
            return;
        }
        if (!call || id != callId) {
            callStartMs = 0;
        }
        call = true;
        callId = id;
        callState = st;
        direction = get(kv, "direction", direction);
        number = num;
        presentation = get(kv, "presentation", presentation);
        remoteHold = "on".equals(get(kv, "remote_hold", "off"));
        codec = get(kv, "codec", codec);
        cause = "none";
        sipStatus = 0;
        if ("active".equals(st) && callStartMs == 0) {
            callStartMs = System.currentTimeMillis();
        }
    }

    private static String percentDecode(String s) {
        if (s.indexOf('%') < 0) {
            return s;
        }
        ByteArrayOutputStream b = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                try {
                    b.write(Integer.parseInt(s.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException ignored) {
                }
            }
            byte[] u = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
            b.write(u, 0, u.length);
        }
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }

    public boolean send(String cmd) {
        OutputStream o = out;
        if (o == null) {
            return false;
        }
        try {
            byte[] b = (cmd + "\n").getBytes(StandardCharsets.US_ASCII);
            synchronized (this) {
                o.write(b);
                o.flush();
            }
            seq++;
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean dial(String num) {
        return send("dial number=" + num);
    }

    public void answer() {
        send("answer id=" + callId);
    }

    public void reject() {
        send("reject id=" + callId);
    }

    public void hangup() {
        send("hangup id=" + callId);
    }

    public void dtmf(String digits) {
        send("dtmf id=" + callId + " digits=" + digits);
    }

    public void setMute(boolean on) {
        send("mute id=" + callId + " " + (on ? "on" : "off"));
    }

    public void setHold(boolean on) {
        send((on ? "hold" : "resume") + " id=" + callId);
    }

    public void setSpeaker(boolean on) {
        send("audio output=" + (on ? "speaker" : "earpiece"));
    }

    public void addListener(Listener l) {
        synchronized (lock) {
            if (!listeners.contains(l)) {
                listeners.add(l);
            }
        }
    }

    public void removeListener(Listener l) {
        synchronized (lock) {
            listeners.remove(l);
        }
    }

    private void notifyListeners() {
        main.post(new Runnable() {
            @Override
            public void run() {
                ArrayList<Listener> copy;
                synchronized (lock) {
                    copy = new ArrayList<Listener>(listeners);
                }
                for (Listener l : copy) {
                    try {
                        l.onImsChanged();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }
}
