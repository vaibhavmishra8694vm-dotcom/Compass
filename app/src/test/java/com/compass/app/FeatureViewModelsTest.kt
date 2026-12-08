package com.compass.app

import com.compass.app.data.AltitudeUnit
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.BacktrackRepository
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.DistanceUnit
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.LastKnownHeading
import com.compass.app.data.NorthMode
import com.compass.app.data.SaveBacktrackPathResult
import com.compass.app.data.SettingsRepository
import com.compass.app.data.ThemePreference
import com.compass.app.data.VerticalMode
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointRepository
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.backtrack.BacktrackStateHolder
import com.compass.app.ui.compass.CompassStateHolder
import com.compass.app.ui.compass.CompassTab
import com.compass.app.ui.metal.MetalDetectorStateHolder
import com.compass.app.ui.places.PlacesStateHolder
import com.compass.app.ui.settings.SettingsStateHolder
import com.compass.app.ui.trip.TripStateHolder
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.SensorBias
import com.compass.app.utils.VastuZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for the extracted feature state holders introduced during the ViewModel split.
 */
class FeatureViewModelsTest {

    @Test
    fun tripStateHolder_recordsDistanceAndHandlesPauseResumeReset() {
        val holder = TripStateHolder()
        assertFalse(holder.tripState.value.isRunning)
        assertEquals(0.0, holder.tripState.value.distanceMeters, 1e-6)

        holder.startTrip(nowMs = 1_000L)
        assertTrue(holder.tripState.value.isRunning)

        // Feed two accurate GPS fixes ~111 m apart northward
        holder.onLocationUpdate(
            LocationStatus.Granted(
                latitude = 28.6000,
                longitude = 77.2000,
                altitudeMeters = 215.0,
                accuracyMeters = 6f,
                speedMetersPerSecond = 2.0f,
                timestampMillis = 2_000L,
            ),
            maxAccuracyMeters = 25f,
        )
        holder.onLocationUpdate(
            LocationStatus.Granted(
                latitude = 28.6010,
                longitude = 77.2000,
                altitudeMeters = 215.0,
                accuracyMeters = 6f,
                speedMetersPerSecond = 2.5f,
                timestampMillis = 52_000L,
            ),
            maxAccuracyMeters = 25f,
        )

        assertTrue(holder.tripState.value.distanceMeters > 100.0)
        assertTrue(holder.tripState.value.maxSpeedMps >= 2.0f)

        holder.pauseTrip(nowMs = 60_000L)
        assertFalse(holder.tripState.value.isRunning)
        assertTrue(holder.tripState.value.accumulatedElapsedMs > 0L)

        holder.resetTrip()
        assertFalse(holder.tripState.value.isRunning)
        assertEquals(0.0, holder.tripState.value.distanceMeters, 1e-6)
        assertEquals(0L, holder.tripState.value.accumulatedElapsedMs)
    }

    @Test
    fun placesStateHolder_addsRenamesTargetsAndDeletesWaypoints() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = FakeWaypointRepository()
            val holder = PlacesStateHolder(repo, scope)

            holder.addWaypoint(
                name = "  Base Camp  ",
                latitude = 37.7749,
                longitude = -122.4194,
                altitude = 20.0,
                note = "Trailhead",
            )

            val ready = holder.waypointsState.value as WaypointsLoadState.Ready
            assertEquals(1, ready.waypoints.size)
            val wp = ready.waypoints.first()
            assertEquals("Base Camp", wp.name)

            holder.selectTargetWaypoint(wp.id)
            assertEquals(wp.id, holder.selectedTargetId.value)

            holder.renameWaypoint(wp.id, "Summit Camp")
            val renamed = (holder.waypointsState.value as WaypointsLoadState.Ready).waypoints.first()
            assertEquals("Summit Camp", renamed.name)

