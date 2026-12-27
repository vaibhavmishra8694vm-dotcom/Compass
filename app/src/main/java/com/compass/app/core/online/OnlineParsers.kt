package com.compass.app.core.online

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class OpenMeteoElevationResult(
    val elevationMeters: Double,
)

data class SunriseSunsetApiResult(
    val sunriseUtcMillis: Long?,
    val sunsetUtcMillis: Long?,
    val solarNoonUtcMillis: Long?,
    val civilTwilightBeginUtcMillis: Long?,
    val civilTwilightEndUtcMillis: Long?,
)

data class AladhanTimingsResult(
    val fajrHm: Pair<Int, Int>?,
    val dhuhrHm: Pair<Int, Int>?,
    val asrHm: Pair<Int, Int>?,
    val maghribHm: Pair<Int, Int>?,
    val ishaHm: Pair<Int, Int>?,
    val hijriDay: Int?,
    val hijriMonth: Int?,
    val hijriYear: Int?,
    val hijriMonthName: String?,
)

data class JplHorizonsAzAltResult(
    val azimuthDeg: Double,
    val elevationDeg: Double,
)

/**
 * Pure-Kotlin parsers (zero Android `org.json` dependency so unit tests run directly on the JVM)
 * for every supported online verification source.
 */
object OnlineParsers {

    /**
     * Parses RFC 1123 HTTP Date header (e.g. `Thu, 10 Dec 2026 08:15:30 GMT`) to UTC epoch millis.
     */
    fun parseHttpDateHeader(header: String?): Long? {
        val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd-MMM-yyyy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy",
        )
        for (pattern in patterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    /**
     * Parses Open-Meteo Elevation API response: `{"elevation":[98.0]}`.
     */
    fun parseOpenMeteoElevation(jsonText: String): OpenMeteoElevationResult? = runCatching {
        val root = JsonValueParser.parseObject(jsonText) ?: return@runCatching null
        val arr = root["elevation"] as? List<*> ?: return@runCatching null
        if (arr.isEmpty()) return@runCatching null
        val meters = (arr[0] as? Number)?.toDouble() ?: return@runCatching null
        if (!meters.isFinite()) return@runCatching null
        OpenMeteoElevationResult(elevationMeters = meters)
    }.getOrNull()

    /**
     * Parses sunrise-sunset.org API response (`formatted=0`, ISO-8601 UTC timestamps).
     */
    fun parseSunriseSunset(jsonText: String): SunriseSunsetApiResult? = runCatching {
        val root = JsonValueParser.parseObject(jsonText) ?: return@runCatching null
        val status = root["status"] as? String ?: return@runCatching null
        if (!status.equals("OK", ignoreCase = true)) return@runCatching null
        val results = asStringMap(root["results"]) ?: return@runCatching null
        SunriseSunsetApiResult(
            sunriseUtcMillis = parseIso8601UtcMillis(results["sunrise"] as? String),
            sunsetUtcMillis = parseIso8601UtcMillis(results["sunset"] as? String),
            solarNoonUtcMillis = parseIso8601UtcMillis(results["solar_noon"] as? String),
            civilTwilightBeginUtcMillis = parseIso8601UtcMillis(results["civil_twilight_begin"] as? String),
            civilTwilightEndUtcMillis = parseIso8601UtcMillis(results["civil_twilight_end"] as? String),
        )
    }.getOrNull()

    /**
     * Parses ISO-8601 UTC strings like `2026-06-21T00:05:12+00:00` or `2026-06-21T00:05:12Z`.
     */
    fun parseIso8601UtcMillis(iso: String?): Long? {
        val raw = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Reject sentinel year 1970 returned by sunrise-sunset.org on polar day/night
        if (raw.startsWith("1970-01-01")) return null
        val regex = Regex(
            "^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.\\d+)?(Z|[+-]\\d{2}:?\\d{2})$",
        )
        val m = regex.matchEntire(raw) ?: return null
        val year = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val day = m.groupValues[3].toIntOrNull() ?: return null
        val hour = m.groupValues[4].toIntOrNull() ?: return null
        val minute = m.groupValues[5].toIntOrNull() ?: return null
        val second = m.groupValues[6].toIntOrNull() ?: return null
        val tzPart = m.groupValues[7]
        val offsetMillis = if (tzPart == "Z") {
            0L
        } else {
            val clean = tzPart.replace(":", "")
            val sign = if (clean.startsWith("-")) -1L else 1L
            val tzH = clean.substring(1, 3).toIntOrNull() ?: return null
            val tzM = clean.substring(3, 5).toIntOrNull() ?: return null
            sign * (tzH * 3_600_000L + tzM * 60_000L)
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, second)
        }
        val baseMs = runCatching { cal.timeInMillis }.getOrNull() ?: return null
        return baseMs - offsetMillis
    }

