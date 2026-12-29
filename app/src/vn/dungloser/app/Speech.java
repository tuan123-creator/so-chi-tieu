package vn.dungloser.app;

import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.*;

/** Gom tiếng từ mic, tự biết lúc bắt đầu nói và lúc nói xong. Không đụng tới màn hình hay mic nên thử được trên máy tính. */
final class Speech {
    static final int RATE = 16000;
    private static final int F = 320; // 20 ms
    private static final int QUIET = 55, WAIT = 400, MAX = 1000; // 1,1 giây im là xong, 8 giây không nói thì thôi, tối đa 20 giây

    private final short[] pcm = new short[F * MAX];
    private int len, frames, voiced, first = -1, last = -1;
    private double floor = 1e9, peak;

    /** Nạp thêm tiếng. Trả về true khi đã nói xong hoặc hết giờ. */
    boolean feed(short[] b, int n) {
        n = Math.min(n, pcm.length - len);
        System.arraycopy(b, 0, pcm, len, n);
        len += n;
        for (; (frames + 1) * F <= len; frames++) {
            double s = 0, m = 0;
            for (int i = frames * F; i < (frames + 1) * F; i++) m += pcm[i];
            m /= F;
            for (int i = frames * F; i < (frames + 1) * F; i++) s += (pcm[i] - m) * (pcm[i] - m);
            double r = Math.sqrt(s / F);
            floor = Math.max(15, Math.min(floor * 1.004, r));
            peak = Math.max(peak * 0.999, r);
            if (r < Math.max(70, Math.max(floor * 3, peak * 0.06))) continue;
            voiced++;
            if (first < 0 || voiced < 6 && frames - last > 25) { first = frames; voiced = 1; } // tiếng cộc lẻ thì bỏ
            last = frames;
        }
        return spoke() ? frames - last > QUIET || frames >= MAX : frames > WAIT;
    }

    boolean spoke() { return voiced >= 6; }

    int size() { return last; }

    /** Đoạn có tiếng nói, chừa mỗi đầu 0,3 giây. */
    private float[] cut() {
        int a = Math.max(0, first - 15) * F, z = Math.min(len, (last + 15) * F);
        float[] f = new float[z - a];
        for (int i = 0; i < f.length; i++) f[i] = pcm[a + i] / 32768f;
        return f;
    }

    String text(OfflineRecognizer m) {
        if (!spoke()) return "";
        OfflineStream s = m.createStream();
        try {
            s.acceptWaveform(cut(), RATE);
            m.decode(s);
            return m.getResult(s).getText().trim().toLowerCase();
        } finally { s.release(); }
    }

    static OfflineRecognizer open(AssetManager a, String pre) {
        OfflineTransducerModelConfig t = new OfflineTransducerModelConfig();
        t.setEncoder(pre + "encoder.onnx");
        t.setDecoder(pre + "decoder.onnx");
        t.setJoiner(pre + "joiner.onnx");
        OfflineModelConfig m = new OfflineModelConfig();
        m.setTransducer(t);
        m.setTokens(pre + "tokens.txt");
        m.setNumThreads(2);
        OfflineRecognizerConfig c = new OfflineRecognizerConfig();
        c.setModelConfig(m);
        return new OfflineRecognizer(a, c);
    }
}
