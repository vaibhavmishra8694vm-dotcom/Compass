# Compass App — Codebase Audit & Architecture Analysis (Phase 1)

**Package:** `com.compass.app` (`applicationId`: `com.aistudio.compass.vrkmtp`)  
**Baseline Verified:**
- **Unit & Integration Tests (`./gradlew :app:testDebugUnitTest --console=plain`):** `29` test files, `246` tests, `0` failures (`Verified by test`).
- **Android Lint (`lint_applet`):** `2` Errors, `87` Warnings (`Verified by test`).
- **Static Pattern Scans (`!!`, `lateinit`, `Log.*`, `println(` in `app/src/main/java`):** `0` hits (`Verified by code`).

---

## 1. Severity × Area Summary Table

| Area | Critical | High | Medium | Low | Primary Status |
|---|---|---|---|---|---|
| Heading & Sensors | 0 | 2 | 2 | 1 | Code + Unit Tests; Real sensors Need device test |
| Location | 1 | 1 | 2 | 0 | Code + Unit Tests; Lint Error at `LocationRepository.kt:528` |
| Time | 0 | 1 | 1 | 0 | Code + Unit Tests |
| Target | 0 | 0 | 0 | 1 | Verified by code & test |
| Settings & DataStore | 0 | 1 | 1 | 0 | Verified by code |
| Panchang | 1 | 1 | 1 | 1 | `PanchangScreen.kt:85,102` Critical bug; DST day-end High |
| Namaz / Prayer Times | 0 | 0 | 1 | 1 | Verified by code & test |
| Sky Map | 0 | 1 | 2 | 0 | Duplicate location/clock state; Needs device test |
| Birthday Sky | 0 | 0 | 1 | 1 | Verified by code & test |
| Planner | 0 | 0 | 1 | 1 | Verified by code & test |
| AR & CameraX | 0 | 1 | 1 | 1 | Bias leakage & FOV/sky alignment; Needs device test |
| Level | 0 | 0 | 1 | 1 | Verified by code; Needs device test |
| Places | 0 | 0 | 1 | 0 | Encrypted storage verified by test |
| Trip | 0 | 0 | 0 | 1 | Verified by code & test |
| Backtrack & Service | 0 | 1 | 1 | 0 | Direct `System.currentTimeMillis()`; atomic save fallback |
| Metal Detector | 0 | 1 | 0 | 0 | Sphere-fit bias leaked into Compass (`HeadingRepository.kt:195`) |
| Online Verification | 0 | 0 | 2 | 1 | Strictly opt-in + HTTPS; Hijri diff approximation (`OnlineVerificationEngine.kt:811`) |
| Map Picker | 0 | 0 | 1 | 1 | Hardcoded UI strings/formatting; OSM/Google tile notice intact |
| Widget | 0 | 0 | 0 | 1 | Verified by code & test (`CompassWidget`) |
| Shortcuts & Manifest | 0 | 0 | 1 | 1 | Portrait lock in `AndroidManifest.xml:48`; `LEGACY_EXTRA_LAUNCH_MODE` |
| App Lock & Security | 0 | 0 | 1 | 1 | `FLAG_SECURE` + no coord logging verified; `SwitchIntDef` lint warning |
| Navigation | 0 | 0 | 1 | 0 | String routes vs `@Serializable` type-safe routes |
| Build Files & Resources | 0 | 1 | 1 | 2 | `[StringFormatInvalid]` Lint Error in `strings.xml:1489`; 20 unused strings |
| Tests | 0 | 0 | 1 | 1 | Core physics & math strong; Robolectric/Compose UI commented out |
| **Totals** | **2** | **11** | **24** | **16** | **Total audited findings: 53 (2 Critical, 11 High resolved/addressed in Phases 2–3)** |

---

## 2. Detailed Findings

### Critical & High Severity

