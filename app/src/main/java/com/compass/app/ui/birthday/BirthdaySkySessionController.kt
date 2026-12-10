package com.compass.app.ui.birthday

import com.compass.app.data.TimeFormat
import com.compass.app.ui.sky.SkyViewMode
import com.compass.app.utils.BirthdaySkyEngine
import java.util.Locale

private val SESSION_MONTH_NAMES = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/**
 * Pure-Kotlin state holder for entering and exiting Birthday Sky mode inside the main Sky screen
 * without mutating Active Location or losing the user's prior Sky Map time/view settings.
 */
data class BirthdaySkySessionState(
    val isActive: Boolean = false,
    val previousTimeOffsetMs: Long = 0L,
    val previousTimelapsePlaying: Boolean = false,
    val previousViewMode: SkyViewMode = SkyViewMode.LOOK_AROUND,
) {
    /**
     * Captures the current Sky screen state so "Back to now" restores it cleanly.
     * If already in Birthday Sky mode (e.g., editing date/place), preserves the original saved state.
     */
    fun enter(
        currentTimeOffsetMs: Long,
        currentTimelapsePlaying: Boolean,
        currentViewMode: SkyViewMode,
    ): BirthdaySkySessionState {
        if (isActive) return this
        return BirthdaySkySessionState(
            isActive = true,
            previousTimeOffsetMs = currentTimeOffsetMs,
            previousTimelapsePlaying = currentTimelapsePlaying,
            previousViewMode = currentViewMode,
        )
    }

    /**
     * Exits Birthday Sky mode and returns the restored Sky screen values along with the cleared state.
     */
    fun exit(): Pair<BirthdaySkySessionState, RestoredSkyState> {
        val restored = RestoredSkyState(
            timeOffsetMs = previousTimeOffsetMs,
            isTimelapsePlaying = previousTimelapsePlaying,
            viewMode = previousViewMode,
        )
        return BirthdaySkySessionState(isActive = false) to restored
    }
}

data class RestoredSkyState(
    val timeOffsetMs: Long,
    val isTimelapsePlaying: Boolean,
    val viewMode: SkyViewMode,
)

object BirthdaySkyBannerFormatter {

    /**
     * Formats the compact Birthday Sky banner shown at the top of the Sky screen, e.g.:
     * "Sky on 12 Mar 1998, 06:30 • Prayagraj"
     */
    fun formatBanner(
        displayedUtcMillis: Long,
        utcOffsetMinutes: Int,
        timeUnknown: Boolean,
        sliderOffsetMinutes: Int,
        placeLabel: String,
        timeFormat: TimeFormat = TimeFormat.HOUR_24,
    ): String {
        val local = BirthdaySkyEngine.utcToLocalParts(displayedUtcMillis, utcOffsetMinutes)
        val monthStr = SESSION_MONTH_NAMES[(local.month1Based - 1).coerceIn(0, 11)]
        val timeText = if (timeUnknown && sliderOffsetMinutes == 0) {
            if (timeFormat == TimeFormat.HOUR_24) "~12:00" else "~12:00 PM"
        } else {
            formatLocalClock(local.hour, local.minute, timeFormat)
        }
        val shortPlace = placeLabel.trim().substringBefore(",").trim().ifBlank { "Selected place" }
        return String.format(
            Locale.US,
            "Sky on %d %s %d, %s • %s",
            local.day,
            monthStr,
            local.year,
            timeText,
            shortPlace,
        )
    }

    private fun formatLocalClock(hour: Int, minute: Int, timeFormat: TimeFormat): String {
        return if (timeFormat == TimeFormat.HOUR_24) {
            String.format(Locale.US, "%02d:%02d", hour, minute)
        } else {
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            val amPm = if (hour < 12) "AM" else "PM"
            String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
        }
    }
}
