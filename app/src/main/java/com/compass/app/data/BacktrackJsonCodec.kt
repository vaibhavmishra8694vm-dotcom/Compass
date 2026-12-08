package com.compass.app.data

import androidx.compose.runtime.Immutable
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackRecorder

/**
 * Saved encrypted breadcrumb trail. Never log path names or coordinates.
 */
@Immutable
data class BacktrackPath(
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val durationMillis: Long,
    val distanceMeters: Double,
    val points: List<BacktrackPoint>,
)

sealed interface BacktrackLoadState {
    data object Loading : BacktrackLoadState
    @Immutable
    data class Ready(val paths: List<BacktrackPath>) : BacktrackLoadState
    data object DecryptionFailed : BacktrackLoadState
}

sealed interface SaveBacktrackPathResult {
    data class Success(val path: BacktrackPath) : SaveBacktrackPathResult
    data class StorageFull(val oldestPath: BacktrackPath) : SaveBacktrackPathResult
    data object InvalidInput : SaveBacktrackPathResult
}

object BacktrackPathValidator {
    const val MAX_SAVED_PATHS = 5
    const val MAX_NAME_LENGTH = 40
    const val MAX_POINTS_PER_PATH = BacktrackRecorder.MAX_POINTS

    fun sanitizeName(raw: String): String = raw.trim().take(MAX_NAME_LENGTH)

    fun areValidPoints(points: List<BacktrackPoint>): Boolean {
        if (points.isEmpty() || points.size > MAX_POINTS_PER_PATH) return false
        return points.all { pt ->
            WaypointValidator.isValidLatitude(pt.latitude) &&
                WaypointValidator.isValidLongitude(pt.longitude) &&
                pt.accuracyMeters.isFinite() &&
                pt.accuracyMeters >= 0f &&
                pt.timestampMillis >= 0L
        }
    }
}

/**
 * Pure-Kotlin RFC-8259 JSON codec for [BacktrackPath] lists so persistence works in JVM tests
 * with zero Android org.json stubs. Field names are preserved unchanged for backward compatibility.
 */
internal object BacktrackJsonCodec {

    fun encode(paths: List<BacktrackPath>): String = buildString {
        append('[')
        paths.forEachIndexed { pathIndex, path ->
            if (pathIndex > 0) append(',')
            append('{')
            append("\"id\":"); appendJsonString(path.id)
            append(",\"name\":"); appendJsonString(path.name)
            append(",\"createdAtMillis\":"); append(path.createdAtMillis)
            append(",\"durationMillis\":"); append(path.durationMillis)
            append(",\"distanceMeters\":"); append(path.distanceMeters)
            append(",\"points\":[")
            path.points.forEachIndexed { ptIndex, pt ->
                if (ptIndex > 0) append(',')
                append('{')
                append("\"lat\":"); append(pt.latitude)
                append(",\"lon\":"); append(pt.longitude)
                append(",\"acc\":"); append(pt.accuracyMeters)
                append(",\"ts\":"); append(pt.timestampMillis)
                append('}')
            }
            append("]}")
        }
        append(']')
    }

    fun decode(json: String): List<BacktrackPath> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parser = BacktrackJsonParser(trimmed)
        val root = parser.parseValue()
        parser.skipWhitespace()
        require(parser.isAtEnd()) { "Trailing characters in backtrack JSON" }
        val array = root as? List<*> ?: throw IllegalArgumentException("Expected JSON array")
        return array.take(BacktrackPathValidator.MAX_SAVED_PATHS).map { element ->
            val obj = element as? Map<*, *> ?: throw IllegalArgumentException("Expected path object")
            val id = (obj["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("Missing path id")
            val name = BacktrackPathValidator.sanitizeName(
                (obj["name"] as? String) ?: throw IllegalArgumentException("Missing path name")
            ).ifEmpty { "Trail" }
            val createdAtMillis = (obj["createdAtMillis"] as? Number)?.toLong() ?: 0L
            val durationMillis = (obj["durationMillis"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            val distanceMeters = (obj["distanceMeters"] as? Number)?.toDouble()
                ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val rawPoints = obj["points"] as? List<*> ?: throw IllegalArgumentException("Missing points array")
            val points = rawPoints.take(BacktrackPathValidator.MAX_POINTS_PER_PATH).map { ptEl ->
                val ptObj = ptEl as? Map<*, *> ?: throw IllegalArgumentException("Expected point object")
                val lat = (ptObj["lat"] as? Number)?.toDouble()
                    ?: throw IllegalArgumentException("Missing lat")
                val lon = (ptObj["lon"] as? Number)?.toDouble()
                    ?: throw IllegalArgumentException("Missing lon")
                val acc = (ptObj["acc"] as? Number)?.toFloat() ?: 0f
                val ts = (ptObj["ts"] as? Number)?.toLong() ?: 0L
                require(WaypointValidator.isValidLatitude(lat) && WaypointValidator.isValidLongitude(lon)) {
                    "Backtrack point out of bounds"
                }
                BacktrackPoint(
                    latitude = lat,
                    longitude = lon,
                    accuracyMeters = acc.coerceAtLeast(0f),
                    timestampMillis = ts.coerceAtLeast(0L),
                )
            }
            require(points.isNotEmpty()) { "Empty trail points" }
            BacktrackPath(
                id = id,
                name = name,
                createdAtMillis = createdAtMillis,
                durationMillis = durationMillis,
                distanceMeters = distanceMeters,
                points = points,
            )
        }
    }

    private fun StringBuilder.appendJsonString(value: String) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format("\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    private class BacktrackJsonParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = input[pos]) {
                '[' -> parseArray()
                '{' -> parseObject()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at $pos")
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val items = mutableListOf<Any?>()
            skipWhitespace()
            if (peek(']')) {
                pos++
                return items
            }
            while (true) {
                items.add(parseValue())
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek(']') -> {
                        pos++
                        return items
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek('}')) {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when {
                    peek(',') -> pos++
                    peek('}') -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Bad unicode escape")
                                val code = input.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek('-')) pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
            var isFloating = false
            if (pos < input.length && input[pos] == '.') {
                isFloating = true
                pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloating = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val token = input.substring(start, pos)
            return if (isFloating) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun <T> parseLiteral(literal: String, result: T): T {
            if (!input.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected $literal at $pos")
            }
            pos += literal.length
            return result
        }

        private fun expect(expected: Char) {
            skipWhitespace()
            if (pos >= input.length || input[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos++
        }

        private fun peek(expected: Char): Boolean = pos < input.length && input[pos] == expected
    }
}
