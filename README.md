# Compass (Offline Android App)

A native Android compass, celestial azimuth tracker, Qibla finder, AR camera compass, encrypted offline waypoint manager, Vastu compass, trip tracker, and spirit level built with Kotlin, Jetpack Compose, and Material Design 3.

> **100% Offline & Privacy-First:** This application declares **no `INTERNET` or `ACCESS_NETWORK_STATE` permission** and makes zero network requests. Magnetic declination (World Magnetic Model), Qibla bearing & distance, Sun/Moon azimuths & golden/blue hour windows, Vastu directional zones, speed/trip metrics, and GPS coordinates are all computed locally on your device.

## Features
- **Precision Rotating Dial & Upright Tape**: Wraparound-safe compass dial (`359° → 0°`) with 5° / 30° ticks, adaptive smoothing (`Low`, `Medium`, `High`), bearing lock & deviation indicator, and automatic or manual upright tape mode (`FLAT` ↔ `UPRIGHT` with pitch hysteresis).
- **True North & Magnetic North**: Offline magnetic declination via Android's `GeomagneticField` (World Magnetic Model), cached and recomputed as location changes.
- **Places (Encrypted Offline Waypoints)**: Save, rename, delete, and target GPS waypoints stored locally in `waypoints.enc` encrypted with **AES-256-GCM** using a hardware/Keystore-backed `SecretKey` (`AndroidKeyStore`). Displays live haversine distance and bearing, with green dial highlight + single haptic pulse when facing the target within ±3°.
- **AR Camera Compass**: CameraX live viewfinder (`androidx.camera`) with top horizontal compass tape, upright back-camera heading, hourly solar path arc, and FOV-projected Qibla / Sun / Moon / Target markers (plus edge arrows for out-of-view markers). Camera frames stay on screen and are never recorded or uploaded.
- **Vastu & Direction Zones**: Optional 8-sector (45° each: N, NE, E, SE, S, SW, W, NW) color overlay with traditional element & meaning details and a **Mark my plot direction** main-door helper.
- **Qibla Finder**: Great-circle bearing and distance to Mecca, dial & AR alignment indicator, and single-pulse haptic feedback when aligned within ±3°.
- **Sun, Moon & Photography Windows**: Offline celestial azimuth, altitude, sunrise/sunset horizon ticks, lunar phase & illumination, plus morning/evening **Golden Hour** and **Blue Hour** windows.
- **Speed & Trip Tracker**: In-memory speed (`km/h` / `mph`), max speed, elapsed time, and distance traveled with Start / Pause / Reset controls and GPS accuracy filtering. No trip tracks are persisted to disk.
- **Offline Copy & Share Coordinates**: Copy formatted Decimal or DMS coordinates to the clipboard or share plain-text coordinates via the system share sheet after a one-time exact-location confirmation notice.
- **Bubble Level**: Circular spirit level (`TYPE_GRAVITY` / `TYPE_ACCELEROMETER` fallback) with pitch, roll, and ±1° level detection.
- **Privacy & Security**: Optional **App Lock** (`BiometricPrompt` biometrics / device PIN-pattern-password) on cold start and background return, **Hide in recents** (`FLAG_SECURE`), `android:allowBackup="false"`, full data extraction exclusion, and `android:usesCleartextTraffic="false"`.
- **Customizable Settings (DataStore)**: System / Light / Dark Material You themes (GPay-inspired light & slate-dark palettes), units (`km`/`miles`, `m`/`ft`), `Decimal`/`DMS` coordinates, smoothing, vertical mode, haptics, keep screen on, and reset to defaults.
- **Home Screen Widget & Shortcuts**: Resizable 2×2 Jetpack Glance widget (storing only the last heading and update timestamp — never GPS coordinates) with WorkManager periodic refresh, tap-to-refresh, and static app shortcuts (**Compass**, **Places**, **Level**, **Qibla**).

## Security Notes
- **Zero Network Permissions**: Both `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` (including transitive library merges) are explicitly removed in `AndroidManifest.xml`.
- **Permissions Used**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `CAMERA`, `VIBRATE`, and biometric/foreground/wake support strictly needed for on-device features.
- **Component Exposure**: Only `MainActivity` (`MAIN`/`LAUNCHER` + shortcut targets) and `CompassWidgetReceiver` (`APPWIDGET_UPDATE`) are exported; all internal services/providers remain non-exported.
- **No Sensitive Logging**: Coordinates, waypoint labels, and sensor streams are never logged, and `android.util.Log` calls are stripped by R8 in release builds.
- **Input Validation**: Waypoint names are bounded to 40 characters, notes to 200 characters, and coordinates are validated for finite latitude (`[-90, 90]`), longitude (`[-180, 180]`), and finite/nullable altitude.

## Prerequisites
- Android Gradle / JDK 11+ (`gradle` on PATH or Android Studio Gradle sync)
- Android SDK `compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`

## Building & Testing

### Debug APK
```bash
gradle :app:assembleDebug
```
Output APK:
- `app/build/outputs/apk/debug/app-debug.apk`

### Unit Tests (JVM + Robolectric)
```bash
gradle :app:testDebugUnitTest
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
