package com.compass.app.ui.sky

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.SkyCatalog
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents

@Composable
internal fun SkyMapSheetsHost(
    viewModel: CompassViewModel,
    settings: AppSettings,
    loadedCatalog: SkyCatalog?,
    snapshot: SkyRenderSnapshot,
    simulatedTimeMillis: Long,
    timeOffsetMs: Long,
    isTimelapsePlaying: Boolean,
    isArEnabled: Boolean,
    effectiveLat: Double,
    effectiveLon: Double,
    poleFinderMode: PoleFinderMode,
    selectedTarget: SkyProjectionAndEvents.SkyTarget?,
    pathTarget: SkyProjectionAndEvents.SkyTarget?,
    showSearchSheet: Boolean,
    showTimeSheet: Boolean,
    showTonightSheet: Boolean,
    showLayersSheet: Boolean,
    showHelpersSheet: Boolean,
    showManualLocationDialog: Boolean,
    showCameraRationaleDialog: Boolean,
    onDismissSelected: () -> Unit,
    onFindFromDetail: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    onTogglePath: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    onAlignToTarget: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    onDismissSearch: () -> Unit,
    onSelectFromSearch: (SkyProjectionAndEvents.SkyTarget, Boolean) -> Unit,
    onDismissTime: () -> Unit,
    onSetTimeMillis: (Long) -> Unit,
    onResetTimeToNow: () -> Unit,
    onToggleTimelapse: () -> Unit,
    onDismissTonight: () -> Unit,
    onShowEventInSky: (Long, String) -> Unit,
    onSelectFromTonight: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    onDismissLayers: () -> Unit,
    onToggleArFromLayers: (Boolean) -> Unit,
    onOpenFullSettings: () -> Unit,
    onDismissHelpers: () -> Unit,
    onActivatePoleFinder: (PoleFinderMode) -> Unit,
    onSelectFromHelpers: (SkyProjectionAndEvents.SkyTarget, Boolean) -> Unit,
    onDismissManualLocation: () -> Unit,
    onConfirmManualLocation: (Double, Double) -> Unit,
    onDismissCameraRationale: () -> Unit,
    onConfirmCameraPermission: () -> Unit,
) {
    if (loadedCatalog != null) {
        selectedTarget?.let { target ->
            SkyObjectDetailSheet(
                target = target,
                snapshot = snapshot,
                timeFormat = settings.timeFormat,
                isFavorite = settings.skyFavorites.contains(target.id),
                isShowingPath = pathTarget?.id == target.id,
                canAlign = target.kind == SkyProjectionAndEvents.SkyTargetKind.STAR ||
                    target.kind == SkyProjectionAndEvents.SkyTargetKind.PLANET ||
                    target.kind == SkyProjectionAndEvents.SkyTargetKind.MOON,
                onDismiss = onDismissSelected,
                onToggleFavorite = { viewModel.toggleSkyFavorite(target.id) },
                onFindIt = { onFindFromDetail(target) },
                onTogglePath = { onTogglePath(target) },
                onAlignToTarget = { onAlignToTarget(target) },
            )
        }

        if (showSearchSheet) {
            SkySearchSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                onDismiss = onDismissSearch,
                onSelectTarget = onSelectFromSearch,
            )
        }

        if (showTimeSheet) {
            SkyTimeTravelSheet(
                simulatedTimeMillis = simulatedTimeMillis,
                timeOffsetMillis = timeOffsetMs,
                timeFormat = settings.timeFormat,
                isPlaying = isTimelapsePlaying,
                speed = settings.skyTimelapseSpeed,
                onDismiss = onDismissTime,
                onSetTimeMillis = onSetTimeMillis,
                onResetToNow = onResetTimeToNow,
                onTogglePlay = onToggleTimelapse,
                onSelectSpeed = { viewModel.setSkyTimelapseSpeed(it) },
            )
        }

        if (showTonightSheet) {
            SkyTonightAndEventsSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                timeFormat = settings.timeFormat,
                onDismiss = onDismissTonight,
                onShowEventInSky = onShowEventInSky,
                onSelectTarget = onSelectFromTonight,
            )
        }

        if (showLayersSheet) {
            SkyLayersQuickSheet(
                settings = settings,
                isArEnabled = isArEnabled,
                onDismiss = onDismissLayers,
                onMagnitudeLimitChanged = { viewModel.setSkyMagnitudeLimit(it) },
                onLabelDensityChanged = { viewModel.setSkyLabelDensity(it) },
                onNamesLanguageChanged = { viewModel.setSkyNamesLanguage(it) },
                onToggleNightRed = { viewModel.setSkyNightVisionRed(it) },
                onToggleAr = onToggleArFromLayers,
                onToggleConstellationLines = { viewModel.setSkyShowConstellationLines(it) },
                onToggleConstellationLabels = { viewModel.setSkyShowConstellationLabels(it) },
                onToggleStarLabels = { viewModel.setSkyShowStarLabels(it) },
                onTogglePlanets = { viewModel.setSkyShowPlanets(it) },
                onToggleSunMoon = { viewModel.setSkyShowSunMoon(it) },
                onToggleDsos = { viewModel.setSkyShowDsos(it) },
                onToggleMeteorShowers = { viewModel.setSkyShowMeteorShowers(it) },
                onToggleHorizon = { viewModel.setSkyShowHorizon(it) },
                onToggleEquator = { viewModel.setSkyShowEquator(it) },
                onToggleEcliptic = { viewModel.setSkyShowEcliptic(it) },
                onToggleRaDecGrid = { viewModel.setSkyShowRaDecGrid(it) },
                onToggleAltAzGrid = { viewModel.setSkyShowAltAzGrid(it) },
                onToggleMilkyWay = { viewModel.setSkyShowMilkyWay(it) },
                onOpenFullSettings = onOpenFullSettings,
            )
        }

        if (showHelpersSheet) {
            SkyHelpersSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                favorites = settings.skyFavorites,
                timeFormat = settings.timeFormat,
                activePoleFinder = poleFinderMode,
                onDismiss = onDismissHelpers,
                onActivatePoleFinder = onActivatePoleFinder,
                onSelectTarget = onSelectFromHelpers,
                onRemoveFavorite = { viewModel.toggleSkyFavorite(it) },
            )
        }
    }

    if (showManualLocationDialog) {
        SkyManualLocationDialog(
            initialLat = effectiveLat,
            initialLon = effectiveLon,
            onDismiss = onDismissManualLocation,
            onConfirm = onConfirmManualLocation,
        )
    }

    if (showCameraRationaleDialog) {
        AlertDialog(
            onDismissRequest = onDismissCameraRationale,
            properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
            title = { Text(stringResource(R.string.sky_ar_permission_title)) },
            text = { Text(stringResource(R.string.ar_camera_rationale)) },
            confirmButton = {
                Button(onClick = onConfirmCameraPermission) {
                    Text(stringResource(R.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCameraRationale) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}
