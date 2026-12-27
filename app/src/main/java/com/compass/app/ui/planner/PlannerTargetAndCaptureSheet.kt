package com.compass.app.ui.planner

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.VerticalMode
import com.compass.app.data.Waypoint
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.sensors.rememberSkyOrientation
import com.compass.app.ui.ar.CameraXPreviewSurface
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.TargetInputMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlannerTargetAndObserverSheet(
    uiState: PlannerUiState,
    savedPlaces: List<Waypoint>,
    onSetObserver: (ObserverSource, Double, Double, Double, Double, String) -> Unit,
    onSetTargetFromCoords: (String, Double, Double, Double, Double, Double) -> Unit,
    onSetTargetManual: (String, Double, Double, Double, Double, Double?) -> Unit,
    onOpenAimCapture: () -> Unit,
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var obsSource by remember(uiState.observerSource) { mutableStateOf(uiState.observerSource) }
    var obsLatText by remember(uiState.observerLat) {
        mutableStateOf(uiState.observerLat?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var obsLonText by remember(uiState.observerLon) {
        mutableStateOf(uiState.observerLon?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var obsElevText by remember(uiState.observerElevationMeters) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.observerElevationMeters))
    }
    var obsHeightText by remember(uiState.observerHeightMeters) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.observerHeightMeters))
    }

    var targetMode by remember(uiState.targetInputMode) { mutableStateOf(uiState.targetInputMode) }
    var targetName by remember(uiState.target.name) { mutableStateOf(uiState.target.name) }
    var targetLatText by remember(uiState.target.targetLat) {
        mutableStateOf(uiState.target.targetLat?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var targetLonText by remember(uiState.target.targetLon) {
        mutableStateOf(uiState.target.targetLon?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var targetHeightText by remember(uiState.target.targetTopHeightMeters) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.target.targetTopHeightMeters))
    }
    var targetWidthText by remember(uiState.target.targetWidthMeters) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.target.targetWidthMeters))
    }
    var manualAzText by remember(uiState.target.azimuthDeg) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.target.azimuthDeg))
    }
    var manualTopElText by remember(uiState.target.topElevationDeg) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.target.topElevationDeg))
    }
    var manualBaseElText by remember(uiState.target.baseElevationDeg) {
        mutableStateOf(String.format(Locale.US, "%.1f", uiState.target.baseElevationDeg))
    }
    var manualAngWidthText by remember(uiState.target.angularWidthDeg) {
        mutableStateOf(String.format(Locale.US, "%.2f", uiState.target.angularWidthDeg))
    }
    var manualDistText by remember(uiState.target.distanceMeters) {
        mutableStateOf(uiState.target.distanceMeters?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isObserverFromMap by remember { mutableStateOf(false) }
    var isTargetFromMap by remember { mutableStateOf(false) }
    var mapPickerTarget by remember { mutableStateOf<String?>(null) } // "observer" or "target"
    val invalidCoordsText = stringResource(R.string.planner_invalid_coords_error)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = securePolicy),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Observer section
            Text(
                text = stringResource(R.string.planner_observer_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = obsSource == ObserverSource.CURRENT_GPS,
                    onClick = { obsSource = ObserverSource.CURRENT_GPS },
                    label = { Text(stringResource(R.string.planner_observer_gps)) },
                    modifier = Modifier.testTag("planner_obs_gps_chip"),
                )
                FilterChip(
                    selected = obsSource == ObserverSource.SAVED_PLACE,
                    onClick = { obsSource = ObserverSource.SAVED_PLACE },
                    label = { Text(stringResource(R.string.planner_observer_place)) },
                    modifier = Modifier.testTag("planner_obs_place_chip"),
                )
                FilterChip(
                    selected = obsSource == ObserverSource.MANUAL,
                    onClick = { obsSource = ObserverSource.MANUAL },
                    label = { Text(stringResource(R.string.planner_observer_manual)) },
                    modifier = Modifier.testTag("planner_obs_manual_chip"),
                )
            }

            if (obsSource == ObserverSource.SAVED_PLACE) {
                SavedPlacePickerRow(
                    places = savedPlaces,
                    onPick = { wp ->
                        obsLatText = String.format(Locale.US, "%.6f", wp.latitude)
                        obsLonText = String.format(Locale.US, "%.6f", wp.longitude)
                        if (wp.altitude != null) {
                            obsElevText = String.format(Locale.US, "%.1f", wp.altitude)
                        }
                    },
                )
            }

            if (obsSource != ObserverSource.CURRENT_GPS) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = obsLatText,
                        onValueChange = { obsLatText = it; isObserverFromMap = false },
                        label = { Text(stringResource(R.string.latitude_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_obs_lat_input"),
                    )
                    OutlinedTextField(
                        value = obsLonText,
                        onValueChange = { obsLonText = it; isObserverFromMap = false },
                        label = { Text(stringResource(R.string.longitude_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_obs_lon_input"),
                    )
                }
                OutlinedButton(
                    onClick = { mapPickerTarget = "observer" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planner_obs_choose_on_map_button"),
                ) {
                    Text(stringResource(R.string.map_picker_button))
                }
                if (isObserverFromMap) {
                    Text(
                        text = stringResource(R.string.map_picker_using_chosen_point),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = obsHeightText,
                    onValueChange = { obsHeightText = it },
                    label = { Text(stringResource(R.string.planner_observer_height_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("planner_obs_height_input"),
                )
                OutlinedTextField(
                    value = obsElevText,
                    onValueChange = { obsElevText = it },
                    label = { Text(stringResource(R.string.planner_observer_elev_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("planner_obs_elev_input"),
                )
            }

            // Target section
            Text(
                text = stringResource(R.string.planner_target_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = targetMode == TargetInputMode.LOCATION_AND_HEIGHT,
                    onClick = { targetMode = TargetInputMode.LOCATION_AND_HEIGHT },
                    label = { Text(stringResource(R.string.planner_target_mode_coords)) },
                    modifier = Modifier.testTag("planner_target_mode_coords_chip"),
                )
                FilterChip(
                    selected = targetMode == TargetInputMode.AIM_AND_CAPTURE,
                    onClick = {
                        onDismiss()
                        onOpenAimCapture()
                    },
                    label = { Text(stringResource(R.string.planner_target_mode_aim)) },
                    modifier = Modifier.testTag("planner_target_mode_aim_chip"),
                )
                FilterChip(
                    selected = targetMode == TargetInputMode.MANUAL_ANGLES,
                    onClick = { targetMode = TargetInputMode.MANUAL_ANGLES },
                    label = { Text(stringResource(R.string.planner_target_mode_manual)) },
                    modifier = Modifier.testTag("planner_target_mode_manual_chip"),
                )
            }

            OutlinedTextField(
                value = targetName,
                onValueChange = { targetName = it.take(50) },
                label = { Text(stringResource(R.string.planner_target_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("planner_target_name_input"),
            )

            if (targetMode == TargetInputMode.LOCATION_AND_HEIGHT) {
                SavedPlacePickerRow(
                    places = savedPlaces,
                    onPick = { wp ->
                        targetName = wp.name
                        targetLatText = String.format(Locale.US, "%.6f", wp.latitude)
                        targetLonText = String.format(Locale.US, "%.6f", wp.longitude)
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetLatText,
                        onValueChange = { targetLatText = it; isTargetFromMap = false },
                        label = { Text(stringResource(R.string.latitude_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_target_lat_input"),
                    )
                    OutlinedTextField(
                        value = targetLonText,
                        onValueChange = { targetLonText = it; isTargetFromMap = false },
                        label = { Text(stringResource(R.string.longitude_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_target_lon_input"),
                    )
                }
                OutlinedButton(
                    onClick = { mapPickerTarget = "target" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planner_target_choose_on_map_button"),
                ) {
                    Text(stringResource(R.string.map_picker_button))
                }
                if (isTargetFromMap) {
                    Text(
                        text = stringResource(R.string.map_picker_using_chosen_point),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetHeightText,
                        onValueChange = { targetHeightText = it },
                        label = { Text(stringResource(R.string.planner_target_height_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_target_height_input"),
                    )
                    OutlinedTextField(
                        value = targetWidthText,
                        onValueChange = { targetWidthText = it },
                        label = { Text(stringResource(R.string.planner_target_width_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_target_width_input"),
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualAzText,
                        onValueChange = { manualAzText = it },
                        label = { Text(stringResource(R.string.planner_target_azimuth_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_manual_az_input"),
                    )
                    OutlinedTextField(
                        value = manualTopElText,
                        onValueChange = { manualTopElText = it },
                        label = { Text(stringResource(R.string.planner_target_top_el_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_manual_top_el_input"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualBaseElText,
                        onValueChange = { manualBaseElText = it },
                        label = { Text(stringResource(R.string.planner_target_base_el_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_manual_base_el_input"),
                    )
                    OutlinedTextField(
                        value = manualAngWidthText,
                        onValueChange = { manualAngWidthText = it },
                        label = { Text(stringResource(R.string.planner_target_ang_width_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("planner_manual_ang_width_input"),
                    )
                }
                OutlinedTextField(
                    value = manualDistText,
                    onValueChange = { manualDistText = it },
                    label = { Text(stringResource(R.string.planner_target_distance_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("planner_manual_dist_input"),
                )
            }

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = {
                    val obsH = obsHeightText.trim().toDoubleOrNull() ?: uiState.observerHeightMeters
                    val obsElev = obsElevText.trim().toDoubleOrNull() ?: uiState.observerElevationMeters
                    if (obsSource != ObserverSource.CURRENT_GPS) {
                        val oLat = obsLatText.trim().toDoubleOrNull()
                        val oLon = obsLonText.trim().toDoubleOrNull()
                        if (oLat == null || oLon == null || oLat !in -90.0..90.0 || oLon !in -180.0..180.0) {
                            errorMessage = invalidCoordsText
                            return@Button
                        }
                        onSetObserver(obsSource, oLat, oLon, obsElev, obsH, "")
                    } else if (uiState.observerLat != null && uiState.observerLon != null) {
                        onSetObserver(
                            ObserverSource.CURRENT_GPS,
                            uiState.observerLat,
                            uiState.observerLon,
                            obsElev,
                            obsH,
                            "",
                        )
                    }

                    if (targetMode == TargetInputMode.LOCATION_AND_HEIGHT) {
                        val tLat = targetLatText.trim().toDoubleOrNull()
                        val tLon = targetLonText.trim().toDoubleOrNull()
                        if (tLat == null || tLon == null || tLat !in -90.0..90.0 || tLon !in -180.0..180.0) {
                            errorMessage = invalidCoordsText
                            return@Button
                        }
                        val tH = targetHeightText.trim().toDoubleOrNull() ?: 50.0
                        val tW = targetWidthText.trim().toDoubleOrNull() ?: 20.0
                        onSetTargetFromCoords(targetName, tLat, tLon, tH, tW, obsH)
                    } else {
                        val az = manualAzText.trim().toDoubleOrNull() ?: uiState.target.azimuthDeg
                        val topEl = manualTopElText.trim().toDoubleOrNull() ?: uiState.target.topElevationDeg
                        val baseEl = manualBaseElText.trim().toDoubleOrNull() ?: 0.0
                        val angW = manualAngWidthText.trim().toDoubleOrNull() ?: 1.5
                        val dist = manualDistText.trim().toDoubleOrNull()
                        onSetTargetManual(targetName, az, topEl, baseEl, angW, dist)
                    }
                    errorMessage = null
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("planner_apply_target_button"),
            ) {
                Text(stringResource(R.string.planner_apply_button))
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (mapPickerTarget != null) {
        val isObs = mapPickerTarget == "observer"
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = if (isObs) obsLatText.trim().toDoubleOrNull() else targetLatText.trim().toDoubleOrNull(),
            initialLongitude = if (isObs) obsLonText.trim().toDoubleOrNull() else targetLonText.trim().toDoubleOrNull(),
            onDismiss = { mapPickerTarget = null },
            onPicked = { picked ->
                if (isObs) {
                    obsSource = ObserverSource.MANUAL
                    obsLatText = String.format(Locale.US, "%.6f", picked.latitude)
                    obsLonText = String.format(Locale.US, "%.6f", picked.longitude)
                    isObserverFromMap = true
                } else {
                    targetLatText = String.format(Locale.US, "%.6f", picked.latitude)
                    targetLonText = String.format(Locale.US, "%.6f", picked.longitude)
                    if (!picked.name.isNullOrBlank() && targetName.isBlank()) {
                        targetName = picked.name.take(50)
                    }
                    isTargetFromMap = true
                }
                errorMessage = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPlacePickerRow(
    places: List<Waypoint>,
    onPick: (Waypoint) -> Unit,
) {
    if (places.isEmpty()) {
        Text(
            text = stringResource(R.string.planner_no_saved_places),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.planner_pick_saved_place),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            places.take(8).forEach { wp ->
                FilterChip(
                    selected = false,
                    onClick = { onPick(wp) },
                    leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(wp.name) },
                )
            }
        }
    }
}

/**
 * Upright "Aim & Capture" modal sheet: holds live heading (True North) + pitch reticle over
 * the existing CameraXPreviewSurface when camera is permitted, or a clean heading-only strip fallback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerAimCaptureSheet(
    declinationDegrees: Float?,
    smoothing: HeadingSmoothing,
    onCaptured: (azimuthDeg: Double, elevationDeg: Double, distanceMeters: Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val securePolicy = LocalSecureFlagPolicy.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var cameraGranted by remember { mutableStateOf(PermissionManager.canAccessCameraHardware(context)) }
    var cameraFailed by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraGranted = granted && PermissionManager.canAccessCameraHardware(context)
    }

    val compassState = rememberCompassHeading(
        smoothing = smoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = false,
    )
    val activeMagHeading = (compassState.sensorStatus as? CompassSensorStatus.Active)?.headingDegrees
    val trueHeading = activeMagHeading?.let { mag ->
        DirectionUtils.normalizeAngle(mag + (declinationDegrees ?: 0f))
    }
    val orientation by rememberSkyOrientation(
        enabled = true,
        compassAzimuthDeg = trueHeading,
        smoothing = smoothing,
        declinationDeg = (declinationDegrees ?: 0f).toDouble(),
    )

    var distText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = securePolicy),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.planner_aim_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.planner_aim_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (cameraGranted && !cameraFailed) {
                    CameraXPreviewSurface(
                        onCameraBound = {},
                        onCameraUnavailable = { cameraFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.planner_aim_heading_only),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!cameraFailed) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("planner_aim_enable_camera_button"),
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.planner_aim_enable_camera))
                            }
                        }
                    }
                }

                // Crosshair reticle overlay
                val reticleColor = MaterialTheme.colorScheme.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    drawCircle(
                        color = reticleColor,
                        radius = 28.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawLine(
                        color = reticleColor,
                        start = Offset(cx - 40.dp.toPx(), cy),
                        end = Offset(cx + 40.dp.toPx(), cy),
                        strokeWidth = 2.dp.toPx(),
                    )
                    drawLine(
                        color = reticleColor,
                        start = Offset(cx, cy - 40.dp.toPx()),
                        end = Offset(cx, cy + 40.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                    )
                }

                // Live Az & El pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp),
                ) {
                    Text(
                        text = String.format(
                            Locale.getDefault(),
                            "Az %.1f° True · El %.1f°",
                            orientation.azimuthDeg,
                            orientation.altitudeDeg,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            OutlinedTextField(
                value = distText,
                onValueChange = { distText = it },
                label = { Text(stringResource(R.string.planner_target_distance_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("planner_aim_dist_input"),
            )

            Button(
                onClick = {
                    onCaptured(
                        orientation.azimuthDeg,
                        orientation.altitudeDeg,
                        distText.trim().toDoubleOrNull(),
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("planner_aim_capture_button"),
            ) {
                Icon(Icons.Outlined.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.planner_aim_capture_button))
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
