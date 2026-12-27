package com.compass.app.utils

import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.SpeedUnit
import com.compass.app.data.TimeFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Pure, offline formatting, precision-rounding, and unit-conversion helpers with zero Android framework dependencies.
 */
object Formatters {

    private const val KM_TO_MILES_FACTOR = 0.621371192
    private const val METERS_TO_FEET_FACTOR = 3.280839895
    private const val MPS_TO_KMH_FACTOR = 3.6f
    private const val MPS_TO_MPH_FACTOR = 2.2369363f
    private const val MPS_TO_KNOTS_FACTOR = 1.9438445f

    const val MASKED_COORDINATE_PLACEHOLDER = "••.••••°"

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
        if (!value.isFinite()) return "--"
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

    /**
     * Formats latitude and longitude into Degrees and Decimal Minutes strings with hemisphere suffixes,
     * e.g. `37° 46.494' N` and `122° 25.164' W`.
     */
    fun toDdm(latitude: Double, longitude: Double): Pair<String, String> =
        formatLatitudeDdm(latitude) to formatLongitudeDdm(longitude)

    fun formatLatitudeDdm(latitude: Double): String =
        formatSingleDdm(
            value = latitude,
            positiveSuffix = "N",
            negativeSuffix = "S",
        )

    fun formatLongitudeDdm(longitude: Double): String =
        formatSingleDdm(
            value = longitude,
            positiveSuffix = "E",
            negativeSuffix = "W",
        )

    private fun formatSingleDdm(
        value: Double,
        positiveSuffix: String,
        negativeSuffix: String,
    ): String {
        if (!value.isFinite()) return "--"
        val suffix = if (value < 0.0) negativeSuffix else positiveSuffix
        // Round total milli-minutes first so carry-over (e.g. 59.9999' -> 60.000') propagates to degrees
        val totalMilliMinutes = (abs(value) * 60_000.0).roundToInt()
        val degrees = totalMilliMinutes / 60_000
        val decimalMinutes = (totalMilliMinutes % 60_000) / 1_000.0
        return String.format(
            Locale.US,
            "%d° %06.3f' %s",
            degrees,
            decimalMinutes,
            suffix,
        )
    }

    fun formatDecimalCoordinate(value: Double, decimals: Int = 4): String {
        if (!value.isFinite()) return "--"
        val normalized = if (value == 0.0) 0.0 else value
        return String.format(Locale.US, "%.${decimals}f°", normalized)
    }

    fun formatCoordinates(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
    ): Pair<String, String> = when (format) {
        CoordinateFormat.DECIMAL ->
            formatDecimalCoordinate(latitude) to formatDecimalCoordinate(longitude)
        CoordinateFormat.DMS -> toDms(latitude, longitude)
        CoordinateFormat.DDM -> toDdm(latitude, longitude)
    }

    /**
     * Rounds [latitude] and [longitude] according to the user's shared coordinate precision setting:
     * - EXACT: full precision
     * - APPROX_11M: 4 decimal places (~11 m)
     * - APPROX_110M: 3 decimal places (~110 m)
     * - APPROX_1KM: 2 decimal places (~1 km)
     */
    fun roundCoordinatesForPrecision(
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision,
    ): Pair<Double, Double> {
        val factor = when (precision) {
            CoordinatePrecision.EXACT -> return latitude to longitude
            CoordinatePrecision.APPROX_11M -> 10_000.0
            CoordinatePrecision.APPROX_110M -> 1_000.0
            CoordinatePrecision.APPROX_1KM -> 100.0
        }
        val roundedLat = round(latitude * factor) / factor
        val roundedLon = round(longitude * factor) / factor
        val cleanLat = (if (roundedLat == 0.0) 0.0 else roundedLat).coerceIn(-90.0, 90.0)
        val cleanLon = (if (roundedLon == 0.0) 0.0 else roundedLon).coerceIn(-180.0, 180.0)
        return cleanLat to cleanLon
    }

