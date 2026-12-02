package com.zxhyper.app.config;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Centralized SharedPreferences storage for ZXHyper settings, game overrides, and caches. */
public final class AppPreferences {
    public static final String[] DEFAULT_PACKAGES = {
        "com.mobile.legends",
        "com.roblox.client",
        "com.mojang.minecraftpe"
    };

    private static final String KEY_PACKAGES = "packages";
    private static final String KEY_IGNORED = "ignored_games";
    private static final String KEY_AUTO_ENABLED = "auto_enabled";
    private static final String KEY_AUTO_ADD_GAMES = "auto_add_games";
    private static final String KEY_TARGET_FPS = "target_fps";
    private static final String KEY_SHARE_USAGE = "share_usage";
    private static final String KEY_ANON_ID = "anon_id";
    private static final String KEY_LAST_PING = "last_ping_ms";
    private static final String KEY_GAME_FPS_PREFIX = "game_fps_";
    private static final String KEY_SERVICE_BEAT = "service_heartbeat_ms";
    private static final String KEY_SERVICE_SENT = "service_last_sent_ms";
    private static final String KEY_ONBOARDED = "onboarded_v1";

    private static final String KEY_GAMES_LAST_FETCH = "games_last_fetch_ms";
    private static final String KEY_FAQ_LAST_FETCH = "faq_last_fetch_ms";

    private static final String K_UPD_LAST = "upd_last_check_ms";
    private static final String K_UPD_LATEST = "upd_latest";
    private static final String K_UPD_URL = "upd_url";
    private static final String K_UPD_NOTES = "upd_notes";
    private static final String K_UPD_PROMPTED = "upd_prompted";
    private static final String K_UPD_SNOOZE = "upd_snooze_until";

    public static final int ACCENT_CYAN = 0;
    public static final int ACCENT_BLUE = 1;
    public static final int ACCENT_PURPLE = 2;
    public static final int ACCENT_EMERALD = 3;
    private static final String KEY_THEME_ACCENT = "theme_accent";

