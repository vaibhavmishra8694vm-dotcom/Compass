package com.example.utils

import com.example.data.AltitudeUnit
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, offline formatting and unit-conversion helpers with zero Android framework dependencies.
 */
object Formatters {

    private const val KM_TO_MILES_FACTOR = 0.621371192
    private const val METERS_TO_FEET_FACTOR = 3.280839895

    /**
     * Converts decimal [km] to statute miles.
     */
    fun kmToMiles(km: Double): Double = km * KM_TO_MILES_FACTOR

    /**
     * Converts altitude in [meters] to feet.
     */
    fun metersToFeet(meters: Double): Double = meters * METERS_TO_FEET_FACTOR

    /**
     * Formats latitude and longitude into Degree-Minute-Second strings with hemisphere suffixes
     * (N/S for latitude, E/W for longitude), e.g. `37° 46' 30" N` and `122° 25' 10" W`.
     */
    fun toDms(latitude: Double, longitude: Double): Pair<String, String> =
        formatLatitudeDms(latitude) to formatLongitudeDms(longitude)

    fun formatLatitudeDms(latitude: Double): String =
        formatSingleDms(
            value = latitude,
            positiveSuffix = "N",
            negativeSuffix = "S",
        )

    fun formatLongitudeDms(longitude: Double): String =
        formatSingleDms(
            value = longitude,
            positiveSuffix = "E",
            negativeSuffix = "W",
        )

    private fun formatSingleDms(
        value: Double,
        positiveSuffix: String,
        negativeSuffix: String,
    ): String {
        val suffix = if (value < 0.0) negativeSuffix else positiveSuffix
        // Round total arc-seconds first so carry-over (e.g. 59.9" -> 60") propagates cleanly
        val totalArcSeconds = (abs(value) * 3600.0).roundToInt()
        val degrees = totalArcSeconds / 3600
        val remainingSeconds = totalArcSeconds % 3600
        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        return String.format(
            Locale.US,
            "%d° %02d' %02d\" %s",
            degrees,
            minutes,
            seconds,
            suffix,
        )
    }

    fun formatDecimalCoordinate(value: Double): String =
        String.format(Locale.US, "%.4f°", value)

    fun formatCoordinates(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
    ): Pair<String, String> = when (format) {
        CoordinateFormat.DECIMAL ->
            formatDecimalCoordinate(latitude) to formatDecimalCoordinate(longitude)
        CoordinateFormat.DMS -> toDms(latitude, longitude)
    }

    /**
     * Formats a distance stored in kilometers according to [unit] (e.g. `"3,120 km"` or `"1,939 mi"`).
     */
    fun formatDistance(distanceKm: Double, unit: DistanceUnit): String = when (unit) {
        DistanceUnit.KM -> String.format(Locale.US, "%,d km", distanceKm.roundToInt())
        DistanceUnit.MILES -> String.format(Locale.US, "%,d mi", kmToMiles(distanceKm).roundToInt())
    }

    /**
     * Formats an altitude stored in meters according to [unit] (e.g. `"120 m"` or `"394 ft"`).
     */
    fun formatAltitude(altitudeMeters: Double, unit: AltitudeUnit): String = when (unit) {
        AltitudeUnit.METERS -> String.format(Locale.US, "%,d m", altitudeMeters.roundToInt())
        AltitudeUnit.FEET -> String.format(Locale.US, "%,d ft", metersToFeet(altitudeMeters).roundToInt())
    }

    /**
     * Formats waypoint distance: uses meters below 1 km (`< 1,000 m`), and respects the user's
     * [DistanceUnit] (`km` or `mi`) at 1 km and above.
     */
    fun formatWaypointDistance(distanceMeters: Double, unit: DistanceUnit): String {
        val safeMeters = distanceMeters.coerceAtLeast(0.0)
        if (safeMeters < 1000.0) {
            return String.format(Locale.US, "%d m", safeMeters.roundToInt())
        }
        val km = safeMeters / 1000.0
        return when (unit) {
            DistanceUnit.KM -> if (km < 10.0) {
                String.format(Locale.US, "%.1f km", km)
            } else {
                String.format(Locale.US, "%,d km", km.roundToInt())
            }
            DistanceUnit.MILES -> {
                val miles = kmToMiles(km)
                if (miles < 10.0) {
                    String.format(Locale.US, "%.1f mi", miles)
                } else {
                    String.format(Locale.US, "%,d mi", miles.roundToInt())
                }
            }
        }
    }

    /**
     * Formats speed stored in meters/second as `km/h` or `mph` according to [unit].
     */
    fun formatSpeed(speedMetersPerSecond: Float, unit: DistanceUnit): String {
        val safeMps = speedMetersPerSecond.coerceAtLeast(0f)
        return when (unit) {
            DistanceUnit.KM -> String.format(Locale.US, "%.1f km/h", safeMps * 3.6f)
            DistanceUnit.MILES -> String.format(Locale.US, "%.1f mph", safeMps * 2.2369363f)
        }
    }

    /**
     * Formats trip elapsed milliseconds into `MM:SS` or `H:MM:SS`.
     */
    fun formatElapsedTime(elapsedMillis: Long): String {
        val totalSeconds = (elapsedMillis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats latitude and longitude as a single copyable string matching [format].
     */
    fun formatCoordinatesLine(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
    ): String {
        val (lat, lon) = formatCoordinates(latitude, longitude, format)
        return "$lat, $lon"
    }

    /**
     * Builds offline, map-free plain text for the Android share sheet with no web/internet URLs.
     */
    fun buildLocationShareText(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        coordinateFormat: CoordinateFormat,
        altitudeUnit: AltitudeUnit,
    ): String {
        val coordLine = formatCoordinatesLine(latitude, longitude, coordinateFormat)
        val geoUri = String.format(Locale.US, "geo:%.5f,%.5f", latitude, longitude)
        return buildString {
            append("Coordinates: ")
            append(coordLine)
            if (altitudeMeters != null) {
                append("\nAltitude: ")
                append(formatAltitude(altitudeMeters, altitudeUnit))
            }
            append('\n')
            append(geoUri)
        }
    }
}
