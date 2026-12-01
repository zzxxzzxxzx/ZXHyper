package com.zxhyper.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.util.FaqData;
import com.zxhyper.app.util.UiHelper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/** Builds the inline About tab for MainActivity, preserving AboutActivity's capabilities. */
final class AboutTabHelper {
    private final Activity act;
    private boolean checking = false;
    private String updateUrl = null;

    AboutTabHelper(Activity act) {
        this.act = act;
    }

    View build() {
        String currentVer = UiHelper.appVersion(act);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);

        // Hero card
        LinearLayout hero = new LinearLayout(act);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(16), dp(12), dp(16), dp(6));

        ImageView icon = new ImageView(act);
        icon.setImageResource(R.drawable.ic_zx_logo);
        icon.setContentDescription(act.getString(R.string.app_name));
        hero.addView(icon, new LinearLayout.LayoutParams(dp(76), dp(76)));

        TextView name = UiHelper.text(act, act.getString(R.string.app_name), 26, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        name.setPadding(0, dp(14), 0, 0);
        name.setGravity(Gravity.CENTER);
        hero.addView(name);

        TextView ver = UiHelper.chip(act, act.getString(R.string.about_version, currentVer), UiHelper.COL_TEAL);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vp.topMargin = dp(10);
        hero.addView(ver, vp);

        TextView desc = UiHelper.text(act, act.getString(R.string.about_desc), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(4), 1f);
        desc.setPadding(dp(8), dp(14), dp(8), 0);
        hero.addView(desc);
        root.addView(hero);

        // App links
        root.addView(sectionLabel(act.getString(R.string.about_section_app)));
        LinearLayout links = UiHelper.card(act);
        links.setPadding(dp(14), dp(4), dp(14), dp(4));
        final LinearLayout[] updateRow = new LinearLayout[1];
        updateRow[0] = UiHelper.row(act, R.drawable.ui_refresh, UiHelper.COL_PRIMARY,
            act.getString(R.string.about_update), act.getString(R.string.about_update_sub, currentVer), null,
            v -> checkForUpdates(updateRow[0], currentVer));
        links.addView(updateRow[0]);
        links.addView(UiHelper.divider(act, 58));
        links.addView(UiHelper.row(act, R.drawable.ui_info, UiHelper.COL_WARN,
            act.getString(R.string.about_faq), act.getString(R.string.about_faq_sub), null,
            v -> showFaqSheet()));
        links.addView(UiHelper.divider(act, 58));
        links.addView(UiHelper.row(act, R.drawable.ui_code, 0xFFA5B4FC,
            act.getString(R.string.about_source), AppConfig.GITHUB_REPO_URL.replace("https://", ""), null,
            v -> UiHelper.openUrl(act, UiHelper.GITHUB_REPO_URL)));
        links.addView(UiHelper.divider(act, 58));
        links.addView(UiHelper.row(act, R.drawable.ui_flag, UiHelper.COL_ERROR,
            act.getString(R.string.about_report), act.getString(R.string.about_report_sub), null,
            v -> UiHelper.openUrl(act, UiHelper.GITHUB_REPO_URL + "/issues/new/choose")));
        root.addView(links);

        // Keep it running
        root.addView(sectionLabel(act.getString(R.string.about_section_running)));
        LinearLayout setup = UiHelper.card(act);
        setup.setPadding(dp(14), dp(4), dp(14), dp(4));
        setup.addView(UiHelper.row(act, R.drawable.ui_settings, UiHelper.COL_TEAL,
            act.getString(R.string.about_appinfo), act.getString(R.string.about_appinfo_sub), null,
            v -> act.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", act.getPackageName(), null)))));
        setup.addView(UiHelper.divider(act, 58));
        setup.addView(UiHelper.row(act, R.drawable.ui_gauge, 0xFF818CF8,
            act.getString(R.string.about_widget), act.getString(R.string.about_widget_sub), null,
            v -> addWidget()));
        setup.addView(UiHelper.divider(act, 58));
        setup.addView(UiHelper.row(act, R.drawable.ui_info, UiHelper.COL_PRIMARY,
            act.getString(R.string.about_guide), act.getString(R.string.about_guide_sub), null,
            v -> act.startActivity(new Intent(act, OnboardingActivity.class))));
        root.addView(setup);

        // Attribution
        root.addView(sectionLabel(act.getString(R.string.about_section_attribution)));
        LinearLayout attribution = UiHelper.card(act);
        attribution.setPadding(dp(14), dp(4), dp(14), dp(4));
        attribution.addView(UiHelper.row(act, R.drawable.ui_code, UiHelper.COL_TEAL,
            act.getString(R.string.about_upstream_title), act.getString(R.string.about_upstream_sub), null,
            v -> UiHelper.openUrl(act, UiHelper.UPSTREAM_REPO_URL)));
        root.addView(attribution);

        TextView footer = UiHelper.text(act, act.getString(R.string.about_footer),
            12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(22), 0, dp(6));
        root.addView(footer, UiHelper.matchWrap(act, 0));

        return root;
    }

    private void showFaqSheet() {
        FaqData.init(act);
        LinearLayout content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(UiHelper.text(act, act.getString(R.string.about_faq), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        for (FaqData.Item item : FaqData.items()) {
            content.addView(UiHelper.divider(act, 0));
            content.addView(UiHelper.faqItem(act, item));
        }
        final Dialog d = UiHelper.sheet(act, content);
        TextView close = UiHelper.button(act, act.getString(R.string.dlg_close), 0, false, v -> d.dismiss());
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(12);
        content.addView(close);
        d.show();
    }

    private void addWidget() {
        if (!ZXHyperWidget.isMiuiShortcutAllowed(act)) {
            LinearLayout c = new LinearLayout(act);
            c.setOrientation(LinearLayout.VERTICAL);
            final Dialog[] holder = new Dialog[1];
            TextView t = UiHelper.text(act, act.getString(R.string.widget_perm_title), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
            c.addView(t);
            TextView b = UiHelper.text(act, act.getString(R.string.widget_perm_body), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            b.setLineSpacing(dp(4), 1f);
            b.setPadding(0, dp(12), 0, dp(18));
            c.addView(b);
            c.addView(UiHelper.button(act, act.getString(R.string.widget_perm_open), R.drawable.ui_settings, true, v -> {
                holder[0].dismiss();
                ZXHyperWidget.openMiuiPermissions(act);
            }));
            TextView manual = UiHelper.button(act, act.getString(R.string.widget_perm_manual), 0, false, v -> {
                holder[0].dismiss();
                Toast.makeText(act, act.getString(R.string.widget_pin_manual), Toast.LENGTH_LONG).show();
            });
            ((LinearLayout.LayoutParams) manual.getLayoutParams()).topMargin = dp(10);
            c.addView(manual);
            holder[0] = UiHelper.sheet(act, c);
            holder[0].show();
            return;
        }
        if (!ZXHyperWidget.requestPin(act)) {
            Toast.makeText(act, act.getString(R.string.widget_pin_manual), Toast.LENGTH_LONG).show();
        }
    }

    private void checkForUpdates(LinearLayout row, String currentVer) {
        if (updateUrl != null) {
            UiHelper.openUrl(act, updateUrl);
            return;
        }
        if (checking) return;
        checking = true;
        TextView sub = UiHelper.subtitleOf(row);
        sub.setText(act.getString(R.string.upd_checking));
        sub.setTextColor(UiHelper.COL_MUTED);
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(AppConfig.GITHUB_RELEASES_API_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", AppConfig.APP_NAME + "/" + currentVer);
                if (conn.getResponseCode() != 200) throw new RuntimeException("HTTP " + conn.getResponseCode());
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                String tag = json.optString("tag_name", "").replaceFirst("^v", "");
                String releaseUrl = json.optString("html_url", UiHelper.GITHUB_REPO_URL + "/releases/latest");
                String apkUrl = releaseUrl;
                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        if (a.optString("name", "").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", releaseUrl);
                            break;
                        }
                    }
                }
                final String target = apkUrl;
                final boolean newer = compareVersions(tag, currentVer) > 0;
                main.post(() -> {
                    if (act.isFinishing() || act.isDestroyed()) return;
                    checking = false;
                    if (newer) {
                        updateUrl = target;
                        sub.setText(act.getString(R.string.upd_available, tag));
                        sub.setTextColor(UiHelper.COL_TEAL);
                    } else {
                        sub.setText(act.getString(R.string.upd_current, currentVer));
                        sub.setTextColor(UiHelper.COL_TEAL);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (act.isFinishing() || act.isDestroyed()) return;
                    checking = false;
                    updateUrl = UiHelper.GITHUB_REPO_URL + "/releases/latest";
                    sub.setText(act.getString(R.string.upd_failed));
                    sub.setTextColor(UiHelper.COL_WARN);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static int compareVersions(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseDigits(pa[i]) : 0;
            int vb = i < pb.length ? parseDigits(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseDigits(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private View sectionLabel(String s) {
        TextView t = UiHelper.overline(act, s, UiHelper.COL_DIM);
        t.setPadding(dp(6), dp(20), 0, 0);
        return t;
    }

    private int dp(float v) {
        return UiHelper.dp(act, v);
    }
}
