package com.compass.app.ui.metal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode

@Composable
internal fun MetalDetectorControlsSection(
    activeMode: MetalDetectorMode,
    audioStyle: MetalAudioStyle,
    hapticsEnabled: Boolean,
    onCalibrateHere: () -> Unit,
    onOpenSensorCal: () -> Unit,
    onOpenFindSpot: () -> Unit,
    onSelectAudioStyle: (MetalAudioStyle) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onCalibrateHere,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("metal_calibrate_here_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.MyLocation,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (activeMode == MetalDetectorMode.PINPOINT) {
                    stringResource(R.string.metal_detector_pinpoint_here_button)
                } else {
                    stringResource(R.string.metal_detector_calibrate_here_button)
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onOpenSensorCal,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("metal_calibrate_sensor_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ScreenRotation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.metal_detector_calibrate_sensor_button),
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = onOpenFindSpot,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("metal_find_spot_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Explore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.metal_detector_find_spot_button),
                    maxLines = 1,
                )
            }
        }

        val audioOptions = listOf(
            MetalAudioStyle.TONE to stringResource(R.string.metal_detector_audio_tone),
            MetalAudioStyle.PULSE to stringResource(R.string.metal_detector_audio_pulse),
            MetalAudioStyle.OFF to stringResource(R.string.metal_detector_audio_off),
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("metal_audio_style_selector"),
        ) {
            audioOptions.forEachIndexed { index, (style, label) ->
                SegmentedButton(
                    selected = audioStyle == style,
                    onClick = { if (style != audioStyle) onSelectAudioStyle(style) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = audioOptions.size),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(text = label, maxLines = 1)
                }
            }
        }

        if (hapticsEnabled) {
            FilledTonalButton(
                onClick = { onSetHapticsEnabled(false) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("metal_haptics_toggle_button"),
            ) {
                Icon(imageVector = Icons.Outlined.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.metal_detector_haptics_on))
            }
        } else {
            OutlinedButton(
                onClick = { onSetHapticsEnabled(true) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("metal_haptics_toggle_button"),
            ) {
                Icon(imageVector = Icons.Outlined.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.metal_detector_haptics_off))
            }
        }
    }
}
