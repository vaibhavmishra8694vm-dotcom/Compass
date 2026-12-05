# Compass (Offline Android App)

A 100% offline Android compass, celestial & night-sky planetarium, Qibla finder, AR camera compass, encrypted waypoint & Backtrack trail manager, Metal/EMF detector, scientific Vibration Meter / Seismograph, Vastu compass, trip tracker, and bubble level built with Kotlin, Jetpack Compose, and Material Design 3.

> **100% Offline & Privacy-First:** This application declares **no `INTERNET` or `ACCESS_NETWORK_STATE` permission** (and actively removes them via manifest merger rules) and makes zero network requests. Magnetic declination (World Magnetic Model), Qibla bearing & distance, Sun/Moon azimuths & golden/blue hour windows, night-sky ephemerides & star catalogs, Vastu directional zones, Backtrack breadcrumbs, Metal/EMF DSP, Vibration FFT, speed/trip metrics, and GPS coordinates are all computed locally on your device.

## Features
- **Precision Rotating Dial & Upright Tape**: Wraparound-safe compass dial (`359° → 0°`) with 5° / 30° ticks, adaptive smoothing (`Fast`, `Balanced`, `Smooth`), bearing lock & deviation indicator, and automatic or manual upright tape mode (`FLAT` ↔ `UPRIGHT` with pitch hysteresis).
- **True North & Magnetic North**: Offline magnetic declination via Android's `GeomagneticField` (World Magnetic Model), cached and recomputed as location changes.
- **Places (Encrypted Offline Waypoints)**: Save, rename, delete, and target GPS waypoints stored locally in `waypoints.enc` encrypted with **AES-256-GCM** using an `AndroidKeyStore`-backed `SecretKey` (`compass_waypoints_aes_gcm_v1`).
- **Backtrack (Breadcrumb Return Path)**: Record offline GPS breadcrumb trails in an optional foreground service (`BacktrackService`), guide back along the same path or straight to start, and optionally save up to 5 encrypted trails (`backtrack_paths.enc` with `compass_backtrack_aes_gcm_v1`).
- **AR Camera Compass**: CameraX live viewfinder (`androidx.camera`, `Preview` use case only) with top horizontal compass tape, upright back-camera heading, hourly solar path arc, and FOV-projected Qibla / Sun / Moon / Target markers. Frames stay on screen and are never recorded or uploaded.
- **Metal / EMF Detector**: Rotation-invariant scalar magnitude (`||B - bias||`), 3D sphere-fit hard-iron sensor calibration, gyroscope motion gating, Motion & Pinpoint detection modes, live scrolling trace, and zero-permission `AudioTrack` tone/pulse feedback.
- **Vibration Meter / Seismograph**: High-rate accelerometer + gyroscope monitoring with Butterworth bandpass filtering, radix-2 FFT spectrum analysis, PGA & Modified Mercalli Intensity (MMI) estimation, surface calibration, event logging, and zero-permission Storage Access Framework CSV export.
- **Offline Sky Map (Planetarium)**: Bundled Yale Bright Star Catalogue (BSC5, J2000), IAU 88 constellations, Messier deep-sky objects, JPL approximate planetary elements, Dome & Stereographic Look-Around projections, Point-at-Sky orientation, Time Travel / Time-lapse, Tonight planner, 60-day event scanner, Night Vision Red mode, and optional AR overlay.
- **Vastu & Direction Zones**: Optional 8-sector (45° each) directional overlay with traditional element & meaning details and a **Mark my plot direction** main-door helper.
- **Qibla Finder & Sun/Moon Photography Windows**: Great-circle bearing & distance to Mecca with single-pulse alignment haptics, plus offline Sun/Moon azimuths, sunrise/sunset ticks, lunar phase, and Golden/Blue Hour windows.
- **Speed & Trip Tracker**: Pure in-memory speed (`km/h`, `mph`, `m/s`, `knots`), max speed, elapsed time, and distance traveled with GPS accuracy filtering. Never persisted to disk.
- **Offline Copy & Share Coordinates**: Copy or share coordinates (Decimal, DMS, or DDM) with configurable precision rounding (`Exact`, `~11 m`, `~110 m`, `~1 km`) and an optional confirmation notice.
- **Bubble Level**: Circular spirit level (`TYPE_GRAVITY` / `TYPE_ACCELEROMETER` fallback) with pitch, roll, and ±1° level detection.
- **Privacy & Security**: Optional **App Lock** (`BiometricPrompt` biometrics / device credential) with configurable timeout & scope, **Screenshot protection** (`FLAG_SECURE` on activity window and dialogs/sheets), **Privacy mode** coordinate masking, `android:allowBackup="false"`, and full backup/device-transfer exclusion.
- **Home Screen Widget & Shortcuts**: Resizable 2×2 Jetpack Glance widget (storing only the last heading and timestamp — never GPS coordinates) with WorkManager refresh and static app shortcuts (**Compass**, **Level**, **Qibla**).

## Architecture & Package Layout

The codebase follows **MVVM** with lightweight manual dependency injection (`AppContainer`) and feature-organized packages (no heavy DI runtime framework required):

