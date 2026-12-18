# Compass App — Unused Code, Parameters & Resource Inventory (Phase 4)

> **Policy:** Read-only inventory. No files, classes, parameters, or string resources were deleted during this audit. Every entry below is marked **Verified by code** or **Verified by test** (via Android Lint `lint_applet`).

---

## 1. Unused String Resources (`res/values/strings.xml`)

Detected by `./gradlew :app:lintDebug` (`UnusedResources` check, **Verified by test**):

| Line | Resource Name | Context / Notes | Safe Action |
|---|---|---|---|
| `924` | `planner_detail_title` | Superseded when Planner Match Detail sheet switched to dynamic target/date header. | Keep or remove in i18n cleanup |
| `926` | `planner_detail_find_spot` | Leftover from pre-tab Finder action label. | Remove in i18n cleanup |
| `934` | `planner_spot_date_label` | Replaced by `planner_spot_date_format` / picker label. | Remove in i18n cleanup |
| `936` | `planner_spot_next_day` | Replaced by day-navigation arrows. | Remove in i18n cleanup |
| `959` | `planner_scout_time_slider_label` | Replaced by live formatted slider readout. | Remove in i18n cleanup |
| `962` | `planner_scout_target_marker` | Rendered via canvas icon without text string. | Remove in i18n cleanup |
| `964` | `planner_plans_save_current` | Superseded by Planner spot save button string. | Remove in i18n cleanup |
| `1009` | `panchang_hindu_calendar_header` | Header consolidated inside Panchang Today card layout. | Remove in i18n cleanup |
| `1166–1169` | `asr_school_shafi`, `asr_school_hanafi`, `high_lat_one_seventh`, `high_lat_middle_of_night` | Enum labels now rendered via dedicated settings option strings (`prayer_asr_*`, `prayer_high_lat_*`). | Remove in i18n cleanup |
| `1295–1296` | `chandra_vasa_direction_label`, `dishashool_travel_check_title` | Consolidated into expanded Panchang & Dishashool card headers. | Remove in i18n cleanup |
| `1333` | `panchang_adhika_label` | Format string handles Adhika month inline cleanly. | Remove in i18n cleanup |
| `1393–1398` | `birthday_sky_moment_header_format`, `birthday_sky_compare_now_header`, `birthday_slider_exact_time`, `birthday_tap_object_hint`, `birthday_compare_now_toggle`, `birthday_sky_highlights_title` | Leftover from standalone Birthday Sky screen before unification into `SkyMapScreen`. | Remove in i18n cleanup |
| `1500–1501` | `about_accuracy_col_feature`, `about_accuracy_col_target` | Table rows render stacked Title + Subtitle cards in Compose rather than multi-column headers. | Remove or reuse if tabular view added |
| `1550–1552` | `active_location_quality_good`, `active_location_quality_weak`, `active_location_quality_none` | Quality badge now renders icon/tint or concise source text. | Remove in i18n cleanup |
| `1647` | `verify_online_no_internet` | Network errors format exception message dynamically via `OnlineVerificationEngine`. | Wire into offline snackbar or remove |
| `1670` | `sky_birthday_banner_format` | Superseded by `BirthdaySkyBannerFormatter`. | Remove in i18n cleanup |
| `1679–1680` | `diagnostics_unlocked_notice`, `diagnostics_version_tap_hint_format` | 7-tap Diagnostics unlock in `AboutScreen` / `SettingsSkyAndAboutSections` navigates directly on tap 7 without toast strings. | Wire optional countdown toast or remove |

---

## 2. Unused Parameters & Legacy Constants in Kotlin Source

| Location | Symbol | Finding | Status | Recommended Follow-Up |
|---|---|---|---|---|
| `sensors/CompassHeading.kt:952–958` | `smoothing`, `interferenceSensitivity`, `sensorBias`, `useCompassBias` on `rememberCompassHeading(...)` | Parameters are accepted from callers (`CompassMainTab.kt:155`, `ArCompassScreen.kt:244`, `SkyMapScreen.kt:236`) and ignored inside `rememberCompassHeading`, which reads shared `HeadingRepository.headingState` fed by `SettingsRepository.settingsFlow`. Note: Phase 2 removed `metalDetectorSensorBias` from `ArCompassScreen.kt:249` so no caller even passes metal bias here anymore. | **Verified by code** | Remove unused parameters after coordinating call-site cleanup (queued as AN-11). |
| `MainActivity.kt:342` | `LEGACY_EXTRA_LAUNCH_MODE = "com.example.EXTRA_LAUNCH_MODE"` | Kept strictly for upgrading launcher shortcuts created by pre-rename versions. Not harmful, no package rename in source behavior. | **Verified by code** | Keep at least one major release cycle before deprecation. |
| `ui/compass/CompassStateHolder.kt:51` | `private val declinationTracker = DeclinationTracker()` | Duplicates `HeadingRepository`'s shared declination pipeline; still used only inside fallback methods in `CompassStateHolder`. | **Verified by code** | Route Compass state holder exclusively through `HeadingRepository.headingState.declinationDegrees` (queued as AN-09). |
| `utils/PanchangEngine.kt:23` | `DAY_MS = 86_400_000L` (remaining uses) | Civil day boundaries fixed in Phase 3 (`AN-07`) via `nextLocalMidnightMillis`. Remaining uses of `DAY_MS` are physical multi-day lunar search windows (`30 * DAY_MS`, `31 * DAY_MS`, `366 * DAY_MS`) which intentionally measure approximate physical duration rather than civil midnight. | **Verified by code** | Keep as search-window constants (`SEARCH_WINDOW_*`). |

---

## 3. Commented-Out Build & Test Dependencies

| File | Lines | Details | Status |
|---|---|---|---|
| `app/build.gradle.kts` | `128–137` | `robolectric`, `androidx.compose.ui.test.junit4`, `androidx.core`, `androidx.junit`, `androidx.espresso.core`, `androidx.runner` are commented out to keep pure-JVM test builds fast. | **Verified by code** |

---

## 4. Unused `SettingsRepository` Stubs / Compat Aliases

- `SettingsModels.kt:277` (`val hideInRecents: Boolean`) & `SettingsRepository.setHideInRecents` (`SettingsRepository.kt:325`): backward-compatible wrapper delegating to `ScreenshotProtection`. Retained intentionally so existing tests (`SettingsRepositoryTest`, `FeatureViewModelsTest`) and preference migrations remain compatible. **Verified by code.**
- `SettingsModels.kt:280` (`val metalDetectorSoundEnabled: Boolean`) & `setMetalDetectorSoundEnabled`: backward-compatible wrapper over `MetalAudioStyle`. Retained intentionally for test/migration compatibility. **Verified by code.**
