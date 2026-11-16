package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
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
 * Offline saved location (waypoint). Never logged to avoid leaking user coordinates or labels.
 */
data class Waypoint(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val note: String,
    val createdAt: Long,
)

sealed interface WaypointsLoadState {
    data object Loading : WaypointsLoadState
    data class Ready(val waypoints: List<Waypoint>) : WaypointsLoadState
    data object DecryptionFailed : WaypointsLoadState
}

/**
 * Pure network-free validation & sanitization for waypoint inputs and persisted entries.
 * Ensures names <= 40 chars, notes <= 200 chars, and coordinates are finite & within valid bounds.
 */
object WaypointValidator {
    const val MAX_NAME_LENGTH = 40
    const val MAX_NOTE_LENGTH = 200
    const val MIN_LATITUDE = -90.0
    const val MAX_LATITUDE = 90.0
    const val MIN_LONGITUDE = -180.0
    const val MAX_LONGITUDE = 180.0

    fun isValidLatitude(latitude: Double): Boolean =
        latitude.isFinite() && latitude in MIN_LATITUDE..MAX_LATITUDE

    fun isValidLongitude(longitude: Double): Boolean =
        longitude.isFinite() && longitude in MIN_LONGITUDE..MAX_LONGITUDE

    fun isValidAltitude(altitude: Double?): Boolean =
        altitude == null || altitude.isFinite()

    fun isValidCoordinates(latitude: Double, longitude: Double, altitude: Double?): Boolean =
        isValidLatitude(latitude) && isValidLongitude(longitude) && isValidAltitude(altitude)

    fun validateCoordinates(latitude: Double, longitude: Double, altitude: Double?) {
        require(isValidLatitude(latitude)) { "Latitude out of bounds" }
        require(isValidLongitude(longitude)) { "Longitude out of bounds" }
        require(isValidAltitude(altitude)) { "Altitude must be finite" }
    }

    fun sanitizeName(raw: String): String =
        raw.trim().take(MAX_NAME_LENGTH)

    fun sanitizeNote(raw: String): String =
        raw.trim().take(MAX_NOTE_LENGTH)
}

class WaypointDecryptionException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
    fun resetKey()
}

/**
 * Provides a hardware/keystore-backed AES-256-GCM SecretKey stored inside AndroidKeyStore.
 * The raw key material never leaves the keystore and is never hardcoded in app assets or code.
 */
class AndroidKeystoreKeyProvider(
    private val alias: String = DEFAULT_KEYSTORE_ALIAS,
) : SecretKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                val entry = keyStore.getKey(alias, null)
                if (entry is SecretKey) {
                    return entry
                }
                throw WaypointDecryptionException("Unexpected key type in AndroidKeyStore")
            }
            return generateNewKey()
        } catch (e: WaypointDecryptionException) {
            throw e
        } catch (e: Exception) {
            throw WaypointDecryptionException("Failed to access keystore key", e)
        }
    }

    override fun resetKey() {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
            generateNewKey()
        } catch (_: Exception) {
            // Key regeneration will be retried on next getOrCreateKey() call if needed
        }
    }

    private fun generateNewKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            // Enforce a fresh hardware/system-generated random IV on every encryption operation
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEYSTORE_ALIAS = "compass_waypoints_aes_gcm_v1"
    }
}

/**
 * Pure AES-256-GCM authenticated encryption helper.
 *
 * Binary envelope format:
 * - byte[0]: format version (1)
 * - byte[1]: IV length in bytes (typically 12 for GCM)
 * - byte[2 .. 2+ivLen): unique per-write random IV read from Cipher.iv
 * - byte[2+ivLen .. end): AES-GCM ciphertext + 128-bit authentication tag
 */
