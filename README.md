# Compass (Android App)

An Android compass, celestial & night-sky planetarium (with integrated Birthday Sky), Photographer's Alignment Planner, Panchang & Prayer Times (Namaz) suite, Qibla finder, AR camera compass, encrypted waypoint & Backtrack trail manager, Metal/EMF detector, scientific Vibration Meter / Seismograph, Vastu compass, trip tracker, and bubble level built with Kotlin, Jetpack Compose, and Material Design 3.

> **Privacy & On-Device Design:** Your location is used on your device. It leaves the device only when you tap an online check or use the map picker, as explained there. Magnetic declination (World Magnetic Model), Qibla bearing & distance, Sun/Moon azimuths & golden/blue hour windows, night-sky ephemerides & star catalogs, Panchang & Prayer times, Dishashool, Vastu directional zones, Backtrack breadcrumbs, Metal/EMF DSP, Vibration FFT, speed/trip metrics, and GPS coordinates are computed locally on your device. Optional online tools are turned **off by default** and require explicit consent before making any HTTPS request.

## Features
- **Precision Rotating Dial & Upright Tape**: Wraparound-safe compass dial (`359° → 0°`) with 5° / 30° ticks, adaptive smoothing (`Fast`, `Balanced`, `Smooth`), bearing lock & deviation indicator, estimated heading uncertainty (`±°`), and automatic or manual upright tape mode (`FLAT` ↔ `UPRIGHT` with pitch hysteresis).
- **Unified Active Location & "Choose on Map"**: Single shared `LocationRepository` resolving Live GPS → Encrypted Last Known → Home/Saved Place/City/Manual/Map-picked point with local nearest-city labeling, `LocationQuality` indicator, `Automatic` vs `GPS only` mode, shared `ActiveLocationChip` + `LocationPickerBottomSheet`, and a reusable **"Choose on map"** picker (Google Maps when configured with an API key, with automatic OpenStreetMap fallback) wired everywhere a location can be chosen.
- **True North, Magnetic Disturbance Detector & Calibration Hygiene**: Magnetic declination via Android's `GeomagneticField` (World Magnetic Model — total field `µT`, horizontal field, and dip angle). Live disturbance monitoring compares measured total field (`±15%`), magnetic dip (`±8°`), and `TYPE_ROTATION_VECTOR` vs `accel+mag` (`±5°`), raising an inline warning banner and widening uncertainty when metallic interference is present. Compass 3D sphere-fit hard-iron calibration validates fit RMS (`< 1.5 µT`) and Earth field radius (`±15%`), expires after 30 days, and stays strictly isolated from the Metal Detector's sphere-fit bias.
- **Settings > Calibration & Hidden Heading Diagnostics**: View calibration ages, RMS/offset status, and clear individual or all calibrations under **Settings > Calibration** (`Compass`, `AR / Sky`, `Bubble Level`, `Metal Detector`). Tap **Version** 7 times on the About screen (or in Settings > About) to open the hidden **Heading Diagnostics** technical readout showing raw vs calibrated magnetometer vectors, expected WMM field/dip deltas, step-by-step heading pipeline values, sensor accuracies, and AR error budget.
- **Places (Encrypted Waypoints)**: Save, rename, delete, target, share, pick on map, and launch cross-feature actions (Panchang & Namaz here, Sky from here, Planner spot, Travel check) on waypoints stored locally in `waypoints.enc` encrypted with **AES-256-GCM** (`compass_waypoints_aes_gcm_v1`).
- **Backtrack & Trip Tracker (Unified `TrackRecorder`)**: Trip statistics and Backtrack breadcrumbs share one filtered WGS-84 location pipeline (`TrackRecorder`) so distance, speed, and elapsed time always match. Backtrack runs in an optional foreground service (`BacktrackService`) and saves up to 5 encrypted trails (`backtrack_paths.enc`).
- **Panchang, Dishashool & Prayer Times (Namaz)**: Hindu Panchang (Tithi, Nakshatra, Yoga, Karana, Rahu/Yamaganda/Gulika Kaal, Choghadiya, Dishashool & Chandra Vasa, lunar festivals) and Islamic Prayer Times (multiple calculation methods, Asr schools, high-latitude rules, Hijri calendar) computed from the shared Meeus astronomy core with calendar-accurate DST civil day boundaries.
- **Photographer's Alignment Planner**: Sun/Moon/Milky Way alignment solver (Meeus Ch. 25 & Ch. 47 with topocentric WGS-84 parallax and Bennett atmospheric refraction) with saved encrypted spots (`planner_spots.enc`) and map pickers for both observer and target coordinates.
- **Sky Map & Integrated Birthday Sky**: Bundled Yale Bright Star Catalogue (BSC5, J2000), IAU 88 constellations, Messier/NGC deep-sky objects, JPL Standish planetary elements, Look-Around & Dome projections, Point-at-Sky orientation, Time Travel, Night Vision Red mode, and **Birthday Sky (1900–2100)** integrated directly into the Sky Map's normal look-around view with a `±12 h` time slider, Details & Janm Vivaran sheet, shareable PNG chart, and encrypted profiles (`birthday_sky_people.enc`).
- **Optional Online Data Verification (`Settings > Online features`)**: Off by default and gated behind explicit first-use consent. Lets you verify device clock offset, MSL elevation (Open-Meteo), sunrise/sunset/twilight (`sunrise-sunset.org`), prayer times & Hijri date (Aladhan, with clamped `-30..+30 min` adjustment suggestions), and Sun/Moon/Jupiter apparent sky coordinates (NASA JPL Horizons) using precision-rounded coordinates (`~1 km` default or `~100 m`), plus a browser shortcut to compare Panchang against Drik Panchang.
- **AR Camera Compass & Celestial Check**: CameraX live viewfinder (`Preview` use case only) with top horizontal compass tape, upright heading, solar path arc, FOV-projected Qibla / Sun / Moon / Target / Backtrack markers with unambiguous turn-direction guidance, magnetic disturbance warnings, and an optional **Align Sun/Moon** check sheet (with explicit Sun eye-safety warning, `±15°` clamped visual trim, 24-hour expiry, and explicit opt-in before applying globally to the main Compass).
- **Metal / EMF Detector & Vibration Meter**: Rotation-invariant scalar magnitude (`||B - bias||`), 3D sphere-fit hard-iron calibration, Butterworth bandpass filter, radix-2 FFT spectrum analysis, PGA & MMI estimation, and zero-permission SAF CSV export.
- **Bubble Level (2-Position Calibration)**: Circular spirit level with two-position 180° offset calibration (`±0.3°` calibrated).
- **Privacy & Security**: Optional **App Lock** (`BiometricPrompt`), user-controlled **Screenshot protection** (`FLAG_SECURE`, defaults to OFF on fresh install), **Privacy mode** coordinate masking, `android:allowBackup="false"`, and full backup/device-transfer exclusion.
- **Home Screen Widget & Shortcuts**: Resizable Jetpack Glance widget reading shared repositories (storing zero plaintext coordinates in widget prefs) showing heading + next prayer / current Choghadiya with direct deep-links, plus static app shortcuts (**Compass**, **Level**, **Qibla**).