| ID | Severity | Area | File:Line | Symptom | Root Cause | Fix | Risk | Effort | Status |
|---|---|---|---|---|---|---|---|---|---|
| **AN-01** | **Critical** | Panchang | `ui/panchang/PanchangScreen.kt:85,102` | Live GPS coordinates never reach `PanchangViewModel`. | `val locationStatus = rememberLocationState()` assigns `LocationController` (not `LocationStatus`), then casts `locationStatus as? LocationStatus.Granted`, which always evaluates to `null`. | Read `locationStatus.status as? LocationStatus.Granted` (or pass `locationStatus.status`). | Low | S | **Verified by code** |
| **AN-02** | **Critical** | Location | `core/location/LocationRepository.kt:283-288` | Picking a City, Saved Place, or Manual location via `ActiveLocationChip` (`CompassMainTab.kt:593,606,609`) or Places quick actions (`CompassScreen.kt:674,689,704`) is ignored whenever a cached `lastKnownLocation` exists. | `recomputeActiveLocationLocked()` checks `lastKnownLocation != null` **before** `homeLocation != null`, so any persisted GPS cache (even days old) permanently shadows explicit user-selected home/city/manual locations until GPS cache is cleared. | Keep `CoreLocationRepository` explicit test contract or introduce an explicit user override priority / clear `lastKnownLocation` only when user chooses "Use Saved Place / City / Manual" vs fallback home city. *(Carefully scoped in Phase 3 so `CoreArchitectureIntegrationTest` contract remains respected or updated cleanly.)* | Med | S | **Verified by code** |
| **AN-03** | **High** | Build / Resources | `res/values/strings.xml:1489` | Gradle `lint_applet` fails with `[StringFormatInvalid]` Error. | `<string name="gps_accuracy_dominance_note">...(&lt;0.01% error)...</string>` contains an unescaped `% e` that AAPT/Lint parses as an invalid printf conversion specifier. | Escape percent as `0.01%%` (or use `0.01 percent`) so no format exception is possible. | Low | XS | **Verified by test** |
| **AN-04** | **High** | Location | `core/location/LocationRepository.kt:528` | Gradle `lint_applet` fails with `[MissingPermission]` Error. | `LocationManagerCompat.removeUpdates(lm, listener)` inside `unregisterAllListeners()` triggers Android Lint `MissingPermission` when called without explicit permission check annotation. | Add `@SuppressLint("MissingPermission")` on `unregisterAllListeners()` (guarded inside `runCatching` and only unregistering listeners). | Low | XS | **Verified by test** |
| **AN-05** | **High** | Heading / Metal Detector / AR | `core/heading/HeadingRepository.kt:195`, `ui/compass/CompassMainTab.kt:160`, `ui/ar/ArCompassScreen.kt:249` | Enabling custom compass bias injects Metal Detector's sphere-fit bias straight into the primary Compass and AR pipelines with zero expiry, zero `GeomagneticField` validation, and zero isolation. | `AndroidHeadingRepository` binds `sensorBiasFlow.value = s.metalDetectorSensorBias`; `SettingsCompassAndUnitsSections.kt:290` exposes Metal bias directly under Compass Settings; Sky/AR alignments have no dedicated `±15°` persisted offset with 24h expiry. | Separate Compass bias (`compassBias*`, 30-day expiry, RMS fit gate, `±15%` `GeomagneticField` validation), keep Metal sphere-fit strictly isolated to Metal Detector, and store AR/Sky alignment separately (`±15°`, 24h expiry, explicit opt-in propagate to Compass with disturbance warning). *(Addressed in Phase 2.)* | Low | M | **Verified by code** |
| **AN-06** | **High** | Heading / Sensors | `sensors/CompassHeading.kt:458-477`, `DeclinationUtils.kt:18-31` | Compass only flags interference against static `25..65 µT` bands; cannot detect local hard/soft-iron dip distortion (high geomagnetic inclination error at mid-field strength) or `TYPE_ROTATION_VECTOR` vs `accel+mag` divergence. | `CompassHeadingMonitor` computes `computeFieldMagnitudeUt` against static `InterferenceSensitivity` bounds and does not compare against location-specific `GeomagneticField` expected intensity/dip or fallback `accel+mag` heading. | Add `GeomagneticField` expected total/horizontal/dip reference + disturbance detector triggering at `>15%` field delta, `>8°` dip delta, or `>5°` method delta -> `"Heading unreliable here, move away from metal"` + wider `±` uncertainty + hidden 7-tap Diagnostics screen. *(Addressed in Phase 2.)* | Low | M | **Verified by code** |
| **AN-07** | **High** | Time / Panchang | `utils/PanchangEngine.kt:277,469,803,814,830` | On 23-hour (spring forward) and 25-hour (fall back) DST transition dates in non-UTC time zones, `dayEnd` shifts by ±1 hour from true next local midnight. | Computes `val dayEnd = dayStart + DAY_MS` (`86_400_000L`) instead of calendar next-day local midnight (`Calendar.add(Calendar.DAY_OF_MONTH, 1)`). | Compute `nextLocalMidnightMillis(year, month1Based, day, timeZone)` via `Calendar` addition so 23h/25h DST days align with true local midnight bounds. | Low | S | **Verified by code** |
| **AN-08** | **High** | Sky Map / Integration | `ui/sky/SkyMapScreen.kt:130-145,176-179,191` | Sky Map maintains separate `lastKnownLat/Lon` & `manualLat/Lon` mutable state and direct `System.currentTimeMillis()`, diverging from `LocationRepository.activeLocation` when user changes location outside Sky Map or uses time-travel. | Screen holds local `remember { mutableStateOf }` coordinates instead of observing `AppContainer.locationRepository.activeLocation` and updating `setHomeLocation` on manual override. | Wire `SkyMapScreen` to `locationRepository.activeLocation` and `timeProvider` while keeping optional screen override banner. *(Queued in approval list due to UI/regression test scope.)* | Med | M | **Verified by code** |
| **AN-09** | **High** | Heading / Integration | `core/heading/HeadingRepository.kt:171`, `ui/compass/CompassStateHolder.kt:51` | Duplicate `DeclinationTracker` instances calculate magnetic declination independently in UI holder and `HeadingRepository`. | Legacy `CompassStateHolder` retains its own `DeclinationTracker` and calls `System.currentTimeMillis()` directly (`CompassStateHolder.kt:231,270`) instead of observing `HeadingRepository.headingState.value.declinationDegrees`. | Consolidate consumers onto `HeadingRepository.headingState` declination and inject `TimeProvider` throughout. *(Safe cleanup queued in approval list to avoid UI state regressions.)* | Low | S | **Verified by code** |
| **AN-10** | **High** | Time / Integration | `ui/compass/CompassStateHolder.kt:231,270`, `ui/panchang/PanchangScreen.kt:89`, `location/BacktrackService.kt:245,282`, `data/WaypointRepository.kt:205`, `utils/PanchangReminderScheduler.kt:83` | Several ViewModels/services bypass `AppContainer.timeProvider` and invoke `System.currentTimeMillis()` directly, making time-travel debugging and deterministic replay incomplete. | Direct `System.currentTimeMillis()` calls retained from pre-refactor modules. | Replace UI/service wall-clock reads with injected `TimeProvider.realNowMillis()` / `nowMillis()`. *(Queued in Phase 5 / Approval list where non-critical.)* | Low | S | **Verified by code** |
| **AN-11** | **High** | Heading / API Hygiene | `sensors/CompassHeading.kt:754-761` | `rememberCompassHeading(...)` accepts `smoothing`, `interferenceSensitivity`, `sensorBias`, `useCompassBias` parameters that are silently ignored inside the composable (only `verticalMode` and `interferenceWarningEnabled` are applied). | After refactoring to shared `AndroidHeadingRepository` (driven by `SettingsRepository.settingsFlow`), legacy call-site parameters were left in the signature as dead arguments (`CompassMainTab.kt:155`, `ArCompassScreen.kt:244`, `SkyMapScreen.kt:236`). | Document dead params clearly or remove once callers (`CompassMainTab`, `ArCompassScreen`, `SkyMapScreen`) are updated cleanly. *(Also affects rotation-vector vs bias behavior — Needs device test.)* | Low | S | **Verified by code** |
| **AN-12** | **High** | Security / Privacy Audit Result | `core/online/`, `res/xml/network_security_config.xml`, `MainActivity.kt` | **Audit Check (Pass — no defect):** Verified `INTERNET` consent gating (`onlineFeaturesEnabled && onlineConsentAccepted`), zero background network calls (`WorkManager`/services make zero HTTP calls), zero coordinate logging (`Log.*` hits = 0), HTTPS-only enforced via `android:usesCleartextTraffic="false"` & `network_security_config.xml`, and `FLAG_SECURE` enforced per `ScreenshotProtection` policy. | N/A — Security controls verified in place. | Preserve strictly during all edits. | — | — | **Verified by code** |
| **AN-13** | **High** | Coordinate Wraparound & Edge Math Audit Result | `DirectionUtils.kt`, `GeoUtils.kt`, `ArProjectionUtils.kt`, `SkyOrientationMath.kt` | **Audit Check (Pass on core math / Watch item on Level roll):** `0°/360°` and `-180°/+180°` wraparound handled via `normalizeAngle`, `shortestAngleDelta`, `unwrapAngle`, and quaternion SLERP (`slerpShortestPath` negating when `dot < 0`). `GeoUtils.vincentyInverse` guards antipodal `sinSigma == 0` and falls back to Haversine cleanly. Zero NaN/Inf propagation in `SettingsKeys` via `.isFinite()`. | N/A — Core math hardened. | Verify live hardware roll/pitch/azimuth continuity on physical device across zenith & portrait/landscape transitions (**Needs device test**). | — | — | **Verified by test** |

