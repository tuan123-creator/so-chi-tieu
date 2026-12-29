package vn.dungloser.app;

import android.content.Context;
import android.media.*;
import android.os.*;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;

/** Nghe tiếng Việt ngay trên máy: không cần mạng, không gửi giọng nói đi đâu, không phụ thuộc bộ nhận giọng của điện thoại. */
final class Ear {
    /** kind: r đang nghe, p chữ tạm, d xong, e lỗi */
    interface Out { void on(String kind, String text); }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static OfflineRecognizer model; // nạp mất vài giây nên giữ lại 2 phút, sau đó trả RAM
    private static int using;
    private static final Runnable DROP = () -> { synchronized (Ear.class) { if (using == 0 && model != null) { model.release(); model = null; } } };

    private final Context c;
    private final Out out;
    private volatile boolean dead, enough;

    Ear(Context c, Out out) {
        this.c = c;
        this.out = out;
        synchronized (Ear.class) { using++; }
        new Thread(this::run, "mic").start();
    }

    /** Bấm mic lần nữa: chốt những gì đã nghe được. */
    void finish() { enough = true; }

    /** Tắt mic, bỏ kết quả. */
    void stop() { dead = true; }

    private void say(String kind, String text) { UI.post(() -> { if (!dead) { if (kind.equals("d") || kind.equals("e")) dead = true; out.on(kind, text); } }); }

    private static synchronized OfflineRecognizer load(Context c) { return model != null ? model : (model = Speech.open(c.getAssets(), "ear-")); }

    private void run() {
        AudioRecord mic = null;
        String err = "Không mở được mic. Có thể app khác đang dùng mic";
        try {
            // Bộ đệm 8 giây: nói ngay khi bấm cũng không mất chữ, dù bộ nghe còn đang nạp
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Speech.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Speech.RATE * 16);
            mic.startRecording();
            if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
            say("r", "");
            err = "Không mở được bộ nghe. Tắt bớt app khác rồi thử lại";
            OfflineRecognizer m = load(c);
            err = "Mic bị ngắt giữa chừng. Ngài thử lại";
            Speech s = new Speech();
            short[] b = new short[1600];
            String part = "";
            long next = 0;
            int seen = -1;
            while (!dead && !enough) {
                int n = mic.read(b, 0, b.length);
                if (n < 0) throw new IllegalStateException();
                if (s.feed(b, n)) break;
                long now = SystemClock.elapsedRealtime();
                if (!s.spoke() || s.size() == seen || now < next) continue;
                seen = s.size();
                String t = s.text(m);
                next = SystemClock.elapsedRealtime() + Math.max(500, 3 * (SystemClock.elapsedRealtime() - now));
                if (!t.isEmpty() && !t.equals(part)) say("p", part = t);
            }
            mic.stop();
            if (!dead) say("d", s.text(m));
        } catch (Throwable e) {
            say("e", err);
        } finally {
            if (mic != null) mic.release();
            synchronized (Ear.class) { using--; }
            UI.removeCallbacks(DROP);
            UI.postDelayed(DROP, 120000);
        }
    }
}
