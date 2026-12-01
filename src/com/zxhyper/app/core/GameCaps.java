package com.zxhyper.app.core;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.config.AppPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Known frame-rate limits of games on Android.
 *
 * <p>Source of truth is {@code data/games.json} ({@code tools/sync_games.py}). The APK bundles
 * a copy in {@code res/raw/games.json} and refreshes asynchronously when a ZXHyper feed URL is
 * configured in {@link AppConfig}.
 */
public final class GameCaps {
    public static final int MAX_60 = 60;
    public static final int MAX_90 = 90;
    public static final int UP_TO_120 = 120;

    private static final String CACHE_FILE = "games.json";
    private static final long FETCH_INTERVAL_MS = 24L * 60L * 60L * 1000L;

    public static final class Info {
        public final String name;
        public final int cap;
        public final String note;

        Info(String name, int cap, String note) {
            this.name = name;
            this.cap = cap;
            this.note = note;
        }
    }

    private static volatile Map<String, Info> db = new HashMap<>();
    private static volatile int version = 0;
    private static boolean loaded = false;

    private GameCaps() {}

    public static Info get(String pkg) {
        return db.get(pkg);
    }

    public static int version() {
        return version;
    }

    /** Loads the bundled list, then the cached download if it is newer. Cheap; call from onCreate. */
    public static synchronized void init(Context ctx) {
        if (loaded) return;
        loaded = true;
        try (InputStream in = ctx.getResources().openRawResource(R.raw.games)) {
            parseAndUse(readAll(in));
        } catch (Exception ignored) {
        }
        File cache = new File(ctx.getFilesDir(), CACHE_FILE);
        if (cache.exists()) {
            try (InputStream in = new FileInputStream(cache)) {
                parseAndUse(readAll(in));
            } catch (Exception ignored) {
            }
        }
    }

    /** Downloads the latest list at most once a day if configured; runs {@code onUpdated} on UI thread. */
    public static void refreshAsync(Context ctx, Runnable onUpdated) {
        if (AppConfig.GAMES_FEED_URL == null || AppConfig.GAMES_FEED_URL.isEmpty()) return;
        Context app = ctx.getApplicationContext();
        long last = AppPreferences.getGamesLastFetchMs(app);
        if (System.currentTimeMillis() - last < FETCH_INTERVAL_MS) return;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(AppConfig.GAMES_FEED_URL).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", AppConfig.APP_NAME + "/" + FpsApplier.appVersion(app));
                if (conn.getResponseCode() != 200) return;
                String body;
                try (InputStream in = conn.getInputStream()) {
                    body = readAll(in);
                }
                AppPreferences.markGamesFetched(app);
                int before = version;
                if (parseAndUse(body)) {
                    try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), CACHE_FILE))) {
                        out.write(body.getBytes(StandardCharsets.UTF_8));
                    }
                    if (version != before && onUpdated != null) {
                        new Handler(Looper.getMainLooper()).post(onUpdated);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** Parses a list and switches to it if it is valid and not older than the current one. */
    private static boolean parseAndUse(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        int v = root.optInt("version", 0);
        if (v < version) return false;
        String lang = Locale.getDefault().getLanguage();
        if ("id".equals(lang)) lang = "in";
        JSONArray games = root.getJSONArray("games");
        Map<String, Info> next = new HashMap<>();
        for (int i = 0; i < games.length(); i++) {
            JSONObject g = games.getJSONObject(i);
            int cap = g.getInt("cap");
            if (cap != MAX_60 && cap != MAX_90 && cap != UP_TO_120) continue;
            String tip = g.optString("tip_" + lang, g.optString("tip", ""));
            Info info = new Info(g.optString("name", ""), cap, tip);
            JSONArray pkgs = g.getJSONArray("packages");
            for (int j = 0; j < pkgs.length(); j++) next.put(pkgs.getString(j), info);
        }
        if (next.isEmpty()) return false;
        db = next;
        version = v;
        return true;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }
}