    private AppPreferences() {}

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(AppConfig.PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getAccentTheme(Context ctx) {
        return prefs(ctx).getInt(KEY_THEME_ACCENT, ACCENT_CYAN);
    }

    public static void setAccentTheme(Context ctx, int theme) {
        prefs(ctx).edit().putInt(KEY_THEME_ACCENT, theme).apply();
    }

    public static Set<String> loadPackages(Context ctx) {
        Set<String> saved = prefs(ctx).getStringSet(KEY_PACKAGES, null);
        if (saved == null) {
            return new LinkedHashSet<>(Arrays.asList(DEFAULT_PACKAGES));
        }
        return new LinkedHashSet<>(saved);
    }

    public static void savePackages(Context ctx, Set<String> pkgs) {
        prefs(ctx).edit().putStringSet(KEY_PACKAGES, new LinkedHashSet<>(pkgs)).apply();
    }

    public static Set<String> loadIgnoredPackages(Context ctx) {
        Set<String> ignored = prefs(ctx).getStringSet(KEY_IGNORED, null);
        return ignored == null ? new LinkedHashSet<>() : new LinkedHashSet<>(ignored);
    }

    public static void setPackageIgnored(Context ctx, String pkg, boolean ignored) {
        Set<String> set = loadIgnoredPackages(ctx);
        if (ignored) {
            set.add(pkg);
        } else {
            set.remove(pkg);
        }
        prefs(ctx).edit().putStringSet(KEY_IGNORED, set).apply();
    }

    public static boolean isAutoEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_ENABLED, true);
    }

    public static void setAutoEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_ENABLED, enabled).apply();
    }

    public static boolean isAutoAddGamesEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_ADD_GAMES, true);
    }

    public static void setAutoAddGamesEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_ADD_GAMES, enabled).apply();
    }

    public static int getSavedTargetFps(Context ctx) {
        return prefs(ctx).getInt(KEY_TARGET_FPS, -1);
    }

    public static void setTargetFps(Context ctx, int fps) {
        prefs(ctx).edit().putInt(KEY_TARGET_FPS, fps).apply();
    }

    public static int getGameFps(Context ctx, String pkg) {
        return prefs(ctx).getInt(KEY_GAME_FPS_PREFIX + pkg, 0);
    }

    public static void setGameFps(Context ctx, String pkg, int fps) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        if (fps > 0) {
            e.putInt(KEY_GAME_FPS_PREFIX + pkg, fps);
        } else {
            e.remove(KEY_GAME_FPS_PREFIX + pkg);
        }
        e.apply();
    }

    public static void markServiceAlive(Context ctx) {
        prefs(ctx).edit().putLong(KEY_SERVICE_BEAT, System.currentTimeMillis()).apply();
    }

    public static long lastServiceBeat(Context ctx) {
        return prefs(ctx).getLong(KEY_SERVICE_BEAT, 0L);
    }

    public static void markServiceSent(Context ctx) {
        prefs(ctx).edit().putLong(KEY_SERVICE_SENT, System.currentTimeMillis()).apply();
    }

    public static long lastServiceSent(Context ctx) {
        return prefs(ctx).getLong(KEY_SERVICE_SENT, 0L);
    }

    public static boolean isUpdateFromOlder(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p.contains("onboarded_v42") || p.contains(KEY_TARGET_FPS) || p.contains(KEY_AUTO_ENABLED);
    }

    public static boolean isOnboarded(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ONBOARDED, false);
    }

    public static void setOnboarded(Context ctx) {
        prefs(ctx).edit().putBoolean(KEY_ONBOARDED, true).apply();
    }

    public static boolean isUsageSharingEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHARE_USAGE, false);
    }

    public static void setUsageSharingEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SHARE_USAGE, enabled).apply();
    }

    public static long getLastPingMs(Context ctx) {
        return prefs(ctx).getLong(KEY_LAST_PING, 0L);
    }

    public static void markPingSent(Context ctx) {
        prefs(ctx).edit().putLong(KEY_LAST_PING, System.currentTimeMillis()).apply();
    }

    public static String getOrCreateAnonId(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        String id = sp.getString(KEY_ANON_ID, null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            sp.edit().putString(KEY_ANON_ID, id).apply();
        }
        return id;
    }

    public static long getGamesLastFetchMs(Context ctx) {
        return prefs(ctx).getLong(KEY_GAMES_LAST_FETCH, 0L);
    }

    public static void markGamesFetched(Context ctx) {
        prefs(ctx).edit().putLong(KEY_GAMES_LAST_FETCH, System.currentTimeMillis()).apply();
    }

    public static long getFaqLastFetchMs(Context ctx) {
        return prefs(ctx).getLong(KEY_FAQ_LAST_FETCH, 0L);
    }

    public static void markFaqFetched(Context ctx) {
        prefs(ctx).edit().putLong(KEY_FAQ_LAST_FETCH, System.currentTimeMillis()).apply();
    }

    public static String getLatestUpdate(Context ctx) {
        return prefs(ctx).getString(K_UPD_LATEST, null);
    }

    public static String getUpdateUrl(Context ctx, String fallback) {
        return prefs(ctx).getString(K_UPD_URL, fallback);
    }

    public static String getUpdateNotes(Context ctx) {
        return prefs(ctx).getString(K_UPD_NOTES, "");
    }

    public static void saveUpdateInfo(Context ctx, String version, String url, String notes) {
        prefs(ctx).edit()
            .putString(K_UPD_LATEST, version)
            .putString(K_UPD_URL, url)
            .putString(K_UPD_NOTES, notes)
            .apply();
    }

    public static long getLastUpdateCheckMs(Context ctx) {
        return prefs(ctx).getLong(K_UPD_LAST, 0L);
    }

    public static void markUpdateChecked(Context ctx) {
        prefs(ctx).edit().putLong(K_UPD_LAST, System.currentTimeMillis()).apply();
    }

    public static String getPromptedUpdate(Context ctx) {
        return prefs(ctx).getString(K_UPD_PROMPTED, null);
    }

    public static void markUpdatePrompted(Context ctx, String version) {
        prefs(ctx).edit().putString(K_UPD_PROMPTED, version).apply();
    }

    public static long getUpdateSnoozeUntil(Context ctx) {
        return prefs(ctx).getLong(K_UPD_SNOOZE, 0L);
    }

    public static void setUpdateSnoozeUntil(Context ctx, long untilMs) {
        prefs(ctx).edit().putLong(K_UPD_SNOOZE, untilMs).apply();
    }
}
