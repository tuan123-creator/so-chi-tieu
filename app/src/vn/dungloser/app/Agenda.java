package vn.dungloser.app;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

/** Chọn lịch hẹn và người nợ để hiện trên widget. Không phụ thuộc Android nên thử được trên máy tính. */
final class Agenda {
    static final class Ev {
        String name, time; // time rỗng: công việc cả ngày
        LocalDate day;
        int g;             // 1 không quan trọng, 2 quan trọng làm sau, 3 cực kỳ quan trọng, 4 công việc thường
    }

    static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};

    static LocalDate date(String s) { try { return LocalDate.parse(s); } catch (RuntimeException e) { return null; } }

    /** Giống hàm occ trong index.html. */
    static boolean occurs(LocalDate from, String r, LocalDate d) {
        if (d.equals(from)) return true;
        if (d.isBefore(from)) return false;
        return r.equals("Hằng ngày") || r.equals("Hằng tuần") && ChronoUnit.DAYS.between(from, d) % 7 == 0 || r.equals("Hằng tháng") && d.getDayOfMonth() == from.getDayOfMonth();
    }

    static int level(JSONObject x) { int g = x.optInt("g"); return g >= 1 && g <= 3 ? g : 1; }

    static int task(JSONObject x) { return x.optString("p").equals("Gấp") ? 3 : 4; }

    /** Mỗi lịch lấy lần tới gần nhất. Lịch một lần của hôm nay vẫn giữ tới hết ngày nếu chưa đánh dấu xong. */
    static List<Ev> next(JSONObject s, LocalDate today, String now) {
        List<Ev> o = new ArrayList<>();
        JSONArray a = Report.arr(s, "rems");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            LocalDate from = x == null || x.optBoolean("done") ? null : date(x.optString("t"));
            if (from == null) continue;
            String r = x.optString("r"), h = x.optString("h");
            for (int k = 0; k <= 366; k++) {
                LocalDate d = today.plusDays(k);
                if (r.isEmpty() && !d.equals(from)) { if (d.isAfter(from)) break; continue; }
                if (!occurs(from, r, d) || !r.isEmpty() && k == 0 && h.compareTo(now) < 0) continue;
                add(o, x.optString("n"), h, d, level(x));
                break;
            }
        }
        a = Report.arr(s, "tasks");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            LocalDate d = x == null || x.optBoolean("done") ? null : date(x.optString("t"));
            if (d != null && !d.isBefore(today)) add(o, x.optString("n"), "", d, task(x));
        }
        Collections.sort(o, (p, q) -> p.day.equals(q.day) ? p.time.compareTo(q.time) : p.day.compareTo(q.day));
        return o;
    }

    private static void add(List<Ev> o, String n, String h, LocalDate d, int g) {
        Ev e = new Ev();
        e.name = n; e.time = h; e.day = d; e.g = g;
        o.add(e);
    }

    /** Mức quan trọng nhất trong ngày để tô chấm, 0 là không có gì. */
    static int dot(JSONObject s, LocalDate d) {
        int best = 0;
        JSONArray a = Report.arr(s, "rems");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            LocalDate from = x == null || x.optBoolean("done") ? null : date(x.optString("t"));
            if (from != null && occurs(from, x.optString("r"), d)) best = Math.max(best, level(x));
        }
        a = Report.arr(s, "tasks");
        for (int i = 0; i < a.length() && best < 3; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && !x.optBoolean("done") && d.equals(date(x.optString("t"))) && (best == 0 || task(x) == 3)) best = task(x);
        }
        return best;
    }

    static String when(Ev e, LocalDate today) {
        long k = ChronoUnit.DAYS.between(today, e.day);
        if (k == 0) return e.time.isEmpty() ? "Hôm nay" : e.time;
        String d = k == 1 ? "Mai" : k < 7 ? DOW[e.day.getDayOfWeek().getValue() - 1] : e.day.getDayOfMonth() + "/" + e.day.getMonthValue();
        return e.time.isEmpty() ? d : d + " " + e.time;
    }

    /** Người nợ mình: ai hẹn trả sớm hơn đứng trước, chưa hẹn thì xuống cuối. */
    static List<JSONObject> owing(JSONObject s) {
        List<JSONObject> o = new ArrayList<>();
        JSONArray a = Report.arr(s, "debts");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && !x.optBoolean("me")) o.add(x);
        }
        Collections.sort(o, (p, q) -> key(p).compareTo(key(q)));
        return o;
    }

    private static String key(JSONObject x) { String t = x.optString("t"); return t.isEmpty() ? "9" : t; }

    static String brief(long n) {
        if (n < 1000000) return n / 1000 + "k";
        String v = String.format(Locale.US, "%.2f", n / 1e6).replaceAll("0+$", "").replaceAll("\\.$", "");
        return v.replace('.', ',') + "tr";
    }
}