    /**
     * Parses Aladhan timings API response (`data.timings` + `data.date.hijri`).
     */
    fun parseAladhanTimings(jsonText: String): AladhanTimingsResult? = runCatching {
        val root = JsonValueParser.parseObject(jsonText) ?: return@runCatching null
        val code = (root["code"] as? Number)?.toInt() ?: -1
        if (code != 200) return@runCatching null
        val data = asStringMap(root["data"]) ?: return@runCatching null
        val timings = asStringMap(data["timings"]) ?: return@runCatching null
        val dateObj = asStringMap(data["date"])
        val hijri = asStringMap(dateObj?.get("hijri"))
        val hijriMonthObj = asStringMap(hijri?.get("month"))

        val hijriDay = (hijri?.get("day") as? String)?.toIntOrNull()
            ?: (hijri?.get("day") as? Number)?.toInt()
        val hijriMonth = (hijriMonthObj?.get("number") as? Number)?.toInt()?.takeIf { it in 1..12 }
            ?: (hijriMonthObj?.get("number") as? String)?.toIntOrNull()?.takeIf { it in 1..12 }
        val hijriYear = (hijri?.get("year") as? String)?.toIntOrNull()
            ?: (hijri?.get("year") as? Number)?.toInt()
        val hijriMonthName = (hijriMonthObj?.get("en") as? String)?.takeIf { it.isNotBlank() }

        AladhanTimingsResult(
            fajrHm = parseClockHm(timings["Fajr"] as? String),
            dhuhrHm = parseClockHm(timings["Dhuhr"] as? String),
            asrHm = parseClockHm(timings["Asr"] as? String),
            maghribHm = parseClockHm(timings["Maghrib"] as? String),
            ishaHm = parseClockHm(timings["Isha"] as? String),
            hijriDay = hijriDay,
            hijriMonth = hijriMonth,
            hijriYear = hijriYear,
            hijriMonthName = hijriMonthName,
        )
    }.getOrNull()

    /**
     * Parses Aladhan time strings like `"04:18"` or `"04:18 (IST)"` into `(hour24, minute)`.
     */
    fun parseClockHm(raw: String?): Pair<Int, Int>? {
        val text = raw?.trim() ?: return null
        val match = Regex("(\\d{1,2}):(\\d{2})").find(text) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h to m
    }

    /**
     * Defensively parses NASA JPL Horizons JSON output for `QUANTITIES='4'` (Apparent Az & El).
     * Extracts the first data line between `$$SOE` and `$$EOE` markers and reads the last two
     * finite numeric columns (`Azi_(a-app)` and `Elev_(a-app)`).
     */
    fun parseJplHorizonsAzAlt(jsonText: String): JplHorizonsAzAltResult? = runCatching {
        val root = JsonValueParser.parseObject(jsonText) ?: return@runCatching null
        val resultText = (root["result"] as? String)?.takeIf { it.isNotBlank() } ?: return@runCatching null
        val soeIdx = resultText.indexOf("\$\$SOE")
        val eoeIdx = resultText.indexOf("\$\$EOE")
        if (soeIdx < 0 || eoeIdx <= soeIdx) return@runCatching null

        val block = resultText.substring(soeIdx + 5, eoeIdx)
        val dataLine = block.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return@runCatching null

        val numericTokens = Regex("[+-]?\\d+\\.\\d+")
            .findAll(dataLine)
            .mapNotNull { it.value.toDoubleOrNull() }
            .filter { it.isFinite() }
            .toList()

        if (numericTokens.size < 2) return@runCatching null
        val az = numericTokens[numericTokens.size - 2]
        val el = numericTokens[numericTokens.size - 1]
        if (az !in 0.0..360.0 || el !in -90.0..90.0) return@runCatching null
        JplHorizonsAzAltResult(azimuthDeg = az, elevationDeg = el)
    }.getOrNull()