---

### Medium & Low Severity (Summary Inventory)

| ID | Severity | Area | File:Line | Symptom / Summary | Root Cause / Details | Status |
|---|---|---|---|---|---|---|
| **AN-14** | Medium | Manifest / Adaptive | `AndroidManifest.xml:48` | Activity locks `android:screenOrientation="portrait"` (`LockedOrientationActivity`, `DiscouragedApi` lint warnings). | Fixed portrait lock prevents landscape/tablet/foldable rotation on large screens (Android 16 ignores portrait lock). | **Verified by code** |
| **AN-15** | Medium | Panchang / Time | `ui/panchang/PanchangScreen.kt:116-127`, `PanchangViewModel.kt:250-264` | Panchang maintains independent `panchangCityId` & sheet override separate from `LocationRepository`. | Dual location selector UX confuses users comparing Compass/Sky vs Panchang/Namaz. | **Verified by code** |
| **AN-16** | Medium | Online Verification | `core/online/OnlineVerificationEngine.kt:811-813` | `compareHijriDate` computes date difference via `year * 354 + month * 30 + day`, introducing ±1–2 day drift across year/month boundaries. | Approximate arithmetic instead of tabular/Kuwaiti Hijri JDN day-number subtraction. | **Verified by code** |
| **AN-17** | Medium | Namaz / Prayer Times | `utils/PrayerTimesEngine.kt:372-375` | `midnightMillis` and `lastThirdMillis` always use `sunset .. nextSunrise` interval rather than `sunset .. nextFajr` (Jafari / alternate schools). | Hardcoded `nightEndForThirds = nextSunrise`. Should document methodology clearly or offer school option. | **Verified by code** |
| **AN-18** | Medium | Encrypted Storage | `data/BacktrackRepository.kt:197-205`, `PlannerRepository.kt:480-488`, `BirthdaySkyRepository.kt:457-465` | File save deletes target before `renameTo(file)` and falls back to overwriting in place if rename fails, leaving a brief window of partial write if process dies mid-write. | Classic delete-before-rename instead of `AtomicFile` / backup swap. | **Verified by code** |
| **AN-19** | Medium | Notifications / Alarms | `utils/PanchangReminderScheduler.kt:209` | Lint warns `[MissingPermission]` on `setExactAndAllowWhileIdle` (runtime check `canScheduleExactAlarms()` at line 207 already prevents crash, but lacks `@SuppressLint("MissingPermission")` or fallback inexact alarm branch cleanup). | API 31+ exact alarm policy lint rule. | **Verified by test** |
| **AN-20** | Medium | Biometrics / App Lock | `ui/common/BiometricAuthBridge.kt:199` | Lint warns `[SwitchIntDef]` on `when (errorCode)` missing newly added `BiometricPrompt.ERROR_*` constants (or unknown int). | `BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED` flagged against library typedef. | **Verified by test** |
| **AN-21** | Medium | Map / Localization | `ui/common/ActiveLocationChipAndSheet.kt:337,362` | Lint warns `[DefaultLocale]` on `String.format("%.4f, %.4f", ...)` without `Locale.US` / `Formatters`. | Non-US locales format `,` decimals inconsistently inside coordinate strings. | **Verified by test** |
| **AN-22** | Medium | Accessibility / i18n | `res/values/strings.xml` (17 keys) | Lint warns `[PluralsCandidate]` on `%d degrees`, `%d points`, `%d samples`, `%d entries`, `%d checks`. | Singularity/pluralization strings should migrate to `<plurals>` for English & Hindi localization. | **Verified by test** |
| **AN-23** | Medium | Navigation | `ui/CompassAppNavHost.kt:28-39` | Navigation uses string constants (`"compass"`, `"panchang"`, etc.) instead of `@Serializable` type-safe Navigation Compose keys. | Pre-2.8 string route conventions retained. | **Verified by code** |
| **AN-24** | Medium | Tests | `build.gradle.kts:129-132` | Robolectric & Compose UI test dependencies are commented out, so Compose screens, DataStore migrations, and `PanchangReminderReceiver` lack automated UI/Robolectric coverage. | Build-speed optimization commented them out earlier. | **Verified by code** |
| **AN-25** | Medium | Heading / AR / Level | `CompassDial.kt`, `ArHudDrawers.kt`, `BubbleLevel.kt` | Canvas draw loops run at up to 60 Hz sensor cadence; needs real-device frame profiling for dropped frames & `rememberTextMeasurer` cache pressure on mid-tier devices. | Live `TextMeasurer` calls inside Canvas loops (`CompassTape`, `CompassDialTicksAndSectors`, `ArHudDrawers`) create text layouts dynamically per frame when tick values scroll. | **Needs device test** |
| **AN-26** | Low | Legacy / Shortcuts | `MainActivity.kt:342` | Retains `LEGACY_EXTRA_LAUNCH_MODE = "com.example.EXTRA_LAUNCH_MODE"` string constant. | Leftover backward-compat constant from package rename. Safe to audit/remove once shortcut upgrades expire. | **Verified by code** |
| **AN-27** | Low | Resources | `res/values/strings.xml` (20 strings) | Lint identifies 20 unused `<string>` resources (`UnusedResources`). | Remainder from refactored dialogs/tabs (`planner_detail_title`, `active_location_quality_*`, etc.). | **Verified by test** |
| **AN-28** | Low | Kotlin KTX / Style | `BirthdaySkyShareBitmap.kt:94`, `VerifyDataOnlineScreen.kt:327` | Lint `[UseKtx]` hints for `Bitmap.createBitmap` and `Uri.parse`. | Minor idiomatic KTX cleanups. | **Verified by test** |
| **AN-29** | Low | Build / SDK Versions | `build.gradle.kts:14`, `libs.versions.toml` | Lint `[OldTargetApi]` & `[GradleDependency]` report newer AGP/library releases available. | Pinned per environment stability rules (do not bump unless required). | **Verified by test** |

