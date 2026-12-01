package com.zxhyper.app.core;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.config.AppPreferences;
import com.zxhyper.app.xiaomi.XiaomiSystem;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Core refresh-rate override orchestrator and display capability engine. */
public final class FpsApplier {
    private static final Object PING_LOCK = new Object();
    private static final Map<String, SentRequest> lastRequests = new HashMap<>();
    private static final long PING_INTERVAL_MS = 12L * 60L * 60L * 1000L;
    private static final int[] STANDARD_RATES = {60, 90, 120, 144, 165, 185};

    public static final int[] SUPPORTED_FPS = {60, 90, 120, 144};

    private FpsApplier() {}

    public static Set<String> loadPackages(Context ctx) {
        return AppPreferences.loadPackages(ctx);
    }

    public static void savePackages(Context ctx, Set<String> pkgs) {
        AppPreferences.savePackages(ctx, pkgs);
    }

    public static Set<String> loadIgnoredPackages(Context ctx) {
        return AppPreferences.loadIgnoredPackages(ctx);
    }

    public static void setPackageIgnored(Context ctx, String pkg, boolean ignored) {
        AppPreferences.setPackageIgnored(ctx, pkg, ignored);
    }

    public static boolean isAutoEnabled(Context ctx) {
        return AppPreferences.isAutoEnabled(ctx);
    }

    public static void setAutoEnabled(Context ctx, boolean enabled) {
        AppPreferences.setAutoEnabled(ctx, enabled);
    }

    public static boolean isAutoAddGamesEnabled(Context ctx) {
        return AppPreferences.isAutoAddGamesEnabled(ctx);
    }

    public static void setAutoAddGamesEnabled(Context ctx, boolean enabled) {
        AppPreferences.setAutoAddGamesEnabled(ctx, enabled);
    }