    /**
     * Formats clock time according to [timeFormat] (`h:mm a` for 12-hour, `HH:mm` for 24-hour).
     */
    fun formatClockTime(
        timestampMillis: Long,
        timeFormat: TimeFormat,
        locale: Locale = Locale.getDefault(),
    ): String = formatClockTimeInTimeZone(timestampMillis, timeFormat, TimeZone.getDefault(), locale)

    fun formatClockTimeInTimeZone(
        timestampMillis: Long,
        timeFormat: TimeFormat,
        timeZone: TimeZone,
        locale: Locale = Locale.getDefault(),
    ): String {
        val pattern = when (timeFormat) {
            TimeFormat.HOUR_12 -> "h:mm a"
            TimeFormat.HOUR_24 -> "HH:mm"
        }
        return SimpleDateFormat(pattern, locale).apply {
            this.timeZone = timeZone
        }.format(Date(timestampMillis))
    }

    fun formatDateInTimeZone(
        timestampMillis: Long,
        pattern: String,
        timeZone: TimeZone,
        locale: Locale = Locale.getDefault(),
    ): String = SimpleDateFormat(pattern, locale).apply {
        this.timeZone = timeZone
    }.format(Date(timestampMillis))

    fun formatDurationHoursMinutes(durationMillis: Long): String {
        val totalMinutes = (durationMillis / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%dh %02dm", hours, minutes)
        } else {
            String.format(Locale.US, "%dm", minutes)
        }
    }

    /**
     * Formats duration in spaced Panchang style, e.g. `"25 h 30 m"` or `"45 m"`.
     */
    fun formatDurationSpacedHoursMinutes(durationMillis: Long): String {
        val safeMillis = durationMillis.coerceAtLeast(0L)
        val totalMinutes = (safeMillis + 30_000L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d h %02d m", hours, minutes)
        } else {
            String.format(Locale.US, "%d m", minutes)
        }
    }

    /**
     * Computes DST-safe calendar day offset between [referenceMillis] and [targetMillis] in [timeZone].
     */
    fun localCalendarDayOffset(
        referenceMillis: Long,
        targetMillis: Long,
        timeZone: TimeZone,
    ): Int {
        val refCal = Calendar.getInstance(timeZone).apply { timeInMillis = referenceMillis }
        val tgtCal = Calendar.getInstance(timeZone).apply { timeInMillis = targetMillis }
        val refUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(refCal.get(Calendar.YEAR), refCal.get(Calendar.MONTH), refCal.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
        }
        val tgtUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(tgtCal.get(Calendar.YEAR), tgtCal.get(Calendar.MONTH), tgtCal.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
        }
        return ((tgtUtc.timeInMillis - refUtc.timeInMillis) / 86_400_000L).toInt()
    }

    /**
     * Formats an instant as `"Today 6:42 AM"`, `"Tomorrow 7:15 AM"`, `"Yesterday 11:20 PM"`,
     * or `"10 Dec 6:10 AM"` when outside the ±1 day window relative to [referenceMillis].
     */
    fun formatRelativeDayClockTime(
        instantMillis: Long,
        referenceMillis: Long,
        timeFormat: TimeFormat,
        timeZone: TimeZone,
        todayLabel: String = "Today",
        tomorrowLabel: String = "Tomorrow",
        yesterdayLabel: String = "Yesterday",
        locale: Locale = Locale.getDefault(),
    ): String {
        val clock = formatClockTimeInTimeZone(instantMillis, timeFormat, timeZone, locale)
        return when (localCalendarDayOffset(referenceMillis, instantMillis, timeZone)) {
            0 -> "$todayLabel $clock"
            1 -> "$tomorrowLabel $clock"
            -1 -> "$yesterdayLabel $clock"
            else -> {
                val shortDate = formatDateInTimeZone(instantMillis, "d MMM", timeZone, locale)
                "$shortDate $clock"
            }
        }
    }

