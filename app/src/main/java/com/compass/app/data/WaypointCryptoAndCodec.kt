package com.compass.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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

    override fun getOrCreateKey(): SecretKey = synchronized(KEYSTORE_LOCK) {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                val entry = keyStore.getKey(alias, null)
                if (entry is SecretKey) {
                    return@synchronized entry
                }
                throw WaypointDecryptionException("Unexpected key type in AndroidKeyStore")
            }
            return@synchronized generateNewKey()
        } catch (e: WaypointDecryptionException) {
            throw e
        } catch (e: Exception) {
            throw WaypointDecryptionException("Failed to access keystore key", e)
        }
    }

    override fun resetKey() = synchronized(KEYSTORE_LOCK) {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
            generateNewKey()
            Unit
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
        private val KEYSTORE_LOCK = Any()
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEYSTORE_ALIAS = "compass_waypoints_aes_gcm_v1"
    }
}

/**
 * Pure AES-256-GCM authenticated encryption helper.
 *
 * Binary envelope format (preserved unchanged for backward compatibility):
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
