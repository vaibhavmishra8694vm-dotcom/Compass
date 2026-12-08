package com.compass.app.ui.planner

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.compass.app.data.DistanceUnit
import com.compass.app.data.TimeFormat
import com.compass.app.utils.AlignmentMatch
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerTargetSpec
import com.compass.app.utils.TwilightState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal object PlannerFormatting {

    fun formatDateTime(timeMillis: Long, timeFormat: TimeFormat): String {
        val pattern = if (timeFormat == TimeFormat.HOUR_24) "EEE, d MMM yyyy · HH:mm" else "EEE, d MMM yyyy · h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
    }

    fun formatTimeOnly(timeMillis: Long, timeFormat: TimeFormat): String {
        val pattern = if (timeFormat == TimeFormat.HOUR_24) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
    }

    fun formatDateOnly(timeMillis: Long): String =
        SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(timeMillis))

    fun formatDistance(meters: Double, unit: DistanceUnit): String {
        if (!meters.isFinite() || meters < 0.0) return "—"
        return when (unit) {
            DistanceUnit.KM -> if (meters >= 1_000.0) {
                String.format(Locale.getDefault(), "%.2f km", meters / 1_000.0)
            } else {
                String.format(Locale.getDefault(), "%.0f m", meters)
            }
            DistanceUnit.MILES -> {
                val miles = meters / 1_609.344
                if (miles >= 0.2) {
                    String.format(Locale.getDefault(), "%.2f mi", miles)
                } else {
                    String.format(Locale.getDefault(), "%.0f ft", meters * 3.28084)
                }
            }
        }
    }

    fun twilightLabel(state: TwilightState): String = when (state) {
        TwilightState.DAYLIGHT -> "Daylight"
        TwilightState.GOLDEN_HOUR -> "Golden hour"
        TwilightState.BLUE_HOUR -> "Blue hour"
        TwilightState.CIVIL_TWILIGHT -> "Civil twilight"
        TwilightState.NAUTICAL_TWILIGHT -> "Nautical twilight"
        TwilightState.ASTRONOMICAL_TWILIGHT -> "Astro twilight"
        TwilightState.NIGHT -> "Night"
    }

    fun buildShareSummary(
        match: AlignmentMatch,
        target: PlannerTargetSpec,
        timeFormat: TimeFormat,
    ): String {
        val bodyLabel = if (match.body == PlannerBody.SUN) "Sun" else "Moon"
        val targetLabel = target.name.ifBlank { "Target" }
        val moonLine = if (match.body == PlannerBody.MOON) {
            "\nMoon phase: ${match.phaseName} (${(match.illuminationFraction * 100.0).roundToInt()}% lit)"
        } else {
            ""
        }
        return buildString {
            append("$bodyLabel alignment with $targetLabel\n")
            append("When: ${formatDateTime(match.timeMillis, timeFormat)}\n")
            append(String.format(Locale.US, "Azimuth: %.1f° True · Elevation: %.1f°\n", match.azimuthDeg, match.altitudeDeg))
            append(String.format(Locale.US, "Error: %.2f° · Window: %ds\n", match.errorDeg, match.windowDurationSeconds))
            append("Sky: ${twilightLabel(match.twilightState)}")
            append(moonLine)
        }
    }

    /**
     * Opens the system calendar insert screen with zero calendar permissions required.
     * Returns true if an activity handled the intent.
     */
    fun launchAddToCalendar(
        context: Context,
        match: AlignmentMatch,
        target: PlannerTargetSpec,
        timeFormat: TimeFormat,
    ): Boolean {
        val bodyLabel = if (match.body == PlannerBody.SUN) "Sun" else "Moon"
        val targetLabel = target.name.ifBlank { "Target" }
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "$bodyLabel alignment · $targetLabel")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                buildShareSummary(match, target, timeFormat),
            )
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, match.timeMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, match.timeMillis + 30L * 60_000L)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchShareText(
        context: Context,
        chooserTitle: String,
        text: String,
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
        }
    }
}
