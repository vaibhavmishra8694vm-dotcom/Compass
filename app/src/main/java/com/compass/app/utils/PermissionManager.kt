package com.compass.app.utils

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Build
import androidx.compose.runtime.compositionLocalOf
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * CompositionLocal carrying the current runtime permission revision counter from [com.compass.app.MainActivity].
 */
val LocalPermissionRevision = compositionLocalOf { 0 }

/**
 * Sealed class representing the current runtime permission state before triggering
 * hardware access (Camera, Location, Sensors).
 */
sealed class PermissionState {
    data object Granted : PermissionState()
    data object Denied : PermissionState()
    data object Rationale : PermissionState()
}

/**
 * Centralized permission and hardware pre-check manager that verifies runtime permissions
 * and system hardware services before any Camera, Location, or Sensor access occurs.
 */
class PermissionManager(context: Context) {

    private val appContext: Context = context.applicationContext

    private val _cameraState = MutableStateFlow(
        getCameraPermissionState(appContext, context.findActivity())
    )
    val cameraPermissionState: StateFlow<PermissionState> = _cameraState.asStateFlow()

    private val _locationState = MutableStateFlow(
        getLocationPermissionState(appContext, context.findActivity())
    )
    val locationPermissionState: StateFlow<PermissionState> = _locationState.asStateFlow()

    private val _sensorState = MutableStateFlow(
        getSensorPermissionState(appContext)
    )
    val sensorPermissionState: StateFlow<PermissionState> = _sensorState.asStateFlow()

    /**
     * Refreshes all tracked permission states (Camera, Location, Sensors).
     */
    fun refresh(
        activity: Activity? = null,
        cameraRequestedBefore: Boolean = false,
        locationRequestedBefore: Boolean = false,
    ) {
        _cameraState.value = getCameraPermissionState(
            context = appContext,
            activity = activity,
            hasRequestedBefore = cameraRequestedBefore,
        )
        _locationState.value = getLocationPermissionState(
            context = appContext,
            activity = activity,
            hasRequestedBefore = locationRequestedBefore,
        )
        _sensorState.value = getSensorPermissionState(appContext)
    }

    fun onCameraPermissionResult(granted: Boolean, activity: Activity? = null) {
        _cameraState.value = if (granted || isCameraPermissionGranted(appContext)) {
            PermissionState.Granted
        } else if (shouldShowPermissionRationale(activity, Manifest.permission.CAMERA)) {
            PermissionState.Rationale
        } else {
            PermissionState.Denied
        }
    }

    fun onLocationPermissionResult(
        grants: Map<String, Boolean>,
        activity: Activity? = null,
    ) {
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            isAnyLocationGranted(appContext)
        _locationState.value = if (granted) {
            PermissionState.Granted
        } else if (
            shouldShowPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ||
            shouldShowPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            PermissionState.Rationale
        } else {
            PermissionState.Denied
        }
    }

    fun canTriggerCameraHardware(): Boolean = canAccessCameraHardware(appContext)

    fun canTriggerGpsLocationHardware(): Boolean = canAccessGpsProvider(appContext)

    fun canTriggerNetworkLocationHardware(): Boolean = canAccessNetworkLocationProvider(appContext)

    fun canTriggerCompassSensors(): Boolean = canAccessCompassSensors(appContext)

    fun canTriggerLevelSensors(): Boolean = canAccessLevelSensors(appContext)

    companion object {
        /**
         * Small 16-bit request codes (< 65535) required by FragmentActivity / ActivityCompat.requestPermissions.
         */
        const val REQUEST_CODE_LOCATION: Int = 1001
        const val REQUEST_CODE_CAMERA: Int = 1002
        const val REQUEST_CODE_NOTIFICATIONS: Int = 1003

        private val _permissionRevision = MutableStateFlow(0)
        val permissionRevision: StateFlow<Int> = _permissionRevision.asStateFlow()

        fun notifyPermissionsUpdated(): Int {
            _permissionRevision.update { it + 1 }
            return _permissionRevision.value
        }

        /**
         * Requests runtime permissions using [ActivityCompat.requestPermissions] with a guaranteed
         * 16-bit request code. Fails gracefully and returns false if [activity] is null or throws.
         */
        fun requestPermissionsSafely(
            activity: Activity?,
            permissions: Array<String>,
            requestCode: Int,
        ): Boolean {
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                return false
            }
            val safeRequestCode = (requestCode and 0x7FFF).coerceAtLeast(1)
            return try {
                ActivityCompat.requestPermissions(activity, permissions, safeRequestCode)
                true
            } catch (err: Throwable) {
                AppErrorReporter.recordError("RequestPermissions", err)
                false
            }
        }