## Project Documentation
- [`docs/ANALYSIS.md`](docs/ANALYSIS.md) — Codebase audit findings, calibration storage table, and queued enhancements.
- [`docs/ACCURACY.md`](docs/ACCURACY.md) — Mathematical accuracy targets and physical sensor/GPS limits.
- [`docs/UNUSED.md`](docs/UNUSED.md) — Read-only inventory of unused resources and legacy parameters.
- [`docs/ROADMAP.md`](docs/ROADMAP.md) — Prioritized short-, medium-, and long-term roadmap.

## Architecture & Package Layout

The codebase follows **MVVM** with lightweight manual dependency injection (`AppContainer` owned by `CompassApplication`), a shared `core/` layer acting as the single source of truth, and feature-organized UI packages:

```text
app/src/main/java/com/compass/app/
├── CompassApplication.kt        # Application owning AppContainer singleton
├── AppContainer.kt              # Single source of truth DI container & ViewModel factories
├── MainActivity.kt              # Single-activity host, FLAG_SECURE, shortcuts & widget deep-links
├── core/
│   ├── location/                # ActiveLocation, NearestCityLocator, LocationFixValidator,
│   │                            #   MapPickerModels, EncryptedLastKnownLocationStore, LocationRepository
│   ├── heading/                 # Reference-counted HeadingRepository (single sensor pipeline)
│   ├── online/                  # OnlineSources, HttpsOnlineClient, OnlineParsers,
│   │                            #   OnlineVerificationModels, OnlineVerificationEngine
│   ├── target/                  # Unified sealed CompassTarget & TargetRepository
│   ├── time/                    # Injectable TimeProvider (SystemTimeProvider / FixedTimeProvider)
│   ├── track/                   # Unified TrackRecorder powering both Trip & Backtrack
│   ├── settings/                # Grouped typed Settings accessors
│   └── share/                   # Unified ShareBuilder (format, copy, share, maps/geo URI)
├── data/                        # DataStore settings (compass_settings), AES-256-GCM encrypted
│                                #   waypoints, backtrack, planner, birthday-sky repos & catalogs
├── location/                    # Lifecycle-aware LocationMonitor, BacktrackService, session manager
├── sensors/                     # CompassHeading (+ math), Level, Metal, Vibration, SkyOrientation
├── widget/                      # Jetpack Glance CompassWidget, receiver, and WorkManager worker
├── utils/                       # Pure JVM geodesy (WGS-84 Vincenty), Meeus astronomy, Panchang,
│                                #   PrayerTimes, Dishashool, Planner, BirthdaySky, DSP, Formatters
└── ui/
    ├── CompassAppNavHost.kt     # Named Navigation Compose host (Compass, Settings, About, Online, tools)
    ├── CompassViewModel.kt      # Coordinator composing focused feature state holders
    ├── OnboardingScreen.kt      # First-run privacy & sensor onboarding
    ├── theme/                   # Material 3 light/dark ColorSchemes, Typography, Shapes
    ├── common/                  # ActiveLocationChip, LocationPickerBottomSheet, MapLocationPicker, AppLock, Share
    ├── compass/                 # Main compass screen, dial, tape, bubble level, status/info cards
    ├── online/                  # OnlineConsentDialog & VerifyDataOnlineScreen
    ├── places/                  # Encrypted saved places screen, cross-feature actions, dialogs
    ├── trip/                    # In-memory trip card and TripViewModel (backed by TrackRecorder)
    ├── backtrack/               # Backtrack compass card, sheets, controls, and BacktrackViewModel
    ├── ar/                      # AR camera surface, HUD overlay, drawers, and ArCompassScreen
    ├── metal/                   # Metal/EMF screen, gauge/graph canvases, cards, dialogs
    ├── vibration/               # Vibration meter screen, seismograph/FFT canvases, metrics, logs
    ├── sky/                     # Sky Map screen (including Birthday Sky mode), canvas, HUD, sheets
    ├── birthday/                # Birthday Sky session controller, unified setup/details sheets, profiles
    ├── planner/                 # Photographer's Alignment Planner screen, charts, saved spots
    ├── panchang/                # Panchang, Namaz, Dishashool & Chandra Vasa screens/cards
    └── settings/                # Settings screen, Online section, AboutScreen, AboutAccuracy & Self-Check
```

