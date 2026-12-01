package com.zxhyper.app.util;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.config.AppPreferences;
import com.zxhyper.app.core.FpsApplier;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * In-app FAQ. Source of truth is {@code data/faq.json} ({@code tools/sync_games.py} copies it to
 * {@code res/raw/faq.json}). Bundled in the APK and refreshed when a ZXHyper feed is configured.
 */
public final class FaqData {
    private static final String CACHE_FILE = "faq.json";
    private static final long FETCH_INTERVAL_MS = 24L * 60L * 60L * 1000L;

    public static final class Item {
        public final String id;
        public final String question;
        public final String answer;

        Item(String id, String q, String a) {
            this.id = id;
            question = q;
            answer = a;
        }
    }

    private static volatile List<Item> items = Collections.emptyList();
    private static volatile int version = 0;
    private static boolean loaded = false;

    private FaqData() {}

    public static List<Item> items() {
        return items;
    }

    public static synchronized void init(Context ctx) {
        if (loaded) return;
        loaded = true;
        try (InputStream in = ctx.getResources().openRawResource(R.raw.faq)) {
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

    /** Fetches the latest FAQ at most once a day if configured; runs {@code onUpdated} on UI thread. */
    public static void refreshAsync(Context ctx, Runnable onUpdated) {
        if (AppConfig.FAQ_FEED_URL == null || AppConfig.FAQ_FEED_URL.isEmpty()) return;
        Context app = ctx.getApplicationContext();
        long last = AppPreferences.getFaqLastFetchMs(app);
        if (System.currentTimeMillis() - last < FETCH_INTERVAL_MS) return;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(AppConfig.FAQ_FEED_URL).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", AppConfig.APP_NAME + "/" + FpsApplier.appVersion(app));
                if (conn.getResponseCode() != 200) return;
                String body;
                try (InputStream in = conn.getInputStream()) {
                    body = readAll(in);
                }
                AppPreferences.markFaqFetched(app);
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

    private static synchronized boolean parseAndUse(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        int v = root.optInt("version", 0);
        if (v < version) return false;
        String lang = Locale.getDefault().getLanguage();
        if ("id".equals(lang)) lang = "in";
        JSONArray arr = root.getJSONArray("items");
        List<Item> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject it = arr.getJSONObject(i);
            String q = pick(it.optJSONObject("q"), lang);
            String a = pick(it.optJSONObject("a"), lang);
            if (q != null && a != null) out.add(new Item(it.optString("id"), q, a));
        }
        if (out.isEmpty()) return false;
        items = Collections.unmodifiableList(out);
        version = v;
        return true;
    }

    private static String pick(JSONObject o, String lang) {
        if (o == null) return null;
        String s = o.optString(lang, "");
        if (s.isEmpty()) s = o.optString("en", "");
        return s.isEmpty() ? null : s;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }
}
