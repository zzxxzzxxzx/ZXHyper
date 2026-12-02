package com.zxhyper.app.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.ui.ZXHyperWidget;
import java.util.Set;

/** Keeps managed games synchronized when packages are installed or uninstalled. */
public class PackageReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        try {
            String action = intent.getAction();
            boolean replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false);
            if (Intent.ACTION_PACKAGE_ADDED.equals(action)) {
                Set<String> pkgs = FpsApplier.syncInstalledGames(context);
                FpsApplier.apply120Hz(context, pkgs);
                ZXHyperWidget.updateAll(context);
                ZXHyperTileService.requestTileSync(context);
            } else if ((Intent.ACTION_PACKAGE_REMOVED.equals(action)
                    || Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(action)) && !replacing) {
                String pkg = intent.getData() != null ? intent.getData().getSchemeSpecificPart() : null;
                if (pkg != null && !pkg.isEmpty()) {
                    FpsApplier.onPackageRemoved(context, pkg);
                    ZXHyperWidget.updateAll(context);
                    ZXHyperTileService.requestTileSync(context);
                }
            }
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "PackageReceiver error", t);
        }
    }
}
