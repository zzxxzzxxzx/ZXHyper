package com.zxhyper.app.config;

/**
 * Centralized identity, configuration, and attribution metadata for ZXHyper.
 *
 * <p>Derived from the Hyper120 project by Rohan Reyes. Update the ZXHyper repository and feed
 * constants below before publishing releases.
 */
public final class AppConfig {
    public static final String APP_NAME = "ZXHyper";
    public static final String APPLICATION_ID = "com.zxhyper.app";
    public static final String LOG_TAG = "ZXHyper";

    // Preferences & system identifiers (isolated from upstream Hyper120)
    public static final String PREFS_NAME = "zxhyper_prefs";
    public static final String NOTIFICATION_CHANNEL_ID = "zxhyper_bg";
    public static final int NOTIFICATION_ID = 120;

    // Broadcast actions owned by ZXHyper
    public static final String ACTION_WIDGET_TOGGLE = APPLICATION_ID + ".widget.TOGGLE";
    public static final String ACTION_WIDGET_NEXT_RATE = APPLICATION_ID + ".widget.NEXT_RATE";

    // ZXHyper distribution & feedback endpoints (configure for your repository before release)
    public static final String GITHUB_REPO_URL = "https://github.com/ZXHyper/ZXHyper";
    public static final String GITHUB_RELEASES_API_URL =
        "https://api.github.com/repos/ZXHyper/ZXHyper/releases/latest";
    public static final String UPDATE_MANIFEST_URL = "";
    public static final String GAMES_FEED_URL = "";
    public static final String FAQ_FEED_URL = "";
    public static final String USAGE_PING_URL = "";

    // Preserved upstream attribution
    public static final String UPSTREAM_NAME = "Hyper120";
    public static final String UPSTREAM_AUTHOR = "Rohan Reyes";
    public static final String UPSTREAM_GITHUB_URL = "https://github.com/Rohan-Reyes/Hyper120";

    private AppConfig() {}
}
