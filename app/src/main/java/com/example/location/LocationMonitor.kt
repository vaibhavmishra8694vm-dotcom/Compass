package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.utils.AppErrorReporter
import com.example.utils.LocalPermissionRevision
import com.example.utils.PermissionManager
import com.example.utils.PermissionState
import com.example.utils.findActivity

/**
 * High-level status for offline-capable GPS location tracking.
 */
sealed interface LocationStatus {
    data object Idle : LocationStatus
    data object Requesting : LocationStatus
    data object WaitingForFix : LocationStatus
    data class Granted(
        val latitude: Double,
        val longitude: Double,
        val altitudeMeters: Double?,
        val accuracyMeters: Float?,
        val timestampMillis: Long,
        val speedMetersPerSecond: Float? = null,
        val speedAccuracyMetersPerSecond: Float? = null,
    ) : LocationStatus
    data object Denied : LocationStatus
    data object Unavailable : LocationStatus
}

data class LocationController(
    val status: LocationStatus,
    val requestPermission: () -> Unit,
    val permissionState: PermissionState = PermissionState.Denied,
)

/**
 * Reusable Compose hook (mirroring a location watcher) that monitors GPS updates offline
 * using [LocationManager] when foreground location permission is granted, and cleans up
 * location listeners automatically on unmount or lifecycle pause.
 *
 * When [isTripActive] is true, requests high-accuracy updates at 1,000 ms interval and 0 m minDistance.
 */