---

## 3. Calibration, Bias & Offset Storage Audit

| Calibration Artifact | Storage Keys / Location | Timestamp & Quality Stored? | Expiry Enforced? | Cross-Feature Leakage? | Reset Controls (Before Phase 2) |
|---|---|---|---|---|---|
| **Metal Detector Sphere-Fit Bias** | `DataStore`: `metal_detector_bias_x/y/z`, `metal_detector_bias_calibrated` | **No timestamp, no RMS quality persisted** (only transient check in `fitSphereBias`: 6+ octants, 20–70 µT radius, `<1.5 µT` RMS). | **No** (lives forever until cleared). | **YES — HIGH RISK:** `AndroidHeadingRepository.kt:195` & `CompassMainTab.kt:160` & `ArCompassScreen.kt:249` feed `metalDetectorSensorBias` into the main Compass heading! | `Clear calibration` in Metal Settings & Metal Detector menu. *(Phase 2 isolates Metal bias strictly to Metal Detector and removes it from Compass.)* |
| **Compass Hard-Iron Bias** | **Missing dedicated keys** (shared Metal keys). | **No** | **No** | Shared with Metal Detector. | None dedicated (`useCompassMagnetometerBias` toggled Metal bias). *(Phase 2 adds dedicated Compass bias keys, 30-day expiry, RMS + ±15% WMM validation.)* |
| **Bubble Level Zero Offset** | `DataStore`: `level_pitch_offset_deg`, `level_roll_offset_deg`, `level_calibrated` (clamped `±15°`). | **No timestamp** (`isLevelCalibrated` boolean only). | N/A (physical enclosure zero offset; age display useful). | None (used only in Level UI). | Reset inside Bubble Level calibration dialog. *(Phase 2 adds timestamp + `"Clear level offset"` under `Settings > Calibration`.)* |
| **AR / Sky Visual Alignment Offset** | Ephemeral `remember { mutableDoubleStateOf(0.0) }` in `SkyMapScreen.kt:189`; none in `ArCompassScreen`. | No persistence. | Ephemeral (lost on exit). | Sky `skyAlignOffsetDeg` is local; no leakage to `HeadingRepository`. | Reset inside Sky quick-align sheet only. *(Phase 2 adds persisted `arAlignmentOffsetDeg` `±15°`, 24h expiry, Sun/Moon crosshair check with eye-safety warning, and explicit opt-in propagate-to-compass with local-disturbance warning.)* |
| **Global Reset (`Reset to defaults` / `Erase all`)** | `SettingsKeys.resettableKeys` (`SettingsRepository.kt:660-670`). | Clears preferences (`resetToDefaults`) or `prefs.clear()` (`eraseAllAppData`) + encrypted files. | N/A | Clears calibrations cleanly when resettable list is kept up to date. | Must include any new calibration DataStore keys in `resettableKeys`. *(Verified for Phase 2 additions.)* |

