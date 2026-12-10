package com.compass.app.core.online

import androidx.compose.runtime.Immutable
import com.compass.app.data.OnlineLocationPrecision
import com.compass.app.utils.PrayerName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class OnlineCheckCategory {
    CLOCK,
    ALTITUDE,
    SUN_TIMES,
    PRAYER_TIMES,
    SKY_POSITIONS,
}

enum class VerificationStatus {
    MATCH,
    SMALL_DIFFERENCE,
    MISMATCH,
    COULD_NOT_CHECK,
}

@Immutable
data class PrayerAdjustmentSuggestion(
    val prayer: PrayerName,
    val suggestedDeltaMinutes: Int,
    val newTotalAdjustmentMinutes: Int,
)

@Immutable
data class VerificationRow(
    val id: String,
    val category: OnlineCheckCategory,
    val label: String,
    val ourValue: String,
    val onlineValue: String,
    val differenceText: String,
    val toleranceText: String,
    val status: VerificationStatus,
    val sourceName: String,
    val checkedAtMillis: Long,
    val note: String? = null,
    val prayerSuggestion: PrayerAdjustmentSuggestion? = null,
    val onlineElevationMeters: Double? = null,
    val clockOffsetSeconds: Long? = null,
)

@Immutable
data class OnlineVerificationSnapshot(
    val isRunning: Boolean = false,
    val runningCategory: OnlineCheckCategory? = null,
    val rowsByCategory: Map<OnlineCheckCategory, List<VerificationRow>> = emptyMap(),
    val lastErrorMessage: String? = null,
    val lastCheckedLocationLat: Double? = null,
    val lastCheckedLocationLon: Double? = null,
    val lastCheckedPrecision: OnlineLocationPrecision = OnlineLocationPrecision.APPROX_1KM,
) {
    val allRows: List<VerificationRow>
        get() = OnlineCheckCategory.entries.flatMap { rowsByCategory[it].orEmpty() }
}

/**
 * Formats an in-memory verification report for copying. Excludes coordinates by default;
 * when [includeRoundedCoordinates] is true, includes only the precision-rounded coordinates.
 */
object VerificationReportFormatter {

    fun formatReport(
        snapshot: OnlineVerificationSnapshot,
        includeRoundedCoordinates: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            this.timeZone = timeZone
        }
        return buildString {
            appendLine("Compass — Online Data Verification Report")
            if (includeRoundedCoordinates &&
                snapshot.lastCheckedLocationLat != null &&
                snapshot.lastCheckedLocationLon != null
            ) {
                val (rLat, rLon) = OnlineSources.roundCoordinates(
                    snapshot.lastCheckedLocationLat,
                    snapshot.lastCheckedLocationLon,
                    snapshot.lastCheckedPrecision,
                )
                val latStr = OnlineSources.formatCoordForPrecision(rLat, snapshot.lastCheckedPrecision)
                val lonStr = OnlineSources.formatCoordForPrecision(rLon, snapshot.lastCheckedPrecision)
                appendLine("Location (rounded): $latStr, $lonStr (${snapshot.lastCheckedPrecision.name})")
            } else {
                appendLine("Location: omitted")
            }
            appendLine()
            val rows = snapshot.allRows
            if (rows.isEmpty()) {
                appendLine("No checks have been run yet.")
            } else {
                rows.forEach { row ->
                    val statusLabel = when (row.status) {
                        VerificationStatus.MATCH -> "Match"
                        VerificationStatus.SMALL_DIFFERENCE -> "Small difference"
                        VerificationStatus.MISMATCH -> "Mismatch"
                        VerificationStatus.COULD_NOT_CHECK -> "Could not check"
                    }
                    appendLine("${row.label} [$statusLabel]")
                    appendLine("  Ours: ${row.ourValue} | Online: ${row.onlineValue} | Diff: ${row.differenceText} (tol: ${row.toleranceText})")
                    appendLine("  Source: ${row.sourceName} at ${sdf.format(Date(row.checkedAtMillis))}")
                    row.note?.let { appendLine("  Note: $it") }
                }
            }
        }.trimEnd()
    }
}