    private fun asStringMap(value: Any?): Map<String, Any?>? {
        val map = value as? Map<*, *> ?: return null
        val result = LinkedHashMap<String, Any?>(map.size)
        for ((k, v) in map) {
            if (k is String) {
                result[k] = v
            }
        }
        return result
    }
}

/**
 * Minimal strict RFC 8259 JSON parser written in pure Kotlin with recursion depth cap
 * so API response parsing runs identically on Android and pure-JVM unit tests.
 */
private class JsonValueParser(private val src: String) {
    private var pos = 0

    companion object {
        private const val MAX_DEPTH = 32

        fun parseObject(json: String): Map<String, Any?>? {
            val parser = JsonValueParser(json)
            parser.skipWs()
            if (parser.pos >= json.length || json[parser.pos] != '{') return null
            val obj = parser.readObject(0) ?: return null
            parser.skipWs()
            if (parser.pos != json.length) return null
            return obj
        }
    }

    private fun skipWs() {
        while (pos < src.length) {
            when (src[pos]) {
                ' ', '\t', '\r', '\n' -> pos++
                else -> return
            }
        }
    }

    private fun readValue(depth: Int): Pair<Boolean, Any?> {
        if (depth > MAX_DEPTH) return false to null
        skipWs()
        if (pos >= src.length) return false to null
        return when (src[pos]) {
            '{' -> {
                val obj = readObject(depth + 1) ?: return false to null
                true to obj
            }
            '[' -> {
                val arr = readArray(depth + 1) ?: return false to null
                true to arr
            }
            '"' -> {
                val str = readString() ?: return false to null
                true to str
            }
            't' -> if (src.startsWith("true", pos)) {
                pos += 4
                true to true
            } else {
                false to null
            }
            'f' -> if (src.startsWith("false", pos)) {
                pos += 5
                true to false
            } else {
                false to null
            }
            'n' -> if (src.startsWith("null", pos)) {
                pos += 4
                true to null
            } else {
                false to null
            }
            '-', in '0'..'9' -> {
                val num = readNumber() ?: return false to null
                true to num
            }
            else -> false to null
        }
    }

    private fun readObject(depth: Int): Map<String, Any?>? {
        if (depth > MAX_DEPTH || pos >= src.length || src[pos] != '{') return null
        pos++ // '{'
        skipWs()
        val map = LinkedHashMap<String, Any?>()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (pos < src.length) {
            skipWs()
            val key = readString() ?: return null
            skipWs()
            if (pos >= src.length || src[pos] != ':') return null
            pos++ // ':'
            val (ok, value) = readValue(depth)
            if (!ok) return null
            map[key] = value
            skipWs()
            if (pos >= src.length) return null
            when (src[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> return null
            }
        }
        return null
    }

    private fun readArray(depth: Int): List<Any?>? {
        if (depth > MAX_DEPTH || pos >= src.length || src[pos] != '[') return null
        pos++ // '['
        skipWs()
        val list = ArrayList<Any?>()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (pos < src.length) {
            val (ok, value) = readValue(depth)
            if (!ok) return null
            list.add(value)
            skipWs()
            if (pos >= src.length) return null
            when (src[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> return null
            }
        }
        return null
    }

    private fun readString(): String? {
        if (pos >= src.length || src[pos] != '"') return null
        pos++ // opening '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) return null
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) return null
                            val hex = src.substring(pos, pos + 4)
                            val code = hex.toIntOrNull(16) ?: return null
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> return null
                    }
                }
                else -> sb.append(ch)
            }
        }
        return null
    }

    private fun readNumber(): Double? {
        val start = pos
        if (pos < src.length && src[pos] == '-') pos++
        val intStart = pos
        while (pos < src.length && src[pos] in '0'..'9') pos++
        if (pos == intStart) return null
        if (pos < src.length && src[pos] == '.') {
            pos++
            val fracStart = pos
            while (pos < src.length && src[pos] in '0'..'9') pos++
            if (pos == fracStart) return null
        }
        if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
            pos++
            if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
            val expStart = pos
            while (pos < src.length && src[pos] in '0'..'9') pos++
            if (pos == expStart) return null
        }
        return src.substring(start, pos).toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
