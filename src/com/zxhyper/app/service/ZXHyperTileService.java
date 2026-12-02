package com.zxhyper.app.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.util.Log;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.ui.ZXHyperWidget;
import java.util.Set;

/** Quick Settings tile to toggle ZXHyper background override and show target FPS. */
public class ZXHyperTileService extends TileService {

    public static void requestTileSync(Context ctx) {
        try {
            TileService.requestListeningState(
                ctx, new ComponentName(ctx, ZXHyperTileService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        try {
            boolean next = !FpsApplier.isAutoEnabled(this);
            FpsApplier.setAutoEnabled(this, next);
            Intent svc = new Intent(this, Auto120Service.class);
            if (next) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
                FpsApplier.apply120Hz(this, FpsApplier.syncInstalledGames(this));
            } else {
                stopService(svc);
            }
            ZXHyperWidget.updateAll(this);
            updateTile();
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to toggle service from tile", t);
        }
    }

    private void updateTile() {
        try {
            Tile tile = getQsTile();
            if (tile == null) return;
            boolean active = FpsApplier.isAutoEnabled(this);
            int fps = FpsApplier.getTargetFps(this);
            Set<String> pkgs = FpsApplier.loadPackages(this);
            tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel(getString(R.string.app_name));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(active ? getString(R.string.tile_sub, fps, pkgs.size()) : getString(R.string.tile_off));
            }
            tile.updateTile();
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to update QS tile", t);
        }
    }
}
