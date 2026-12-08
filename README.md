# Compass (Offline Android App)

A 100% offline Android compass, celestial & night-sky planetarium, Birthday Sky viewer, Photographer's Alignment Planner, Panchang & Prayer Times (Namaz) suite, Qibla finder, AR camera compass, encrypted waypoint & Backtrack trail manager, Metal/EMF detector, scientific Vibration Meter / Seismograph, Vastu compass, trip tracker, and bubble level built with Kotlin, Jetpack Compose, and Material Design 3.

> **100% Offline & Privacy-First:** This application declares **no `INTERNET` or `ACCESS_NETWORK_STATE` permission** (and actively removes them via manifest merger rules) and makes zero network requests. Magnetic declination (World Magnetic Model), Qibla bearing & distance, Sun/Moon azimuths & golden/blue hour windows, night-sky ephemerides & star catalogs, Panchang & Prayer times, Dishashool, Vastu directional zones, Backtrack breadcrumbs, Metal/EMF DSP, Vibration FFT, speed/trip metrics, and GPS coordinates are all computed locally on your device.

## Features
- **Precision Rotating Dial & Upright Tape**: Wraparound-safe compass dial (`359° → 0°`) with 5° / 30° ticks, adaptive smoothing (`Fast`, `Balanced`, `Smooth`), bearing lock & deviation indicator, estimated heading uncertainty (`±°`), and automatic or manual upright tape mode (`FLAT` ↔ `UPRIGHT` with pitch hysteresis).
- **Unified Active Location & Location Source**: Single shared `LocationRepository` resolving Live GPS → Encrypted Last Known → Home/Saved Place/City/Manual with offline nearest-city labeling, `LocationQuality` indicator, `Automatic` vs `GPS only` mode, and a shared `ActiveLocationChip` + `LocationPickerBottomSheet`.
- **True North & Magnetic North**: Offline magnetic declination via Android's `GeomagneticField` (World Magnetic Model), cached and recomputed as location changes, plus optional calibrated magnetometer hard-iron bias.
- **Places (Encrypted Offline Waypoints)**: Save, rename, delete, target, share, and launch cross-feature actions (Panchang & Namaz here, Sky from here, Planner spot, Travel check) on waypoints stored locally in `waypoints.enc` encrypted with **AES-256-GCM** (`compass_waypoints_aes_gcm_v1`).
- **Backtrack & Trip Tracker (Unified `TrackRecorder`)**: Trip statistics and Backtrack breadcrumbs share one filtered WGS-84 location pipeline (`TrackRecorder`) so distance, speed, and elapsed time always match. Backtrack runs in an optional foreground service (`BacktrackService`) and saves up to 5 encrypted trails (`backtrack_paths.enc`).
- **Panchang, Dishashool & Prayer Times (Namaz)**: Offline Hindu Panchang (Tithi, Nakshatra, Yoga, Karana, Rahu/Yamaganda/Gulika Kaal, Choghadiya, Dishashool & Chandra Vasa, lunar festivals) and Islamic Prayer Times (multiple calculation methods, Asr schools, high-latitude rules, Hijri calendar) computed from the shared Meeus astronomy core.
- **Photographer's Alignment Planner**: Offline Sun/Moon/Milky Way alignment solver (Meeus Ch. 25 & Ch. 47 with topocentric WGS-84 parallax and Bennett atmospheric refraction) with saved encrypted spots (`planner_spots.enc`).
- **Offline Sky Map & Birthday Sky**: Bundled Yale Bright Star Catalogue (BSC5, J2000), IAU 88 constellations, Messier/NGC deep-sky objects, JPL Standish planetary elements, Dome & Stereographic projections, Point-at-Sky orientation, Time Travel, Night Vision Red mode, and Birthday Sky (1900–2100) with encrypted profiles (`birthday_sky_people.enc`).
- **AR Camera Compass**: CameraX live viewfinder (`Preview` use case only) with top horizontal compass tape, upright heading, solar path arc, and FOV-projected Qibla / Sun / Moon / Target / Backtrack markers.
- **Metal / EMF Detector & Vibration Meter**: Rotation-invariant scalar magnitude (`||B - bias||`), 3D sphere-fit hard-iron calibration, Butterworth bandpass filter, radix-2 FFT spectrum analysis, PGA & MMI estimation, and zero-permission SAF CSV export.
- **Bubble Level (2-Position Calibration)**: Circular spirit level with two-position 180° offset calibration (`±0.3°` calibrated).
- **Privacy & Security**: Optional **App Lock** (`BiometricPrompt`), user-controlled **Screenshot protection** (`FLAG_SECURE`, defaults to OFF on fresh install), **Privacy mode** coordinate masking, `android:allowBackup="false"`, and full backup/device-transfer exclusion.
- **Home Screen Widget & Shortcuts**: Resizable Jetpack Glance widget reading shared repositories (storing zero plaintext coordinates in widget prefs) showing heading + next prayer / current Choghadiya with direct deep-links, plus static app shortcuts (**Compass**, **Level**, **Qibla**).