@Composable
fun rememberLocationState(
    isTripActive: Boolean = false,
    onLiveFix: ((LocationStatus.Granted) -> Unit)? = null,
): LocationController {
    val currentOnLiveFix by rememberUpdatedState(onLiveFix)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = remember(context) { context.applicationContext }
    val activity = remember(context) { context.findActivity() }
    val permissionManager = remember(appContext) { PermissionManager(appContext) }

    val localRevision = LocalPermissionRevision.current
    val globalRevision by PermissionManager.permissionRevision.collectAsStateWithLifecycle()

    var hasRequestedBefore by remember { mutableStateOf(false) }
    var permissionState by remember {
        mutableStateOf(
            PermissionManager.getLocationPermissionState(
                context = appContext,
                activity = activity,
                hasRequestedBefore = false,
            )
        )
    }
    var status by remember {
        mutableStateOf<LocationStatus>(
            if (permissionState is PermissionState.Granted) {
                LocationStatus.WaitingForFix
            } else {
                LocationStatus.Idle
            }
        )
    }

    fun evaluateLocationPermissions(fromCallback: Boolean) {
        val fineGranted = runCatching {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val coarseGranted = runCatching {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        permissionManager.onLocationPermissionResult(
            grants = mapOf(
                Manifest.permission.ACCESS_FINE_LOCATION to fineGranted,
                Manifest.permission.ACCESS_COARSE_LOCATION to coarseGranted,
            ),
            activity = activity,
        )
        permissionManager.refresh(
            activity = activity,
            locationRequestedBefore = hasRequestedBefore,
        )
        val nowState = permissionManager.locationPermissionState.value
        val wasGranted = permissionState is PermissionState.Granted
        val nowGranted = nowState is PermissionState.Granted
        permissionState = nowState
        if (nowGranted) {
            if (status !is LocationStatus.Granted) {
                status = LocationStatus.WaitingForFix
            }
        } else if (fromCallback || hasRequestedBefore) {
            status = LocationStatus.Denied
        } else if (wasGranted) {
            status = LocationStatus.Idle
        }
    }

    // Re-evaluate ContextCompat.checkSelfPermission whenever permissionRevision updates
    LaunchedEffect(localRevision, globalRevision) {
        if (localRevision > 0 || globalRevision > 0 || hasRequestedBefore) {
            evaluateLocationPermissions(fromCallback = hasRequestedBefore)
        }
    }

    // Re-check permission if the user returns from system settings or dialog closes
    DisposableEffect(lifecycleOwner, appContext, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                evaluateLocationPermissions(fromCallback = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    // Register offline LocationManager updates only after PermissionManager confirms Granted
    val isLocationPermitted = permissionState is PermissionState.Granted
    DisposableEffect(isLocationPermitted, isTripActive, appContext) {
        if (!isLocationPermitted || !PermissionManager.isAnyLocationGranted(appContext)) {
            onDispose { }
        } else {
            val locationManager = runCatching {
                appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.onFailure { err ->
                AppErrorReporter.recordError("LocationService", err)
            }.getOrNull()

            if (locationManager == null) {
                status = LocationStatus.Unavailable
                onDispose { }
            } else {
                val fineGranted = PermissionManager.isFineLocationGranted(appContext)
                val coarseGranted = PermissionManager.isCoarseLocationGranted(appContext)
                val gpsEnabled = permissionManager.canTriggerGpsLocationHardware()
                val networkEnabled = permissionManager.canTriggerNetworkLocationHardware()

                val cached = getBestLastKnownLocation(
                    locationManager = locationManager,
                    fineGranted = fineGranted,
                    coarseGranted = coarseGranted,
                )

                if (!gpsEnabled && !networkEnabled) {
                    status = cached?.toGrantedStatusOrNull() ?: LocationStatus.Unavailable
                    onDispose { }
                } else {
                    cached?.toGrantedStatusOrNull()?.let { grantedFix ->
                        status = grantedFix
                    }

                    val intervalMs = if (isTripActive) TRIP_LOCATION_INTERVAL_MS else DEFAULT_MIN_TIME_MS
                    val minDistanceM = if (isTripActive) TRIP_LOCATION_MIN_DISTANCE_M else DEFAULT_MIN_DISTANCE_M
                    val locationRequest = LocationRequestCompat.Builder(intervalMs)
                        .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(intervalMs)
                        .setMinUpdateDistanceMeters(minDistanceM)
                        .build()

                    fun createProviderListener(): LocationListenerCompat = object : LocationListenerCompat {
                        override fun onLocationChanged(location: Location) {
                            location.toGrantedStatusOrNull()?.let { grantedFix ->
                                status = grantedFix
                                currentOnLiveFix?.invoke(grantedFix)
                            }
                        }

                        override fun onLocationChanged(locations: MutableList<Location>) {
                            locations.forEach { loc ->
                                loc.toGrantedStatusOrNull()?.let { grantedFix ->
                                    status = grantedFix
                                    currentOnLiveFix?.invoke(grantedFix)
                                }
                            }
                        }

                        override fun onProviderEnabled(provider: String) = Unit

                        override fun onProviderDisabled(provider: String) {
                            val anyStillEnabled = permissionManager.canTriggerGpsLocationHardware() ||
                                permissionManager.canTriggerNetworkLocationHardware()
                            if (!anyStillEnabled && status !is LocationStatus.Granted) {
                                status = LocationStatus.Unavailable
                            }
                        }
                    }

                    // Register distinct LocationListener instances per provider so the same
                    // listener instance is never registered twice.
                    val registeredListeners = mutableListOf<LocationListenerCompat>()

                    if (gpsEnabled && fineGranted) {
                        val gpsListener = createProviderListener()
                        try {
                            LocationManagerCompat.requestLocationUpdates(
                                locationManager,
                                LocationManager.GPS_PROVIDER,
                                locationRequest,
                                gpsListener,
                                Looper.getMainLooper(),
                            )
                            registeredListeners.add(gpsListener)
                        } catch (sec: SecurityException) {
                            AppErrorReporter.recordError("LocationGpsPerm", sec)
                        } catch (err: Throwable) {
                            try {
                                locationManager.requestLocationUpdates(
                                    LocationManager.GPS_PROVIDER,
                                    intervalMs,
                                    minDistanceM,
                                    gpsListener as LocationListener,
                                    Looper.getMainLooper(),
                                )
                                registeredListeners.add(gpsListener)
                            } catch (inner: Throwable) {
                                AppErrorReporter.recordError("LocationGpsReg", inner)
                            }
                        }
                    }

                    if (networkEnabled && (fineGranted || coarseGranted)) {
                        val networkListener = createProviderListener()
                        try {
                            LocationManagerCompat.requestLocationUpdates(
                                locationManager,
                                LocationManager.NETWORK_PROVIDER,
                                locationRequest,
                                networkListener,
                                Looper.getMainLooper(),
                            )
                            registeredListeners.add(networkListener)
                        } catch (sec: SecurityException) {
                            AppErrorReporter.recordError("LocationNetPerm", sec)
                        } catch (err: Throwable) {
                            try {
                                locationManager.requestLocationUpdates(
                                    LocationManager.NETWORK_PROVIDER,
                                    intervalMs,
                                    minDistanceM,
                                    networkListener as LocationListener,
                                    Looper.getMainLooper(),
                                )
                                registeredListeners.add(networkListener)
                            } catch (inner: Throwable) {
                                AppErrorReporter.recordError("LocationNetReg", inner)
                            }
                        }
                    }

                    if (registeredListeners.isEmpty() && status !is LocationStatus.Granted) {
                        status = LocationStatus.Unavailable
                    }

                    onDispose {
                        registeredListeners.forEach { listener ->
                            try {
                                LocationManagerCompat.removeUpdates(locationManager, listener)
                            } catch (err: Throwable) {
                                AppErrorReporter.recordError("LocationUnregister", err)
                            }
                        }
                        registeredListeners.clear()
                    }
                }
            }
        }
    }

    val requestPermissionAction: () -> Unit = remember(context, activity) {
        {
            hasRequestedBefore = true
            val currentActivity = context.findActivity() ?: activity
            if (currentActivity == null || currentActivity.isFinishing || currentActivity.isDestroyed) {
                status = LocationStatus.Unavailable
            } else {
                status = LocationStatus.Requesting
                try {
                    ActivityCompat.requestPermissions(
                        currentActivity,
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                        PermissionManager.REQUEST_CODE_LOCATION,
                    )
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("LocationPermissionLaunch", err)
                    status = LocationStatus.Unavailable
                }
            }
        }
    }

    return LocationController(
        status = status,
        requestPermission = requestPermissionAction,
        permissionState = permissionState,
    )
}

private fun hasFineLocationPermission(context: Context): Boolean = runCatching {
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
}.getOrDefault(false)

private fun hasCoarseLocationPermission(context: Context): Boolean = runCatching {
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
}.getOrDefault(false)

private fun hasAnyLocationPermission(context: Context): Boolean =
    hasFineLocationPermission(context) || hasCoarseLocationPermission(context)

@SuppressLint("MissingPermission")
private fun getBestLastKnownLocation(
    locationManager: LocationManager,
    fineGranted: Boolean,
    coarseGranted: Boolean,
): Location? {
    val gps = if (fineGranted) {
        try {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        } catch (sec: SecurityException) {
            AppErrorReporter.recordError("LocationLastKnownGps", sec)
            null
        } catch (err: Throwable) {
            AppErrorReporter.recordError("LocationLastKnownGps", err)
            null
        }
    } else {
        null
    }
    val net = if (fineGranted || coarseGranted) {
        try {
            locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        } catch (sec: SecurityException) {
            AppErrorReporter.recordError("LocationLastKnownNet", sec)
            null
        } catch (err: Throwable) {
            AppErrorReporter.recordError("LocationLastKnownNet", err)
            null
        }
    } else {
        null
    }
    return when {
        gps != null && net != null -> if (gps.time >= net.time) gps else net
        gps != null -> gps
        else -> net
    }
}

private fun Location.toGrantedStatusOrNull(): LocationStatus.Granted? {
    val lat = latitude
    val lon = longitude
    if (!lat.isFinite() || !lon.isFinite()) return null
    val alt = if (hasAltitude() && altitude.isFinite()) altitude else null
    val acc = if (hasAccuracy() && accuracy.isFinite()) accuracy else null
    val spd = if (hasSpeed() && speed.isFinite()) speed else null
    val spdAcc = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        hasSpeedAccuracy() &&
        speedAccuracyMetersPerSecond.isFinite() &&
        speedAccuracyMetersPerSecond >= 0f
    ) {
        speedAccuracyMetersPerSecond
    } else {
        null
    }
    return LocationStatus.Granted(
        latitude = lat,
        longitude = lon,
        altitudeMeters = alt,
        accuracyMeters = acc,
        timestampMillis = time,
        speedMetersPerSecond = spd,
        speedAccuracyMetersPerSecond = spdAcc,
    )
}

const val TRIP_LOCATION_INTERVAL_MS = 1_000L
const val TRIP_LOCATION_MIN_DISTANCE_M = 0f
private const val DEFAULT_MIN_TIME_MS = 1_000L
private const val DEFAULT_MIN_DISTANCE_M = 0f
