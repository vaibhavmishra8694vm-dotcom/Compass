package com.compass.app.ui.compass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.HapticStrength

internal fun performInteractionHaptic(
    haptic: HapticFeedback,
    strength: HapticStrength,
) {
    when (strength) {
        HapticStrength.OFF -> Unit
        HapticStrength.LIGHT -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        HapticStrength.STRONG -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompassTopBar(
    needsCalibrationAttention: Boolean,
    onOpenCalibration: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.compass_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = {
            TextButton(
                onClick = onOpenCalibration,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("calibrate_button"),
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Outlined.Gesture,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    if (needsCalibrationAttention) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                        )
                    }
                }
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.calibrate_button_label),
                    fontWeight = FontWeight.Medium,
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_content_description),
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
    )
}

@Composable
internal fun CompassFloatingActionButton(
    selectedTab: CompassTab,
    isPlacesLocked: Boolean,
    isDarkTheme: Boolean,
    onSaveCurrentPlace: () -> Unit,
    onAddPlaceOnPlacesTab: () -> Unit,
    onCalibrateOnLevelTab: () -> Unit,
) {
    val showFab = selectedTab != CompassTab.AR &&
        !(selectedTab == CompassTab.PLACES && isPlacesLocked)
    if (!showFab) return

    val fabIcon: ImageVector
    val fabLabel: String
    val fabTestTag: String
    val onFabClick: () -> Unit

    when (selectedTab) {
        CompassTab.COMPASS -> {
            fabIcon = Icons.Outlined.AddLocationAlt
            fabLabel = stringResource(R.string.fab_save_place)
            fabTestTag = "compass_save_place_fab"
            onFabClick = onSaveCurrentPlace
        }

        CompassTab.PLACES -> {
            fabIcon = Icons.Outlined.AddLocationAlt
            fabLabel = stringResource(R.string.fab_add_location)
            fabTestTag = "add_current_location_button"
            onFabClick = onAddPlaceOnPlacesTab
        }

        CompassTab.LEVEL -> {
            fabIcon = Icons.Outlined.Gesture
            fabLabel = stringResource(R.string.fab_calibrate)
            fabTestTag = "level_calibrate_fab"
            onFabClick = onCalibrateOnLevelTab
        }

        CompassTab.AR -> return
    }

    ExtendedFloatingActionButton(
        onClick = onFabClick,
        icon = {
            Icon(
                imageVector = fabIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        text = {
            Text(
                text = fabLabel,
                style = MaterialTheme.typography.labelLarge,
            )
        },
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = if (isDarkTheme) 2.dp else 4.dp,
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(fabTestTag),
    )
}

@Composable
internal fun CompassBottomNavBar(
    selectedTab: CompassTab,
    onSelectTab: (CompassTab) -> Unit,
    onOpenSkyMap: () -> Unit,
) {
    val navItemColors = NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBarItem(
            selected = selectedTab == CompassTab.COMPASS,
            onClick = { onSelectTab(CompassTab.COMPASS) },
            colors = navItemColors,
            icon = {
                Icon(
                    imageVector = if (selectedTab == CompassTab.COMPASS) Icons.Filled.Explore else Icons.Outlined.Explore,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_compass)) },
            modifier = Modifier.testTag("nav_tab_compass"),
        )
        NavigationBarItem(
            selected = selectedTab == CompassTab.PLACES,
            onClick = { onSelectTab(CompassTab.PLACES) },
            colors = navItemColors,
            icon = {
                Icon(
                    imageVector = if (selectedTab == CompassTab.PLACES) Icons.Filled.Place else Icons.Outlined.Place,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_places)) },
            modifier = Modifier.testTag("nav_tab_places"),
        )
        NavigationBarItem(
            selected = selectedTab == CompassTab.LEVEL,
            onClick = { onSelectTab(CompassTab.LEVEL) },
            colors = navItemColors,
            icon = {
                Icon(
                    imageVector = if (selectedTab == CompassTab.LEVEL) Icons.Filled.Adjust else Icons.Outlined.Adjust,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_level)) },
            modifier = Modifier.testTag("nav_tab_level"),
        )
        NavigationBarItem(
            selected = selectedTab == CompassTab.AR,
            onClick = { onSelectTab(CompassTab.AR) },
            colors = navItemColors,
            icon = {
                Icon(
                    imageVector = if (selectedTab == CompassTab.AR) Icons.Filled.CameraAlt else Icons.Outlined.CameraAlt,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_ar)) },
            modifier = Modifier.testTag("nav_tab_ar"),
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenSkyMap,
            colors = navItemColors,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.NightsStay,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.tab_sky)) },
            modifier = Modifier.testTag("nav_tab_sky"),
        )
    }
}
