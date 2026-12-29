package vn.dungloser.app;

import android.app.Notification;
import android.content.*;
import android.os.Bundle;
import android.service.notification.*;
import org.json.*;

/** Chỉ giữ lại thông báo trông giống biến động số dư. Mọi thông báo khác, và mọi tin có mã OTP, bị bỏ qua ngay, không lưu. */
public class BankListener extends NotificationListenerService {
    static volatile BankListener live;
    private static final java.util.LinkedHashSet<String> done = new java.util.LinkedHashSet<>();
    private static long checked;

    /** Mở app: đọc lại các tin còn trên thanh thông báo. Mất kết nối (hay gặp sau khi cập nhật app) thì xin nối lại. */
    static void wake(Context c) {
        BankListener b = live;
        try {
            if (b != null) b.onListenerConnected();
            else requestRebind(new ComponentName(c, BankListener.class));
        } catch (RuntimeException e) { /* chưa được cấp quyền */ }
    }

    @Override public void onListenerDisconnected() { live = null; }

    @Override public void onDestroy() { live = null; super.onDestroy(); }

    @Override public void onListenerConnected() {
        if (live == null) { live = this; MainActivity.refresh(); } // app đang mở thì bỏ cảnh báo mất kết nối
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification n : all) onNotificationPosted(n);
    }

    @Override public void onNotificationPosted(StatusBarNotification n) {
        if (n == null || n.getPackageName().equals(getPackageName())) return;
        long now = System.currentTimeMillis();
        if (now - checked > 60000) { checked = now; Alarms.run(this); } // máy có chặn báo thức thì lịch hẹn vẫn được báo nhờ đây
        String mark = n.getPackageName() + "|" + n.getPostTime() + "|" + n.getId();
        synchronized (done) {
            if (!done.add(mark)) return;
            if (done.size() > 300) done.remove(done.iterator().next());
        }
        Bundle e = n.getNotification().extras;
        if (e == null) return;
        String title = str(e, Notification.EXTRA_TITLE), pkg = n.getPackageName();
        JSONObject s = null;
        CharSequence[] lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        String[] texts = new String[2 + (lines == null ? 0 : lines.length)];
        texts[0] = str(e, Notification.EXTRA_BIG_TEXT);
        texts[1] = str(e, Notification.EXTRA_TEXT);
        for (int i = 2; i < texts.length; i++) texts[i] = String.valueOf(lines[i - 2]);
        boolean added = false, read = false;
        for (int i = 0; i < texts.length; i++) {
            if (!texts[i].toUpperCase(java.util.Locale.ROOT).contains("VND")) continue;
            if (s == null) s = Store.stateJson(this);
            Report.Tx t = Report.parse(texts[i], s.optString("owner"), s.optJSONArray("bp"));
            if (t == null) continue;
            read = true;
            try {
                added |= Store.add(this, new JSONObject().put("raw", texts[i].length() > 1500 ? texts[i].substring(0, 1500) : texts[i])
                        .put("pkg", pkg).put("ok", trusted(pkg, title, t.bank)));
            } catch (JSONException x) { /* không xảy ra */ }
            if (i == 0) break; // bản đầy đủ đã đọc được, khỏi đọc bản rút gọn
        }
        if (!read) added = other(pkg, title, texts[0].isEmpty() ? texts[1] : texts[0], n.getPostTime());
        if (added) MainActivity.refresh();
    }

    /** Tin không khớp mẫu MB, Timo. Chỉ giữ khi có số tiền kèm dấu + hoặc -; nguồn mới còn phải có số dư, và chờ người dùng nhận mặt. */
    private boolean other(String pkg, String title, String text, long ts) {
        Report.Tx t = Report.any(text, ts, "");
        boolean mine = trusted(pkg, title, "MB Bank") || trusted(pkg, title, "Timo");
        String up = Report.plain(text);
        boolean odd = t == null && mine && up.matches("(?s).*\\d[.,]\\d{3}.*") && up.matches("(?s).*\\b(SO DU|SD|GD|TAI KHOAN)\\b.*") && !up.matches("(?s).*(\\bOTP\\b|MA XAC (THUC|NHAN)).*");
        if (t == null && !odd) return false;
        String src = pkg.equals("com.google.android.gm") || sms(pkg) ? pkg + "|" + title : pkg;
        JSONObject srcs = Store.stateJson(this).optJSONObject("srcs");
        boolean known = srcs != null && srcs.has(src);
        if (known && srcs.optString(src).isEmpty() || !known && !mine && t.balance < 0) return false;
        try {
            JSONObject o = new JSONObject().put("raw", text.length() > 1500 ? text.substring(0, 1500) : text).put("pkg", pkg).put("ts", ts);
            if (odd || mine && !known) o.put("bad", 1); // MB hoặc Timo đổi cách viết: để dành cho người dùng xem
            else o.put("src", src).put("title", title).put("ok", known);
            return Store.add(this, o);
        } catch (JSONException x) { return false; }
    }

    private static String str(Bundle e, String k) { CharSequence c = e.getCharSequence(k); return c == null ? "" : c.toString(); }

    /** Tin từ nguồn khác vẫn được giữ, nhưng phải chờ người dùng xác nhận và không đổi số dư. */
    static boolean trusted(String pkg, String title, String bank) {
        String t = title.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        if (bank.equals("MB Bank")) return pkg.equals("com.mbmobile") || sms(pkg) && t.equals("mbbank");
        if (bank.equals("Timo")) return pkg.equals("com.google.android.gm") && t.contains("timo") || sms(pkg) && t.equals("timo");
        return false;
    }

    private static boolean sms(String p) {
        return p.equals("com.google.android.apps.messaging") || p.equals("com.samsung.android.messaging") || p.equals("com.android.mms");
    }
}
