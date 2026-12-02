package com.zxhyper.app.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.zxhyper.app.R;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.util.UiHelper;
import java.util.ArrayList;
import java.util.List;

/** Builds the Statistics & Diagnostics tab: live display telemetry, FPS tester launch, activity timeline, and broadcast log. */
final class StatisticsTabHelper {
    private final Activity act;
    private TextView displayModeVal;
    private TextView targetRateVal;
    private TextView panelMaxVal;
    private TextView pkStatusVal;
    private TextView reportText;
    private LinearLayout timelineList;
    private TextView timelineEmptyText;
    private TextView logRawText;
    private LinearLayout rawLogContainer;
    private boolean showRawLog = false;
    private TextView viewModeBtn;
    private String rawLogContent = "";

    StatisticsTabHelper(Activity act) {
        this.act = act;
    }

    View build(Runnable onRunCheck) {
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView heading = UiHelper.text(act, act.getString(R.string.stats_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        heading.setPadding(dp(4), dp(4), dp(4), dp(12));
        root.addView(heading);

        // Performance Overview: Live display telemetry grid
        LinearLayout telCard = UiHelper.card(act);
        ((LinearLayout.LayoutParams) telCard.getLayoutParams()).topMargin = 0;
        telCard.addView(UiHelper.overline(act, act.getString(R.string.stats_live_title), UiHelper.COL_DIM));

        LinearLayout row1 = new LinearLayout(act);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(12), 0, 0);
        displayModeVal = statBox(row1, act.getString(R.string.stat_display), true, "Screen Refresh Rate");
        targetRateVal = statBox(row1, act.getString(R.string.dash_refresh_rate), false, "PowerKeeper Target");
        telCard.addView(row1);

        LinearLayout row2 = new LinearLayout(act);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(10), 0, 0);
        panelMaxVal = statBox(row2, act.getString(R.string.stat_panel), true, "Display Hardware");
        pkStatusVal = statBox(row2, act.getString(R.string.stat_pk), false, "System Engine");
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

        // Activity Timeline: session events formatted cleanly from real log data
        LinearLayout timelineCard = UiHelper.card(act);
        timelineCard.setPadding(dp(16), dp(14), dp(16), dp(16));

        LinearLayout tlHeader = new LinearLayout(act);
        tlHeader.setOrientation(LinearLayout.HORIZONTAL);
        tlHeader.setGravity(Gravity.CENTER_VERTICAL);
        tlHeader.addView(UiHelper.overline(act, act.getString(R.string.activity_timeline_title), UiHelper.COL_DIM),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        viewModeBtn = UiHelper.text(act, "Raw log", 12f, UiHelper.getAccentColor(act), UiHelper.TF_BOLD);
        viewModeBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        viewModeBtn.setBackground(UiHelper.ripple(act, null, 8));
        viewModeBtn.setOnClickListener(v -> toggleTimelineViewMode());
        tlHeader.addView(viewModeBtn);
        timelineCard.addView(tlHeader);

        timelineList = new LinearLayout(act);
        timelineList.setOrientation(LinearLayout.VERTICAL);
        timelineList.setPadding(0, dp(10), 0, 0);

        timelineEmptyText = UiHelper.text(act, act.getString(R.string.activity_timeline_empty),
            12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        timelineEmptyText.setLineSpacing(dp(3), 1f);
        timelineEmptyText.setPadding(0, dp(8), 0, dp(4));
        timelineList.addView(timelineEmptyText);
        timelineCard.addView(timelineList);

        rawLogContainer = new LinearLayout(act);
        rawLogContainer.setOrientation(LinearLayout.VERTICAL);
        rawLogContainer.setVisibility(View.GONE);
        logRawText = UiHelper.text(act, "", 11.5f, 0xFF9FB3C8, Typeface.MONOSPACE);
        logRawText.setLineSpacing(dp(4), 1f);
        logRawText.setPadding(0, dp(10), 0, 0);
        rawLogContainer.addView(logRawText);
        timelineCard.addView(rawLogContainer);

        root.addView(timelineCard);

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
        rawLogContent = text != null ? text.toString() : "";
        if (logRawText != null) {
            logRawText.setText(rawLogContent);
        }
        renderTimeline();
    }

    private void toggleTimelineViewMode() {
        showRawLog = !showRawLog;
        if (viewModeBtn != null) {
            viewModeBtn.setText(showRawLog ? "Timeline" : "Raw log");
        }
        if (timelineList != null) {
            timelineList.setVisibility(showRawLog ? View.GONE : View.VISIBLE);
        }
        if (rawLogContainer != null) {
            rawLogContainer.setVisibility(showRawLog ? View.VISIBLE : View.GONE);
        }
    }

    private void renderTimeline() {
        if (timelineList == null) return;
        timelineList.removeAllViews();

        if (TextUtils.isEmpty(rawLogContent)) {
            if (timelineEmptyText != null) {
                timelineList.addView(timelineEmptyText);
            }
            return;
        }

        String[] lines = rawLogContent.split("\n");
        List<String> valid = new ArrayList<>();
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                valid.add(line.trim());
            }
        }

        if (valid.isEmpty()) {
            if (timelineEmptyText != null) {
                timelineList.addView(timelineEmptyText);
            }
            return;
        }

        int accent = UiHelper.getAccentColor(act);
        for (int i = valid.size() - 1; i >= 0; i--) {
            String item = valid.get(i);
            String time = "";
            String body = item;
            int spaceIndex = item.indexOf("  ");
            if (spaceIndex > 0 && spaceIndex < 12) {
                time = item.substring(0, spaceIndex).trim();
                body = item.substring(spaceIndex + 2).trim();
            }

            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(6), 0, dp(6));

            // Timeline dot and vertical line indicator
            LinearLayout indicatorCol = new LinearLayout(act);
            indicatorCol.setOrientation(LinearLayout.VERTICAL);
            indicatorCol.setGravity(Gravity.CENTER_HORIZONTAL);

            View dot = new View(act);
            dot.setBackground(UiHelper.pillBg(act, accent, 0, 99));
            indicatorCol.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

            if (i > 0) {
                View line = new View(act);
                line.setBackgroundColor(0xFF202A3B);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(28));
                llp.topMargin = dp(2);
                indicatorCol.addView(line, llp);
            }
            LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(dp(16), ViewGroup.LayoutParams.WRAP_CONTENT);
            iclp.rightMargin = dp(10);
            iclp.topMargin = dp(4);
            row.addView(indicatorCol, iclp);

            LinearLayout textCol = new LinearLayout(act);
            textCol.setOrientation(LinearLayout.VERTICAL);

            if (!time.isEmpty()) {
                TextView timeTv = UiHelper.text(act, time, 11f, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
                textCol.addView(timeTv);
            }

            TextView bodyTv = UiHelper.text(act, body, 13f, UiHelper.COL_TEXT, UiHelper.TF_REGULAR);
            bodyTv.setLineSpacing(dp(2), 1f);
            textCol.addView(bodyTv);

            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            timelineList.addView(row);
        }
    }

    private TextView statBox(LinearLayout row, String label, boolean rightMargin, String subtitle) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(UiHelper.pillBg(act, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 16));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.addView(UiHelper.text(act, label, 11.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
        TextView val = UiHelper.text(act, "--", 17, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        val.setPadding(0, dp(4), 0, 0);
        box.addView(val);
        if (subtitle != null) {
            TextView sub = UiHelper.text(act, subtitle, 10.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
            sub.setPadding(0, dp(2), 0, 0);
            box.addView(sub);
        }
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

