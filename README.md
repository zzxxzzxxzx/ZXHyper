# ZXHyper

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](app/build.gradle.kts)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-36-22D3EE?style=flat-square)](app/build.gradle.kts)
[![Language](https://img.shields.io/badge/Language-Java%2011-ED8B00?style=flat-square)](app/build.gradle.kts)
[![Package ID](https://img.shields.io/badge/Package-com.zxhyper.app-3B82F6?style=flat-square)](app/build.gradle.kts)

**ZXHyper** is an independent native Android (Java) application evolved from [Hyper120](https://github.com/Rohan-Reyes/Hyper120) by **Rohan Reyes**. It unlocks high refresh rates (`90Hz`, `120Hz`, `144Hz+`) for selected games on **Xiaomi, Redmi, and POCO** devices running HyperOS or MIUI—without root access or a PC—while keeping adaptive refresh rates intact for the rest of the system.

- **Repository:** https://github.com/zzxxzzxxzx/ZXHyper
- **Package ID:** `com.zxhyper.app`
- **Issue Tracker / Device Reports:** https://github.com/zzxxzzxxzx/ZXHyper/issues/new/choose

> **Attribution & Licensing Notice:** ZXHyper is an independent derivative evolved from **Hyper120** (`com.custom.game120hz`) by **Rohan Reyes**. Upstream `Hyper120` does not include an open-source `LICENSE` file; see [`NOTICE.md`](NOTICE.md) for current attribution and redistribution status.

---

## 1. Project Introduction

On many Xiaomi, Redmi, and POCO devices, HyperOS and MIUI system power management (`com.miui.powerkeeper`) caps games at **60Hz** even when the display is configured for 120Hz or higher.

ZXHyper (`com.zxhyper.app`) uses its own package identity, preferences (`zxhyper_prefs`), notification channel, foreground service, and signing configuration so it can run independently alongside upstream builds. It requests higher refresh-rate overrides only for user-selected apps and games, preserving normal battery-saving adaptive refresh behavior elsewhere.

### Refresh Rate vs. In-Game FPS

Unlocking the **display refresh rate (`Hz`)** and achieving **in-game frame rate (`FPS`)** are two separate measurements:

- **Display refresh rate (`Hz`)** is how often the screen updates per second, controlled by Android display modes and HyperOS PowerKeeper.
- **In-game FPS** is how many frames the game engine actually renders per second.

ZXHyper removes the system refresh-rate cap for selected apps and measures `Choreographer` frame delivery on its own UI (`Live FPS` on the dashboard and the full-screen `Check override` tester). However, each game still enforces its own maximum frame-rate limit, graphics settings, device whitelists, and thermal throttling.

---

## 2. Key Features

### Implemented Features

| Feature | Implementation | Status |
|---|---|---|
| **Gaming Performance Dashboard** | 4-tab navigation (`Home`, `Statistics`, `Games`, `About`) with `RefreshRateGaugeView` arc gauge, live service status, game carousel, and 2x2 quick actions | Implemented |
| **Per-App & Per-Game Refresh Rates** | Supports standard panel modes detected via `DisplayManager` (`60`, `90`, `120`, `144`, `165`, `185` Hz) with global target and per-game overrides | Implemented |
| **Live FPS & Override Verification** | Passive `Choreographer` FPS readout on Home, inline `OverrideCheck` verification, and dedicated `FpsTesterActivity` with motion preview and frame-pacing stats | Implemented |
| **Game Management & Auto-Detection** | Searchable app/game list (`All`, `Selected`, `Games`), automatic game detection (`CATEGORY_GAME` / `FLAG_IS_GAME`), and `PackageReceiver` auto-add on new installs | Implemented |
| **Bundled Compatibility Tags & FAQ** | Offline compatibility tags (`UP TO 120`, `90 MAX`, `60 MAX`) from `res/raw/games.json` and multi-language FAQ (`en`, `es`, `in`) from `res/raw/faq.json` | Implemented |
| **Background Override Service** | `Auto120Service` foreground service re-applying overrides every 15s while the screen is interactive, plus `BootReceiver` startup restore | Requires HyperOS/MIUI PowerKeeper |
| **Home Widget & Quick Settings Tile** | `ZXHyperWidget` home-screen widget and `ZXHyperTileService` Quick Settings tile for one-tap rate switching and toggling | Implemented (MIUI shortcut perm may apply) |
| **Diagnostics & Activity Log** | Real-time PowerKeeper broadcast log, device/ROM diagnostic report copy, pre-filled GitHub issue reporting, and GitHub Releases check (`UpdateChecker`) | Implemented |

### Features Requiring Xiaomi / HyperOS System Support

- **Refresh-Rate Override Mechanism:** Sends `com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE` broadcasts (`override_pkg_name`, `override_freshrate`) targeting `com.miui.powerkeeper`. Devices without Xiaomi's PowerKeeper service report **PowerKeeper missing** and cannot apply overrides.
- **MIUI / HyperOS Keep-Alive Shortcuts:** Direct links to `com.miui.securitycenter` Autostart management and MIUI Home-screen shortcut permissions (`app-op 10017`) fall back to standard Android App Info on non-Xiaomi ROMs.

### Planned / Not Yet Active

- **Remote Compatibility & FAQ Feeds:** `GAMES_FEED_URL`, `FAQ_FEED_URL`, `UPDATE_MANIFEST_URL`, and `USAGE_PING_URL` in `AppConfig.java` are currently empty strings (`""`), so remote JSON feed refreshes and usage pings are inactive until configured.
- **Remaining Visual Brand Assets:** While the main dashboard uses ZXHyper's custom vector logo (`ic_zx_logo.xml`) and UI icons, inherited Hyper120 launcher, tile, and widget preview resources listed in [`NOTICE.md`](NOTICE.md) are scheduled for custom ZXHyper replacement.

---

## 3. Supported Devices and Compatibility

- **Target Devices:** Xiaomi, Redmi, and POCO smartphones and tablets running **HyperOS** or **MIUI** on **Android 8.0+ (API 26+)**.
- **Display Requirement:** Hardware support for `90Hz`, `120Hz`, or higher (`Display.Mode`), with **Settings → Display → Refresh rate** set to the highest available option.
- **Non-Xiaomi / Custom AOSP ROMs:** App UI, display-mode inspection, and local `Choreographer` FPS measurement run normally, but PowerKeeper override broadcasts have no effect when `com.miui.powerkeeper` is absent.

<details>
<summary><strong>Bundled Game Compatibility Reference (<code>data/games.json</code>)</strong></summary>

ZXHyper unlocks the display cap; individual games enforce their own maximum frame rates.

<!-- games:table -->
| ✅ Up to 120 (turn it on in the game) | 🔵 90 max | 🟠 60 max (game's own limit) |
|---|---|---|
| **Mobile Legends: Bang Bang**: HyperOS 4 working report on Redmi K90 Pro Max | **Free Fire / Free Fire MAX**: Up to 90 FPS where supported; mixed results on POCO F6 Indonesia | **Roblox**: Capped at 60. Measured: 60 FPS while the screen ran at 120Hz |
| **Call of Duty: Mobile**: FPS varies by device, regional build and game mode |  | **Genshin Impact**: 120 is iPhone / iPad only |
| **PUBG Mobile / BGMI**: Graphics: Smooth → Frame Rate: Ultra Extreme |  | **Honkai: Star Rail**: 120 is iPhone / iPad only |
| **Honor of Kings**: Settings → Graphics → 120 FPS |  | **Zenless Zone Zero**: Locked to 60 on phones |
| **League of Legends: Wild Rift**: Graphics → 90 / 120 on supported phones |  | **Wuthering Waves**: The 120 option was removed |
| **Delta Force**: Up to 90 / 120 on supported phones |  | **Pokémon UNITE**: High frame rate mode = 60 |
| **Standoff 2**: Settings → Video → Target frame rate 120 |  | **PPSSPP (PSP games)**: PSP games run at their original 60 / 30 |
| **Brawl Stars**: Up to 120 on supported devices; POCO F5 Pro EEA report stayed at 60 |  | **Bus Simulator Indonesia**: In-game frame-rate setting tops out at 60 |
| **Clash of Clans**: Above 60 reported on POCO F6 India; mixed across devices |  | **Truckers of Europe 3**: In-game frame-rate setting tops out at 60 |
| **Clash Royale**: 120 FPS reported by a POCO X7 Pro player |  | **eFootball**: Graphics → Frame Rate tops out at 60 |
| **Minecraft**: Xiaomi 14: 60 → 119 FPS in Game Turbo |  | **Monster Hunter Now**: 30 on the map, 60 in hunts |
| **Asphalt Legends**: High FPS varies by device; POCO F6 report stayed at 60 |  | **Archero 2**: Measured: 60 FPS in the lobby on a Xiaomi 14 |
| **CSR 2**: Up to 120 |  |  |
| **Top Drives**: Settings → High FPS (120 if supported) |  |  |
| **Pokémon GO**: Settings → Advanced → Native refresh rate |  |  |
| **EA SPORTS FC Mobile**: 90 / 120 only on some phones |  |  |
| **World of Tanks Blitz**: 120 FPS reported on POCO F8 Ultra with HyperOS 4 |  |  |
| **Block Blast!**: Measured: 120 FPS on a Xiaomi 14 with Hyper120 |  |  |
| **Spaceflight Simulator**: Measured: 120 FPS on a Xiaomi 14 with Hyper120 |  |  |
| **8 Ball Pool**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Subway Surfers**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadow Fight 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadow Fight 3**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadowgun Legends**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Dead Trigger 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Pixel Gun 3D**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Plants vs Zombies 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Soul Knight**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Hill Climb Racing 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Temple Run 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Sonic Dash**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Marvel Contest of Champions**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Mortal Kombat**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Injustice 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Summoners War**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Toon Blast**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Tank Stars**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Stick War: Legacy**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Traffic Rider**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Bullet Force**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Mini Metro**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Alto's Odyssey**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Grimvalor**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Super Mario Run**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Dragon Ball Legends**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Old School RuneScape**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Fortnite**: Xiaomi Pad 8 Pro: 120 FPS initially; 60 FPS after warming up |  |  |
<!-- /games:table -->

- **60 MAX:** <!-- games:names60 -->Roblox, Genshin Impact, Honkai: Star Rail, Zenless Zone Zero, Wuthering Waves, Pokémon UNITE, PPSSPP (PSP games), Bus Simulator Indonesia, Truckers of Europe 3, eFootball, Monster Hunter Now and Archero 2<!-- /games:names60 -->
- **90 MAX:** <!-- games:names90 -->Free Fire / Free Fire MAX<!-- /games:names90 -->
- **Up to 120:** <!-- games:names120 -->Mobile Legends: Bang Bang, Call of Duty: Mobile, PUBG Mobile / BGMI, Honor of Kings, League of Legends: Wild Rift, Delta Force, Standoff 2, Brawl Stars, Clash of Clans, Clash Royale, Minecraft, Asphalt Legends, CSR 2, Top Drives, Pokémon GO, EA SPORTS FC Mobile, World of Tanks Blitz, Block Blast!, Spaceflight Simulator, 8 Ball Pool, Subway Surfers, Shadow Fight 2, Shadow Fight 3, Shadowgun Legends, Dead Trigger 2, Pixel Gun 3D, Plants vs Zombies 2, Soul Knight, Hill Climb Racing 2, Temple Run 2, Sonic Dash, Marvel Contest of Champions, Mortal Kombat, Injustice 2, Summoners War, Toon Blast, Tank Stars, Stick War: Legacy, Traffic Rider, Bullet Force, Mini Metro, Alto's Odyssey, Grimvalor, Super Mario Run, Dragon Ball Legends, Old School RuneScape and Fortnite<!-- /games:names120 -->

</details>

---

## 4. Screenshots

| Home-Screen Widget Preview (`res/drawable-nodpi/widget_preview.png`) |
|---|
| ![ZXHyper Widget Preview](res/drawable-nodpi/widget_preview.png) |

> Live device screenshots of the redesigned `Home`, `Statistics`, `Games`, and `About` tabs are not yet committed to the repository.

---

## 5. Installation

Prebuilt GitHub Releases are not claimed here; you can install the debug APK built from source (`app/build/outputs/apk/debug/app-debug.apk` or the local `ZXHyper.apk` build artifact when present) by following these steps:

1. Build or obtain the `com.zxhyper.app` APK (see [Build from Source](#6-build-from-source)).
2. Install it on a Xiaomi, Redmi, or POCO device running Android 8.0+ (API 26+). Because `com.zxhyper.app` is distinct from `com.custom.game120hz`, it installs cleanly alongside Hyper120.
3. Set **Settings → Display → Refresh rate** to the highest rate your display supports.
4. Complete the 3-step onboarding guide, or open **About → Open App info** to enable **Autostart** and set **Battery saver** to **No restrictions** so HyperOS keeps `Auto120Service` active.
5. Select your games in the **Games** tab and enable the highest frame-rate setting inside each game.

---

## 6. Build from Source

### Gradle Configuration

- **Android Gradle Plugin:** `9.0.1` (`gradle/libs.versions.toml`)
- **Gradle Wrapper Target:** `9.3.1` (`gradle/wrapper/gradle-wrapper.properties`)
- **SDK Levels:** `minSdk = 26`, `compileSdk = 36.1`, `targetSdk = 36`
- **Java Toolchain:** Java 11 (`compose = false`, `buildConfig = false`, no third-party runtime dependencies)

### Clone & Build

```bash
git clone https://github.com/zzxxzzxxzx/ZXHyper.git
cd ZXHyper

# Standard Gradle wrapper build (when gradlew is present or generated via `gradle wrapper`):
./gradlew :app:assembleDebug

# Or directly using a local Gradle 9.3.1+ installation:
gradle :app:assembleDebug
```

> **Note:** The `gradlew` executable script is not currently committed in the repository root alongside `gradle/wrapper/gradle-wrapper.properties`. Run `gradle :app:assembleDebug` directly with a local Gradle installation, run `gradle wrapper` first to generate `./gradlew`, or open the project in Android Studio.

Compiled debug APK output path:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Unit / Robolectric tests:

```bash
./gradlew :app:testDebugUnitTest
# or: gradle :app:testDebugUnitTest
```

### Syncing Bundled Game & FAQ Datasets

After modifying `data/games.json` or `data/faq.json`:

```bash
python3 tools/sync_games.py
```

This regenerates `res/raw/games.json`, `res/raw/faq.json`, and updates the compatibility blocks inside `README.md`.

---

## 7. Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                  # Android app module (:app), SDK 26..36, Java 11
│   └── src/
│       ├── main/AndroidManifest.xml      # Authoritative manifest (permissions, services, receivers)
│       ├── test/                         # Unit & Robolectric test scaffolding
│       └── androidTest/                  # Instrumentation test template
├── src/com/zxhyper/app/
│   ├── config/                           # AppConfig, AppPreferences
│   ├── core/                             # FpsApplier, GameCaps
│   ├── service/                          # Auto120Service, BootReceiver, PackageReceiver, ZXHyperTileService
│   ├── ui/                               # MainActivity, RefreshRateGaugeView, StatisticsTabHelper,
│   │                                     # AboutTabHelper, AboutActivity, FpsTesterActivity,
│   │                                     # OnboardingActivity, ZXHyperWidget
│   ├── util/                             # UiHelper, FaqData, UpdateChecker
│   └── xiaomi/                           # XiaomiSystem (PowerKeeper broadcast & MIUI helpers)
├── res/                                  # Drawables, widget layout, strings (en/es/in), raw JSON
├── data/                                 # Editable games.json and faq.json source datasets
├── tools/                                # Dataset sync and icon/asset utility scripts
├── gradle/                               # Version catalog (libs.versions.toml) & wrapper properties
├── build.gradle.kts                      # Root Gradle configuration
├── settings.gradle.kts                   # Project settings (rootProject.name = "ZXHyper")
└── NOTICE.md                             # Upstream attribution & licensing review notice
```

---

## 8. Privacy

- **Local-Only Preferences:** Selected packages, per-game refresh rates, and service toggles are stored locally on-device in `zxhyper_prefs` with `android:allowBackup="false"`.
- **Least-Privilege Package Visibility:** The manifest does not request `QUERY_ALL_PACKAGES`; `<queries>` only checks `com.miui.powerkeeper` and launchable `CATEGORY_LAUNCHER` apps.
- **Network Requests (`INTERNET`):** Used when checking for updates via the GitHub Releases API (`https://api.github.com/repos/zzxxzzxxzx/ZXHyper/releases/latest`, cached for 6 hours) or when you explicitly tap external links (such as GitHub issue reports or source links).
- **Inactive Optional Endpoints:** `USAGE_PING_URL`, `GAMES_FEED_URL`, `FAQ_FEED_URL`, and `UPDATE_MANIFEST_URL` in `AppConfig.java` are empty (`""`), so no background usage telemetry or remote feed requests are sent in the current build even if the opt-in toggle is switched on.

---

## 9. Known Limitations

- **Xiaomi / HyperOS / MIUI Dependency:** Refresh-rate unlocking relies on `com.miui.powerkeeper` accepting the `com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE` broadcast. Firmware updates or ROMs that remove or alter PowerKeeper can block the override.
- **In-Game Engine Caps:** Games hardcoded or whitelisted to `60 FPS` (such as *Genshin Impact*, *Honkai: Star Rail*, *Roblox*, or *Zenless Zone Zero* on Android) stay capped at 60 FPS regardless of display refresh rate.
- **Background Process Killing:** HyperOS aggressively terminates background services unless **Autostart** is enabled and **Battery saver** is set to **No restrictions** for ZXHyper.
- **System Display Refresh Setting:** If **Settings → Display → Refresh rate** is set to `60Hz`, rates above `60Hz` are locked by the system.
- **Thermal Throttling:** Devices may drop refresh rate or game FPS dynamically during extended high-load sessions.

---

## 10. Credits and Attribution

- **Original Upstream Project:** [Hyper120](https://github.com/Rohan-Reyes/Hyper120) created by **Rohan Reyes**. ZXHyper is evolved from Hyper120 and preserves upstream credit; no ownership is claimed over Rohan Reyes's original work.
- **Licensing Status:** Upstream `Hyper120` does not provide a `LICENSE` file. Public redistribution or relicensing rights are currently unconfirmed—please review [`NOTICE.md`](NOTICE.md) before redistributing builds or source code.
- **Disclaimer:** ZXHyper is an independent community project and is not affiliated with, endorsed by, or sponsored by Xiaomi, Redmi, POCO, or HyperOS.
