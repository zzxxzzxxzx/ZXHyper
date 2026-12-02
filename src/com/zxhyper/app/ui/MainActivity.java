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
import android.graphics.drawable.ColorDrawable;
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
import android.util.TypedValue;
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
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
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

        AppEntry(String label, String packageName, Drawable icon, boolean isGame) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isGame = isGame;
        }
    }

    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<AppEntry> filteredApps = new ArrayList<>();
    private boolean appsLoading;
    private boolean appsLoadFailed;
    private Set<String> selectedPackages;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable resetBtnRunnable = this::resetSheetApplyButton;
    private final Runnable hideUndoRunnable = this::hideUndoBanner;
    private final Deque<String> logLines = new ArrayDeque<>();
    private final List<TextView> sheetSegments = new ArrayList<>();
    private final TextView[] filterChips = new TextView[3];

    private static final String STATE_TAB = "active_tab";

    // Navigation & tab roots
    private int currentTab = -1;
    private ScrollView homeScroll;
    private ScrollView statsScroll;
    private ScrollView aboutScroll;
    private View homeTabView;
    private View statsTabView;
    private View gamesTabView;
    private View aboutTabView;
    private StatisticsTabHelper statsHelper;
    private AboutTabHelper aboutHelper;
    private final View[] navItems = new View[4];
    private final FrameLayout[] navCapsules = new FrameLayout[4];
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];

    // Home dashboard widgets
    private LinearLayout healthSlot;
    private RefreshRateGaugeView gaugeView;
    private TextView liveFpsValue;
    private FpsGraphView fpsGraphView;
    private FrameLayout serviceBadge;
    private ImageView serviceBadgeIcon;
    private TextView serviceTitle;
    private TextView serviceSub;
    private Switch autoSwitch;
    private HorizontalScrollView homeGamesScroll;
    private LinearLayout homeGamesRow;
    private TextView homeGamesEmpty;
    private TextView smartGameModeStatus;
    private TextView smartGameModeSub;
    private FrameLayout smartGameModeBadge;

    // Rate settings & game profile sheet widgets (bound while sheet is open)
    private Dialog rateSheetDialog;
    private Dialog gameSheetDialog;
    private Runnable refreshSmartGameModeUi;
    private TextView sheetHzBadge;
    private TextView sheetCaption;
    private TextView sheetApplyBtn;
    private TextView sheetLastApplied;
    private LinearLayout sheetCheckBox;

    // Games tab widgets
    private ListView gamesListView;
    private GamesAdapter gamesAdapter;
    private EditText searchInput;
    private TextView clearSearchBtn;
    private TextView selectedCountText;
    private LinearLayout emptyStateCard;
    private ProgressBar loadingSpinner;
    private TextView emptyText;
    private TextView emptyActionBtn;
    private LinearLayout faqSlot;
    private LinearLayout undoBanner;
    private TextView undoBannerText;
    private String lastRemovedPkg;
    private String lastRemovedLabel;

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
        selectedPackages = FpsApplier.syncInstalledGames(this);
        if (FpsApplier.pruneUninstalledPackages(this)) {
            selectedPackages = FpsApplier.loadPackages(this);
        }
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

        FrameLayout tabContainer = new FrameLayout(this);
        tabContainer.setBackgroundColor(UiHelper.COL_BG);

        int maxContentWidth = getResources().getConfiguration().screenWidthDp >= 600
            ? dp(560) : ViewGroup.LayoutParams.MATCH_PARENT;

        homeTabView = buildHomeTab();
        statsTabView = statsHelper.build(() -> showRefreshRateSheet(true));
        gamesTabView = buildAppsSection();
        aboutTabView = aboutHelper.build();

        homeScroll = buildScrollTab(homeTabView, maxContentWidth);
        statsScroll = buildScrollTab(statsTabView, maxContentWidth);
        aboutScroll = buildScrollTab(aboutTabView, maxContentWidth);

        FrameLayout.LayoutParams fullMatch = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        tabContainer.addView(homeScroll, fullMatch);
        tabContainer.addView(statsScroll, fullMatch);

        FrameLayout.LayoutParams gamesLp = new FrameLayout.LayoutParams(
            maxContentWidth, ViewGroup.LayoutParams.MATCH_PARENT);
        gamesLp.gravity = Gravity.CENTER_HORIZONTAL;
        tabContainer.addView(gamesTabView, gamesLp);
        tabContainer.addView(aboutScroll, fullMatch);

        root.addView(tabContainer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View bottomNav = buildBottomNav();
        root.addView(bottomNav);
        setContentView(root);
        UiHelper.setupEdgeToEdge(this);
        applyEdgeInsets(root, tabContainer, bottomNav);

        int initialTab = savedInstanceState != null
            ? savedInstanceState.getInt(STATE_TAB, TAB_HOME) : TAB_HOME;
        if (initialTab < TAB_HOME || initialTab > TAB_ABOUT) initialTab = TAB_HOME;
        switchTab(initialTab, false);

        refreshDashboardState();
        applyNow(false, "App started");
        syncServiceState(FpsApplier.isAutoEnabled(this));
        FpsApplier.pingActiveUser(this);
        loadInstalledAppsAsync();
        GameCaps.refreshAsync(this, this::rebindTags);
        FaqData.refreshAsync(this, () -> fillFaq(false));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab >= TAB_HOME ? currentTab : TAB_HOME);
    }

    private ScrollView buildScrollTab(View content, int maxContentWidth) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(UiHelper.COL_BG);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            maxContentWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        sv.addView(content, lp);
        return sv;
    }

    private void applyEdgeInsets(View root, View tabContainer, View bottomNav) {
        int side = dp(16);
        int extraTop = dp(10);
        int bottomPad = dp(18);
        int initTop = dp(24) + extraTop;

        homeTabView.setPadding(side, initTop, side, bottomPad);
        statsTabView.setPadding(side, initTop, side, bottomPad);
        aboutTabView.setPadding(side, initTop, side, bottomPad);
        if (gamesListView != null) {
            gamesListView.setPadding(side, initTop, side, bottomPad);
        }
        bottomNav.setPadding(0, dp(8), 0, dp(6));

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            int leftInset;
            int rightInset;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                topInset = sys.top;
                bottomInset = sys.bottom;
                leftInset = sys.left;
                rightInset = sys.right;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
                leftInset = insets.getSystemWindowInsetLeft();
                rightInset = insets.getSystemWindowInsetRight();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        topInset = Math.max(topInset, cutout.getSafeInsetTop());
                        leftInset = Math.max(leftInset, cutout.getSafeInsetLeft());
                        rightInset = Math.max(rightInset, cutout.getSafeInsetRight());
                        bottomInset = Math.max(bottomInset, cutout.getSafeInsetBottom());
                    }
                }
            }
            int topPad = topInset + extraTop;
            tabContainer.setPadding(leftInset, 0, rightInset, 0);
            homeTabView.setPadding(side, topPad, side, bottomPad);
            statsTabView.setPadding(side, topPad, side, bottomPad);
            aboutTabView.setPadding(side, topPad, side, bottomPad);
            if (gamesListView != null) {
                gamesListView.setPadding(side, topPad, side, bottomPad);
            }
            bottomNav.setPadding(leftInset, dp(8), rightInset, dp(6) + bottomInset);
            return insets;
        });
        root.requestApplyInsets();
    }

    @Override
    protected void onResume() {
        super.onResume();
        selectedPackages = FpsApplier.syncInstalledGames(this);
        if (FpsApplier.pruneUninstalledPackages(this)) {
            selectedPackages = FpsApplier.loadPackages(this);
        }
        if (!allApps.isEmpty() && !appsLoading) {
            loadInstalledAppsAsync();
        }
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
        ui.removeCallbacks(hideUndoRunnable);
        if (liveSampler != null) liveSampler.stop();
        refreshSmartGameModeUi = null;
        if (gameSheetDialog != null && gameSheetDialog.isShowing()) {
            gameSheetDialog.dismiss();
        }
        if (rateSheetDialog != null && rateSheetDialog.isShowing()) {
            rateSheetDialog.dismiss();
        }
        allApps.clear();
        filteredApps.clear();
        if (gamesAdapter != null) gamesAdapter.notifyDataSetChanged();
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
        if (gamesAdapter != null) gamesAdapter.notifyDataSetChanged();
        refreshHomeGames();
        appendLog("Game list updated (v" + GameCaps.version() + ")");
    }

    // ---------------------------------------------------------------- navigation

    private View buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);

        float topR = dp(18);
        float[] radii = {topR, topR, topR, topR, 0f, 0f, 0f, 0f};
        GradientDrawable borderLayer = new GradientDrawable();
        borderLayer.setColor(0xFF1B2B46);
        borderLayer.setCornerRadii(radii);
        GradientDrawable fillLayer = new GradientDrawable();
        fillLayer.setColor(0xFF0B1220);
        fillLayer.setCornerRadii(radii);
        LayerDrawable navBg = new LayerDrawable(new Drawable[]{borderLayer, fillLayer});
        navBg.setLayerInset(1, 0, Math.max(1, dp(1)), 0, 0);
        bar.setBackground(navBg);
        bar.setElevation(dp(8));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), 0, dp(8), 0);

        int[] icons = {
            R.drawable.ui_nav_home,
            R.drawable.ui_nav_stats,
            R.drawable.ui_nav_games,
            R.drawable.ui_nav_about
        };
        int[] labels = {R.string.nav_home, R.string.nav_stats, R.string.nav_games, R.string.nav_about};

        for (int i = 0; i < 4; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(52));
            item.setPadding(dp(2), dp(4), dp(2), dp(4));
            item.setBackground(UiHelper.ripple(this, null, 18));
            item.setContentDescription(getString(labels[i]));
            item.setFocusable(true);
            item.setClickable(true);
            item.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                switchTab(tab, true);
            });
            navItems[i] = item;

            FrameLayout capsule = new FrameLayout(this);
            navCapsules[i] = capsule;
            ImageView iv = UiHelper.icon(this, icons[i], 0xFF7D8CA3, 20);
            navIcons[i] = iv;
            capsule.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
            item.addView(capsule, new LinearLayout.LayoutParams(dp(50), dp(28)));

            TextView tv = UiHelper.text(this, getString(labels[i]), 11.5f, 0xFF7D8CA3, UiHelper.TF_MEDIUM);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setAutoSizeTextTypeUniformWithConfiguration(10, 12, 1, TypedValue.COMPLEX_UNIT_SP);
            tv.setPadding(dp(2), dp(4), dp(2), 0);
            navLabels[i] = tv;
            item.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        int maxNavWidth = getResources().getConfiguration().screenWidthDp >= 600
            ? dp(560) : ViewGroup.LayoutParams.MATCH_PARENT;
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            maxNavWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.gravity = Gravity.CENTER_HORIZONTAL;
        bar.addView(row, rowLp);
        return bar;
    }

    private View tabRootFor(int tab) {
        switch (tab) {
            case TAB_STATS: return statsScroll;
            case TAB_GAMES: return gamesTabView;
            case TAB_ABOUT: return aboutScroll;
            default: return homeScroll;
        }
    }

    private void switchTab(int tab) {
        switchTab(tab, true);
    }

    private void switchTab(int tab, boolean animate) {
        if (tab == currentTab) {
            scrollTabToTop(tab);
            return;
        }
        currentTab = tab;

        View target = tabRootFor(tab);
        for (int i = 0; i < 4; i++) {
            View root = tabRootFor(i);
            if (root == null) continue;
            root.animate().cancel();
            if (i == tab) {
                root.setVisibility(View.VISIBLE);
                if (animate) {
                    root.setAlpha(0.76f);
                    root.setTranslationY(dp(6));
                    root.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(140)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
                } else {
                    root.setAlpha(1f);
                    root.setTranslationY(0f);
                }
            } else {
                root.setAlpha(1f);
                root.setTranslationY(0f);
                root.setVisibility(View.GONE);
            }
        }

        for (int i = 0; i < 4; i++) {
            boolean active = i == tab;
            int iconColor = active ? UiHelper.COL_CYAN : 0xFF7D8CA3;
            int labelColor = active ? UiHelper.COL_PRIMARY : 0xFF7D8CA3;
            if (navItems[i] != null) {
                navItems[i].setSelected(active);
            }
            navIcons[i].setImageTintList(android.content.res.ColorStateList.valueOf(iconColor));
            navLabels[i].setTextColor(labelColor);
            navLabels[i].setTypeface(active ? UiHelper.TF_BOLD : UiHelper.TF_MEDIUM);
            if (navCapsules[i] != null) {
                navCapsules[i].animate().cancel();
                if (active) {
                    navCapsules[i].setBackground(UiHelper.pillBg(this,
                        UiHelper.alpha(UiHelper.COL_PRIMARY, 0.16f),
                        UiHelper.alpha(UiHelper.COL_CYAN, 0.34f), 99));
                    if (animate) {
                        navCapsules[i].setScaleX(0.88f);
                        navCapsules[i].setAlpha(0.7f);
                        navCapsules[i].animate()
                            .scaleX(1f)
                            .alpha(1f)
                            .setDuration(150)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                    } else {
                        navCapsules[i].setScaleX(1f);
                        navCapsules[i].setAlpha(1f);
                    }
                } else {
                    navCapsules[i].setBackground(null);
                    navCapsules[i].setScaleX(1f);
                    navCapsules[i].setAlpha(1f);
                }
            }
        }

        if (tab == TAB_HOME) {
            refreshDashboardState();
            if (liveSampler != null && check == null) liveSampler.start();
        } else {
            if (liveSampler != null) liveSampler.stop();
            if (tab == TAB_STATS && statsHelper != null) {
                statsHelper.refresh();
                statsHelper.setLogContent(TextUtils.join("\n", logLines));
            } else if (tab == TAB_GAMES) {
                updateFilterChips();
                refreshList();
            }
        }
    }

    private void scrollTabToTop(int tab) {
        if (tab == TAB_GAMES) {
            if (gamesListView != null && gamesListView.getFirstVisiblePosition() > 0) {
                gamesListView.smoothScrollToPosition(0);
            }
            return;
        }
        View view = tabRootFor(tab);
        if (view instanceof ScrollView && view.getScrollY() > 0) {
            ((ScrollView) view).smoothScrollTo(0, 0);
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
        home.addView(buildDeviceInfoRow());
        home.addView(buildSmartGameModeCard());
        home.addView(buildBackgroundServiceCard());
        home.addView(buildGameManagementCard());
        home.addView(buildQuickActionsCard());
        return home;
    }

    private View buildHomeHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(2), 0, 0, dp(12));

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
        TextView sub = UiHelper.text(this, getString(R.string.header_subtitle), 12.5f, 0xFF9FB0C7, UiHelper.TF_REGULAR);
        sub.setPadding(0, dp(2), 0, 0);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sub);
        bar.addView(col);

        bar.addView(headerIconBtn(R.drawable.ui_gear, R.string.cd_settings, v -> showSettingsSheet()));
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

    private View buildRefreshRateCard() {
        LinearLayout card = UiHelper.card(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF102444, 0xFF0E1729, 0xFF0B1322});
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), 0xFF223F6B);
        card.setBackground(bg);
        card.setPadding(dp(12), dp(14), dp(14), dp(14));
        card.setLayoutParams(UiHelper.matchWrap(this, 0));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setGravity(Gravity.CENTER_VERTICAL);

        // Left column: Circular Display Refresh Rate arc gauge + caption
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.setPadding(dp(4), dp(4), dp(4), dp(4));
        left.setBackground(UiHelper.ripple(this, null, 18));
        left.setContentDescription(getString(R.string.dash_display_refresh_rate));
        left.setOnClickListener(v -> showRefreshRateSheet(false));

        gaugeView = new RefreshRateGaugeView(this);
        left.addView(gaugeView, new LinearLayout.LayoutParams(dp(134), dp(126)));

        TextView rateCaption = UiHelper.text(this, getString(R.string.dash_display_refresh_rate),
            12f, 0xFFB6C3D8, UiHelper.TF_MEDIUM);
        rateCaption.setGravity(Gravity.CENTER);
        rateCaption.setSingleLine(true);
        rateCaption.setEllipsize(TextUtils.TruncateAt.END);
        rateCaption.setPadding(0, dp(2), 0, dp(2));
        left.addView(rateCaption);

        split.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.49f));

        // Vertical separator
        View sep = new View(this);
        sep.setBackgroundColor(0xFF21324D);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(112));
        slp.leftMargin = dp(6);
        slp.rightMargin = dp(12);
        split.addView(sep, slp);

        // Right column: Separate real FPS readout + live sparkline graph
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setPadding(dp(4), dp(6), dp(4), dp(6));
        right.setBackground(UiHelper.ripple(this, null, 16));
        right.setContentDescription(getString(R.string.dash_fps_label));
        right.setOnClickListener(v -> startActivity(new Intent(this, FpsTesterActivity.class)));

        TextView fpsLabel = UiHelper.text(this, getString(R.string.dash_fps_label),
            13f, 0xFFA5B4CB, UiHelper.TF_MEDIUM);
        right.addView(fpsLabel);

        liveFpsValue = UiHelper.text(this, getString(R.string.dash_fps_measuring),
            27f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        liveFpsValue.setSingleLine(true);
        liveFpsValue.setAutoSizeTextTypeUniformWithConfiguration(18, 27, 1, TypedValue.COMPLEX_UNIT_SP);
        liveFpsValue.setPadding(0, dp(4), 0, 0);
        right.addView(liveFpsValue, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fpsGraphView = new FpsGraphView(this);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        glp.topMargin = dp(10);
        right.addView(fpsGraphView, glp);

        split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.51f));
        card.addView(split);
        return card;
    }

    private View buildBackgroundServiceCard() {
        LinearLayout card = UiHelper.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xFF0E1729, 0xFF111C30});
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), 0xFF202E44);
        card.setBackground(UiHelper.ripple(this, cardBg, 20));
        card.setPadding(dp(16), dp(13), dp(14), dp(13));
        card.setLayoutParams(UiHelper.matchWrap(this, 12));

        serviceBadge = new FrameLayout(this);
        serviceBadge.setBackground(UiHelper.pillBg(this, 0xFF0E9F6E, 0xFF34D399, 99));
        serviceBadgeIcon = UiHelper.icon(this, R.drawable.ui_check, Color.WHITE, 20);
        serviceBadge.addView(serviceBadgeIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(42), dp(42));
        blp.rightMargin = dp(14);
        card.addView(serviceBadge, blp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        serviceTitle = UiHelper.text(this, "", 15.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        serviceTitle.setMaxLines(2);
        serviceTitle.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(serviceTitle);
        serviceSub = UiHelper.text(this, "", 12.5f, 0xFF9FB0C7, UiHelper.TF_REGULAR);
        serviceSub.setMaxLines(2);
        serviceSub.setEllipsize(TextUtils.TruncateAt.END);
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
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF0E1729, 0xFF10192A});
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), 0xFF1F2D43);
        card.setBackground(cardBg);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setLayoutParams(UiHelper.matchWrap(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView gp = UiHelper.icon(this, R.drawable.ui_gamepad, UiHelper.COL_PRIMARY, 20);
        ((LinearLayout.LayoutParams) gp.getLayoutParams()).rightMargin = dp(10);
        head.addView(gp);

        TextView title = UiHelper.text(this, getString(R.string.my_games_title), 15.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout viewAll = new LinearLayout(this);
        viewAll.setOrientation(LinearLayout.HORIZONTAL);
        viewAll.setGravity(Gravity.CENTER_VERTICAL);
        viewAll.setMinimumHeight(dp(48));
        viewAll.setPadding(dp(10), 0, dp(2), 0);
        viewAll.setBackground(UiHelper.ripple(this, null, 12));
        TextView vat = UiHelper.text(this, getString(R.string.game_mgmt_view_all), 13, 0xFFB6C3D8, UiHelper.TF_MEDIUM);
        viewAll.addView(vat);
        ImageView vac = UiHelper.icon(this, R.drawable.ui_chevron, 0xFF94A3B8, 15);
        ((LinearLayout.LayoutParams) vac.getLayoutParams()).leftMargin = dp(2);
        viewAll.addView(vac);
        viewAll.setOnClickListener(v -> {
            boolean hasGames = false;
            for (AppEntry e : allApps) {
                if (e.isGame) {
                    hasGames = true;
                    break;
                }
            }
            setGamesFilter(hasGames ? FILTER_GAMES : FILTER_ALL);
            switchTab(TAB_GAMES);
        });
        head.addView(viewAll);
        card.addView(head);

        homeGamesEmpty = UiHelper.text(this, "", 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        homeGamesEmpty.setPadding(0, dp(6), 0, dp(8));
        homeGamesEmpty.setVisibility(View.GONE);
        card.addView(homeGamesEmpty);

        homeGamesScroll = new HorizontalScrollView(this);
        homeGamesScroll.setHorizontalScrollBarEnabled(false);
        homeGamesScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        homeGamesScroll.setFillViewport(true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(6);

        homeGamesRow = new LinearLayout(this);
        homeGamesRow.setOrientation(LinearLayout.HORIZONTAL);
        homeGamesRow.setGravity(Gravity.TOP);
        homeGamesScroll.addView(homeGamesRow, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(homeGamesScroll, hlp);

        return card;
    }

    private void refreshHomeGames() {
        if (homeGamesRow == null) return;
        homeGamesRow.removeAllViews();

        List<AppEntry> display = new ArrayList<>();
        for (AppEntry e : allApps) {
            if (e.isGame && selectedPackages.contains(e.packageName)) {
                display.add(e);
            }
        }
        for (AppEntry e : allApps) {
            if (!e.isGame && selectedPackages.contains(e.packageName)) {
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
            homeGamesEmpty.setText(R.string.my_games_empty);
            homeGamesEmpty.setVisibility(View.VISIBLE);
        } else {
            homeGamesEmpty.setVisibility(View.GONE);
        }

        boolean fitFour = limit > 0 && limit <= 4;
        if (homeGamesScroll != null) {
            homeGamesScroll.setFillViewport(fitFour);
        }
        for (int i = 0; i < limit; i++) {
            homeGamesRow.addView(buildHomeGameTile(display.get(i), fitFour));
        }
    }

    private View buildHomeGameTile(AppEntry e, boolean weightedGrid) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(3), dp(4), dp(3), dp(4));
        tile.setBackground(UiHelper.ripple(this, null, 14));
        LinearLayout.LayoutParams tlp = weightedGrid
            ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            : new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!weightedGrid) {
            tlp.rightMargin = dp(4);
        }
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

        TextView name = UiHelper.text(this, e.label, 12f, 0xFFE2E8F0, UiHelper.TF_MEDIUM);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(8);
        tile.addView(name, nlp);

        int ownFps = FpsApplier.getGameFps(this, e.packageName);
        boolean isCustom = ownFps > 0;
        int fps = resolveGameBadgeFps(e);
        int accent = UiHelper.getAccentColor(this);
        int rateCol = isCustom ? accent : (fps > 60 ? UiHelper.COL_PRIMARY : 0xFF94A3B8);
        int pillFill = isCustom ? UiHelper.alpha(accent, 0.16f) : 0xFF141E30;
        int pillStroke = isCustom ? UiHelper.alpha(accent, 0.55f) : 0xFF23324D;

        TextView rateText = UiHelper.text(this, fps + "Hz", 11.5f, rateCol, UiHelper.TF_BOLD);
        rateText.setGravity(Gravity.CENTER);
        rateText.setSingleLine(true);
        rateText.setPadding(dp(8), dp(2), dp(8), dp(2));
        rateText.setBackground(UiHelper.pillBg(this, pillFill, pillStroke, 99));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        tile.addView(rateText, rlp);

        TextView profileType = UiHelper.text(this,
            getString(isCustom ? R.string.profile_custom_short : R.string.profile_default_short),
            10f, isCustom ? accent : UiHelper.COL_DIM, isCustom ? UiHelper.TF_BOLD : UiHelper.TF_REGULAR);
        profileType.setGravity(Gravity.CENTER);
        profileType.setSingleLine(true);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.topMargin = dp(2);
        tile.addView(profileType, ptlp);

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

    private View buildQuickActionsCard() {
        LinearLayout container = UiHelper.card(this);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF0E1729, 0xFF10192A});
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), 0xFF1F2D43);
        container.setBackground(cardBg);
        container.setPadding(dp(14), dp(14), dp(14), dp(14));
        container.setLayoutParams(UiHelper.matchWrap(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(2), 0, 0, dp(12));

        ImageView zap = UiHelper.icon(this, R.drawable.ui_zap, 0xFFFACC15, 18);
        ((LinearLayout.LayoutParams) zap.getLayoutParams()).rightMargin = dp(9);
        head.addView(zap);
        head.addView(UiHelper.text(this, getString(R.string.quick_menu_title), 15.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        container.addView(head);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(quickMenuTile(R.drawable.ui_gauge, 0xFF0EA5E9, R.string.qm_refresh_rate, true,
            v -> showRefreshRateSheet(false)));
        row.addView(quickMenuTile(R.drawable.ui_gamepad, 0xFF8B5CF6, R.string.smart_game_mode_title, true,
            v -> showSmartGameModeSheet()));
        row.addView(quickMenuTile(R.drawable.ui_briefcase, 0xFF10B981, R.string.qm_extra_tools, true,
            v -> switchTab(TAB_STATS)));
        row.addView(quickMenuTile(R.drawable.ui_settings, 0xFFF59E0B, R.string.qm_settings, false,
            v -> showSettingsSheet()));
        container.addView(row);

        return container;
    }

    private View buildDeviceInfoRow() {
        LinearLayout row = UiHelper.card(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(UiHelper.pillBg(this, 0xFF0B1322, 0xFF19253B, 16));
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setLayoutParams(UiHelper.matchWrap(this, 8));

        // Column 1: Model
        LinearLayout col1 = new LinearLayout(this);
        col1.setOrientation(LinearLayout.HORIZONTAL);
        col1.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icPhone = UiHelper.icon(this, R.drawable.ui_phone, 0xFF38BDF8, 16);
        ((LinearLayout.LayoutParams) icPhone.getLayoutParams()).rightMargin = dp(6);
        col1.addView(icPhone);
        TextView tvModel = UiHelper.text(this, Build.MODEL, 12f, 0xFFE2E8F0, UiHelper.TF_MEDIUM);
        tvModel.setSingleLine(true);
        tvModel.setEllipsize(TextUtils.TruncateAt.END);
        col1.addView(tvModel);
        row.addView(col1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));

        // Column 2: System
        LinearLayout col2 = new LinearLayout(this);
        col2.setOrientation(LinearLayout.HORIZONTAL);
        col2.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icOs = UiHelper.icon(this, R.drawable.ui_os, 0xFF818CF8, 16);
        ((LinearLayout.LayoutParams) icOs.getLayoutParams()).rightMargin = dp(6);
        col2.addView(icOs);
        TextView tvOs = UiHelper.text(this, UiHelper.conciseSystemVersion(), 12f, 0xFFCBD5E1, UiHelper.TF_REGULAR);
        tvOs.setSingleLine(true);
        tvOs.setEllipsize(TextUtils.TruncateAt.END);
        col2.addView(tvOs);
        row.addView(col2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f));

        // Column 3: Max panel rate
        LinearLayout col3 = new LinearLayout(this);
        col3.setOrientation(LinearLayout.HORIZONTAL);
        col3.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        int maxHz = FpsApplier.getMaxSupportedFps(this);
        TextView tvMax = UiHelper.text(this, maxHz + "Hz Max", 11.5f, 0xFF34D399, UiHelper.TF_BOLD);
        tvMax.setPadding(dp(8), dp(3), dp(8), dp(3));
        tvMax.setBackground(UiHelper.pillBg(this, 0x1A34D399, 0x4034D399, 99));
        col3.addView(tvMax);
        row.addView(col3, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return row;
    }

    private View buildSmartGameModeCard() {
        LinearLayout card = UiHelper.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xFF0E1A2D, 0xFF121B2F});
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), 0xFF1D3557);
        card.setBackground(UiHelper.ripple(this, cardBg, 20));
        card.setPadding(dp(16), dp(13), dp(14), dp(13));
        card.setLayoutParams(UiHelper.matchWrap(this, 10));

        smartGameModeBadge = new FrameLayout(this);
        smartGameModeBadge.setBackground(UiHelper.pillBg(this,
            UiHelper.alpha(UiHelper.getAccentColor(this), 0.16f),
            UiHelper.alpha(UiHelper.getAccentColor(this), 0.40f), 12));
        ImageView gp = UiHelper.icon(this, R.drawable.ui_gamepad, UiHelper.getAccentColor(this), 22);
        smartGameModeBadge.addView(gp, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(44), dp(44));
        blp.rightMargin = dp(14);
        card.addView(smartGameModeBadge, blp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(UiHelper.text(this, getString(R.string.smart_game_mode_title), 15.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD));

        smartGameModeStatus = UiHelper.text(this, "", 11.5f, UiHelper.getAccentColor(this), UiHelper.TF_BOLD);
        smartGameModeStatus.setPadding(dp(8), dp(2), dp(8), dp(2));
        smartGameModeStatus.setBackground(UiHelper.pillBg(this, 0x1A22D3EE, 0x4022D3EE, 99));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        titleRow.addView(smartGameModeStatus, slp);
        col.addView(titleRow);

        smartGameModeSub = UiHelper.text(this, getString(R.string.smart_game_mode_desc), 12.5f, 0xFF9FB0C7, UiHelper.TF_REGULAR);
        smartGameModeSub.setMaxLines(2);
        smartGameModeSub.setEllipsize(TextUtils.TruncateAt.END);
        smartGameModeSub.setPadding(0, dp(3), 0, 0);
        col.addView(smartGameModeSub);
        card.addView(col);

        ImageView chevron = UiHelper.icon(this, R.drawable.ui_chevron, 0xFF94A3B8, 16);
        card.addView(chevron);

        card.setOnClickListener(v -> showSmartGameModeSheet());
        return card;
    }

    private View quickMenuTile(int iconRes, int iconColor, int labelRes,
                               boolean rightMargin, View.OnClickListener l) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(86));
        tile.setPadding(dp(4), dp(10), dp(4), dp(10));
        tile.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this, 0xFF162134, 0xFF23324D, 16), 16));
        tile.setOnClickListener(l);

        ImageView iv = UiHelper.icon(this, iconRes, iconColor, 26);
        tile.addView(iv);

        TextView label = UiHelper.text(this, getString(labelRes), 11f, 0xFFD5DFED, UiHelper.TF_MEDIUM);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setMinLines(2);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        tile.addView(label, tlp);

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

        if (autoSwitch != null && autoSwitch.isChecked() != autoEnabled) {
            updatingServiceSwitch = true;
            autoSwitch.setChecked(autoEnabled);
            updatingServiceSwitch = false;
        }

        if (serviceTitle != null && serviceSub != null && serviceBadge != null && serviceBadgeIcon != null) {
            if (!pkFound) {
                serviceTitle.setText(R.string.service_pk_missing_title);
                serviceSub.setText(R.string.pk_not_found_long);
                serviceBadge.setBackground(UiHelper.pillBg(this, 0xFF451A03, 0xFFF59E0B, 99));
                serviceBadgeIcon.setImageResource(R.drawable.ui_info);
                serviceBadgeIcon.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFBBF24));
            } else if (!autoEnabled) {
                serviceTitle.setText(R.string.service_paused_title);
                serviceSub.setText(R.string.service_paused_sub_tap);
                serviceBadge.setBackground(UiHelper.pillBg(this, 0xFF1E293B, 0xFF334155, 99));
                serviceBadgeIcon.setImageResource(R.drawable.ui_zap);
                serviceBadgeIcon.setImageTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_MUTED));
            } else if (svcRunning) {
                serviceTitle.setText(R.string.service_running_title);
                serviceSub.setText(getString(R.string.service_running_sub, activeHz));
                serviceBadge.setBackground(UiHelper.pillBg(this, 0xFF0E9F6E, 0xFF34D399, 99));
                serviceBadgeIcon.setImageResource(R.drawable.ui_check);
                serviceBadgeIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
            } else {
                serviceTitle.setText(R.string.service_starting_title);
                serviceSub.setText(R.string.service_starting_sub);
                serviceBadge.setBackground(UiHelper.pillBg(this, 0xFF0EA5E9, 0xFF38BDF8, 99));
                serviceBadgeIcon.setImageResource(R.drawable.ui_zap);
                serviceBadgeIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
            }
            if (autoSwitch != null) {
                autoSwitch.setContentDescription(serviceTitle.getText());
            }
        }

        if (smartGameModeStatus != null && smartGameModeSub != null) {
            int appCount = selectedPackages != null ? selectedPackages.size() : 0;
            int customCount = countCustomProfiles();
            int accent = UiHelper.getAccentColor(this);
            if (!pkFound) {
                smartGameModeStatus.setText(R.string.sgm_status_unavailable);
                smartGameModeStatus.setTextColor(UiHelper.COL_WARN);
                smartGameModeStatus.setBackground(UiHelper.pillBg(this,
                    UiHelper.alpha(UiHelper.COL_WARN, 0.14f),
                    UiHelper.alpha(UiHelper.COL_WARN, 0.40f), 99));
                smartGameModeSub.setText(R.string.pk_not_found_long);
                if (smartGameModeBadge != null) {
                    smartGameModeBadge.setBackground(UiHelper.pillBg(this,
                        UiHelper.alpha(UiHelper.COL_WARN, 0.14f),
                        UiHelper.alpha(UiHelper.COL_WARN, 0.35f), 12));
                }
            } else if (autoEnabled) {
                smartGameModeStatus.setText(getString(R.string.smart_game_mode_active, activeHz));
                smartGameModeStatus.setTextColor(accent);
                smartGameModeStatus.setBackground(UiHelper.pillBg(this,
                    UiHelper.alpha(accent, 0.14f),
                    UiHelper.alpha(accent, 0.40f), 99));
                smartGameModeSub.setText(customCount > 0
                    ? getString(R.string.sgm_card_summary, appCount, customCount)
                    : getString(R.string.sgm_card_summary_default, appCount));
                if (smartGameModeBadge != null) {
                    smartGameModeBadge.setBackground(UiHelper.pillBg(this,
                        UiHelper.alpha(accent, 0.16f),
                        UiHelper.alpha(accent, 0.40f), 12));
                }
            } else {
                smartGameModeStatus.setText(R.string.smart_game_mode_paused);
                smartGameModeStatus.setTextColor(UiHelper.COL_MUTED);
                smartGameModeStatus.setBackground(UiHelper.pillBg(this, 0xFF1E293B, 0xFF334155, 99));
                smartGameModeSub.setText(customCount > 0
                    ? getString(R.string.sgm_card_summary, appCount, customCount)
                    : getString(R.string.service_paused_sub_tap));
                if (smartGameModeBadge != null) {
                    smartGameModeBadge.setBackground(UiHelper.pillBg(this, 0xFF1E293B, 0xFF334155, 12));
                }
            }
        }

        refreshHomeGames();
        if (refreshSmartGameModeUi != null) {
            refreshSmartGameModeUi.run();
        }
    }

    private int countCustomProfiles() {
        if (selectedPackages == null || selectedPackages.isEmpty()) return 0;
        int count = 0;
        for (String pkg : selectedPackages) {
            if (pkg != null && FpsApplier.getGameFps(this, pkg) > 0) {
                count++;
            }
        }
        return count;
    }

    private AppEntry resolveAppEntry(String pkg) {
        if (pkg == null) return null;
        for (AppEntry e : allApps) {
            if (pkg.equals(e.packageName)) return e;
        }
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            String label = pm.getApplicationLabel(ai).toString();
            Drawable icon = smallIcon(pm.getApplicationIcon(ai));
            boolean isGame = FpsApplier.isGameApp(ai) || GameCaps.get(pkg) != null;
            return new AppEntry(label, pkg, icon, isGame);
        } catch (Exception ignored) {
            return null;
        }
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
        ssb.setSpan(new RelativeSizeSpan(0.46f), num.length(), full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ssb.setSpan(new ForegroundColorSpan(0xFFA5B4CB), num.length(), full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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

    private void showSmartGameModeSheet() {
        if (rateSheetDialog != null && rateSheetDialog.isShowing()) {
            rateSheetDialog.dismiss();
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = UiHelper.text(this, getString(R.string.smart_game_mode_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView statusChip = UiHelper.chip(this, "", UiHelper.getAccentColor(this));
        head.addView(statusChip);
        content.addView(head);

        TextView desc = UiHelper.text(this, getString(R.string.smart_game_mode_desc), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        desc.setLineSpacing(dp(3), 1f);
        desc.setPadding(0, dp(8), 0, dp(12));
        content.addView(desc);

        // Live system telemetry summary row (Service status, Global Default, Managed/Custom count)
        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView svcMetricVal = UiHelper.text(this, "", 14f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        TextView svcMetricSub = UiHelper.text(this, "", 10.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        metricsRow.addView(buildSgmMetricTile(getString(R.string.sgm_metric_service), svcMetricVal, svcMetricSub, true));

        TextView globalMetricVal = UiHelper.text(this, "", 14f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        TextView globalMetricSub = UiHelper.text(this, "", 10.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        metricsRow.addView(buildSgmMetricTile(getString(R.string.sgm_metric_global), globalMetricVal, globalMetricSub, true));

        TextView profilesMetricVal = UiHelper.text(this, "", 14f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        TextView profilesMetricSub = UiHelper.text(this, "", 10.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        metricsRow.addView(buildSgmMetricTile(getString(R.string.sgm_metric_profiles), profilesMetricVal, profilesMetricSub, false));

        content.addView(metricsRow, UiHelper.matchWrap(this, 0));

        // Conditional warning banner (PowerKeeper missing or system refresh rate capped at 60Hz)
        LinearLayout warnBanner = new LinearLayout(this);
        warnBanner.setOrientation(LinearLayout.HORIZONTAL);
        warnBanner.setGravity(Gravity.CENTER_VERTICAL);
        warnBanner.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
            UiHelper.alpha(UiHelper.COL_WARN, 0.10f), UiHelper.alpha(UiHelper.COL_WARN, 0.36f), 14), 14));
        warnBanner.setPadding(dp(12), dp(10), dp(12), dp(10));
        ImageView warnIcon = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_WARN, 18);
        ((LinearLayout.LayoutParams) warnIcon.getLayoutParams()).rightMargin = dp(10);
        warnBanner.addView(warnIcon);
        TextView warnText = UiHelper.text(this, "", 12.5f, UiHelper.COL_WARN, UiHelper.TF_MEDIUM);
        warnText.setLineSpacing(dp(2), 1f);
        warnBanner.addView(warnText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        warnBanner.setVisibility(View.GONE);
        content.addView(warnBanner, UiHelper.matchWrap(this, 10));

        // Global Default Refresh Rate selector built dynamically from device-supported rates
        TextView rateSecLabel = UiHelper.overline(this, getString(R.string.sgm_global_rate_section), UiHelper.COL_DIM);
        rateSecLabel.setPadding(0, dp(16), 0, dp(4));
        content.addView(rateSecLabel);

        TextView rateHint = UiHelper.text(this, getString(R.string.sgm_global_rate_hint), 12f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        rateHint.setPadding(0, 0, 0, dp(10));
        content.addView(rateHint);

        LinearLayout rateSeg = new LinearLayout(this);
        rateSeg.setOrientation(LinearLayout.HORIZONTAL);
        rateSeg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, 0.28f), UiHelper.COL_OUTLINE, 16));
        rateSeg.setPadding(dp(4), dp(4), dp(4), dp(4));
        final List<TextView> sgmRateSegs = new ArrayList<>();
        int[] supportedRates = FpsApplier.selectableRates(this);
        for (int i = 0; i < supportedRates.length; i++) {
            final int rate = supportedRates[i];
            TextView segBtn = UiHelper.text(this, rate + "Hz", 13.5f, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            segBtn.setGravity(Gravity.CENTER);
            segBtn.setSingleLine(true);
            segBtn.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
            segBtn.setTag(rate);
            segBtn.setOnClickListener(v -> {
                if (FpsApplier.isRateLocked(this, rate)) {
                    v.performHapticFeedback(HapticFeedbackConstants.REJECT);
                    Toast.makeText(this, getString(R.string.rate_locked,
                        FpsApplier.getSystemRefreshSetting(this), rate), Toast.LENGTH_LONG).show();
                    return;
                }
                if (FpsApplier.getTargetFps(this) == rate) {
                    return;
                }
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (rate > 120) {
                    Toast.makeText(this, getString(R.string.main_caption_high, rate), Toast.LENGTH_LONG).show();
                }
                FpsApplier.setTargetFps(this, rate);
                if (FpsApplier.isAutoEnabled(this)) syncServiceState(true);
                applyNow(false, "Smart Game Mode " + rate + "Hz");
                ZXHyperTileService.requestTileSync(this);
                if (gamesAdapter != null) gamesAdapter.notifyDataSetChanged();
                Toast.makeText(this, getString(R.string.btn_sent, rate, selectedPackages.size()), Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            if (i > 0) slp.leftMargin = dp(4);
            rateSeg.addView(segBtn, slp);
            sgmRateSegs.add(segBtn);
        }
        content.addView(rateSeg);

        // Gaming controls section
        TextView ctrlLabel = UiHelper.overline(this, getString(R.string.sgm_controls_section), UiHelper.COL_DIM);
        ctrlLabel.setPadding(0, dp(16), 0, dp(4));
        content.addView(ctrlLabel);

        final boolean[] syncingSgmSwitches = {false};

        Switch bgSwitch = UiHelper.styledSwitch(this);
        bgSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        LinearLayout bgRow = UiHelper.row(this, R.drawable.ui_zap, UiHelper.getAccentColor(this),
            getString(R.string.set_bg_title), getString(R.string.set_bg_sub), bgSwitch, null);
        bgRow.setOnClickListener(v -> bgSwitch.toggle());
        bgSwitch.setOnCheckedChangeListener((b, on) -> {
            if (syncingSgmSwitches[0]) return;
            FpsApplier.setAutoEnabled(this, on);
            syncServiceState(on);
            ZXHyperTileService.requestTileSync(this);
            refreshDashboardState();
        });
        content.addView(bgRow);
        content.addView(UiHelper.divider(this, 58));

        Switch addSwitch = UiHelper.styledSwitch(this);
        addSwitch.setChecked(FpsApplier.isAutoAddGamesEnabled(this));
        LinearLayout addRow = UiHelper.row(this, R.drawable.ui_gamepad, 0xFF8B5CF6,
            getString(R.string.set_add_title), getString(R.string.set_add_sub), addSwitch, null);
        addRow.setOnClickListener(v -> addSwitch.toggle());
        addSwitch.setOnCheckedChangeListener((b, on) -> {
            if (syncingSgmSwitches[0]) return;
            FpsApplier.setAutoAddGamesEnabled(this, on);
            if (on) {
                selectedPackages = FpsApplier.syncInstalledGames(this);
                updateFilterChips();
                refreshList();
                refreshHomeGames();
                applyNow(false, "Auto-add on");
                loadInstalledAppsAsync();
            } else {
                appendLog("Auto-add games off");
                if (refreshSmartGameModeUi != null) refreshSmartGameModeUi.run();
            }
        });
        content.addView(addRow);

        TextView applyBtn = UiHelper.button(this, getString(R.string.sgm_apply_now), R.drawable.ui_zap, true, v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            applyNow(false, "Smart Game Mode");
            int eff = FpsApplier.getEffectiveTargetFps(this);
            Toast.makeText(this, FpsApplier.isPowerKeeperInstalled(this)
                ? getString(R.string.btn_sent, eff, selectedPackages.size())
                : getString(R.string.btn_pk_not_found), Toast.LENGTH_SHORT).show();
        });
        ((LinearLayout.LayoutParams) applyBtn.getLayoutParams()).topMargin = dp(10);
        content.addView(applyBtn);

        TextView sgmLastApplied = UiHelper.text(this, lastAppliedSummary, 11.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        sgmLastApplied.setGravity(Gravity.CENTER);
        sgmLastApplied.setPadding(0, dp(8), 0, dp(4));
        content.addView(sgmLastApplied, UiHelper.matchWrap(this, 0));

        content.addView(UiHelper.divider(this, 0));

        // Managed Game Profiles section
        LinearLayout profilesHeader = new LinearLayout(this);
        profilesHeader.setOrientation(LinearLayout.HORIZONTAL);
        profilesHeader.setGravity(Gravity.CENTER_VERTICAL);
        profilesHeader.setPadding(0, dp(12), 0, dp(8));
        TextView profilesLabel = UiHelper.overline(this, getString(R.string.sgm_managed_section), UiHelper.COL_DIM);
        profilesHeader.addView(profilesLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView resetAllBtn = UiHelper.text(this, getString(R.string.sgm_reset_all), 12f, UiHelper.COL_WARN, UiHelper.TF_BOLD);
        resetAllBtn.setGravity(Gravity.CENTER);
        resetAllBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        resetAllBtn.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
            UiHelper.alpha(UiHelper.COL_WARN, 0.12f), UiHelper.alpha(UiHelper.COL_WARN, 0.38f), 99), 99));
        resetAllBtn.setOnClickListener(v -> {
            int active = FpsApplier.getEffectiveTargetFps(this);
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(R.string.sgm_reset_all_title)
                .setMessage(getString(R.string.sgm_reset_all_body, active))
                .setPositiveButton(R.string.sgm_reset_all, (dlg, which) -> {
                    for (String pkg : selectedPackages) {
                        if (pkg != null && FpsApplier.getGameFps(this, pkg) > 0) {
                            FpsApplier.setGameFps(this, pkg, 0);
                        }
                    }
                    if (gamesAdapter != null) gamesAdapter.notifyDataSetChanged();
                    applyNow(false, "Reset game profiles");
                    Toast.makeText(this, getString(R.string.sgm_reset_all_done, active), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.dlg_close, null)
                .show();
        });
        profilesHeader.addView(resetAllBtn);
        content.addView(profilesHeader);

        LinearLayout sgmGamesContainer = new LinearLayout(this);
        sgmGamesContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(sgmGamesContainer);

        content.addView(UiHelper.divider(this, 0));

        // Shortcuts & Settings section
        TextView shortcutsLabel = UiHelper.overline(this, getString(R.string.sgm_shortcuts_section), UiHelper.COL_DIM);
        shortcutsLabel.setPadding(0, dp(12), 0, dp(4));
        content.addView(shortcutsLabel);

        content.addView(UiHelper.row(this, R.drawable.ui_apps_grid, UiHelper.COL_CYAN,
            getString(R.string.sgm_open_games), getString(R.string.qa_profiles_sub), null, v -> {
                if (rateSheetDialog != null) rateSheetDialog.dismiss();
                switchTab(TAB_GAMES);
            }));
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_gauge, UiHelper.COL_PRIMARY,
            getString(R.string.sgm_open_rate_settings), getString(R.string.sgm_open_rate_settings_sub), null,
            v -> showRefreshRateSheet(false)));
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_settings, 0xFFF59E0B,
            getString(R.string.stats_display_settings), getString(R.string.stats_display_settings_sub), null,
            v -> UiHelper.openDisplaySettings(this)));
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_settings, UiHelper.getAccentColor(this),
            getString(R.string.sgm_open_all_settings), getString(R.string.sgm_open_all_settings_sub), null,
            v -> showSettingsSheet()));

        final Dialog sheet = UiHelper.sheet(this, content);

        refreshSmartGameModeUi = () -> {
            if (isFinishing() || isDestroyed()) return;
            boolean pkFound = FpsApplier.isPowerKeeperInstalled(this);
            boolean autoEnabled = FpsApplier.isAutoEnabled(this);
            boolean svcRunning = Auto120Service.isRunning();
            int activeHz = FpsApplier.getEffectiveTargetFps(this);
            int sysHz = FpsApplier.getSystemRefreshSetting(this);
            int maxHz = FpsApplier.getMaxSupportedFps(this);
            int managedCount = selectedPackages != null ? selectedPackages.size() : 0;
            int customCount = countCustomProfiles();
            int accent = UiHelper.getAccentColor(this);

            if (!pkFound) {
                UiHelper.setChip(this, statusChip, getString(R.string.sgm_status_unavailable), UiHelper.COL_WARN);
            } else if (!autoEnabled) {
                UiHelper.setChip(this, statusChip, getString(R.string.sgm_status_paused), UiHelper.COL_MUTED);
            } else if (svcRunning) {
                UiHelper.setChip(this, statusChip, getString(R.string.sgm_status_running, activeHz), accent);
            } else {
                UiHelper.setChip(this, statusChip, getString(R.string.sgm_status_starting, activeHz), UiHelper.COL_PRIMARY);
            }

            if (!pkFound) {
                svcMetricVal.setText(R.string.sgm_svc_missing);
                svcMetricVal.setTextColor(UiHelper.COL_WARN);
            } else if (!autoEnabled) {
                svcMetricVal.setText(R.string.sgm_svc_paused);
                svcMetricVal.setTextColor(UiHelper.COL_MUTED);
            } else if (svcRunning) {
                svcMetricVal.setText(R.string.sgm_svc_active);
                svcMetricVal.setTextColor(UiHelper.COL_EMERALD_TEXT);
            } else {
                svcMetricVal.setText(R.string.sgm_svc_starting);
                svcMetricVal.setTextColor(UiHelper.COL_PRIMARY);
            }
            svcMetricSub.setText(getString(R.string.stat_pk) + ": "
                + getString(pkFound ? R.string.found : R.string.missing));

            globalMetricVal.setText(activeHz + "Hz");
            globalMetricVal.setTextColor(activeHz > 60 ? accent : UiHelper.COL_TEXT);
            globalMetricSub.setText(sysHz > 0
                ? getString(R.string.stat_display) + " " + sysHz + "Hz"
                : getString(R.string.stat_panel) + " " + maxHz + "Hz");

            profilesMetricVal.setText(String.valueOf(managedCount));
            profilesMetricVal.setTextColor(managedCount > 0 ? UiHelper.COL_TEXT : UiHelper.COL_MUTED);
            profilesMetricSub.setText(customCount > 0
                ? getString(R.string.sgm_custom_count, customCount)
                : getString(R.string.sgm_all_default));

            if (!pkFound) {
                warnText.setText(R.string.pk_not_found_long);
                warnBanner.setOnClickListener(null);
                warnBanner.setVisibility(View.VISIBLE);
            } else if (FpsApplier.isSystemRefreshTooLow(this)) {
                warnText.setText(getString(R.string.sgm_system_limit_warn, sysHz));
                warnBanner.setOnClickListener(v -> UiHelper.openDisplaySettings(this));
                warnBanner.setVisibility(View.VISIBLE);
            } else {
                warnBanner.setVisibility(View.GONE);
            }

            for (TextView segBtn : sgmRateSegs) {
                int r = (Integer) segBtn.getTag();
                boolean on = r == activeHz;
                boolean locked = FpsApplier.isRateLocked(this, r);
                segBtn.setText(locked ? "\uD83D\uDD12 " + r : r + "Hz");
                segBtn.setTextColor(on ? UiHelper.COL_ON_PRIMARY : locked ? UiHelper.COL_DIM : UiHelper.COL_MUTED);
                segBtn.setBackground(on
                    ? UiHelper.gradientBg(this, 12, accent, UiHelper.getAccentSecondary(this))
                    : UiHelper.ripple(this, null, 12));
            }

            syncingSgmSwitches[0] = true;
            bgSwitch.setChecked(autoEnabled);
            addSwitch.setChecked(FpsApplier.isAutoAddGamesEnabled(this));
            syncingSgmSwitches[0] = false;

            sgmLastApplied.setText(lastAppliedSummary);
            sgmLastApplied.setVisibility(TextUtils.isEmpty(lastAppliedSummary) ? View.GONE : View.VISIBLE);

            resetAllBtn.setVisibility(customCount > 0 ? View.VISIBLE : View.GONE);

            sgmGamesContainer.removeAllViews();
            if (appsLoading && allApps.isEmpty()) {
                LinearLayout loadBox = new LinearLayout(this);
                loadBox.setOrientation(LinearLayout.HORIZONTAL);
                loadBox.setGravity(Gravity.CENTER_VERTICAL);
                loadBox.setPadding(dp(12), dp(14), dp(12), dp(14));
                loadBox.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 16));
                ProgressBar pb = new ProgressBar(this);
                pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
                LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(dp(20), dp(20));
                pblp.rightMargin = dp(12);
                loadBox.addView(pb, pblp);
                loadBox.addView(UiHelper.text(this, getString(R.string.loading_apps), 13f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
                sgmGamesContainer.addView(loadBox);
            } else if (appsLoadFailed && allApps.isEmpty()) {
                LinearLayout errBox = new LinearLayout(this);
                errBox.setOrientation(LinearLayout.VERTICAL);
                errBox.setPadding(dp(14), dp(14), dp(14), dp(14));
                errBox.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 16));
                errBox.addView(UiHelper.text(this, getString(R.string.apps_load_failed), 13f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
                TextView retry = actionChip(getString(R.string.check_retry), accent, v -> loadInstalledAppsAsync());
                ((LinearLayout.LayoutParams) retry.getLayoutParams()).topMargin = dp(10);
                errBox.addView(retry);
                sgmGamesContainer.addView(errBox);
            } else if (managedCount == 0) {
                LinearLayout emptyBox = new LinearLayout(this);
                emptyBox.setOrientation(LinearLayout.VERTICAL);
                emptyBox.setPadding(dp(14), dp(14), dp(14), dp(14));
                emptyBox.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 16));
                TextView empTxt = UiHelper.text(this, getString(R.string.sgm_empty_games), 13f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
                empTxt.setLineSpacing(dp(3), 1f);
                emptyBox.addView(empTxt);
                TextView openBtn = actionChip(getString(R.string.sgm_open_games), accent, v -> {
                    if (rateSheetDialog != null) rateSheetDialog.dismiss();
                    switchTab(TAB_GAMES);
                });
                ((LinearLayout.LayoutParams) openBtn.getLayoutParams()).topMargin = dp(10);
                emptyBox.addView(openBtn);
                sgmGamesContainer.addView(emptyBox);
            } else {
                List<AppEntry> managedEntries = new ArrayList<>();
                Set<String> addedSet = new HashSet<>();
                for (AppEntry entry : allApps) {
                    if (entry.isGame && selectedPackages.contains(entry.packageName) && addedSet.add(entry.packageName)) {
                        managedEntries.add(entry);
                    }
                }
                for (AppEntry entry : allApps) {
                    if (!entry.isGame && selectedPackages.contains(entry.packageName) && addedSet.add(entry.packageName)) {
                        managedEntries.add(entry);
                    }
                }
                for (String pkg : selectedPackages) {
                    if (pkg != null && !addedSet.contains(pkg)) {
                        AppEntry fallback = resolveAppEntry(pkg);
                        if (fallback != null && addedSet.add(pkg)) {
                            managedEntries.add(fallback);
                        }
                    }
                }
                for (int i = 0; i < managedEntries.size(); i++) {
                    AppEntry entry = managedEntries.get(i);
                    View rowView = buildSgmProfileRow(entry, activeHz);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) rlp.topMargin = dp(8);
                    sgmGamesContainer.addView(rowView, rlp);
                }
            }
        };

        sheet.setOnDismissListener(d -> {
            if (rateSheetDialog == sheet) {
                rateSheetDialog = null;
                refreshSmartGameModeUi = null;
            }
        });
        rateSheetDialog = sheet;
        refreshSmartGameModeUi.run();
        sheet.show();
    }

    private View buildSgmMetricTile(String label, TextView valueTv, TextView subTv, boolean rightMargin) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(UiHelper.pillBg(this, 0xFF101829, 0xFF1E2D45, 14));
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView lbl = UiHelper.text(this, label, 10.5f, UiHelper.COL_DIM, UiHelper.TF_MEDIUM);
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(lbl);

        valueTv.setSingleLine(true);
        valueTv.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(4);
        tile.addView(valueTv, vlp);

        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        tile.addView(subTv, slp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rightMargin) lp.rightMargin = dp(6);
        tile.setLayoutParams(lp);
        return tile;
    }

    private View buildSgmProfileRow(AppEntry entry, int globalDefault) {
        int own = FpsApplier.getGameFps(this, entry.packageName);
        boolean isCustom = own > 0;
        int effective = FpsApplier.getEffectiveGameFps(this, entry.packageName);
        int accent = UiHelper.getAccentColor(this);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(58));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
            isCustom ? 0xFF102038 : UiHelper.COL_SURFACE_2,
            isCustom ? UiHelper.alpha(accent, 0.45f) : UiHelper.COL_OUTLINE, 16), 16));
        row.setOnClickListener(v -> showGameSheet(entry));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(entry.icon);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setContentDescription(entry.label);
        icon.setClipToOutline(true);
        icon.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
        ilp.rightMargin = dp(12);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = UiHelper.text(this, entry.label, 14f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);

        String profileText = isCustom
            ? getString(R.string.profile_custom_badge, effective)
            : getString(R.string.profile_global_badge, globalDefault);
        TextView sub = UiHelper.text(this, profileText, 11.5f,
            isCustom ? accent : UiHelper.COL_MUTED,
            isCustom ? UiHelper.TF_MEDIUM : UiHelper.TF_REGULAR);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(3), 0, 0);
        col.addView(sub);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = UiHelper.text(this, effective + "Hz", 11.5f,
            isCustom ? accent : (effective > 60 ? UiHelper.COL_PRIMARY : UiHelper.COL_MUTED), UiHelper.TF_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(10), dp(5), dp(10), dp(5));
        badge.setBackground(UiHelper.pillBg(this,
            isCustom ? UiHelper.alpha(accent, 0.16f) : 0xFF141E30,
            isCustom ? UiHelper.alpha(accent, 0.50f) : 0xFF283650, 99));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        blp.rightMargin = dp(6);
        row.addView(badge, blp);

        row.addView(UiHelper.icon(this, R.drawable.ui_chevron, UiHelper.COL_DIM, 16));
        return row;
    }

    private void showSettingsSheet() {
        if (rateSheetDialog != null && rateSheetDialog.isShowing()) {
            rateSheetDialog.dismiss();
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = UiHelper.text(this, getString(R.string.settings_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(UiHelper.chip(this, "v" + UiHelper.appVersion(this), UiHelper.getAccentColor(this)));
        content.addView(head);

        // Category 1: Gaming & Refresh Rate
        TextView catGaming = UiHelper.overline(this, getString(R.string.settings_section_gaming), UiHelper.COL_DIM);
        catGaming.setPadding(0, dp(12), 0, dp(4));
        content.addView(catGaming);

        int currentHz = FpsApplier.getEffectiveTargetFps(this);
        TextView hzBadge = UiHelper.chip(this, currentHz + " Hz", UiHelper.getAccentColor(this));
        LinearLayout rateRow = UiHelper.row(this, R.drawable.ui_gauge, UiHelper.getAccentColor(this),
            getString(R.string.sheet_rate_title), getString(R.string.main_caption), hzBadge, v -> showRefreshRateSheet(false));
        content.addView(rateRow);
        content.addView(UiHelper.divider(this, 58));

        Switch bgSwitch = UiHelper.styledSwitch(this);
        bgSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        LinearLayout bgRow = UiHelper.row(this, R.drawable.ui_zap, 0xFF38BDF8,
            getString(R.string.set_bg_title), getString(R.string.set_bg_sub), bgSwitch, null);
        bgRow.setOnClickListener(v -> bgSwitch.toggle());
        bgSwitch.setOnCheckedChangeListener((b, on) -> {
            FpsApplier.setAutoEnabled(this, on);
            syncServiceState(on);
            refreshDashboardState();
        });
        content.addView(bgRow);
        content.addView(UiHelper.divider(this, 58));

        Switch addSwitch = UiHelper.styledSwitch(this);
        addSwitch.setChecked(FpsApplier.isAutoAddGamesEnabled(this));
        LinearLayout addRow = UiHelper.row(this, R.drawable.ui_gamepad, 0xFF818CF8,
            getString(R.string.set_add_title), getString(R.string.set_add_sub), addSwitch, null);
        addRow.setOnClickListener(v -> addSwitch.toggle());
        addSwitch.setOnCheckedChangeListener((b, on) -> FpsApplier.setAutoAddGamesEnabled(this, on));
        content.addView(addRow);

        // Category 2: Appearance & Theme Customization
        TextView catTheme = UiHelper.overline(this, getString(R.string.settings_section_appearance), UiHelper.COL_DIM);
        catTheme.setPadding(0, dp(16), 0, dp(6));
        content.addView(catTheme);

        TextView accentTitle = UiHelper.text(this, getString(R.string.theme_accent_title), 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        TextView accentSub = UiHelper.text(this, getString(R.string.theme_accent_sub), 12f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        accentSub.setPadding(0, dp(2), 0, dp(8));
        content.addView(accentTitle);
        content.addView(accentSub);

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        int[] accentThemes = {
            com.zxhyper.app.config.AppPreferences.ACCENT_CYAN,
            com.zxhyper.app.config.AppPreferences.ACCENT_BLUE,
            com.zxhyper.app.config.AppPreferences.ACCENT_PURPLE,
            com.zxhyper.app.config.AppPreferences.ACCENT_EMERALD
        };
        int[] accentColors = {
            Color.parseColor("#22D3EE"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#10B981")
        };
        String[] accentNames = {
            getString(R.string.theme_accent_cyan),
            getString(R.string.theme_accent_blue),
            getString(R.string.theme_accent_purple),
            getString(R.string.theme_accent_emerald)
        };
        int curTheme = com.zxhyper.app.config.AppPreferences.getAccentTheme(this);
        for (int i = 0; i < 4; i++) {
            final int t = accentThemes[i];
            final int col = accentColors[i];
            final String name = accentNames[i];
            boolean isSel = t == curTheme;

            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(8), dp(8), dp(8), dp(8));
            chip.setBackground(UiHelper.ripple(this,
                UiHelper.pillBg(this, isSel ? UiHelper.alpha(col, 0.22f) : 0xFF141F32,
                    isSel ? col : 0xFF233550, 14), 14));

            View circle = new View(this);
            circle.setBackground(UiHelper.pillBg(this, col, 0, 99));
            chip.addView(circle, new LinearLayout.LayoutParams(dp(12), dp(12)));

            TextView label = UiHelper.text(this, isSel ? "✓ " + name.split(" ")[0] : name.split(" ")[0],
                11.5f, isSel ? col : UiHelper.COL_TEXT, UiHelper.TF_BOLD);
            label.setPadding(dp(4), 0, 0, 0);
            chip.addView(label);

            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                com.zxhyper.app.config.AppPreferences.setAccentTheme(this, t);
                Toast.makeText(this, name + " selected", Toast.LENGTH_SHORT).show();
                refreshDashboardState();
                if (statsHelper != null) statsHelper.refresh();
                switchTab(currentTab, false);
                if (rateSheetDialog != null) rateSheetDialog.dismiss();
            });

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) clp.rightMargin = dp(6);
            colorRow.addView(chip, clp);
        }
        content.addView(colorRow);

        // Category 3: System & Permissions
        TextView catSys = UiHelper.overline(this, getString(R.string.settings_section_system), UiHelper.COL_DIM);
        catSys.setPadding(0, dp(16), 0, dp(4));
        content.addView(catSys);

        content.addView(UiHelper.row(this, R.drawable.ui_settings, UiHelper.COL_PRIMARY,
            getString(R.string.stats_display_settings), getString(R.string.stats_display_settings_sub), null,
            v -> UiHelper.openDisplaySettings(this)));
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_zap, 0xFFF59E0B,
            getString(R.string.ob3_autostart), getString(R.string.about_appinfo_sub), null,
            v -> UiHelper.openAutostart(this)));
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_info, 0xFF34D399,
            getString(R.string.about_appinfo), getString(R.string.health_fix_battery), null,
            v -> UiHelper.openAppInfo(this)));

        // Category 4: Diagnostics & Privacy
        TextView catPriv = UiHelper.overline(this, getString(R.string.settings_section_privacy), UiHelper.COL_DIM);
        catPriv.setPadding(0, dp(16), 0, dp(4));
        content.addView(catPriv);

        Switch usageSwitch = UiHelper.styledSwitch(this);
        usageSwitch.setChecked(FpsApplier.isUsageSharingEnabled(this));
        LinearLayout usageRow = UiHelper.row(this, R.drawable.ui_info, UiHelper.COL_TEAL,
            getString(R.string.set_usage_title), getString(R.string.set_usage_sub), usageSwitch, null);
        usageRow.setOnClickListener(v -> usageSwitch.toggle());
        usageSwitch.setOnCheckedChangeListener((b, on) -> FpsApplier.setUsageSharingEnabled(this, on));
        content.addView(usageRow);
        content.addView(UiHelper.divider(this, 58));

        content.addView(UiHelper.row(this, R.drawable.ui_gauge, UiHelper.COL_CYAN,
            getString(R.string.tool_tester), getString(R.string.tool_tester_sub), null, v -> {
                if (rateSheetDialog != null) rateSheetDialog.dismiss();
                startActivity(new Intent(this, FpsTesterActivity.class));
            }));

        rateSheetDialog = UiHelper.sheet(this, content);
        rateSheetDialog.show();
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
            healthSlot.addView(card, UiHelper.matchWrap(this, 0));
        } else if (UpdateChecker.available(this) != null && !UpdateChecker.isSnoozed(this)) {
            healthSlot.addView(updateBanner(UpdateChecker.available(this)), UiHelper.matchWrap(this, 0));
        } else if (serviceWasKilled) {
            healthSlot.addView(healthCard(R.string.health_killed_title, R.string.health_killed_body, () -> {
                serviceWasKilled = false;
                updateHealth();
            }), UiHelper.matchWrap(this, 0));
        } else if (!batteryDismissed && FpsApplier.isAutoEnabled(this) && !UiHelper.isBatteryUnrestricted(this)) {
            healthSlot.addView(healthCard(R.string.health_battery_title, R.string.health_battery_body, () -> {
                batteryDismissed = true;
                updateHealth();
            }), UiHelper.matchWrap(this, 0));
        }
        healthSlot.setPadding(0, 0, 0, healthSlot.getChildCount() > 0 ? dp(12) : 0);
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
        FrameLayout container = new FrameLayout(this);

        gamesListView = new ListView(this);
        gamesListView.setDivider(new ColorDrawable(Color.TRANSPARENT));
        gamesListView.setDividerHeight(dp(8));
        gamesListView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        gamesListView.setClipToPadding(false);
        gamesListView.setVerticalScrollBarEnabled(false);
        gamesListView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gamesListView.addHeaderView(buildGamesHeaderView(), null, false);
        gamesListView.addFooterView(buildGamesFooterView(), null, false);

        gamesAdapter = new GamesAdapter();
        gamesListView.setAdapter(gamesAdapter);
        container.addView(gamesListView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        undoBanner = new LinearLayout(this);
        undoBanner.setOrientation(LinearLayout.HORIZONTAL);
        undoBanner.setGravity(Gravity.CENTER_VERTICAL);
        undoBanner.setBackground(UiHelper.pillBg(this, 0xFF152238, 0xFF2B4770, 16));
        undoBanner.setPadding(dp(16), dp(8), dp(8), dp(8));
        undoBanner.setVisibility(View.GONE);
        undoBanner.setElevation(dp(8));

        undoBannerText = UiHelper.text(this, "", 13.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        undoBannerText.setSingleLine(true);
        undoBannerText.setEllipsize(TextUtils.TruncateAt.END);
        undoBanner.addView(undoBannerText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView undoBtn = UiHelper.text(this, getString(R.string.action_undo), 13.5f, UiHelper.COL_CYAN, UiHelper.TF_BOLD);
        undoBtn.setGravity(Gravity.CENTER);
        undoBtn.setMinimumWidth(dp(64));
        undoBtn.setMinimumHeight(dp(48));
        undoBtn.setPadding(dp(12), 0, dp(12), 0);
        undoBtn.setBackground(UiHelper.ripple(this, null, 12));
        undoBtn.setOnClickListener(v -> undoLastRemoval());
        undoBanner.addView(undoBtn);

        FrameLayout.LayoutParams ulp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        ulp.setMargins(dp(16), 0, dp(16), dp(14));
        container.addView(undoBanner, ulp);

        updateFilterChips();
        return container;
    }

    private View buildGamesHeaderView() {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setPadding(0, 0, 0, dp(10));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(4), dp(4), 0);
        TextView title = UiHelper.text(this, getString(R.string.game_mgmt_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        selectedCountText = UiHelper.text(this, "", 12.5f, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        selectedCountText.setPadding(dp(10), dp(5), dp(10), dp(5));
        selectedCountText.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.12f),
            UiHelper.alpha(UiHelper.COL_PRIMARY, 0.3f), 99));
        head.addView(selectedCountText);
        sec.addView(head);

        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(UiHelper.pillBg(this, UiHelper.COL_SURFACE, UiHelper.COL_OUTLINE, 18));
        search.setPadding(dp(16), 0, dp(6), 0);
        search.setLayoutParams(UiHelper.matchWrap(this, 12));
        search.addView(UiHelper.icon(this, R.drawable.ui_search, UiHelper.COL_DIM, 18));

        searchInput = new EditText(this);
        searchInput.setHint(getString(R.string.search_hint));
        searchInput.setHintTextColor(UiHelper.COL_DIM);
        searchInput.setTextColor(UiHelper.COL_TEXT);
        searchInput.setTextSize(14.5f);
        searchInput.setSingleLine(true);
        searchInput.setBackground(null);
        searchInput.setPadding(dp(12), dp(14), dp(8), dp(14));
        search.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearSearchBtn = UiHelper.text(this, "\u2715", 14f, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
        clearSearchBtn.setGravity(Gravity.CENTER);
        clearSearchBtn.setMinimumWidth(dp(48));
        clearSearchBtn.setMinimumHeight(dp(48));
        clearSearchBtn.setBackground(UiHelper.ripple(this, null, 24));
        clearSearchBtn.setContentDescription(getString(R.string.cd_clear_search));
        clearSearchBtn.setVisibility(View.GONE);
        clearSearchBtn.setOnClickListener(v -> searchInput.setText(""));
        search.addView(clearSearchBtn);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                clearSearchBtn.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                refreshList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        sec.addView(search);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipScroll.setLayoutParams(UiHelper.matchWrap(this, 12));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {getString(R.string.filter_all), getString(R.string.filter_selected), getString(R.string.filter_games)};
        for (int i = 0; i < 3; i++) {
            final int f = i;
            TextView c = UiHelper.text(this, names[i], 13, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
            c.setGravity(Gravity.CENTER);
            c.setMinimumHeight(dp(48));
            c.setPadding(dp(16), 0, dp(16), 0);
            c.setOnClickListener(v -> setGamesFilter(f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            if (i < 2) lp.rightMargin = dp(8);
            chips.addView(c, lp);
            filterChips[i] = c;
        }
        chipScroll.addView(chips);
        sec.addView(chipScroll);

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

        emptyStateCard = UiHelper.card(this);
        emptyStateCard.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyStateCard.setPadding(dp(18), dp(24), dp(18), dp(24));
        emptyStateCard.setLayoutParams(UiHelper.matchWrap(this, 12));

        loadingSpinner = new ProgressBar(this);
        loadingSpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_PRIMARY));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        spLp.bottomMargin = dp(10);
        emptyStateCard.addView(loadingSpinner, spLp);

        emptyText = UiHelper.text(this, getString(R.string.loading_apps), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setLineSpacing(dp(3), 1f);
        emptyStateCard.addView(emptyText, UiHelper.matchWrap(this, 0));

        emptyActionBtn = actionChip(getString(R.string.check_retry), UiHelper.COL_PRIMARY, v -> {});
        ((LinearLayout.LayoutParams) emptyActionBtn.getLayoutParams()).topMargin = dp(14);
        ((LinearLayout.LayoutParams) emptyActionBtn.getLayoutParams()).rightMargin = 0;
        emptyActionBtn.setVisibility(View.GONE);
        emptyStateCard.addView(emptyActionBtn);

        sec.addView(emptyStateCard);
        return sec;
    }

    private View buildGamesFooterView() {
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        TextView hint = UiHelper.text(this,
            getString(R.string.tip_keep_running),
            12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(6), dp(14), dp(6), dp(64));
        footer.addView(hint);
        return footer;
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
            if (c == null) continue;
            boolean on = i == filter;
            c.setText(allApps.isEmpty() ? names[i] : names[i] + "  " + counts[i]);
            c.setTextColor(on ? UiHelper.COL_PRIMARY : UiHelper.COL_MUTED);
            c.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.14f) : UiHelper.COL_SURFACE,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f) : UiHelper.COL_OUTLINE, 99), 99));
        }
        if (selectedCountText != null) {
            selectedCountText.setText(getString(R.string.apps_selected, selected));
        }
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
        if (allApps.isEmpty()) {
            refreshList();
        }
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
                    try {
                        String label = pm.getApplicationLabel(ai).toString();
                        Drawable icon = smallIcon(pm.getApplicationIcon(ai));
                        boolean isGame = FpsApplier.isGameApp(ai) || GameCaps.get(ai.packageName) != null;
                        list.add(new AppEntry(label, ai.packageName, icon, isGame));
                    } catch (RuntimeException ignored) {
                        // Skip unavailable or mid-uninstall packages safely
                    }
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
                if (refreshSmartGameModeUi != null) {
                    refreshSmartGameModeUi.run();
                }
            });
        }).start();
    }

    private boolean inGamesFilter(AppEntry e) {
        return e.isGame || selectedPackages.contains(e.packageName);
    }

    private void refreshList() {
        filteredApps.clear();
        for (AppEntry e : allApps) {
            if (filter == FILTER_SELECTED && !selectedPackages.contains(e.packageName)) continue;
            if (filter == FILTER_GAMES && !inGamesFilter(e)) continue;
            if (!query.isEmpty()
                && !e.label.toLowerCase(Locale.ROOT).contains(query)
                && !e.packageName.toLowerCase(Locale.ROOT).contains(query)) continue;
            filteredApps.add(e);
        }
        if (gamesAdapter != null) {
            gamesAdapter.notifyDataSetChanged();
        }
        if (emptyStateCard == null) return;
        if (!filteredApps.isEmpty()) {
            emptyStateCard.setVisibility(View.GONE);
            return;
        }
        emptyStateCard.setVisibility(View.VISIBLE);
        boolean showSpinner = appsLoading && allApps.isEmpty();
        loadingSpinner.setVisibility(showSpinner ? View.VISIBLE : View.GONE);

        if (appsLoadFailed) {
            emptyText.setText(R.string.apps_load_failed);
            emptyActionBtn.setText(R.string.check_retry);
            emptyActionBtn.setOnClickListener(v -> loadInstalledAppsAsync());
            emptyActionBtn.setVisibility(View.VISIBLE);
        } else if (showSpinner) {
            emptyText.setText(R.string.loading_apps);
            emptyActionBtn.setVisibility(View.GONE);
        } else if (allApps.isEmpty()) {
            emptyText.setText(R.string.no_installed_apps);
            emptyActionBtn.setText(R.string.check_retry);
            emptyActionBtn.setOnClickListener(v -> loadInstalledAppsAsync());
            emptyActionBtn.setVisibility(View.VISIBLE);
        } else if (!query.isEmpty()) {
            emptyText.setText(R.string.no_match);
            emptyActionBtn.setText(R.string.action_clear);
            emptyActionBtn.setOnClickListener(v -> {
                if (searchInput != null) searchInput.setText("");
            });
            emptyActionBtn.setVisibility(View.VISIBLE);
        } else if (filter == FILTER_SELECTED) {
            emptyText.setText(R.string.empty_selected_apps);
            emptyActionBtn.setText(R.string.filter_all);
            emptyActionBtn.setOnClickListener(v -> setGamesFilter(FILTER_ALL));
            emptyActionBtn.setVisibility(View.VISIBLE);
        } else {
            emptyText.setText(R.string.no_match);
            emptyActionBtn.setText(R.string.filter_all);
            emptyActionBtn.setOnClickListener(v -> setGamesFilter(FILTER_ALL));
            emptyActionBtn.setVisibility(View.VISIBLE);
        }
    }

    private void toggleAppSelection(AppEntry e, boolean targetSelected) {
        if (targetSelected) {
            if (!selectedPackages.add(e.packageName)) return;
            FpsApplier.setPackageIgnored(this, e.packageName, false);
            hideUndoBanner();
            appendLog("Added " + e.packageName);
        } else {
            if (!selectedPackages.remove(e.packageName)) return;
            FpsApplier.setPackageIgnored(this, e.packageName, true);
            showUndoBanner(e.packageName, e.label);
            appendLog("Removed " + e.packageName);
        }
        FpsApplier.savePackages(this, selectedPackages);
        updateFilterChips();
        refreshList();
        refreshHomeGames();
        applyNow(true, "Selection updated");
    }

    private void showUndoBanner(String pkg, String label) {
        lastRemovedPkg = pkg;
        lastRemovedLabel = label;
        if (undoBanner == null || undoBannerText == null) return;
        undoBannerText.setText(getString(R.string.game_removed_undo, label));
        undoBanner.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideUndoRunnable);
        ui.postDelayed(hideUndoRunnable, 4500L);
    }

    private void hideUndoBanner() {
        ui.removeCallbacks(hideUndoRunnable);
        lastRemovedPkg = null;
        lastRemovedLabel = null;
        if (undoBanner != null) {
            undoBanner.setVisibility(View.GONE);
        }
    }

    private void undoLastRemoval() {
        if (lastRemovedPkg == null) return;
        String pkg = lastRemovedPkg;
        lastRemovedPkg = null;
        lastRemovedLabel = null;
        ui.removeCallbacks(hideUndoRunnable);
        if (undoBanner != null) undoBanner.setVisibility(View.GONE);

        selectedPackages.add(pkg);
        FpsApplier.setPackageIgnored(this, pkg, false);
        FpsApplier.savePackages(this, selectedPackages);
        appendLog("Restored " + pkg);
        updateFilterChips();
        refreshList();
        refreshHomeGames();
        applyNow(false, "Selection restored");
    }

    private CharSequence buildGameBadgeLine(AppEntry e) {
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
        }
        int own = FpsApplier.getGameFps(this, e.packageName);
        if (own > 0) {
            if (sb.length() > 0) sb.append("  \u00B7  ");
            int st = sb.length();
            sb.append(getString(R.string.profile_custom_badge, FpsApplier.getEffectiveGameFps(this, e.packageName)));
            sb.setSpan(new ForegroundColorSpan(UiHelper.getAccentColor(this)), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if (selectedPackages.contains(e.packageName) || e.isGame) {
            if (sb.length() > 0) sb.append("  \u00B7  ");
            int st = sb.length();
            sb.append(getString(R.string.profile_global_short));
            sb.setSpan(new ForegroundColorSpan(UiHelper.COL_DIM), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private static final class GameRowHolder {
        final LinearLayout card;
        final ImageView icon;
        final TextView name;
        final TextView pkg;
        final TextView badgeLine;
        final TextView ratePill;
        final FrameLayout actionBtn;
        final FrameLayout checkCircle;
        final ImageView checkIcon;
        final TextView addPill;

        GameRowHolder(LinearLayout card, ImageView icon, TextView name, TextView pkg,
                      TextView badgeLine, TextView ratePill, FrameLayout actionBtn,
                      FrameLayout checkCircle, ImageView checkIcon, TextView addPill) {
            this.card = card;
            this.icon = icon;
            this.name = name;
            this.pkg = pkg;
            this.badgeLine = badgeLine;
            this.ratePill = ratePill;
            this.actionBtn = actionBtn;
            this.checkCircle = checkCircle;
            this.checkIcon = checkIcon;
            this.addPill = addPill;
        }
    }

    private final class GamesAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return filteredApps.size();
        }

        @Override
        public AppEntry getItem(int position) {
            return filteredApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return filteredApps.get(position).packageName.hashCode();
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            GameRowHolder h;
            if (convertView == null) {
                LinearLayout card = new LinearLayout(MainActivity.this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(14), dp(12), dp(8), dp(12));

                ImageView icon = new ImageView(MainActivity.this);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                icon.setClipToOutline(true);
                icon.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
                    }
                });
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(44), dp(44));
                ip.rightMargin = dp(12);
                card.addView(icon, ip);

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);

                TextView name = UiHelper.text(MainActivity.this, "", 15f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(name);

                TextView pkg = UiHelper.text(MainActivity.this, "", 12f, 0xFF8B97AC, UiHelper.TF_REGULAR);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.END);
                pkg.setPadding(0, dp(3), 0, 0);
                col.addView(pkg);

                TextView badgeLine = UiHelper.text(MainActivity.this, "", 10.5f, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
                badgeLine.setSingleLine(true);
                badgeLine.setEllipsize(TextUtils.TruncateAt.END);
                badgeLine.setPadding(0, dp(4), 0, 0);
                col.addView(badgeLine);

                card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView ratePill = UiHelper.text(MainActivity.this, "", 11.5f, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
                ratePill.setGravity(Gravity.CENTER);
                ratePill.setSingleLine(true);
                ratePill.setMinHeight(dp(34));
                ratePill.setPadding(dp(10), dp(6), dp(10), dp(6));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.leftMargin = dp(8);
                card.addView(ratePill, rp);

                FrameLayout actionBtn = new FrameLayout(MainActivity.this);
                actionBtn.setFocusable(true);
                actionBtn.setClickable(true);
                actionBtn.setMinimumWidth(dp(48));
                actionBtn.setMinimumHeight(dp(48));
                actionBtn.setBackground(UiHelper.ripple(MainActivity.this, null, 14));

                FrameLayout checkCircle = new FrameLayout(MainActivity.this);
                GradientDrawable checkBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{UiHelper.COL_CYAN, UiHelper.COL_BLUE});
                checkBg.setShape(GradientDrawable.OVAL);
                checkCircle.setBackground(checkBg);
                ImageView checkIcon = UiHelper.icon(MainActivity.this, R.drawable.ui_check, Color.WHITE, 16);
                checkCircle.addView(checkIcon, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
                actionBtn.addView(checkCircle, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));

                TextView addPill = UiHelper.text(MainActivity.this, getString(R.string.game_add_short),
                    11.5f, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
                addPill.setGravity(Gravity.CENTER);
                addPill.setSingleLine(true);
                addPill.setPadding(dp(10), dp(6), dp(10), dp(6));
                addPill.setBackground(UiHelper.pillBg(MainActivity.this, 0xFF162338, 0xFF284166, 99));
                FrameLayout.LayoutParams aplp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                aplp.leftMargin = dp(4);
                aplp.rightMargin = dp(4);
                actionBtn.addView(addPill, aplp);

                LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
                ablp.leftMargin = dp(4);
                card.addView(actionBtn, ablp);

                h = new GameRowHolder(card, icon, name, pkg, badgeLine, ratePill, actionBtn, checkCircle, checkIcon, addPill);
                card.setTag(h);
                convertView = card;
            } else {
                h = (GameRowHolder) convertView.getTag();
            }

            final AppEntry e = getItem(position);
            final boolean isAdded = selectedPackages.contains(e.packageName);

            int fill = isAdded ? 0xFF0F2038 : 0xFF0E1729;
            int stroke = isAdded ? 0xFF264D80 : 0xFF1E2B40;
            h.card.setBackground(UiHelper.ripple(MainActivity.this, UiHelper.pillBg(MainActivity.this, fill, stroke, 16), 16));

            h.icon.setImageDrawable(e.icon);
            h.icon.setContentDescription(e.label);
            h.name.setText(e.label);
            h.pkg.setText(e.packageName);

            CharSequence badgeText = buildGameBadgeLine(e);
            if (badgeText.length() > 0) {
                h.badgeLine.setText(badgeText);
                h.badgeLine.setVisibility(View.VISIBLE);
            } else {
                h.badgeLine.setVisibility(View.GONE);
            }

            if (isAdded || e.isGame) {
                int ownFps = FpsApplier.getGameFps(MainActivity.this, e.packageName);
                boolean isCustom = ownFps > 0;
                int fps = resolveGameBadgeFps(e);
                boolean high = fps > 60;
                int accent = UiHelper.getAccentColor(MainActivity.this);
                int pillFill = isCustom ? UiHelper.alpha(accent, 0.18f) : (high ? 0xFF132D52 : 0xFF1A2334);
                int pillStroke = isCustom ? UiHelper.alpha(accent, 0.55f) : (high ? 0xFF254D85 : 0xFF2B384F);
                int pillText = isCustom ? accent : (high ? UiHelper.COL_PRIMARY : 0xFF94A3B8);
                h.ratePill.setText(fps + "Hz");
                h.ratePill.setTextColor(pillText);
                h.ratePill.setBackground(UiHelper.ripple(MainActivity.this,
                    UiHelper.pillBg(MainActivity.this, pillFill, pillStroke, 99), 99));
                h.ratePill.setContentDescription(getString(R.string.game_settings_label, e.label));
                h.ratePill.setVisibility(View.VISIBLE);
                h.ratePill.setOnClickListener(v -> showGameSheet(e));
            } else {
                h.ratePill.setVisibility(View.GONE);
                h.ratePill.setOnClickListener(null);
            }

            h.checkCircle.setVisibility(isAdded ? View.VISIBLE : View.GONE);
            h.addPill.setVisibility(isAdded ? View.GONE : View.VISIBLE);
            h.actionBtn.setContentDescription(getString(isAdded ? R.string.cd_remove_game : R.string.cd_add_game, e.label));
            h.actionBtn.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                toggleAppSelection(e, !isAdded);
            });

            h.card.setOnClickListener(v -> {
                if (isAdded || e.isGame) {
                    showGameSheet(e);
                } else {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    toggleAppSelection(e, true);
                }
            });
            h.card.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                showGameSheet(e);
                return true;
            });

            return convertView;
        }
    }

    // ---------------------------------------------------------------- game sheet

    private void showGameSheet(AppEntry e) {
        if (gameSheetDialog != null && gameSheetDialog.isShowing()) {
            gameSheetDialog.dismiss();
        }
        GameCaps.Info caps = GameCaps.get(e.packageName);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        iv.setContentDescription(e.label);
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
            }
        });
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(48), dp(48));
        ip.rightMargin = dp(14);
        head.addView(iv, ip);

        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.addView(UiHelper.text(this, e.label, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView pkgLine = UiHelper.text(this, e.packageName, 12.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        pkgLine.setPadding(0, dp(3), 0, 0);
        pkgLine.setSingleLine(true);
        pkgLine.setEllipsize(TextUtils.TruncateAt.END);
        hc.addView(pkgLine);

        TextView tagLine = UiHelper.text(this, "", 11.5f, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
        tagLine.setPadding(0, dp(4), 0, 0);
        CharSequence badgeSeq = buildGameBadgeLine(e);
        tagLine.setText(badgeSeq);
        tagLine.setVisibility(badgeSeq.length() > 0 ? View.VISIBLE : View.GONE);
        hc.addView(tagLine);
        head.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(head);

        int globalDefault = FpsApplier.getEffectiveTargetFps(this);
        TextView profileStatusPill = UiHelper.chip(this, "", UiHelper.getAccentColor(this));
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pslp.topMargin = dp(12);
        c.addView(profileStatusPill, pslp);

        TextView notManagedHint = UiHelper.text(this, getString(R.string.profile_not_managed_hint),
            12f, UiHelper.COL_WARN, UiHelper.TF_REGULAR);
        notManagedHint.setLineSpacing(dp(2), 1f);
        notManagedHint.setPadding(dp(12), dp(8), dp(12), dp(8));
        notManagedHint.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_WARN, 0.08f),
            UiHelper.alpha(UiHelper.COL_WARN, 0.28f), 12));
        notManagedHint.setVisibility(selectedPackages.contains(e.packageName) ? View.GONE : View.VISIBLE);
        c.addView(notManagedHint, UiHelper.matchWrap(this, 10));

        TextView tip = UiHelper.text(this, caps != null ? caps.note : getString(R.string.dlg_tip_unknown),
            13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(14), 0, 0);
        c.addView(tip);

        TextView rateLabel = UiHelper.overline(this, getString(R.string.dlg_rate_title), UiHelper.COL_DIM);
        rateLabel.setPadding(dp(2), dp(18), 0, dp(10));
        c.addView(rateLabel);

        final List<View> rateOptions = new ArrayList<>();

        // Full-width "Global default" option so localized labels never truncate
        LinearLayout defaultOpt = new LinearLayout(this);
        defaultOpt.setOrientation(LinearLayout.HORIZONTAL);
        defaultOpt.setGravity(Gravity.CENTER_VERTICAL);
        defaultOpt.setMinimumHeight(dp(48));
        defaultOpt.setPadding(dp(14), dp(10), dp(14), dp(10));
        defaultOpt.setTag(0);
        TextView defTitle = UiHelper.text(this, getString(R.string.rate_default_row, globalDefault),
            14f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        defTitle.setTag("label");
        defaultOpt.addView(defTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView defCheck = UiHelper.icon(this, R.drawable.ui_check, UiHelper.COL_ON_PRIMARY, 16);
        defCheck.setTag("check");
        defaultOpt.addView(defCheck);
        c.addView(defaultOpt, UiHelper.matchWrap(this, 0));
        rateOptions.add(defaultOpt);

        // Device-supported refresh rates row
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        int[] rates = FpsApplier.selectableRates(this);
        for (int i = 0; i < rates.length; i++) {
            final int rate = rates[i];
            boolean locked = FpsApplier.isRateLocked(this, rate);
            TextView o = UiHelper.text(this, (locked ? "\uD83D\uDD12 " : "") + rate + " Hz",
                13.5f, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setSingleLine(true);
            o.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
            o.setTag(rate);
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            if (i > 0) olp.leftMargin = dp(4);
            seg.addView(o, olp);
            rateOptions.add(o);
        }
        c.addView(seg, UiHelper.matchWrap(this, 10));

        final TextView[] resetBtnHolder = new TextView[1];
        Runnable updateProfileViews = () -> {
            int own = FpsApplier.getGameFps(this, e.packageName);
            boolean isCustom = own > 0;
            int eff = FpsApplier.getEffectiveGameFps(this, e.packageName);
            if (isCustom) {
                UiHelper.setChip(this, profileStatusPill,
                    getString(R.string.profile_status_custom, eff), UiHelper.getAccentColor(this));
            } else {
                UiHelper.setChip(this, profileStatusPill,
                    getString(R.string.profile_status_default, globalDefault), UiHelper.COL_MUTED);
            }
            stylePerGameOptions(rateOptions, own);
            CharSequence updatedBadge = buildGameBadgeLine(e);
            tagLine.setText(updatedBadge);
            tagLine.setVisibility(updatedBadge.length() > 0 ? View.VISIBLE : View.GONE);
            if (resetBtnHolder[0] != null) {
                resetBtnHolder[0].setVisibility(isCustom ? View.VISIBLE : View.GONE);
            }
        };

        Runnable applyProfileChange = () -> {
            updateProfileViews.run();
            if (gamesAdapter != null) gamesAdapter.notifyDataSetChanged();
            refreshHomeGames();
            if (selectedPackages.contains(e.packageName)) {
                applyNow(false, "Game profile");
            } else if (refreshSmartGameModeUi != null) {
                refreshSmartGameModeUi.run();
            }
        };

        TextView resetDefaultBtn = UiHelper.button(this,
            getString(R.string.profile_reset_default, globalDefault),
            R.drawable.ui_refresh, false, v -> {
                if (FpsApplier.getGameFps(this, e.packageName) == 0) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                FpsApplier.setGameFps(this, e.packageName, 0);
                applyProfileChange.run();
                Toast.makeText(this, getString(R.string.game_rate_default, e.label), Toast.LENGTH_SHORT).show();
                appendLog(e.packageName + " profile reset to global default");
            });
        ((LinearLayout.LayoutParams) resetDefaultBtn.getLayoutParams()).topMargin = dp(10);
        resetBtnHolder[0] = resetDefaultBtn;
        c.addView(resetDefaultBtn);

        View.OnClickListener ratePickListener = v -> {
            int val = (Integer) v.getTag();
            if (val > 0 && FpsApplier.isRateLocked(this, val)) {
                v.performHapticFeedback(HapticFeedbackConstants.REJECT);
                Toast.makeText(this, getString(R.string.rate_locked,
                    FpsApplier.getSystemRefreshSetting(this), val), Toast.LENGTH_LONG).show();
                return;
            }
            if (val == FpsApplier.getGameFps(this, e.packageName)) {
                return;
            }
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            FpsApplier.setGameFps(this, e.packageName, val);
            applyProfileChange.run();
            Toast.makeText(this, val == 0
                ? getString(R.string.game_rate_default, e.label)
                : getString(R.string.game_rate_saved, e.label, val), Toast.LENGTH_SHORT).show();
            appendLog(e.packageName + " rate " + (val == 0 ? "default" : val + "Hz"));
        };
        for (View opt : rateOptions) {
            opt.setOnClickListener(ratePickListener);
        }
        updateProfileViews.run();

        final Dialog sheet = UiHelper.sheet(this, c);
        sheet.setOnDismissListener(d -> {
            if (gameSheetDialog == sheet) {
                gameSheetDialog = null;
            }
        });
        gameSheetDialog = sheet;

        final boolean currentlyAdded = selectedPackages.contains(e.packageName);
        TextView membershipBtn = UiHelper.button(this,
            getString(currentlyAdded ? R.string.game_remove_full : R.string.game_add_full),
            currentlyAdded ? 0 : R.drawable.ui_add,
            !currentlyAdded,
            v -> {
                sheet.dismiss();
                toggleAppSelection(e, !currentlyAdded);
            });
        if (currentlyAdded) {
            membershipBtn.setTextColor(UiHelper.COL_ERROR);
            membershipBtn.setBackground(UiHelper.ripple(this,
                UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_ERROR, 0.10f),
                    UiHelper.alpha(UiHelper.COL_ERROR, 0.32f), 18), 18));
        }
        ((LinearLayout.LayoutParams) membershipBtn.getLayoutParams()).topMargin = dp(14);
        c.addView(membershipBtn);

        TextView report = UiHelper.button(this, getString(R.string.check_game_help), R.drawable.ui_gauge, false, v -> {
            sheet.dismiss();
            showGameCheck(e);
        });
        ((LinearLayout.LayoutParams) report.getLayoutParams()).topMargin = dp(10);
        c.addView(report);

        TextView close = UiHelper.button(this, getString(R.string.dlg_close), 0, false, v -> sheet.dismiss());
        close.setBackground(UiHelper.ripple(this, null, 18));
        close.setTextColor(UiHelper.COL_MUTED);
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(4);
        c.addView(close);

        sheet.show();
    }

    private void stylePerGameOptions(List<View> opts, int selected) {
        for (View v : opts) {
            int val = (Integer) v.getTag();
            boolean on = val == selected;
            boolean locked = val > 0 && FpsApplier.isRateLocked(this, val);
            if (v instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) v;
                TextView lbl = row.findViewWithTag("label");
                View chk = row.findViewWithTag("check");
                if (lbl != null) {
                    lbl.setTextColor(on ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_TEXT);
                }
                if (chk != null) {
                    chk.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
                }
                row.setBackground(on
                    ? UiHelper.ripple(this, UiHelper.gradientBg(this, 14, UiHelper.COL_PRIMARY, 0xFF818CF8), 14)
                    : UiHelper.ripple(this, UiHelper.pillBg(this, UiHelper.COL_SURFACE_2, UiHelper.COL_OUTLINE, 14), 14));
            } else if (v instanceof TextView) {
                TextView tv = (TextView) v;
                tv.setTextColor(on ? UiHelper.COL_ON_PRIMARY : locked ? UiHelper.COL_DIM : UiHelper.COL_MUTED);
                tv.setBackground(on
                    ? UiHelper.gradientBg(this, 12, UiHelper.COL_PRIMARY, 0xFF818CF8)
                    : UiHelper.ripple(this, null, 12));
            }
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



    // ---------------------------------------------------------------- apply & check

    private void syncServiceState(boolean enabled) {
        Intent svc = new Intent(this, Auto120Service.class);
        try {
            if (enabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
            } else {
                stopService(svc);
            }
        } catch (Throwable t) {
            Log.e(AppConfig.LOG_TAG, "Failed to sync service state", t);
        }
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
        private final long[] dts = new long[24];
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
            } else if (frameTimeNanos - lastReportNs >= 350_000_000L && count >= 6) {
                lastReportNs = frameTimeNanos;
                long[] sample = Arrays.copyOf(dts, count);
                Arrays.sort(sample);
                float fps = 1_000_000_000f / sample[sample.length / 2];
                updateLiveFpsDisplay(fps);
                if (fpsGraphView != null) {
                    fpsGraphView.addSample(fps);
                }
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
