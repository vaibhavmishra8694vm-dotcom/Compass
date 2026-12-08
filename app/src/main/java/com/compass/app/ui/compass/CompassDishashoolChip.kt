package com.compass.app.ui.compass

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.location.LocationStatus
import com.compass.app.ui.panchang.PanchangResourceNames
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.DishashoolInfo
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.WorldCitiesCatalog
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone

private const val DISHASHOOL_REFRESH_MS = 60_000L

@Composable
internal fun rememberActiveDishashool(
    settings: AppSettings,
    locationGranted: LocationStatus.Granted?,
): DishashoolInfo {
    val lifecycleOwner = LocalLifecycleOwner.current
    var info by remember {
        mutableStateOf(computeCurrentDishashool(settings, locationGranted, System.currentTimeMillis()))
    }

    LaunchedEffect(
        settings.panchangCityId,
        locationGranted?.latitude,
        locationGranted?.longitude,
        lifecycleOwner,
    ) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching {
                    info = computeCurrentDishashool(settings, locationGranted, System.currentTimeMillis())
                }.onFailure { err ->
                    AppErrorReporter.recordError("Dishashool", err)
                }
                delay(DISHASHOOL_REFRESH_MS)
            }
        }
    }
    return info
}

private fun computeCurrentDishashool(
    settings: AppSettings,
    locationGranted: LocationStatus.Granted?,
    nowMillis: Long,
): DishashoolInfo {
    val city = WorldCitiesCatalog.findById(settings.panchangCityId)
    val timeZone = if (city != null) TimeZone.getTimeZone(city.timeZoneId) else TimeZone.getDefault()
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    val year = cal.get(Calendar.YEAR)
    val month1Based = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val weekday = cal.get(Calendar.DAY_OF_WEEK)

    val lat = city?.latitude ?: locationGranted?.latitude
    val lon = city?.longitude ?: locationGranted?.longitude
    val elev = city?.elevationMeters ?: (locationGranted?.altitudeMeters ?: 0.0)

    val sunriseMillis = if (lat != null && lon != null) {
        PanchangEngine.computeSolarDayEvents(
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elev,
            year = year,
            month1Based = month1Based,
            day = day,
            timeZone = timeZone,
        ).sunriseMillis
    } else {
        null
    }

    return DishashoolEngine.dishashoolAt(
        instantMillis = nowMillis,
        civilWeekdaySunday1 = weekday,
        todaySunriseMillis = sunriseMillis,
    )
}

@Composable
internal fun DishashoolCompassChip(
    dishashool: DishashoolInfo,
    settings: AppSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lang = PanchangResourceNames.effectiveLanguage(settings)
    val dirLabel = PanchangResourceNames.dishaDirectionName(context, dishashool.direction, lang)
    val chipText = stringResource(R.string.dishashool_chip_format, dirLabel)

    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = chipText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Explore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            labelColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.testTag("compass_dishashool_chip"),
    )
}
