package vn.dungloser.app;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.res.Resources;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.io.*;
import java.text.SimpleDateFormat;
import java.time.*;
import java.util.*;
import org.json.*;

/** Hai widget màn hình chính. Nút đổi kiểu trên widget chuyển qua lại giữa Dải tuần và Hai cột, kéo to nhỏ thì tự co nội dung. */
public abstract class Widgets extends AppWidgetProvider {
    public static final class Week extends Widgets { }
    public static final class Cols extends Widgets { }

    private static final int[] COLOR = {0, 0xFF7EDB6A, 0xFFFF6B66, 0xFFFFA63D, 0xFF4DA3FF}, FACE = {0xFF4DA3FF, 0xFFC9B8FF, 0xFF7EDB6A};
    private static final String PIC = "widget.img";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { update(c); }

    @Override public void onDeleted(Context c, int[] ids) { for (int id : ids) Store.prefs(c).edit().remove("w" + id).apply(); }

    @Override public void onReceive(Context c, Intent i) {
        if (!"swap".equals(i.getAction())) { super.onReceive(c, i); return; }
        String k = "w" + i.getIntExtra("id", 0);
        Store.prefs(c).edit().putBoolean(k, !Store.prefs(c).getBoolean(k, false)).commit();
        update(c);
    }

