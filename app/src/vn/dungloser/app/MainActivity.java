package vn.dungloser.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.speech.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.json.*;

public class MainActivity extends Activity {
    private static MainActivity front; // màn hình đang mở, chỉ đụng tới trên luồng chính
    private static final String GOOGLE = "com.google.android.googlequicksearchbox";
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newFixedThreadPool(4);
    private WebView web;
    private boolean ready;
    private String page, restore, saveText, voice;
    private SpeechRecognizer ear;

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
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false); // app có nền tối riêng, không để máy ép tối thêm
        else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(WebSettings.FORCE_DARK_OFF);
        if (Build.VERSION.SDK_INT >= 29) web.setForceDarkAllowed(false);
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
        // Android 13 trở lên: chưa cho phép thì mọi lịch hẹn đều im. Hỏi ngay lần mở đầu tiên
        if (!mini() && Build.VERSION.SDK_INT >= 33 && !Store.prefs(this).getBoolean("asked", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ask("notify");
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
        if (voice != null) { js("onVoice(" + JSONObject.quote(voice) + ")"); voice = null; }
        go();
        if (!mini()) BubbleService.sync(this);
        BubbleService.cover(true);
        Context app = getApplicationContext();
        try { net.execute(() -> BankListener.wake(app)); } catch (RejectedExecutionException e) { /* đang đóng app */ }
    }

    @Override protected void onPause() {
        deaf(); // rời app là tắt mic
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
        if (code == 4) { // giọng nói, gửi vào trang sau onResume
            java.util.ArrayList<String> r = result == RESULT_OK && d != null ? d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS) : null;
            if (r != null && !r.isEmpty()) voice = r.get(0);
            return;
        }
        if (result != RESULT_OK || d == null || d.getData() == null) return;
        try {
            if (code == 1 && saveText != null) {
                try (OutputStream o = getContentResolver().openOutputStream(d.getData(), "wt")) { o.write(saveText.getBytes(StandardCharsets.UTF_8)); }
                toast("Đã lưu file");
            } else if (code == 2) {
                try (InputStream in = getContentResolver().openInputStream(d.getData())) { restore = new String(News.read(in, 20 << 20), StandardCharsets.UTF_8); }
            }
        } catch (IOException | RuntimeException e) { toast(code == 1 ? "Không lưu được file" : "Không đọc được file"); }
        saveText = null;
    }

    /** Các hàm trang web gọi được. Chỉ trang nằm trong APK mới chạy ở đây. */
    private final class Bridge {
        private final Context app = getApplicationContext();

        @JavascriptInterface public String load() { return Store.state(app); }

        @JavascriptInterface public void save(String state, String schedule) {
            Alarms.run(app); // báo nốt mốc vừa tới trước khi lịch bị thay
            if (!Store.save(app, state, schedule)) UI.post(() -> toast("Không lưu được dữ liệu. Kiểm tra bộ nhớ máy"));
            Alarms.run(app);
            Widgets.update(app);
        }

        @JavascriptInterface public String takeInbox() { return Store.take(app); }

        @JavascriptInterface public void fetchNews(String url, int r) { fetch("onNews", r, () -> News.feed(url)); }

        @JavascriptInterface public void fetchPic(String url, int r) { fetch("onPic", r, () -> News.image(url)); }

        /** Key Gemini nằm riêng, không vào file sao lưu và trang web không đọc lại được. */
        @JavascriptInterface public void setKey(String k) { Store.prefs(app).edit().putString("gemini", k).commit(); }

        @JavascriptInterface public boolean hasKey() { return !Store.prefs(app).getString("gemini", "").isEmpty(); }

        @JavascriptInterface public void ai(String body, int r) { fetch("onAi", r, () -> News.gemini(Store.prefs(app).getString("gemini", ""), body)); }

        private void fetch(String fn, int r, Callable<String> job) {
            try {
                net.execute(() -> {
                    String x = null;
                    try { x = job.call(); } catch (Exception e) { /* trang tự hiện "không tải được" hoặc biểu tượng thay ảnh */ }
                    String arg = x == null ? "null" : JSONObject.quote(x);
                    UI.post(() -> js(fn + "(" + r + "," + arg + ")"));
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
                NotificationManager nm = getSystemService(NotificationManager.class);
                NotificationChannel ch = nm.getNotificationChannel(Alarms.RUNG);
                return new JSONObject().put("notify", nm.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE)).put("listen", listen)
                        .put("live", BankListener.live != null).put("dnd", nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL)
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
            Alarms.vibrate(app, false);
        }

        @JavascriptInterface public void saveFile(String name, String type, String text) {
            UI.post(() -> {
                saveText = text;
                pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name), 1);
            });
        }

        /** Mở khung nghe có sẵn của điện thoại (thường là Google), chỉ nghe khi người dùng bấm mic. */
        @JavascriptInterface public void listen() {
            UI.post(() -> {
                if (ear != null) { deaf(); toast("Đã tắt mic"); return; }
                try {
                    startActivityForResult(new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Ngài cần gì?"), 4);
                } catch (ActivityNotFoundException | SecurityException e) { hear(); }
            });
        }

        @JavascriptInterface public void pickFile() {
            UI.post(() -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2));
        }

        @JavascriptInterface public void widget(String j) {
            String pic;
            try { pic = new JSONObject(j).optString("pic"); } catch (JSONException e) { return; }
            Store.saveNews(app, j);
            Widgets.update(app);
            try { net.execute(() -> Widgets.loadPic(app, pic)); } catch (RejectedExecutionException e) { /* đang đóng app */ }
        }

        @JavascriptInterface public void pin(boolean week) {
            UI.post(() -> { if (!Widgets.pin(app, week)) toast("Máy không cho đặt từ trong app. Nhấn giữ màn hình chính, chọn Widget, tìm Đừng Loser"); });
        }

        @JavascriptInterface public void testAlarm() { Alarms.test(app); }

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

    private void deaf() {
        if (ear == null) return;
        ear.destroy();
        ear = null;
    }

    /** Máy không có khung nghe sẵn thì nghe thẳng trong app, qua dịch vụ nhận giọng nào đang có trên máy. */
    private void hear() {
        ComponentName svc = null;
        int best = 0;
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0)) {
            String p = r.serviceInfo.packageName;
            int score = p.equals(GOOGLE) ? 3 : p.startsWith("com.google.") ? 2 : 1;
            if (score > best) { best = score; svc = new ComponentName(p, r.serviceInfo.name); }
        }
        if (svc == null) { noVoice(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 5);
            return;
        }
        deaf();
        ear = SpeechRecognizer.createSpeechRecognizer(this, svc);
        ear.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { toast("Tôi đang nghe, ngài nói đi"); }
            @Override public void onResults(Bundle b) {
                java.util.ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                deaf();
                js("onVoice(" + JSONObject.quote(r == null || r.isEmpty() ? "" : r.get(0)) + ")");
            }
            @Override public void onError(int e) {
                if (ear == null) return;
                deaf();
                if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) js("onVoice('')");
                else if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) toast("Nhận giọng nói cần mạng. Ngài kiểm tra mạng rồi thử lại");
                else if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) toast("Bộ nhận giọng nói của máy chưa được cấp quyền mic");
                else if (e == 12 || e == 13) toast("Bộ nhận giọng nói của máy chưa có tiếng Việt");
                else toast("Bộ nhận giọng nói của máy báo lỗi " + e);
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) { }
            @Override public void onEvent(int t, Bundle b) { }
        });
        ear.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN"));
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) {
        if (code != 5) return;
        if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) UI.postDelayed(() -> { if (front == this) hear(); }, 300);
        else toast("Chưa có quyền mic. Bật ở Cài đặt máy, Ứng dụng, Đừng Loser, Quyền");
    }

    /** Không có dịch vụ nghe nào: chỉ đúng chỗ bật hoặc cài ứng dụng Google. */
    private void noVoice() {
        boolean has;
        try { getPackageManager().getApplicationInfo(GOOGLE, 0); has = true; } catch (PackageManager.NameNotFoundException e) { has = false; }
        Intent i = has ? new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + GOOGLE)) : new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + GOOGLE));
        new AlertDialog.Builder(this).setTitle("Máy chưa nghe được giọng nói")
                .setMessage(has ? "Ứng dụng Google có trên máy nhưng đang bị tắt. Mở ra và bấm Bật, rồi thử lại." : "Cần ứng dụng Google của chính Google để nhận tiếng Việt. Cài xong thì thử lại. Hoặc chạm ô nhập rồi dùng mic trên bàn phím.")
                .setPositiveButton(has ? "Mở để bật" : "Mở CH Play", (d, w) -> start(i)).setNegativeButton("Để sau", null).show();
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
            case "auto": autoStart(self); break;
            default:
        }
    }

    /** Trang "Tự khởi chạy" của từng hãng. Máy không có trang này thì mở trang thông tin app. */
    private void autoStart(Uri self) {
        String[][] pages = {{"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"}};
        for (String[] p : pages) {
            try { startActivity(new Intent().setComponent(new ComponentName(p[0], p[1]))); return; }
            catch (ActivityNotFoundException | SecurityException e) { /* hãng khác */ }
        }
        start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self));
    }
}
