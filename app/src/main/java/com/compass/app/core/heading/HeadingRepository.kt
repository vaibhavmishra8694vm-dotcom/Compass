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
import com.compass.app.sensors.CompassHeadingMonitor
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.PhonePosture
import com.compass.app.utils.DeclinationTracker
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SensorBias
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

/**
 * Single reference-counted heading pipeline shared across Dial, Tape, AR, Sky Map,
 * Qibla, Vastu, Dishashool, and calibration status indicators. Hardware sensors stay
 * active only while at least one consumer holds a [HeadingLease].
 */
interface HeadingRepository {
    val headingState: StateFlow<SharedHeadingState>
    val activeConsumerCount: StateFlow<Int>
    fun acquire(): HeadingLease
}

/**
 * Pure JVM reference-counting + heading projection core used by [AndroidHeadingRepository]
 * and directly testable without Android hardware.
 */
class CoreHeadingCoordinator(
    private val onSensorActiveChanged: (Boolean) -> Unit = {},
) : HeadingRepository {

    private val lock = Any()
    private val leases = mutableSetOf<LeaseToken>()

    private val _headingState = MutableStateFlow(SharedHeadingState())
    override val headingState: StateFlow<SharedHeadingState> = _headingState.asStateFlow()

    private val _activeConsumerCount = MutableStateFlow(0)
    override val activeConsumerCount: StateFlow<Int> = _activeConsumerCount.asStateFlow()

    @Volatile
    private var northMode: NorthMode = NorthMode.MAGNETIC_NORTH

    @Volatile
    private var declinationDegrees: Float? = null

    @Volatile
    private var latestPosture: PhonePosture = PhonePosture.FLAT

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

    fun publishSensorStatus(status: CompassSensorStatus) {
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
    }

    private fun recomputeDisplayHeading() {
        publishSensorStatus(_headingState.value.sensorStatus)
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
    private val declinationTracker = DeclinationTracker()

    private val stillAlphaFlow = MutableStateFlow(HeadingSmoothing.MEDIUM.stillAlpha)
    private val verticalModeFlow = MutableStateFlow(VerticalMode.AUTO)
    private val interferenceWarningFlow = MutableStateFlow(true)
    private val interferenceSensitivityFlow = MutableStateFlow(InterferenceSensitivity.NORMAL)
    private val sensorBiasFlow = MutableStateFlow(SensorBias())
    private val useCompassBiasFlow = MutableStateFlow(false)

    private var sensorCollectionJob: Job? = null
    private var postureCollectionJob: Job? = null

    private val coordinator = CoreHeadingCoordinator(onSensorActiveChanged = ::setSensorsRunning)

    override val headingState: StateFlow<SharedHeadingState> = coordinator.headingState
    override val activeConsumerCount: StateFlow<Int> = coordinator.activeConsumerCount

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { s ->
                stillAlphaFlow.value = s.headingSmoothing.stillAlpha
                verticalModeFlow.value = s.verticalMode
                interferenceWarningFlow.value = s.magneticInterferenceWarningEnabled
                interferenceSensitivityFlow.value = s.interferenceSensitivity
                sensorBiasFlow.value = s.metalDetectorSensorBias
                useCompassBiasFlow.value = s.useCompassMagnetometerBias
                coordinator.updateNorthMode(s.northMode)
            }
        }
        scope.launch {
            locationRepository.activeLocation.collect { loc ->
                if (loc != null) {
                    val dec = runCatching {
                        declinationTracker.getOrUpdate(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            altitudeMeters = loc.altitudeMeters ?: 0.0,
                            nowMillis = timeProvider.nowMillis(),
                        )
                    }.getOrNull()
                    coordinator.updateDeclination(dec)
                }
            }
        }
    }

    override fun acquire(): HeadingLease = coordinator.acquire()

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
                sensorBiasFlow = sensorBiasFlow,
                useCompassBiasFlow = useCompassBiasFlow,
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
