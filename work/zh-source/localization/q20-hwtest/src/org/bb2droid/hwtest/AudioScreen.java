// SPDX-License-Identifier: Apache-2.0
// Copyright The bb2droid Authors

package org.bb2droid.hwtest;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Audio: stream volumes and routes, a looping sine tone, and a 5 s microphone test played back from memory.
 * The recording is never written to a file and is dropped when the screen closes.
 */
final class AudioScreen extends Screen {
    private static final int[] FREQS = {250, 440, 1000, 3000, 8000};
    private static final int TONE_RATE = 48000;
    private static final int MIC_RATE = 16000;
    private static final int MIC_SECONDS = 5;

    private final AudioManager am;
    private TextView vols;
    private TextView toneStatus;
    private TextView micStatus;
    private TextView freqBtn;
    private TextView playBtn;
    private ProgressBar meter;
    private View first;
    private int freq = 1;
    private AudioTrack tone;
    private int lastHead = -1;
    private AudioTrack playback;
    private volatile boolean recording;
    private boolean closed;
    private volatile int level;
    private Thread recThread;
    private short[] rec;
    private int recLen;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            act.handler.postDelayed(this, 500);
        }
    };

    AudioScreen(MainActivity a) {
        super(a);
        am = a.getSystemService(AudioManager.class);
    }

    @Override
    String title() {
        return "音频";
    }

    @Override
    String hint() {
        return "F：频率 · P：音调 · M：录音 · L：试听";
    }

    @Override
    View build() {
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(8), Ui.dp(8));
        col.addView(Ui.text(act, "暂时不会有声音：扬声器和听筒尚未由内核驱动。"
                + "音调与回放仍会运行，因此错误和卡住的播放位置会在这里显示出来。", 13, Ui.WARN));
        col.addView(Ui.section(act, "音调"));
        LinearLayout r1 = Ui.row(act);
        freqBtn = Ui.button(act, "", v -> cycleFreq());
        playBtn = Ui.button(act, "", v -> toggleTone());
        r1.addView(freqBtn, Ui.cell());
        r1.addView(playBtn, Ui.cell());
        col.addView(r1);
        first = freqBtn;
        toneStatus = Ui.mono(act, 13);
        col.addView(toneStatus);
        col.addView(Ui.section(act, "麦克风（5 秒，仅内存）"));
        LinearLayout r2 = Ui.row(act);
        r2.addView(Ui.button(act, "录音 5 秒 (M)", v -> record()), Ui.cell());
        r2.addView(Ui.button(act, "试听 (L)", v -> listen()), Ui.cell());
        col.addView(r2);
        meter = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(100);
        col.addView(meter, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(14)));
        micStatus = Ui.mono(act, 13);
        micStatus.setText("尚未录音。");
        col.addView(micStatus);
        col.addView(Ui.section(act, "音量与输出路由"));
        vols = Ui.mono(act, 13);
        col.addView(vols);
        updateButtons();
        ScrollView sv = new ScrollView(act);
        sv.addView(col);
        return sv;
    }

    @Override
    View defaultFocus() {
        return first;
    }

    @Override
    void onShow() {
        act.handler.post(tick);
    }

    @Override
    void onHide() {
        closed = true;
        act.handler.removeCallbacks(tick);
        stopTone();
        recording = false;
        if (recThread != null) {
            try {
                recThread.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        stopPlayback();
        rec = null;
        recLen = 0;
    }

    @Override
    void onPause() {
        stopTone();
        updateButtons();
    }

    @Override
    boolean preKey(KeyEvent e) {
        int k = e.getKeyCode();
        if (k != KeyEvent.KEYCODE_F && k != KeyEvent.KEYCODE_P && k != KeyEvent.KEYCODE_M && k != KeyEvent.KEYCODE_L) return false;
        if (down(e)) {
            if (k == KeyEvent.KEYCODE_F) cycleFreq();
            else if (k == KeyEvent.KEYCODE_P) toggleTone();
            else if (k == KeyEvent.KEYCODE_M) record();
            else listen();
        }
        return true;
    }

    private void updateButtons() {
        freqBtn.setText(Ui.f("频率 %d Hz (F)", FREQS[freq]));
        playBtn.setText(tone != null ? "■ 停止音调 (P)" : "▶ 播放音调 (P)");
    }

    private void cycleFreq() {
        freq = (freq + 1) % FREQS.length;
        if (tone != null) startTone();
        updateButtons();
    }

    private void toggleTone() {
        if (tone != null) {
            stopTone();
            toneStatus.setText("已停止。");
        } else {
            startTone();
        }
        updateButtons();
    }

    private void startTone() {
        stopTone();
        int f = FREQS[freq];
        short[] buf = new short[TONE_RATE]; // one second holds a whole number of cycles, so the loop is seamless
        for (int i = 0; i < buf.length; i++) buf[i] = (short) (Math.sin(2 * Math.PI * f * i / TONE_RATE) * 0.5 * Short.MAX_VALUE);
        try {
            tone = track(TONE_RATE, buf.length);
            int w = tone.write(buf, 0, buf.length);
            if (w < 0) throw new IllegalStateException("write() returned " + w);
            tone.setLoopPoints(0, buf.length, -1);
            tone.play();
            lastHead = -1;
            toneStatus.setText(Ui.f("正在播放 %d Hz，48 kHz 单声道，媒体流。", f));
        } catch (RuntimeException ex) {
            toneStatus.setText("AudioTrack 失败：" + ex.getMessage());
            stopTone();
        }
    }

    private static AudioTrack track(int rate, int frames) {
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(frames * 2)
                .build();
    }

    private void stopTone() {
        if (tone == null) return;
        try {
            tone.stop();
        } catch (IllegalStateException ignored) {
            // not playing
        }
        tone.release();
        tone = null;
    }

    private void stopPlayback() {
        if (playback == null) return;
        try {
            playback.stop();
        } catch (IllegalStateException ignored) {
            // not playing
        }
        playback.release();
        playback = null;
    }

    private void record() {
        if (recording) return;
        if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micStatus.setText("正在请求麦克风权限…");
            act.requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 7);
            return;
        }
        stopPlayback();
        recording = true;
        level = 0;
        micStatus.setText("正在录音 5 秒…请在麦克风附近说话或敲击。");
        recThread = new Thread(this::recordLoop, "hwtest-mic");
        recThread.start();
    }

    @Override
    void onPermission(String permission, boolean granted) {
        if (!Manifest.permission.RECORD_AUDIO.equals(permission)) return;
        if (granted) record();
        else micStatus.setText("麦克风权限被拒绝。");
    }

    /** Runs on the recording thread. Posts results back to the main thread. */
    private void recordLoop() {
        String result;
        short[] buf = new short[MIC_RATE * MIC_SECONDS];
        int pos = 0;
        int peak = 0;
        AudioRecord r = null;
        try {
            int min = AudioRecord.getMinBufferSize(MIC_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException("getMinBufferSize() = " + min);
            r = new AudioRecord(MediaRecorder.AudioSource.MIC, MIC_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, MIC_RATE / 5 * 2) * 2);
            if (r.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("AudioRecord not initialized");
            r.startRecording();
            if (r.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("startRecording() did not start");
            while (recording && pos < buf.length) {
                int n = r.read(buf, pos, Math.min(MIC_RATE / 10, buf.length - pos));
                if (n < 0) throw new IllegalStateException("read() returned " + n);
                int chunkPeak = 0;
                for (int i = pos; i < pos + n; i++) chunkPeak = Math.max(chunkPeak, Math.abs((int) buf[i]));
                peak = Math.max(peak, chunkPeak);
                level = chunkPeak;
                pos += n;
                final int p = pos;
                act.handler.post(() -> showLevel(p));
            }
            result = Ui.f("已录制 %.1f 秒 · 峰值 %s", pos / (float) MIC_RATE, dbfs(peak))
                    + (peak == 0 ? "\n所有采样均为零：麦克风通路只有静音。" : "\n按 L 试听。");
        } catch (RuntimeException ex) {
            result = "录音失败：" + ex.getMessage();
        } finally {
            if (r != null) {
                try {
                    r.stop();
                } catch (IllegalStateException ignored) {
                    // never started
                }
                r.release();
            }
        }
        final short[] data = buf;
        final int len = pos;
        final String msg = result;
        act.handler.post(() -> {
            recording = false;
            if (closed) return; // screen left while recording: drop the samples
            rec = len > 0 ? data : null;
            recLen = len;
            level = 0;
            meter.setProgress(0);
            micStatus.setText(msg);
        });
    }

    private void showLevel(int pos) {
        if (!recording || meter == null) return;
        // dBFS from -60 to 0 mapped onto the bar.
        double db = level > 0 ? 20 * Math.log10(level / 32768.0) : -90;
        meter.setProgress((int) Math.max(0, Math.min(100, (db + 60) * 100 / 60)));
        micStatus.setText(Ui.f("正在录音… %.1f 秒 · 电平 %s", pos / (float) MIC_RATE, dbfs(level)));
    }

    private static String dbfs(int peak) {
        if (peak <= 0) return "静音";
        return Ui.f("%.1f dBFS", 20 * Math.log10(peak / 32768.0));
    }

    private void listen() {
        if (recording) return;
        if (rec == null || recLen == 0) {
            micStatus.setText("尚未录音：请先按 M。");
            return;
        }
        stopPlayback();
        try {
            playback = track(MIC_RATE, recLen);
            int w = playback.write(rec, 0, recLen);
            if (w < 0) throw new IllegalStateException("write() returned " + w);
            playback.play();
            micStatus.setText(Ui.f("正在播放 %.1f 秒。", recLen / (float) MIC_RATE));
        } catch (RuntimeException ex) {
            micStatus.setText("回放失败：" + ex.getMessage());
            stopPlayback();
        }
    }

    private void refresh() {
        if (vols == null) return;
        if (tone != null) {
            int head = tone.getPlaybackHeadPosition();
            AudioDeviceInfo d = tone.getRoutedDevice();
            toneStatus.setText(Ui.f("正在播放 %d Hz · 位置 %s · 欠载 %d\n输出到 %s", FREQS[freq],
                    lastHead < 0 ? "…" : head != lastHead ? "正常推进" : "卡住", tone.getUnderrunCount(), d != null ? type(d.getType()) : "无"));
            lastHead = head;
        }
        if (am == null) {
            vols.setText("AudioManager 不可用。");
            return;
        }
        int[] streams = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_ALARM, AudioManager.STREAM_VOICE_CALL, AudioManager.STREAM_SYSTEM};
        String[] names = {"媒体", "铃声", "通知", "闹钟", "通话", "系统"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < streams.length; i++) {
            b.append(Ui.f("%-13s %2d/%-2d%s\n", names[i], am.getStreamVolume(streams[i]), am.getStreamMaxVolume(streams[i]),
                    am.isStreamMute(streams[i]) ? " 已静音" : ""));
        }
        int rm = am.getRingerMode();
        b.append("铃声模式      ").append(rm == AudioManager.RINGER_MODE_NORMAL ? "响铃" : rm == AudioManager.RINGER_MODE_VIBRATE ? "振动" : "静音");
        b.append(" · 麦克风已静音：").append(Ui.yes(am.isMicrophoneMute()));
        b.append("\n输出    ").append(devices(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)));
        b.append("\n输入    ").append(devices(am.getDevices(AudioManager.GET_DEVICES_INPUTS)));
        vols.setText(b);
    }

    private static String devices(AudioDeviceInfo[] ds) {
        if (ds.length == 0) return "无";
        StringBuilder b = new StringBuilder();
        for (AudioDeviceInfo d : ds) {
            if (b.length() > 0) b.append(", ");
            b.append(type(d.getType()));
        }
        return b.toString();
    }

    static String type(int t) {
        switch (t) {
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE: return "听筒";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "扬声器";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "耳麦";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: return "耳机";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: return "bt-sco";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return "bt-a2dp";
            case AudioDeviceInfo.TYPE_BUILTIN_MIC: return "麦克风";
            case AudioDeviceInfo.TYPE_TELEPHONY: return "通话";
            case AudioDeviceInfo.TYPE_USB_DEVICE: return "USB";
            case AudioDeviceInfo.TYPE_USB_HEADSET: return "USB 耳麦";
            case 25: return "remote-submix";   // AudioDeviceInfo.TYPE_REMOTE_SUBMIX, which Android 11 does not name
            case AudioDeviceInfo.TYPE_FM_TUNER: return "fm";
            default: return "类型 " + t;
        }
    }
}
