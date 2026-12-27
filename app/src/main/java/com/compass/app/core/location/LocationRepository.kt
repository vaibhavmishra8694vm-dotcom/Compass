package com.compass.app.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.compass.app.core.time.TimeProvider
import com.compass.app.data.SettingsRepository
import com.compass.app.location.LocationStatus
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.WorldCity
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Reference-counted handle representing an active consumer of [LocationRepository].
 * Closing or releasing the lease decrements the consumer count and stops hardware
 * listeners automatically when the last consumer releases.
 */
interface LocationLease : AutoCloseable {
    val highAccuracy: Boolean
    override fun close()
}

/**
 * Single source of truth for the app's Active Location across all features.
 *
 * Resolution priority:
 * 1. Valid live GPS (or network-assisted when [LocationSourceMode.AUTOMATIC]) fix
 * 2. Encrypted last-known location with timestamp
 * 3. User-picked Home / Saved place / City / Manual location
 */
interface LocationRepository {
    val activeLocation: StateFlow<ActiveLocation?>
    val locationStatus: StateFlow<LocationStatus>
    val locationQuality: StateFlow<LocationQuality>
    val activeConsumerCount: StateFlow<Int>

    fun acquire(highAccuracy: Boolean = false): LocationLease
    fun setHomeLocation(location: ActiveLocation)
    fun setHomeCity(city: WorldCity)
    fun clearHomeLocation()
    fun ingestLiveFix(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        accuracyMeters: Float?,
        timestampMillis: Long,
        speedMetersPerSecond: Float? = null,
        speedAccuracyMetersPerSecond: Float? = null,
        mslAltitudeMeters: Double? = null,
    ): Boolean
    fun setOnlineElevationOverride(elevationMeters: Double?) {}
    fun clearPersistedLastKnown()
}

/**
 * Platform-independent core engine for [LocationRepository] so priority, fallback,
 * stale-fix rejection, nearest-city lookup, and reference counting are 100% JVM unit-testable.
 */
