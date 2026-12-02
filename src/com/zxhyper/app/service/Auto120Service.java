package com.zxhyper.app.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.ui.MainActivity;
import java.util.Set;

/** Lightweight background foreground-service that keeps PowerKeeper's refresh-rate overrides active. */
public class Auto120Service extends Service {
    private static final long REFRESH_INTERVAL_MS = 15000L;
    private static volatile boolean running = false;

    public static boolean isRunning() {
        return running;
    }

    private Handler handler;
    private PowerManager powerManager;
    private BroadcastReceiver screenReceiver;

    private final Runnable periodicApply = new Runnable() {
        @Override
        public void run() {
            try {
                FpsApplier.markServiceAlive(Auto120Service.this);
                if (powerManager == null || powerManager.isInteractive()) {
                    applyInBackground(FpsApplier.loadPackages(Auto120Service.this));
                }
            } catch (Throwable t) {
                Log.e(AppConfig.LOG_TAG, "Error in periodic apply", t);
            }
            if (handler != null && running) {
                handler.postDelayed(this, REFRESH_INTERVAL_MS);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        handler = new Handler(Looper.getMainLooper());
        powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        try {
            createChannel();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(AppConfig.NOTIFICATION_ID, buildNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(AppConfig.NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to start foreground notification", t);
        }

        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent != null && Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    FpsApplier.markServiceAlive(context);
                    applyInBackground(FpsApplier.loadPackages(context));
                }
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                registerReceiver(screenReceiver, new IntentFilter(Intent.ACTION_SCREEN_ON), Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(screenReceiver, new IntentFilter(Intent.ACTION_SCREEN_ON));
            }
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to register screen receiver", t);
        }
        handler.post(periodicApply);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            applyInBackground(FpsApplier.syncInstalledGames(this));
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.notify(AppConfig.NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed onStartCommand update", t);
        }
        return START_STICKY;
    }

    private void applyInBackground(Set<String> packages) {
        try {
            FpsApplier.ApplyResult result = FpsApplier.apply120Hz(this, packages);
            if (result.powerKeeperFound && result.count > 0) FpsApplier.markServiceSent(this);
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to apply in background", t);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (handler != null) {
            handler.removeCallbacks(periodicApply);
        }
        if (screenReceiver != null) {
            try {
                unregisterReceiver(screenReceiver);
            } catch (Throwable ignored) {
            }
            screenReceiver = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                AppConfig.NOTIFICATION_CHANNEL_ID,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);
        int fps = FpsApplier.getEffectiveTargetFps(this);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, AppConfig.NOTIFICATION_CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        return builder
            .setContentTitle(getString(R.string.notif_title, fps))
            .setContentText(getString(R.string.notif_text, fps))
            .setSmallIcon(R.drawable.ic_tile)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
    }
}
