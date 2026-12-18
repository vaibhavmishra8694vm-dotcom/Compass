package com.compass.app.ui.ar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.clampArAlignmentOffsetDeg
import com.compass.app.sensors.effectiveArAlignmentDeg
import com.compass.app.sensors.formatCalibrationAge
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.DirectionUtils
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CelestialAlignTarget {
    MOON,
    SUN,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArCelestialCheckSheet(
    currentRecord: ArAlignmentRecord,
    nowMillis: Long,
    currentCrosshairHeadingDeg: Float?,
    sunAzimuthOnDialDeg: Float?,
    sunAltitudeDeg: Float?,
    moonAzimuthOnDialDeg: Float?,
    moonAltitudeDeg: Float?,
    onSaveAlignment: (ArAlignmentRecord) -> Unit,
    onClearAlignment: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialTarget = remember(moonAltitudeDeg, moonAzimuthOnDialDeg, sunAzimuthOnDialDeg) {
        when {
            moonAzimuthOnDialDeg != null && (moonAltitudeDeg ?: -90f) > 0f -> CelestialAlignTarget.MOON
            sunAzimuthOnDialDeg != null -> CelestialAlignTarget.SUN
            else -> CelestialAlignTarget.MOON
        }
    }
    var selectedTarget by remember { mutableStateOf(initialTarget) }

    val savedActiveOffsetDeg = remember(currentRecord, nowMillis) {
        effectiveArAlignmentDeg(currentRecord, nowMillis)
    }
    var draftOffsetDeg by remember(currentRecord) { mutableFloatStateOf(savedActiveOffsetDeg) }
    var applyToWholeCompass by remember(currentRecord) {
        mutableStateOf(currentRecord.applyToWholeCompass)
    }
    var wasClampedNoteShown by remember { mutableStateOf(false) }

    val selectedLabel = stringResource(
        if (selectedTarget == CelestialAlignTarget.MOON) R.string.moon_label else R.string.sun_label,
    )
    val selectedAzimuthDeg = if (selectedTarget == CelestialAlignTarget.MOON) {
        moonAzimuthOnDialDeg
    } else {
        sunAzimuthOnDialDeg
    }
    val baseHeadingWithoutSavedArDeg = remember(currentCrosshairHeadingDeg, savedActiveOffsetDeg) {
        currentCrosshairHeadingDeg?.let { DirectionUtils.normalizeAngle(it - savedActiveOffsetDeg) }
    }
    val previewHeadingDeg = remember(baseHeadingWithoutSavedArDeg, draftOffsetDeg) {
        baseHeadingWithoutSavedArDeg?.let { DirectionUtils.normalizeAngle(it + draftOffsetDeg) }
    }
    val remainingErrorDeg = remember(previewHeadingDeg, selectedAzimuthDeg) {
        if (previewHeadingDeg != null && selectedAzimuthDeg != null) {
            DirectionUtils.shortestAngleDelta(previewHeadingDeg, selectedAzimuthDeg)
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("ar_celestial_check_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.ar_align_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ar_align_eye_safety_card"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.ar_align_eye_safety_warning),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Text(
                text = stringResource(R.string.ar_align_pick_body_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = selectedTarget == CelestialAlignTarget.MOON,
                    onClick = { selectedTarget = CelestialAlignTarget.MOON },
                    label = { Text(stringResource(R.string.moon_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    enabled = moonAzimuthOnDialDeg != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_pick_moon_chip"),
                )
                FilterChip(
                    selected = selectedTarget == CelestialAlignTarget.SUN,
                    onClick = { selectedTarget = CelestialAlignTarget.SUN },
                    label = { Text(stringResource(R.string.sun_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    enabled = sunAzimuthOnDialDeg != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_pick_sun_chip"),
                )
            }

            if (previewHeadingDeg != null && selectedAzimuthDeg != null && remainingErrorDeg != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(
                            R.string.ar_align_remaining_error_format,
                            remainingErrorDeg,
                            previewHeadingDeg.roundToInt() % 360,
                            selectedLabel,
                            selectedAzimuthDeg.roundToInt() % 360,
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(12.dp)
                            .testTag("ar_align_remaining_error_text"),
                    )
                }
            }

            if (baseHeadingWithoutSavedArDeg != null && selectedAzimuthDeg != null) {
                OutlinedButton(
                    onClick = {
                        val rawDelta = DirectionUtils.shortestAngleDelta(
                            baseHeadingWithoutSavedArDeg,
                            selectedAzimuthDeg,
                        )
                        val clamped = clampArAlignmentOffsetDeg(rawDelta)
                        wasClampedNoteShown = abs(rawDelta) > CalibrationHygieneConstants.AR_ALIGNMENT_MAX_ABS_DEG
                        draftOffsetDeg = clamped
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_snap_button"),
                ) {
                    Text(text = stringResource(R.string.ar_align_snap_to_crosshair))
                }
            }

            Text(
                text = stringResource(R.string.ar_align_offset_label_format, draftOffsetDeg),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("ar_align_offset_readout"),
            )

            if (wasClampedNoteShown) {
                Text(
                    text = stringResource(R.string.ar_align_clamped_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        wasClampedNoteShown = false
                        draftOffsetDeg = clampArAlignmentOffsetDeg(draftOffsetDeg - 0.5f)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_nudge_left_button"),
                ) {
                    Text("-0.5°")
                }
                Slider(
                    value = draftOffsetDeg,
                    onValueChange = {
                        wasClampedNoteShown = false
                        draftOffsetDeg = clampArAlignmentOffsetDeg(it)
                    },
                    valueRange = -CalibrationHygieneConstants.AR_ALIGNMENT_MAX_ABS_DEG..CalibrationHygieneConstants.AR_ALIGNMENT_MAX_ABS_DEG,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ar_align_offset_slider"),
                )
                OutlinedButton(
                    onClick = {
                        wasClampedNoteShown = false
                        draftOffsetDeg = clampArAlignmentOffsetDeg(draftOffsetDeg + 0.5f)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_nudge_right_button"),
                ) {
                    Text("+0.5°")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ar_align_apply_global_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.ar_align_apply_global_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = applyToWholeCompass,
                        onCheckedChange = { applyToWholeCompass = it },
                        modifier = Modifier.testTag("ar_align_apply_global_switch"),
                    )
                }
            }

            if (currentRecord.hasOffset) {
                Text(
                    text = formatCalibrationAge(currentRecord.updatedAtMillis, nowMillis) +
                        if (currentRecord.isExpired(nowMillis)) " • ${stringResource(R.string.settings_cal_status_expired)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onClearAlignment()
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_clear_button"),
                ) {
                    Text(stringResource(R.string.ar_align_clear_button))
                }
                Button(
                    onClick = {
                        onSaveAlignment(
                            ArAlignmentRecord(
                                offsetDeg = clampArAlignmentOffsetDeg(draftOffsetDeg),
                                updatedAtMillis = nowMillis,
                                applyToWholeCompass = applyToWholeCompass,
                            ),
                        )
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .minimumInteractiveComponentSize()
                        .testTag("ar_align_save_button"),
                ) {
                    Text(stringResource(R.string.ar_align_save_button))
                }
            }
        }
    }
}