    /**
     * Formats a distance stored in kilometers according to [unit] (e.g. `"3,120 km"` or `"1,939 mi"`).
     */
    fun formatDistance(distanceKm: Double, unit: DistanceUnit): String {
        if (!distanceKm.isFinite()) return "--"
        return when (unit) {
            DistanceUnit.KM -> String.format(Locale.US, "%,d km", distanceKm.roundToInt())
            DistanceUnit.MILES -> String.format(Locale.US, "%,d mi", kmToMiles(distanceKm).roundToInt())
        }
    }

    /**
     * Formats an altitude stored in meters according to [unit] (e.g. `"120 m"` or `"394 ft"`).
     */
    fun formatAltitude(altitudeMeters: Double, unit: AltitudeUnit): String {
        if (!altitudeMeters.isFinite()) return "--"
        return when (unit) {
            AltitudeUnit.METERS -> String.format(Locale.US, "%,d m", altitudeMeters.roundToInt())
            AltitudeUnit.FEET -> String.format(Locale.US, "%,d ft", metersToFeet(altitudeMeters).roundToInt())
        }
    }

    /**
     * Formats waypoint distance: uses meters below 1 km (`< 1,000 m`), and respects the user's
     * [DistanceUnit] (`km` or `mi`) at 1 km and above.
     */
    fun formatWaypointDistance(distanceMeters: Double, unit: DistanceUnit): String {
        if (!distanceMeters.isFinite()) return "--"
        val safeMeters = distanceMeters.coerceAtLeast(0.0)
        val roundedMeters = safeMeters.roundToInt()
        if (roundedMeters < 1000) {
            return String.format(Locale.US, "%d m", roundedMeters)
        }
        val km = safeMeters / 1000.0
        return when (unit) {
            DistanceUnit.KM -> if (km < 9.95) {
                String.format(Locale.US, "%.1f km", km)
            } else {
                String.format(Locale.US, "%,d km", km.roundToInt())
            }
            DistanceUnit.MILES -> {
                val miles = kmToMiles(km)
                if (miles < 9.95) {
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
        val speedUnit = when (unit) {
            DistanceUnit.KM -> SpeedUnit.KMH
            DistanceUnit.MILES -> SpeedUnit.MPH
        }
        return formatSpeed(speedMetersPerSecond, speedUnit)
    }

    /**
     * Formats speed stored in meters/second according to [unit] (`km/h`, `mph`, `m/s`, or `knots`).
     */
    fun formatSpeed(speedMetersPerSecond: Float, unit: SpeedUnit): String {
        val safeMps = if (speedMetersPerSecond.isFinite()) speedMetersPerSecond.coerceAtLeast(0f) else 0f
        return when (unit) {
            SpeedUnit.KMH -> String.format(Locale.US, "%.1f km/h", safeMps * MPS_TO_KMH_FACTOR)
            SpeedUnit.MPH -> String.format(Locale.US, "%.1f mph", safeMps * MPS_TO_MPH_FACTOR)
            SpeedUnit.MPS -> String.format(Locale.US, "%.1f m/s", safeMps)
            SpeedUnit.KNOTS -> String.format(Locale.US, "%.1f kn", safeMps * MPS_TO_KNOTS_FACTOR)
        }
    }

    /**
     * Formats a horizontal GPS accuracy radius in meters as e.g. `"±4 m"`.
     */
    fun formatAccuracyMeters(accuracyMeters: Float?): String? {
        if (accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters <= 0f) return null
        return String.format(Locale.US, "±%d m", accuracyMeters.roundToInt().coerceAtLeast(1))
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
     * Builds offline, map-free plain text for the Android share sheet with no web/internet URLs,
     * applying [coordinatePrecision] rounding to protect user privacy when configured.
     */
    fun buildLocationShareText(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double?,
        coordinateFormat: CoordinateFormat,
        altitudeUnit: AltitudeUnit,
        coordinatePrecision: CoordinatePrecision = CoordinatePrecision.EXACT,
    ): String {
        val (sharedLat, sharedLon) = roundCoordinatesForPrecision(
            latitude = latitude,
            longitude = longitude,
            precision = coordinatePrecision,
        )
        val coordLine = when (coordinateFormat) {
            CoordinateFormat.DECIMAL -> {
                val decimals = when (coordinatePrecision) {
                    CoordinatePrecision.EXACT, CoordinatePrecision.APPROX_11M -> 4
                    CoordinatePrecision.APPROX_110M -> 3
                    CoordinatePrecision.APPROX_1KM -> 2
                }
                "${formatDecimalCoordinate(sharedLat, decimals)}, ${formatDecimalCoordinate(sharedLon, decimals)}"
            }
            CoordinateFormat.DMS,
            CoordinateFormat.DDM,
            -> formatCoordinatesLine(sharedLat, sharedLon, coordinateFormat)
        }
        val geoDecimals = when (coordinatePrecision) {
            CoordinatePrecision.EXACT -> 5
            CoordinatePrecision.APPROX_11M -> 4
            CoordinatePrecision.APPROX_110M -> 3
            CoordinatePrecision.APPROX_1KM -> 2
        }
        val geoUri = String.format(Locale.US, "geo:%.${geoDecimals}f,%.${geoDecimals}f", sharedLat, sharedLon)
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

    /**
     * Rounds [latitude] and [longitude] according to [precision] and formats both with [Locale.US]
     * and 5 decimal places (e.g. `"26.84670"` to `"80.94620"`).
     */
    fun formatShareCoordinates(
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
    ): Pair<String, String> {
        val safeLat = if (latitude.isFinite()) latitude.coerceIn(-90.0, 90.0) else 0.0
        val safeLon = if (longitude.isFinite()) longitude.coerceIn(-180.0, 180.0) else 0.0
        val (roundedLat, roundedLon) = roundCoordinatesForPrecision(
            latitude = safeLat,
            longitude = safeLon,
            precision = precision,
        )
        val cleanLat = if (roundedLat == 0.0) 0.0 else roundedLat
        val cleanLon = if (roundedLon == 0.0) 0.0 else roundedLon
        return String.format(Locale.US, "%.5f", cleanLat) to
            String.format(Locale.US, "%.5f", cleanLon)
    }

    /**
     * Returns copyable plain decimal coordinates (`"26.84670, 80.94620"`) formatted with [Locale.US]
     * so they paste cleanly into any map search bar.
     */
    fun buildShareCoordinatesOnly(
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
    ): String {
        val (latStr, lonStr) = formatShareCoordinates(latitude, longitude, precision)
        return "$latStr, $lonStr"
    }

    /**
     * Pure helper building plain-text location share content with a standard Maps search URL
     * and [Locale.US] decimal formatting:
     * ```
     * My location
     * 26.84670, 80.94620 (about 8 m accuracy)
     * https://www.google.com/maps/search/?api=1&query=26.84670,80.94620
     * ```
     */
    fun buildShareText(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float? = null,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
        label: String? = null,
    ): String {
        val (latStr, lonStr) = formatShareCoordinates(latitude, longitude, precision)
        val header = label?.trim()?.takeIf { it.isNotEmpty() } ?: "My location"
        val roundedAccuracy = accuracyMeters
            ?.takeIf { it.isFinite() && it > 0f }
            ?.roundToInt()
            ?.coerceAtLeast(1)
        val coordLine = if (roundedAccuracy != null) {
            "$latStr, $lonStr (about $roundedAccuracy m accuracy)"
        } else {
            "$latStr, $lonStr"
        }
        val mapsLink = "https://www.google.com/maps/search/?api=1&query=$latStr,$lonStr"
        return "$header\n$coordLine\n$mapsLink"
    }
}
