package vn.dungloser.app;

import java.io.*;
import java.net.*;
import java.nio.charset.*;
import java.util.regex.*;

/** Tải nguồn tin và ảnh đại diện bài báo. Chỉ được gọi khi app đang mở. */
final class News {
    private static final int FEED_MAX = 6 << 20, PAGE_MAX = 600 << 10;
    private static final Pattern META = Pattern.compile("<meta\\b[^>]*\\b(?:property|name)=[\"'](?:og:image|og:image:secure_url|twitter:image)[\"'][^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTENT = Pattern.compile("\\bcontent=(\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);

    static byte[] read(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) {
            o.write(b, 0, n);
            if (o.size() > max) throw new IOException("quá lớn");
        }
        return o.toByteArray();
    }

    private static HttpURLConnection open(String url) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol())) throw new IOException("chỉ nhận https");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) RSSReader/1.0");
        if (c.getResponseCode() != 200) { c.disconnect(); throw new IOException("HTTP lỗi"); }
        return c;
    }

    static String feed(String url) throws IOException {
        HttpURLConnection c = open(url);
        try {
            byte[] d = read(c.getInputStream(), FEED_MAX);
            Matcher m = Pattern.compile("encoding=[\"']([\\w-]+)").matcher(new String(d, 0, Math.min(d.length, 200), StandardCharsets.ISO_8859_1));
            Charset cs = StandardCharsets.UTF_8;
            if (m.find()) try { cs = Charset.forName(m.group(1)); } catch (IllegalArgumentException e) { /* giữ UTF-8 */ }
            return new String(d, cs).replaceFirst("^\\uFEFF", "").trim();
        } finally { c.disconnect(); }
    }

    static byte[] bytes(String url) throws IOException {
        HttpURLConnection c = open(url);
        try { return read(c.getInputStream(), FEED_MAX); } finally { c.disconnect(); }
    }

    /** Gửi một câu hỏi tới Gemini. Trả về mã HTTP, xuống dòng, rồi nội dung. */
    static String gemini(String key, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/interactions").openConnection();
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(40000);
            c.setInstanceFollowRedirects(false); // không để key đi theo sang địa chỉ khác
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-goog-api-key", key);
            try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            return code + "\n" + (in == null ? "" : new String(read(in, 1 << 20), StandardCharsets.UTF_8));
        } finally { c.disconnect(); }
    }

    /** Đọc trang bài viết tới khi gặp thẻ ảnh đại diện thì dừng, để đỡ tốn dữ liệu mạng. */
    static String image(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            StringBuilder s = new StringBuilder();
            byte[] b = new byte[16384];
            for (int n; s.length() < PAGE_MAX && (n = in.read(b)) > 0; ) {
                int from = Math.max(0, s.length() - 4000);
                s.append(new String(b, 0, n, StandardCharsets.ISO_8859_1));
                Matcher m = META.matcher(s);
                if (!m.find(from)) continue;
                Matcher k = CONTENT.matcher(m.group());
                if (!k.find()) continue;
                String v = (k.group(2) != null ? k.group(2) : k.group(3)).replace("&amp;", "&").replace("&#x27;", "'").trim();
                String abs = new URL(c.getURL(), v).toString().replaceFirst("^http:", "https:");
                return abs.startsWith("https:") ? abs : null;
            }
            return null;
        } finally { c.disconnect(); }
    }
}
