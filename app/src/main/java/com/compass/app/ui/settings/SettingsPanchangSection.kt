package com.compass.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.DishashoolTolerance
import com.compass.app.utils.HighLatitudeRule
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.PanchangNamesLanguage
import com.compass.app.utils.PanchangRegionalPreset
import com.compass.app.utils.PanchangReminderScheduler
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.WorldCitiesCatalog
import kotlin.math.roundToInt

private enum class PanchangSettingDialog {
    REGIONAL_PRESET,
    AYANAMSA,
    CITY,
    PRAYER_METHOD,
    HIGH_LAT,
    ADJUSTMENTS,
}

@Composable
internal fun PanchangAndPrayerSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onSelectAyanamsa: (AyanamsaSystem) -> Unit,
    onSelectMonthSystem: (HinduMonthSystem) -> Unit,
    onSelectYearSystem: (HinduYearSystem) -> Unit,
    onSelectNamesLanguage: (PanchangNamesLanguage) -> Unit,
    onSelectCityId: (String) -> Unit,
    onSelectPrayerMethod: (PrayerCalculationMethod) -> Unit,
    onSelectAsrSchool: (AsrJuristicSchool) -> Unit,
    onSelectHighLatRule: (HighLatitudeRule) -> Unit,
    onSetPrayerAdjustments: (PrayerAdjustments) -> Unit,
    onSetHijriAdjustmentDays: (Int) -> Unit,
    onSetPrayerRemindersEnabled: (Boolean) -> Unit,
    onSetRahuKaalReminderEnabled: (Boolean) -> Unit,
    onSetShowPanchangSummaryCard: (Boolean) -> Unit,
    onSelectTimeFormat: (TimeFormat) -> Unit,
    onApplyRegionalPreset: (PanchangRegionalPreset) -> Unit,
    onSelectDishashoolTolerance: (DishashoolTolerance) -> Unit,
    onSetShowChandraVasa: (Boolean) -> Unit,
    onSetShowDishashoolOnDial: (Boolean) -> Unit,
    onSetShowDishashoolRemedies: (Boolean) -> Unit,
    onSetShowDevanagariNames: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var openDialog by remember { mutableStateOf<PanchangSettingDialog?>(null) }
    var pendingReminderAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            pendingReminderAction?.invoke()
        }
        pendingReminderAction = null
    }

    fun requestNotificationPermissionThen(onGranted: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onGranted()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onGranted()
        } else {
            pendingReminderAction = onGranted
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val citySummary = remember(settings.panchangCityId) {
        WorldCitiesCatalog.findById(settings.panchangCityId)?.let { "${it.name}, ${it.country}" }
    } ?: stringResource(R.string.settings_panchang_city_gps)

    SettingsSectionCard(
        title = stringResource(R.string.settings_section_panchang_prayer),
        isDarkTheme = isDarkTheme,
    ) {
        val activePreset = remember(settings.panchangMonthSystem, settings.panchangYearSystem, settings.panchangAyanamsa) {
            PanchangRegionalPreset.entries.firstOrNull {
                it.monthSystem == settings.panchangMonthSystem &&
                    it.yearSystem == settings.panchangYearSystem &&
                    it.ayanamsa == settings.panchangAyanamsa
            }
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_panchang_preset_title),
            supporting = activePreset?.let { regionalPresetLabel(it) }
                ?: stringResource(R.string.settings_panchang_preset_custom),
            icon = Icons.Outlined.Public,
            onClick = { openDialog = PanchangSettingDialog.REGIONAL_PRESET },
            testTag = "setting_panchang_preset",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_panchang_ayanamsa_title),
            supporting = ayanamsaLabel(settings.panchangAyanamsa),
            icon = Icons.Outlined.EventNote,
            onClick = { openDialog = PanchangSettingDialog.AYANAMSA },
            testTag = "setting_panchang_ayanamsa",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_panchang_month_system_title),
            icon = Icons.Outlined.CalendarMonth,
            options = listOf(
                HinduMonthSystem.AMANTA to stringResource(R.string.month_system_amanta).substringBefore(" ("),
                HinduMonthSystem.PURNIMANTA to stringResource(R.string.month_system_purnimanta).substringBefore(" ("),
            ),
            selected = settings.panchangMonthSystem,
            onSelect = { sys ->
                if (sys != settings.panchangMonthSystem) {
                    pulseIfEnabled()
                    onSelectMonthSystem(sys)
                }
            },
            testTagPrefix = "setting_panchang_month_sys",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_panchang_year_system_title),
            icon = Icons.Outlined.CalendarMonth,
            options = listOf(
                HinduYearSystem.CHAITRADI to stringResource(R.string.year_system_chaitradi).substringBefore(" ("),
                HinduYearSystem.KARTIKADI_GUJARATI to stringResource(R.string.year_system_kartikadi).substringBefore(" ("),
            ),
            selected = settings.panchangYearSystem,
            onSelect = { sys ->
                if (sys != settings.panchangYearSystem) {
                    pulseIfEnabled()
                    onSelectYearSystem(sys)
                }
            },
            testTagPrefix = "setting_panchang_year_sys",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_panchang_names_lang_title),
            icon = Icons.Outlined.Translate,
            options = listOf(
                PanchangNamesLanguage.ENGLISH to stringResource(R.string.panchang_lang_english),
                PanchangNamesLanguage.DEVANAGARI to stringResource(R.string.panchang_lang_devanagari),
                PanchangNamesLanguage.BOTH to stringResource(R.string.panchang_lang_both),
            ),
            selected = settings.panchangNamesLanguage,
            onSelect = { lang ->
                if (lang != settings.panchangNamesLanguage) {
                    pulseIfEnabled()
                    onSelectNamesLanguage(lang)
                }
            },
            testTagPrefix = "setting_panchang_lang",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_panchang_city_title),
            supporting = citySummary,
            icon = Icons.Outlined.LocationCity,
            onClick = { openDialog = PanchangSettingDialog.CITY },
            testTag = "setting_panchang_city",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_prayer_method_title),
            supporting = prayerMethodLabel(settings.prayerMethod),
            icon = Icons.Outlined.Mosque,
            onClick = { openDialog = PanchangSettingDialog.PRAYER_METHOD },
            testTag = "setting_prayer_method",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_prayer_asr_title),
            icon = Icons.Outlined.Mosque,
            options = listOf(
                AsrJuristicSchool.SHAFI to "Shafi",
                AsrJuristicSchool.HANAFI to "Hanafi",
            ),
            selected = settings.prayerAsrSchool,
            onSelect = { school ->
                if (school != settings.prayerAsrSchool) {
                    pulseIfEnabled()
                    onSelectAsrSchool(school)
                    PanchangReminderScheduler.rescheduleFromStoredState(context)
                }
            },
            testTagPrefix = "setting_prayer_asr",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_prayer_high_lat_title),
            supporting = highLatLabel(settings.prayerHighLatRule),
            icon = Icons.Outlined.Public,
            onClick = { openDialog = PanchangSettingDialog.HIGH_LAT },
            testTag = "setting_prayer_high_lat",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_prayer_adjustments_title),
            supporting = stringResource(R.string.settings_prayer_adjustments_summary),
            icon = Icons.Outlined.Tune,
            onClick = { openDialog = PanchangSettingDialog.ADJUSTMENTS },
            testTag = "setting_prayer_adjustments",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_hijri_adjustment_title),
            icon = Icons.Outlined.CalendarMonth,
            options = listOf(-2 to "-2", -1 to "-1", 0 to "0", 1 to "+1", 2 to "+2"),
            selected = settings.hijriAdjustmentDays,
            onSelect = { days ->
                if (days != settings.hijriAdjustmentDays) {
                    pulseIfEnabled()
                    onSetHijriAdjustmentDays(days)
                }
            },
            testTagPrefix = "setting_hijri_adj",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_time_format_title),
            icon = Icons.Outlined.Schedule,
            options = listOf(
                TimeFormat.HOUR_12 to stringResource(R.string.time_format_12h),
                TimeFormat.HOUR_24 to stringResource(R.string.time_format_24h),
            ),
            selected = settings.timeFormat,
            onSelect = { fmt ->
                if (fmt != settings.timeFormat) {
                    pulseIfEnabled()
                    onSelectTimeFormat(fmt)
                }
            },
            testTagPrefix = "setting_panchang_time_fmt",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_panchang_card_title),
            supporting = stringResource(R.string.settings_show_panchang_card_subtitle),
            icon = Icons.Outlined.EventNote,
            checked = settings.showPanchangSummaryCard,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onSetShowPanchangSummaryCard(enabled)
            },
            testTag = "setting_show_panchang_card",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_dishashool_tolerance_title),
            icon = Icons.Outlined.Explore,
            options = listOf(
                DishashoolTolerance.STRICT to stringResource(R.string.dishashool_tolerance_strict),
                DishashoolTolerance.NORMAL to stringResource(R.string.dishashool_tolerance_normal),
                DishashoolTolerance.LOOSE to stringResource(R.string.dishashool_tolerance_loose),
            ),
            selected = settings.dishashoolTolerance,
            onSelect = { tolerance ->
                if (tolerance != settings.dishashoolTolerance) {
                    pulseIfEnabled()
                    onSelectDishashoolTolerance(tolerance)
                }
            },
            testTagPrefix = "setting_dishashool_tolerance",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_chandra_vasa_title),
            supporting = stringResource(R.string.settings_show_chandra_vasa_subtitle),
            icon = Icons.Outlined.NightsStay,
            checked = settings.showChandraVasa,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onSetShowChandraVasa(enabled)
            },
            testTag = "setting_show_chandra_vasa",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_dishashool_dial_title),
            supporting = stringResource(R.string.settings_show_dishashool_dial_subtitle),
            icon = Icons.Outlined.Explore,
            checked = settings.showDishashoolOnDial,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onSetShowDishashoolOnDial(enabled)
            },
            testTag = "setting_show_dishashool_dial",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_dishashool_remedies_title),
            supporting = stringResource(R.string.settings_show_dishashool_remedies_subtitle),
            icon = Icons.Outlined.Spa,
            checked = settings.showDishashoolRemedies,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onSetShowDishashoolRemedies(enabled)
            },
            testTag = "setting_show_dishashool_remedies",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_devanagari_names_title),
            supporting = stringResource(R.string.settings_show_devanagari_names_subtitle),
            icon = Icons.Outlined.Translate,
            checked = settings.showDevanagariNames,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onSetShowDevanagariNames(enabled)
            },
            testTag = "setting_show_devanagari_names",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_prayer_reminders_title),
            supporting = stringResource(R.string.settings_prayer_reminders_subtitle),
            icon = Icons.Outlined.NotificationsActive,
            checked = settings.prayerRemindersEnabled,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                if (enabled) {
                    requestNotificationPermissionThen {
                        onSetPrayerRemindersEnabled(true)
                        PanchangReminderScheduler.rescheduleFromStoredState(context)
                    }
                } else {
                    onSetPrayerRemindersEnabled(false)
                    PanchangReminderScheduler.rescheduleFromStoredState(context)
                }
            },
            testTag = "setting_prayer_reminders",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_rahu_reminder_title),
            supporting = stringResource(R.string.settings_rahu_reminder_subtitle),
            icon = Icons.Outlined.NotificationsActive,
            checked = settings.rahuKaalReminderEnabled,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                if (enabled) {
                    requestNotificationPermissionThen {
                        onSetRahuKaalReminderEnabled(true)
                        PanchangReminderScheduler.rescheduleFromStoredState(context)
                    }
                } else {
                    onSetRahuKaalReminderEnabled(false)
                    PanchangReminderScheduler.rescheduleFromStoredState(context)
                }
            },
            testTag = "setting_rahu_reminder",
        )
    }

    val securePolicy = LocalSecureFlagPolicy.current

    when (openDialog) {
        PanchangSettingDialog.REGIONAL_PRESET -> {
            val selectedPreset = PanchangRegionalPreset.entries.firstOrNull {
                it.monthSystem == settings.panchangMonthSystem &&
                    it.yearSystem == settings.panchangYearSystem &&
                    it.ayanamsa == settings.panchangAyanamsa
            }
            SimpleRadioListDialog(
                title = stringResource(R.string.settings_panchang_preset_title),
                options = PanchangRegionalPreset.entries.map { it to regionalPresetLabel(it) },
                selected = selectedPreset,
                securePolicy = securePolicy,
                onSelect = { preset ->
                    if (preset != null) {
                        pulseIfEnabled()
                        onApplyRegionalPreset(preset)
                    }
                    openDialog = null
                },
                onDismiss = { openDialog = null },
            )
        }

        PanchangSettingDialog.AYANAMSA -> SimpleRadioListDialog(
            title = stringResource(R.string.settings_panchang_ayanamsa_title),
            options = AyanamsaSystem.entries.map { it to ayanamsaLabel(it) },
            selected = settings.panchangAyanamsa,
            securePolicy = securePolicy,
            onSelect = {
                pulseIfEnabled()
                onSelectAyanamsa(it)
                openDialog = null
            },
            onDismiss = { openDialog = null },
        )

        PanchangSettingDialog.PRAYER_METHOD -> SimpleRadioListDialog(
            title = stringResource(R.string.settings_prayer_method_title),
            options = PrayerCalculationMethod.entries.map { it to prayerMethodLabel(it) },
            selected = settings.prayerMethod,
            securePolicy = securePolicy,
            onSelect = {
                pulseIfEnabled()
                onSelectPrayerMethod(it)
                PanchangReminderScheduler.rescheduleFromStoredState(context)
                openDialog = null
            },
            onDismiss = { openDialog = null },
        )

        PanchangSettingDialog.HIGH_LAT -> SimpleRadioListDialog(
            title = stringResource(R.string.settings_prayer_high_lat_title),
            options = HighLatitudeRule.entries.map { it to highLatLabel(it) },
            selected = settings.prayerHighLatRule,
            securePolicy = securePolicy,
            onSelect = {
                pulseIfEnabled()
                onSelectHighLatRule(it)
                PanchangReminderScheduler.rescheduleFromStoredState(context)
                openDialog = null
            },
            onDismiss = { openDialog = null },
        )

        PanchangSettingDialog.CITY -> {
            val gpsOption = "" to stringResource(R.string.settings_panchang_city_gps)
            val cityOptions = listOf(gpsOption) + WorldCitiesCatalog.cities.map { it.id to "${it.name}, ${it.country}" }
            SimpleRadioListDialog(
                title = stringResource(R.string.settings_panchang_city_title),
                options = cityOptions,
                selected = settings.panchangCityId,
                securePolicy = securePolicy,
                onSelect = { id ->
                    pulseIfEnabled()
                    onSelectCityId(id)
                    PanchangReminderScheduler.rescheduleFromStoredState(context)
                    openDialog = null
                },
                onDismiss = { openDialog = null },
            )
        }

        PanchangSettingDialog.ADJUSTMENTS -> PrayerAdjustmentsDialog(
            current = settings.prayerAdjustments,
            securePolicy = securePolicy,
            onApply = { adj ->
                pulseIfEnabled()
                onSetPrayerAdjustments(adj)
                PanchangReminderScheduler.rescheduleFromStoredState(context)
                openDialog = null
            },
            onDismiss = { openDialog = null },
        )

        null -> Unit
    }
}

