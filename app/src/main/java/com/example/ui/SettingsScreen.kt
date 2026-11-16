package com.example.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.canAuthenticateAppLock
import kotlinx.coroutines.launch
import com.example.data.AltitudeUnit
import com.example.data.AppSettings
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import com.example.data.HeadingSmoothing
import com.example.data.NorthMode
import com.example.data.ThemePreference
import com.example.data.VerticalMode

private enum class ActiveChoiceSheet {
    THEME,
    SMOOTHING,
    VERTICAL_MODE,
}

/**
 * Full Material 3 Settings screen inspired by Google Pay:
 * - Clean elevated white/slate section cards with 22dp rounded corners and no harsh borders
 * - Soft circular icon badges per row
 * - Rounded modal bottom sheets for option selection and reset confirmation
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onNavigateBack: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSelectNorthMode: (NorthMode) -> Unit,
    onSelectSmoothing: (HeadingSmoothing) -> Unit,
    onSelectVerticalMode: (VerticalMode) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSelectDistanceUnit: (DistanceUnit) -> Unit,
    onSelectAltitudeUnit: (AltitudeUnit) -> Unit,
    onSelectCoordinateFormat: (CoordinateFormat) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onResetToDefaults: () -> Unit,
    modifier: Modifier = Modifier,
    onSetAppLockEnabled: (Boolean) -> Unit = {},
    onSetHideInRecents: (Boolean) -> Unit = {},
    onSetShowShareLocationNotice: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val appLockUnavailableMessage = stringResource(R.string.settings_app_lock_unavailable)
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var activeSheet by remember { mutableStateOf<ActiveChoiceSheet?>(null) }
    var showResetConfirmation by remember { mutableStateOf(false) }

    fun pulseIfEnabled() {
        if (settings.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 1. Appearance
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_appearance),
                        isDarkTheme = isDarkTheme,
                    ) {
                        val themeLabel = when (settings.theme) {
                            ThemePreference.SYSTEM -> stringResource(R.string.theme_system)
                            ThemePreference.LIGHT -> stringResource(R.string.theme_light)
                            ThemePreference.DARK -> stringResource(R.string.theme_dark)
                        }
                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_theme_title),
                            supporting = themeLabel,
                            icon = Icons.Outlined.BrightnessAuto,
                            onClick = { activeSheet = ActiveChoiceSheet.THEME },
                            testTag = "setting_theme_item",
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SectionDivider()
                            SwitchSettingItem(
                                headline = stringResource(R.string.settings_dynamic_color_title),
                                supporting = stringResource(R.string.settings_dynamic_color_subtitle),
                                icon = Icons.Outlined.Palette,
                                checked = settings.dynamicColor,
                                onCheckedChange = { enabled ->
                                    pulseIfEnabled()
                                    onSetDynamicColor(enabled)
                                },
                                testTag = "setting_dynamic_color_switch",
                            )
                        }
                    }
                }

                // 2. Compass
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_compass),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_north_mode_title),
                            icon = Icons.Outlined.Explore,
                            options = listOf(
                                NorthMode.TRUE_NORTH to stringResource(R.string.north_mode_true),
                                NorthMode.MAGNETIC_NORTH to stringResource(R.string.north_mode_magnetic),
                            ),
                            selected = settings.northMode,
                            onSelect = { mode ->
                                if (mode != settings.northMode) {
                                    pulseIfEnabled()
                                    onSelectNorthMode(mode)
                                }
                            },
                            testTagPrefix = "setting_north",
                        )

                        SectionDivider()

                        val smoothingLabel = when (settings.headingSmoothing) {
                            HeadingSmoothing.LOW -> stringResource(R.string.smoothing_low)
                            HeadingSmoothing.MEDIUM -> stringResource(R.string.smoothing_medium)
                            HeadingSmoothing.HIGH -> stringResource(R.string.smoothing_high)
                        }
                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_heading_smoothing_title),
                            supporting = smoothingLabel,
                            icon = Icons.Outlined.Tune,
                            onClick = { activeSheet = ActiveChoiceSheet.SMOOTHING },
                            testTag = "setting_smoothing_item",
                        )

                        SectionDivider()

                        val verticalModeLabel = when (settings.verticalMode) {
                            VerticalMode.AUTO -> stringResource(R.string.vertical_mode_auto)
                            VerticalMode.ALWAYS_FLAT -> stringResource(R.string.vertical_mode_always_flat)
                            VerticalMode.ALWAYS_VERTICAL -> stringResource(R.string.vertical_mode_always_vertical)
                        }
                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_vertical_mode_title),
                            supporting = verticalModeLabel,
                            icon = Icons.Outlined.ScreenRotation,
                            onClick = { activeSheet = ActiveChoiceSheet.VERTICAL_MODE },
                            testTag = "setting_vertical_mode_item",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_keep_screen_on_title),
                            supporting = stringResource(R.string.settings_keep_screen_on_subtitle),
                            icon = Icons.Outlined.ScreenLockPortrait,
                            checked = settings.keepScreenOn,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetKeepScreenOn(enabled)
                            },
                            testTag = "setting_keep_screen_on_switch",
                        )
                    }
                }

                // 3. Units
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_units),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_distance_unit_title),
                            icon = Icons.Outlined.Straighten,
                            options = listOf(
                                DistanceUnit.KM to stringResource(R.string.unit_km_short),
                                DistanceUnit.MILES to stringResource(R.string.unit_miles_short),
                            ),
                            selected = settings.distanceUnit,
                            onSelect = { unit ->
                                if (unit != settings.distanceUnit) {
                                    pulseIfEnabled()
                                    onSelectDistanceUnit(unit)
                                }
                            },
                            testTagPrefix = "setting_distance",
                        )

                        SectionDivider()

                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_altitude_unit_title),
                            icon = Icons.Outlined.Straighten,
                            options = listOf(
                                AltitudeUnit.METERS to stringResource(R.string.unit_meters_short),
                                AltitudeUnit.FEET to stringResource(R.string.unit_feet_short),
                            ),
                            selected = settings.altitudeUnit,
                            onSelect = { unit ->
                                if (unit != settings.altitudeUnit) {
                                    pulseIfEnabled()
                                    onSelectAltitudeUnit(unit)
                                }
                            },
                            testTagPrefix = "setting_altitude",
                        )

                        SectionDivider()

                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_coordinate_format_title),
                            icon = Icons.Outlined.LocationOn,
                            options = listOf(
                                CoordinateFormat.DECIMAL to stringResource(R.string.coord_decimal),
                                CoordinateFormat.DMS to stringResource(R.string.coord_dms),
                            ),
                            selected = settings.coordinateFormat,
                            onSelect = { format ->
                                if (format != settings.coordinateFormat) {
                                    pulseIfEnabled()
                                    onSelectCoordinateFormat(format)
                                }
                            },
                            testTagPrefix = "setting_coord",
                        )
                    }
                }

                // 4. Privacy
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_privacy),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_app_lock_title),
                            supporting = stringResource(R.string.settings_app_lock_subtitle),
                            icon = Icons.Outlined.Lock,
                            checked = settings.appLockEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !canAuthenticateAppLock(context)) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(appLockUnavailableMessage)
                                    }
                                } else {
                                    pulseIfEnabled()
                                    onSetAppLockEnabled(enabled)
                                }
                            },
                            testTag = "setting_app_lock_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_hide_recents_title),
                            supporting = stringResource(R.string.settings_hide_recents_subtitle),
                            icon = Icons.Outlined.VisibilityOff,
                            checked = settings.hideInRecents,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetHideInRecents(enabled)
                            },
                            testTag = "setting_hide_recents_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_share_notice_title),
                            supporting = stringResource(R.string.settings_share_notice_subtitle),
                            icon = Icons.Outlined.PrivacyTip,
                            checked = settings.showShareLocationNotice,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetShowShareLocationNotice(enabled)
                            },
                            testTag = "setting_share_notice_switch",
                        )
                    }
                }

                // 5. Feedback
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_feedback),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_haptics_title),
                            supporting = stringResource(R.string.settings_haptics_subtitle),
                            icon = Icons.Outlined.Vibration,
                            checked = settings.hapticsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSetHapticsEnabled(enabled)
                            },
                            testTag = "setting_haptics_switch",
                        )
                    }
                }

                // 6. About & Reset
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_about),
                        isDarkTheme = isDarkTheme,
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(
                                        R.string.settings_about_version_format,
                                        BuildConfig.VERSION_NAME,
                                    ),
                                )
                            },
                            leadingContent = {
                                SettingIconBadge(
                                    icon = Icons.Outlined.Info,
                                    highlighted = true,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        SectionDivider()

                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.settings_about_offline_title),
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text(text = stringResource(R.string.settings_about_offline_subtitle))
                            },
                            leadingContent = {
                                SettingIconBadge(icon = Icons.Outlined.WifiOff)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        SectionDivider()

                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.settings_reset_title),
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text(text = stringResource(R.string.settings_reset_subtitle))
                            },
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable(role = Role.Button) {
                                    showResetConfirmation = true
                                }
                                .testTag("setting_reset_defaults_item"),
                        )
                    }
                }
            }
        }
    }

    when (activeSheet) {
        ActiveChoiceSheet.THEME -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_theme_title),
                options = listOf(
                    ThemePreference.SYSTEM to stringResource(R.string.theme_system),
                    ThemePreference.LIGHT to stringResource(R.string.theme_light),
                    ThemePreference.DARK to stringResource(R.string.theme_dark),
                ),
                selected = settings.theme,
                onSelect = { theme ->
                    pulseIfEnabled()
                    onSelectTheme(theme)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.SMOOTHING -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_heading_smoothing_title),
                options = listOf(
                    HeadingSmoothing.LOW to stringResource(R.string.smoothing_low),
                    HeadingSmoothing.MEDIUM to stringResource(R.string.smoothing_medium),
                    HeadingSmoothing.HIGH to stringResource(R.string.smoothing_high),
                ),
                selected = settings.headingSmoothing,
                onSelect = { level ->
                    pulseIfEnabled()
                    onSelectSmoothing(level)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.VERTICAL_MODE -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_vertical_mode_title),
                options = listOf(
                    VerticalMode.AUTO to stringResource(R.string.vertical_mode_auto),
                    VerticalMode.ALWAYS_FLAT to stringResource(R.string.vertical_mode_always_flat),
                    VerticalMode.ALWAYS_VERTICAL to stringResource(R.string.vertical_mode_always_vertical),
                ),
                selected = settings.verticalMode,
                onSelect = { mode ->
                    pulseIfEnabled()
                    onSelectVerticalMode(mode)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        null -> Unit
    }

    if (showResetConfirmation) {
        ResetSettingsBottomSheet(
            onConfirmReset = {
                pulseIfEnabled()
                onResetToDefaults()
                showResetConfirmation = false
            },
            onDismiss = { showResetConfirmation = false },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    isDarkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingIconBadge(
    icon: ImageVector,
    highlighted: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

@Composable
private fun ClickableSettingItem(
    headline: String,
    supporting: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
) {
    ListItem(
        headlineContent = {
            Text(text = headline, fontWeight = FontWeight.Medium)
        },
        supportingContent = {
            Text(text = supporting)
        },
        leadingContent = {
            SettingIconBadge(icon = icon)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
    )
}

@Composable
private fun SwitchSettingItem(
    headline: String,
    supporting: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    ListItem(
        headlineContent = {
            Text(text = headline, fontWeight = FontWeight.Medium)
        },
        supportingContent = {
            Text(text = supporting)
        },
        leadingContent = {
            SettingIconBadge(icon = icon, highlighted = checked)
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegmentedSettingItem(
    headline: String,
    icon: ImageVector,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTagPrefix: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingIconBadge(icon = icon)
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        activeBorderColor = Color.Transparent,
                        inactiveBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_$index"),
                ) {
                    Text(
                        text = label,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> RadioSelectionBottomSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (value, label) ->
                        val isSelected = value == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable(role = Role.RadioButton) { onSelect(value) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        if (index < options.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
                shape = CircleShape,
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetSettingsBottomSheet(
    onConfirmReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_reset_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_reset_dialog_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onConfirmReset,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_reset_button"),
            ) {
                Text(text = stringResource(R.string.settings_reset_confirm))
            }
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_reset_button"),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    }
}