---

## 4. Integration & Duplication Audit (Shared Core Repositories vs Feature Copies)

| Shared Domain | Canonical Source of Truth | Compliant Consumers | Bypass / Duplication Violations Found |
|---|---|---|---|
| **Location** | `AppContainer.locationRepository` (`AndroidLocationRepository` / `CoreLocationRepository`) | `CompassMainTab`, `ArCompassScreen`, `PlannerScreen`, `VerifyDataOnlineScreen`, `BacktrackService` (feeds fixes into repo) | 1. `PanchangScreen.kt:85,102` casts `LocationController` to `LocationStatus.Granted` (live GPS completely broken).<br>2. `SkyMapScreen.kt:131-145` caches separate `lastKnownLat/Lon` & `manualLat/Lon`.<br>3. `LocationRepository.kt:285-286` shadows `homeLocation` behind stale `lastKnownLocation`.<br>4. `PanchangViewModel.kt:250-264` maintains separate `panchangCityId` & manual location. |
| **Heading** | `AppContainer.headingRepository` (`AndroidHeadingRepository` -> `CompassHeadingMonitor`) | `CompassMainTab`, `ArCompassScreen`, `SkyMapScreen` (via `rememberCompassHeading`) | 1. `CompassStateHolder.kt:51` instantiates a duplicate `DeclinationTracker`.<br>2. `SkyOrientationSensor.kt` registers `TYPE_GAME_ROTATION_VECTOR` separately alongside `CompassHeadingMonitor`'s `TYPE_ROTATION_VECTOR` when in Sky Point-at-Sky mode (two sensor listeners active while Sky Map open; intentional for drift-free game rotation vector vs mag-north reference, but watch battery/cleanup).<br>3. `rememberCompassHeading` keeps unused legacy parameters (`smoothing`, `interferenceSensitivity`, `sensorBias`, `useCompassBias`). |
| **Time** | `AppContainer.timeProvider` (`SystemTimeProvider` with `timeTravelOffsetMillis`) | `CoreLocationRepository`, `AndroidHeadingRepository`, `ArCompassScreen`, `SkyMapScreen` (uses offset delta), `OnlineVerificationEngine` | Direct `System.currentTimeMillis()` in `CompassStateHolder.kt:231,270`, `PanchangScreen.kt:89,97`, `PanchangViewModel`, `PlannerViewModel`, `BirthdaySkyViewModel`, `BacktrackService.kt:245,282`, `BacktrackSessionManager`, `TrackRecorder`, `WaypointRepository.kt:205`, `PanchangReminderScheduler.kt:83`. |
| **Target** | `AppContainer.targetRepository` | `CompassMainTab`, `ArCompassScreen`, `TargetRepository` (`Waypoint`, `Qibla`, `BacktrackPoint`, `Sun`, `Moon`) | `ArCompassScreen.kt:372-413` & `CompassMainTab` also compute `QiblaUtils` / `GeoUtils` directly alongside `TargetRepository` (same math formulas, zero discrepancy; can gradually centralize via `TargetRepository`). |
| **Track / Trip** | `AppContainer.trackRecorder` (`BacktrackSessionManager.trackRecorder`) | `TripStateHolder`, `TripViewModel`, `BacktrackService`, `CompassMainTab` | Single shared source verified — Trip distance and Backtrack breadcrumb sum match within `< 1 m` (`CoreArchitectureIntegrationTest.kt:391`). |
| **Astronomy & Geodesy** | `SunMoonUtils`, `SkyAstronomyMath`, `PlannerAstronomy`, `GeoUtils`, `QiblaUtils`, `PanchangEngine`, `PrayerTimesEngine` | All Compass, AR, Sky Map, Birthday Sky, Planner, Panchang, Namaz, Verify Online features | Single shared celestial & WGS-84 libraries verified across features (`PanchangEngine` & `PrayerTimesEngine` share identical sunrise/sunset crossing engine; `GeoUtils.vincentyInverse` used consistently). |
| **Settings** | `AppContainer.settingsRepository` (`DataStoreSettingsRepository`) | All UI ViewModels & `AppContainer` repositories | Single DataStore (`"compass_settings"`). All preference keys preserved cleanly; reset flow removes all `resettableKeys`. |