```text
app/src/main/java/com/example/
├── AppContainer.kt              # Lightweight manual DI sharing repositories & ViewModel factories
├── MainActivity.kt              # Single-activity host, FLAG_SECURE, shortcuts, SAF/credential bridges
├── data/                        # DataStore settings (keys/models/repo), AES-256-GCM encrypted
│                                #   waypoints & backtrack repos, bundled Sky catalog repository
├── location/                    # Lifecycle-aware LocationMonitor, BacktrackService, session manager
├── sensors/                     # CompassHeading (+ math), LevelSensor, MetalDetectorSensor,
│                                #   VibrationSensor, SkyOrientationSensor (60fps UI throttling)
├── widget/                      # Jetpack Glance CompassWidget, receiver, and WorkManager worker
├── utils/                       # Pure JVM math, DSP, astronomy & formatting engines:
│                                #   Direction, Declination, Geo, Qibla, SunMoon, Vastu, ArProjection,
│                                #   TripTracker, BacktrackEngine, MetalDetectorEngine (+ calibration),
│                                #   VibrationEngine (+ FFT), SkyAstronomyMath, SkyPlanetEngine,
│                                #   SkyProjectionAndEvents, Formatters, AppLock, SafeExecution
└── ui/
    ├── CompassAppNavHost.kt     # Top-level route switcher with BackHandler support
    ├── CompassViewModel.kt      # Coordinator composing focused feature state holders
    ├── OnboardingScreen.kt      # First-run offline privacy onboarding
    ├── theme/                   # Material 3 light/dark ColorSchemes, Typography, Shapes
    ├── common/                  # Shared dialogs, biometric lock, location share sheet & actions
    ├── compass/                 # Main compass screen, dial, tape, bubble level, status/GPS/Vastu cards
    ├── places/                  # Encrypted saved places screen, dialogs, and PlacesViewModel
    ├── trip/                    # In-memory trip card and TripViewModel
    ├── backtrack/               # Backtrack compass card, sheets, controls, and BacktrackViewModel
    ├── ar/                      # AR camera surface, HUD overlay, drawers, and ArCompassScreen
    ├── metal/                   # Metal/EMF screen, gauge/graph canvases, cards, dialogs, ViewModel
    ├── vibration/               # Vibration meter screen, seismograph/FFT canvases, metrics, logs
    ├── sky/                     # Sky Map screen, canvas layers/bodies, HUD, search/time/tonight sheets
    └── settings/                # Settings screen, section builders, dialogs, and SettingsViewModel
```

### Persistence Compatibility Invariants
- **Preferences DataStore**: `compass_settings` (all existing key names preserved).
- **Encrypted Waypoints**: `waypoints.enc` with Keystore alias `compass_waypoints_aes_gcm_v1` (AES-256-GCM).
- **Encrypted Backtrack Paths**: `backtrack_paths.enc` with Keystore alias `compass_backtrack_aes_gcm_v1` (AES-256-GCM).

## Security Notes
- **Zero Network Permissions**: Both `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` (including transitive library merges) are explicitly removed in `AndroidManifest.xml`.
- **Least-Privilege Permissions**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `CAMERA`, `VIBRATE`, `POST_NOTIFICATIONS` (optional, for active Backtrack recording), `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`, `WAKE_LOCK`, and `USE_BIOMETRIC`.
- **Component Exposure**: Only `MainActivity` (`MAIN`/`LAUNCHER` + shortcut targets) and `CompassWidgetReceiver` (`APPWIDGET_UPDATE`) are exported; all internal services and receivers remain `android:exported="false"`.
- **No Sensitive Logging**: Coordinates, waypoint labels, trail points, and raw sensor streams are never logged (`0` `Log.*` calls in source), and `android.util.Log` calls are stripped by R8 in release builds.
- **Null-Safety & Error Handling**: Zero `!!` force-unwraps and zero `lateinit` properties in `app/src/main/java`; recoverable runtime errors route through `AppErrorReporter` without sensitive payloads.

## Prerequisites
- Android Gradle / JDK 17+ (`gradle` on PATH or Android Studio Gradle sync)
- Android SDK `compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`

## Building & Testing

### Debug APK
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Unit Tests (Pure JVM)
```bash
gradle :app:testDebugUnitTest
```
Note: `ExampleRobolectricTest` requires downloading Robolectric framework jars when run in an environment with network access; all 21 pure JVM test suites (147 tests covering math, astronomy, DSP, encryption, repositories, and feature state holders) run completely offline.

### Android Lint
```bash
gradle :app:lintDebug
```

### Signed Release APK / AAB (R8 Minified + Resource Shrinking)
Release builds enable R8 code shrinking (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `app/proguard-rules.pro`.

1. Copy `keystore.properties.example` to `keystore.properties` (never commit `keystore.properties` or `*.jks`) or export the signing environment variables expected by `app/build.gradle.kts`:
   - `KEYSTORE_PATH` (defaults to `my-upload-key.jks` at project root)
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`
2. Build the signed release APK or Android App Bundle (AAB):
```bash
gradle :app:assembleRelease
gradle :app:bundleRelease
```
Release outputs:
- APK: `app/build/outputs/apk/release/app-release.apk`
- AAB: `app/build/outputs/bundle/release/app-release.aab`
