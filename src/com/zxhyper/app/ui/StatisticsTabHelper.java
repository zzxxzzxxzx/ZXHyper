package com.zxhyper.app.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.zxhyper.app.R;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.util.UiHelper;

/** Builds the Statistics & Diagnostics tab: live display telemetry, FPS tester launch, and broadcast log. */
final class StatisticsTabHelper {
    private final Activity act;
    private TextView displayModeVal;
    private TextView targetRateVal;
    private TextView panelMaxVal;
    private TextView pkStatusVal;
    private TextView reportText;
    private TextView logText;

    StatisticsTabHelper(Activity act) {
        this.act = act;
    }

    View build(Runnable onRunCheck) {
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView heading = UiHelper.text(act, act.getString(R.string.stats_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        heading.setPadding(dp(4), dp(4), dp(4), dp(12));
        root.addView(heading);

        // Live display telemetry grid
        LinearLayout telCard = UiHelper.card(act);
        ((LinearLayout.LayoutParams) telCard.getLayoutParams()).topMargin = 0;
        telCard.addView(UiHelper.overline(act, act.getString(R.string.stats_live_title), UiHelper.COL_DIM));

        LinearLayout row1 = new LinearLayout(act);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(12), 0, 0);
        displayModeVal = statBox(row1, act.getString(R.string.stat_display), true);
        targetRateVal = statBox(row1, act.getString(R.string.dash_refresh_rate), false);
        telCard.addView(row1);

        LinearLayout row2 = new LinearLayout(act);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(10), 0, 0);
        panelMaxVal = statBox(row2, act.getString(R.string.stat_panel), true);
        pkStatusVal = statBox(row2, act.getString(R.string.stat_pk), false);
        telCard.addView(row2);

        TextView fullTesterBtn = UiHelper.button(act, act.getString(R.string.stats_open_tester),
            R.drawable.ui_gauge, true, v -> act.startActivity(new Intent(act, FpsTesterActivity.class)));
        ((LinearLayout.LayoutParams) fullTesterBtn.getLayoutParams()).topMargin = dp(16);
        telCard.addView(fullTesterBtn);

        if (onRunCheck != null) {
            TextView quickCheck = UiHelper.button(act, act.getString(R.string.tool_tester),
                R.drawable.ui_zap, false, v -> onRunCheck.run());
            ((LinearLayout.LayoutParams) quickCheck.getLayoutParams()).topMargin = dp(10);
            telCard.addView(quickCheck);
        }
        root.addView(telCard);

        // Tools & settings
        LinearLayout actions = UiHelper.card(act);
        actions.setPadding(dp(14), dp(4), dp(14), dp(4));
        actions.addView(UiHelper.row(act, R.drawable.ui_settings, UiHelper.COL_PRIMARY,
            act.getString(R.string.stats_display_settings), act.getString(R.string.stats_display_settings_sub),
            null, v -> UiHelper.openDisplaySettings(act)));
        actions.addView(UiHelper.divider(act, 58));

        Switch usageSwitch = UiHelper.styledSwitch(act);
        usageSwitch.setChecked(FpsApplier.isUsageSharingEnabled(act));
        LinearLayout usageRow = UiHelper.row(act, R.drawable.ui_info, UiHelper.COL_TEAL,
            act.getString(R.string.set_usage_title), act.getString(R.string.set_usage_sub), usageSwitch, null);
        usageRow.setOnClickListener(v -> usageSwitch.toggle());
        usageRow.setBackground(UiHelper.ripple(act, null, 14));
        usageSwitch.setOnCheckedChangeListener((b, on) -> FpsApplier.setUsageSharingEnabled(act, on));
        actions.addView(usageRow);
        root.addView(actions);

        // Broadcast Activity Log
        LinearLayout logCard = UiHelper.card(act);
        logCard.setBackground(UiHelper.pillBg(act, 0xFF070A10, UiHelper.COL_OUTLINE, 20));
        logCard.setPadding(dp(16), dp(14), dp(16), dp(16));
        logCard.addView(UiHelper.overline(act, act.getString(R.string.log_title), UiHelper.COL_DIM));
        logText = UiHelper.text(act, "", 11.5f, 0xFF9FB3C8, Typeface.MONOSPACE);
        logText.setLineSpacing(dp(4), 1f);
        logText.setPadding(0, dp(10), 0, 0);
        logCard.addView(logText);
        root.addView(logCard);

        // Device & ROM diagnostic block
        LinearLayout diag = UiHelper.card(act);
        diag.addView(UiHelper.overline(act, act.getString(R.string.stats_device_info), UiHelper.COL_DIM));
        reportText = UiHelper.text(act, "", 12, UiHelper.COL_MUTED, Typeface.MONOSPACE);
        reportText.setLineSpacing(dp(4), 1f);
        reportText.setPadding(0, dp(10), 0, dp(14));
        diag.addView(reportText);
        diag.addView(UiHelper.button(act, act.getString(R.string.tester_copy), R.drawable.ui_copy, false, v -> copyReport()));
        root.addView(diag);

        refresh();
        return root;
    }

    void refresh() {
        if (displayModeVal == null) return;
        int displayHz = 60;
        try {
            Display d = act.getWindowManager().getDefaultDisplay();
            if (d != null) displayHz = Math.round(d.getMode().getRefreshRate());
        } catch (Exception ignored) {
        }
        displayModeVal.setText(act.getString(R.string.hz_value, displayHz));
        targetRateVal.setText(act.getString(R.string.hz_value, FpsApplier.getEffectiveTargetFps(act)));
        panelMaxVal.setText(act.getString(R.string.hz_value, FpsApplier.getMaxSupportedFps(act)));
        boolean pk = FpsApplier.isPowerKeeperInstalled(act);
        pkStatusVal.setText(act.getString(pk ? R.string.found : R.string.missing));
        pkStatusVal.setTextColor(pk ? UiHelper.COL_EMERALD_TEXT : UiHelper.COL_WARN);
        reportText.setText(FpsApplier.deviceReport(act));
    }

    void setLogContent(CharSequence text) {
        if (logText != null) {
            logText.setText(text);
        }
    }

    private TextView statBox(LinearLayout row, String label, boolean rightMargin) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(UiHelper.pillBg(act, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 16));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.addView(UiHelper.text(act, label, 11.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
        TextView val = UiHelper.text(act, "--", 17, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        val.setPadding(0, dp(4), 0, 0);
        box.addView(val);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.rightMargin = dp(8);
        row.addView(box, lp);
        return val;
    }

    private void copyReport() {
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ZXHyper report", FpsApplier.deviceReport(act)));
            Toast.makeText(act, act.getString(R.string.copied), Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float v) {
        return UiHelper.dp(act, v);
    }
}
