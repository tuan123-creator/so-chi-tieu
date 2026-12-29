package vn.dungloser.app;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Đọc tin ngân hàng và soạn báo cáo 22:00. Không phụ thuộc Android nên thử được trên máy tính. */
final class Report {
    static final class Tx {
        String bank, date, time, desc;
        long amount, balance = -1;
        String w; // ví của ngân hàng tự thêm
        boolean in, own;
        String key() {
            if (w != null) return w + "|" + (in ? "in" : "out") + "|" + amount + "|" + (balance >= 0 ? "sd" + balance : date + "|" + time);
            return (bank.equals("Timo") ? "nh2" : "nh") + "|" + (in ? "in" : "out") + "|" + amount + "|" + date + "|" + time;
        }
    }

    static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("[\\u0300-\\u036f]", "")
                .replace('đ', 'd').replace('Đ', 'D').toUpperCase(Locale.ROOT);
    }

    /** Cùng quy tắc với parseBank trong bank-parser.js; mẫu câu lấy từ dữ liệu của app. */
    static Tx parse(String raw, String owner, JSONArray pats) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC).replaceAll("\\s+", " ").trim();
        int fl = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        if (Pattern.compile("\\bOTP\\b|mã xác (thực|nhận)", fl).matcher(text).find()) return null;
        for (int i = 0; pats != null && i < pats.length(); i++) {
            try {
                JSONObject p = pats.optJSONObject(i);
                Matcher m = Pattern.compile(p.optString("re"), fl).matcher(text);
                if (!m.find()) continue;
                Tx t = new Tx();
                t.bank = p.optString("bank");
                t.amount = Long.parseLong(m.group("amount").replaceAll("\\D", ""));
                if (t.amount <= 0) return null;
                String sign = m.group("sign").toLowerCase(Locale.ROOT);
                t.in = sign.equals("+") || sign.equals("tăng");
                String[] d = m.group("date").split("/");
                t.date = (d[2].length() == 2 ? "20" + d[2] : d[2]) + "-" + two(d[1]) + "-" + two(d[0]);
                t.time = m.group("time").length() == 4 ? "0" + m.group("time") : m.group("time");
                String ds = m.group("desc");
                t.desc = ds == null ? "" : ds.trim().replaceAll("\\.$", "");
                String o = plain(owner).trim();
                t.own = !o.isEmpty() && plain(t.desc).contains(o);
                return t;
            } catch (RuntimeException e) { /* mẫu câu hỏng: thử mẫu kế tiếp */ }
        }
        return null;
    }

    private static final Pattern GD = Pattern.compile("([+-])\\s*(?:VND)?\\s*(\\d{1,3}(?:[.,]\\d{3})+)");
    private static final Pattern SD = Pattern.compile("(?:\\bSD|\\bSO DU)[A-Z ]{0,20}:?\\s*(?:VND)?\\s*(\\d{1,3}(?:[.,]\\d{3})+|0(?![\\d.,]))");
    private static final Pattern ND = Pattern.compile("\\b(?:ND|NOI DUNG|MO TA)\\s*:\\s*");

    /** Cùng quy tắc với parseAny trong bank-parser.js: tìm số có dấu + hoặc -, và số dư nếu có. Giờ lấy theo lúc nhận tin. */
    static Tx any(String raw, long ts, String owner) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC).replaceAll("\\s+", " ").trim(), p = plain(text);
        if (Pattern.compile("\\bOTP\\b|MA XAC (THUC|NHAN)").matcher(p).find()) return null;
        Matcher m = GD.matcher(p);
        if (!m.find()) return null;
        Tx t = new Tx();
        t.in = m.group(1).equals("+");
        t.amount = Long.parseLong(m.group(2).replaceAll("\\D", ""));
        if (t.amount <= 0) return null;
        Matcher b = SD.matcher(p);
        if (b.find()) t.balance = Long.parseLong(b.group(1).replaceAll("\\D", ""));
        Matcher d = ND.matcher(p);
        t.desc = d.find() ? text.substring(Math.min(d.end(), text.length())).replaceAll("\\.$", "") : "";
        String[] at = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(ts)).split(" ");
        t.date = at[0];
        t.time = at[1];
        String o = plain(owner).trim();
        t.own = !o.isEmpty() && plain(t.desc).contains(o);
        return t;
    }

    static String two(String s) { return s.length() == 1 ? "0" + s : s; }

    static String money(long n) { return String.format(Locale.US, "%,d", n).replace(',', '.') + " đ"; }

    static JSONArray arr(JSONObject o, String k) { JSONArray a = o.optJSONArray(k); return a == null ? new JSONArray() : a; }

    /** @return {tiêu đề, nội dung}. Từng giao dịch ở trên, tổng theo danh mục ở dưới. */
    static String[] build(JSONObject s, JSONArray inbox, String day) {
        JSONObject cats = s.optJSONObject("cats");
        List<String[]> out = new ArrayList<>(); // giờ, danh mục, số tiền, ghi chú
        long income = 0;
        int unknown = 0;
        JSONArray tx = arr(s, "tx");
        for (int i = 0; i < tx.length(); i++) {
            JSONObject x = tx.optJSONObject(i);
            if (x == null || !day.equals(x.optString("t"))) continue;
            JSONObject c = cats == null ? null : cats.optJSONObject(x.optString("c"));
            if (c != null && c.optBoolean("in")) income += x.optLong("a");
            else out.add(new String[]{x.optString("h"), c == null ? "Khác" : c.optString("n"), "" + x.optLong("a"), x.optString("n")});
        }
        JSONArray pend = arr(s, "pend");
        for (int i = 0; i < pend.length(); i++) {
            JSONObject x = pend.optJSONObject(i);
            if (x == null || !day.equals(x.optString("t")) || x.optInt("odd") == 1 || x.optBoolean("in")) continue;
            out.add(new String[]{x.optString("h"), "❓ Chưa rõ", "" + x.optLong("a"), x.optString("n")});
            unknown++;
        }
        Set<String> seen = new HashSet<>();
        JSONArray sn = arr(s, "seen");
        for (int i = 0; i < sn.length(); i++) seen.add(sn.optString(i));
        for (int i = 0; i < inbox.length(); i++) {
            JSONObject x = inbox.optJSONObject(i);
            if (x == null || !x.optBoolean("ok")) continue;
            String src = x.optString("src");
            JSONObject srcs = s.optJSONObject("srcs");
            Tx t = src.isEmpty() ? parse(x.optString("raw"), s.optString("owner"), s.optJSONArray("bp")) : any(x.optString("raw"), x.optLong("ts"), s.optString("owner"));
            if (t != null && !src.isEmpty()) {
                t.w = srcs == null ? "" : srcs.optString(src);
                if (t.w.isEmpty()) continue;
            }
            if (t == null || !day.equals(t.date) || !seen.add(t.key()) || t.own) continue;
            if (t.in) { income += t.amount; continue; }
            out.add(new String[]{t.time, "❓ Chưa rõ", "" + t.amount, t.desc});
            unknown++;
        }
        Collections.sort(out, (a, b) -> a[0].compareTo(b[0]));
        long total = 0;
        Map<String, Long> by = new LinkedHashMap<>();
        for (String[] x : out) {
            long a = Long.parseLong(x[2]);
            total += a;
            Long old = by.get(x[1]);
            by.put(x[1], (old == null ? 0 : old) + a);
        }
        String inc = income > 0 ? "Thu vào " + money(income) : "";
        if (out.isEmpty()) return new String[]{"Hôm nay chưa ghi khoản chi nào", inc.isEmpty() ? "Bấm để ghi nếu ngài có tiêu mà quên." : inc};
        StringBuilder b = new StringBuilder();
        int show = out.size() > 7 ? 6 : out.size();
        for (int i = 0; i < show; i++) {
            String[] x = out.get(i);
            String n = x[3].length() > 24 ? x[3].substring(0, 23) + "…" : x[3];
            b.append(x[0]).append("  ").append(n).append(": ").append(money(Long.parseLong(x[2]))).append('\n');
        }
        if (show < out.size()) b.append("và ").append(out.size() - show).append(" khoản nữa\n");
        b.append("———\n");
        List<Map.Entry<String, Long>> es = new ArrayList<>(by.entrySet());
        Collections.sort(es, (x, y) -> Long.compare(y.getValue(), x.getValue()));
        for (Map.Entry<String, Long> e : es) b.append(e.getKey()).append(": ").append(money(e.getValue())).append('\n');
        if (!inc.isEmpty()) b.append(inc).append('\n');
        if (unknown > 0) b.append("Bấm để phân loại ").append(unknown).append(" khoản chưa rõ\n");
        return new String[]{"Hôm nay đã tiêu " + money(total) + " (" + out.size() + " khoản)", b.toString().trim()};
    }
}
