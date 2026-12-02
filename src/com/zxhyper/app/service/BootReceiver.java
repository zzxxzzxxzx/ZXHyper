package com.zxhyper.app.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;

/** Re-applies saved refresh-rate game overrides and starts Auto120Service after reboot. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            try {
                FpsApplier.apply120Hz(context, FpsApplier.syncInstalledGames(context));
                if (FpsApplier.isAutoEnabled(context)) {
                    Intent svc = new Intent(context, Auto120Service.class);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(svc);
                    } else {
                        context.startService(svc);
                    }
                }
            } catch (Throwable t) {
                Log.e(AppConfig.LOG_TAG, "Failed to restore service on boot", t);
            }
        }
    }
}
