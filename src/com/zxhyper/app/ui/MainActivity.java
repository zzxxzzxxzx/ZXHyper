package com.zxhyper.app.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.zxhyper.app.R;
import com.zxhyper.app.config.AppConfig;
import com.zxhyper.app.core.FpsApplier;
import com.zxhyper.app.core.GameCaps;
import com.zxhyper.app.service.Auto120Service;
import com.zxhyper.app.service.ZXHyperTileService;
import com.zxhyper.app.util.FaqData;
import com.zxhyper.app.util.UiHelper;
import com.zxhyper.app.util.UpdateChecker;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** ZXHyper main host: Home gaming dashboard, Statistics, Games manager, and About tabs. */
public class MainActivity extends Activity {
    private static final int TAB_HOME = 0;
    private static final int TAB_STATS = 1;
    private static final int TAB_GAMES = 2;
    private static final int TAB_ABOUT = 3;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_SELECTED = 1;
    private static final int FILTER_GAMES = 2;

    private static class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;
        final boolean isGame;
        View row;
        FrameLayout check;
        ImageView settings;
        TextView sub;

        AppEntry(String label, String packageName, Drawable icon, boolean isGame) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isGame = isGame;
        }
    }

    private final List<AppEntry> allApps = new ArrayList<>();
    private boolean appsLoading;
    private boolean appsLoadFailed;
    private Set<String> selectedPackages;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable resetBtnRunnable = this::resetSheetApplyButton;
    private final Deque<String> logLines = new ArrayDeque<>();
    private final List<TextView> sheetSegments = new ArrayList<>();
    private final TextView[] filterChips = new TextView[3];

    // Navigation & tab roots
    private int currentTab = TAB_HOME;
    private ScrollView mainScroll;
    private View homeTabView;
    private View statsTabView;
    private View gamesTabView;
    private View aboutTabView;
    private StatisticsTabHelper statsHelper;
    private AboutTabHelper aboutHelper;
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];

    // Home dashboard widgets
    private LinearLayout healthSlot;
    private RefreshRateGaugeView gaugeView;
    private LinearLayout statusPill;
    private ImageView statusPillIcon;
    private View statusPillDot;
    private TextView statusPillText;
    private TextView liveFpsValue;
    private TextView serviceTitle;
    private TextView serviceSub;
    private ImageView serviceIcon;
    private Switch autoSwitch;
    private LinearLayout homeGamesRow;
    private TextView homeGamesEmpty;

    // Rate settings sheet widgets (bound while sheet is open)
    private Dialog rateSheetDialog;
    private TextView sheetHzBadge;
    private TextView sheetCaption;
    private TextView sheetApplyBtn;
    private TextView sheetLastApplied;
    private LinearLayout sheetCheckBox;

    // Games tab widgets
    private TextView selectedCountText;
    private LinearLayout listCard;
    private TextView emptyText;
    private LinearLayout faqSlot;

    // State & telemetry
    private OverrideCheck check;
    private LiveFpsSampler liveSampler;
    private int checkResultTarget;
    private int checkDisplayHz;
    private float checkMeasuredFps;
    private String lastAppliedSummary = "";
    private boolean serviceWasKilled = false;
    private boolean batteryDismissed = false;
    private int filter = FILTER_ALL;
    private String query = "";
    private boolean updatingServiceSwitch = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.setupDarkBars(this, UiHelper.COL_NAV_BG);
        selectedPackages = FpsApplier.syncInstalledGames(this);
        GameCaps.init(this);
        FaqData.init(this);
        long beat = FpsApplier.lastServiceBeat(this);
        serviceWasKilled = FpsApplier.isAutoEnabled(this) && beat > 0
            && System.currentTimeMillis() - beat > 60_000L;

        statsHelper = new StatisticsTabHelper(this);
        aboutHelper = new AboutTabHelper(this);
        liveSampler = new LiveFpsSampler();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiHelper.COL_BG);

        mainScroll = new ScrollView(this);
        mainScroll.setBackgroundColor(UiHelper.COL_BG);
        mainScroll.setFillViewport(true);
        mainScroll.setVerticalScrollBarEnabled(false);

        LinearLayout scrollContent = new LinearLayout(this);
        scrollContent.setOrientation(LinearLayout.VERTICAL);

        homeTabView = buildHomeTab();
        statsTabView = statsHelper.build(() -> showRefreshRateSheet(true));
        gamesTabView = buildAppsSection();
        aboutTabView = aboutHelper.build();

        scrollContent.addView(homeTabView);
        scrollContent.addView(statsTabView);
        scrollContent.addView(gamesTabView);
        scrollContent.addView(aboutTabView);
        mainScroll.addView(scrollContent);

        root.addView(mainScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View bottomNav = buildBottomNav();
        root.addView(bottomNav);
        applyEdgeInsets(scrollContent, bottomNav);
        setContentView(root);

        switchTab(TAB_HOME);
        refreshDashboardState();
        applyNow(false, "App started");
        syncServiceState(FpsApplier.isAutoEnabled(this));
        FpsApplier.pingActiveUser(this);
        loadInstalledAppsAsync();
        GameCaps.refreshAsync(this, this::rebindTags);
        FaqData.refreshAsync(this, () -> fillFaq(false));
    }

    private void applyEdgeInsets(View scrollContent, View bottomNav) {
        int side = dp(16);
        int extraTop = dp(10);
        scrollContent.setPadding(side, dp(34) + extraTop, side, dp(16));
        bottomNav.setPadding(0, dp(6), 0, dp(8));

        scrollContent.getRootView().setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                topInset = sys.top;
                bottomInset = sys.bottom;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        topInset = Math.max(topInset, cutout.getSafeInsetTop());
                    }
                }
            }
            scrollContent.setPadding(side, Math.max(topInset, dp(24)) + extraTop, side, dp(16));
            bottomNav.setPadding(0, dp(6), 0, dp(8) + bottomInset);
            return insets;
        });
        scrollContent.requestApplyInsets();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateHealth();
        refreshDashboardState();
        if (statsHelper != null) statsHelper.refresh();
        ensureOnboarded();
        checkForUpdate();
        if (currentTab == TAB_HOME && check == null && liveSampler != null) {
            liveSampler.start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (liveSampler != null) liveSampler.stop();
        if (check != null) {
            check.cancel();
            check = null;
            resetSheetApplyButton();
        }
    }

    @Override
    protected void onDestroy() {
        if (liveSampler != null) liveSampler.stop();
        allApps.clear();
        if (listCard != null) listCard.removeAllViews();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (currentTab != TAB_HOME) {
            switchTab(TAB_HOME);
            return;
        }
        super.onBackPressed();
    }

    private void ensureOnboarded() {
        if (!FpsApplier.isOnboarded(this)) {
            startActivity(new Intent(this, OnboardingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
    }

    private void rebindTags() {
        for (AppEntry e : allApps) if (e.sub != null) bindSub(e);
        refreshHomeGames();
        appendLog("Game list updated (v" + GameCaps.version() + ")");
    }

    // ---------------------------------------------------------------- navigation

    private View buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(UiHelper.COL_NAV_BG);

        View topLine = new View(this);
        topLine.setBackgroundColor(0xFF1B2333);
        bar.addView(topLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        int[] icons = {R.drawable.ui_home, R.drawable.ui_bars, R.drawable.ui_apps_grid, R.drawable.ui_info};
        int[] labels = {R.string.nav_home, R.string.nav_stats, R.string.nav_games, R.string.nav_about};

        for (int i = 0; i < 4; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(52));
            item.setPadding(dp(4), dp(6), dp(4), dp(4));
            item.setBackground(UiHelper.ripple(this, null, 14));
            item.setContentDescription(getString(labels[i]));
            item.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                switchTab(tab);
            });

            ImageView iv = UiHelper.icon(this, icons[i], UiHelper.COL_MUTED, 22);
            navIcons[i] = iv;
            item.addView(iv);

            TextView tv = UiHelper.text(this, getString(labels[i]), 11.5f, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
            tv.setPadding(0, dp(4), 0, 0);
            tv.setSingleLine(true);
            navLabels[i] = tv;
            item.addView(tv);

            row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        bar.addView(row);
        return bar;
    }

    private void switchTab(int tab) {
        currentTab = tab;
        homeTabView.setVisibility(tab == TAB_HOME ? View.VISIBLE : View.GONE);
        statsTabView.setVisibility(tab == TAB_STATS ? View.VISIBLE : View.GONE);
        gamesTabView.setVisibility(tab == TAB_GAMES ? View.VISIBLE : View.GONE);
        aboutTabView.setVisibility(tab == TAB_ABOUT ? View.VISIBLE : View.GONE);

        for (int i = 0; i < 4; i++) {
            boolean active = i == tab;
            int color = active ? UiHelper.COL_PRIMARY : UiHelper.COL_MUTED;
            navIcons[i].setImageTintList(android.content.res.ColorStateList.valueOf(color));
            navLabels[i].setTextColor(color);
            navLabels[i].setTypeface(active ? UiHelper.TF_BOLD : UiHelper.TF_MEDIUM);
        }

        if (mainScroll != null) {
            mainScroll.scrollTo(0, 0);
        }

        if (tab == TAB_HOME) {
            refreshDashboardState();
            if (liveSampler != null && check == null) liveSampler.start();
        } else {
            if (liveSampler != null) liveSampler.stop();
            if (tab == TAB_STATS && statsHelper != null) {
                statsHelper.refresh();
                statsHelper.setLogContent(TextUtils.join("\n", logLines));
            }
        }
    }

    // ---------------------------------------------------------------- home dashboard

    private View buildHomeTab() {
        LinearLayout home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);

        home.addView(buildHomeHeader());

        healthSlot = new LinearLayout(this);
        healthSlot.setOrientation(LinearLayout.VERTICAL);
        home.addView(healthSlot);

        home.addView(buildRefreshRateCard());
        home.addView(buildBackgroundServiceCard());
        home.addView(buildGameManagementCard());
        home.addView(buildQuickActionsCard());
        return home;
    }

    private View buildHomeHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(2), 0, 0, dp(10));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_zx_logo);
        logo.setContentDescription(getString(R.string.app_name));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        lp.rightMargin = dp(12);
        bar.addView(logo, lp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(UiHelper.text(this, getString(R.string.app_name), 21, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView sub = UiHelper.text(this, getString(R.string.header_subtitle), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sub.setPadding(0, dp(2), 0, 0);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub);
        bar.addView(col);

        bar.addView(headerIconBtn(R.drawable.ui_gear, R.string.cd_settings, v -> showRefreshRateSheet(false)));
        bar.addView(headerIconBtn(R.drawable.ui_more, R.string.cd_more, this::showOverflowMenu));
        return bar;
    }

    private FrameLayout headerIconBtn(int iconRes, int cdRes, View.OnClickListener l) {
        FrameLayout btn = new FrameLayout(this);
        btn.setBackground(UiHelper.ripple(this, null, 24));
        btn.setContentDescription(getString(cdRes));
        btn.setFocusable(true);
        btn.setClickable(true);
        btn.setOnClickListener(l);
        btn.addView(UiHelper.icon(this, iconRes, 0xFFE2E8F0, 22),
            new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return btn;
    }

    private void showOverflowMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.menu_check_override);
        menu.getMenu().add(0, 2, 1, R.string.tool_log);
        menu.getMenu().add(0, 3, 2, R.string.menu_setup_guide);
        menu.getMenu().add(0, 4, 3, R.string.menu_app_info);
        menu.getMenu().add(0, 5, 4, R.string.nav_about);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) startActivity(new Intent(this, FpsTesterActivity.class));
            else if (id == 2) switchTab(TAB_STATS);
            else if (id == 3) startActivity(new Intent(this, OnboardingActivity.class));
            else if (id == 4) UiHelper.openAppInfo(this);
            else if (id == 5) switchTab(TAB_ABOUT);
            return true;
        });
        menu.show();
    }

    private View buildRefreshRateCard() {
        LinearLayout card = UiHelper.card(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF172030, UiHelper.COL_SURFACE, 0xFF121824});
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0xFF212D40);
        card.setBackground(UiHelper.ripple(this, bg, 24));
        card.setPadding(dp(14), dp(16), dp(16), dp(16));
        card.setLayoutParams(UiHelper.matchWrap(this, 6));
        card.setOnClickListener(v -> showRefreshRateSheet(false));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setGravity(Gravity.CENTER_VERTICAL);

        // Left column: Circular arc gauge + Status pill
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);

        gaugeView = new RefreshRateGaugeView(this);
        left.addView(gaugeView, new LinearLayout.LayoutParams(dp(146), dp(136)));

        statusPill = new LinearLayout(this);
        statusPill.setOrientation(LinearLayout.HORIZONTAL);
        statusPill.setGravity(Gravity.CENTER);
        statusPill.setPadding(dp(12), dp(6), dp(14), dp(6));

        FrameLayout dotBox = new FrameLayout(this);
        statusPillDot = new View(this);
        dotBox.addView(statusPillDot, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        statusPillIcon = UiHelper.icon(this, R.drawable.ui_check, 0xFF042F2E, 10);
        dotBox.addView(statusPillIcon, new FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(16), dp(16));
        dlp.rightMargin = dp(7);
        statusPill.addView(dotBox, dlp);

        statusPillText = UiHelper.text(this, "", 12.5f, UiHelper.COL_EMERALD_TEXT, UiHelper.TF_BOLD);
        statusPill.addView(statusPillText);

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.topMargin = dp(2);
        left.addView(statusPill, pillLp);

        split.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.47f));

        // Right column: Live FPS, Device, System telemetry
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(12), 0, 0, 0);

        liveFpsValue = addTelemetryRow(right, R.drawable.ui_cpu, UiHelper.COL_PRIMARY, 0xFF172742,
            getString(R.string.dash_live_fps), getString(R.string.dash_fps_measuring), true,
            v -> startActivity(new Intent(this, FpsTesterActivity.class)));

        addTelemetryRow(right, R.drawable.ui_phone, 0xFF94A3B8, 0xFF1D2535,
            getString(R.string.dash_device), FpsApplier.getDeviceName(this), false, null);

        addTelemetryRow(right, R.drawable.ui_os, 0xFF94A3B8, 0xFF1D2535,
            getString(R.string.dash_system), UiHelper.conciseSystemVersion(), false, null);

        split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.53f));
        card.addView(split);
        return card;
    }

    private TextView addTelemetryRow(LinearLayout parent, int iconRes, int iconColor, int badgeBg,
                                     String label, String initialValue, boolean highlight,
                                     View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(7), dp(4), dp(7));
        if (click != null) {
            row.setBackground(UiHelper.ripple(this, null, 12));
            row.setOnClickListener(click);
        }

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(UiHelper.pillBg(this, badgeBg, 0xFF243044, 11));
        badge.addView(UiHelper.icon(this, iconRes, iconColor, 18),
            new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(36));
        blp.rightMargin = dp(11);
        row.addView(badge, blp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(this, label, 11.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));

        TextView val = UiHelper.text(this, initialValue, highlight ? 17.5f : 14f,
            highlight ? UiHelper.COL_PRIMARY : UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setPadding(0, dp(2), 0, 0);
        col.addView(val);

        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
        return val;
    }

    private View buildBackgroundServiceCard() {
        LinearLayout card = UiHelper.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 20), 20));
        card.setPadding(dp(16), dp(14), dp(14), dp(14));
        card.setLayoutParams(UiHelper.matchWrap(this, 12));

        serviceIcon = UiHelper.icon(this, R.drawable.ui_zap, UiHelper.COL_TEAL, 22);
        ((LinearLayout.LayoutParams) serviceIcon.getLayoutParams()).rightMargin = dp(14);
        card.addView(serviceIcon);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        serviceTitle = UiHelper.text(this, "", 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        col.addView(serviceTitle);
        serviceSub = UiHelper.text(this, "", 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        serviceSub.setPadding(0, dp(3), 0, 0);
        col.addView(serviceSub);
        card.addView(col);

        autoSwitch = UiHelper.styledServiceSwitch(this);
        autoSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        autoSwitch.setOnCheckedChangeListener((b, on) -> {
            if (updatingServiceSwitch) return;
            FpsApplier.setAutoEnabled(this, on);
            syncServiceState(on);
            ZXHyperWidget.updateAll(this);
            ZXHyperTileService.requestTileSync(this);
            appendLog("Background override " + (on ? "on" : "off"));
            refreshDashboardState();
            ui.postDelayed(this::refreshDashboardState, 250);
            ui.postDelayed(this::refreshDashboardState, 800);
        });
        card.addView(autoSwitch);
        card.setOnClickListener(v -> autoSwitch.toggle());
        return card;
    }

    private View buildGameManagementCard() {
        LinearLayout card = UiHelper.card(this);
        card.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 22));
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.setLayoutParams(UiHelper.matchWrap(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView gp = UiHelper.icon(this, R.drawable.ui_gamepad, UiHelper.COL_TEXT, 20);
        ((LinearLayout.LayoutParams) gp.getLayoutParams()).rightMargin = dp(10);
        head.addView(gp);

        TextView title = UiHelper.text(this, getString(R.string.game_mgmt_title), 15.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout viewAll = new LinearLayout(this);
        viewAll.setOrientation(LinearLayout.HORIZONTAL);
        viewAll.setGravity(Gravity.CENTER_VERTICAL);
        viewAll.setMinimumHeight(dp(48));
        viewAll.setPadding(dp(10), 0, dp(2), 0);
        viewAll.setBackground(UiHelper.ripple(this, null, 12));
        TextView vat = UiHelper.text(this, getString(R.string.game_mgmt_view_all), 13, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        viewAll.addView(vat);
        ImageView vac = UiHelper.icon(this, R.drawable.ui_chevron, UiHelper.COL_PRIMARY, 16);
        ((LinearLayout.LayoutParams) vac.getLayoutParams()).leftMargin = dp(2);
        viewAll.addView(vac);
        viewAll.setOnClickListener(v -> {
            setGamesFilter(FILTER_ALL);
            switchTab(TAB_GAMES);
        });
        head.addView(viewAll);
        card.addView(head);

        homeGamesEmpty = UiHelper.text(this, "", 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        homeGamesEmpty.setPadding(0, dp(6), 0, dp(10));
        homeGamesEmpty.setVisibility(View.GONE);
        card.addView(homeGamesEmpty);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(8);

        homeGamesRow = new LinearLayout(this);
        homeGamesRow.setOrientation(LinearLayout.HORIZONTAL);
        homeGamesRow.setGravity(Gravity.TOP);
        hsv.addView(homeGamesRow);
        card.addView(hsv, hlp);

        return card;
    }

    private void refreshHomeGames() {
        if (homeGamesRow == null) return;
        homeGamesRow.removeAllViews();

        List<AppEntry> display = new ArrayList<>();
        for (AppEntry e : allApps) {
            if (selectedPackages.contains(e.packageName)) {
                display.add(e);
            }
        }
        if (display.isEmpty()) {
            for (AppEntry e : allApps) {
                if (e.isGame) display.add(e);
            }
        }
        int limit = Math.min(12, display.size());
        if (limit == 0 && !appsLoading) {
            homeGamesEmpty.setText(getString(R.string.game_mgmt_empty, FpsApplier.getEffectiveTargetFps(this)));
            homeGamesEmpty.setVisibility(View.VISIBLE);
        } else {
            homeGamesEmpty.setVisibility(View.GONE);
        }

        for (int i = 0; i < limit; i++) {
            homeGamesRow.addView(buildHomeGameTile(display.get(i)));
        }
        homeGamesRow.addView(buildAddGameTile());
    }

    private View buildHomeGameTile(AppEntry e) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(3), dp(4), dp(3), dp(4));
        tile.setBackground(UiHelper.ripple(this, null, 14));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.rightMargin = dp(6);
        tile.setLayoutParams(tlp);
        tile.setOnClickListener(v -> showGameSheet(e));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(e.icon);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setContentDescription(e.label);
        icon.setClipToOutline(true);
        icon.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
            }
        });
        tile.addView(icon, new LinearLayout.LayoutParams(dp(54), dp(54)));

        TextView name = UiHelper.text(this, e.label, 11.5f, 0xFFE2E8F0, UiHelper.TF_MEDIUM);
        name.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        name.setMaxLines(2);
        name.setMinLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        nlp.topMargin = dp(7);
        tile.addView(name, nlp);

        int fps = resolveGameBadgeFps(e);
        boolean isCapped60 = fps <= 60;
        int pillFill = isCapped60 ? 0xFF182436 : 0xFF163058;
        int pillStroke = isCapped60 ? 0xFF28374E : 0xFF254D8A;
        int pillTextCol = isCapped60 ? 0xFF94A3B8 : 0xFF60A5FA;

        TextView pill = UiHelper.text(this, getString(R.string.game_fps_pill, fps), 10.5f, pillTextCol, UiHelper.TF_BOLD);
        pill.setGravity(Gravity.CENTER);
        pill.setSingleLine(true);
        pill.setPadding(dp(8), dp(4), dp(8), dp(4));
        pill.setBackground(UiHelper.pillBg(this, pillFill, pillStroke, 99));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(5);
        tile.addView(pill, plp);

        return tile;
    }

    private int resolveGameBadgeFps(AppEntry e) {
        int own = FpsApplier.getGameFps(this, e.packageName);
        if (own > 0) {
            return FpsApplier.getEffectiveGameFps(this, e.packageName);
        }
        GameCaps.Info caps = GameCaps.get(e.packageName);
        if (caps != null && caps.cap == GameCaps.MAX_60) {
            return 60;
        }
        return FpsApplier.getEffectiveGameFps(this, e.packageName);
    }

    private View buildAddGameTile() {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(3), dp(4), dp(3), dp(4));
        tile.setBackground(UiHelper.ripple(this, null, 14));
        tile.setContentDescription(getString(R.string.game_mgmt_add));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT);
        tile.setLayoutParams(tlp);
        tile.setOnClickListener(v -> {
            setGamesFilter(FILTER_ALL);
            switchTab(TAB_GAMES);
        });

        FrameLayout plusBox = new FrameLayout(this);
        plusBox.setBackground(UiHelper.pillBg(this, 0xFF1A2232, 0xFF283449, 14));
        plusBox.addView(UiHelper.icon(this, R.drawable.ui_add, 0xFFCBD5E1, 24),
            new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        tile.addView(plusBox, new LinearLayout.LayoutParams(dp(54), dp(54)));

        TextView label = UiHelper.text(this, getString(R.string.game_mgmt_add), 11.5f, 0xFFCBD5E1, UiHelper.TF_MEDIUM);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(7);
        tile.addView(label, llp);

        return tile;
    }

    private View buildQuickActionsCard() {
        LinearLayout container = UiHelper.card(this);
        container.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 22));
        container.setPadding(dp(10), dp(10), dp(10), dp(10));
        container.setLayoutParams(UiHelper.matchWrap(this, 12));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(quickTile(R.drawable.ui_bars, UiHelper.COL_PRIMARY, 0xFF172B47,
            R.string.qa_refresh_title, R.string.qa_refresh_sub, true,
            v -> showRefreshRateSheet(false)));
        row1.addView(quickTile(R.drawable.ui_gamepad, 0xFFA78BFA, 0xFF251E42,
            R.string.qa_profiles_title, R.string.qa_profiles_sub, false,
            v -> {
                setGamesFilter(FILTER_GAMES);
                switchTab(TAB_GAMES);
            }));
        container.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(8), 0, 0);
        row2.addView(quickTile(R.drawable.ui_puzzle, UiHelper.COL_TEAL, 0xFF132D28,
            R.string.qa_tools_title, R.string.qa_tools_sub, true,
            v -> switchTab(TAB_STATS)));
        row2.addView(quickTile(R.drawable.ui_info, UiHelper.COL_WARN, 0xFF2E2414,
            R.string.qa_about_title, R.string.qa_about_sub, false,
            v -> switchTab(TAB_ABOUT)));
        container.addView(row2);

        return container;
    }

    private View quickTile(int iconRes, int iconColor, int badgeBg, int titleRes, int subRes,
                           boolean rightMargin, View.OnClickListener l) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setMinimumHeight(dp(70));
        tile.setPadding(dp(11), dp(12), dp(8), dp(12));
        tile.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this, 0xFF192130, 0xFF232E41, 16), 16));
        tile.setOnClickListener(l);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(UiHelper.pillBg(this, badgeBg, 0, 11));
        badge.addView(UiHelper.icon(this, iconRes, iconColor, 18),
            new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(34), dp(34));
        blp.rightMargin = dp(10);
        tile.addView(badge, blp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = UiHelper.text(this, getString(titleRes), 12.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);

        TextView s = UiHelper.text(this, getString(subRes), 10.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        s.setPadding(0, dp(3), 0, 0);
        col.addView(s);
        tile.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chev = UiHelper.icon(this, R.drawable.ui_chevron, 0xFF64748B, 14);
        ((LinearLayout.LayoutParams) chev.getLayoutParams()).leftMargin = dp(4);
        tile.addView(chev);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.rightMargin = dp(8);
        tile.setLayoutParams(lp);
        return tile;
    }

    private void refreshDashboardState() {
        int activeHz = FpsApplier.getEffectiveTargetFps(this);
        int maxHz = FpsApplier.getMaxSupportedFps(this);
        if (gaugeView != null) {
            gaugeView.setRefreshRate(activeHz, maxHz, true);
        }

        boolean pkFound = FpsApplier.isPowerKeeperInstalled(this);
        boolean autoEnabled = FpsApplier.isAutoEnabled(this);
        boolean svcRunning = Auto120Service.isRunning();

        if (statusPill != null) {
            if (!pkFound) {
                styleStatusPill(getString(R.string.chip_pk_missing), UiHelper.COL_WARN, 0xFF2B2112, 0xFF573E18, false);
            } else if (autoEnabled) {
                styleStatusPill(getString(R.string.chip_active), UiHelper.COL_EMERALD_TEXT, 0xFF12322C, 0xFF1F544A, true);
            } else {
                styleStatusPill(getString(R.string.chip_manual), UiHelper.COL_PRIMARY, 0xFF11263B, 0xFF1F476E, false);
            }
        }

        if (autoSwitch != null && autoSwitch.isChecked() != autoEnabled) {
            updatingServiceSwitch = true;
            autoSwitch.setChecked(autoEnabled);
            updatingServiceSwitch = false;
        }

        if (serviceTitle != null && serviceSub != null && serviceIcon != null) {
            if (!autoEnabled) {
                serviceTitle.setText(R.string.service_paused_title);
                serviceSub.setText(R.string.service_paused_sub);
                serviceIcon.setImageTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_MUTED));
            } else if (svcRunning) {
                serviceTitle.setText(R.string.service_active_title);
                serviceSub.setText(R.string.service_active_sub);
                serviceIcon.setImageTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_TEAL));
            } else {
                serviceTitle.setText(R.string.service_starting_title);
                serviceSub.setText(R.string.service_starting_sub);
                serviceIcon.setImageTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_PRIMARY));
            }
        }

        refreshHomeGames();
    }

    private void styleStatusPill(String text, int accent, int bgFill, int stroke, boolean showCheck) {
        statusPill.setBackground(UiHelper.pillBg(this, bgFill, stroke, 99));
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(accent);
        statusPillDot.setBackground(dot);
        statusPillIcon.setVisibility(showCheck ? View.VISIBLE : View.GONE);
        statusPillText.setText(text);
        statusPillText.setTextColor(accent);
    }

    private void updateLiveFpsDisplay(float fps) {
        if (liveFpsValue == null) return;
        if (fps <= 0f) {
            liveFpsValue.setText(R.string.dash_fps_measuring);
            return;
        }
        String num = String.format(Locale.US, "%.1f", fps);
        String full = num + " FPS";
        SpannableStringBuilder ssb = new SpannableStringBuilder(full);
        ssb.setSpan(new RelativeSizeSpan(0.72f), num.length(), full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ssb.setSpan(new ForegroundColorSpan(0xFF60A5FA), num.length(), full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        liveFpsValue.setText(ssb);
    }

    // ---------------------------------------------------------------- refresh rate settings sheet

    private void showRefreshRateSheet(boolean startVerificationImmediately) {
        if (rateSheetDialog != null && rateSheetDialog.isShowing()) {
            rateSheetDialog.dismiss();
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = UiHelper.text(this, getString(R.string.sheet_rate_title), 19, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheetHzBadge = UiHelper.chip(this, "", UiHelper.COL_PRIMARY);
        head.addView(sheetHzBadge);
        content.addView(head);

        sheetCaption = UiHelper.text(this, getString(R.string.main_caption), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sheetCaption.setLineSpacing(dp(3), 1f);
        sheetCaption.setPadding(0, dp(8), 0, dp(14));
        content.addView(sheetCaption);

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        sheetSegments.clear();
        for (int fps : FpsApplier.selectableRates(this)) {
            TextView s = UiHelper.text(this, String.valueOf(fps), 15, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            s.setGravity(Gravity.CENTER);
            s.setTag(fps);
            s.setOnClickListener(v -> {
                if (FpsApplier.isRateLocked(this, fps)) {
                    v.performHapticFeedback(HapticFeedbackConstants.REJECT);
                    Toast.makeText(this, getString(R.string.rate_locked,
                        FpsApplier.getSystemRefreshSetting(this), fps), Toast.LENGTH_LONG).show();
                    return;
                }
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (check != null) {
                    check.cancel();
                    check = null;
                }
                if (fps > 120) {
                    Toast.makeText(this, getString(R.string.main_caption_high, fps),
                        Toast.LENGTH_LONG).show();
                }
                FpsApplier.setTargetFps(this, fps);
                updateSheetSegments();
                refreshDashboardState();
                if (FpsApplier.isAutoEnabled(this)) syncServiceState(true);
                applyNow(true, "Target " + fps + "Hz");
                ZXHyperTileService.requestTileSync(this);
            });
            seg.addView(s, new LinearLayout.LayoutParams(0, dp(44), 1f));
            sheetSegments.add(s);
        }
        content.addView(seg);

        sheetApplyBtn = UiHelper.button(this, "", R.drawable.ui_zap, true, v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            applyNow(false, "Manual tap");
            startCheck();
        });
        ((LinearLayout.LayoutParams) sheetApplyBtn.getLayoutParams()).topMargin = dp(14);
        content.addView(sheetApplyBtn);

        sheetCheckBox = new LinearLayout(this);
        sheetCheckBox.setOrientation(LinearLayout.VERTICAL);
        sheetCheckBox.setVisibility(View.GONE);
        content.addView(sheetCheckBox, UiHelper.matchWrap(this, 12));

        sheetLastApplied = UiHelper.text(this, lastAppliedSummary, 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        sheetLastApplied.setGravity(Gravity.CENTER);
        sheetLastApplied.setPadding(0, dp(10), 0, dp(10));
        content.addView(sheetLastApplied, UiHelper.matchWrap(this, 0));

        content.addView(UiHelper.divider(this, 0));

        Switch addSwitch = UiHelper.styledSwitch(this);
        addSwitch.setChecked(FpsApplier.isAutoAddGamesEnabled(this));
        LinearLayout addRow = UiHelper.row(this, R.drawable.ui_gamepad, 0xFF818CF8,
            getString(R.string.set_add_title), getString(R.string.set_add_sub), addSwitch, null);
        addRow.setOnClickListener(v -> addSwitch.toggle());
        addRow.setBackground(UiHelper.ripple(this, null, 14));
        addSwitch.setOnCheckedChangeListener((b, on) -> {
            FpsApplier.setAutoAddGamesEnabled(this, on);
            if (on) {
                selectedPackages = FpsApplier.syncInstalledGames(this);
                applyNow(false, "Auto-add on");
                loadInstalledAppsAsync();
            } else {
                appendLog("Auto-add games off");
            }
        });
        content.addView(addRow);
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_settings, UiHelper.COL_PRIMARY,
            getString(R.string.stats_display_settings), getString(R.string.stats_display_settings_sub),
            null, v -> UiHelper.openDisplaySettings(this)));

        rateSheetDialog = UiHelper.sheet(this, content);
        rateSheetDialog.setOnDismissListener(d -> {
            if (check != null) {
                check.cancel();
                check = null;
            }
            sheetApplyBtn = null;
            sheetCheckBox = null;
            sheetLastApplied = null;
            sheetHzBadge = null;
            sheetCaption = null;
            sheetSegments.clear();
            if (currentTab == TAB_HOME && liveSampler != null) {
                liveSampler.start();
            }
        });

        updateSheetSegments();
        rateSheetDialog.show();
        if (startVerificationImmediately) {
            applyNow(false, "Manual tap");
            startCheck();
        }
    }

    private void updateSheetSegments() {
        int active = FpsApplier.getEffectiveTargetFps(this);
        if (sheetHzBadge != null) {
            int count = selectedPackages != null ? selectedPackages.size() : 0;
            String appCount = getResources().getQuantityString(R.plurals.apps_count, count, count);
            UiHelper.setChip(this, sheetHzBadge, active + " Hz \u00B7 " + appCount, UiHelper.COL_PRIMARY);
        }
        if (checkResultTarget != active && sheetCheckBox != null) {
            checkResultTarget = 0;
            sheetCheckBox.setVisibility(View.GONE);
        }
        for (TextView s : sheetSegments) {
            int rate = (Integer) s.getTag();
            boolean on = rate == active;
            boolean locked = FpsApplier.isRateLocked(this, rate);
            s.setText(locked ? "\uD83D\uDD12 " + rate : String.valueOf(rate));
            s.setTextColor(on ? UiHelper.COL_ON_PRIMARY : locked ? UiHelper.COL_DIM : UiHelper.COL_MUTED);
            s.setBackground(on
                ? UiHelper.gradientBg(this, 12, UiHelper.COL_PRIMARY, 0xFF818CF8)
                : UiHelper.ripple(this, null, 12));
        }
        if (sheetCaption != null) {
            sheetCaption.setText(active > 120 ? getString(R.string.main_caption_high, active)
                : getString(R.string.main_caption));
            sheetCaption.setTextColor(active > 120 ? UiHelper.COL_WARN : UiHelper.COL_MUTED);
        }
        resetSheetApplyButton();
    }

    // ---------------------------------------------------------------- health & updates

    private void updateHealth() {
        if (healthSlot == null) return;
        healthSlot.removeAllViews();
        if (FpsApplier.isSystemRefreshTooLow(this)) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_refresh_title, R.string.health_refresh_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.health_open_display), UiHelper.COL_WARN,
                v -> UiHelper.openDisplaySettings(this)));
            TextView title = (TextView) ((LinearLayout) card.getChildAt(0)).getChildAt(1);
            title.setText(getString(R.string.health_refresh_title, FpsApplier.getSystemRefreshSetting(this)));
            healthSlot.addView(card);
        } else if (UpdateChecker.available(this) != null && !UpdateChecker.isSnoozed(this)) {
            healthSlot.addView(updateBanner(UpdateChecker.available(this)));
        } else if (serviceWasKilled) {
            healthSlot.addView(healthCard(R.string.health_killed_title, R.string.health_killed_body, () -> {
                serviceWasKilled = false;
                updateHealth();
            }));
        } else if (!batteryDismissed && FpsApplier.isAutoEnabled(this) && !UiHelper.isBatteryUnrestricted(this)) {
            healthSlot.addView(healthCard(R.string.health_battery_title, R.string.health_battery_body, () -> {
                batteryDismissed = true;
                updateHealth();
            }));
        }
    }

    private void checkForUpdate() {
        UpdateChecker.checkAsync(this, () -> {
            if (isFinishing() || isDestroyed()) return;
            updateHealth();
            String v = UpdateChecker.available(this);
            if (v != null && FpsApplier.isOnboarded(this) && UpdateChecker.shouldPrompt(this, v)) {
                UpdateChecker.markPrompted(this, v);
                getWindow().getDecorView().post(() -> {
                    if (!isFinishing() && !isDestroyed()) showUpdateSheet(v);
                });
            }
        });
    }

    private void openUpdate() {
        UiHelper.openUrl(this, UpdateChecker.downloadUrl(this));
        Toast.makeText(this, getString(R.string.upd_install_hint), Toast.LENGTH_LONG).show();
    }

    private View updateBanner(String v) {
        LinearLayout card = UiHelper.card(this);
        card.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.1f),
            UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f), 20));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = UiHelper.icon(this, R.drawable.ui_refresh, UiHelper.COL_PRIMARY, 20);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        head.addView(ic);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(this, getString(R.string.upd_banner_title, v), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView sub = UiHelper.text(this, getString(R.string.upd_kept), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sub.setPadding(0, dp(4), 0, 0);
        col.addView(sub);
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, dp(12), 0, 0);
        TextView now = actionChip(getString(R.string.upd_now), UiHelper.COL_PRIMARY, v2 -> openUpdate());
        now.setTextColor(UiHelper.COL_ON_PRIMARY);
        now.setBackground(UiHelper.ripple(this, UiHelper.gradientBg(this, 99, UiHelper.COL_PRIMARY, 0xFF818CF8), 99));
        actions.addView(now);
        actions.addView(actionChip(getString(R.string.upd_whats_new), UiHelper.COL_PRIMARY, v2 -> showUpdateSheet(v)));
        actions.addView(actionChip(getString(R.string.upd_later), UiHelper.COL_MUTED, v2 -> {
            UpdateChecker.snooze(this);
            updateHealth();
        }));
        card.addView(actions);
        return card;
    }

    private void showUpdateSheet(String v) {
        final Dialog[] holder = new Dialog[1];
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(UiHelper.gradientBg(this, 18, UiHelper.COL_PRIMARY, 0xFF818CF8));
        badge.addView(UiHelper.icon(this, R.drawable.ui_refresh, UiHelper.COL_ON_PRIMARY, 26),
            new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        c.addView(badge, new LinearLayout.LayoutParams(dp(54), dp(54)));

        TextView t = UiHelper.text(this, getString(R.string.upd_title), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setPadding(0, dp(16), 0, dp(4));
        c.addView(t);
        c.addView(UiHelper.text(this, getString(R.string.upd_versions, v, FpsApplier.appVersion(this)),
            14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));

        String[] notes = UpdateChecker.notes(this);
        if (notes.length > 0) {
            TextView wn = UiHelper.overline(this, getString(R.string.upd_whats_new), UiHelper.COL_DIM);
            wn.setPadding(0, dp(18), 0, dp(4));
            c.addView(wn);
            for (String n : notes) {
                LinearLayout row = new LinearLayout(this);
                row.setPadding(0, dp(6), 0, 0);
                TextView dot = UiHelper.text(this, "\u2022", 15, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
                row.addView(dot, new LinearLayout.LayoutParams(dp(18), ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView nt = UiHelper.text(this, n, 14, UiHelper.COL_TEXT, UiHelper.TF_REGULAR);
                nt.setLineSpacing(dp(2), 1f);
                row.addView(nt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                c.addView(row);
            }
        }

        TextView kept = UiHelper.text(this, getString(R.string.upd_kept), 13, UiHelper.COL_TEAL, UiHelper.TF_MEDIUM);
        kept.setPadding(0, dp(18), 0, 0);
        c.addView(kept);

        TextView now = UiHelper.button(this, getString(R.string.upd_now), R.drawable.ui_refresh, true, x -> {
            holder[0].dismiss();
            openUpdate();
        });
        ((LinearLayout.LayoutParams) now.getLayoutParams()).topMargin = dp(20);
        c.addView(now);
        TextView later = UiHelper.button(this, getString(R.string.upd_later), 0, false, x -> holder[0].dismiss());
        ((LinearLayout.LayoutParams) later.getLayoutParams()).topMargin = dp(6);
        c.addView(later);
        holder[0] = UiHelper.sheet(this, c);
        holder[0].show();
    }

    private View healthCard(int titleRes, int bodyRes, Runnable onDismiss) {
        LinearLayout card = UiHelper.card(this);
        card.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_WARN, 0.08f),
            UiHelper.alpha(UiHelper.COL_WARN, 0.35f), 20));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_WARN, 20);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        head.addView(ic);
        head.addView(UiHelper.text(this, getString(titleRes), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);
        TextView body = UiHelper.text(this, getString(bodyRes), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        body.setLineSpacing(dp(3), 1f);
        body.setPadding(dp(30), dp(8), 0, dp(12));
        card.addView(body);
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(dp(30), 0, 0, 0);
        actions.addView(actionChip(getString(R.string.health_fix_battery), UiHelper.COL_WARN,
            v -> UiHelper.requestBatteryExemption(this)));
        actions.addView(actionChip(getString(R.string.health_autostart), UiHelper.COL_WARN,
            v -> UiHelper.openAutostart(this)));
        actions.addView(actionChip(getString(R.string.health_dismiss), UiHelper.COL_MUTED, v -> {
            if (onDismiss != null) onDismiss.run();
        }));
        card.addView(actions);
        return card;
    }

    private TextView actionChip(String label, int color, View.OnClickListener l) {
        TextView c = UiHelper.text(this, label, 13, color, UiHelper.TF_BOLD);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(12), 0, dp(12), 0);
        c.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this, 0, UiHelper.alpha(color, 0.4f), 99), 99));
        c.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.rightMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    // ---------------------------------------------------------------- games tab

    private View buildAppsSection() {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        head.setPadding(dp(4), dp(4), dp(4), 0);
        TextView title = UiHelper.text(this, getString(R.string.apps_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        selectedCountText = UiHelper.text(this, "", 13, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        head.addView(selectedCountText);
        sec.addView(head);

        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 18));
        search.setPadding(dp(16), 0, dp(12), 0);
        search.setLayoutParams(UiHelper.matchWrap(this, 12));
        search.addView(UiHelper.icon(this, R.drawable.ui_search, UiHelper.COL_DIM, 18));
        EditText box = new EditText(this);
        box.setHint(getString(R.string.search_hint));
        box.setHintTextColor(UiHelper.COL_DIM);
        box.setTextColor(UiHelper.COL_TEXT);
        box.setTextSize(14.5f);
        box.setSingleLine(true);
        box.setBackground(null);
        box.setPadding(dp(12), dp(14), 0, dp(14));
        box.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refreshList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        search.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sec.addView(search);

        LinearLayout chips = new LinearLayout(this);
        chips.setLayoutParams(UiHelper.matchWrap(this, 12));
        String[] names = {getString(R.string.filter_all), getString(R.string.filter_selected), getString(R.string.filter_games)};
        for (int i = 0; i < 3; i++) {
            final int f = i;
            TextView c = UiHelper.text(this, names[i], 13, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(14), 0, dp(14), 0);
            c.setOnClickListener(v -> setGamesFilter(f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.rightMargin = dp(8);
            chips.addView(c, lp);
            filterChips[i] = c;
        }
        sec.addView(chips);

        LinearLayout note = new LinearLayout(this);
        note.setGravity(Gravity.CENTER_VERTICAL);
        note.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_WARN, 0.07f),
            UiHelper.alpha(UiHelper.COL_WARN, 0.3f), 14));
        note.setPadding(dp(12), dp(10), dp(12), dp(10));
        note.setLayoutParams(UiHelper.matchWrap(this, 12));
        ImageView ni = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_WARN, 16);
        ((LinearLayout.LayoutParams) ni.getLayoutParams()).rightMargin = dp(10);
        note.addView(ni);
        TextView nt = UiHelper.text(this, getString(R.string.limit_note_short), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        nt.setLineSpacing(dp(2), 1f);
        note.addView(nt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sec.addView(note);
        sec.addView(buildFaqCard());

        listCard = UiHelper.card(this);
        listCard.setPadding(dp(14), dp(4), dp(14), dp(4));
        emptyText = UiHelper.text(this, getString(R.string.loading_apps), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(0, dp(28), 0, dp(28));
        listCard.addView(emptyText, UiHelper.matchWrap(this, 0));
        sec.addView(listCard);

        TextView hint = UiHelper.text(this,
            getString(R.string.tip_keep_running),
            12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(6), dp(14), dp(6), dp(6));
        sec.addView(hint);

        updateFilterChips();
        return sec;
    }

    private void setGamesFilter(int f) {
        filter = f;
        updateFilterChips();
        refreshList();
    }

    private View buildFaqCard() {
        faqSlot = new LinearLayout(this);
        faqSlot.setOrientation(LinearLayout.VERTICAL);
        faqSlot.setLayoutParams(UiHelper.matchWrap(this, 12));
        fillFaq(false);
        return faqSlot;
    }

    private void fillFaq(boolean open) {
        if (faqSlot == null) return;
        faqSlot.removeAllViews();
        List<FaqData.Item> qa = FaqData.items();
        if (qa.isEmpty()) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.05f),
            UiHelper.alpha(UiHelper.COL_PRIMARY, 0.25f), 18));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(13), dp(14), dp(13));
        head.setBackground(UiHelper.ripple(this, null, 18));
        ImageView hi = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_PRIMARY, 18);
        ((LinearLayout.LayoutParams) hi.getLayoutParams()).rightMargin = dp(10);
        head.addView(hi);
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(UiHelper.text(this, getString(R.string.faq_title), 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
        TextView hs = UiHelper.text(this, getString(R.string.faq_sub, qa.size()), 12, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        hs.setPadding(0, dp(3), 0, 0);
        ht.addView(hs);
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = UiHelper.icon(this, R.drawable.ui_chevron, UiHelper.COL_MUTED, 18);
        chev.setRotation(open ? 270 : 90);
        head.addView(chev);
        card.addView(head);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(14), 0, dp(14), dp(8));
        list.setVisibility(open ? View.VISIBLE : View.GONE);
        for (FaqData.Item item : qa) {
            list.addView(UiHelper.divider(this, 0));
            list.addView(UiHelper.faqItem(this, item));
        }
        list.addView(UiHelper.divider(this, 0));
        TextView more = UiHelper.text(this, getString(R.string.faq_more), 13, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        more.setPadding(0, dp(12), 0, dp(6));
        more.setOnClickListener(v -> UiHelper.openUrl(this, UiHelper.GITHUB_REPO_URL + "#readme"));
        list.addView(more);
        card.addView(list);

        head.setOnClickListener(v -> {
            boolean show = list.getVisibility() != View.VISIBLE;
            list.setVisibility(show ? View.VISIBLE : View.GONE);
            chev.animate().rotation(show ? 270 : 90).setDuration(180).start();
        });
        faqSlot.addView(card);
    }

    private void updateFilterChips() {
        int games = 0;
        int selected = 0;
        for (AppEntry e : allApps) {
            if (inGamesFilter(e)) games++;
            if (selectedPackages.contains(e.packageName)) selected++;
        }
        if (allApps.isEmpty()) selected = selectedPackages.size();
        int[] counts = {allApps.size(), selected, games};
        String[] names = {getString(R.string.filter_all), getString(R.string.filter_selected), getString(R.string.filter_games)};
        for (int i = 0; i < 3; i++) {
            TextView c = filterChips[i];
            boolean on = i == filter;
            c.setText(allApps.isEmpty() ? names[i] : names[i] + "  " + counts[i]);
            c.setTextColor(on ? UiHelper.COL_PRIMARY : UiHelper.COL_MUTED);
            c.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.14f) : UiHelper.COL_SURFACE,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f) : UiHelper.COL_OUTLINE, 99), 99));
        }
        selectedCountText.setText(getString(R.string.apps_selected, selected));
    }

    private Drawable smallIcon(Drawable d) {
        int px = dp(48);
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, px, px);
        d.draw(c);
        return new BitmapDrawable(getResources(), b);
    }

    private void loadInstalledAppsAsync() {
        if (appsLoading) return;
        appsLoading = true;
        appsLoadFailed = false;
        refreshList();
        new Thread(() -> {
            List<AppEntry> list = new ArrayList<>();
            boolean failed = false;
            try {
                PackageManager pm = getPackageManager();
                Set<String> seen = new HashSet<>();
                Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo entry : pm.queryIntentActivities(launcher, 0)) {
                    if (entry.activityInfo == null) continue;
                    ApplicationInfo ai = entry.activityInfo.applicationInfo;
                    if (ai == null || getPackageName().equals(ai.packageName) || !seen.add(ai.packageName)) continue;
                    list.add(new AppEntry(pm.getApplicationLabel(ai).toString(), ai.packageName,
                        smallIcon(pm.getApplicationIcon(ai)),
                        FpsApplier.isGameApp(ai) || GameCaps.get(ai.packageName) != null));
                }
            } catch (RuntimeException ex) {
                Log.w(AppConfig.LOG_TAG, "Could not load installed apps", ex);
                failed = true;
            }
            boolean loadFailed = failed;
            ui.post(() -> {
                if (isDestroyed()) return;
                appsLoading = false;
                appsLoadFailed = loadFailed;
                if (!loadFailed) {
                    list.sort((a, b) -> {
                        boolean aSelected = selectedPackages.contains(a.packageName);
                        boolean bSelected = selectedPackages.contains(b.packageName);
                        if (aSelected != bSelected) return aSelected ? -1 : 1;
                        if (a.isGame != b.isGame) return a.isGame ? -1 : 1;
                        return a.label.compareToIgnoreCase(b.label);
                    });
                    allApps.clear();
                    allApps.addAll(list);
                }
                updateFilterChips();
                refreshList();
                refreshHomeGames();
            });
        }).start();
    }

    private boolean inGamesFilter(AppEntry e) {
        return e.isGame || selectedPackages.contains(e.packageName);
    }

    private void refreshList() {
        if (listCard == null) return;
        listCard.removeAllViews();
        int shown = 0;
        for (AppEntry e : allApps) {
            if (filter == FILTER_SELECTED && !selectedPackages.contains(e.packageName)) continue;
            if (filter == FILTER_GAMES && !inGamesFilter(e)) continue;
            if (!query.isEmpty()
                && !e.label.toLowerCase(Locale.ROOT).contains(query)
                && !e.packageName.toLowerCase(Locale.ROOT).contains(query)) continue;
            if (e.row == null) buildRow(e);
            if (shown > 0) listCard.addView(UiHelper.divider(this, 56));
            if (e.row.getParent() != null) ((ViewGroup) e.row.getParent()).removeView(e.row);
            listCard.addView(e.row);
            shown++;
        }
        if (shown == 0) {
            int message = appsLoading ? R.string.loading_apps
                : allApps.isEmpty() ? R.string.no_installed_apps : R.string.no_match;
            emptyText.setText(getString(appsLoadFailed ? R.string.apps_load_failed : message));
            listCard.addView(emptyText);
        }
        if (appsLoadFailed || (!appsLoading && allApps.isEmpty())) {
            listCard.addView(actionChip(getString(R.string.check_retry), UiHelper.COL_PRIMARY,
                v -> loadInstalledAppsAsync()));
        }
    }

    private void buildRow(AppEntry e) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), dp(2), dp(12));
        row.setBackground(UiHelper.ripple(this, null, 14));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(42), dp(42));
        ip.rightMargin = dp(14);
        row.addView(iv, ip);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = UiHelper.text(this, e.label, 15.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);

        TextView pkg = UiHelper.text(this, "", 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        pkg.setSingleLine(true);
        pkg.setEllipsize(TextUtils.TruncateAt.END);
        pkg.setPadding(0, dp(5), 0, 0);
        col.addView(pkg);
        e.sub = pkg;
        bindSub(e);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView settings = UiHelper.icon(this, R.drawable.ui_settings, UiHelper.COL_MUTED, 20);
        settings.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        settings.setPadding(dp(14), dp(14), dp(14), dp(14));
        settings.setBackground(UiHelper.ripple(this, null, 12));
        settings.setContentDescription(getString(R.string.game_settings_label, e.label));
        settings.setFocusable(true);
        settings.setOnClickListener(v -> showGameSheet(e));
        row.addView(settings);

        FrameLayout check = new FrameLayout(this);
        ImageView tick = UiHelper.icon(this, R.drawable.ui_check, UiHelper.COL_ON_PRIMARY, 16);
        check.addView(tick, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(26), dp(26));
        cp.leftMargin = dp(12);
        row.addView(check, cp);

        e.row = row;
        e.check = check;
        e.settings = settings;
        styleCheck(e, false);

        row.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showGameSheet(e);
            return true;
        });

        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            boolean nowOn = !selectedPackages.contains(e.packageName);
            if (nowOn) selectedPackages.add(e.packageName);
            else selectedPackages.remove(e.packageName);
            FpsApplier.setPackageIgnored(this, e.packageName, !nowOn);
            FpsApplier.savePackages(this, selectedPackages);
            appendLog((nowOn ? "Added " : "Removed ") + e.packageName);
            styleCheck(e, true);
            updateFilterChips();
            refreshHomeGames();
            applyNow(true, "Selection updated");
        });
    }

    private void bindSub(AppEntry e) {
        if (e.sub == null) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        GameCaps.Info caps = GameCaps.get(e.packageName);
        String tag = null;
        int tagColor = UiHelper.COL_TEAL;
        if (caps != null) {
            if (caps.cap == GameCaps.MAX_60) {
                tag = getString(R.string.tag_60);
                tagColor = UiHelper.COL_WARN;
            } else if (caps.cap == GameCaps.MAX_90) {
                tag = getString(R.string.tag_90);
                tagColor = UiHelper.COL_PRIMARY;
            } else {
                tag = getString(R.string.tag_120);
            }
        } else if (e.isGame) {
            tag = getString(R.string.tag_game);
        }
        if (tag != null) {
            sb.append(tag);
            sb.setSpan(new ForegroundColorSpan(tagColor), 0, tag.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, tag.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append("  \u00B7  ");
        }
        int own = FpsApplier.getGameFps(this, e.packageName);
        if (own > 0) {
            int st = sb.length();
            sb.append(own + "Hz");
            sb.setSpan(new ForegroundColorSpan(UiHelper.COL_TEXT), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append("  \u00B7  ");
        }
        sb.append(e.packageName);
        e.sub.setText(sb);
    }

    // ---------------------------------------------------------------- game sheet

    private void showGameSheet(AppEntry e) {
        GameCaps.Info caps = GameCaps.get(e.packageName);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(48), dp(48));
        ip.rightMargin = dp(14);
        head.addView(iv, ip);
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.addView(UiHelper.text(this, e.label, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView tagLine = UiHelper.text(this, "", 12.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        tagLine.setPadding(0, dp(4), 0, 0);
        if (e.sub != null) {
            tagLine.setText(e.sub.getText());
        } else {
            tagLine.setText(e.packageName);
        }
        tagLine.setSingleLine(true);
        tagLine.setEllipsize(TextUtils.TruncateAt.END);
        hc.addView(tagLine);
        head.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(head);

        TextView tip = UiHelper.text(this, caps != null ? caps.note : getString(R.string.dlg_tip_unknown),
            14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(16), 0, 0);
        c.addView(tip);

        TextView rateLabel = UiHelper.overline(this, getString(R.string.dlg_rate_title), UiHelper.COL_DIM);
        rateLabel.setPadding(dp(2), dp(22), 0, dp(10));
        c.addView(rateLabel);
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        List<TextView> opts = new ArrayList<>();
        int[] rates = FpsApplier.selectableRates(this);
        int[] values = new int[rates.length + 1];
        values[0] = 0;
        System.arraycopy(rates, 0, values, 1, rates.length);
        for (int val : values) {
            String label = val == 0 ? getString(R.string.dlg_rate_default, FpsApplier.getTargetFps(this)) : String.valueOf(val);
            TextView o = UiHelper.text(this, label, 13.5f, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setSingleLine(true);
            o.setTag(val);
            o.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                FpsApplier.setGameFps(this, e.packageName, val);
                styleOptions(opts, val);
                bindSub(e);
                if (e.sub != null) tagLine.setText(e.sub.getText());
                refreshHomeGames();
                Toast.makeText(this, val == 0
                    ? getString(R.string.game_rate_default, e.label)
                    : getString(R.string.game_rate_saved, e.label, val), Toast.LENGTH_SHORT).show();
                appendLog(e.packageName + " rate " + (val == 0 ? "default" : val + "Hz"));
                if (selectedPackages.contains(e.packageName)) applyNow(false, "Game rate");
            });
            seg.addView(o, new LinearLayout.LayoutParams(0, dp(40), val == 0 ? 1.9f : 1f));
            opts.add(o);
        }
        styleOptions(opts, FpsApplier.getGameFps(this, e.packageName));
        c.addView(seg, UiHelper.matchWrap(this, 0));

        TextView report = UiHelper.button(this, getString(R.string.check_game_help), R.drawable.ui_gauge, false, v -> {
            holder[0].dismiss();
            showGameCheck(e);
        });
        ((LinearLayout.LayoutParams) report.getLayoutParams()).topMargin = dp(20);
        c.addView(report);
        TextView close = UiHelper.button(this, getString(R.string.dlg_close), 0, false, v -> holder[0].dismiss());
        close.setBackground(UiHelper.ripple(this, null, 18));
        close.setTextColor(UiHelper.COL_MUTED);
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(4);
        c.addView(close);

        holder[0] = UiHelper.sheet(this, c);
        holder[0].show();
    }

    private void styleOptions(List<TextView> opts, int selected) {
        for (TextView o : opts) {
            boolean on = (Integer) o.getTag() == selected;
            o.setTextColor(on ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_MUTED);
            o.setBackground(on ? UiHelper.gradientBg(this, 12, UiHelper.COL_PRIMARY, 0xFF818CF8)
                : UiHelper.ripple(this, null, 12));
        }
    }

    private void pickGameToCheck() {
        List<AppEntry> candidates = new ArrayList<>();
        for (AppEntry entry : allApps) {
            if (selectedPackages.contains(entry.packageName)) candidates.add(entry);
        }
        if (candidates.isEmpty()) {
            if (rateSheetDialog != null && rateSheetDialog.isShowing()) rateSheetDialog.dismiss();
            switchTab(TAB_GAMES);
            return;
        }
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = candidates.get(i).label;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(R.string.check_game_help)
            .setItems(labels, (dialog, index) -> showGameCheck(candidates.get(index)))
            .setNegativeButton(R.string.check_browse_apps, (dialog, which) -> {
                if (rateSheetDialog != null && rateSheetDialog.isShowing()) rateSheetDialog.dismiss();
                switchTab(TAB_GAMES);
            })
            .show();
    }

    private void showGameCheck(AppEntry e) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(UiHelper.text(this, e.label, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        boolean selected = selectedPackages.contains(e.packageName);
        TextView summary = UiHelper.text(this, gameRequestStatus(e), 14, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        summary.setLineSpacing(dp(4), 1f);
        content.addView(summary, UiHelper.matchWrap(this, 12));
        FpsApplier.SentRequest sent = FpsApplier.lastRequest(e.packageName);
        int guidance = !selected ? R.string.game_check_select_guide
            : !FpsApplier.isPowerKeeperInstalled(this) ? R.string.pk_not_found_long
            : sent == null ? R.string.game_check_apply_guide : R.string.game_check_play_guide;
        content.addView(UiHelper.text(this, getString(guidance), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR),
            UiHelper.matchWrap(this, 10));
        Dialog dialog = UiHelper.sheet(this, content);
        content.addView(UiHelper.button(this, getString(R.string.dlg_report), R.drawable.ui_flag, true, v -> {
            dialog.dismiss();
            showReportSheet(e);
        }), UiHelper.matchWrap(this, 16));
        dialog.show();
    }

    private String gameRequestStatus(AppEntry e) {
        boolean selected = selectedPackages.contains(e.packageName);
        FpsApplier.SentRequest sent = FpsApplier.lastRequest(e.packageName);
        String status = selected
            ? getString(R.string.game_check_selected, FpsApplier.getEffectiveGameFps(this, e.packageName))
            : getString(R.string.game_check_unselected);
        if (sent == null) return status + "\n" + getString(R.string.game_check_no_request);
        long elapsed = (SystemClock.elapsedRealtime() - sent.sentAt) / 1000;
        return status + "\n" + getString(R.string.game_check_last_request, sent.rate, elapsed);
    }

    private void showReportSheet(AppEntry e) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        TextView q = UiHelper.text(this, getString(R.string.report_q, e.label), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        q.setPadding(dp(2), 0, 0, dp(16));
        c.addView(q);
        int[] labels = {R.string.report_yes, R.string.report_no, R.string.report_unsure};
        String[] results = {"Works above 60", "Stuck at 60", "Not sure"};
        int[] icons = {R.drawable.ui_check, R.drawable.ui_flag, R.drawable.ui_info};
        for (int i = 0; i < 3; i++) {
            final String result = results[i];
            TextView b = UiHelper.button(this, getString(labels[i]), icons[i], i == 0, v -> {
                holder[0].dismiss();
                openGameReport(e, result);
            });
            if (i > 0) ((LinearLayout.LayoutParams) b.getLayoutParams()).topMargin = dp(10);
            c.addView(b);
        }
        holder[0] = UiHelper.sheet(this, c);
        holder[0].show();
    }

    private void openGameReport(AppEntry e, String result) {
        String gameVer = "?";
        try {
            gameVer = getPackageManager().getPackageInfo(e.packageName, 0).versionName;
        } catch (Exception ignored) {
        }
        GameCaps.Info caps = GameCaps.get(e.packageName);
        String title = (e.isGame ? "[Game] " : "[App] ") + e.label + " - " + result + " - " + FpsApplier.getDeviceName(this)
            + " (" + FpsApplier.romRegion() + ")";
        String body = "### Game\n" + e.label + " (`" + e.packageName + "` v" + gameVer + ")\n"
            + "Listed as: " + (caps == null ? "not in list" : caps.cap + " max") + "\n"
            + gameRequestStatus(e) + "\n\n"
            + "### Result\n" + result + "\n\n"
            + "### Device\n```\n" + FpsApplier.deviceReport(this) + "\n```\n\n"
            + "### Notes\n- FPS options shown in the game:\n- Selected FPS option, graphics preset and game mode:"
            + "\n- Observed gameplay FPS and measurement tool:\n- Low immediately or drops after a few minutes?:\n"
            + "- " + AppConfig.APP_NAME + " display test: " + (checkResultTarget > 0
                ? String.format(Locale.US, "requested %d Hz | display %d Hz | %s test %.1f FPS",
                    checkResultTarget, checkDisplayHz, AppConfig.APP_NAME, checkMeasuredFps)
                : "not run for current target") + "\n"
            + FpsApplier.backgroundReport(this);
        try {
            UiHelper.openUrl(this, UiHelper.GITHUB_REPO_URL + "/issues/new?title="
                + URLEncoder.encode(title, "UTF-8") + "&body=" + URLEncoder.encode(body, "UTF-8"));
        } catch (Exception ex) {
            UiHelper.openUrl(this, UiHelper.GITHUB_REPO_URL + "/issues/new/choose");
        }
    }

    private void styleCheck(AppEntry e, boolean animate) {
        boolean on = selectedPackages.contains(e.packageName);
        e.settings.setVisibility(e.isGame || on ? View.VISIBLE : View.GONE);
        GradientDrawable d;
        if (on) {
            d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{UiHelper.COL_PRIMARY, 0xFF818CF8});
        } else {
            d = new GradientDrawable();
            d.setColor(0);
            d.setStroke(dp(2), 0xFF323B4E);
        }
        d.setShape(GradientDrawable.OVAL);
        e.check.setBackground(d);
        e.check.getChildAt(0).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        if (animate) {
            e.check.setScaleX(0.7f);
            e.check.setScaleY(0.7f);
            e.check.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(new OvershootInterpolator(2.5f)).start();
        }
    }

    // ---------------------------------------------------------------- apply & check

    private void syncServiceState(boolean enabled) {
        Intent svc = new Intent(this, Auto120Service.class);
        if (enabled) startForegroundService(svc);
        else stopService(svc);
    }

    private void applyNow(boolean animateBtn, String reason) {
        FpsApplier.ApplyResult res = FpsApplier.apply120Hz(this, selectedPackages);
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        lastAppliedSummary = res.powerKeeperFound
            ? getString(R.string.last_sent, res.fps, res.count, ts)
            : getString(R.string.pk_not_found_long);
        if (sheetLastApplied != null) {
            sheetLastApplied.setText(lastAppliedSummary);
        }

        String preview = "";
        if (!res.packages.isEmpty()) {
            int show = Math.min(2, res.packages.size());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < show; i++) {
                if (i > 0) sb.append(", ");
                sb.append(res.packages.get(i));
            }
            if (res.packages.size() > show) sb.append(" +").append(res.packages.size() - show);
            preview = " [" + sb + "]";
        }
        appendLog(reason + ": " + res.fps + "Hz \u2192 " + res.count + " apps"
            + (res.powerKeeperFound ? "" : " (PowerKeeper missing)") + preview);

        if (animateBtn) animateSheetApplyButton(res);
        refreshDashboardState();
        ZXHyperWidget.updateAll(this);
    }

    private void animateSheetApplyButton(FpsApplier.ApplyResult res) {
        if (sheetApplyBtn == null) return;
        ui.removeCallbacks(resetBtnRunnable);
        sheetApplyBtn.animate().cancel();
        sheetApplyBtn.setScaleX(0.96f);
        sheetApplyBtn.setScaleY(0.96f);
        sheetApplyBtn.animate().scaleX(1f).scaleY(1f).setDuration(240)
            .setInterpolator(new DecelerateInterpolator()).start();
        if (res.powerKeeperFound) {
            sheetApplyBtn.setText(getString(R.string.btn_sent, res.fps, res.count));
            setSheetButtonIcon(R.drawable.ui_check);
            sheetApplyBtn.setBackground(UiHelper.ripple(this,
                UiHelper.gradientBg(this, 18, UiHelper.COL_TEAL, 0xFF5EEAD4), 18));
        } else {
            sheetApplyBtn.setText(getString(R.string.btn_pk_not_found));
            sheetApplyBtn.setBackground(UiHelper.ripple(this,
                UiHelper.gradientBg(this, 18, UiHelper.COL_WARN, 0xFFFCD34D), 18));
        }
        ui.postDelayed(resetBtnRunnable, 1500);
    }

    /** Lightweight passive Choreographer sampler that measures real screen FPS on the Home dashboard. */
    private final class LiveFpsSampler implements Choreographer.FrameCallback {
        private final long[] dts = new long[180];
        private int count = 0;
        private long lastNs = 0L;
        private long lastReportNs = 0L;
        private boolean active = false;

        void start() {
            if (active) return;
            active = true;
            count = 0;
            lastNs = 0L;
            lastReportNs = 0L;
            Choreographer.getInstance().postFrameCallback(this);
        }

        void stop() {
            if (!active) return;
            active = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (!active) return;
            if (lastNs > 0L) {
                long dt = frameTimeNanos - lastNs;
                if (dt > 1_000_000L && dt < 250_000_000L) {
                    if (count < dts.length) {
                        dts[count++] = dt;
                    } else {
                        System.arraycopy(dts, 1, dts, 0, dts.length - 1);
                        dts[dts.length - 1] = dt;
                    }
                }
            }
            lastNs = frameTimeNanos;
            if (lastReportNs == 0L) {
                lastReportNs = frameTimeNanos;
            } else if (frameTimeNanos - lastReportNs >= 700_000_000L && count >= 8) {
                lastReportNs = frameTimeNanos;
                long[] sample = Arrays.copyOf(dts, count);
                Arrays.sort(sample);
                float fps = 1_000_000_000f / sample[sample.length / 2];
                updateLiveFpsDisplay(fps);
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private final class OverrideCheck implements Choreographer.FrameCallback {
        final int fps;
        final long[] dts = new long[600];
        int n = 0;
        long last = 0, start = 0;
        boolean done = false;
        ValueAnimator anim;

        OverrideCheck(int fps) {
            this.fps = fps;
        }

        void begin() {
            if (liveSampler != null) liveSampler.stop();
            FpsApplier.applyTargetFps(MainActivity.this, Collections.singleton(getPackageName()), fps);
            setWindowRate(fps);
            ui.removeCallbacks(resetBtnRunnable);
            if (sheetApplyBtn != null) {
                sheetApplyBtn.setText(getString(R.string.check_running, fps));
                setSheetButtonIcon(R.drawable.ui_gauge);
                ClipDrawable fill = new ClipDrawable(
                    UiHelper.gradientBg(MainActivity.this, 18, UiHelper.COL_PRIMARY, 0xFF818CF8), Gravity.START,
                    ClipDrawable.HORIZONTAL);
                sheetApplyBtn.setBackground(new LayerDrawable(new Drawable[]{
                    UiHelper.gradientBg(MainActivity.this, 18, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f), UiHelper.alpha(0xFF818CF8, 0.45f)), fill}));
                anim = ValueAnimator.ofInt(0, 10000);
                anim.setDuration(2400);
                anim.addUpdateListener(a -> fill.setLevel((Integer) a.getAnimatedValue()));
                anim.start();
            }
            Choreographer.getInstance().postFrameCallback(this);
        }

        void cancel() {
            done = true;
            if (anim != null) anim.cancel();
            Choreographer.getInstance().removeFrameCallback(this);
            setWindowRate(0);
        }

        @Override
        public void doFrame(long t) {
            if (done) return;
            if (start == 0) start = t;
            if (t - start > 700_000_000L && last != 0) {
                long dt = t - last;
                if (dt > 0 && dt < 250_000_000L && n < dts.length) dts[n++] = dt;
            }
            last = t;
            if (t - start >= 2_300_000_000L) {
                Display display = getWindowManager().getDefaultDisplay();
                int displayHz = Math.round(display.getMode().getRefreshRate());
                cancel();
                float measured = 0;
                if (n >= 10) {
                    long[] s = Arrays.copyOf(dts, n);
                    Arrays.sort(s);
                    measured = 1_000_000_000f / s[n / 2];
                }
                onCheckDone(fps, displayHz, measured);
                return;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void setWindowRate(int fps) {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = 0;
            lp.preferredRefreshRate = 0;
            if (fps > 0) {
                Display d = getWindowManager().getDefaultDisplay();
                Display.Mode cur = d.getMode();
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && Math.round(m.getRefreshRate()) == fps) {
                        lp.preferredDisplayModeId = m.getModeId();
                    }
                }
                lp.preferredRefreshRate = fps;
            }
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    private void startCheck() {
        if (check != null) {
            check.cancel();
            check = null;
        }
        checkResultTarget = 0;
        updateSheetSegments();
        int fps = FpsApplier.getEffectiveTargetFps(this);
        if (!FpsApplier.isPowerKeeperInstalled(this)) return;
        check = new OverrideCheck(fps);
        check.begin();
    }

    private void onCheckDone(int fps, int displayHz, float measured) {
        check = null;
        boolean verified = displayHz >= fps - 1 && measured >= fps * 0.95f;
        appendLog(String.format(Locale.US, "Check %dHz: display %dHz, %s test %.1f FPS",
            fps, displayHz, AppConfig.APP_NAME, measured));
        resetSheetApplyButton();
        if (measured > 0f) {
            updateLiveFpsDisplay(measured);
        }

        checkResultTarget = fps;
        checkDisplayHz = displayHz;
        checkMeasuredFps = measured;

        if (sheetCheckBox == null) return;
        int accent = verified ? UiHelper.COL_TEAL : UiHelper.COL_WARN;
        sheetCheckBox.removeAllViews();
        sheetCheckBox.setPadding(dp(14), dp(14), dp(14), dp(6));
        sheetCheckBox.setBackground(UiHelper.pillBg(this, UiHelper.alpha(accent, 0.07f),
            UiHelper.alpha(accent, 0.30f), 16));

        TextView heading = UiHelper.text(this, verified ? getString(R.string.check_verified)
            : getString(R.string.check_fail_title_unknown, fps), 15, accent, UiHelper.TF_BOLD);
        Drawable icon = getDrawable(verified ? R.drawable.ui_check : R.drawable.ui_info).mutate();
        icon.setTint(accent);
        icon.setBounds(0, 0, dp(16), dp(16));
        heading.setCompoundDrawablesRelative(icon, null, null, null);
        heading.setCompoundDrawablePadding(dp(8));
        sheetCheckBox.addView(heading, UiHelper.matchWrap(this, 0));

        TextView details = UiHelper.text(this, getString(R.string.check_result_modes, fps, displayHz)
            + "\n" + (measured > 0 ? getString(R.string.check_measured, measured)
                : getString(R.string.check_measurement_missing)),
            13, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        details.setLineSpacing(dp(4), 1f);
        sheetCheckBox.addView(details, UiHelper.matchWrap(this, 8));

        boolean refreshLow = FpsApplier.isRateLocked(this, fps);
        int bodyRes = verified ? R.string.check_result_scope
            : refreshLow ? R.string.check_fail_refresh : R.string.check_fail_body;
        TextView body = UiHelper.text(this, getString(bodyRes), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        body.setLineSpacing(dp(3), 1f);
        sheetCheckBox.addView(body, UiHelper.matchWrap(this, 8));

        if (!verified) {
            if (refreshLow) addCheckAction(R.string.health_open_display, v -> UiHelper.openDisplaySettings(this));
            else addCheckAction(R.string.check_report, v -> reportCheck(fps, displayHz, measured));
        }
        addCheckAction(R.string.check_game_help, v -> pickGameToCheck());
        sheetCheckBox.setVisibility(View.VISIBLE);
    }

    private void addCheckAction(int label, View.OnClickListener onClick) {
        if (sheetCheckBox == null) return;
        TextView action = UiHelper.text(this, getString(label), 13, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        action.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        action.setMinHeight(dp(48));
        action.setPadding(0, dp(8), 0, dp(8));
        action.setBackground(UiHelper.ripple(this, null, 8));
        action.setOnClickListener(onClick);
        sheetCheckBox.addView(action, UiHelper.matchWrap(this, 0));
    }

    private void reportCheck(int fps, int displayHz, float measured) {
        try {
            String title = "[Compatibility] " + Build.MANUFACTURER + " " + Build.MODEL
                + " (" + Build.DEVICE + ") - Apply check: " + Math.round(measured) + " FPS at " + fps + "Hz";
            String body = "### Device & check result\n```\n" + FpsApplier.deviceReport(this) + "\n"
                + String.format(Locale.US, "Apply check: requested %dHz | display mode %dHz | %s test %.1f FPS (median)",
                    fps, displayHz, AppConfig.APP_NAME, measured)
                + "\n```\n\n### Games tested & notes\n- Autostart ON & Battery saver = No restrictions?\n- Games tested:\n"
                + FpsApplier.backgroundReport(this);
            UiHelper.openUrl(this, UiHelper.GITHUB_REPO_URL + "/issues/new?title="
                + URLEncoder.encode(title, "UTF-8") + "&body=" + URLEncoder.encode(body, "UTF-8"));
        } catch (Exception e) {
            UiHelper.openUrl(this, UiHelper.GITHUB_REPO_URL + "/issues/new/choose");
        }
    }

    private void resetSheetApplyButton() {
        if (sheetApplyBtn == null) return;
        sheetApplyBtn.setText(getString(R.string.btn_apply, FpsApplier.getEffectiveTargetFps(this)));
        setSheetButtonIcon(R.drawable.ui_zap);
        UiHelper.styleButton(this, sheetApplyBtn, true);
    }

    private void setSheetButtonIcon(int res) {
        if (sheetApplyBtn == null) return;
        Drawable d = getDrawable(res).mutate();
        d.setTint(UiHelper.COL_ON_PRIMARY);
        d.setBounds(0, 0, dp(18), dp(18));
        sheetApplyBtn.setCompoundDrawables(d, null, null, null);
    }

    private void appendLog(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logLines.addLast(ts + "  " + msg);
        while (logLines.size() > 8) logLines.removeFirst();
        if (statsHelper != null) {
            statsHelper.setLogContent(TextUtils.join("\n", logLines));
        }
    }

    private int dp(float v) {
        return UiHelper.dp(this, v);
    }
}