@Composable
private fun <T> SimpleRadioListDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    securePolicy: androidx.compose.ui.window.SecureFlagPolicy,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        title = { Text(title) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(options) { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(value) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun PrayerAdjustmentsDialog(
    current: PrayerAdjustments,
    securePolicy: androidx.compose.ui.window.SecureFlagPolicy,
    onApply: (PrayerAdjustments) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        title = { Text(stringResource(R.string.settings_prayer_adjustments_title)) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_fajr), draft.fajrMin) {
                        draft = draft.copy(fajrMin = it)
                    }
                }
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_sunrise), draft.sunriseMin) {
                        draft = draft.copy(sunriseMin = it)
                    }
                }
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_dhuhr), draft.dhuhrMin) {
                        draft = draft.copy(dhuhrMin = it)
                    }
                }
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_asr), draft.asrMin) {
                        draft = draft.copy(asrMin = it)
                    }
                }
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_maghrib), draft.maghribMin) {
                        draft = draft.copy(maghribMin = it)
                    }
                }
                item {
                    AdjustmentSliderRow(stringResource(R.string.namaz_isha), draft.ishaMin) {
                        draft = draft.copy(ishaMin = it)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draft.clamped()) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun AdjustmentSliderRow(
    label: String,
    minutes: Int,
    onChanged: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            val sign = if (minutes > 0) "+" else ""
            Text(
                text = "$sign$minutes min",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = minutes.toFloat(),
            onValueChange = { onChanged(it.roundToInt().coerceIn(-30, 30)) },
            valueRange = -30f..30f,
        )
    }
}

