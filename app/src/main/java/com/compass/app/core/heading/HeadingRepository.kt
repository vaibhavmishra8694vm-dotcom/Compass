package com.compass.app.core.heading

import android.content.Context
import androidx.compose.runtime.Immutable
import com.compass.app.core.location.LocationRepository
import com.compass.app.core.time.SystemTimeProvider
import com.compass.app.core.time.TimeProvider
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.NorthMode
import com.compass.app.data.SettingsRepository
import com.compass.app.data.VerticalMode
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.CompassHeadingMonitor
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.HeadingDiagnosticsSnapshot
import com.compass.app.sensors.PhonePosture
import com.compass.app.sensors.applyArOffsetToCompassIfOptedIn
import com.compass.app.utils.DeclinationUtils
import com.compass.app.utils.DeclinationUtils.ExpectedGeomagneticField
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SkyQuaternion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

interface HeadingLease : AutoCloseable {
    override fun close()
}

@Immutable
data class SharedHeadingState(
    val sensorStatus: CompassSensorStatus = CompassSensorStatus.WaitingForSensor,
    val detectedPosture: PhonePosture = PhonePosture.FLAT,
    val magneticHeadingDegrees: Float? = null,
    val displayHeadingDegrees: Float? = null,
    val declinationDegrees: Float? = null,
    val isTrueNorthActive: Boolean = false,
    val northMode: NorthMode = NorthMode.MAGNETIC_NORTH,
)

private val EMPTY_DIAGNOSTICS_FLOW = MutableStateFlow(HeadingDiagnosticsSnapshot()).asStateFlow()
private val EMPTY_DISMISSED_FLOW = MutableStateFlow(0L).asStateFlow()

/**
 * Single reference-counted heading pipeline shared across Dial, Tape, AR, Sky Map,
 * Qibla, Vastu, Dishashool, and calibration status indicators. Hardware sensors stay
 * active only while at least one consumer holds a [HeadingLease].
 */
interface HeadingRepository {
    val headingState: StateFlow<SharedHeadingState>
    val diagnosticsState: StateFlow<HeadingDiagnosticsSnapshot>
        get() = EMPTY_DIAGNOSTICS_FLOW
    val headingWarningDismissedUntilMs: StateFlow<Long>
        get() = EMPTY_DISMISSED_FLOW
    val activeConsumerCount: StateFlow<Int>
    fun acquire(): HeadingLease
    fun dismissHeadingWarningBanner() {}
    fun notifyCalibrationCompleted() {}
}

/**
 * Pure JVM reference-counting + heading projection core used by [AndroidHeadingRepository]
 * and directly testable without Android hardware.
 */
