package vn.dungloser.app;

import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.*;

/** Nút trong bảng cài đặt nhanh: phím tắt gọi hoặc ẩn icon trợ lý. */
public class BubbleTile extends TileService {
    @Override public void onStartListening() { paint(); }

    @Override public void onClick() {
        if (!Settings.canDrawOverlays(this)) {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(Alarms.open(this, "ai", 4));
            else startActivityAndCollapse(new Intent(this, MainActivity.class).putExtra("page", "ai").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        BubbleService.set(this, !BubbleService.isOn(this));
        paint();
    }

    private void paint() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(BubbleService.isOn(this) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