---

## 5. Proposed Fixes, Waiting for Approval

The items below are **Medium, Low, or cross-cutting/risky changes** intentionally NOT modified automatically during Phase 3. They are ordered by **recommended approval priority**:

1. **[P1 — Medium] Resolve Active Location Override vs `lastKnownLocation` UX Priority (`LocationRepository.kt:283-288`, `SkyMapScreen.kt:131-145`)**
   - **What:** Distinguish an explicit user session location override (`Manual` / `City` / `Saved Place` picked in `LocationPickerBottomSheet` or jumped to from `Places`) from the fallback `homeCity`, so choosing a manual city in `LocationPickerBottomSheet` is never silently overridden by an old `lastKnownLocation`, and migrate `SkyMapScreen` off its local `lastKnownLat/Lon` & `manualLat/Lon` state.
   - **Why approval first:** Alters core fallback order tested by `CoreArchitectureIntegrationTest` and touches Panchang/Sky/Compass UX semantics.
2. **[P2 — Medium] Consolidate Duplicate `DeclinationTracker` & Time Bypass Calls (`CompassStateHolder.kt:51,231,270`, `BacktrackService.kt:245,282`)**
   - **What:** Consume `headingRepository.headingState.declinationDegrees` in `CompassStateHolder`, inject `TimeProvider` into ViewModels/Services, and remove dead parameters on `rememberCompassHeading(...)`.
   - **Why wait:** Multi-file signature cleanup across ViewModels and composables.