class CoreHeadingCoordinator(
    private val nowMsProvider: () -> Long = System::currentTimeMillis,
    private val onSensorActiveChanged: (Boolean) -> Unit = {},
) : HeadingRepository {

    private val lock = Any()
    private val leases = mutableSetOf<LeaseToken>()

    private val _headingState = MutableStateFlow(SharedHeadingState())
    override val headingState: StateFlow<SharedHeadingState> = _headingState.asStateFlow()

    private val _diagnosticsState = MutableStateFlow(HeadingDiagnosticsSnapshot())
    override val diagnosticsState: StateFlow<HeadingDiagnosticsSnapshot> = _diagnosticsState.asStateFlow()

    private val _headingWarningDismissedUntilMs = MutableStateFlow(0L)
    override val headingWarningDismissedUntilMs: StateFlow<Long> = _headingWarningDismissedUntilMs.asStateFlow()

    private val _activeConsumerCount = MutableStateFlow(0)
    override val activeConsumerCount: StateFlow<Int> = _activeConsumerCount.asStateFlow()

    @Volatile
    private var lastRawSensorStatus: CompassSensorStatus = CompassSensorStatus.WaitingForSensor

    @Volatile
    private var lastRawDiagnostics: HeadingDiagnosticsSnapshot = HeadingDiagnosticsSnapshot()

    @Volatile
    private var northMode: NorthMode = NorthMode.MAGNETIC_NORTH

    @Volatile
    private var declinationDegrees: Float? = null

    @Volatile
    private var latestPosture: PhonePosture = PhonePosture.FLAT

    @Volatile
    private var arAlignment: ArAlignmentRecord = ArAlignmentRecord()

    override fun acquire(): HeadingLease {
        val token = LeaseToken()
        synchronized(lock) {
            val wasEmpty = leases.isEmpty()
            leases.add(token)
            _activeConsumerCount.value = leases.size
            if (wasEmpty) onSensorActiveChanged(true)
        }
        return token
    }

    private fun release(token: LeaseToken) {
        synchronized(lock) {
            if (leases.remove(token)) {
                _activeConsumerCount.value = leases.size
                if (leases.isEmpty()) onSensorActiveChanged(false)
            }
        }
    }

    fun updateNorthMode(mode: NorthMode) {
        northMode = mode
        recomputeDisplayHeading()
    }

    fun updateDeclination(declination: Float?) {
        declinationDegrees = declination?.takeIf { it.isFinite() }
        recomputeDisplayHeading()
    }

    fun updatePosture(posture: PhonePosture) {
        latestPosture = posture
        recomputeDisplayHeading()
    }

    fun updateArAlignment(record: ArAlignmentRecord) {
        arAlignment = record
        recomputeDisplayHeading()
    }

    fun updateDiagnostics(rawSnapshot: HeadingDiagnosticsSnapshot) {
        lastRawDiagnostics = rawSnapshot
        publishEnrichedDiagnostics()
    }

    override fun dismissHeadingWarningBanner() {
        _headingWarningDismissedUntilMs.value =
            nowMsProvider() + CalibrationHygieneConstants.DISTURBANCE_BANNER_DISMISS_MS
        publishEnrichedDiagnostics()
    }

    override fun notifyCalibrationCompleted() {
        _headingWarningDismissedUntilMs.value = 0L
        publishEnrichedDiagnostics()
    }

    fun publishSensorStatus(status: CompassSensorStatus) {
        lastRawSensorStatus = status
        applyOffsetAndPublish()
    }

    private fun applyOffsetAndPublish() {
        val nowMs = nowMsProvider()
        val arOffset = applyArOffsetToCompassIfOptedIn(arAlignment, nowMs)
        val status = when (val raw = lastRawSensorStatus) {
            is CompassSensorStatus.Active -> if (abs(arOffset) > 0.01f) {
                val rotQuat = raw.uprightWorldQuaternion?.let { q ->
                    SkyQuaternion.fromYawClockwiseDeg(arOffset.toDouble()) * q
                }
                raw.copy(
                    headingDegrees = DirectionUtils.normalizeAngle(raw.headingDegrees + arOffset),
                    uprightHeadingDegrees = DirectionUtils.normalizeAngle(raw.uprightHeadingDegrees + arOffset),
                    flatHeadingDegrees = DirectionUtils.normalizeAngle(raw.flatHeadingDegrees + arOffset),
                    uprightWorldQuaternion = rotQuat,
                )
            } else {
                raw
            }
            else -> raw
        }

        val magHeading = (status as? CompassSensorStatus.Active)?.headingDegrees
        val dec = declinationDegrees
        val trueActive = northMode == NorthMode.TRUE_NORTH && dec != null
        val display = if (magHeading != null) {
            if (trueActive && dec != null) {
                DirectionUtils.normalizeAngle(magHeading + dec)
            } else {
                magHeading
            }
        } else {
            null
        }
        _headingState.value = SharedHeadingState(
            sensorStatus = status,
            detectedPosture = latestPosture,
            magneticHeadingDegrees = magHeading,
            displayHeadingDegrees = display,
            declinationDegrees = dec,
            isTrueNorthActive = trueActive,
            northMode = northMode,
        )
        publishEnrichedDiagnostics()
    }

    private fun publishEnrichedDiagnostics() {
        val nowMs = nowMsProvider()
        val dec = declinationDegrees
        val trueActive = northMode == NorthMode.TRUE_NORTH && dec != null
        val arOffset = applyArOffsetToCompassIfOptedIn(arAlignment, nowMs)
        val raw = lastRawDiagnostics
        val smoothedMag = raw.smoothedMagneticHeadingDeg
        val displayed = smoothedMag?.let { mag ->
            DirectionUtils.normalizeAngle(mag + (if (trueActive && dec != null) dec else 0f) + arOffset)
        }
        val fovMargin = 1.5f
        val budget = raw.headingUncertaintyDeg.toFloat() + fovMargin
        val dismissedRemaining = (_headingWarningDismissedUntilMs.value - nowMs).coerceAtLeast(0L)
        _diagnosticsState.value = raw.copy(
            declinationAppliedDeg = if (trueActive) dec else null,
            arOffsetAppliedDeg = arOffset,
            displayedHeadingDeg = displayed,
            arTotalErrorBudgetDeg = budget,
            bannerDismissedRemainingMs = dismissedRemaining,
        )
    }

    private fun recomputeDisplayHeading() {
        applyOffsetAndPublish()
    }

    private inner class LeaseToken : HeadingLease {
        @Volatile
        private var closed = false
        override fun close() {
            if (!closed) {
                closed = true
                release(this)
            }
        }
    }
}

/**
 * Android hardware-backed singleton [HeadingRepository] backed by a single shared
 * [CompassHeadingMonitor] instance. Starts collecting hardware orientation sensors when
 * the first consumer acquires a [HeadingLease] and stops immediately when the last
 * consumer releases, ensuring zero duplicated sensor registrations across the app.
 */