open class CoreLocationRepository(
    private val timeProvider: TimeProvider,
    private val lastKnownStore: LastKnownLocationStore,
    private val maxAccuracyProvider: () -> Float = { LocationFixValidator.DEFAULT_MAX_ACCURACY_METERS },
    private val sourceModeProvider: () -> LocationSourceMode = { LocationSourceMode.AUTOMATIC },
    private val onHardwareActiveChanged: (active: Boolean, highAccuracy: Boolean, mode: LocationSourceMode) -> Unit = { _, _, _ -> },
) : LocationRepository {

    private val lock = Any()
    private val activeLeases = mutableSetOf<LeaseToken>()

    private var liveLocation: ActiveLocation? = null
    private var lastKnownLocation: ActiveLocation? = lastKnownStore.load()
    private var homeLocation: ActiveLocation? = null
    private var onlineElevationOverrideMeters: Double? = null
    private var geocodedAnchor: Triple<Double, Double, String>? = null
    private var lastHardwareActive: Boolean = false
    private var lastHardwareHighAccuracy: Boolean = false
    private var lastHardwareMode: LocationSourceMode = sourceModeProvider()

    private val _activeLocation = MutableStateFlow<ActiveLocation?>(null)
    override val activeLocation: StateFlow<ActiveLocation?> = _activeLocation.asStateFlow()

    private val _locationStatus = MutableStateFlow<LocationStatus>(LocationStatus.Idle)
    override val locationStatus: StateFlow<LocationStatus> = _locationStatus.asStateFlow()

    private val _locationQuality = MutableStateFlow(LocationQuality.NONE)
    override val locationQuality: StateFlow<LocationQuality> = _locationQuality.asStateFlow()

    private val _activeConsumerCount = MutableStateFlow(0)
    override val activeConsumerCount: StateFlow<Int> = _activeConsumerCount.asStateFlow()

    init {
        recomputeActiveLocationLocked()
    }

    override fun acquire(highAccuracy: Boolean): LocationLease {
        val token = LeaseToken(highAccuracy)
        synchronized(lock) {
            activeLeases.add(token)
            _activeConsumerCount.value = activeLeases.size
            syncHardwareRegistrationLocked()
        }
        return token
    }

    private fun release(token: LeaseToken) {
        synchronized(lock) {
            if (activeLeases.remove(token)) {
                _activeConsumerCount.value = activeLeases.size
                syncHardwareRegistrationLocked()
            }
        }
    }

    fun refreshHardwareConfig() {
        synchronized(lock) {
            syncHardwareRegistrationLocked(forceNotify = true)
        }
    }

    fun markStatus(status: LocationStatus) {
        synchronized(lock) {
            if (liveLocation == null || status is LocationStatus.Granted) {
                _locationStatus.value = status
            }
        }
    }

    override fun setHomeLocation(location: ActiveLocation) {
        synchronized(lock) {
            if (!LocationFixValidator.isCoordinateValid(location.latitude, location.longitude)) return
            val nearest = NearestCityLocator.findNearest(location.latitude, location.longitude)
            homeLocation = location.copy(
                nearestCityLabel = location.nearestCityLabel ?: nearest?.displayLabel,
                nearestCityDistanceKm = location.nearestCityDistanceKm ?: nearest?.distanceKm,
                quality = LocationQuality.GOOD,
            )
            recomputeActiveLocationLocked()
        }
    }

    override fun setHomeCity(city: WorldCity) {
        setHomeLocation(
            ActiveLocation(
                latitude = city.latitude,
                longitude = city.longitude,
                altitudeMeters = city.elevationMeters,
                accuracyMeters = null,
                timestampMillis = timeProvider.realNowMillis(),
                source = LocationSource.CITY_LIST,
                label = "${city.name}, ${city.country}",
                nearestCityLabel = "${city.name}, ${city.country}",
                nearestCityDistanceKm = 0.0,
                quality = LocationQuality.GOOD,
            ),
        )
    }

    override fun clearHomeLocation() {
        synchronized(lock) {
            homeLocation = null
            recomputeActiveLocationLocked()
        }
    }

    fun updateGeocodedPlaceName(latitude: Double, longitude: Double, placeLabel: String) {
        val clean = placeLabel.trim()
        if (clean.isEmpty() || !LocationFixValidator.isCoordinateValid(latitude, longitude)) return
        synchronized(lock) {
            geocodedAnchor = Triple(latitude, longitude, clean)
            var changed = false
            liveLocation?.let { live ->
                val d = com.compass.app.utils.GeoUtils.fastHaversineMeters(
                    latitude, longitude, live.latitude, live.longitude,
                )
                if (d <= GEOCODE_APPLY_RADIUS_METERS && live.nearestCityLabel != clean) {
                    liveLocation = live.copy(nearestCityLabel = clean, nearestCityDistanceKm = 0.0)
                    changed = true
                }
            }
            lastKnownLocation?.let { last ->
                val d = com.compass.app.utils.GeoUtils.fastHaversineMeters(
                    latitude, longitude, last.latitude, last.longitude,
                )
                if (d <= GEOCODE_APPLY_RADIUS_METERS && last.nearestCityLabel != clean) {
                    lastKnownLocation = last.copy(nearestCityLabel = clean, nearestCityDistanceKm = 0.0)
                    changed = true
                }
            }
            if (changed) {
                recomputeActiveLocationLocked()
            }
        }
    }

    private fun resolvePlaceLabelLocked(latitude: Double, longitude: Double): Pair<String?, Double?> {
        val anchor = geocodedAnchor
        if (anchor != null) {
            val d = com.compass.app.utils.GeoUtils.fastHaversineMeters(
                latitude, longitude, anchor.first, anchor.second,
            )
            if (d <= GEOCODE_REUSE_RADIUS_METERS) {
                return anchor.third to 0.0
            }
        }
        val nearest = NearestCityLocator.findNearest(latitude, longitude)
        return nearest?.displayLabel to nearest?.distanceKm
    }

    override fun ingestLiveFix(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        accuracyMeters: Float?,
        timestampMillis: Long,
        speedMetersPerSecond: Float?,
        speedAccuracyMetersPerSecond: Float?,
        mslAltitudeMeters: Double?,
    ): Boolean {
        val nowMs = timeProvider.realNowMillis()
        val maxAcc = maxAccuracyProvider().coerceAtLeast(5f)
        synchronized(lock) {
            val accepted = LocationFixValidator.shouldAcceptLiveFix(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                timestampMillis = timestampMillis,
                nowMillis = nowMs,
                lastAcceptedTimestampMillis = liveLocation?.timestampMillis,
                maxAccuracyMeters = maxAcc,
            )
            if (!accepted) return false

            val (placeLabel, placeDistKm) = resolvePlaceLabelLocked(latitude, longitude)
            val quality = LocationFixValidator.evaluateQuality(
                source = LocationSource.LIVE_GPS,
                accuracyMeters = accuracyMeters,
                timestampMillis = timestampMillis,
                nowMillis = nowMs,
            )
            val active = ActiveLocation(
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters?.takeIf { it.isFinite() },
                mslAltitudeMeters = mslAltitudeMeters?.takeIf { it.isFinite() },
                accuracyMeters = accuracyMeters?.takeIf { it.isFinite() && it > 0f },
                timestampMillis = timestampMillis,
                source = LocationSource.LIVE_GPS,
                nearestCityLabel = placeLabel,
                nearestCityDistanceKm = placeDistKm,
                speedMetersPerSecond = speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0f },
                speedAccuracyMetersPerSecond = speedAccuracyMetersPerSecond?.takeIf { it.isFinite() && it >= 0f },
                quality = quality,
            )
            liveLocation = active
            lastKnownLocation = active.copy(source = LocationSource.LAST_KNOWN, quality = LocationQuality.WEAK)
            lastKnownStore.save(active)
            _locationStatus.value = active.toLocationStatusGranted()
            recomputeActiveLocationLocked()
            return true
        }
    }

    override fun setOnlineElevationOverride(elevationMeters: Double?) {
        synchronized(lock) {
            onlineElevationOverrideMeters = elevationMeters?.takeIf { it.isFinite() }
            recomputeActiveLocationLocked()
        }
    }

    fun seedLastKnownIfMissing(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        accuracyMeters: Float?,
        timestampMillis: Long,
    ) {
        synchronized(lock) {
            if (!LocationFixValidator.isCoordinateValid(latitude, longitude)) return
            val existingTs = lastKnownLocation?.timestampMillis ?: 0L
            if (timestampMillis <= existingTs) return
            val (placeLabel, placeDistKm) = resolvePlaceLabelLocked(latitude, longitude)
            val cached = ActiveLocation(
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters?.takeIf { it.isFinite() },
                accuracyMeters = accuracyMeters?.takeIf { it.isFinite() && it > 0f },
                timestampMillis = timestampMillis,
                source = LocationSource.LAST_KNOWN,
                nearestCityLabel = placeLabel,
                nearestCityDistanceKm = placeDistKm,
                quality = LocationQuality.WEAK,
            )
            lastKnownLocation = cached
            lastKnownStore.save(cached)
            recomputeActiveLocationLocked()
        }
    }

    override fun clearPersistedLastKnown() {
        synchronized(lock) {
            liveLocation = null
            lastKnownLocation = null
            lastKnownStore.clear()
            recomputeActiveLocationLocked()
        }
    }

    private fun recomputeActiveLocationLocked() {
        val nowMs = timeProvider.realNowMillis()
        val live = liveLocation
        val liveFresh = live != null && (nowMs - live.timestampMillis) <= LocationFixValidator.MAX_LIVE_FIX_AGE_MS
        val baseResolved = when {
            liveFresh -> live
            lastKnownLocation != null -> lastKnownLocation
            homeLocation != null -> homeLocation
            else -> live
        }
        val elevOverride = onlineElevationOverrideMeters
        val resolved = if (baseResolved != null && elevOverride != null) {
            baseResolved.copy(
                altitudeMeters = elevOverride,
                mslAltitudeMeters = elevOverride,
            )
        } else {
            baseResolved
        }
        _activeLocation.value = resolved
        _locationQuality.value = if (resolved == null) {
            LocationQuality.NONE
        } else {
            LocationFixValidator.evaluateQuality(
                source = resolved.source,
                accuracyMeters = resolved.accuracyMeters,
                timestampMillis = resolved.timestampMillis,
                nowMillis = nowMs,
            )
        }
        if (resolved == null) {
            if (_locationStatus.value is LocationStatus.Granted) {
                _locationStatus.value = LocationStatus.Idle
            }
        } else {
            val currentStatus = _locationStatus.value
            val refreshed = resolved.toLocationStatusGranted()
            if (currentStatus !is LocationStatus.Granted ||
                currentStatus.latitude != refreshed.latitude ||
                currentStatus.longitude != refreshed.longitude ||
                currentStatus.altitudeMeters != refreshed.altitudeMeters ||
                currentStatus.mslAltitudeMeters != refreshed.mslAltitudeMeters ||
                currentStatus.accuracyMeters != refreshed.accuracyMeters
            ) {
                _locationStatus.value = refreshed
            }
        }
    }

    private fun syncHardwareRegistrationLocked(forceNotify: Boolean = false) {
        val active = activeLeases.isNotEmpty()
        val highAcc = activeLeases.any { it.highAccuracy }
        val mode = sourceModeProvider()
        if (forceNotify || active != lastHardwareActive || highAcc != lastHardwareHighAccuracy || mode != lastHardwareMode) {
            lastHardwareActive = active
            lastHardwareHighAccuracy = highAcc
            lastHardwareMode = mode
            onHardwareActiveChanged(active, highAcc, mode)
        }
    }

    private inner class LeaseToken(override val highAccuracy: Boolean) : LocationLease {
        @Volatile
        private var closed = false

        override fun close() {
            if (!closed) {
                closed = true
                release(this)
            }
        }
    }
    companion object {
        const val GEOCODE_REUSE_RADIUS_METERS = 1_500.0
        const val GEOCODE_APPLY_RADIUS_METERS = 2_500.0
    }
}

