package com.compass.app.ui.compass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.NorthMode

/**
 * 4-column quick-action icon grid using soft squircle containers that adapt cleanly
 * between Light Mode and Dark Mode.
 */
@Composable
internal fun QuickActionsGrid(
    northMode: NorthMode,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    isVastuEnabled: Boolean,
    isBearingLocked: Boolean,
    canLockBearing: Boolean,
    isBacktrackActive: Boolean,
    isDarkTheme: Boolean,
    onToggleNorthMode: () -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onShareMyLocation: () -> Unit,
    onToggleVastu: () -> Unit,
    onToggleBearingLock: () -> Unit,
    onBacktrackTileClick: () -> Unit,
    onOpenMetalDetector: () -> Unit,
    onOpenVibrationMeter: () -> Unit,
    onOpenPlanner: () -> Unit = {},
    onOpenPanchang: () -> Unit = {},
    onOpenNamaz: () -> Unit = {},
    onOpenBirthdaySky: () -> Unit = {},
) {
    val isTrueNorth = northMode == NorthMode.TRUE_NORTH

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_actions_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = if (isTrueNorth) {
                    stringResource(R.string.quick_action_true_north)
                } else {
                    stringResource(R.string.quick_action_mag_north)
                },
                icon = if (isTrueNorth) Icons.Filled.Explore else Icons.Outlined.Explore,
                isSelected = isTrueNorth,
                isDarkTheme = isDarkTheme,
                onClick = onToggleNorthMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("main_north_true_button"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_qibla),
                icon = if (isQiblaEnabled) Icons.Filled.Mosque else Icons.Outlined.Mosque,
                isSelected = isQiblaEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleQibla,
                modifier = Modifier
                    .weight(1f)
                    .testTag("qibla_toggle_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_sun_moon),
                icon = if (isSunMoonEnabled) Icons.Filled.WbSunny else Icons.Outlined.WbSunny,
                isSelected = isSunMoonEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleSunMoon,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sun_moon_toggle_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_share_location),
                icon = Icons.Outlined.Share,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onShareMyLocation,
                modifier = Modifier
                    .weight(1f)
                    .testTag("share_my_location_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = stringResource(R.string.quick_action_vastu),
                icon = if (isVastuEnabled) Icons.Filled.HomeWork else Icons.Outlined.HomeWork,
                isSelected = isVastuEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleVastu,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vastu_toggle_chip"),
            )

            QuickActionGridTile(
                label = if (isBearingLocked) {
                    stringResource(R.string.quick_action_locked)
                } else {
                    stringResource(R.string.quick_action_lock)
                },
                icon = if (isBearingLocked) Icons.Filled.Lock else Icons.Outlined.Lock,
                isSelected = isBearingLocked,
                enabled = isBearingLocked || canLockBearing,
                isDarkTheme = isDarkTheme,
                onClick = onToggleBearingLock,
                modifier = Modifier
                    .weight(1f)
                    .testTag("lock_bearing_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_backtrack),
                icon = Icons.Outlined.Route,
                isSelected = isBacktrackActive,
                isDarkTheme = isDarkTheme,
                onClick = onBacktrackTileClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("backtrack_quick_tile"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_metal),
                icon = Icons.Outlined.Radar,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenMetalDetector,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metal_detector_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = stringResource(R.string.quick_action_vibration),
                icon = Icons.Outlined.GraphicEq,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenVibrationMeter,
                accessibilityDescription = stringResource(R.string.vibration_screen_title),
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_meter_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_planner),
                icon = Icons.Outlined.CenterFocusStrong,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenPlanner,
                accessibilityDescription = stringResource(R.string.planner_screen_title),
                modifier = Modifier
                    .weight(1f)
                    .testTag("planner_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.panchang_chip_label),
                icon = Icons.Outlined.CalendarMonth,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenPanchang,
                accessibilityDescription = stringResource(R.string.panchang_screen_title),
                modifier = Modifier
                    .weight(1f)
                    .testTag("panchang_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.namaz_chip_label),
                icon = Icons.Outlined.AccessTime,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenNamaz,
                accessibilityDescription = stringResource(R.string.panchang_tab_namaz),
                modifier = Modifier
                    .weight(1f)
                    .testTag("namaz_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = stringResource(R.string.quick_action_birthday_sky),
                icon = Icons.Outlined.Cake,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenBirthdaySky,
                accessibilityDescription = stringResource(R.string.birthday_sky_title),
                modifier = Modifier
                    .weight(1f)
                    .testTag("birthday_sky_chip"),
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickActionGridTile(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityDescription: String = label,
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val labelColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            shadowElevation = if (!isDarkTheme && !isSelected) 2.dp else 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = accessibilityDescription,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
