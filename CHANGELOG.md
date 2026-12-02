# Changelog

All notable changes to **ZXHyper** (`com.zxhyper.app`) are documented in this file.

## V2.3 - 2026-12-02
- Upgraded Smart Game Mode into a unified gaming control panel displaying live service status, active Global Default refresh rate, managed/custom profile counts, system refresh-rate/PowerKeeper warnings, a dynamic device-supported Global Default selector, background override & auto-add controls, managed game profiles list with loading/empty/error states, bulk "Reset all" with confirmation, and direct shortcuts to Game Management and Settings.
- Enhanced Game Profiles across Home, Games tab, and Smart Game Mode with clear visual distinction between Global Default and custom per-game refresh rates, a live profile status pill, unmanaged-app guidance, explicit "Reset to Global Default" action, responsive auto-sizing rate buttons, and duplicate-action guards.
- Preserved all core Hyper120 refresh-rate engines, PowerKeeper/Joyose integration, background services, game detection, boot receiver, and storage layers.

## V2.2 - 2026-12-02
- Fixed fatal `NullPointerException` during `MainActivity.onCreate()` in `buildSmartGameModeCard()` caused by accessing `getLayoutParams()` on `smartGameModeStatus` before attaching `LayoutParams` to its parent `LinearLayout`.
- Guarded `ZXHyperWidget.updateAll()` against null `AppWidgetManager` or widget broadcast exceptions on restricted profiles/devices.

## V2.1 - 2026-12-01
- Fixed "app keeps stopping" crashes on Android 14+ by specifying explicit `RECEIVER_EXPORTED` flags for dynamically registered screen receivers in `Auto120Service`.
- Added explicit `ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE` type specification for foreground service notifications on Android 14+ (API 34+).
- Enclosed foreground service startup calls across `MainActivity.syncServiceState`, `BootReceiver`, `ZXHyperTileService`, and `ZXHyperWidget` in comprehensive exception guards to prevent unhandled `ForegroundServiceStartNotAllowedException` crashes.
- Hardened `Auto120Service` lifecycle, periodic execution loop, and broadcast dispatches against background runtime exceptions.

## V2.0 - 2026-12-01
- Fixed fatal startup crash on Android 11+ (`NullPointerException: Attempt to invoke virtual method 'android.view.WindowInsetsController com.android.internal.policy.DecorView.getWindowInsetsController()' on a null object reference`).
- Moved edge-to-edge system bar configuration in `MainActivity` to execute safely after `setContentView()`.
- Hardened `UiHelper.setupEdgeToEdge` with defensive DecorView creation, null checks, and exception handling across API 26–36.
- Preserved all existing core systems, features, and previous changelog entries.

## V1.9 - 2026-12-01
- Redesigned Home dashboard with Dark Graphite, Electric Blue, and Cyan styling, prominent circular refresh-rate gauge, real-time FPS graph, compact device hardware bar (Model, ROM/OS version, and panel max rate), and dedicated Smart Game Mode card.
- Introduced Smart Game Mode: a unified central gaming control panel offering performance presets (Extreme 120Hz/144Hz, Balanced 90Hz, Battery 60Hz), one-tap auto-override, auto-add toggles, and direct Game Profile navigation.
- Redesigned Statistics screen with clear separation between Display Refresh Rate (Hz) and real-time rendered frame delivery (FPS), and transformed broadcast session logs into a clean, modern Activity Timeline card with toggle for raw logs.
- Added a full categorized Settings panel accessible from both header gear and Quick Actions, organized into Gaming & Refresh Rate, Appearance & Theme, System & Permissions, and Diagnostics & Privacy.
- Added Dashboard Accent customization supporting Electric Cyan, Hyper Blue, Cyber Purple, and Emerald Mint theme accents saved to `AppPreferences`.
- Preserved all core refresh-rate overrides, Xiaomi PowerKeeper/Joyose integration, background services, boot receivers, and package identity.

