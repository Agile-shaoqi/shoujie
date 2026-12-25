package com.shoujie.app;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: open the start-confirmation for a stopwatch focus. */
public class FocusTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        refresh();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (Db.get(this).activeSession() != null) {
            try {
                startActivityAndCollapse(new Intent(this, CountdownActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } catch (Exception ignored) {
            }
            return;
        }
        Intent i = new Intent(this, WidgetQuickStartActivity.class);
        i.putExtra(WidgetSupport.EXTRA_QUICK_MODE, WidgetSupport.QUICK_OPEN);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivityAndCollapse(i);
        } catch (Exception ignored) {
        }
    }

    private void refresh() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean active = Db.get(this).activeSession() != null;
        tile.setLabel(Lang.t(active ? "专注中" : "开始正计时"));
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_ram_white));
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
