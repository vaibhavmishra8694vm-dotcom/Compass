# Compass App — Engineering & Product Roadmap (Phase 5)

This roadmap sequences upcoming reliability, integration, UX, and testing improvements prioritized after completing Phases 1–4. All DataStore keys, encrypted file schemas, Keystore aliases, `applicationId`, and `signingConfigs` remain invariant.

---

## Short-Term (Next Sprint — Safe Targeted Fixes)

1. **Resolve Active Location User-Override Priority (`AN-02`, `AN-08`, `AN-15`)**
   - Distinguish an explicit session location choice (*Saved Place*, *City*, or *Manual / Map point* selected in `LocationPickerBottomSheet`) from passive `homeCity` fallback inside `CoreLocationRepository` so an older `lastKnownLocation` never silently shadows an explicit user choice.
   - Connect `SkyMapScreen` and `PanchangScreen`/`PanchangViewModel` cleanly to `LocationRepository.activeLocation` and `TimeProvider`, eliminating duplicate local coordinate caches (`lastKnownLat/Lon`, separate `panchangCityId`).
2. **Consolidate Remaining Heading & Time Bypasses (`AN-09`, `AN-10`, `AN-11`)**
   - Route `CompassStateHolder` declination lookups exclusively through `HeadingRepository.headingState`.
   - Inject `TimeProvider` into remaining callers (`CompassStateHolder`, `PanchangScreen`, `BacktrackService`, `WaypointRepository`, `PanchangReminderScheduler`) for unified time-travel testing.
   - Remove the ignored legacy parameters (`smoothing`, `interferenceSensitivity`, `sensorBias`, `useCompassBias`) on `rememberCompassHeading(...)`.
3. **Hijri JDN Day Difference & Night-Third Clarity (`AN-16`, `AN-17`)**
   - Replace `year * 354 + month * 30 + day` in `OnlineVerificationEngine.compareHijriDate` with exact Julian Day Number arithmetic for tabular Hijri comparison.
   - Document/expose Islamic midnight boundary choice (`Sunset → Sunrise` vs `Sunset → Fajr`) in Namaz methodology details.

---

## Medium-Term (Next Release — Polish, Durability & Accessibility)

4. **Atomic Encrypted File Persistence (`AN-18`)**
   - Upgrade `EncryptedFileWaypointRepository`, `EncryptedFileBacktrackRepository`, `EncryptedFilePlannerRepository`, and `EncryptedFileBirthdaySkyRepository` from delete-then-rename to an atomic `.bak`/`.tmp` swap preserving exact binary/JSON encrypted formats.
5. **Android Lint & Localization Clean-Up (`AN-19`, `AN-20`, `AN-21`, `AN-22`, `AN-27`, `AN-28`)**
   - Prune verified unused strings documented in `docs/UNUSED.md`.
   - Convert `%d` count strings (`degrees`, `points`, `samples`, `entries`, `checks`) to Android `<plurals>` resources.
   - Pass explicit `Locale.US` / `Formatters` inside coordinate strings (`ActiveLocationChipAndSheet.kt`), add exact-alarm `@SuppressLint` / unknown-code handling in `BiometricAuthBridge`, and adopt concise KTX extensions.
6. **Hardware Sensor & AR Field Validation Protocol (`Needs device test`)**
   - Execute structured outdoor & indoor verification on physical devices for:
     - 360° Compass heading vs True North landmarks + Disturbance Detector (`>15%` field, `>8°` dip, `>5°` RV vs `accel+mag`) near iron vs open sky.
     - Compass 3D figure-8 sphere-fit bias acceptance/rejection across latitudes and 30-day expiry display.
     - AR tab CameraX FOV calibration + Moon/Sun reticle check sheet (`±15°`, eye-safety flow, isolated vs global toggle) + Sky Map point-at-sky zenith stability (`50°–90°` elevation) in both portrait and landscape displays.
     - Canvas render frame times (`CompassDial`, `ArHudDrawers`, `BubbleLevel`) on mid-tier hardware.

---

## Long-Term (Architectural Evolution & Adaptive Form Factors)

7. **Type-Safe Navigation Compose (`AN-23`)**
   - Migrate string route constants in `CompassAppNavHost` to `@Serializable` route destinations with compile-time argument validation.
8. **Adaptive Tablet, Foldable & Landscape Support (`AN-14`)**
   - Build responsive horizontal/two-pane layouts (`WindowSizeClass`) for Compass + Info Cards, Sky Map, AR HUD, and Panchang so fixed `android:screenOrientation="portrait"` in `AndroidManifest.xml` can be lifted cleanly.
9. **Automated Robolectric & Compose UI Test Harness (`AN-24`)**
   - Re-enable Robolectric and `compose-ui-test-junit4` in a separate test source/flag profile to automate Navigation, Settings > Calibration, ArCelestialCheckSheet, Heading Diagnostics, and encrypted file migration round-trips.