## V1.8 - 2026-12-01
- Added `V` prefix to all version headings in `CHANGELOG.md`.
- Incremented app version to `1.8` (`versionCode` `9`) and updated `ZXHyper.apk`.

## V1.7 - 2026-12-01
- Created `CHANGELOG.md` at the project root and restored version history from `1.0` through `1.6`.
- Incremented app version to `1.7` (`versionCode` `8`) and updated the exported root APK.

## V1.6 - 2026-12-01
- Unified all four bottom navigation destinations (`Home`, `Statistics`, `Games`, `About`) with a consistent filled icon set (`ui_nav_home`, `ui_nav_stats`, `ui_nav_games`, `ui_nav_about`).
- Redesigned the bottom navigation bar with rounded top corners, a top hairline border, cyan active capsule indicators, and responsive auto-sizing labels.
- Enabled full edge-to-edge system bar and display-cutout inset handling (`UiHelper.setupEdgeToEdge`) to prevent bottom gesture-bar overlap.
- Gave `Home`, `Statistics`, and `About` independent `ScrollView` containers (`homeScroll`, `statsScroll`, `aboutScroll`) to preserve per-tab state and scroll positions across switches, with fast guarded tab transitions and uniform `12dp` Home vertical spacing.

## V1.5 - 2026-12-01
- Upgraded the `Games` tab to a recycled `ListView` (`GamesAdapter` + `GameRowHolder`) for smooth scrolling across large app lists.
- Added search clear button, horizontal filter chips (`All`, `Selected`, `Games`), loading spinner, actionable empty/error states, distinct added vs. available row styling, and a bottom Undo banner on game removal.
- Added `PACKAGE_REMOVED` / `PACKAGE_FULLY_REMOVED` handling in `PackageReceiver` and package pruning in `FpsApplier` to keep managed games synchronized with installed apps.
- Enhanced the per-game refresh-rate sheet with a full-width Global default option, device-supported rate segments, clear selection indicators, and Add/Remove membership controls.

## V1.4 - 2026-12-01
- Unified the Home header `ZX` monogram with adaptive launcher icon vector assets and regenerated launcher mipmap densities.
- Polished `RefreshRateGaugeView`, `FpsGraphView`, and Home dashboard card proportions and spacing.
- Rewrote `README.md` for `zzxxzzxxzx/ZXHyper` with updated Gradle build instructions, project structure, privacy notes, and upstream Hyper120 attribution.

## V1.3 - 2026-12-01
- Introduced the custom `ZX` monogram app icon (`ic_zx_logo`, `ic_launcher_foreground`, `ic_launcher_background`) replacing legacy launcher branding.
- Refined the Home dashboard around the circular Display Refresh Rate arc gauge, separate live FPS readout and sparkline graph, single Background Service toggle card, My Games strip with View All, and compact 4-tile Quick Menu.

## V1.2 - 2026-12-01
- Redesigned the ZXHyper UI with a dark navy, blue, and cyan gaming performance theme across `Home`, `Statistics`, `Games`, and `About` tabs.
- Added `RefreshRateGaugeView`, `FpsGraphView`, passive `Choreographer` live FPS sampling, `StatisticsTabHelper`, and `AboutTabHelper`.

## V1.1 - 2026-12-01
- Cleaned up Gradle configuration, removed unused template dependencies, and consolidated `app/src/main/AndroidManifest.xml` as the single authoritative manifest.
- Verified `com.zxhyper.app` application identity, `ZXHyper` app label, and `NOTICE.md` upstream attribution.

## V1.0 - 2026-12-01
- Migrated and integrated the Hyper120 Java source codebase, resources, datasets (`games.json`, `faq.json`), services (`Auto120Service`, `ZXHyperTileService`), receivers (`BootReceiver`, `PackageReceiver`), and Xiaomi PowerKeeper/Joyose refresh-rate override logic into independent `ZXHyper` (`com.zxhyper.app`).
- Isolated preferences (`zxhyper_prefs`), notification channel (`zxhyper_bg`), home-screen widget (`ZXHyperWidget`), and broadcast actions in `AppConfig`.