@Composable
private fun regionalPresetLabel(preset: PanchangRegionalPreset): String = when (preset) {
    PanchangRegionalPreset.KASHI -> stringResource(R.string.panchang_preset_kashi)
    PanchangRegionalPreset.SOUTH_MAHARASHTRA -> stringResource(R.string.panchang_preset_south_maharashtra)
    PanchangRegionalPreset.GUJARAT -> stringResource(R.string.panchang_preset_gujarat)
}

@Composable
private fun ayanamsaLabel(system: AyanamsaSystem): String = when (system) {
    AyanamsaSystem.LAHIRI -> stringResource(R.string.ayanamsa_lahiri)
    AyanamsaSystem.RAMAN -> stringResource(R.string.ayanamsa_raman)
    AyanamsaSystem.KP -> stringResource(R.string.ayanamsa_kp)
    AyanamsaSystem.TRUE_CHITRA -> stringResource(R.string.ayanamsa_true_chitra)
}

@Composable
private fun prayerMethodLabel(method: PrayerCalculationMethod): String = when (method) {
    PrayerCalculationMethod.KARACHI -> stringResource(R.string.prayer_method_karachi)
    PrayerCalculationMethod.MWL -> stringResource(R.string.prayer_method_mwl)
    PrayerCalculationMethod.EGYPT -> stringResource(R.string.prayer_method_egypt)
    PrayerCalculationMethod.UMM_AL_QURA -> stringResource(R.string.prayer_method_umm_al_qura)
    PrayerCalculationMethod.ISNA -> stringResource(R.string.prayer_method_isna)
    PrayerCalculationMethod.KUWAIT -> stringResource(R.string.prayer_method_kuwait)
    PrayerCalculationMethod.QATAR -> stringResource(R.string.prayer_method_qatar)
    PrayerCalculationMethod.SINGAPORE -> stringResource(R.string.prayer_method_singapore)
    PrayerCalculationMethod.TURKEY -> stringResource(R.string.prayer_method_turkey)
    PrayerCalculationMethod.JAFARI -> stringResource(R.string.prayer_method_jafari)
}

@Composable
private fun highLatLabel(rule: HighLatitudeRule): String = when (rule) {
    HighLatitudeRule.ANGLE_BASED -> stringResource(R.string.high_lat_angle_based)
    HighLatitudeRule.ONE_SEVENTH -> stringResource(R.string.high_lat_one_seventh)
    HighLatitudeRule.MIDDLE_OF_NIGHT -> stringResource(R.string.high_lat_middle_of_night)
}
