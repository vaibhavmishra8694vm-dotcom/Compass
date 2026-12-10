package com.compass.app.location

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.AppContainer
import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.location.AndroidLocationRepository
import com.compass.app.core.location.LocationLease
import com.compass.app.core.location.LocationQuality
import com.compass.app.core.location.LocationSource
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.LocalPermissionRevision
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import com.compass.app.utils.findActivity

/**
 * High-level status for GPS location tracking.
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
        val mslAltitudeMeters: Double? = null,
    ) : LocationStatus
    data object Denied : LocationStatus
    data object Unavailable : LocationStatus
}

data class LocationController(
    val status: LocationStatus,
    val requestPermission: () -> Unit,
    val permissionState: PermissionState = PermissionState.Denied,
    val activeLocation: ActiveLocation? = null,
    val locationQuality: LocationQuality = LocationQuality.NONE,
)

/**
 * Lifecycle-aware Compose hook that acquires a reference-counted [LocationLease] on the
 * single shared [com.compass.app.core.location.LocationRepository] in [AppContainer].
 *
 * - All screens (Compass, Panchang, Namaz, Sky Map, Birthday Sky, Planner, Places, Trip)
 *   share one underlying [android.location.LocationManager] registration.
 * - Hardware listeners start when the first consumer becomes STARTED and stop automatically
 *   when the last consumer stops or disposes.
 * - Exposes both the legacy [LocationStatus] and the unified [ActiveLocation] / [LocationQuality].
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
    val locationRepository = remember(appContext) { AppContainer.getInstance(appContext).locationRepository }

    val localRevision = LocalPermissionRevision.current
    val globalRevision by PermissionManager.permissionRevision.collectAsStateWithLifecycle()

    var hasRequestedBefore by remember { mutableStateOf(false) }
    var permissionState by remember {
        mutableStateOf(
            PermissionManager.getLocationPermissionState(
                context = appContext,
                activity = activity,
                hasRequestedBefore = false,
            ),
        )
    }
    var overrideStatus by remember { mutableStateOf<LocationStatus?>(null) }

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
        val nowGranted = nowState is PermissionState.Granted
        permissionState = nowState
        if (nowGranted) {
            overrideStatus = null
            (locationRepository as? AndroidLocationRepository)?.refreshPermissionsAndListeners()
        } else if (fromCallback || hasRequestedBefore) {
            overrideStatus = LocationStatus.Denied
        } else {
            overrideStatus = null
        }
    }

    LaunchedEffect(localRevision, globalRevision) {
        if (localRevision > 0 || globalRevision > 0 || hasRequestedBefore) {
            evaluateLocationPermissions(fromCallback = hasRequestedBefore)
        }
    }

    // Lifecycle-aware reference-counted lease on the single shared LocationRepository
    DisposableEffect(lifecycleOwner, locationRepository, isTripActive, appContext, activity) {
        var lease: LocationLease? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (lease == null) {
                        lease = locationRepository.acquire(highAccuracy = isTripActive)
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    evaluateLocationPermissions(fromCallback = false)
                }
                Lifecycle.Event.ON_STOP -> {
                    lease?.close()
                    lease = null
                }
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lease = locationRepository.acquire(highAccuracy = isTripActive)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
            lease?.close()
            lease = null
        }
    }

    val activeLocation by locationRepository.activeLocation.collectAsStateWithLifecycle(
        minActiveState = Lifecycle.State.STARTED,
    )
    val repoStatus by locationRepository.locationStatus.collectAsStateWithLifecycle(
        minActiveState = Lifecycle.State.STARTED,
    )
    val locationQuality by locationRepository.locationQuality.collectAsStateWithLifecycle(
        minActiveState = Lifecycle.State.STARTED,
    )

    // Forward genuine new live GPS fixes to callers such as Trip tracker
    var lastDeliveredFixTs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(activeLocation) {
        val loc = activeLocation
        if (loc != null && loc.source == LocationSource.LIVE_GPS && loc.timestampMillis != lastDeliveredFixTs) {
            lastDeliveredFixTs = loc.timestampMillis
            currentOnLiveFix?.invoke(loc.toLocationStatusGranted())
        }
    }

    val effectiveStatus = when {
        activeLocation != null -> activeLocation?.toLocationStatusGranted() ?: repoStatus
        overrideStatus != null -> overrideStatus ?: repoStatus
        permissionState is PermissionState.Granted -> {
            if (repoStatus is LocationStatus.Idle) LocationStatus.WaitingForFix else repoStatus
        }
        else -> repoStatus
    }

    val requestPermissionAction: () -> Unit = remember(context, activity) {
        {
            hasRequestedBefore = true
            val currentActivity = context.findActivity() ?: activity
            if (currentActivity == null || currentActivity.isFinishing || currentActivity.isDestroyed) {
                overrideStatus = LocationStatus.Unavailable
            } else {
                overrideStatus = LocationStatus.Requesting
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
                    overrideStatus = LocationStatus.Unavailable
                }
            }
        }
    }

    return LocationController(
        status = effectiveStatus,
        requestPermission = requestPermissionAction,
        permissionState = permissionState,
        activeLocation = activeLocation,
        locationQuality = locationQuality,
    )
}

const val TRIP_LOCATION_INTERVAL_MS = 1_000L
const val TRIP_LOCATION_MIN_DISTANCE_M = 0f