class AndroidHeadingRepository(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
    private val timeProvider: TimeProvider = SystemTimeProvider(),
) : HeadingRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val monitor = CompassHeadingMonitor(appContext)

    private val stillAlphaFlow = MutableStateFlow(HeadingSmoothing.MEDIUM.stillAlpha)
    private val verticalModeFlow = MutableStateFlow(VerticalMode.AUTO)
    private val interferenceWarningFlow = MutableStateFlow(true)
    private val interferenceSensitivityFlow = MutableStateFlow(InterferenceSensitivity.NORMAL)
    private val compassCalibrationFlow = MutableStateFlow(CompassCalibrationRecord())
    private val useCompassBiasFlow = MutableStateFlow(false)
    private val expectedFieldFlow = MutableStateFlow<ExpectedGeomagneticField?>(null)
    private val calibrationResetSignalFlow = MutableStateFlow(0)

    private var lastFieldLat: Double? = null
    private var lastFieldLon: Double? = null
    private var lastFieldAltM: Double? = null
    private var lastFieldTimeMs: Long = 0L

    private var sensorCollectionJob: Job? = null
    private var postureCollectionJob: Job? = null

    private val coordinator = CoreHeadingCoordinator(
        nowMsProvider = timeProvider::nowMillis,
        onSensorActiveChanged = ::setSensorsRunning,
    )

    override val headingState: StateFlow<SharedHeadingState> = coordinator.headingState
    override val diagnosticsState: StateFlow<HeadingDiagnosticsSnapshot> = coordinator.diagnosticsState
    override val headingWarningDismissedUntilMs: StateFlow<Long> = coordinator.headingWarningDismissedUntilMs
    override val activeConsumerCount: StateFlow<Int> = coordinator.activeConsumerCount

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { s ->
                stillAlphaFlow.value = s.headingSmoothing.stillAlpha
                verticalModeFlow.value = s.verticalMode
                interferenceWarningFlow.value = s.magneticInterferenceWarningEnabled
                interferenceSensitivityFlow.value = s.interferenceSensitivity
                // Strictly use dedicated compass calibration — NEVER metalDetectorSensorBias
                compassCalibrationFlow.value = s.compassCalibration
                useCompassBiasFlow.value = s.useCompassMagnetometerBias
                coordinator.updateArAlignment(s.arAlignment)
                coordinator.updateNorthMode(s.northMode)
            }
        }
        scope.launch {
            locationRepository.activeLocation.collect { loc ->
                if (loc != null) {
                    val now = timeProvider.nowMillis()
                    val alt = loc.mslAltitudeMeters ?: loc.altitudeMeters ?: 0.0
                    val moved = lastFieldLat == null ||
                        lastFieldLon == null ||
                        abs(loc.latitude - (lastFieldLat ?: loc.latitude)) > 0.1 ||
                        abs(loc.longitude - (lastFieldLon ?: loc.longitude)) > 0.1 ||
                        abs(alt - (lastFieldAltM ?: alt)) > 500.0 ||
                        (now - lastFieldTimeMs) >= 3_600_000L
                    if (moved) {
                        val field = runCatching {
                            DeclinationUtils.getExpectedField(
                                latitude = loc.latitude,
                                longitude = loc.longitude,
                                altitudeMeters = alt,
                                timeMillis = now,
                            )
                        }.getOrNull()
                        if (field != null) {
                            lastFieldLat = loc.latitude
                            lastFieldLon = loc.longitude
                            lastFieldAltM = alt
                            lastFieldTimeMs = now
                            expectedFieldFlow.value = field
                            coordinator.updateDeclination(field.declinationDeg)
                        }
                    }
                }
            }
        }
    }

    override fun acquire(): HeadingLease = coordinator.acquire()

    override fun dismissHeadingWarningBanner() {
        coordinator.dismissHeadingWarningBanner()
    }

    override fun notifyCalibrationCompleted() {
        calibrationResetSignalFlow.value += 1
        coordinator.notifyCalibrationCompleted()
    }

    private fun setSensorsRunning(running: Boolean) {
        sensorCollectionJob?.cancel()
        sensorCollectionJob = null
        postureCollectionJob?.cancel()
        postureCollectionJob = null

        if (!running) return

        postureCollectionJob = scope.launch {
            monitor.posture.collect { posture ->
                coordinator.updatePosture(posture)
            }
        }
        sensorCollectionJob = scope.launch {
            monitor.observeHeading(
                stillAlphaFlow = stillAlphaFlow,
                verticalModeFlow = verticalModeFlow,
                interferenceWarningEnabledFlow = interferenceWarningFlow,
                interferenceSensitivityFlow = interferenceSensitivityFlow,
                compassCalibrationFlow = compassCalibrationFlow,
                useCompassBiasFlow = useCompassBiasFlow,
                expectedFieldFlow = expectedFieldFlow,
                calibrationResetSignal = calibrationResetSignalFlow,
                nowMsProvider = timeProvider::nowMillis,
                onDiagnosticsUpdated = coordinator::updateDiagnostics,
            ).collect { status ->
                val adjusted = if (status is CompassSensorStatus.Active && !interferenceWarningFlow.value) {
                    status.copy(isMagneticInterference = false)
                } else {
                    status
                }
                coordinator.publishSensorStatus(adjusted)
            }
        }
    }
}
