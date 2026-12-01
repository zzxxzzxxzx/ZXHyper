package com.zxhyper.app.util;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.config.AppPreferences;
import com.zxhyper.app.core.FpsApplier;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Checks for newer ZXHyper releases via optional manifest URL or the GitHub releases API.
 * Checked at most every 6 hours; results are cached so the banner works offline.
 */
public final class UpdateChecker {
    public static final String GITHUB_URL = AppConfig.GITHUB_RELEASES_API_URL;
    public static final String DEFAULT_DOWNLOAD = AppConfig.GITHUB_REPO_URL + "/releases/latest";

    private static final long INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final long SNOOZE_MS = 3L * 24L * 60L * 60L * 1000L;

    private UpdateChecker() {}

    /** Newer version than the installed one, or null. */
    public static String available(Context c) {
        String latest = AppPreferences.getLatestUpdate(c);
        return latest != null && compare(latest, FpsApplier.appVersion(c)) > 0 ? latest : null;
    }

    public static String downloadUrl(Context c) {
        return AppPreferences.getUpdateUrl(c, DEFAULT_DOWNLOAD);
    }

    /** Release notes lines in the user's language (may be empty). */
    public static String[] notes(Context c) {
        String n = AppPreferences.getUpdateNotes(c);
        return n.isEmpty() ? new String[0] : n.split("\n");
    }

    public static boolean shouldPrompt(Context c, String version) {
        return !version.equals(AppPreferences.getPromptedUpdate(c));
    }

    public static void markPrompted(Context c, String version) {
        AppPreferences.markUpdatePrompted(c, version);
    }

    public static boolean isSnoozed(Context c) {
        return System.currentTimeMillis() < AppPreferences.getUpdateSnoozeUntil(c);
    }

    public static void snooze(Context c) {
        AppPreferences.setUpdateSnoozeUntil(c, System.currentTimeMillis() + SNOOZE_MS);
    }

    /** Checks if due (else uses the cache) and runs {@code done} on the UI thread either way. */
    public static void checkAsync(Context ctx, Runnable done) {
        Context app = ctx.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        if (System.currentTimeMillis() - AppPreferences.getLastUpdateCheckMs(app) < INTERVAL_MS) {
            main.post(done);
            return;
        }
        new Thread(() -> {
            boolean ok = fetchSite(app) || fetchGithub(app);
            if (ok) AppPreferences.markUpdateChecked(app);
            main.post(done);
        }).start();
    }

    private static boolean fetchSite(Context c) {
        if (AppConfig.UPDATE_MANIFEST_URL == null || AppConfig.UPDATE_MANIFEST_URL.isEmpty()) {
            return false;
        }
        try {
            JSONObject j = new JSONObject(get(AppConfig.UPDATE_MANIFEST_URL, c));
            String v = j.getString("version").replaceFirst("^v", "");
            String lang = Locale.getDefault().getLanguage();
            if ("id".equals(lang)) lang = "in";
            JSONObject notes = j.optJSONObject("notes");
            JSONArray arr = notes == null ? null : notes.optJSONArray(lang);
            if (arr == null && notes != null) arr = notes.optJSONArray("en");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; arr != null && i < arr.length() && i < 6; i++) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(arr.getString(i));
            }
            save(c, v, j.optString("url", DEFAULT_DOWNLOAD), sb.toString());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean fetchGithub(Context c) {
        if (GITHUB_URL == null || GITHUB_URL.isEmpty()) return false;
        try {
            JSONObject j = new JSONObject(get(GITHUB_URL, c));
            String v = j.getString("tag_name").replaceFirst("^v", "");
            String releaseUrl = j.optString("html_url", DEFAULT_DOWNLOAD);
            String apkUrl = releaseUrl;
            JSONArray assets = j.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.optString("name", "").endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url", releaseUrl);
                        break;
                    }
                }
            }
            save(c, v, apkUrl, "");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void save(Context c, String v, String url, String notes) {
        if (url == null || !url.startsWith("https://")) url = DEFAULT_DOWNLOAD;
        AppPreferences.saveUpdateInfo(c, v, url, notes);
    }

    private static String get(String u, Context c) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
        try {
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", AppConfig.APP_NAME + "/" + FpsApplier.appVersion(c));
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() != 200) throw new RuntimeException("HTTP " + conn.getResponseCode());
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                return bo.toString("UTF-8");
            }
        } finally {
            conn.disconnect();
        }
    }

    public static int compare(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int va = i < pa.length ? num(pa[i]) : 0;
            int vb = i < pb.length ? num(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }
}