## Architecture & Package Layout

The codebase follows **MVVM** with lightweight manual dependency injection (`AppContainer` owned by `CompassApplication`), a shared `core/` layer acting as the single source of truth, and feature-organized UI packages:

```text
app/src/main/java/com/compass/app/
├── CompassApplication.kt        # Application owning AppContainer singleton
├── AppContainer.kt              # Single source of truth DI container & ViewModel factories
├── MainActivity.kt              # Single-activity host, FLAG_SECURE, shortcuts & widget deep-links
├── core/
│   ├── location/                # ActiveLocation, NearestCityLocator, LocationFixValidator,
│   │                            #   EncryptedLastKnownLocationStore, reference-counted LocationRepository
│   ├── heading/                 # Reference-counted HeadingRepository (single sensor pipeline)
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
    ├── CompassAppNavHost.kt     # Named Navigation Compose host (Compass, Settings, About, tools)
    ├── CompassViewModel.kt      # Coordinator composing focused feature state holders
    ├── OnboardingScreen.kt      # First-run offline privacy onboarding
    ├── theme/                   # Material 3 light/dark ColorSchemes, Typography, Shapes
    ├── common/                  # ActiveLocationChip, LocationPickerBottomSheet, AppLock, Share
    ├── compass/                 # Main compass screen, dial, tape, bubble level, status/info cards
    ├── places/                  # Encrypted saved places screen, cross-feature actions, dialogs
    ├── trip/                    # In-memory trip card and TripViewModel (backed by TrackRecorder)
    ├── backtrack/               # Backtrack compass card, sheets, controls, and BacktrackViewModel
    ├── ar/                      # AR camera surface, HUD overlay, drawers, and ArCompassScreen
    ├── metal/                   # Metal/EMF screen, gauge/graph canvases, cards, dialogs
    ├── vibration/               # Vibration meter screen, seismograph/FFT canvases, metrics, logs
    ├── sky/                     # Sky Map screen, canvas layers/bodies, HUD, search/time/tonight
    ├── birthday/                # Birthday Sky dome chart, Janm Vivaran, saved profiles
    ├── planner/                 # Photographer's Alignment Planner screen, charts, saved spots
    ├── panchang/                # Panchang, Namaz, Dishashool & Chandra Vasa screens/cards
    └── settings/                # Settings screen, AboutScreen, AboutAccuracy & Self-Check dialogs
```

### Persistence Compatibility Invariants
- **Preferences DataStore**: `compass_settings` (all existing key names preserved).
- **Encrypted Waypoints**: `waypoints.enc` with Keystore alias `compass_waypoints_aes_gcm_v1` (AES-256-GCM).
- **Encrypted Backtrack Paths**: `backtrack_paths.enc` with Keystore alias `compass_backtrack_aes_gcm_v1` (AES-256-GCM).
- **Encrypted Planner Spots**: `planner_spots.enc` (AES-256-GCM).
- **Encrypted Birthday Sky Profiles**: `birthday_sky_people.enc` (AES-256-GCM).
- **Encrypted Last Known Location**: `last_known_location.enc` (AES-256-GCM).

## Security Notes
- **Zero Network Permissions**: Both `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` (including transitive library merges) are explicitly removed in `AndroidManifest.xml`.
- **Least-Privilege Permissions**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `CAMERA`, `VIBRATE`, `POST_NOTIFICATIONS` (optional, for active Backtrack recording / reminders), `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`, `WAKE_LOCK`, and `USE_BIOMETRIC`.
- **Component Exposure**: Only `MainActivity` and `CompassWidgetReceiver` are exported; all internal services and receivers remain `android:exported="false"`.
- **No Sensitive Logging**: Coordinates, waypoint labels, trail points, and raw sensor streams are never logged (`0` `Log.*` calls in source), and `android.util.Log` calls are stripped by R8 in release builds.
- **Null-Safety & Error Handling**: Zero `!!` force-unwraps and zero `lateinit` properties in `app/src/main/java`; recoverable runtime errors route through `AppErrorReporter` without sensitive payloads.

## Building & Testing

### Debug APK
```bash
gradle :app:assembleDebug
```

### Unit & Integration Tests (100% Offline Pure JVM)
```bash
gradle :app:testDebugUnitTest
```

### Signed Release APK / AAB (R8 Minified + Resource Shrinking)
Release builds enable R8 code shrinking (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `app/proguard-rules.pro`. Supply signing credentials via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) — never commit keystores or passwords.
```bash
gradle :app:assembleRelease
gradle :app:bundleRelease
```