            // Deleting selected waypoint must automatically clear selection
            holder.deleteWaypoint(wp.id)
            assertNull(holder.selectedTargetId.value)
            assertTrue((holder.waypointsState.value as WaypointsLoadState.Ready).waypoints.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun placesStateHolder_rejectsInvalidCoordinatesAndBlankNames() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = FakeWaypointRepository()
            val holder = PlacesStateHolder(repo, scope)

            holder.addWaypoint("   ", 28.6, 77.2, null, "")
            holder.addWaypoint("Bad Lat", 120.0, 77.2, null, "")
            holder.addWaypoint("NaN Lon", 28.6, Double.NaN, null, "")

            val ready = holder.waypointsState.value as WaypointsLoadState.Ready
            assertTrue(ready.waypoints.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun backtrackStateHolder_guidesThroughBreadcrumbsAndSwitchesReturnModes() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = FakeBacktrackRepository()
            val holder = BacktrackStateHolder(
                backtrackRepository = repo,
                defaultReturnModeProvider = { BacktrackReturnMode.SAME_PATH },
                scope = scope,
            )

            val points = listOf(
                BacktrackPoint(latitude = 28.6000, longitude = 77.2000, timestampMillis = 1_000L, accuracyMeters = 5f),
                BacktrackPoint(latitude = 28.6005, longitude = 77.2000, timestampMillis = 20_000L, accuracyMeters = 5f),
                BacktrackPoint(latitude = 28.6010, longitude = 77.2000, timestampMillis = 40_000L, accuracyMeters = 5f),
            )

            holder.startBacktrackGuide(points = points, pathName = "Morning Loop", sourceId = "p1")
            val initial = holder.backtrackGuideState.value
            assertNotNull(initial)
            assertEquals(BacktrackReturnMode.SAME_PATH, initial?.returnMode)
            assertEquals("Morning Loop", initial?.name)

            // Switch to straight-line return mode targeting start point (index 0)
            holder.setBacktrackReturnMode(BacktrackReturnMode.STRAIGHT_TO_START)
            assertEquals(BacktrackReturnMode.STRAIGHT_TO_START, holder.backtrackGuideState.value?.returnMode)
            assertEquals(0, holder.backtrackGuideState.value?.currentTargetIndex)

            // Arrive at start point -> triggers arrival event counter
            holder.onLocationUpdate(
                LocationStatus.Granted(
                    latitude = 28.6000,
                    longitude = 77.2000,
                    altitudeMeters = 200.0,
                    accuracyMeters = 5f,
                    timestampMillis = 60_000L,
                ),
            )
            val arrived = holder.backtrackGuideState.value
            assertTrue(arrived?.guidance?.hasArrived == true)
            assertEquals(1, arrived?.arrivedEventCount)

            holder.stopBacktrackGuide()
            assertNull(holder.backtrackGuideState.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun compassStateHolder_handlesShortcutsBearingLockVastuAndCalibrationPrompt() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val settingsRepo = FakeSettingsRepository()
            val holder = CompassStateHolder(
                settingsRepository = settingsRepo,
                settingsProvider = { settingsRepo.currentSettings },
                scope = scope,
            )

            // App shortcut handling
            holder.applyShortcutLaunchMode(CompassStateHolder.LAUNCH_MODE_QIBLA)
            assertEquals(CompassTab.COMPASS, holder.selectedTab.value)
            assertTrue(holder.isQiblaEnabled.value)

            holder.applyShortcutLaunchMode(CompassStateHolder.LAUNCH_MODE_LEVEL)
            assertEquals(CompassTab.LEVEL, holder.selectedTab.value)

            // Bearing lock & normalization
            holder.toggleBearingLock(405f)
            assertEquals(45f, holder.lockedBearingDegrees.value ?: -1f, 1e-3f)
            holder.toggleBearingLock(90f)
            assertNull(holder.lockedBearingDegrees.value)

            // Vastu plot mark
            holder.markPlotDirection(45f)
            val mark = holder.markedPlotDirection.value
            assertNotNull(mark)
            assertEquals(45, mark?.headingDegrees)
            assertEquals(VastuZone.NORTHEAST, mark?.zone)
            holder.clearPlotDirection()
            assertNull(holder.markedPlotDirection.value)

            // Calibration prompt opens after sustained LOW accuracy and auto-dismisses on HIGH
            holder.onSensorAccuracyObserved(SensorAccuracy.LOW, nowMs = 1_000L)
            assertFalse(holder.showCalibrationPrompt.value)
            holder.onSensorAccuracyObserved(SensorAccuracy.LOW, nowMs = 4_500L)
            assertTrue(holder.showCalibrationPrompt.value)
            holder.onSensorAccuracyObserved(SensorAccuracy.HIGH, nowMs = 5_000L)
            assertFalse(holder.showCalibrationPrompt.value)
            assertEquals(1, holder.calibratedConfirmationCount.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun settingsAndMetalDetectorStateHolders_persistPreferencesAndBias() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val settingsRepo = FakeSettingsRepository()
            val settingsHolder = SettingsStateHolder(settingsRepo, scope)
            val metalHolder = MetalDetectorStateHolder(settingsRepo, scope)

            settingsHolder.setTheme(ThemePreference.DARK)
            settingsHolder.setNorthMode(NorthMode.MAGNETIC_NORTH)
            settingsHolder.setDistanceUnit(DistanceUnit.MILES)
            assertEquals(ThemePreference.DARK, settingsRepo.currentSettings.theme)
            assertEquals(NorthMode.MAGNETIC_NORTH, settingsRepo.currentSettings.northMode)
            assertEquals(DistanceUnit.MILES, settingsRepo.currentSettings.distanceUnit)

            metalHolder.setSensitivity(MetalDetectorSensitivity.HIGH)
            metalHolder.setDefaultMode(MetalDetectorMode.PINPOINT)
            metalHolder.setAudioStyle(MetalAudioStyle.PULSE)
            val bias = SensorBias(xUt = 12.5f, yUt = -4.2f, zUt = 8.1f, isCalibrated = true)
            metalHolder.saveSensorBias(bias)
            assertEquals(MetalDetectorSensitivity.HIGH, settingsRepo.currentSettings.metalDetectorSensitivity)
            assertEquals(MetalDetectorMode.PINPOINT, settingsRepo.currentSettings.metalDetectorDefaultMode)
            assertEquals(MetalAudioStyle.PULSE, settingsRepo.currentSettings.metalDetectorAudioStyle)
            assertEquals(bias, settingsRepo.currentSettings.metalDetectorSensorBias)

            metalHolder.clearSensorBias()
            assertFalse(settingsRepo.currentSettings.metalDetectorSensorBias.isCalibrated)

            settingsHolder.resetSettingsToDefaults()
            assertEquals(AppSettings(), settingsRepo.currentSettings)
        } finally {
            scope.cancel()
        }
    }

    private class FakeWaypointRepository : WaypointRepository {
        private val _state = MutableStateFlow<WaypointsLoadState>(WaypointsLoadState.Ready(emptyList()))
        override val waypointsState: StateFlow<WaypointsLoadState> = _state.asStateFlow()
        private var nextId = 1

        override suspend fun addWaypoint(
            name: String,
            latitude: Double,
            longitude: Double,
            altitude: Double?,
            note: String,
        ): Waypoint {
            val wp = Waypoint(
                id = "wp_${nextId++}",
                name = name,
                latitude = latitude,
                longitude = longitude,
                altitude = altitude,
                note = note,
                createdAt = 1_000L,
            )
            val current = (_state.value as? WaypointsLoadState.Ready)?.waypoints.orEmpty()
            _state.value = WaypointsLoadState.Ready(listOf(wp) + current)
            return wp
        }

        override suspend fun renameWaypoint(id: String, newName: String) {
            val current = (_state.value as? WaypointsLoadState.Ready)?.waypoints.orEmpty()
            _state.value = WaypointsLoadState.Ready(current.map { if (it.id == id) it.copy(name = newName) else it })
        }

        override suspend fun deleteWaypoint(id: String) {
            val current = (_state.value as? WaypointsLoadState.Ready)?.waypoints.orEmpty()
            _state.value = WaypointsLoadState.Ready(current.filterNot { it.id == id })
        }

        override suspend fun resetSavedPlaces() {
            _state.value = WaypointsLoadState.Ready(emptyList())
        }
    }

    private class FakeBacktrackRepository : BacktrackRepository {
        private val _state = MutableStateFlow<BacktrackLoadState>(BacktrackLoadState.Ready(emptyList()))
        override val pathsState: StateFlow<BacktrackLoadState> = _state.asStateFlow()
        private var nextId = 1

        override suspend fun savePath(
            name: String,
            createdAtMillis: Long,
            durationMillis: Long,
            distanceMeters: Double,
            points: List<BacktrackPoint>,
            replaceOldestIfFull: Boolean,
        ): SaveBacktrackPathResult {
            val path = BacktrackPath(
                id = "path_${nextId++}",
                name = name,
                createdAtMillis = createdAtMillis,
                durationMillis = durationMillis,
                distanceMeters = distanceMeters,
                points = points,
            )
            val current = (_state.value as? BacktrackLoadState.Ready)?.paths.orEmpty()
            _state.value = BacktrackLoadState.Ready(listOf(path) + current)
            return SaveBacktrackPathResult.Success(path)
        }

        override suspend fun deletePath(id: String) {
            val current = (_state.value as? BacktrackLoadState.Ready)?.paths.orEmpty()
            _state.value = BacktrackLoadState.Ready(current.filterNot { it.id == id })
        }

        override suspend fun deleteAllPaths() {
            _state.value = BacktrackLoadState.Ready(emptyList())
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val _settings = MutableStateFlow(AppSettings())
        override val settingsFlow: Flow<AppSettings> = _settings
        val currentSettings: AppSettings get() = _settings.value

        private val _lastHeading = MutableStateFlow(LastKnownHeading())
        override val lastHeadingFlow: Flow<LastKnownHeading> = _lastHeading

        private val _onboarding = MutableStateFlow(true)
        override val onboardingCompletedFlow: Flow<Boolean> = _onboarding

        override suspend fun setTheme(theme: ThemePreference) = _settings.update { it.copy(theme = theme) }
        override suspend fun setDynamicColor(enabled: Boolean) = _settings.update { it.copy(dynamicColor = enabled) }
        override suspend fun setNorthMode(northMode: NorthMode) = _settings.update { it.copy(northMode = northMode) }
        override suspend fun setDistanceUnit(unit: DistanceUnit) = _settings.update { it.copy(distanceUnit = unit) }
        override suspend fun setAltitudeUnit(unit: AltitudeUnit) = _settings.update { it.copy(altitudeUnit = unit) }
        override suspend fun setCoordinateFormat(format: CoordinateFormat) = _settings.update { it.copy(coordinateFormat = format) }
        override suspend fun setHapticsEnabled(enabled: Boolean) = _settings.update { it.copy(hapticsEnabled = enabled) }
        override suspend fun setKeepScreenOn(enabled: Boolean) = _settings.update { it.copy(keepScreenOn = enabled) }
        override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) = _settings.update { it.copy(headingSmoothing = smoothing) }
        override suspend fun setVerticalMode(mode: VerticalMode) = _settings.update { it.copy(verticalMode = mode) }
        override suspend fun setAppLockEnabled(enabled: Boolean) = _settings.update { it.copy(appLockEnabled = enabled) }
        override suspend fun setHideInRecents(enabled: Boolean) = Unit
        override suspend fun setShowShareLocationNotice(enabled: Boolean) = _settings.update { it.copy(showShareLocationNotice = enabled) }
        override suspend fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) =
            _settings.update { it.copy(metalDetectorSensitivity = sensitivity) }
        override suspend fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) =
            _settings.update { it.copy(metalDetectorDefaultMode = mode) }
        override suspend fun setMetalDetectorAudioStyle(style: MetalAudioStyle) =
            _settings.update { it.copy(metalDetectorAudioStyle = style) }
        override suspend fun saveMetalDetectorSensorBias(bias: SensorBias) =
            _settings.update { it.copy(metalDetectorSensorBias = bias) }
        override suspend fun clearMetalDetectorSensorBias() =
            _settings.update { it.copy(metalDetectorSensorBias = SensorBias()) }
        override suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long) {
            _lastHeading.value = LastKnownHeading(headingDegrees, timestampMillis)
        }
        override suspend fun setOnboardingCompleted(completed: Boolean) {
            _onboarding.value = completed
        }
        override suspend fun resetToDefaults() {
            _settings.value = AppSettings()
        }
    }
}
