package com.example

import com.example.data.AltitudeUnit
import com.example.data.AppSettings
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import com.example.data.HeadingSmoothing
import com.example.data.LastKnownHeading
import com.example.data.NorthMode
import com.example.data.SettingsRepository
import com.example.data.ThemePreference
import com.example.data.VerticalMode
import com.example.ui.CompassTab
import com.example.ui.CompassViewModel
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

    override suspend fun setAltitudeUnit(unit: AltitudeUnit) {
        _settings.value = _settings.value.copy(altitudeUnit = unit)
    }

    override suspend fun setCoordinateFormat(format: CoordinateFormat) {
        _settings.value = _settings.value.copy(coordinateFormat = format)
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(hapticsEnabled = enabled)
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        _settings.value = _settings.value.copy(keepScreenOn = enabled)
    }

    override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        _settings.value = _settings.value.copy(headingSmoothing = smoothing)
    }

    override suspend fun setVerticalMode(mode: VerticalMode) {
        _settings.value = _settings.value.copy(verticalMode = mode)
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(appLockEnabled = enabled)
    }

    override suspend fun setHideInRecents(enabled: Boolean) {
        _settings.value = _settings.value.copy(hideInRecents = enabled)
    }

    override suspend fun setShowShareLocationNotice(enabled: Boolean) {
        _settings.value = _settings.value.copy(showShareLocationNotice = enabled)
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
        assertEquals(AltitudeUnit.METERS, defaults.altitudeUnit)
        assertEquals(CoordinateFormat.DECIMAL, defaults.coordinateFormat)
        assertTrue(defaults.hapticsEnabled)
        assertFalse(defaults.keepScreenOn)
        assertEquals(HeadingSmoothing.MEDIUM, defaults.headingSmoothing)
        assertEquals(VerticalMode.AUTO, defaults.verticalMode)
        assertFalse(defaults.appLockEnabled)
        assertFalse(defaults.hideInRecents)
        assertTrue(defaults.showShareLocationNotice)
    }

    @Test
    fun `resetToDefaults restores all modified fields back to default values`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()

        repo.setTheme(ThemePreference.LIGHT)
        repo.setDynamicColor(true)
        repo.setNorthMode(NorthMode.MAGNETIC_NORTH)
        repo.setDistanceUnit(DistanceUnit.MILES)
        repo.setAltitudeUnit(AltitudeUnit.FEET)
        repo.setCoordinateFormat(CoordinateFormat.DMS)
        repo.setHapticsEnabled(false)
        repo.setKeepScreenOn(true)
        repo.setHeadingSmoothing(HeadingSmoothing.HIGH)
        repo.setVerticalMode(VerticalMode.ALWAYS_VERTICAL)
        repo.setAppLockEnabled(true)
        repo.setHideInRecents(true)
        repo.setShowShareLocationNotice(false)

        val modified = repo.settingsFlow.first()
        assertEquals(ThemePreference.LIGHT, modified.theme)
        assertTrue(modified.dynamicColor)
        assertEquals(NorthMode.MAGNETIC_NORTH, modified.northMode)
        assertEquals(DistanceUnit.MILES, modified.distanceUnit)
        assertEquals(AltitudeUnit.FEET, modified.altitudeUnit)
        assertEquals(CoordinateFormat.DMS, modified.coordinateFormat)
        assertFalse(modified.hapticsEnabled)
        assertTrue(modified.keepScreenOn)
        assertEquals(HeadingSmoothing.HIGH, modified.headingSmoothing)
        assertEquals(VerticalMode.ALWAYS_VERTICAL, modified.verticalMode)
        assertTrue(modified.appLockEnabled)
        assertTrue(modified.hideInRecents)
        assertFalse(modified.showShareLocationNotice)

        repo.resetToDefaults()
        assertEquals(AppSettings(), repo.settingsFlow.first())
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
        val waypointRepo = com.example.data.InMemoryWaypointRepository()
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
}
