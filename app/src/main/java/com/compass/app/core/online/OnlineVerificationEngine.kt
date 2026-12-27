package com.compass.app.core.online

import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.time.TimeProvider
import com.compass.app.data.AppSettings
import com.compass.app.data.TimeFormat
import com.compass.app.utils.Formatters
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerName
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyPlanetEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin online verification engine enforcing explicit user consent, master-switch
 * gating, tolerance classification, prayer adjustment suggestions (clamped -30..+30 min),
 * and in-memory-only result storage.
 */
class OnlineVerificationEngine(
    private val httpClient: OnlineHttpClient,
    private val timeProvider: TimeProvider,
) {
    private val _state = MutableStateFlow(OnlineVerificationSnapshot())
    val state: StateFlow<OnlineVerificationSnapshot> = _state.asStateFlow()

    fun clearResults() {
        _state.value = OnlineVerificationSnapshot()
    }

    fun isAllowedBySettings(settings: AppSettings): Boolean =
        settings.onlineFeaturesEnabled && settings.onlineConsentAccepted

    suspend fun runCategory(
        category: OnlineCheckCategory,
        location: ActiveLocation?,
        settings: AppSettings,
    ): List<VerificationRow> {
        if (!isAllowedBySettings(settings)) {
            val blocked = listOf(
                couldNotCheckRow(
                    id = "${category.name.lowercase()}_consent",
                    category = category,
                    label = categoryLabel(category),
                    sourceName = "Consent required",
                    note = "Enable online checks and accept the data notice first.",
                ),
            )
            updateCategoryRows(category, blocked, location, settings, errorMsg = null)
            return blocked
        }
        if (location == null) {
            val missing = listOf(
                couldNotCheckRow(
                    id = "${category.name.lowercase()}_noloc",
                    category = category,
                    label = categoryLabel(category),
                    sourceName = "Location required",
                    note = "Select or acquire a location first.",
                ),
            )
            updateCategoryRows(category, missing, null, settings, errorMsg = null)
            return missing
        }

        _state.value = _state.value.copy(isRunning = true, runningCategory = category, lastErrorMessage = null)
        val (rows, errorMsg) = when (category) {
            OnlineCheckCategory.CLOCK -> runClockCheck(location, settings)
            OnlineCheckCategory.ALTITUDE -> runAltitudeCheck(location, settings)
            OnlineCheckCategory.SUN_TIMES -> runSunTimesCheck(location, settings)
            OnlineCheckCategory.PRAYER_TIMES -> runPrayerTimesCheck(location, settings)
            OnlineCheckCategory.SKY_POSITIONS -> runSkyPositionsCheck(location, settings)
        }
        updateCategoryRows(category, rows, location, settings, errorMsg)
        return rows
    }

    suspend fun runAll(
        location: ActiveLocation?,
        settings: AppSettings,
    ) {
        if (!isAllowedBySettings(settings) || location == null) {
            runCategory(OnlineCheckCategory.CLOCK, location, settings)
            return
        }
        for (cat in OnlineCheckCategory.entries) {
            runCategory(cat, location, settings)
        }
    }

    private fun updateCategoryRows(
        category: OnlineCheckCategory,
        rows: List<VerificationRow>,
        location: ActiveLocation?,
        settings: AppSettings,
        errorMsg: String?,
    ) {
        val current = _state.value
        val updatedMap = current.rowsByCategory.toMutableMap().apply {
            put(category, rows)
        }
        _state.value = current.copy(
            isRunning = false,
            runningCategory = null,
            rowsByCategory = updatedMap,
            lastErrorMessage = errorMsg,
            lastCheckedLocationLat = location?.latitude ?: current.lastCheckedLocationLat,
            lastCheckedLocationLon = location?.longitude ?: current.lastCheckedLocationLon,
            lastCheckedPrecision = settings.onlineLocationPrecision,
        )
    }

    private suspend fun runClockCheck(
        location: ActiveLocation,
        settings: AppSettings,
    ): Pair<List<VerificationRow>, String?> {
        val url = OnlineSources.buildOpenMeteoElevationUrl(
            location.latitude,
            location.longitude,
            settings.onlineLocationPrecision,
        )
        return when (val resp = httpClient.get(OnlineSources.ServiceId.OPEN_METEO, url)) {
            is OnlineResponse.Failure -> {
                val row = couldNotCheckRow(
                    id = "clock_offset",
                    category = OnlineCheckCategory.CLOCK,
                    label = "Device clock vs server time",
                    sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                    note = resp.message,
                )
                listOf(row) to resp.message
            }
            is OnlineResponse.Success -> {
                val serverMillis = OnlineParsers.parseHttpDateHeader(resp.serverDateHeader)
                if (serverMillis == null) {
                    val row = couldNotCheckRow(
                        id = "clock_offset",
                        category = OnlineCheckCategory.CLOCK,
                        label = "Device clock vs server time",
                        sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                        note = "Server did not return a readable Date header.",
                    )
                    listOf(row) to null
                } else {
                    val row = compareClockOffset(
                        deviceMillis = resp.receivedAtDeviceMillis,
                        serverMillis = serverMillis,
                        sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                        checkedAtMillis = timeProvider.realNowMillis(),
                        timeFormat = settings.timeFormat,
                        timeZone = timeProvider.timeZone(),
                    )
                    listOf(row) to null
                }
            }
        }
    }

    private suspend fun runAltitudeCheck(
        location: ActiveLocation,
        settings: AppSettings,
    ): Pair<List<VerificationRow>, String?> {
        val url = OnlineSources.buildOpenMeteoElevationUrl(
            location.latitude,
            location.longitude,
            settings.onlineLocationPrecision,
        )
        return when (val resp = httpClient.get(OnlineSources.ServiceId.OPEN_METEO, url)) {
            is OnlineResponse.Failure -> {
                val row = couldNotCheckRow(
                    id = "altitude",
                    category = OnlineCheckCategory.ALTITUDE,
                    label = "Elevation (MSL)",
                    sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                    note = resp.message,
                )
                listOf(row) to resp.message
            }
            is OnlineResponse.Success -> {
                val parsed = OnlineParsers.parseOpenMeteoElevation(resp.body)
                if (parsed == null) {
                    val row = couldNotCheckRow(
                        id = "altitude",
                        category = OnlineCheckCategory.ALTITUDE,
                        label = "Elevation (MSL)",
                        sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                        note = "Unexpected elevation response format.",
                    )
                    listOf(row) to null
                } else {
                    val ourMsl = location.mslAltitudeMeters
                    val ourRaw = location.altitudeMeters
                    val isMsl = ourMsl != null
                    val ourAlt = ourMsl ?: ourRaw
                    val row = compareAltitude(
                        ourAltitudeMeters = ourAlt,
                        isMslAltitude = isMsl,
                        onlineElevationMeters = parsed.elevationMeters,
                        sourceName = OnlineSources.ServiceId.OPEN_METEO.displayName,
                        checkedAtMillis = timeProvider.realNowMillis(),
                    )
                    listOf(row) to null
                }
            }
        }
    }

    private suspend fun runSunTimesCheck(
        location: ActiveLocation,
        settings: AppSettings,
    ): Pair<List<VerificationRow>, String?> {
        val tz = timeProvider.timeZone()
        val utcTz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utcTz).apply { timeInMillis = timeProvider.realNowMillis() }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val url = OnlineSources.buildSunriseSunsetUrl(
            latitude = location.latitude,
            longitude = location.longitude,
            year = year,
            month1Based = month,
            day = day,
            precision = settings.onlineLocationPrecision,
        )
        return when (val resp = httpClient.get(OnlineSources.ServiceId.SUNRISE_SUNSET, url)) {
            is OnlineResponse.Failure -> {
                val row = couldNotCheckRow(
                    id = "sun_times",
                    category = OnlineCheckCategory.SUN_TIMES,
                    label = "Sunrise, sunset & twilight",
                    sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                    note = resp.message,
                )
                listOf(row) to resp.message
            }
            is OnlineResponse.Success -> {
                val parsed = OnlineParsers.parseSunriseSunset(resp.body)
                if (parsed == null) {
                    val row = couldNotCheckRow(
                        id = "sun_times",
                        category = OnlineCheckCategory.SUN_TIMES,
                        label = "Sunrise, sunset & twilight",
                        sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                        note = "Unexpected sunrise-sunset.org response.",
                    )
                    listOf(row) to null
                } else {
                    val (rLat, rLon) = OnlineSources.roundCoordinates(
                        location.latitude,
                        location.longitude,
                        settings.onlineLocationPrecision,
                    )
                    val dayStartMillis = Calendar.getInstance(utcTz).apply {
                        clear()
                        set(year, month - 1, day, 0, 0, 0)
                    }.timeInMillis
                    val solar = PlannerAstronomy.computeDayTwilightAndWindows(
                        dayStartMillis = dayStartMillis,
                        latDeg = rLat,
                        lonDeg = rLon,
                        elevationMeters = 0.0,
                        applyElevationCorrection = false,
                    )
                    val now = timeProvider.realNowMillis()
                    val rows = listOf(
                        compareTimestampMinutes(
                            id = "sun_sunrise",
                            category = OnlineCheckCategory.SUN_TIMES,
                            label = "Sunrise",
                            ourMillis = solar.sunriseMillis,
                            onlineMillis = parsed.sunriseUtcMillis,
                            sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        ),
                        compareTimestampMinutes(
                            id = "sun_noon",
                            category = OnlineCheckCategory.SUN_TIMES,
                            label = "Solar noon",
                            ourMillis = solar.solarNoonMillis,
                            onlineMillis = parsed.solarNoonUtcMillis,
                            sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        ),
                        compareTimestampMinutes(
                            id = "sun_sunset",
                            category = OnlineCheckCategory.SUN_TIMES,
                            label = "Sunset",
                            ourMillis = solar.sunsetMillis,
                            onlineMillis = parsed.sunsetUtcMillis,
                            sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        ),
                        compareTimestampMinutes(
                            id = "sun_twilight_begin",
                            category = OnlineCheckCategory.SUN_TIMES,
                            label = "Civil twilight begin",
                            ourMillis = solar.civilDawnMillis,
                            onlineMillis = parsed.civilTwilightBeginUtcMillis,
                            sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        ),
                        compareTimestampMinutes(
                            id = "sun_twilight_end",
                            category = OnlineCheckCategory.SUN_TIMES,
                            label = "Civil twilight end",
                            ourMillis = solar.civilDuskMillis,
                            onlineMillis = parsed.civilTwilightEndUtcMillis,
                            sourceName = OnlineSources.ServiceId.SUNRISE_SUNSET.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        ),
                    )
                    rows to null
                }
            }
        }
    }

    private suspend fun runPrayerTimesCheck(
        location: ActiveLocation,
        settings: AppSettings,
    ): Pair<List<VerificationRow>, String?> {
        val tz = timeProvider.timeZone()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = timeProvider.realNowMillis() }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val url = OnlineSources.buildAladhanTimingsUrl(
            latitude = location.latitude,
            longitude = location.longitude,
            year = year,
            month1Based = month,
            day = day,
            method = settings.prayerMethod,
            school = settings.prayerAsrSchool,
            precision = settings.onlineLocationPrecision,
            timeZoneId = tz.id,
        )
        return when (val resp = httpClient.get(OnlineSources.ServiceId.ALADHAN, url)) {
            is OnlineResponse.Failure -> {
                val row = couldNotCheckRow(
                    id = "prayer_times",
                    category = OnlineCheckCategory.PRAYER_TIMES,
                    label = "Prayer times (Namaz)",
                    sourceName = OnlineSources.ServiceId.ALADHAN.displayName,
                    note = resp.message,
                )
                listOf(row) to resp.message
            }
            is OnlineResponse.Success -> {
                val parsed = OnlineParsers.parseAladhanTimings(resp.body)
                if (parsed == null) {
                    val row = couldNotCheckRow(
                        id = "prayer_times",
                        category = OnlineCheckCategory.PRAYER_TIMES,
                        label = "Prayer times (Namaz)",
                        sourceName = OnlineSources.ServiceId.ALADHAN.displayName,
                        note = "Unexpected Aladhan response.",
                    )
                    listOf(row) to null
                } else {
                    val (rLat, rLon) = OnlineSources.roundCoordinates(
                        location.latitude,
                        location.longitude,
                        settings.onlineLocationPrecision,
                    )
                    val ours = PrayerTimesEngine.computeDailyPrayerTimes(
                        year = year,
                        month1Based = month,
                        day = day,
                        latDeg = rLat,
                        lonDeg = rLon,
                        elevationMeters = 0.0,
                        method = settings.prayerMethod,
                        asrSchool = settings.prayerAsrSchool,
                        highLatitudeRule = settings.prayerHighLatRule,
                        adjustments = settings.prayerAdjustments,
                        hijriAdjustmentDays = settings.hijriAdjustmentDays,
                        timeZone = tz,
                    )
                    val now = timeProvider.realNowMillis()
                    val prayers = listOf(
                        Triple(PrayerName.FAJR, "Fajr", ours.fajrMillis to parsed.fajrHm),
                        Triple(PrayerName.DHUHR, "Dhuhr", ours.dhuhrMillis to parsed.dhuhrHm),
                        Triple(PrayerName.ASR, "Asr", ours.asrMillis to parsed.asrHm),
                        Triple(PrayerName.MAGHRIB, "Maghrib", ours.maghribMillis to parsed.maghribHm),
                        Triple(PrayerName.ISHA, "Isha", ours.ishaMillis to parsed.ishaHm),
                    )
                    val rows = prayers.map { (prayerName, label, pair) ->
                        val onlineMillis = pair.second?.let { (h, m) ->
                            Calendar.getInstance(tz).apply {
                                clear()
                                set(year, month - 1, day, h, m, 0)
                            }.timeInMillis
                        }
                        comparePrayerTime(
                            prayerName = prayerName,
                            label = label,
                            ourMillis = pair.first,
                            onlineMillis = onlineMillis,
                            currentAdjustments = settings.prayerAdjustments,
                            sourceName = OnlineSources.ServiceId.ALADHAN.displayName,
                            checkedAtMillis = now,
                            timeFormat = settings.timeFormat,
                            timeZone = tz,
                        )
                    }.toMutableList()

                    if (parsed.hijriDay != null && parsed.hijriMonth != null && parsed.hijriYear != null) {
                        rows.add(
                            compareHijriDate(
                                ourDay = ours.hijriDate.day,
                                ourMonth = ours.hijriDate.month1Based,
                                ourYear = ours.hijriDate.year,
                                onlineDay = parsed.hijriDay,
                                onlineMonth = parsed.hijriMonth,
                                onlineYear = parsed.hijriYear,
                                sourceName = OnlineSources.ServiceId.ALADHAN.displayName,
                                checkedAtMillis = now,
                            ),
                        )
                    }
                    rows to null
                }
            }
        }
    }

    private suspend fun runSkyPositionsCheck(
        location: ActiveLocation,
        settings: AppSettings,
    ): Pair<List<VerificationRow>, String?> {
        val now = timeProvider.realNowMillis()
        // Round to exact minute so Horizons START_TIME matches our computed instant
        val instantMillis = (now / 60_000L) * 60_000L
        val (rLat, rLon) = OnlineSources.roundCoordinates(
            location.latitude,
            location.longitude,
            settings.onlineLocationPrecision,
        )
        val elevM = location.mslAltitudeMeters ?: location.altitudeMeters ?: 0.0
        val rows = mutableListOf<VerificationRow>()
        var lastErr: String? = null

        for (spec in OnlineSources.HORIZONS_BODIES) {
            val url = OnlineSources.buildJplHorizonsUrl(
                commandId = spec.commandId,
                latitude = rLat,
                longitude = rLon,
                elevationMeters = elevM,
                utcTimeMillis = instantMillis,
                precision = settings.onlineLocationPrecision,
            )
            when (val resp = httpClient.get(OnlineSources.ServiceId.JPL_HORIZONS, url)) {
                is OnlineResponse.Failure -> {
                    lastErr = resp.message
                    rows.add(
                        couldNotCheckRow(
                            id = "sky_${spec.id}",
                            category = OnlineCheckCategory.SKY_POSITIONS,
                            label = "${spec.name} position",
                            sourceName = OnlineSources.ServiceId.JPL_HORIZONS.displayName,
                            note = resp.message,
                        ),
                    )
                }
                is OnlineResponse.Success -> {
                    val parsed = OnlineParsers.parseJplHorizonsAzAlt(resp.body)
                    if (parsed == null) {
                        rows.add(
                            couldNotCheckRow(
                                id = "sky_${spec.id}",
                                category = OnlineCheckCategory.SKY_POSITIONS,
                                label = "${spec.name} position",
                                sourceName = OnlineSources.ServiceId.JPL_HORIZONS.displayName,
                                note = "Could not parse Horizons table output.",
                            ),
                        )
                    } else {
                        val (ourAz, ourAlt) = computeLocalBodyAzAlt(
                            bodyId = spec.id,
                            latDeg = rLat,
                            lonDeg = rLon,
                            elevMeters = elevM,
                            timeMillis = instantMillis,
                        )
                        rows.add(
                            compareSkyAngle(
                                id = "sky_${spec.id}",
                                label = "${spec.name} (Az / Alt)",
                                ourAzDeg = ourAz,
                                ourAltDeg = ourAlt,
                                onlineAzDeg = parsed.azimuthDeg,
                                onlineAltDeg = parsed.elevationDeg,
                                toleranceDeg = spec.toleranceDeg,
                                sourceName = OnlineSources.ServiceId.JPL_HORIZONS.displayName,
                                checkedAtMillis = timeProvider.realNowMillis(),
                            ),
                        )
                    }
                }
            }
        }
        return rows to lastErr
    }

    private fun computeLocalBodyAzAlt(
        bodyId: String,
        latDeg: Double,
        lonDeg: Double,
        elevMeters: Double,
        timeMillis: Long,
    ): Pair<Double, Double> {
        return when (bodyId) {
            "sun" -> {
                val p = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, timeMillis, latDeg, lonDeg, elevMeters, true)
                p.azimuthDeg to p.altitudeDeg
            }
            "moon" -> {
                val p = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, timeMillis, latDeg, lonDeg, elevMeters, true)
                p.azimuthDeg to p.altitudeDeg
            }
            else -> {
                val jdUT = PlannerAstronomy.julianDateFromMillis(timeMillis)
                val lst = SkyAstronomyMath.lstDegrees(jdUT, lonDeg)
                val planets = SkyPlanetEngine.computeAllPlanets(timeMillis)
                val match = planets.firstOrNull { it.id.englishName.equals(bodyId, ignoreCase = true) }
                if (match != null) {
                    val hor = SkyAstronomyMath.equatorialToHorizontal(
                        raHours = match.raHoursDate,
                        decDeg = match.decDegDate,
                        latDeg = latDeg,
                        lstDeg = lst,
                        applyRefraction = true,
                    )
                    hor.azimuthDeg to hor.altitudeDeg
                } else {
                    0.0 to 0.0
                }
            }
        }
    }

    private fun couldNotCheckRow(
        id: String,
        category: OnlineCheckCategory,
        label: String,
        sourceName: String,
        note: String,
    ): VerificationRow = VerificationRow(
        id = id,
        category = category,
        label = label,
        ourValue = "—",
        onlineValue = "—",
        differenceText = "—",
        toleranceText = "—",
        status = VerificationStatus.COULD_NOT_CHECK,
        sourceName = sourceName,
        checkedAtMillis = timeProvider.realNowMillis(),
        note = note,
    )

    companion object {
        const val CLOCK_WARN_SECONDS = 5L
        const val CLOCK_MISMATCH_SECONDS = 60L
        const val TIME_SMALL_DIFF_MINUTES = 1.0
        const val TIME_MISMATCH_MINUTES = 3.0
        const val ALTITUDE_SMALL_DIFF_METERS = 15.0
        const val ALTITUDE_MISMATCH_METERS = 50.0

        fun categoryLabel(category: OnlineCheckCategory): String = when (category) {
            OnlineCheckCategory.CLOCK -> "Device clock vs server time"
            OnlineCheckCategory.ALTITUDE -> "Altitude / Elevation"
            OnlineCheckCategory.SUN_TIMES -> "Sunrise, sunset & twilight"
            OnlineCheckCategory.PRAYER_TIMES -> "Prayer times (Namaz)"
            OnlineCheckCategory.SKY_POSITIONS -> "Sun, Moon & planets"
        }

        fun compareClockOffset(
            deviceMillis: Long,
            serverMillis: Long,
            sourceName: String,
            checkedAtMillis: Long,
            timeFormat: TimeFormat = TimeFormat.HOUR_24,
            timeZone: TimeZone = TimeZone.getDefault(),
        ): VerificationRow {
            val offsetSec = ((deviceMillis - serverMillis) / 1000.0).roundToInt().toLong()
            val absSec = abs(offsetSec)
            val status = when {
                absSec > CLOCK_MISMATCH_SECONDS -> VerificationStatus.MISMATCH
                absSec > CLOCK_WARN_SECONDS -> VerificationStatus.SMALL_DIFFERENCE
                else -> VerificationStatus.MATCH
            }
            val sign = if (offsetSec >= 0) "+" else ""
            return VerificationRow(
                id = "clock_offset",
                category = OnlineCheckCategory.CLOCK,
                label = "Device clock vs server time",
                ourValue = Formatters.formatClockTimeInTimeZone(deviceMillis, timeFormat, timeZone),
                onlineValue = Formatters.formatClockTimeInTimeZone(serverMillis, timeFormat, timeZone),
                differenceText = "${sign}${offsetSec} s",
                toleranceText = "≤ ${CLOCK_WARN_SECONDS} s (mismatch > ${CLOCK_MISMATCH_SECONDS} s)",
                status = status,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
                clockOffsetSeconds = offsetSec,
                note = if (absSec > CLOCK_WARN_SECONDS) {
                    "Device clock differs from server time. Check system Date & Time settings."
                } else {
                    null
                },
            )
        }

        fun compareAltitude(
            ourAltitudeMeters: Double?,
            isMslAltitude: Boolean,
            onlineElevationMeters: Double,
            sourceName: String,
            checkedAtMillis: Long,
        ): VerificationRow {
            val onlineText = String.format(Locale.US, "%.0f m MSL", onlineElevationMeters)
            val ellipsoidNote = if (!isMslAltitude) {
                "GPS altitude is relative to the WGS-84 ellipsoid and can differ from sea level height by tens of meters."
            } else {
                null
            }
            if (ourAltitudeMeters == null || !ourAltitudeMeters.isFinite()) {
                return VerificationRow(
                    id = "altitude",
                    category = OnlineCheckCategory.ALTITUDE,
                    label = "Elevation (MSL)",
                    ourValue = "Unavailable",
                    onlineValue = onlineText,
                    differenceText = "—",
                    toleranceText = "≤ ${ALTITUDE_SMALL_DIFF_METERS.toInt()} m",
                    status = VerificationStatus.SMALL_DIFFERENCE,
                    sourceName = sourceName,
                    checkedAtMillis = checkedAtMillis,
                    note = ellipsoidNote,
                    onlineElevationMeters = onlineElevationMeters,
                )
            }
            val diffM = ourAltitudeMeters - onlineElevationMeters
            val absDiff = abs(diffM)
            val status = when {
                absDiff > ALTITUDE_MISMATCH_METERS -> VerificationStatus.MISMATCH
                absDiff > ALTITUDE_SMALL_DIFF_METERS -> VerificationStatus.SMALL_DIFFERENCE
                else -> VerificationStatus.MATCH
            }
            return VerificationRow(
                id = "altitude",
                category = OnlineCheckCategory.ALTITUDE,
                label = if (isMslAltitude) "Elevation (MSL)" else "Altitude (GPS ellipsoid vs MSL)",
                ourValue = String.format(Locale.US, "%.0f m", ourAltitudeMeters),
                onlineValue = onlineText,
                differenceText = String.format(Locale.US, "%+.0f m", diffM),
                toleranceText = "≤ ${ALTITUDE_SMALL_DIFF_METERS.toInt()} m",
                status = status,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
                note = ellipsoidNote,
                onlineElevationMeters = onlineElevationMeters,
            )
        }

        fun compareTimestampMinutes(
            id: String,
            category: OnlineCheckCategory,
            label: String,
            ourMillis: Long?,
            onlineMillis: Long?,
            sourceName: String,
            checkedAtMillis: Long,
            timeFormat: TimeFormat,
            timeZone: TimeZone,
        ): VerificationRow {
            if (ourMillis == null || onlineMillis == null) {
                return VerificationRow(
                    id = id,
                    category = category,
                    label = label,
                    ourValue = ourMillis?.let { Formatters.formatClockTimeInTimeZone(it, timeFormat, timeZone) } ?: "—",
                    onlineValue = onlineMillis?.let { Formatters.formatClockTimeInTimeZone(it, timeFormat, timeZone) } ?: "—",
                    differenceText = "—",
                    toleranceText = "≤ 1 min (mismatch > 3 min)",
                    status = VerificationStatus.COULD_NOT_CHECK,
                    sourceName = sourceName,
                    checkedAtMillis = checkedAtMillis,
                )
            }
            val diffMin = (onlineMillis - ourMillis) / 60_000.0
            val absMin = abs(diffMin)
            val status = when {
                absMin > TIME_MISMATCH_MINUTES -> VerificationStatus.MISMATCH
                absMin > TIME_SMALL_DIFF_MINUTES -> VerificationStatus.SMALL_DIFFERENCE
                else -> VerificationStatus.MATCH
            }
            return VerificationRow(
                id = id,
                category = category,
                label = label,
                ourValue = Formatters.formatClockTimeInTimeZone(ourMillis, timeFormat, timeZone),
                onlineValue = Formatters.formatClockTimeInTimeZone(onlineMillis, timeFormat, timeZone),
                differenceText = String.format(Locale.US, "%+.1f min", diffMin),
                toleranceText = "≤ 1 min (mismatch > 3 min)",
                status = status,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
            )
        }

        fun comparePrayerTime(
            prayerName: PrayerName,
            label: String,
            ourMillis: Long?,
            onlineMillis: Long?,
            currentAdjustments: PrayerAdjustments,
            sourceName: String,
            checkedAtMillis: Long,
            timeFormat: TimeFormat,
            timeZone: TimeZone,
        ): VerificationRow {
            val base = compareTimestampMinutes(
                id = "prayer_${prayerName.name.lowercase()}",
                category = OnlineCheckCategory.PRAYER_TIMES,
                label = label,
                ourMillis = ourMillis,
                onlineMillis = onlineMillis,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
                timeFormat = timeFormat,
                timeZone = timeZone,
            )
            if (ourMillis == null || onlineMillis == null) return base
            val deltaMin = ((onlineMillis - ourMillis) / 60_000.0).roundToInt()
            val suggestion = buildPrayerAdjustmentSuggestion(
                prayer = prayerName,
                deltaMinutes = deltaMin,
                currentAdjustments = currentAdjustments,
            )
            return base.copy(prayerSuggestion = suggestion)
        }

        fun buildPrayerAdjustmentSuggestion(
            prayer: PrayerName,
            deltaMinutes: Int,
            currentAdjustments: PrayerAdjustments,
        ): PrayerAdjustmentSuggestion? {
            if (deltaMinutes == 0) return null
            val current = when (prayer) {
                PrayerName.FAJR -> currentAdjustments.fajrMin
                PrayerName.SUNRISE -> currentAdjustments.sunriseMin
                PrayerName.DHUHR -> currentAdjustments.dhuhrMin
                PrayerName.ASR -> currentAdjustments.asrMin
                PrayerName.MAGHRIB -> currentAdjustments.maghribMin
                PrayerName.ISHA -> currentAdjustments.ishaMin
            }
            val targetTotal = (current + deltaMinutes).coerceIn(-30, 30)
            val effectiveDelta = targetTotal - current
            if (effectiveDelta == 0) return null
            return PrayerAdjustmentSuggestion(
                prayer = prayer,
                suggestedDeltaMinutes = effectiveDelta,
                newTotalAdjustmentMinutes = targetTotal,
            )
        }

        fun applyPrayerSuggestion(
            current: PrayerAdjustments,
            suggestion: PrayerAdjustmentSuggestion,
        ): PrayerAdjustments = when (suggestion.prayer) {
            PrayerName.FAJR -> current.copy(fajrMin = suggestion.newTotalAdjustmentMinutes)
            PrayerName.SUNRISE -> current.copy(sunriseMin = suggestion.newTotalAdjustmentMinutes)
            PrayerName.DHUHR -> current.copy(dhuhrMin = suggestion.newTotalAdjustmentMinutes)
            PrayerName.ASR -> current.copy(asrMin = suggestion.newTotalAdjustmentMinutes)
            PrayerName.MAGHRIB -> current.copy(maghribMin = suggestion.newTotalAdjustmentMinutes)
            PrayerName.ISHA -> current.copy(ishaMin = suggestion.newTotalAdjustmentMinutes)
        }.clamped()

        fun compareHijriDate(
            ourDay: Int,
            ourMonth: Int,
            ourYear: Int,
            onlineDay: Int,
            onlineMonth: Int,
            onlineYear: Int,
            sourceName: String,
            checkedAtMillis: Long,
        ): VerificationRow {
            val ourJdn = tabularHijriToJdn(ourYear, ourMonth, ourDay)
            val onlineJdn = tabularHijriToJdn(onlineYear, onlineMonth, onlineDay)
            val diffDays = onlineJdn - ourJdn
            val absDays = abs(diffDays)
            val status = when {
                absDays == 0 -> VerificationStatus.MATCH
                absDays == 1 -> VerificationStatus.SMALL_DIFFERENCE
                else -> VerificationStatus.MISMATCH
            }
            return VerificationRow(
                id = "prayer_hijri",
                category = OnlineCheckCategory.PRAYER_TIMES,
                label = "Hijri date",
                ourValue = String.format(Locale.US, "%02d-%02d-%04d", ourDay, ourMonth, ourYear),
                onlineValue = String.format(Locale.US, "%02d-%02d-%04d", onlineDay, onlineMonth, onlineYear),
                differenceText = if (diffDays == 0) "0 d" else String.format(Locale.US, "%+d d", diffDays),
                toleranceText = "≤ 1 day",
                status = status,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
            )
        }

        private fun tabularHijriToJdn(year: Int, month: Int, day: Int): Int {
            val y = year.toLong()
            val m = month.toLong()
            val d = day.toLong()
            return (
                ((11L * y + 3L) / 30L) +
                    354L * y +
                    30L * m -
                    ((m - 1L) / 2L) +
                    d +
                    1948440L -
                    385L
                ).toInt()
        }

        fun compareSkyAngle(
            id: String,
            label: String,
            ourAzDeg: Double,
            ourAltDeg: Double,
            onlineAzDeg: Double,
            onlineAltDeg: Double,
            toleranceDeg: Double,
            sourceName: String,
            checkedAtMillis: Long,
        ): VerificationRow {
            val sep = SkyAstronomyMath.angularSeparationHorizontalDeg(
                ourAzDeg,
                ourAltDeg,
                onlineAzDeg,
                onlineAltDeg,
            )
            val status = when {
                sep <= toleranceDeg -> VerificationStatus.MATCH
                sep <= toleranceDeg * 2.5 -> VerificationStatus.SMALL_DIFFERENCE
                else -> VerificationStatus.MISMATCH
            }
            return VerificationRow(
                id = id,
                category = OnlineCheckCategory.SKY_POSITIONS,
                label = label,
                ourValue = String.format(Locale.US, "%.2f° / %+.2f°", ourAzDeg, ourAltDeg),
                onlineValue = String.format(Locale.US, "%.2f° / %+.2f°", onlineAzDeg, onlineAltDeg),
                differenceText = String.format(Locale.US, "%.2f°", sep),
                toleranceText = String.format(Locale.US, "≤ %.1f°", toleranceDeg),
                status = status,
                sourceName = sourceName,
                checkedAtMillis = checkedAtMillis,
            )
        }
    }
}
