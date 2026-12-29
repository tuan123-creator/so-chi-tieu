package vn.dungloser.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.json.*;

/** Toàn bộ dữ liệu nằm trong bộ nhớ riêng của app. Ghi ra file tạm rồi đổi tên để mất điện giữa chừng không hỏng dữ liệu. */
final class Store {
    private static int taken = 0;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("p", Context.MODE_PRIVATE); }

    private static synchronized String read(Context c, String name) {
        try { return new String(Files.readAllBytes(new File(c.getFilesDir(), name).toPath()), StandardCharsets.UTF_8); }
        catch (IOException e) { return ""; }
    }

    private static synchronized boolean write(Context c, String name, String text) {
        File tmp = new File(c.getFilesDir(), name + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
            o.getFD().sync();
        } catch (IOException e) { return false; }
        try {
            Files.move(tmp.toPath(), new File(c.getFilesDir(), name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) { return false; }
    }

    private static JSONArray array(String s) {
        try { return new JSONArray(s); } catch (JSONException e) { return new JSONArray(); }
    }

    static String state(Context c) {
        String s = read(c, "state.json");
        try { new JSONObject(s); return s; } catch (JSONException e) { return read(c, "state.bak.json"); }
    }

    static JSONObject stateJson(Context c) {
        try { return new JSONObject(state(c)); } catch (JSONException e) { return new JSONObject(); }
    }

    static synchronized boolean save(Context c, String state, String schedule) {
        try { new JSONObject(state); new JSONArray(schedule); } catch (JSONException e) { return false; }
        String day = Alarms.day(System.currentTimeMillis()), old = read(c, "state.json");
        if (!old.isEmpty() && !day.equals(prefs(c).getString("bakDay", ""))) {
            if (write(c, "state.bak.json", old)) prefs(c).edit().putString("bakDay", day).apply();
        }
        if (!write(c, "state.json", state) || !write(c, "schedule.json", schedule)) return false;
        if (taken > 0) { // các tin đã nằm trong state vừa ghi, giờ mới được xóa khỏi hộp chờ
            JSONArray a = inbox(c), rest = new JSONArray();
            for (int i = taken; i < a.length(); i++) rest.put(a.opt(i));
            write(c, "inbox.json", rest.toString());
            taken = 0;
        }
        return true;
    }

    static JSONArray schedule(Context c) { return array(read(c, "schedule.json")); }

    /** Tin mới nhất và ngày Tết sắp tới, trang web tính sẵn cho widget. */
    static JSONObject news(Context c) { try { return new JSONObject(read(c, "widget.json")); } catch (JSONException e) { return new JSONObject(); } }

    static void saveNews(Context c, String j) { write(c, "widget.json", j); }

    static JSONArray inbox(Context c) { return array(read(c, "inbox.json")); }

    static synchronized String take(Context c) {
        JSONArray a = inbox(c);
        taken = a.length();
        return a.toString();
    }

    static synchronized boolean add(Context c, JSONObject o) {
        JSONArray a = inbox(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).toString().equals(o.toString())) return false;
        a.put(o);
        return write(c, "inbox.json", a.toString());
    }

    /** Bấm "Thôi nhắc" ngay trên thông báo: bỏ các lần nhắc mỗi giờ, giữ lại đúng giờ hẹn. */
    static synchronized void mute(Context c, int id) {
        JSONArray a = schedule(c), rest = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x.optInt("id") != id || !"ping".equals(x.optString("k"))) rest.put(x);
        }
        write(c, "schedule.json", rest.toString());
        try { add(c, new JSONObject().put("act", "mute").put("id", id)); } catch (JSONException e) { /* không xảy ra */ }
    }
}
