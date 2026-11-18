package com.example.data

import android.content.Context
import com.example.utils.BacktrackPoint
import com.example.utils.BacktrackRecorder
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Saved encrypted breadcrumb trail. Never log path names or coordinates.
 */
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
 * with zero Android org.json stubs.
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

interface BacktrackRepository {
    val pathsState: StateFlow<BacktrackLoadState>

    suspend fun savePath(
        name: String,
        createdAtMillis: Long,
        durationMillis: Long,
        distanceMeters: Double,
        points: List<BacktrackPoint>,
        replaceOldestIfFull: Boolean = false,
    ): SaveBacktrackPathResult

    suspend fun deletePath(id: String)

    suspend fun deleteAllPaths()
}

/**
 * AES-256-GCM encrypted offline trail repository backed by AndroidKeyStore.
 * Stores up to [BacktrackPathValidator.MAX_SAVED_PATHS] (5) paths in `backtrack_paths.enc`
 * inside [filesDir] using atomic temp-file writes and zero plaintext logging.
 */
class EncryptedFileBacktrackRepository(
    private val filesDir: File,
    private val keyProvider: SecretKeyProvider = AndroidKeystoreKeyProvider(BACKTRACK_KEYSTORE_ALIAS),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : BacktrackRepository {

    private val crypto = AesGcmCryptoHelper(keyProvider)
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val storageFile: File get() = File(filesDir, FILE_NAME)
    private val tempFile: File get() = File(filesDir, TEMP_FILE_NAME)

    private val _pathsState = MutableStateFlow<BacktrackLoadState>(BacktrackLoadState.Loading)
    override val pathsState: StateFlow<BacktrackLoadState> = _pathsState.asStateFlow()

    init {
        scope.launch { reloadFromDisk() }
    }

    suspend fun reloadFromDisk() {
        withContext(ioDispatcher) {
            mutex.withLock {
                _pathsState.value = readFromDiskLocked()
            }
        }
    }

    override suspend fun savePath(
        name: String,
        createdAtMillis: Long,
        durationMillis: Long,
        distanceMeters: Double,
        points: List<BacktrackPoint>,
        replaceOldestIfFull: Boolean,
    ): SaveBacktrackPathResult {
        val sanitizedName = BacktrackPathValidator.sanitizeName(name).ifEmpty { "Trail" }
        val boundedPoints = points.take(BacktrackPathValidator.MAX_POINTS_PER_PATH)
        if (!BacktrackPathValidator.areValidPoints(boundedPoints) ||
            !distanceMeters.isFinite() || distanceMeters < 0.0 ||
            durationMillis < 0L
        ) {
            return SaveBacktrackPathResult.InvalidInput
        }

        return withContext(ioDispatcher) {
            mutex.withLock {
                val existing = currentPathsOrThrowLocked()
                val sortedExisting = existing.sortedByDescending { it.createdAtMillis }
                val baseList = if (sortedExisting.size >= BacktrackPathValidator.MAX_SAVED_PATHS) {
                    val oldest = sortedExisting.minByOrNull { it.createdAtMillis }!!
                    if (!replaceOldestIfFull) {
                        return@withLock SaveBacktrackPathResult.StorageFull(oldest)
                    }
                    sortedExisting.filterNot { it.id == oldest.id }
                } else {
                    sortedExisting
                }

                val newPath = BacktrackPath(
                    id = idGenerator(),
                    name = sanitizedName,
                    createdAtMillis = createdAtMillis,
                    durationMillis = durationMillis,
                    distanceMeters = distanceMeters,
                    points = boundedPoints,
                )
                val updated = listOf(newPath) + baseList
                writeToDiskLocked(updated)
                _pathsState.value = BacktrackLoadState.Ready(updated)
                SaveBacktrackPathResult.Success(newPath)
            }
        }
    }

    override suspend fun deletePath(id: String) {
        withContext(ioDispatcher) {
            mutex.withLock {
                val existing = currentPathsOrEmptyLocked()
                val updated = existing.filterNot { it.id == id }
                if (updated.size != existing.size) {
                    if (updated.isEmpty()) {
                        deleteEncryptedFilesLocked()
                    } else {
                        writeToDiskLocked(updated)
                    }
                    _pathsState.value = BacktrackLoadState.Ready(updated)
                }
            }
        }
    }

    override suspend fun deleteAllPaths() {
        withContext(ioDispatcher) {
            mutex.withLock {
                deleteEncryptedFilesLocked()
                keyProvider.resetKey()
                _pathsState.value = BacktrackLoadState.Ready(emptyList())
            }
        }
    }

    private fun readFromDiskLocked(): BacktrackLoadState {
        return try {
            val file = storageFile
            if (!file.exists() || file.length() == 0L) {
                BacktrackLoadState.Ready(emptyList())
            } else {
                val encrypted = file.readBytes()
                val decrypted = crypto.decrypt(encrypted)
                val json = String(decrypted, StandardCharsets.UTF_8)
                val decoded = BacktrackJsonCodec.decode(json).sortedByDescending { it.createdAtMillis }
                BacktrackLoadState.Ready(decoded)
            }
        } catch (_: WaypointDecryptionException) {
            BacktrackLoadState.DecryptionFailed
        } catch (_: Exception) {
            BacktrackLoadState.DecryptionFailed
        }
    }

    private fun currentPathsOrThrowLocked(): List<BacktrackPath> {
        return when (val current = _pathsState.value) {
            is BacktrackLoadState.Ready -> current.paths
            is BacktrackLoadState.Loading -> when (val loaded = readFromDiskLocked()) {
                is BacktrackLoadState.Ready -> loaded.paths
                is BacktrackLoadState.DecryptionFailed -> emptyList()
                is BacktrackLoadState.Loading -> emptyList()
            }
            is BacktrackLoadState.DecryptionFailed -> emptyList()
        }
    }

    private fun currentPathsOrEmptyLocked(): List<BacktrackPath> {
        return when (val current = _pathsState.value) {
            is BacktrackLoadState.Ready -> current.paths
            is BacktrackLoadState.Loading -> when (val loaded = readFromDiskLocked()) {
                is BacktrackLoadState.Ready -> loaded.paths
                else -> emptyList()
            }
            is BacktrackLoadState.DecryptionFailed -> emptyList()
        }
    }

    private fun writeToDiskLocked(paths: List<BacktrackPath>) {
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        val jsonBytes = BacktrackJsonCodec.encode(paths).toByteArray(StandardCharsets.UTF_8)
        val encryptedBytes = crypto.encrypt(jsonBytes)

        val tmp = tempFile
        tmp.writeBytes(encryptedBytes)
        if (storageFile.exists() && !storageFile.delete()) {
            storageFile.writeBytes(encryptedBytes)
            tmp.delete()
            return
        }
        if (!tmp.renameTo(storageFile)) {
            storageFile.writeBytes(encryptedBytes)
            tmp.delete()
        }
    }

    private fun deleteEncryptedFilesLocked() {
        if (storageFile.exists()) storageFile.delete()
        if (tempFile.exists()) tempFile.delete()
    }

    companion object {
        private const val FILE_NAME = "backtrack_paths.enc"
        private const val TEMP_FILE_NAME = "backtrack_paths.enc.tmp"
        private const val BACKTRACK_KEYSTORE_ALIAS = "compass_backtrack_aes_gcm_v1"

        @Volatile
        private var instance: EncryptedFileBacktrackRepository? = null

        fun getInstance(context: Context): EncryptedFileBacktrackRepository {
            return instance ?: synchronized(this) {
                instance ?: EncryptedFileBacktrackRepository(
                    filesDir = context.applicationContext.filesDir,
                ).also { instance = it }
            }
        }
    }
}

/**
 * Deterministic in-memory implementation for ViewModel unit tests.
 */
class InMemoryBacktrackRepository(
    initialPaths: List<BacktrackPath> = emptyList(),
) : BacktrackRepository {

    private var nextId = 1
    private val _pathsState = MutableStateFlow<BacktrackLoadState>(
        BacktrackLoadState.Ready(initialPaths.sortedByDescending { it.createdAtMillis }),
    )
    override val pathsState: StateFlow<BacktrackLoadState> = _pathsState.asStateFlow()

    override suspend fun savePath(
        name: String,
        createdAtMillis: Long,
        durationMillis: Long,
        distanceMeters: Double,
        points: List<BacktrackPoint>,
        replaceOldestIfFull: Boolean,
    ): SaveBacktrackPathResult {
        val sanitizedName = BacktrackPathValidator.sanitizeName(name).ifEmpty { "Trail" }
        val boundedPoints = points.take(BacktrackPathValidator.MAX_POINTS_PER_PATH)
        if (!BacktrackPathValidator.areValidPoints(boundedPoints) ||
            !distanceMeters.isFinite() || distanceMeters < 0.0 ||
            durationMillis < 0L
        ) {
            return SaveBacktrackPathResult.InvalidInput
        }
        val existing = (_pathsState.value as? BacktrackLoadState.Ready)?.paths ?: emptyList()
        val sortedExisting = existing.sortedByDescending { it.createdAtMillis }
        val base = if (sortedExisting.size >= BacktrackPathValidator.MAX_SAVED_PATHS) {
            val oldest = sortedExisting.minByOrNull { it.createdAtMillis }!!
            if (!replaceOldestIfFull) {
                return SaveBacktrackPathResult.StorageFull(oldest)
            }
            sortedExisting.filterNot { it.id == oldest.id }
        } else {
            sortedExisting
        }
        val path = BacktrackPath(
            id = "bt-${nextId++}",
            name = sanitizedName,
            createdAtMillis = createdAtMillis,
            durationMillis = durationMillis,
            distanceMeters = distanceMeters,
            points = boundedPoints,
        )
        _pathsState.value = BacktrackLoadState.Ready(listOf(path) + base)
        return SaveBacktrackPathResult.Success(path)
    }

    override suspend fun deletePath(id: String) {
        val existing = (_pathsState.value as? BacktrackLoadState.Ready)?.paths ?: return
        _pathsState.value = BacktrackLoadState.Ready(existing.filterNot { it.id == id })
    }

    override suspend fun deleteAllPaths() {
        _pathsState.value = BacktrackLoadState.Ready(emptyList())
    }
}
