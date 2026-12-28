package vn.dungloser.app;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.*;
import org.json.*;

/** Chỉ giữ lại thông báo khớp mẫu biến động số dư. Mọi thông báo khác bị bỏ qua ngay, không lưu. */
public class BankListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification n : all) onNotificationPosted(n);
    }

    @Override public void onNotificationPosted(StatusBarNotification n) {
        if (n == null || n.getPackageName().equals(getPackageName())) return;
        Bundle e = n.getNotification().extras;
        if (e == null) return;
        String title = str(e, Notification.EXTRA_TITLE), pkg = n.getPackageName();
        JSONObject s = null;
        CharSequence[] lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        String[] texts = new String[2 + (lines == null ? 0 : lines.length)];
        texts[0] = str(e, Notification.EXTRA_BIG_TEXT);
        texts[1] = str(e, Notification.EXTRA_TEXT);
        for (int i = 2; i < texts.length; i++) texts[i] = String.valueOf(lines[i - 2]);
        boolean added = false;
        for (int i = 0; i < texts.length; i++) {
            if (!texts[i].contains("VND") && !texts[i].contains("vnd")) continue;
            if (s == null) s = Store.stateJson(this);
            Report.Tx t = Report.parse(texts[i], s.optString("owner"), s.optJSONArray("bp"));
            if (t == null) continue;
            try {
                added |= Store.add(this, new JSONObject().put("raw", texts[i].length() > 1500 ? texts[i].substring(0, 1500) : texts[i])
                        .put("pkg", pkg).put("ok", trusted(pkg, title, t.bank)));
            } catch (JSONException x) { /* không xảy ra */ }
            if (i == 0) break; // bản đầy đủ đã đọc được, khỏi đọc bản rút gọn
        }
        if (added) MainActivity.refresh();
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
