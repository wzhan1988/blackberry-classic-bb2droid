// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors
//
// One call of Telecom carried by imsd. Telecom owns the in-call screen and the call log; this
// class only translates between Connection and the state Ims reports.

package org.q20.volte;

import android.telecom.Connection;
import android.telecom.DisconnectCause;

public class Q20Connection extends Connection implements Ims.Listener {
    private final boolean incoming;
    private final String number;
    private final long startedEndMs;
    private boolean observed;
    private boolean activated;
    private boolean finished;

    Q20Connection(boolean incoming, String number) {
        this.incoming = incoming;
        this.number = number == null ? "" : number;
        this.startedEndMs = Ims.I.lastEndMs;
        // The audio of this call is RTP over the IMS data call, not the circuit-switched
        // voice of the modem. Telling Telecom it is a VoIP call keeps audio mode at
        // MODE_IN_COMMUNICATION, so the HAL does not start its CS voice-call path on top of
        // the media capture imsd reads.
        setAudioModeIsVoip(true);
        Ims.I.addListener(this);
    }

    /** Starts the call in imsd; called by the service once the request has been accepted. */
    void dial() {
        Ims.I.dial(number);
    }

    /** A call that Telecom must fail at once, before imsd sees it. */
    void fail(int code, String reason) {
        finished = true;
        Ims.I.removeListener(this);
        setDisconnected(new DisconnectCause(code, reason));
        destroy();
    }

    @Override
    public void onAnswer() {
        Ims.I.answer();
    }

    @Override
    public void onReject() {
        Ims.I.reject();
    }

    @Override
    public void onDisconnect() {
        Ims.I.hangup();
    }

    @Override
    public void onAbort() {
        Ims.I.hangup();
    }

    @Override
    public void onHold() {
        Ims.I.setHold(true);
    }

    @Override
    public void onUnhold() {
        Ims.I.setHold(false);
    }

    @Override
    public void onPlayDtmfTone(char c) {
        Ims.I.dtmf(String.valueOf(c));
    }

    @Override
    public void onStopDtmfTone() {
    }

    // The audio route and the microphone mute belong to Telecom and its HAL: writing them to
    // imsd here (audio output=..., mute) reconfigures the sound card in the middle of the call
    // and leaves both directions silent.

    @Override
    public void onImsChanged() {
        if (finished) {
            return;
        }
        if (Ims.I.call) {
            observed = true;
        }
        if (observed && Ims.I.lastEndMs != startedEndMs) {
            finish();
            return;
        }
        if (!Ims.I.call) {
            return;
        }
        String state = Ims.I.callState;
        if ("active".equals(state)) {
            if (!activated) {
                activated = true;
                setActive();
            }
        } else if ("held".equals(state)) {
            setOnHold();
        }
        // dialing and alerting keep the DIALING state Telecom already shows
    }

    private void finish() {
        finished = true;
        Ims.I.removeListener(this);
        setDisconnected(cause());
        destroy();
    }

    private DisconnectCause cause() {
        String c = Ims.I.lastCause;
        if ("local_hangup".equals(c)) {
            return new DisconnectCause(DisconnectCause.LOCAL);
        }
        if ("remote_hangup".equals(c)) {
            return new DisconnectCause(DisconnectCause.REMOTE);
        }
        if ("busy".equals(c)) {
            return new DisconnectCause(DisconnectCause.BUSY);
        }
        if ("declined".equals(c)) {
            return new DisconnectCause(DisconnectCause.REJECTED);
        }
        if ("missed".equals(c) || "timeout".equals(c) || "no_answer".equals(c)) {
            return new DisconnectCause(DisconnectCause.MISSED);
        }
        if ("forbidden".equals(c)) {
            return new DisconnectCause(DisconnectCause.RESTRICTED);
        }
        if ("not_found".equals(c)) {
            return new DisconnectCause(DisconnectCause.ERROR);
        }
        return new DisconnectCause(DisconnectCause.ERROR);
    }
}