    public static int[] detectSupportedFps(Context ctx) {
        TreeSet<Integer> rates = new TreeSet<>();
        try {
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm != null ? dm.getDisplay(Display.DEFAULT_DISPLAY) : null;
            if (d != null) {
                for (Display.Mode m : d.getSupportedModes()) {
                    int r = Math.round(m.getRefreshRate());
                    if (r >= 60) {
                        rates.add(r);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (rates.isEmpty()) {
            return new int[]{60, 90, 120};
        }
        int[] out = new int[rates.size()];
        int i = 0;
        for (int r : rates) {
            out[i++] = r;
        }
        return out;
    }

    /** Rates for the selector: standard rates this screen supports (60/90/120, plus 144/165/185 if available). */
    public static int[] selectableRates(Context ctx) {
        int[] supported = detectSupportedFps(ctx);
        List<Integer> out = new ArrayList<>();
        for (int r : STANDARD_RATES) {
            for (int s : supported) {
                if (Math.abs(s - r) <= 1) {
                    out.add(r);
                    break;
                }
            }
        }
        if (out.isEmpty()) {
            for (int s : supported) out.add(s);
        }
        int[] arr = new int[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    public static int getEffectiveTargetFps(Context ctx) {
        return effectiveRate(ctx, getTargetFps(ctx));
    }

    private static int effectiveRate(Context ctx, int target) {
        return isRateLocked(ctx, target) ? 60 : target;
    }

    public static boolean isRateLocked(Context ctx, int rate) {
        return rate > 60 && isSystemRefreshTooLow(ctx);
    }

    public static int getMaxSupportedFps(Context ctx) {
        int[] supported = detectSupportedFps(ctx);
        return supported[supported.length - 1];
    }

    public static String getDeviceName(Context ctx) {
        return XiaomiSystem.getDeviceName(ctx);
    }

    public static String getDeviceSummary(Context ctx) {
        String name = getDeviceName(ctx);
        return name + " (" + Build.DEVICE + ") \u2022 Android " + Build.VERSION.RELEASE
            + " \u2022 Max " + getMaxSupportedFps(ctx) + "Hz";
    }

    public static int getTargetFps(Context ctx) {
        int saved = AppPreferences.getSavedTargetFps(ctx);
        if (saved > 0) {
            return saved;
        }
        return getMaxSupportedFps(ctx);
    }

    public static void setTargetFps(Context ctx, int fps) {
        AppPreferences.setTargetFps(ctx, fps);
    }

    public static boolean isGameApp(ApplicationInfo ai) {
        return (ai.category == ApplicationInfo.CATEGORY_GAME)
            || ((ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0);
    }

    /** Auto-adds all installed games (unless manually unchecked by user) when enabled. */
    public static Set<String> syncInstalledGames(Context ctx) {
        Set<String> pkgs = loadPackages(ctx);
        if (!isAutoAddGamesEnabled(ctx)) {
            return pkgs;
        }
        Set<String> ignored = loadIgnoredPackages(ctx);
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        boolean changed = false;
        String selfPkg = ctx.getPackageName();
        for (ApplicationInfo ai : apps) {
            if (selfPkg.equals(ai.packageName)) continue;
            if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            if (isGameApp(ai) && !ignored.contains(ai.packageName)) {
                if (pkgs.add(ai.packageName)) {
                    changed = true;
                }
            }
        }
        if (changed) {
            savePackages(ctx, pkgs);
        }
        return pkgs;
    }

    /** Removes any stored packages that are no longer installed on the device. */
    public static boolean pruneUninstalledPackages(Context ctx) {
        Set<String> pkgs = loadPackages(ctx);
        if (pkgs.isEmpty()) return false;
        PackageManager pm = ctx.getPackageManager();
        List<String> dead = new ArrayList<>();
        for (String pkg : pkgs) {
            String trimmed = pkg != null ? pkg.trim() : "";
            if (trimmed.isEmpty()) {
                dead.add(pkg);
                continue;
            }
            try {
                pm.getApplicationInfo(trimmed, 0);
            } catch (PackageManager.NameNotFoundException e) {
                dead.add(pkg);
            }
        }
        if (dead.isEmpty()) return false;
        for (String d : dead) {
            pkgs.remove(d);
            if (d != null && !d.trim().isEmpty()) {
                setGameFps(ctx, d.trim(), 0);
                setPackageIgnored(ctx, d.trim(), false);
            }
        }
        savePackages(ctx, pkgs);
        return true;
    }

    /** Cleans up managed, ignored, and per-game FPS entries when a package is uninstalled. */
    public static void onPackageRemoved(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        String trimmed = pkg.trim();
        Set<String> pkgs = loadPackages(ctx);
        if (pkgs.remove(trimmed)) {
            savePackages(ctx, pkgs);
        }
        setPackageIgnored(ctx, trimmed, false);
        setGameFps(ctx, trimmed, 0);
        lastRequests.remove(trimmed);
    }

    public static final class ApplyResult {
        public final int count;
        public final int fps;
        public final boolean powerKeeperFound;
        public final List<String> packages;

        ApplyResult(int count, int fps, boolean powerKeeperFound, List<String> packages) {
            this.count = count;
            this.fps = fps;
            this.powerKeeperFound = powerKeeperFound;
            this.packages = packages;
        }
    }

    public static final class SentRequest {
        public final int rate;
        public final long sentAt;

        SentRequest(int rate) {
            this.rate = rate;
            this.sentAt = SystemClock.elapsedRealtime();
        }
    }

    public static SentRequest lastRequest(String pkg) {
        return lastRequests.get(pkg);
    }

    public static boolean isPowerKeeperInstalled(Context ctx) {
        return XiaomiSystem.isPowerKeeperInstalled(ctx);
    }

    public static ApplyResult apply120Hz(Context ctx, Set<String> pkgs) {
        return applyTargetFps(ctx, pkgs, getEffectiveTargetFps(ctx));
    }

    public static ApplyResult applyTargetFps(Context ctx, Set<String> pkgs, int fps) {
        boolean pkFound = isPowerKeeperInstalled(ctx);
        List<String> sent = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : pkgs) {
            String trimmed = pkg.trim();
            if (trimmed.isEmpty()) continue;
            try {
                pm.getApplicationInfo(trimmed, 0);
            } catch (PackageManager.NameNotFoundException notInstalled) {
                continue;
            }
            int own = getGameFps(ctx, trimmed);
            int rate = trimmed.equals(ctx.getPackageName())
                ? fps
                : effectiveRate(ctx, own > 0 ? own : fps);
            XiaomiSystem.sendOverrideBroadcast(ctx, trimmed, rate);
            if (pkFound) {
                lastRequests.put(trimmed, new SentRequest(rate));
            }
            sent.add(trimmed);
        }
        Log.i(AppConfig.LOG_TAG, "applyTargetFps: fps=" + fps + " sent=" + sent.size()
            + " powerKeeperFound=" + pkFound + " pkgs=" + sent);
        return new ApplyResult(sent.size(), fps, pkFound, sent);
    }

    // ---------------------------------------------------------------- per-game rate

    public static int getGameFps(Context ctx, String pkg) {
        return AppPreferences.getGameFps(ctx, pkg);
    }

    public static int getEffectiveGameFps(Context ctx, String pkg) {
        int own = getGameFps(ctx, pkg);
        return own > 0 ? effectiveRate(ctx, own) : getEffectiveTargetFps(ctx);
    }

    public static void setGameFps(Context ctx, String pkg, int fps) {
        AppPreferences.setGameFps(ctx, pkg, fps);
    }

    // ---------------------------------------------------------------- health

    public static void markServiceAlive(Context ctx) {
        AppPreferences.markServiceAlive(ctx);
    }

    public static long lastServiceBeat(Context ctx) {
        return AppPreferences.lastServiceBeat(ctx);
    }

    public static void markServiceSent(Context ctx) {
        AppPreferences.markServiceSent(ctx);
    }

    public static String backgroundReport(Context ctx) {
        long now = System.currentTimeMillis();
        return "- Background override: " + (isAutoEnabled(ctx) ? "on" : "off")
            + "\n- Last service heartbeat: " + reportAge(now, lastServiceBeat(ctx))
            + "\n- Last background request sent: " + reportAge(now, AppPreferences.lastServiceSent(ctx)) + "\n";
    }

    private static String reportAge(long now, long timestamp) {
        return timestamp > 0 && timestamp <= now ? (now - timestamp) / 1000 + " seconds ago" : "unavailable";
    }

    public static boolean isUpdateFromOlder(Context ctx) {
        return AppPreferences.isUpdateFromOlder(ctx);
    }

    public static boolean isOnboarded(Context ctx) {
        return AppPreferences.isOnboarded(ctx);
    }

    public static void setOnboarded(Context ctx) {
        AppPreferences.setOnboarded(ctx);
    }

    // ---------------------------------------------------------------- system refresh-rate setting

    public static int getSystemRefreshSetting(Context ctx) {
        return XiaomiSystem.getSystemRefreshSetting(ctx);
    }

    public static boolean isSystemRefreshTooLow(Context ctx) {
        return XiaomiSystem.isSystemRefreshTooLow(ctx, getMaxSupportedFps(ctx));
    }

    // ---------------------------------------------------------------- device / ROM info

    public static String romRegion() {
        return XiaomiSystem.romRegion();
    }

    public static String romVersion() {
        return XiaomiSystem.romVersion();
    }

    /** Multi-line device block used in compatibility reports. */
    public static String deviceReport(Context ctx) {
        return "Device: " + getDeviceName(ctx) + " (" + Build.MODEL + ", " + Build.DEVICE + ")\n"
            + "ROM: " + romVersion() + " | Region: " + romRegion() + "\n"
            + "Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
            + "Panel max: " + getMaxSupportedFps(ctx) + "Hz | Target: " + getTargetFps(ctx) + "Hz"
            + " | Phone refresh setting: " + (getSystemRefreshSetting(ctx) > 0 ? getSystemRefreshSetting(ctx) + "Hz" : "unknown") + "\n"
            + "PowerKeeper: " + (isPowerKeeperInstalled(ctx) ? "found" : "missing")
            + " | " + AppConfig.APP_NAME + " v" + appVersion(ctx);
    }

    public static boolean isUsageSharingEnabled(Context ctx) {
        return AppPreferences.isUsageSharingEnabled(ctx);
    }

    public static void setUsageSharingEnabled(Context ctx, boolean enabled) {
        AppPreferences.setUsageSharingEnabled(ctx, enabled);
        if (enabled) pingActiveUser(ctx);
    }

    /** Sends an opt-in ping at most once per 12 hours when a ZXHyper endpoint is configured. */
    public static void pingActiveUser(Context ctx) {
        if (AppConfig.USAGE_PING_URL == null || AppConfig.USAGE_PING_URL.isEmpty()) return;
        if (!isUsageSharingEnabled(ctx)) return;
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            synchronized (PING_LOCK) {
                sendUsagePing(app);
            }
        }, AppConfig.APP_NAME + " usage").start();
    }

    private static void sendUsagePing(Context ctx) {
        if (AppConfig.USAGE_PING_URL == null || AppConfig.USAGE_PING_URL.isEmpty()) return;
        if (!isUsageSharingEnabled(ctx)) return;
        long now = System.currentTimeMillis();
        if (now - AppPreferences.getLastPingMs(ctx) < PING_INTERVAL_MS) {
            return;
        }
        String id = AppPreferences.getOrCreateAnonId(ctx);
        HttpURLConnection conn = null;
        try {
            URL url = new URL(AppConfig.USAGE_PING_URL + "?id=" + id + "&v=" + appVersion(ctx));
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestMethod("GET");
            if (isUsageSharingEnabled(ctx) && conn.getResponseCode() == 200) {
                AppPreferences.markPingSent(ctx);
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static String appVersion(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
