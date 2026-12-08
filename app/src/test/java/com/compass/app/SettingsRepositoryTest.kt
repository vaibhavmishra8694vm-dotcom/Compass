package com.compass.app

import com.compass.app.data.AltitudeUnit
import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.AppSettings
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.HapticStrength
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InMemoryBacktrackRepository
import com.compass.app.data.InMemoryWaypointRepository
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.LastKnownHeading
import com.compass.app.data.NorthMode
import com.compass.app.data.ScreenshotProtection
import com.compass.app.data.SettingsRepository
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
import com.compass.app.ui.CompassTab
import com.compass.app.ui.CompassViewModel
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.SensorBias
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationEngine
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeSettingsRepository : SettingsRepository {
    private val _settings = MutableStateFlow(AppSettings())
    private val _lastHeading = MutableStateFlow(LastKnownHeading())
    private val _onboardingCompleted = MutableStateFlow(false)

    val headingSaveCount = mutableListOf<Pair<Float, Long>>()

    override val settingsFlow: Flow<AppSettings> = _settings
    override val lastHeadingFlow: Flow<LastKnownHeading> = _lastHeading
    override val onboardingCompletedFlow: Flow<Boolean> = _onboardingCompleted

    override suspend fun setTheme(theme: ThemePreference) {
        _settings.value = _settings.value.copy(theme = theme)
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    override suspend fun setNorthMode(northMode: NorthMode) {
        _settings.value = _settings.value.copy(northMode = northMode)
    }

    override suspend fun setDistanceUnit(unit: DistanceUnit) {
        _settings.value = _settings.value.copy(distanceUnit = unit)
    }

    override suspend fun setSpeedUnit(unit: SpeedUnit) {
        _settings.value = _settings.value.copy(speedUnit = unit)
    }

    override suspend fun setAltitudeUnit(unit: AltitudeUnit) {
        _settings.value = _settings.value.copy(altitudeUnit = unit)
    }

    override suspend fun setCoordinateFormat(format: CoordinateFormat) {
        _settings.value = _settings.value.copy(coordinateFormat = format)
    }

    override suspend fun setTimeFormat(format: TimeFormat) {
        _settings.value = _settings.value.copy(timeFormat = format)
    }

    override suspend fun setHapticStrength(strength: HapticStrength) {
        _settings.value = _settings.value.copy(
            hapticStrength = strength,
            hapticsEnabled = strength != HapticStrength.OFF,
        )
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(
            hapticsEnabled = enabled,
            hapticStrength = if (enabled) HapticStrength.LIGHT else HapticStrength.OFF,
        )
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        _settings.value = _settings.value.copy(keepScreenOn = enabled)
    }

    override suspend fun setKeepScreenOnDuringTrip(enabled: Boolean) {
        _settings.value = _settings.value.copy(keepScreenOnDuringTrip = enabled)
    }

    override suspend fun setTripMaxAccuracyMeters(meters: Float) {
        _settings.value = _settings.value.copy(tripMaxAccuracyMeters = meters)
    }

    override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        _settings.value = _settings.value.copy(headingSmoothing = smoothing)
    }

    override suspend fun setVerticalMode(mode: VerticalMode) {
        _settings.value = _settings.value.copy(verticalMode = mode)
    }

    override suspend fun setQiblaToleranceDegrees(degrees: Int) {
        _settings.value = _settings.value.copy(qiblaToleranceDegrees = degrees)
    }

    override suspend fun setMagneticInterferenceWarningEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(magneticInterferenceWarningEnabled = enabled)
    }

    override suspend fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) {
        _settings.value = _settings.value.copy(interferenceSensitivity = sensitivity)
    }

    override suspend fun setShowSensorStatusCard(visible: Boolean) {
        _settings.value = _settings.value.copy(showSensorStatusCard = visible)
    }

    override suspend fun setShowDeclinationCard(visible: Boolean) {
        _settings.value = _settings.value.copy(showDeclinationCard = visible)
    }

    override suspend fun setShowGpsCard(visible: Boolean) {
        _settings.value = _settings.value.copy(showGpsCard = visible)
    }

    override suspend fun setShowTripCard(visible: Boolean) {
        _settings.value = _settings.value.copy(showTripCard = visible)
    }

    override suspend fun setShowQiblaMarker(visible: Boolean) {
        _settings.value = _settings.value.copy(showQiblaMarker = visible)
    }

    override suspend fun setShowSunMoonMarkers(visible: Boolean) {
        _settings.value = _settings.value.copy(showSunMoonMarkers = visible)
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(appLockEnabled = enabled)
    }

    override suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        _settings.value = _settings.value.copy(appLockTimeout = timeout)
    }

    override suspend fun setAppLockScope(scope: AppLockScope) {
        _settings.value = _settings.value.copy(appLockScope = scope)
    }

    override suspend fun setScreenshotProtection(protection: ScreenshotProtection) {
        _settings.value = _settings.value.copy(screenshotProtection = protection)
    }

    override suspend fun setHideInRecents(enabled: Boolean) {
        _settings.value = _settings.value.copy(
            screenshotProtection = if (enabled) ScreenshotProtection.ENTIRE_APP else ScreenshotProtection.OFF,
        )
    }

    override suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(privacyModeEnabled = enabled)
    }

    override suspend fun setSharedCoordinatePrecision(precision: CoordinatePrecision) {
        _settings.value = _settings.value.copy(sharedCoordinatePrecision = precision)
    }

    override suspend fun setShowShareLocationNotice(enabled: Boolean) {
        _settings.value = _settings.value.copy(showShareLocationNotice = enabled)
    }

    override suspend fun setBacktrackSpacingMeters(meters: Float) {
        _settings.value = _settings.value.copy(backtrackSpacingMeters = meters)
    }

    override suspend fun setBacktrackMinAccuracyMeters(meters: Float) {
        _settings.value = _settings.value.copy(backtrackMinAccuracyMeters = meters)
    }

    override suspend fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) {
        _settings.value = _settings.value.copy(backtrackDefaultReturnMode = mode)
    }

    override suspend fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) {
        _settings.value = _settings.value.copy(backtrackAutoStop = autoStop)
    }

    override suspend fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(backtrackWaypointHapticsEnabled = enabled)
    }

    override suspend fun setShowBacktrackCard(visible: Boolean) {
        _settings.value = _settings.value.copy(showBacktrackCard = visible)
    }

    override suspend fun setHasShownBacktrackWarning(shown: Boolean) {
        _settings.value = _settings.value.copy(hasShownBacktrackWarning = shown)
    }

    override suspend fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) {
        _settings.value = _settings.value.copy(metalDetectorSensitivity = sensitivity)
    }

    override suspend fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) {
        _settings.value = _settings.value.copy(metalDetectorDefaultMode = mode)
    }

    override suspend fun setMetalDetectorAudioStyle(style: MetalAudioStyle) {
        _settings.value = _settings.value.copy(metalDetectorAudioStyle = style)
    }

    override suspend fun setMetalDetectorSoundEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(
            metalDetectorAudioStyle = if (enabled) MetalAudioStyle.TONE else MetalAudioStyle.OFF,
        )
    }

    override suspend fun setMetalDetectorHapticsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(metalDetectorHapticsEnabled = enabled)
    }

    override suspend fun setMetalDetectorGraphWindowSeconds(seconds: Int) {
        _settings.value = _settings.value.copy(metalDetectorGraphWindowSeconds = seconds)
    }

    override suspend fun saveMetalDetectorSensorBias(bias: SensorBias) {
        _settings.value = _settings.value.copy(metalDetectorSensorBias = bias)
    }

    override suspend fun clearMetalDetectorSensorBias() {
        _settings.value = _settings.value.copy(metalDetectorSensorBias = SensorBias())
    }

    override suspend fun setHasShownMetalDetectorInfo(shown: Boolean) {
        _settings.value = _settings.value.copy(hasShownMetalDetectorInfo = shown)
    }

    override suspend fun setVibrationDefaultMode(mode: VibrationMode) {
        _settings.value = _settings.value.copy(vibrationDefaultMode = mode)
    }

    override suspend fun setVibrationUnit(unit: VibrationUnit) {
        _settings.value = _settings.value.copy(vibrationUnit = unit)
    }

    override suspend fun setVibrationGraphWindowSeconds(seconds: Int) {
        _settings.value = _settings.value.copy(vibrationGraphWindowSeconds = seconds)
    }

    override suspend fun setVibrationFftWindowSize(size: Int) {
        _settings.value = _settings.value.copy(vibrationFftWindowSize = size)
    }

    override suspend fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) {
        _settings.value = _settings.value.copy(vibrationTriggerThresholdMps2 = thresholdMps2)
    }

    override suspend fun setVibrationAlertMode(alertMode: VibrationAlertMode) {
        _settings.value = _settings.value.copy(vibrationAlertMode = alertMode)
    }

    override suspend fun setVibrationKeepScreenOn(enabled: Boolean) {
        _settings.value = _settings.value.copy(vibrationKeepScreenOn = enabled)
    }

    override suspend fun setSkyMagnitudeLimit(mag: Float) {
        _settings.value = _settings.value.copy(skyMagnitudeLimit = mag.coerceIn(3.0f, 6.5f))
    }

    override suspend fun setSkyLabelDensity(density: SkyLabelDensity) {
        _settings.value = _settings.value.copy(skyLabelDensity = density)
    }

    override suspend fun setSkyNamesLanguage(language: SkyNamesLanguage) {
        _settings.value = _settings.value.copy(skyNamesLanguage = language)
    }

    override suspend fun setSkyShowConstellationLines(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowConstellationLines = enabled)
    }

    override suspend fun setSkyShowConstellationLabels(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowConstellationLabels = enabled)
    }

    override suspend fun setSkyShowStarLabels(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowStarLabels = enabled)
    }

    override suspend fun setSkyShowPlanets(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowPlanets = enabled)
    }

    override suspend fun setSkyShowSunMoon(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowSunMoon = enabled)
    }

    override suspend fun setSkyShowDsos(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowDsos = enabled)
    }

    override suspend fun setSkyShowMeteorShowers(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowMeteorShowers = enabled)
    }

    override suspend fun setSkyShowHorizon(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowHorizon = enabled)
    }

    override suspend fun setSkyShowEquator(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowEquator = enabled)
    }

    override suspend fun setSkyShowEcliptic(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowEcliptic = enabled)
    }

    override suspend fun setSkyShowRaDecGrid(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowRaDecGrid = enabled)
    }

    override suspend fun setSkyShowAltAzGrid(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowAltAzGrid = enabled)
    }

    override suspend fun setSkyShowMilkyWay(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyShowMilkyWay = enabled)
    }

    override suspend fun setSkyNightVisionRed(enabled: Boolean) {
        _settings.value = _settings.value.copy(skyNightVisionRed = enabled)
    }

    override suspend fun setSkySensorModeDefault(enabled: Boolean) {
        _settings.value = _settings.value.copy(skySensorModeDefault = enabled)
    }

    override suspend fun setSkySensorSmoothing(smoothing: HeadingSmoothing) {
        _settings.value = _settings.value.copy(skySensorSmoothing = smoothing)
    }

    override suspend fun setSkyDefaultFovDeg(fovDeg: Float) {
        _settings.value = _settings.value.copy(skyDefaultFovDeg = fovDeg.coerceIn(10f, 120f))
    }

    override suspend fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) {
        _settings.value = _settings.value.copy(skyTimelapseSpeed = speed)
    }

    override suspend fun toggleSkyFavorite(targetId: String) {
        val cur = _settings.value.skyFavorites.toMutableSet()
        if (!cur.add(targetId)) cur.remove(targetId)
        _settings.value = _settings.value.copy(skyFavorites = cur)
    }

    override suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long) {
        headingSaveCount.add(headingDegrees to timestampMillis)
        _lastHeading.value = LastKnownHeading(headingDegrees, timestampMillis)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        _onboardingCompleted.value = completed
    }

    override suspend fun resetToDefaults() {
        _settings.value = AppSettings()
    }

    override suspend fun eraseAllAppData() {
        _settings.value = AppSettings()
        _lastHeading.value = LastKnownHeading()
        _onboardingCompleted.value = false
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `default settings match expected defaults`() {
        val defaults = AppSettings()
        assertEquals(ThemePreference.SYSTEM, defaults.theme)
        assertFalse(defaults.dynamicColor)
        assertEquals(NorthMode.TRUE_NORTH, defaults.northMode)
        assertEquals(DistanceUnit.KM, defaults.distanceUnit)
        assertEquals(SpeedUnit.KMH, defaults.speedUnit)
        assertEquals(AltitudeUnit.METERS, defaults.altitudeUnit)
        assertEquals(CoordinateFormat.DECIMAL, defaults.coordinateFormat)
        assertEquals(TimeFormat.HOUR_12, defaults.timeFormat)
        assertEquals(HapticStrength.LIGHT, defaults.hapticStrength)
        assertTrue(defaults.hapticsEnabled)
        assertFalse(defaults.keepScreenOn)
        assertTrue(defaults.keepScreenOnDuringTrip)
        assertEquals(25f, defaults.tripMaxAccuracyMeters, 0.001f)
        assertEquals(HeadingSmoothing.MEDIUM, defaults.headingSmoothing)
        assertEquals(VerticalMode.AUTO, defaults.verticalMode)
        assertEquals(3, defaults.qiblaToleranceDegrees)
        assertTrue(defaults.magneticInterferenceWarningEnabled)
        assertEquals(InterferenceSensitivity.NORMAL, defaults.interferenceSensitivity)
        assertTrue(defaults.showSensorStatusCard)
        assertTrue(defaults.showDeclinationCard)
        assertTrue(defaults.showGpsCard)
        assertTrue(defaults.showTripCard)
        assertTrue(defaults.showQiblaMarker)
        assertTrue(defaults.showSunMoonMarkers)
        assertFalse(defaults.appLockEnabled)
        assertEquals(AppLockTimeout.SECONDS_30, defaults.appLockTimeout)
        assertEquals(AppLockScope.ENTIRE_APP, defaults.appLockScope)
        assertEquals(ScreenshotProtection.OFF, defaults.screenshotProtection)
        assertFalse(defaults.hideInRecents)
        assertFalse(defaults.privacyModeEnabled)
        assertEquals(CoordinatePrecision.EXACT, defaults.sharedCoordinatePrecision)
        assertTrue(defaults.showShareLocationNotice)
        assertEquals(25f, defaults.backtrackSpacingMeters, 0.001f)
        assertEquals(30f, defaults.backtrackMinAccuracyMeters, 0.001f)
        assertEquals(BacktrackReturnMode.SAME_PATH, defaults.backtrackDefaultReturnMode)
        assertEquals(BacktrackAutoStop.NEVER, defaults.backtrackAutoStop)
        assertTrue(defaults.backtrackWaypointHapticsEnabled)
        assertTrue(defaults.showBacktrackCard)
        assertFalse(defaults.hasShownBacktrackWarning)
        assertEquals(MetalDetectorSensitivity.MEDIUM, defaults.metalDetectorSensitivity)
        assertEquals(MetalDetectorMode.MOTION, defaults.metalDetectorDefaultMode)
        assertEquals(MetalAudioStyle.TONE, defaults.metalDetectorAudioStyle)
        assertTrue(defaults.metalDetectorSoundEnabled)
        assertTrue(defaults.metalDetectorHapticsEnabled)
        assertEquals(15, defaults.metalDetectorGraphWindowSeconds)
        assertEquals(SensorBias(), defaults.metalDetectorSensorBias)
        assertFalse(defaults.hasShownMetalDetectorInfo)
        assertEquals(VibrationMode.SEISMOGRAPH, defaults.vibrationDefaultMode)
        assertEquals(VibrationUnit.MPS2, defaults.vibrationUnit)
        assertEquals(10, defaults.vibrationGraphWindowSeconds)
        assertEquals(VibrationEngine.DEFAULT_FFT_WINDOW_SIZE, defaults.vibrationFftWindowSize)
        assertEquals(VibrationEngine.DEFAULT_USER_TRIGGER_THRESHOLD_MPS2, defaults.vibrationTriggerThresholdMps2, 0.001f)
        assertEquals(VibrationAlertMode.VIBRATE, defaults.vibrationAlertMode)
        assertTrue(defaults.vibrationKeepScreenOn)
        assertEquals(5.0f, defaults.skyMagnitudeLimit, 0.001f)
        assertEquals(SkyLabelDensity.NORMAL, defaults.skyLabelDensity)
        assertEquals(SkyNamesLanguage.ENGLISH, defaults.skyNamesLanguage)
        assertTrue(defaults.skyShowConstellationLines)
        assertTrue(defaults.skyShowConstellationLabels)
        assertTrue(defaults.skyShowStarLabels)
        assertTrue(defaults.skyShowPlanets)
        assertTrue(defaults.skyShowSunMoon)
        assertTrue(defaults.skyShowDsos)
        assertTrue(defaults.skyShowMeteorShowers)
        assertTrue(defaults.skyShowHorizon)
        assertFalse(defaults.skyShowEquator)
        assertTrue(defaults.skyShowEcliptic)
        assertFalse(defaults.skyShowRaDecGrid)
        assertFalse(defaults.skyShowAltAzGrid)
        assertTrue(defaults.skyShowMilkyWay)
        assertFalse(defaults.skyNightVisionRed)
        assertTrue(defaults.skySensorModeDefault)
        assertEquals(HeadingSmoothing.MEDIUM, defaults.skySensorSmoothing)
        assertEquals(65f, defaults.skyDefaultFovDeg, 0.001f)
        assertEquals(SkyTimelapseSpeed.X60, defaults.skyTimelapseSpeed)
        assertTrue(defaults.skyFavorites.isEmpty())
    }

    @Test
    fun `resetToDefaults restores all modified fields back to default values`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()

        repo.setTheme(ThemePreference.LIGHT)
        repo.setDynamicColor(true)
        repo.setNorthMode(NorthMode.MAGNETIC_NORTH)
        repo.setDistanceUnit(DistanceUnit.MILES)
        repo.setSpeedUnit(SpeedUnit.KNOTS)
        repo.setAltitudeUnit(AltitudeUnit.FEET)
        repo.setCoordinateFormat(CoordinateFormat.DDM)
        repo.setTimeFormat(TimeFormat.HOUR_24)
        repo.setHapticStrength(HapticStrength.OFF)
        repo.setKeepScreenOn(true)
        repo.setKeepScreenOnDuringTrip(false)
        repo.setTripMaxAccuracyMeters(40f)
        repo.setHeadingSmoothing(HeadingSmoothing.HIGH)
        repo.setVerticalMode(VerticalMode.ALWAYS_VERTICAL)
        repo.setQiblaToleranceDegrees(5)
        repo.setMagneticInterferenceWarningEnabled(false)
        repo.setInterferenceSensitivity(InterferenceSensitivity.HIGH)
        repo.setShowSensorStatusCard(false)
        repo.setShowDeclinationCard(false)
        repo.setShowGpsCard(false)
        repo.setShowTripCard(false)
        repo.setShowQiblaMarker(false)
        repo.setShowSunMoonMarkers(false)
        repo.setAppLockEnabled(true)
        repo.setAppLockTimeout(AppLockTimeout.MINUTES_5)
        repo.setAppLockScope(AppLockScope.PLACES_AND_SHARING)
        repo.setScreenshotProtection(ScreenshotProtection.SENSITIVE_ONLY)
        repo.setPrivacyModeEnabled(true)
        repo.setSharedCoordinatePrecision(CoordinatePrecision.APPROX_1KM)
        repo.setShowShareLocationNotice(false)
        repo.setBacktrackSpacingMeters(40f)
        repo.setBacktrackMinAccuracyMeters(50f)
        repo.setBacktrackDefaultReturnMode(BacktrackReturnMode.STRAIGHT_TO_START)
        repo.setBacktrackAutoStop(BacktrackAutoStop.HOURS_12)
        repo.setBacktrackWaypointHapticsEnabled(false)
        repo.setShowBacktrackCard(false)
        repo.setHasShownBacktrackWarning(true)
        repo.setMetalDetectorSensitivity(MetalDetectorSensitivity.HIGH)
        repo.setMetalDetectorDefaultMode(MetalDetectorMode.PINPOINT)
        repo.setMetalDetectorAudioStyle(MetalAudioStyle.PULSE)
        repo.setMetalDetectorHapticsEnabled(false)
        repo.setMetalDetectorGraphWindowSeconds(30)
        repo.saveMetalDetectorSensorBias(SensorBias(1.5f, -2.5f, 0.5f, isCalibrated = true))
        repo.setHasShownMetalDetectorInfo(true)
        repo.setVibrationDefaultMode(VibrationMode.MACHINE)
        repo.setVibrationUnit(VibrationUnit.MM_PER_SEC)
        repo.setVibrationGraphWindowSeconds(60)
        repo.setVibrationFftWindowSize(512)
        repo.setVibrationTriggerThresholdMps2(1.25f)
        repo.setVibrationAlertMode(VibrationAlertMode.SOUND)
        repo.setVibrationKeepScreenOn(false)
        repo.setSkyMagnitudeLimit(6.2f)
        repo.setSkyLabelDensity(SkyLabelDensity.DETAILED)
        repo.setSkyNamesLanguage(SkyNamesLanguage.BOTH)
        repo.setSkyShowConstellationLines(false)
        repo.setSkyShowConstellationLabels(false)
        repo.setSkyShowStarLabels(false)
        repo.setSkyShowPlanets(false)
        repo.setSkyShowSunMoon(false)
        repo.setSkyShowDsos(false)
        repo.setSkyShowMeteorShowers(false)
        repo.setSkyShowHorizon(false)
        repo.setSkyShowEquator(true)
        repo.setSkyShowEcliptic(false)
        repo.setSkyShowRaDecGrid(true)
        repo.setSkyShowAltAzGrid(true)
        repo.setSkyShowMilkyWay(false)
        repo.setSkyNightVisionRed(true)
        repo.setSkySensorModeDefault(false)
        repo.setSkySensorSmoothing(HeadingSmoothing.LOW)
        repo.setSkyDefaultFovDeg(90f)
        repo.setSkyTimelapseSpeed(SkyTimelapseSpeed.X3600)
        repo.toggleSkyFavorite("dso_M31")

        val modified = repo.settingsFlow.first()
        assertEquals(ThemePreference.LIGHT, modified.theme)
        assertTrue(modified.dynamicColor)
        assertEquals(NorthMode.MAGNETIC_NORTH, modified.northMode)
        assertEquals(DistanceUnit.MILES, modified.distanceUnit)
        assertEquals(SpeedUnit.KNOTS, modified.speedUnit)
        assertEquals(AltitudeUnit.FEET, modified.altitudeUnit)
        assertEquals(CoordinateFormat.DDM, modified.coordinateFormat)
        assertEquals(TimeFormat.HOUR_24, modified.timeFormat)
        assertEquals(HapticStrength.OFF, modified.hapticStrength)
        assertFalse(modified.hapticsEnabled)
        assertTrue(modified.keepScreenOn)
        assertFalse(modified.keepScreenOnDuringTrip)
        assertEquals(40f, modified.tripMaxAccuracyMeters, 0.001f)
        assertEquals(HeadingSmoothing.HIGH, modified.headingSmoothing)
        assertEquals(VerticalMode.ALWAYS_VERTICAL, modified.verticalMode)
        assertEquals(5, modified.qiblaToleranceDegrees)
        assertFalse(modified.magneticInterferenceWarningEnabled)
        assertEquals(InterferenceSensitivity.HIGH, modified.interferenceSensitivity)
        assertFalse(modified.showSensorStatusCard)
        assertFalse(modified.showDeclinationCard)
        assertFalse(modified.showGpsCard)
        assertFalse(modified.showTripCard)
        assertFalse(modified.showQiblaMarker)
        assertFalse(modified.showSunMoonMarkers)
        assertTrue(modified.appLockEnabled)
        assertEquals(AppLockTimeout.MINUTES_5, modified.appLockTimeout)
        assertEquals(AppLockScope.PLACES_AND_SHARING, modified.appLockScope)
        assertEquals(ScreenshotProtection.SENSITIVE_ONLY, modified.screenshotProtection)
        assertTrue(modified.privacyModeEnabled)
        assertEquals(CoordinatePrecision.APPROX_1KM, modified.sharedCoordinatePrecision)
        assertFalse(modified.showShareLocationNotice)
        assertEquals(40f, modified.backtrackSpacingMeters, 0.001f)
        assertEquals(50f, modified.backtrackMinAccuracyMeters, 0.001f)
        assertEquals(BacktrackReturnMode.STRAIGHT_TO_START, modified.backtrackDefaultReturnMode)
        assertEquals(BacktrackAutoStop.HOURS_12, modified.backtrackAutoStop)
        assertFalse(modified.backtrackWaypointHapticsEnabled)
        assertFalse(modified.showBacktrackCard)
        assertTrue(modified.hasShownBacktrackWarning)
        assertEquals(MetalDetectorSensitivity.HIGH, modified.metalDetectorSensitivity)
        assertEquals(MetalDetectorMode.PINPOINT, modified.metalDetectorDefaultMode)
        assertEquals(MetalAudioStyle.PULSE, modified.metalDetectorAudioStyle)
        assertTrue(modified.metalDetectorSoundEnabled)
        assertFalse(modified.metalDetectorHapticsEnabled)
        assertEquals(30, modified.metalDetectorGraphWindowSeconds)
        assertEquals(SensorBias(1.5f, -2.5f, 0.5f, isCalibrated = true), modified.metalDetectorSensorBias)
        assertTrue(modified.hasShownMetalDetectorInfo)
        assertEquals(VibrationMode.MACHINE, modified.vibrationDefaultMode)
        assertEquals(VibrationUnit.MM_PER_SEC, modified.vibrationUnit)
        assertEquals(60, modified.vibrationGraphWindowSeconds)
        assertEquals(512, modified.vibrationFftWindowSize)
        assertEquals(1.25f, modified.vibrationTriggerThresholdMps2, 0.001f)
        assertEquals(VibrationAlertMode.SOUND, modified.vibrationAlertMode)
        assertFalse(modified.vibrationKeepScreenOn)
        assertEquals(6.2f, modified.skyMagnitudeLimit, 0.001f)
        assertEquals(SkyLabelDensity.DETAILED, modified.skyLabelDensity)
        assertEquals(SkyNamesLanguage.BOTH, modified.skyNamesLanguage)
        assertFalse(modified.skyShowConstellationLines)
        assertFalse(modified.skyShowConstellationLabels)
        assertFalse(modified.skyShowStarLabels)
        assertFalse(modified.skyShowPlanets)
        assertFalse(modified.skyShowSunMoon)
        assertFalse(modified.skyShowDsos)
        assertFalse(modified.skyShowMeteorShowers)
        assertFalse(modified.skyShowHorizon)
        assertTrue(modified.skyShowEquator)
        assertFalse(modified.skyShowEcliptic)
        assertTrue(modified.skyShowRaDecGrid)
        assertTrue(modified.skyShowAltAzGrid)
        assertFalse(modified.skyShowMilkyWay)
        assertTrue(modified.skyNightVisionRed)
        assertFalse(modified.skySensorModeDefault)
        assertEquals(HeadingSmoothing.LOW, modified.skySensorSmoothing)
        assertEquals(90f, modified.skyDefaultFovDeg, 0.001f)
        assertEquals(SkyTimelapseSpeed.X3600, modified.skyTimelapseSpeed)
        assertEquals(setOf("dso_M31"), modified.skyFavorites)

        repo.resetToDefaults()
        assertEquals(AppSettings(), repo.settingsFlow.first())
    }

    @Test
    fun `eraseAllAppData resets settings, waypoints, and onboarding`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val waypointRepo = InMemoryWaypointRepository()
        val backtrackRepo = InMemoryBacktrackRepository()
        val viewModel = CompassViewModel(
            settingsRepository = repo,
            waypointRepository = waypointRepo,
            backtrackRepository = backtrackRepo,
        )

        viewModel.completeOnboarding()
        viewModel.setAppLockEnabled(true)
        viewModel.setScreenshotProtection(ScreenshotProtection.ENTIRE_APP)
        viewModel.toggleBearingLock(90f)
        waypointRepo.addWaypoint("Camp", 37.77, -122.42, 10.0, "Near river")
        val pathPoints = listOf(
            BacktrackPoint(37.77, -122.42, 5f, 1_000L),
            BacktrackPoint(37.78, -122.42, 5f, 2_000L),
        )
        backtrackRepo.savePath("Trail", 1_000L, 1_000L, 100.0, pathPoints)
        viewModel.startBacktrackGuide(pathPoints, "Trail")
        advanceUntilIdle()

        viewModel.eraseAllAppData()
        advanceUntilIdle()

        assertEquals(AppSettings(), repo.settingsFlow.first())
        assertFalse(repo.onboardingCompletedFlow.first())
        assertEquals(null, viewModel.lockedBearingDegrees.value)
        assertEquals(null, viewModel.backtrackGuideState.value)
        assertEquals(CompassTab.COMPASS, viewModel.selectedTab.value)
        assertFalse(viewModel.isAppLocked.value)
        assertEquals(
            com.compass.app.data.BacktrackLoadState.Ready(emptyList()),
            backtrackRepo.pathsState.value,
        )
    }

    @Test
    fun `viewModel throttles widget heading saves to at most once every 10 seconds`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val viewModel = CompassViewModel(settingsRepository = repo)

        viewModel.onHeadingObserved(45f, nowMs = 1_000L)
        viewModel.onHeadingObserved(50f, nowMs = 5_000L)
        viewModel.onHeadingObserved(55f, nowMs = 10_999L)
        viewModel.onHeadingObserved(60f, nowMs = 11_000L)
        advanceUntilIdle()

        assertEquals(2, repo.headingSaveCount.size)
        assertEquals(45f to 1_000L, repo.headingSaveCount[0])
        assertEquals(60f to 11_000L, repo.headingSaveCount[1])
    }

    @Test
    fun `shortcut launch modes route to expected tab and qibla state`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val viewModel = CompassViewModel(settingsRepository = repo)

        viewModel.applyShortcutLaunchMode(CompassViewModel.LAUNCH_MODE_LEVEL)
        assertEquals(CompassTab.LEVEL, viewModel.selectedTab.value)

        viewModel.applyShortcutLaunchMode(CompassViewModel.LAUNCH_MODE_QIBLA)
        assertEquals(CompassTab.COMPASS, viewModel.selectedTab.value)
        assertTrue(viewModel.isQiblaEnabled.value)

        viewModel.applyShortcutLaunchMode(CompassViewModel.LAUNCH_MODE_COMPASS)
        assertEquals(CompassTab.COMPASS, viewModel.selectedTab.value)
    }

    @Test
    fun `completeOnboarding marks onboarding completed in repository`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val viewModel = CompassViewModel(settingsRepository = repo)

        assertFalse(repo.onboardingCompletedFlow.first())
        viewModel.completeOnboarding()
        advanceUntilIdle()
        assertTrue(repo.onboardingCompletedFlow.first())
    }

    @Test
    fun `bearing lock toggles and clears cleanly`() = runTest(testDispatcher) {
        val viewModel = CompassViewModel(settingsRepository = FakeSettingsRepository())

        assertEquals(null, viewModel.lockedBearingDegrees.value)
        viewModel.toggleBearingLock(365f)
        assertEquals(5f, viewModel.lockedBearingDegrees.value!!, 0.001f)

        viewModel.toggleBearingLock(90f)
        assertEquals(null, viewModel.lockedBearingDegrees.value)
    }

    @Test
    fun `selecting a target switches to Compass tab and deleting it clears target`() = runTest(testDispatcher) {
        val waypointRepo = InMemoryWaypointRepository()
        val viewModel = CompassViewModel(
            settingsRepository = FakeSettingsRepository(),
            waypointRepository = waypointRepo,
        )

        val added = waypointRepo.addWaypoint("Camp", 37.77, -122.42, 10.0, "")
        viewModel.selectTab(CompassTab.PLACES)
        assertEquals(CompassTab.PLACES, viewModel.selectedTab.value)

        viewModel.selectTargetWaypoint(added.id)
        advanceUntilIdle()
        assertEquals(CompassTab.COMPASS, viewModel.selectedTab.value)
        assertEquals(added.id, viewModel.selectedTargetId.value)

        viewModel.deleteWaypoint(added.id)
        advanceUntilIdle()
        assertEquals(null, viewModel.selectedTargetId.value)
    }

    @Test
    fun `sky viewModel toggles favorites and clamps magnitude and fov`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val viewModel = CompassViewModel(settingsRepository = repo)

        viewModel.setSkyMagnitudeLimit(9.0f)
        viewModel.setSkyDefaultFovDeg(5f)
        viewModel.toggleSkyFavorite("star_1")
        viewModel.toggleSkyFavorite("planet_jupiter")
        advanceUntilIdle()

        var settings = repo.settingsFlow.first()
        assertEquals(6.5f, settings.skyMagnitudeLimit, 0.001f)
        assertEquals(10f, settings.skyDefaultFovDeg, 0.001f)
        assertEquals(setOf("star_1", "planet_jupiter"), settings.skyFavorites)

        viewModel.toggleSkyFavorite("star_1")
        advanceUntilIdle()
        settings = repo.settingsFlow.first()
        assertEquals(setOf("planet_jupiter"), settings.skyFavorites)
    }
}
