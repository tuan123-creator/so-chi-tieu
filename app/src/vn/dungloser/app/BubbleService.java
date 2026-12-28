package vn.dungloser.app;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Icon trợ lý nổi: bấm 1 lần mở khung chat, bấm 2 lần ẩn hẳn, kéo để đổi chỗ. */
public class BubbleService extends Service {
    private static BubbleService live;
    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private FrameLayout view;

    static boolean isOn(Context c) { return Store.prefs(c).getBoolean("bubble", false) && Settings.canDrawOverlays(c); }

    static void set(Context c, boolean on) { Store.prefs(c).edit().putBoolean("bubble", on).apply(); sync(c); }

    static void sync(Context c) {
        Intent i = new Intent(c, BubbleService.class);
        if (!isOn(c)) { c.stopService(i); return; }
        try { c.startForegroundService(i); } catch (RuntimeException e) { /* Android không cho lúc này; mở app sẽ bật lại */ }
    }

    /** Ẩn tạm khi app đang mở để không che màn hình. */
    static void cover(boolean appOpen) { if (live != null && live.view != null) live.view.setVisibility(appOpen ? View.GONE : View.VISIBLE); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        Alarms.channels(this);
        Notification n = new Notification.Builder(this, "icon").setSmallIcon(R.drawable.ic_note).setContentTitle("Icon trợ lý đang bật")
                .setContentText("Bấm 2 lần vào icon để ẩn hẳn").setContentIntent(Alarms.open(this, "ai", 3)).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(7, n);
        if (!isOn(this)) { stopSelf(); return START_NOT_STICKY; }
        if (view == null) show();
        return START_STICKY;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void show() {
        wm = getSystemService(WindowManager.class);
        lp = new WindowManager.LayoutParams(dp(68), dp(68), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = Store.prefs(this).getInt("bx", getResources().getDisplayMetrics().widthPixels - dp(76));
        lp.y = Store.prefs(this).getInt("by", dp(260));
        view = new FrameLayout(this);
        view.setPadding(dp(4), dp(4), dp(4), dp(4));
        ImageView img = new ImageView(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xFFFFFFFF);
        bg.setStroke(dp(1), 0xFFD3E3FA);
        img.setBackground(bg);
        img.setPadding(dp(6), dp(6), dp(6), dp(6));
        img.setImageResource(R.drawable.bot);
        img.setContentDescription("Trợ lý");
        view.addView(img, new FrameLayout.LayoutParams(-1, -1));
        GestureDetector g = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            int x0, y0;
            @Override public boolean onDown(MotionEvent e) { x0 = lp.x; y0 = lp.y; return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (a == null) return false;
                lp.x = x0 + Math.round(b.getRawX() - a.getRawX());
                lp.y = y0 + Math.round(b.getRawY() - a.getRawY());
                wm.updateViewLayout(view, lp);
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                startActivity(new Intent(BubbleService.this, MiniActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                Toast.makeText(BubbleService.this, "Đã ẩn trợ lý. Vào app để bật lại", Toast.LENGTH_SHORT).show();
                set(BubbleService.this, false);
                return true;
            }
        });
        g.setIsLongpressEnabled(false);
        view.setOnTouchListener((v, e) -> {
            g.onTouchEvent(e);
            if (e.getAction() == MotionEvent.ACTION_UP && view != null) { // hút vào cạnh gần nhất
                int w = getResources().getDisplayMetrics().widthPixels, hh = getResources().getDisplayMetrics().heightPixels;
                lp.x = lp.x + dp(34) < w / 2 ? 0 : w - dp(68);
                lp.y = Math.max(0, Math.min(lp.y, hh - dp(68)));
                wm.updateViewLayout(view, lp);
                Store.prefs(this).edit().putInt("bx", lp.x).putInt("by", lp.y).apply();
            }
            return true;
        });
        try { wm.addView(view, lp); } catch (RuntimeException e) { view = null; stopSelf(); return; }
        live = this;
        if (MainActivity.isOpen()) view.setVisibility(View.GONE);
        h.postDelayed(new Runnable() { // cử động nhẹ vài giây một lần, nghỉ khi tắt màn hình
            @Override public void run() {
                if (view == null) return;
                if (view.getVisibility() == View.VISIBLE && getSystemService(PowerManager.class).isInteractive())
                    img.animate().rotation(-9).translationY(-dp(3)).setDuration(220).withEndAction(() ->
                            img.animate().rotation(7).setDuration(260).withEndAction(() ->
                                    img.animate().rotation(0).translationY(0).setDuration(220).start()).start()).start();
                h.postDelayed(this, 4000);
            }
        }, 1500);
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (view != null) wm.removeView(view);
        view = null;
        if (live == this) live = null;
        super.onDestroy();
    }
}
