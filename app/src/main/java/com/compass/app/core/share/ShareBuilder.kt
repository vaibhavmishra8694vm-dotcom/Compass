package com.compass.app.core.share

import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.utils.Formatters
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Single unified offline share, copy, and map-URI builder used by Compass main screen,
 * Places, Trip, Backtrack points, Planner spots, Sky Map, and Birthday Sky.
 * Always honors the user's [CoordinateFormat], [CoordinatePrecision], and privacy settings.
 */
object ShareBuilder {

    fun formatCoordinates(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
        privacyModeEnabled: Boolean = false,
    ): String {
        if (privacyModeEnabled) return Formatters.MASKED_COORDINATE_PLACEHOLDER
        val (lat, lon) = Formatters.roundCoordinatesForPrecision(latitude, longitude, precision)
        return Formatters.formatCoordinatesLine(lat, lon, format)
    }

    fun buildCoordinatesOnlyText(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
        precision: CoordinatePrecision,
    ): String {
        val (lat, lon) = Formatters.roundCoordinatesForPrecision(latitude, longitude, precision)
        return Formatters.formatCoordinatesLine(lat, lon, format)
    }

    fun buildMapsUrl(
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
    ): String {
        val (lat, lon) = Formatters.roundCoordinatesForPrecision(latitude, longitude, precision)
        return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon)
    }

    fun buildGeoUri(
        latitude: Double,
        longitude: Double,
        label: String? = null,
        precision: CoordinatePrecision = CoordinatePrecision.EXACT,
    ): String {
        if (!latitude.isFinite() || !longitude.isFinite()) return "geo:0,0"
        val (lat, lon) = Formatters.roundCoordinatesForPrecision(latitude, longitude, precision)
        val coords = String.format(Locale.US, "%.6f,%.6f", lat, lon)
        val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanLabel != null) {
            val encoded = runCatching {
                URLEncoder.encode(cleanLabel, StandardCharsets.UTF_8.name()).replace("+", "%20")
            }.getOrDefault(cleanLabel)
            "geo:$coords?q=$coords($encoded)"
        } else {
            "geo:$coords?q=$coords"
        }
    }

    fun buildFullLocationShareText(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat,
        precision: CoordinatePrecision,
        label: String? = null,
        altitudeMeters: Double? = null,
        altitudeUnit: AltitudeUnit = AltitudeUnit.METERS,
        extraSummary: String? = null,
    ): String {
        val (lat, lon) = Formatters.roundCoordinatesForPrecision(latitude, longitude, precision)
        val coordText = Formatters.formatCoordinatesLine(lat, lon, format)
        val mapsLink = buildMapsUrl(lat, lon, precision)
        return buildString {
            if (!label.isNullOrBlank()) {
                append(label.trim())
                append('\n')
            }
            append(coordText)
            if (altitudeMeters != null && altitudeMeters.isFinite()) {
                append('\n')
                append("Alt: ")
                append(Formatters.formatAltitude(altitudeMeters, altitudeUnit))
            }
            if (!extraSummary.isNullOrBlank()) {
                append('\n')
                append(extraSummary.trim())
            }
            append('\n')
            append(mapsLink)
        }
    }
}