/**
 * Android hardware-backed singleton [LocationRepository] registering a single shared
 * [LocationManager] listener set only while at least one consumer holds a [LocationLease].
 */
class AndroidLocationRepository(
    context: Context,
    timeProvider: TimeProvider,
    private val settingsRepository: SettingsRepository,
) : LocationRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val permissionManager = PermissionManager(appContext)
    private val registeredListeners = mutableListOf<LocationListenerCompat>()
    private var locationManagerRef: LocationManager? = null
    private var reverseGeocodeJob: Job? = null
    private var lastGeocodeLat: Double = Double.NaN
    private var lastGeocodeLon: Double = Double.NaN
    private var lastGeocodeAttemptMs: Long = 0L
    private var lastGeocodeFailed: Boolean = false

    @Volatile
    private var cachedMaxAccuracyMeters: Float = LocationFixValidator.DEFAULT_MAX_ACCURACY_METERS

    @Volatile
    private var cachedSourceMode: LocationSourceMode = LocationSourceMode.AUTOMATIC

    private val core = CoreLocationRepository(
        timeProvider = timeProvider,
        lastKnownStore = EncryptedLastKnownLocationStore.create(appContext),
        maxAccuracyProvider = { cachedMaxAccuracyMeters },
        sourceModeProvider = { cachedSourceMode },
        onHardwareActiveChanged = ::applyHardwareState,
    )

    override val activeLocation: StateFlow<ActiveLocation?> = core.activeLocation
    override val locationStatus: StateFlow<LocationStatus> = core.locationStatus
    override val locationQuality: StateFlow<LocationQuality> = core.locationQuality
    override val activeConsumerCount: StateFlow<Int> = core.activeConsumerCount

    init {
        core.activeLocation.value?.let { initial ->
            if (initial.label.isNullOrBlank()) {
                maybeReverseGeocode(initial.latitude, initial.longitude)
            }
        }
        scope.launch {
            settingsRepository.settingsFlow
                .map {
                    listOf(
                        it.tripMaxAccuracyMeters,
                        it.backtrackMinAccuracyMeters,
                        it.locationSourceMode,
                        it.onlineElevationOverrideMeters,
                    )
                }
                .distinctUntilChanged()
                .collect { values ->
                    val tripAcc = values[0] as Float
                    val btAcc = values[1] as Float
                    val mode = values[2] as LocationSourceMode
                    val elevOverride = values[3] as Double?
                    cachedMaxAccuracyMeters = maxOf(tripAcc, btAcc, LocationFixValidator.DEFAULT_MAX_ACCURACY_METERS)
                    cachedSourceMode = mode
                    core.setOnlineElevationOverride(elevOverride)
                    core.refreshHardwareConfig()
                }
        }
    }

    override fun acquire(highAccuracy: Boolean): LocationLease = core.acquire(highAccuracy)

    override fun setHomeLocation(location: ActiveLocation) = core.setHomeLocation(location)

    override fun setHomeCity(city: WorldCity) = core.setHomeCity(city)

    override fun clearHomeLocation() = core.clearHomeLocation()

    override fun ingestLiveFix(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        accuracyMeters: Float?,
        timestampMillis: Long,
        speedMetersPerSecond: Float?,
        speedAccuracyMetersPerSecond: Float?,
        mslAltitudeMeters: Double?,
    ): Boolean = core.ingestLiveFix(
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = altitudeMeters,
        accuracyMeters = accuracyMeters,
        timestampMillis = timestampMillis,
        speedMetersPerSecond = speedMetersPerSecond,
        speedAccuracyMetersPerSecond = speedAccuracyMetersPerSecond,
        mslAltitudeMeters = mslAltitudeMeters,
    )

    override fun setOnlineElevationOverride(elevationMeters: Double?) =
        core.setOnlineElevationOverride(elevationMeters)

    override fun clearPersistedLastKnown() = core.clearPersistedLastKnown()

    fun refreshPermissionsAndListeners() {
        core.refreshHardwareConfig()
    }

    @SuppressLint("MissingPermission")
    private fun applyHardwareState(active: Boolean, highAccuracy: Boolean, mode: LocationSourceMode) {
        unregisterAllListeners()
        if (!active) return

        if (!PermissionManager.isAnyLocationGranted(appContext)) {
            core.markStatus(LocationStatus.Idle)
            return
        }

        val lm = runCatching {
            appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.onFailure { AppErrorReporter.recordError("LocationService", it) }.getOrNull()

        if (lm == null) {
            core.markStatus(LocationStatus.Unavailable)
            return
        }
        locationManagerRef = lm

        val fineGranted = PermissionManager.isFineLocationGranted(appContext)
        val coarseGranted = PermissionManager.isCoarseLocationGranted(appContext)
        val gpsEnabled = permissionManager.canTriggerGpsLocationHardware()
        val networkEnabled = mode == LocationSourceMode.AUTOMATIC && permissionManager.canTriggerNetworkLocationHardware()

        seedFromSystemLastKnown(lm, fineGranted, coarseGranted, allowNetwork = mode == LocationSourceMode.AUTOMATIC)

        if (!gpsEnabled && !networkEnabled) {
            if (activeLocation.value == null) core.markStatus(LocationStatus.Unavailable)
            return
        }
        if (activeLocation.value == null) {
            core.markStatus(LocationStatus.WaitingForFix)
        }

        val intervalMs = if (highAccuracy) HIGH_ACCURACY_INTERVAL_MS else DEFAULT_INTERVAL_MS
        val minDistanceM = if (highAccuracy) 0f else DEFAULT_MIN_DISTANCE_M
        val request = LocationRequestCompat.Builder(intervalMs)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(intervalMs)
            .setMinUpdateDistanceMeters(minDistanceM)
            .build()

        if (gpsEnabled && fineGranted) {
            registerProvider(lm, LocationManager.GPS_PROVIDER, request, intervalMs, minDistanceM)
        }
        if (networkEnabled && (fineGranted || coarseGranted)) {
            registerProvider(lm, LocationManager.NETWORK_PROVIDER, request, intervalMs, minDistanceM)
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerProvider(
        lm: LocationManager,
        provider: String,
        request: LocationRequestCompat,
        intervalMs: Long,
        minDistanceM: Float,
    ) {
        val listener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                handlePlatformLocation(location)
            }

            override fun onLocationChanged(locations: MutableList<Location>) {
                locations.forEach(::handlePlatformLocation)
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) {
                val anyStillOn = permissionManager.canTriggerGpsLocationHardware() ||
                    (cachedSourceMode == LocationSourceMode.AUTOMATIC && permissionManager.canTriggerNetworkLocationHardware())
                if (!anyStillOn && activeLocation.value == null) {
                    core.markStatus(LocationStatus.Unavailable)
                }
            }
        }
        try {
            LocationManagerCompat.requestLocationUpdates(lm, provider, request, listener, Looper.getMainLooper())
            registeredListeners.add(listener)
        } catch (_: Throwable) {
            runCatching {
                lm.requestLocationUpdates(provider, intervalMs, minDistanceM, listener as LocationListener, Looper.getMainLooper())
                registeredListeners.add(listener)
            }.onFailure { AppErrorReporter.recordError("LocationRegister", it) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun unregisterAllListeners() {
        val lm = locationManagerRef ?: return
        registeredListeners.forEach { listener ->
            runCatching { LocationManagerCompat.removeUpdates(lm, listener) }
                .onFailure { AppErrorReporter.recordError("LocationUnregister", it) }
        }
        registeredListeners.clear()
    }

    @SuppressLint("MissingPermission")
    private fun seedFromSystemLastKnown(
        lm: LocationManager,
        fineGranted: Boolean,
        coarseGranted: Boolean,
        allowNetwork: Boolean,
    ) {
        val gps = if (fineGranted) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull() else null
        val net = if (allowNetwork && (fineGranted || coarseGranted)) {
            runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        } else {
            null
        }
        val best = when {
            gps != null && net != null -> if (gps.time >= net.time) gps else net
            gps != null -> gps
            else -> net
        } ?: return
        core.seedLastKnownIfMissing(
            latitude = best.latitude,
            longitude = best.longitude,
            altitudeMeters = if (best.hasAltitude()) best.altitude else null,
            accuracyMeters = if (best.hasAccuracy()) best.accuracy else null,
            timestampMillis = best.time,
        )
        maybeReverseGeocode(best.latitude, best.longitude)
    }

    private fun handlePlatformLocation(location: Location) {
        val spdAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeedAccuracy()) {
            location.speedAccuracyMetersPerSecond
        } else {
            null
        }
        val mslAlt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && location.hasMslAltitude()) {
            location.mslAltitudeMeters.takeIf { it.isFinite() }
        } else {
            null
        }
        val accepted = core.ingestLiveFix(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            timestampMillis = location.time,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
            speedAccuracyMetersPerSecond = spdAcc,
            mslAltitudeMeters = mslAlt,
        )
        if (accepted) {
            maybeReverseGeocode(location.latitude, location.longitude)
        }
    }

    private fun maybeReverseGeocode(latitude: Double, longitude: Double) {
        if (!LocationFixValidator.isCoordinateValid(latitude, longitude)) return
        val nowMs = System.currentTimeMillis()
        val movedMeters = if (lastGeocodeLat.isFinite() && lastGeocodeLon.isFinite()) {
            GeoUtils.fastHaversineMeters(lastGeocodeLat, lastGeocodeLon, latitude, longitude)
        } else {
            Double.POSITIVE_INFINITY
        }
        val cooldownActive = (nowMs - lastGeocodeAttemptMs) < GEOCODE_RETRY_COOLDOWN_MS
        if (movedMeters < CoreLocationRepository.GEOCODE_REUSE_RADIUS_METERS && (!lastGeocodeFailed || cooldownActive)) {
            return
        }
        if (lastGeocodeFailed && cooldownActive && movedMeters < GEOCODE_RETRY_MOVE_METERS) {
            return
        }
        if (reverseGeocodeJob?.isActive == true && movedMeters < CoreLocationRepository.GEOCODE_APPLY_RADIUS_METERS) {
            return
        }
        lastGeocodeLat = latitude
        lastGeocodeLon = longitude
        lastGeocodeAttemptMs = nowMs
        lastGeocodeFailed = false

        reverseGeocodeJob?.cancel()
        reverseGeocodeJob = scope.launch {
            val resolved = reverseGeocodeLabel(appContext, latitude, longitude)
            if (!resolved.isNullOrBlank()) {
                lastGeocodeFailed = false
                core.updateGeocodedPlaceName(latitude, longitude, resolved)
            } else {
                lastGeocodeFailed = true
            }
        }
    }

    private suspend fun reverseGeocodeLabel(
        context: Context,
        latitude: Double,
        longitude: Double,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(results: MutableList<Address>) {
                                if (cont.isActive) cont.resume(results.toList())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        },
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            }
            val addr = addresses.firstOrNull() ?: return@runCatching null
            val primary = listOfNotNull(
                addr.locality?.trim()?.takeIf { it.isNotEmpty() },
                addr.subAdminArea?.trim()?.removeSuffix(" District")?.trim()?.takeIf { it.isNotEmpty() },
                addr.adminArea?.trim()?.takeIf { it.isNotEmpty() },
            ).firstOrNull() ?: return@runCatching null
            val country = addr.countryName?.trim()?.takeIf { it.isNotEmpty() && !it.equals(primary, ignoreCase = true) }
            if (country != null) "$primary, $country" else primary
        }.getOrNull()
    }

    companion object {
        private const val HIGH_ACCURACY_INTERVAL_MS = 1_000L
        private const val DEFAULT_INTERVAL_MS = 2_000L
        private const val DEFAULT_MIN_DISTANCE_M = 2f
        private const val GEOCODE_RETRY_COOLDOWN_MS = 60_000L
        private const val GEOCODE_RETRY_MOVE_METERS = 5_000.0
    }
}