### Persistence Compatibility Invariants
- **Preferences DataStore**: `compass_settings` (all existing key names preserved).
- **Encrypted Waypoints**: `waypoints.enc` with Keystore alias `compass_waypoints_aes_gcm_v1` (AES-256-GCM).
- **Encrypted Backtrack Paths**: `backtrack_paths.enc` with Keystore alias `compass_backtrack_aes_gcm_v1` (AES-256-GCM).
- **Encrypted Planner Spots**: `planner_spots.enc` (AES-256-GCM).
- **Encrypted Birthday Sky Profiles**: `birthday_sky_people.enc` (AES-256-GCM).
- **Encrypted Last Known Location**: `last_known_location.enc` (AES-256-GCM).

## Map Picker & `MAPS_API_KEY` Configuration

The **"Choose on map"** picker supports **Google Maps** when `MAPS_API_KEY` is supplied at build time and automatically falls back to **OpenStreetMap** (`osmdroid`) when no key is configured or when the user selects **OpenStreetMap** in **Settings > Online features**.

- **AI Studio Secrets panel**: Add a secret named `MAPS_API_KEY` containing your Google Maps SDK for Android API key.
- **GitHub Actions**: Add a repository secret named `MAPS_API_KEY` (`.github/workflows/build.yml` forwards `secrets.MAPS_API_KEY` as an environment variable to Gradle).
- **Security notice**: Because `MAPS_API_KEY` is embedded into the Android manifest at build time, anyone who decompiles the APK can read it. Always restrict the key in Google Cloud Console to **Android apps** with package name `com.aistudio.compass.vrkmtp` and your release/debug signing SHA-1 certificate fingerprint, and limit it to **Maps SDK for Android** only.

## Security Notes
- **Opt-In HTTPS-Only Networking**: `android.permission.INTERNET` is declared solely for optional user-initiated verification checks and the map picker. `android:usesCleartextTraffic="false"` and `res/xml/network_security_config.xml` block all plaintext HTTP traffic. Zero network requests occur in the background or at launch; all online features default to **OFF** and require explicit consent.
- **Coordinate Precision Controls**: Verification requests round coordinates to `~1 km` (2 decimals) by default or `~100 m` (3 decimals) if enabled by the user. Copied verification reports omit coordinates by default.
- **Least-Privilege Permissions**: `INTERNET`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `CAMERA`, `VIBRATE`, `POST_NOTIFICATIONS` (optional, for active Backtrack recording / reminders), `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`, `WAKE_LOCK`, and `USE_BIOMETRIC`.
- **Component Exposure**: Only `MainActivity` and `CompassWidgetReceiver` are exported; all internal services and receivers remain `android:exported="false"`.
- **No Sensitive Logging**: Coordinates, waypoint labels, trail points, HTTP responses, and raw sensor streams are never logged (`0` `Log.*` calls in source), and `android.util.Log` calls are stripped by R8 in release builds.
- **Null-Safety & Error Handling**: Zero `!!` force-unwraps and zero `lateinit` properties in `app/src/main/java`; recoverable runtime errors route through `AppErrorReporter` without sensitive payloads.

## Building & Testing

### Debug APK
```bash
gradle :app:assembleDebug
```

### Unit & Integration Tests (Pure JVM)
```bash
gradle :app:testDebugUnitTest
```

### Signed Release APK / AAB (R8 Minified + Resource Shrinking)
Release builds enable R8 code shrinking (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `app/proguard-rules.pro`. Supply signing credentials via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) — never commit keystores or passwords.
```bash
gradle :app:assembleRelease
gradle :app:bundleRelease
```