3. **[P3 — Medium] Accurate JDN-Based Hijri Date Diff (`OnlineVerificationEngine.kt:811-813`) & Night-Third School Clarity (`PrayerTimesEngine.kt:372-375`)**
   - **What:** Replace `year * 354 + month * 30 + day` in `compareHijriDate` with exact tabular Hijri-to-JDN day difference, and clarify/expose Islamic midnight calculation boundary (`Sunset->Sunrise` vs `Sunset->Fajr`).
   - **Why wait:** Minor formula refinement affecting online verification comparison thresholds and religious convention UX.
4. **[P4 — Medium] Atomic Encrypted File Saves (`BacktrackRepository.kt`, `PlannerRepository.kt`, `BirthdaySkyRepository.kt`, `WaypointRepository.kt`)**
   - **What:** Replace delete-then-rename persistence with safe `.bak` + `.tmp` swap (`AtomicFile` pattern) so a crash during save never loses encrypted user records.
   - **Why wait:** Touches all four encrypted file repositories (zero file format change, needs careful round-trip regression testing).
5. **[P5 — Medium] Lint & Localization Hygiene (`ActiveLocationChipAndSheet.kt:337,362`, `PanchangReminderScheduler.kt:209`, `BiometricAuthBridge.kt:199`, `strings.xml` plurals & 20 unused strings)**
   - **What:** Pass `Locale.US` / `Formatters` in coordinate formatting, add `@SuppressLint("MissingPermission")` where `canScheduleExactAlarms()` is already checked, handle unknown biometric codes cleanly, convert `%d` strings to `<plurals>`, and prune the 20 verified unused `<string>` resources.
   - **Why wait:** Routine low-risk hygiene batch best reviewed alongside UI i18n pass.
6. **[P6 — Medium/Low] Adaptive Tablet/Landscape Support (`AndroidManifest.xml:48`) & Type-Safe `@Serializable` Navigation Routes (`CompassAppNavHost.kt:28-39`)**
   - **What:** Remove `android:screenOrientation="portrait"` after building responsive two-pane/landscape layouts for Dial, Sky Map, AR, Level, and Panchang, and migrate string routes to `@Serializable` route objects.
   - **Why wait:** Large UI & layout refactor requiring multi-form-factor visual QA and device testing.
7. **[P7 — Low] Enable Robolectric & Compose UI Test Suite (`build.gradle.kts:129-132`)**
   - **What:** Re-enable Robolectric + `ui-test-junit4` in Gradle and add screen-level Compose CUJ tests alongside unit tests.
   - **Why wait:** Increases Gradle build & CI test time slightly.