        /**
         * Pure classifier mapping granted and rationale flags to [PermissionState].
         */
        fun resolvePermissionState(
            isGranted: Boolean,
            shouldShowRationale: Boolean,
        ): PermissionState = when {
            isGranted -> PermissionState.Granted
            shouldShowRationale -> PermissionState.Rationale
            else -> PermissionState.Denied
        }

        fun isPermissionGranted(context: Context, permission: String): Boolean = runCatching {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }.onFailure { err ->
            AppErrorReporter.recordError("PermissionCheck", err)
        }.getOrDefault(false)

        fun shouldShowPermissionRationale(activity: Activity?, permission: String): Boolean {
            if (activity == null) return false
            return runCatching {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            }.onFailure { err ->
                AppErrorReporter.recordError("PermissionRationale", err)
            }.getOrDefault(false)
        }

        // --- Camera checks ---

        fun hasCameraHardware(context: Context): Boolean = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }.onFailure { err ->
            AppErrorReporter.recordError("CameraFeatureCheck", err)
        }.getOrDefault(false)

        fun isCameraPermissionGranted(context: Context): Boolean =
            isPermissionGranted(context, Manifest.permission.CAMERA)

        fun getCameraPermissionState(
            context: Context,
            activity: Activity? = context.findActivity(),
            hasRequestedBefore: Boolean = false,
        ): PermissionState {
            val granted = isCameraPermissionGranted(context)
            val rationale = !granted && (
                shouldShowPermissionRationale(activity, Manifest.permission.CAMERA) ||
                    !hasRequestedBefore
                )
            return resolvePermissionState(isGranted = granted, shouldShowRationale = rationale)
        }

        fun canAccessCameraHardware(context: Context): Boolean =
            hasCameraHardware(context) && isCameraPermissionGranted(context)

        // --- Location checks ---

        fun isFineLocationGranted(context: Context): Boolean =
            isPermissionGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)

        fun isCoarseLocationGranted(context: Context): Boolean =
            isPermissionGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

        fun isAnyLocationGranted(context: Context): Boolean =
            isFineLocationGranted(context) || isCoarseLocationGranted(context)

        fun getLocationPermissionState(
            context: Context,
            activity: Activity? = context.findActivity(),
            hasRequestedBefore: Boolean = false,
        ): PermissionState {
            val granted = isAnyLocationGranted(context)
            val systemRationale = shouldShowPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ||
                shouldShowPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
            val rationale = !granted && (systemRationale || !hasRequestedBefore)
            return resolvePermissionState(isGranted = granted, shouldShowRationale = rationale)
        }

        fun canAccessGpsProvider(context: Context): Boolean {
            if (!isFineLocationGranted(context)) return false
            val lm = runCatching {
                context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.getOrNull() ?: return false
            return runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        }

        fun canAccessNetworkLocationProvider(context: Context): Boolean {
            if (!isAnyLocationGranted(context)) return false
            val lm = runCatching {
                context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.getOrNull() ?: return false
            return runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        }

        // --- Notification checks (Android 13+) ---

        fun isNotificationPermissionGranted(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return isPermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        }

        fun getNotificationPermissionState(
            context: Context,
            activity: Activity? = context.findActivity(),
            hasRequestedBefore: Boolean = false,
        ): PermissionState {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return PermissionState.Granted
            val granted = isNotificationPermissionGranted(context)
            val rationale = !granted && (
                shouldShowPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS) ||
                    !hasRequestedBefore
                )
            return resolvePermissionState(isGranted = granted, shouldShowRationale = rationale)
        }

        // --- Sensor checks ---

        fun getSensorPermissionState(context: Context): PermissionState {
            val manager = runCatching {
                context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }.onFailure { err ->
                AppErrorReporter.recordError("SensorServiceCheck", err)
            }.getOrNull()
            return if (manager != null) PermissionState.Granted else PermissionState.Denied
        }

        fun canAccessCompassSensors(context: Context): Boolean {
            if (getSensorPermissionState(context) != PermissionState.Granted) return false
            val manager = runCatching {
                context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }.getOrNull() ?: return false
            return runCatching {
                val hasRotationVector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
                val hasFallbackPair = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                    manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
                hasRotationVector || hasFallbackPair
            }.getOrDefault(false)
        }

        fun canAccessLevelSensors(context: Context): Boolean {
            if (getSensorPermissionState(context) != PermissionState.Granted) return false
            val manager = runCatching {
                context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }.getOrNull() ?: return false
            return runCatching {
                manager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null ||
                    manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
            }.getOrDefault(false)
        }
    }
}
