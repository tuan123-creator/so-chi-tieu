package vn.dungloser.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

public class MainActivity extends Activity {
    private static MainActivity front; // màn hình đang mở, chỉ đụng tới trên luồng chính
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newFixedThreadPool(4);
    private WebView web;
    private boolean ready;
    private String page, restore, saveText;

    boolean mini() { return false; }

    static boolean isOpen() { return front != null; }

    /** Có tin ngân hàng mới hoặc vừa bấm "Thôi nhắc" lúc app đang mở. */
    static void refresh() { UI.post(() -> { if (front != null) front.js("onResumeApp()"); }); }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        page = getIntent().getStringExtra("page");
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; } // không bao giờ rời trang của app
            @Override public void onPageFinished(WebView v, String u) { ready = true; go(); }
        });
        if (mini()) {
            web.setBackgroundColor(0);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            View top = new View(this);
            top.setOnClickListener(v -> finish());
            box.addView(top, new LinearLayout.LayoutParams(-1, 0, 1));
            box.addView(web, new LinearLayout.LayoutParams(-1, 0, 3));
            setContentView(box);
        } else setContentView(web);
        web.loadUrl("file:///android_asset/index.html" + (mini() ? "#mini" : ""));
        Alarms.run(this);
    }

    private void js(String code) { if (web != null && ready) web.evaluateJavascript(code, null); }

    private void go() {
        if (!ready || page == null) return;
        js("goPage(" + JSONObject.quote(page) + ")");
        page = null;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        page = i.getStringExtra("page");
    }

    @Override protected void onResume() {
        super.onResume();
        front = this;
        web.onResume();
        js("onResumeApp()");
        if (restore != null) { js("onRestore(" + JSONObject.quote(restore) + ")"); restore = null; } // sau onResumeApp, nếu không sẽ bị dữ liệu cũ ghi đè
        go();
        if (!mini()) BubbleService.sync(this);
        BubbleService.cover(true);
    }

    @Override protected void onPause() {
        js("onPauseApp()");
        web.onPause();
        if (front == this) { front = null; BubbleService.cover(false); }
        super.onPause();
    }

    @Override protected void onDestroy() {
        net.shutdownNow();
        ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        web = null;
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (mini() || !ready) { finish(); return; }
        web.evaluateJavascript("onBack()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    private void start(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException | SecurityException e) { toast("Máy không mở được mục này"); } }

    @Override protected void onActivityResult(int code, int result, Intent d) {
        if (result != RESULT_OK || d == null || d.getData() == null) return;
        try {
            if (code == 1 && saveText != null) {
                try (OutputStream o = getContentResolver().openOutputStream(d.getData(), "wt")) { o.write(saveText.getBytes(StandardCharsets.UTF_8)); }
                toast("Đã lưu file");
            } else if (code == 2) {
                try (InputStream in = getContentResolver().openInputStream(d.getData())) { restore = new String(read(in, 20 << 20), StandardCharsets.UTF_8); }
            }
        } catch (IOException | RuntimeException e) { toast(code == 1 ? "Không lưu được file" : "Không đọc được file"); }
        saveText = null;
    }

    static byte[] read(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) {
            o.write(b, 0, n);
            if (o.size() > max) throw new IOException("quá lớn");
        }
        return o.toByteArray();
    }

    static String download(String url) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol())) throw new IOException("chỉ nhận https");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) RSSReader/1.0");
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            byte[] d = read(c.getInputStream(), 6 << 20);
            Matcher m = Pattern.compile("encoding=[\"']([\\w-]+)").matcher(new String(d, 0, Math.min(d.length, 200), StandardCharsets.ISO_8859_1));
            Charset cs = StandardCharsets.UTF_8;
            if (m.find()) try { cs = Charset.forName(m.group(1)); } catch (IllegalArgumentException e) { /* giữ UTF-8 */ }
            return new String(d, cs).replaceFirst("^\\uFEFF", "").trim();
        } finally { c.disconnect(); }
    }

    /** Các hàm trang web gọi được. Chỉ trang nằm trong APK mới chạy ở đây. */
    private final class Bridge {
        private final Context app = getApplicationContext();

        @JavascriptInterface public String load() { return Store.state(app); }

        @JavascriptInterface public void save(String state, String schedule) {
            Alarms.run(app); // báo nốt mốc vừa tới trước khi lịch bị thay
            if (!Store.save(app, state, schedule)) UI.post(() -> toast("Không lưu được dữ liệu. Kiểm tra bộ nhớ máy"));
            Alarms.run(app);
        }

        @JavascriptInterface public String takeInbox() { return Store.take(app); }

        @JavascriptInterface public void fetchNews(String url, int r) {
            try {
                net.execute(() -> {
                    String x = null;
                    try { x = download(url); } catch (IOException | RuntimeException e) { /* trang sẽ hiện "nguồn không tải được" */ }
                    String arg = x == null ? "null" : JSONObject.quote(x);
                    UI.post(() -> js("onNews(" + r + "," + arg + ")"));
                });
            } catch (RejectedExecutionException e) { /* đang đóng app */ }
        }

        @JavascriptInterface public void openUrl(String u) {
            if (u.startsWith("https://") || u.startsWith("http://"))
                UI.post(() -> start(new Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        }

        @JavascriptInterface public String perms() {
            String l = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            boolean listen = false;
            if (l != null) for (String x : l.split(":")) {
                ComponentName n = ComponentName.unflattenFromString(x);
                listen |= n != null && n.getPackageName().equals(getPackageName());
            }
            try {
                return new JSONObject().put("notify", getSystemService(NotificationManager.class).areNotificationsEnabled()).put("listen", listen)
                        .put("exact", Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager.class).canScheduleExactAlarms())
                        .put("overlay", Settings.canDrawOverlays(app))
                        .put("battery", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
                        .put("bubble", BubbleService.isOn(app)).toString();
            } catch (JSONException e) { return "{}"; }
        }

        @JavascriptInterface public void askPerm(String k) { UI.post(() -> ask(k)); }

        @JavascriptInterface public void bubble(boolean on) { UI.post(() -> BubbleService.set(app, on)); }

        @JavascriptInterface public void closeMini() { UI.post(() -> { if (mini()) finish(); }); }

        @JavascriptInterface public void notifyLimit(String title, String text) {
            Alarms.channels(app);
            getSystemService(NotificationManager.class).notify("han-muc", title.hashCode(), Alarms.note(app, Alarms.RUNG, title, text, "limit", 5).build());
        }

        @JavascriptInterface public void saveFile(String name, String type, String text) {
            UI.post(() -> {
                saveText = text;
                pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name), 1);
            });
        }

        @JavascriptInterface public void pickFile() {
            UI.post(() -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2));
        }

        @JavascriptInterface public void setDark(boolean dark) {
            UI.post(() -> {
                if (web == null || mini()) return;
                Window w = getWindow();
                w.setStatusBarColor(dark ? 0xFF0D1420 : 0xFFEDF3FD);
                w.setNavigationBarColor(dark ? 0xFF182233 : 0xFFFFFFFF);
                w.getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            });
        }
    }

    private void pick(Intent i, int code) { try { startActivityForResult(i, code); } catch (ActivityNotFoundException e) { toast("Máy không có trình chọn file"); } }

    @SuppressLint("BatteryLife")
    private void ask(String k) {
        Uri self = Uri.parse("package:" + getPackageName());
        switch (k) {
            case "notify":
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        && (!Store.prefs(this).getBoolean("asked", false) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                    Store.prefs(this).edit().putBoolean("asked", true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 3);
                } else start(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                break;
            case "listen": start(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); break;
            case "exact":
                if (Build.VERSION.SDK_INT >= 31 && Build.VERSION.SDK_INT < 33) start(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self));
                else toast("Quyền này đã có sẵn");
                break;
            case "overlay": start(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self)); break;
            case "battery": start(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self)); break;
            default:
        }
    }
}
