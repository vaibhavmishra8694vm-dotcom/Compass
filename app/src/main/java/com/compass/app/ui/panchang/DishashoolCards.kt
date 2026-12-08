package com.compass.app.ui.panchang

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.utils.ChandraVasaInfo
import com.compass.app.utils.DishashoolInfo
import com.compass.app.utils.Formatters
import com.compass.app.utils.PanchangNamesLanguage
import java.util.TimeZone

@Composable
internal fun DishashoolCard(
    dishashool: DishashoolInfo,
    settings: AppSettings,
    language: PanchangNamesLanguage,
    onSetShowDishashoolOnDial: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val title = PanchangResourceNames.dishashoolTitle(context, language)
    val directionLabel = PanchangResourceNames.dishaDirectionName(context, dishashool.direction, language)
    val varaLabel = PanchangResourceNames.varaName(context, dishashool.effectiveWeekdaySunday1, language)
    val remedy = PanchangResourceNames.dishashoolRemedy(context, dishashool.effectiveWeekdaySunday1)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("panchang_dishashool_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = varaLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = directionLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            if (dishashool.isBeforeSunrise) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.dishashool_before_sunrise_note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (settings.showDishashoolRemedies) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dishashool_remedy_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = remedy,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.dishashool_remedy_region_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.dishashool_show_on_dial_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = settings.showDishashoolOnDial,
                    onCheckedChange = onSetShowDishashoolOnDial,
                    modifier = Modifier.testTag("dishashool_dial_toggle"),
                )
            }

            Text(
                text = stringResource(R.string.dishashool_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ChandraVasaCard(
    chandraVasa: ChandraVasaInfo,
    referenceMillis: Long,
    settings: AppSettings,
    language: PanchangNamesLanguage,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showFullDate by remember { mutableStateOf(false) }

    val title = PanchangResourceNames.chandraVasaTitle(context, language)
    val rashiLabel = PanchangResourceNames.rashiName(context, chandraVasa.moonRashiIndex, language)
    val dirLabel = PanchangResourceNames.dishaDirectionName(context, chandraVasa.direction, language)
    val nextDirLabel = PanchangResourceNames.dishaDirectionName(context, chandraVasa.nextDirection, language)
    val todayLabel = stringResource(R.string.panchang_relative_today)
    val tomorrowLabel = stringResource(R.string.panchang_relative_tomorrow)
    val yesterdayLabel = stringResource(R.string.panchang_relative_yesterday)

    val changeText = chandraVasa.changeTimeMillis?.let { changeMs ->
        val formatted = if (showFullDate) {
            Formatters.formatDateInTimeZone(changeMs, "EEE, d MMM yyyy", timeZone) + " " +
                Formatters.formatClockTimeInTimeZone(changeMs, settings.timeFormat, timeZone)
        } else {
            Formatters.formatRelativeDayClockTime(
                instantMillis = changeMs,
                referenceMillis = referenceMillis,
                timeFormat = settings.timeFormat,
                timeZone = timeZone,
                todayLabel = todayLabel,
                tomorrowLabel = tomorrowLabel,
                yesterdayLabel = yesterdayLabel,
            )
        }
        stringResource(R.string.chandra_vasa_changes_at, "$formatted ($nextDirLabel)")
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("panchang_chandra_vasa_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showFullDate = !showFullDate }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NightsStay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = dirLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            KeyValueRow(
                label = stringResource(R.string.chandra_vasa_moon_rashi_label),
                value = rashiLabel,
            )
            if (changeText != null) {
                Text(
                    text = changeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
