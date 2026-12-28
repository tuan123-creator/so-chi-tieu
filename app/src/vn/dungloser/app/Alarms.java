package vn.dungloser.app;

import android.app.*;
import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Chỉ đặt một báo thức cho mốc gần nhất. Khi tới mốc: hiện thông báo rồi đặt mốc kế tiếp. */
final class Alarms {
    static final String RUNG = "nhac", IM = "im-lang";
    static final int REPORT_HOUR = 22;

    static String day(long t) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(t)); }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel a = new NotificationChannel(RUNG, "Nhắc hẹn và báo cáo (rung)", NotificationManager.IMPORTANCE_HIGH);
        a.setSound(null, null); // không bao giờ kêu chuông
        a.enableVibration(true);
        a.setVibrationPattern(new long[]{0, 350, 180, 350});
        NotificationChannel b = new NotificationChannel(IM, "Nhắc ban đêm (chỉ hiện)", NotificationManager.IMPORTANCE_LOW);
        b.setSound(null, null);
        b.enableVibration(false);
        NotificationChannel d = new NotificationChannel("icon", "Icon trợ lý nổi", NotificationManager.IMPORTANCE_MIN);
        nm.createNotificationChannels(Arrays.asList(a, b, d));
    }

    static PendingIntent open(Context c, String page, int code) {
        Intent i = new Intent(c, MainActivity.class).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification.Builder note(Context c, String channel, String title, String text, String page, int code) {
        return new Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_note).setColor(0xFF1C6BE0)
                .setContentTitle(title).setContentText(text.split("\n")[0]).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(c, page, code)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE);
    }

    static long reportTime(long now) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(now);
        k.set(Calendar.HOUR_OF_DAY, REPORT_HOUR);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** Hiện mọi thứ đã tới giờ mà chưa báo, rồi đặt báo thức kế tiếp. Gọi lại nhiều lần vẫn an toàn. */
    static synchronized void run(Context c) {
        channels(c);
        long now = System.currentTimeMillis();
        SharedPreferences p = Store.prefs(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        long last = p.getLong("last", now), next = Long.MAX_VALUE, rep = reportTime(now);
        if (last > now) last = now; // đồng hồ bị chỉnh lùi
        JSONArray a = Store.schedule(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            long at = x.optLong("at");
            if (at > now) { next = Math.min(next, at); continue; }
            if (at <= last) continue;
            boolean ping = "ping".equals(x.optString("k"));
            if (ping && now - at > 20 * 60000L) continue; // máy tắt nguồn: bỏ lần nhắc cũ, nhưng giờ hẹn thì vẫn báo
            int id = x.optInt("id");
            Notification.Builder n = note(c, x.optBoolean("q") ? IM : RUNG, x.optString("n"), x.optString("x"), "remind", 1);
            if (ping) n.addAction(new Notification.Action.Builder(null, "Thôi nhắc", PendingIntent.getBroadcast(c, id,
                    new Intent(c, AlarmReceiver.class).setAction("mute").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
            nm.notify("hen", id, n.build());
        }
        String today = day(now);
        if (!p.contains("report")) p.edit().putString("report", now >= rep ? today : "").apply();
        if (now >= rep && !today.equals(p.getString("report", ""))) {
            p.edit().putString("report", today).apply();
            String[] r = Report.build(Store.stateJson(c), Store.inbox(c), today);
            nm.notify("bao-cao", 0, note(c, RUNG, r[0], r[1], "daily", 2).build());
        }
        p.edit().putLong("last", now).apply();
        if (rep <= now) {
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(rep);
            k.add(Calendar.DAY_OF_MONTH, 1);
            rep = k.getTimeInMillis();
        }
        next = Math.min(next, rep);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, AlarmReceiver.class).setAction("tick"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi); }
    }
}
