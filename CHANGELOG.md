# Changelog

All notable changes to **ZXHyper** (`com.zxhyper.app`) are documented in this file.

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