class AesGcmCryptoHelper(
    private val keyProvider: SecretKeyProvider,
) {

    fun encrypt(plaintext: ByteArray): ByteArray {
        return try {
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            // Let the JCE/Keystore provider generate a unique random IV on each write
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv ?: throw WaypointDecryptionException("Missing cipher IV")
            require(iv.size in MIN_IV_LENGTH..MAX_IV_LENGTH) { "Invalid IV length" }
            val ciphertext = cipher.doFinal(plaintext)

            ByteArray(2 + iv.size + ciphertext.size).also { out ->
                out[0] = FORMAT_VERSION
                out[1] = iv.size.toByte()
                iv.copyInto(out, destinationOffset = 2)
                ciphertext.copyInto(out, destinationOffset = 2 + iv.size)
            }
        } catch (e: WaypointDecryptionException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw WaypointDecryptionException("Encryption failed", e)
        } catch (e: IllegalArgumentException) {
            throw WaypointDecryptionException("Invalid encryption state", e)
        }
    }

    fun decrypt(payload: ByteArray): ByteArray {
        if (payload.size < 2 + MIN_IV_LENGTH + GCM_TAG_BYTES) {
            throw WaypointDecryptionException("Encrypted payload too short")
        }
        val version = payload[0]
        if (version != FORMAT_VERSION) {
            throw WaypointDecryptionException("Unsupported payload version")
        }
        val ivLen = payload[1].toInt() and 0xFF
        if (ivLen !in MIN_IV_LENGTH..MAX_IV_LENGTH || payload.size <= 2 + ivLen + GCM_TAG_BYTES) {
            throw WaypointDecryptionException("Malformed IV header")
        }

        val iv = payload.copyOfRange(2, 2 + ivLen)
        val ciphertext = payload.copyOfRange(2 + ivLen, payload.size)

        return try {
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (e: WaypointDecryptionException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw WaypointDecryptionException("Decryption or authentication failed", e)
        } catch (e: IllegalArgumentException) {
            throw WaypointDecryptionException("Malformed cipher parameters", e)
        }
    }

    companion object {
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 1
        private const val MIN_IV_LENGTH = 12
        private const val MAX_IV_LENGTH = 16
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    }
}

/**
 * Pure-Kotlin RFC-8259 JSON codec for Waypoint lists so repository serialization works cleanly
 * in pure JVM tests without relying on Android's stubbed org.json classes.
 */
internal object WaypointJsonCodec {

    fun encode(waypoints: List<Waypoint>): String = buildString {
        append('[')
        waypoints.forEachIndexed { index, wp ->
            if (index > 0) append(',')
            append('{')
            append("\"id\":"); appendJsonString(wp.id)
            append(",\"name\":"); appendJsonString(wp.name)
            append(",\"latitude\":"); append(wp.latitude)
            append(",\"longitude\":"); append(wp.longitude)
            append(",\"altitude\":"); append(wp.altitude?.toString() ?: "null")
            append(",\"note\":"); appendJsonString(wp.note)
            append(",\"createdAt\":"); append(wp.createdAt)
            append('}')
        }
        append(']')
    }

    fun decode(json: String): List<Waypoint> {
        val parser = JsonParser(json)
        val root = parser.parseValue()
        parser.expectEnd()
        val array = root as? List<*> ?: throw IllegalArgumentException("Expected JSON array")
        return array.map { item ->
            @Suppress("UNCHECKED_CAST")
            val obj = item as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object")
            val id = (obj["id"] as? String) ?: throw IllegalArgumentException("Missing id")
            require(id.isNotBlank()) { "Blank id" }
            val rawName = (obj["name"] as? String) ?: throw IllegalArgumentException("Missing name")
            val name = WaypointValidator.sanitizeName(rawName)
            require(name.isNotEmpty()) { "Blank name" }
            val lat = (obj["latitude"] as? Number)?.toDouble()
                ?: throw IllegalArgumentException("Missing latitude")
            val lon = (obj["longitude"] as? Number)?.toDouble()
                ?: throw IllegalArgumentException("Missing longitude")
            val alt = (obj["altitude"] as? Number)?.toDouble()
            WaypointValidator.validateCoordinates(lat, lon, alt)
            val note = WaypointValidator.sanitizeNote((obj["note"] as? String) ?: "")
            val createdAt = (obj["createdAt"] as? Number)?.toLong()
                ?: throw IllegalArgumentException("Missing createdAt")
            Waypoint(
                id = id,
                name = name,
                latitude = lat,
                longitude = lon,
                altitude = alt,
                note = note,
                createdAt = createdAt,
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
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (input[pos]) {
                '[' -> parseArray()
                '{' -> parseObject()
                '"' -> parseString()
                'n' -> parseNull()
                't', 'f' -> parseBoolean()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected token in JSON")
            }
        }

        fun expectEnd() {
            skipWhitespace()
            if (pos != input.length) throw IllegalArgumentException("Trailing characters in JSON")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= input.length || input[pos] != '"') {
                    throw IllegalArgumentException("Expected string key")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':'")
                }
                pos++
                map[key] = parseValue()
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}'")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening '"'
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
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape sequence: $esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNull(): Any? {
            if (!input.startsWith("null", pos)) throw IllegalArgumentException("Invalid literal")
            pos += 4
            return null
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean")
            }
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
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
            return if (isFloating) token.toDouble() else token.toLong()
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}

interface WaypointRepository {
    val waypointsState: StateFlow<WaypointsLoadState>
    suspend fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ): Waypoint

    suspend fun renameWaypoint(id: String, newName: String)
    suspend fun deleteWaypoint(id: String)
    suspend fun resetSavedPlaces()
}

/**
 * Offline encrypted waypoint store backed by an AES-256-GCM encrypted file in [filesDir].
 * Uses atomic temp-file replacement so writes never leave truncated/corrupted files, and handles
 * decryption failures safely without crashing. Never logs coordinates or waypoint names.
 */
class EncryptedFileWaypointRepository(
    filesDir: File,
    private val keyProvider: SecretKeyProvider = AndroidKeystoreKeyProvider(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : WaypointRepository {

    private val storageFile = File(filesDir, STORAGE_FILE_NAME)
    private val tempFile = File(filesDir, TEMP_FILE_NAME)
    private val crypto = AesGcmCryptoHelper(keyProvider)
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _waypointsState = MutableStateFlow<WaypointsLoadState>(WaypointsLoadState.Loading)
    override val waypointsState: StateFlow<WaypointsLoadState> = _waypointsState.asStateFlow()

    init {
        scope.launch {
            reloadFromDisk()
        }
    }

    suspend fun reloadFromDisk() {
        withContext(ioDispatcher) {
            mutex.withLock {
                _waypointsState.value = readStateLocked()
            }
        }
    }

    override suspend fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ): Waypoint = withContext(ioDispatcher) {
        WaypointValidator.validateCoordinates(latitude, longitude, altitude)
        val sanitizedName = WaypointValidator.sanitizeName(name)
        require(sanitizedName.isNotEmpty()) { "Waypoint name must not be blank" }
        val waypoint = Waypoint(
            id = idGenerator(),
            name = sanitizedName,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            note = WaypointValidator.sanitizeNote(note),
            createdAt = clock(),
        )
        mutex.withLock {
            val current = ensureReadyLocked()
            val updated = listOf(waypoint) + current
            writeWaypointsLocked(updated)
            _waypointsState.value = WaypointsLoadState.Ready(updated)
        }
        waypoint
    }

    override suspend fun renameWaypoint(id: String, newName: String) {
        withContext(ioDispatcher) {
            val sanitized = WaypointValidator.sanitizeName(newName)
            if (sanitized.isEmpty()) return@withContext
            mutex.withLock {
                val current = ensureReadyLocked()
                val updated = current.map { wp ->
                    if (wp.id == id) wp.copy(name = sanitized) else wp
                }
                writeWaypointsLocked(updated)
                _waypointsState.value = WaypointsLoadState.Ready(updated)
            }
        }
    }

    override suspend fun deleteWaypoint(id: String) {
        withContext(ioDispatcher) {
            mutex.withLock {
                val current = ensureReadyLocked()
                val updated = current.filterNot { it.id == id }
                writeWaypointsLocked(updated)
                _waypointsState.value = WaypointsLoadState.Ready(updated)
            }
        }
    }

    override suspend fun resetSavedPlaces() {
        withContext(ioDispatcher) {
            mutex.withLock {
                if (tempFile.exists()) tempFile.delete()
                if (storageFile.exists()) storageFile.delete()
                keyProvider.resetKey()
                _waypointsState.value = WaypointsLoadState.Ready(emptyList())
            }
        }
    }

    private fun ensureReadyLocked(): List<Waypoint> {
        val current = _waypointsState.value
        if (current is WaypointsLoadState.Ready) return current.waypoints
        return when (val loaded = readStateLocked()) {
            is WaypointsLoadState.Ready -> loaded.waypoints
            WaypointsLoadState.DecryptionFailed -> {
                _waypointsState.value = WaypointsLoadState.DecryptionFailed
                throw WaypointDecryptionException("Saved places cannot be decrypted until reset")
            }
            WaypointsLoadState.Loading -> emptyList()
        }
    }

    private fun readStateLocked(): WaypointsLoadState {
        if (!storageFile.exists()) {
            return WaypointsLoadState.Ready(emptyList())
        }
        return try {
            val payload = storageFile.readBytes()
            val plaintext = crypto.decrypt(payload)
            val json = String(plaintext, StandardCharsets.UTF_8)
            WaypointsLoadState.Ready(WaypointJsonCodec.decode(json))
        } catch (_: WaypointDecryptionException) {
            WaypointsLoadState.DecryptionFailed
        } catch (_: IllegalArgumentException) {
            WaypointsLoadState.DecryptionFailed
        } catch (_: Exception) {
            WaypointsLoadState.DecryptionFailed
        }
    }

    private fun writeWaypointsLocked(waypoints: List<Waypoint>) {
        storageFile.parentFile?.mkdirs()
        val jsonBytes = WaypointJsonCodec.encode(waypoints).toByteArray(StandardCharsets.UTF_8)
        val encrypted = crypto.encrypt(jsonBytes)
        tempFile.writeBytes(encrypted)
        if (storageFile.exists() && !storageFile.delete()) {
            throw IllegalStateException("Unable to replace encrypted waypoint file")
        }
        if (!tempFile.renameTo(storageFile)) {
            storageFile.writeBytes(encrypted)
            tempFile.delete()
        }
    }

    companion object {
        private const val STORAGE_FILE_NAME = "waypoints.enc"
        private const val TEMP_FILE_NAME = "waypoints.enc.tmp"

        @Volatile
        private var instance: EncryptedFileWaypointRepository? = null

        fun getInstance(context: Context): EncryptedFileWaypointRepository =
            instance ?: synchronized(this) {
                instance ?: EncryptedFileWaypointRepository(
                    filesDir = context.applicationContext.filesDir,
                ).also { instance = it }
            }
    }
}

class InMemoryWaypointRepository(
    initialWaypoints: List<Waypoint> = emptyList(),
) : WaypointRepository {

    private val _waypointsState = MutableStateFlow<WaypointsLoadState>(WaypointsLoadState.Ready(initialWaypoints))
    override val waypointsState: StateFlow<WaypointsLoadState> = _waypointsState.asStateFlow()

    override suspend fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ): Waypoint {
        WaypointValidator.validateCoordinates(latitude, longitude, altitude)
        val sanitizedName = WaypointValidator.sanitizeName(name)
        require(sanitizedName.isNotEmpty()) { "Waypoint name must not be blank" }
        val wp = Waypoint(
            id = UUID.randomUUID().toString(),
            name = sanitizedName,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            note = WaypointValidator.sanitizeNote(note),
            createdAt = System.currentTimeMillis(),
        )
        val existing = (_waypointsState.value as? WaypointsLoadState.Ready)?.waypoints ?: emptyList()
        _waypointsState.value = WaypointsLoadState.Ready(listOf(wp) + existing)
        return wp
    }

    override suspend fun renameWaypoint(id: String, newName: String) {
        val sanitized = WaypointValidator.sanitizeName(newName)
        if (sanitized.isEmpty()) return
        val existing = (_waypointsState.value as? WaypointsLoadState.Ready)?.waypoints ?: return
        _waypointsState.value = WaypointsLoadState.Ready(
            existing.map { if (it.id == id) it.copy(name = sanitized) else it },
        )
    }

    override suspend fun deleteWaypoint(id: String) {
        val existing = (_waypointsState.value as? WaypointsLoadState.Ready)?.waypoints ?: return
        _waypointsState.value = WaypointsLoadState.Ready(existing.filterNot { it.id == id })
    }

    override suspend fun resetSavedPlaces() {
        _waypointsState.value = WaypointsLoadState.Ready(emptyList())
    }
}
