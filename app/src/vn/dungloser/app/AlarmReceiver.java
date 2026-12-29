package vn.dungloser.app;

import android.app.NotificationManager;
import android.content.*;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = String.valueOf(i.getAction());
        if (a.equals("mute")) {
            int id = i.getIntExtra("id", 0);
            Store.mute(c, id);
            c.getSystemService(NotificationManager.class).cancel("hen", id);
            MainActivity.refresh();
        }
        if (a.equals("test")) { Alarms.testNow(c); return; }
        Alarms.run(c);
        Widgets.update(c);
        if (a.equals(Intent.ACTION_BOOT_COMPLETED) || a.equals(Intent.ACTION_MY_PACKAGE_REPLACED)) BubbleService.sync(c);
    }
}