    static void update(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] a = m.getAppWidgetIds(new ComponentName(c, Week.class)), b = m.getAppWidgetIds(new ComponentName(c, Cols.class));
            if (a.length + b.length == 0) return;
            JSONObject s = Store.stateJson(c), n = Store.news(c);
            for (int id : a) m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id), id, Week.class, s, n));
            for (int id : b) m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id), id, Cols.class, s, n));
            // Qua ngày mới thì vẽ lại, không đánh thức máy
            long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2000;
            c.getSystemService(AlarmManager.class).set(AlarmManager.RTC, next, Alarms.tick(c, "day", 8));
        } catch (RuntimeException e) { /* widget lỗi thì thôi, không được làm hỏng nhắc hẹn */ }
    }

    static boolean pin(Context c, boolean week) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(c, week ? Week.class : Cols.class), null, null);
    }

    /** Tải ảnh của tin sẽ hiện trên widget. Chỉ gọi khi app đang mở. */
    static void loadPic(Context c, String url) {
        SharedPreferences p = Store.prefs(c);
        if (url.equals(p.getString("wpic", ""))) return;
        File f = new File(c.getFilesDir(), PIC);
        Bitmap b = null;
        try {
            if (!url.isEmpty()) {
                byte[] d = News.bytes(url);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(d, 0, d.length, o);
                o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight * 2) / 500);
                o.inJustDecodeBounds = false;
                b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
            }
            if (b == null) f.delete();
            else try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 85, o); }
            p.edit().putString("wpic", url).apply();
        } catch (IOException e) { f.delete(); p.edit().remove("wpic").apply(); }
        update(c);
    }

    private static Bitmap photo(Context c, int w, int h, int r) {
        Bitmap b = BitmapFactory.decodeFile(new File(c.getFilesDir(), PIC).getPath());
        if (b == null) return null;
        float d = Math.min(2.5f, c.getResources().getDisplayMetrics().density), z;
        Bitmap o = Bitmap.createBitmap(Math.round(w * d), Math.round(h * d), Bitmap.Config.ARGB_8888);
        z = Math.max(o.getWidth() / (float) b.getWidth(), o.getHeight() / (float) b.getHeight());
        Matrix x = new Matrix();
        x.setScale(z, z);
        x.postTranslate((o.getWidth() - b.getWidth() * z) / 2, (o.getHeight() - b.getHeight() * z) / 2);
        BitmapShader t = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        t.setLocalMatrix(x);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        q.setShader(t);
        new Canvas(o).drawRoundRect(new RectF(0, 0, o.getWidth(), o.getHeight()), r * d, r * d, q);
        return o;
    }

    private static RemoteViews row(Context c, int layout, int color, String a, String b) {
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        if (color != 0) v.setInt(R.id.dot, "setColorFilter", color);
        v.setTextViewText(R.id.a, a);
        v.setTextViewText(R.id.b, b);
        return v;
    }

    private static RemoteViews build(Context c, Bundle o, int id, Class<?> kind, JSONObject s, JSONObject news) {
        int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (w <= 0) w = 320;
        if (h <= 0) h = 380;
        boolean week = (kind == Week.class) != Store.prefs(c).getBoolean("w" + id, false);
        LocalDate today = LocalDate.now();
        List<Agenda.Ev> ev = Agenda.next(s, today, new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
        List<JSONObject> owe = Agenda.owing(s);
        boolean show = !s.has("show") || s.optBoolean("show");
        long total = 0;
        for (JSONObject x : owe) total += x.optLong("a");
        LocalDate tet = Agenda.date(news.optString("tet"));
        long left = tet == null ? -1 : Duration.between(today.atStartOfDay(), tet.atStartOfDay()).toDays();
        String tt = left > 0 ? "Tết còn " + left + " ngày" : left == 0 ? "Mùng 1 Tết" : "";
        RemoteViews v = new RemoteViews(c.getPackageName(), week ? R.layout.w_week : R.layout.w_cols);
        v.removeAllViews(R.id.rows);
        v.removeAllViews(R.id.pills);
        int rows;
        boolean pic;
        if (week) {
            boolean debt = h >= 282, nw = h >= 374;
            rows = Math.max(0, Math.min(6, (h - (debt ? 106 : 0) - (nw ? 92 : 0) - 146) / 28));
            pic = nw;
            v.setViewVisibility(R.id.debt, debt ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.news, nw ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.rows, rows > 0 ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.month, "Tháng " + today.getMonthValue() + ", " + today.getYear());
            v.setTextViewText(R.id.tet, w < 260 ? "" : tt);
            v.setTextViewText(R.id.total, owe.isEmpty() ? "Chưa có ai" : show ? Report.money(total) : "••••••");
            v.removeAllViews(R.id.week);
            LocalDate mon = today.minusDays(today.getDayOfWeek().getValue() - 1);
            for (int i = 0; i < 7; i++) {
                LocalDate d = mon.plusDays(i);
                int g = Agenda.dot(s, d);
                RemoteViews x = row(c, R.layout.w_day, g == 0 ? 0 : COLOR[g], Agenda.DOW[i], "" + d.getDayOfMonth());
                x.setViewVisibility(R.id.dot, g == 0 ? View.INVISIBLE : View.VISIBLE);
                if (d.equals(today)) {
                    x.setInt(R.id.cell, "setBackgroundResource", R.drawable.w_now);
                    x.setTextColor(R.id.a, 0xFF51607A);
                    x.setTextColor(R.id.b, 0xFF14213D);
                }
                v.addView(R.id.week, x);
            }
            int k = Math.min(owe.size(), w >= 400 ? 3 : w >= 300 ? 2 : 1);
            for (int i = 0; i < k; i++) {
                String n = owe.get(i).optString("n");
                RemoteViews x = row(c, R.layout.w_pillv, FACE[i], n, show ? Report.money(owe.get(i).optLong("a")) : "••••");
                x.setTextViewText(R.id.c, n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                v.addView(R.id.pills, x);
            }
            v.setViewVisibility(R.id.pills, k > 0 ? View.VISIBLE : View.GONE);
        } else {
            boolean wide = w >= 220;
            int k = Math.min(3, owe.size());
            while (k > 1 && h - 95 - 22 * k < 177) k--;
            int rest = h - 95 - 22 * k;
            pic = rest >= 177;
            rows = Math.max(0, Math.min(6, (h - 152) / 46));
            v.setViewVisibility(R.id.right, wide ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.news, rest >= 95 ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.dow, today.getDayOfWeek() == DayOfWeek.SUNDAY ? "Chủ nhật" : "Thứ " + new String[]{"hai", "ba", "tư", "năm", "sáu", "bảy"}[today.getDayOfWeek().getValue() - 1]);
            v.setTextViewText(R.id.big, "" + today.getDayOfMonth());
            v.setTextViewText(R.id.month, "Tháng " + today.getMonthValue() + (tt.isEmpty() ? "" : "\n" + tt));
            v.setTextViewText(R.id.total, owe.isEmpty() ? "Chưa có ai" : show ? Agenda.brief(total) : "••••");
            for (int i = 0; i < k; i++) v.addView(R.id.pills, row(c, R.layout.w_debt, 0, owe.get(i).optString("n"), show ? Agenda.brief(owe.get(i).optLong("a")) : "••••"));
        }
        for (int i = 0; i < Math.min(rows, ev.size()); i++) {
            Agenda.Ev e = ev.get(i);
            v.addView(R.id.rows, row(c, week ? R.layout.w_row : R.layout.w_line, COLOR[e.g], e.name, Agenda.when(e, today)));
        }
        if (ev.isEmpty() && rows > 0) v.addView(R.id.rows, row(c, week ? R.layout.w_row : R.layout.w_line, 0xFF9AA6BD, "Chưa có lịch hẹn", ""));

        String title = news.optString("n"), url = news.optString("u");
        long at = news.optLong("d");
        v.setTextViewText(R.id.title, title.isEmpty() ? "Mở app để tải tin mới" : title);
        v.setTextViewText(R.id.src, title.isEmpty() ? "" : news.optString("src") + (at > 0 ? " · " + new SimpleDateFormat("HH:mm d/M", Locale.US).format(new Date(at)) : ""));
        Bitmap p = pic ? week ? photo(c, 78, 60, 14) : photo(c, Math.max(60, (w - 8) / 2 - 24), 74, 14) : null;
        v.setViewVisibility(R.id.pic, p == null ? View.GONE : View.VISIBLE);
        if (p != null) v.setImageViewBitmap(R.id.pic, p);

        v.setOnClickPendingIntent(R.id.cal, Alarms.open(c, "cal", 11));
        v.setOnClickPendingIntent(R.id.debt, Alarms.open(c, "debt", 12));
        v.setOnClickPendingIntent(R.id.news, url.startsWith("https://") || url.startsWith("http://")
                ? PendingIntent.getActivity(c, 13, new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)
                : Alarms.open(c, "news", 14));
        v.setOnClickPendingIntent(R.id.swap, PendingIntent.getBroadcast(c, 1000 + id, new Intent(c, kind).setAction("swap").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
