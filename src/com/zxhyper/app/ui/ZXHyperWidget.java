package com.zxhyper.app.ui;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.service.Auto120Service;
import com.zxhyper.app.service.ZXHyperTileService;
import com.zxhyper.app.util.UiHelper;
import com.zxhyper.app.xiaomi.XiaomiSystem;

/** Home-screen widget: target rate, on/off and a one-tap switch to the next rate. */
public class ZXHyperWidget extends AppWidgetProvider {

    /** Redraws every placed widget. Safe to call from anywhere state changes. */
    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            if (mgr == null) return;
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, ZXHyperWidget.class));
            if (ids == null || ids.length == 0) return;
            mgr.updateAppWidget(ids, build(ctx));
        } catch (Throwable ignored) {
        }
    }

    /** Asks the launcher to place the widget (shows the system preview dialog). */
    public static boolean requestPin(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        if (!mgr.isRequestPinAppWidgetSupported()) return false;
        return mgr.requestPinAppWidget(new ComponentName(ctx, ZXHyperWidget.class), null, null);
    }

    public static boolean isMiuiShortcutAllowed(Context ctx) {
        return XiaomiSystem.isMiuiShortcutAllowed(ctx);
    }

    public static void openMiuiPermissions(Activity act) {
        XiaomiSystem.openMiuiPermissions(act, () -> UiHelper.openAppInfo(act));
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        mgr.updateAppWidget(ids, build(ctx));
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (intent == null) return;
        String action = intent.getAction();
        try {
            if (AppConfig.ACTION_WIDGET_TOGGLE.equals(action)) {
                boolean next = !FpsApplier.isAutoEnabled(ctx);
                FpsApplier.setAutoEnabled(ctx, next);
                Intent svc = new Intent(ctx, Auto120Service.class);
                if (next) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        ctx.startForegroundService(svc);
                    } else {
                        ctx.startService(svc);
                    }
                    FpsApplier.apply120Hz(ctx, FpsApplier.syncInstalledGames(ctx));
                } else {
                    ctx.stopService(svc);
                }
            } else if (AppConfig.ACTION_WIDGET_NEXT_RATE.equals(action)) {
                FpsApplier.setTargetFps(ctx, nextRate(ctx));
                FpsApplier.apply120Hz(ctx, FpsApplier.loadPackages(ctx));
                if (FpsApplier.isAutoEnabled(ctx)) {
                    Intent svc = new Intent(ctx, Auto120Service.class);
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        ctx.startForegroundService(svc);
                    } else {
                        ctx.startService(svc);
                    }
                }
            } else {
                return;
            }
            ZXHyperTileService.requestTileSync(ctx);
            updateAll(ctx);
        } catch (Throwable t) {
            android.util.Log.e(AppConfig.LOG_TAG, "Widget action failed", t);
        }
    }

    private static int nextRate(Context ctx) {
        int[] rates = FpsApplier.detectSupportedFps(ctx);
        int cur = FpsApplier.getTargetFps(ctx);
        for (int r : rates) if (r > cur) return r;
        return rates[0];
    }

    private static RemoteViews build(Context ctx) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_zxhyper);
        boolean on = FpsApplier.isAutoEnabled(ctx);
        int fps = FpsApplier.getTargetFps(ctx);
        int apps = FpsApplier.loadPackages(ctx).size();

        v.setTextViewText(R.id.widget_hz, String.valueOf(fps));
        v.setTextViewText(R.id.widget_status, "\u25CF " + ctx.getString(on ? R.string.widget_status_on : R.string.widget_status_off));
        v.setTextColor(R.id.widget_status, on ? UiHelper.COL_TEAL : UiHelper.COL_DIM);
        v.setTextViewText(R.id.widget_apps, ctx.getResources().getQuantityString(R.plurals.apps_count, apps, apps));
        v.setTextViewText(R.id.widget_toggle, ctx.getString(on ? R.string.widget_turn_off : R.string.widget_turn_on));
        v.setTextViewText(R.id.widget_rate, "\u2192 " + nextRate(ctx) + "Hz");

        v.setOnClickPendingIntent(R.id.widget_toggle, broadcast(ctx, AppConfig.ACTION_WIDGET_TOGGLE, 1));
        v.setOnClickPendingIntent(R.id.widget_rate, broadcast(ctx, AppConfig.ACTION_WIDGET_NEXT_RATE, 2));
        v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(ctx, 3,
            new Intent(ctx, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }

    private static PendingIntent broadcast(Context ctx, String action, int code) {
        Intent i = new Intent(ctx, ZXHyperWidget.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
