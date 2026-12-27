package com.compass.app.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.compass.app.utils.BirthdaySkyEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@Immutable
data class SavedBirthPerson(
    val id: String,
    val name: String,
    val year: Int,
    val month1Based: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val timeUnknown: Boolean,
    val placeLabel: String,
    val latitude: Double,
    val longitude: Double,
    val utcOffsetMinutes: Int,
    val notes: String = "",
    val createdAtMillis: Long,
)

sealed interface BirthdayPeopleLoadState {
    data object Loading : BirthdayPeopleLoadState
    data class Ready(val people: List<SavedBirthPerson>) : BirthdayPeopleLoadState
    data object DecryptionFailed : BirthdayPeopleLoadState
}

enum class SaveBirthPersonResult {
    SUCCESS,
    STORAGE_FULL,
    INVALID_INPUT,
}

interface BirthdaySkyRepository {
    val peopleState: Flow<BirthdayPeopleLoadState>

    suspend fun savePerson(person: SavedBirthPerson): SaveBirthPersonResult
    suspend fun deletePerson(id: String)
    suspend fun deleteAllPeople()
    suspend fun resetCorruptedStorage()

    companion object {
        const val MAX_PEOPLE = 20
        const val MAX_NAME_LENGTH = 60
        const val MAX_PLACE_LENGTH = 80
        const val MAX_NOTES_LENGTH = 200
    }
}

object SavedBirthPersonValidator {
    fun sanitizeName(raw: String): String =
        raw.replace(Regex("[\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(BirthdaySkyRepository.MAX_NAME_LENGTH)

    fun sanitizePlace(raw: String): String =
        raw.replace(Regex("[\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(BirthdaySkyRepository.MAX_PLACE_LENGTH)

    fun sanitizeNotes(raw: String): String =
        raw.replace("\r\n", "\n")
            .trim()
            .take(BirthdaySkyRepository.MAX_NOTES_LENGTH)

    fun isValid(person: SavedBirthPerson): Boolean {
        if (person.id.isBlank()) return false
        if (sanitizeName(person.name).isEmpty()) return false
        if (person.year !in BirthdaySkyEngine.MIN_YEAR..BirthdaySkyEngine.MAX_YEAR) return false
        if (person.month1Based !in 1..12) return false
        val maxDay = BirthdaySkyEngine.daysInMonth(person.year, person.month1Based)
        if (person.day !in 1..maxDay) return false
        if (person.hour !in 0..23) return false
        if (person.minute !in 0..59) return false
        if (!person.latitude.isFinite() || person.latitude !in -90.0..90.0) return false
        if (!person.longitude.isFinite() || person.longitude !in -180.0..180.0) return false
        if (person.utcOffsetMinutes !in BirthdaySkyEngine.MIN_UTC_OFFSET_MINUTES..BirthdaySkyEngine.MAX_UTC_OFFSET_MINUTES) {
            return false
        }
        return true
    }
}

/**
 * Pure-Kotlin JSON codec for [SavedBirthPerson] lists (zero Android org.json dependency).
 */
internal object BirthdayPeopleJsonCodec {
    fun encode(people: List<SavedBirthPerson>): String = buildString {
        append('[')
        people.forEachIndexed { idx, p ->
            if (idx > 0) append(',')
            append('{')
            append("\"id\":"); appendJsonString(p.id)
            append(",\"name\":"); appendJsonString(p.name)
            append(",\"y\":"); append(p.year)
            append(",\"mo\":"); append(p.month1Based)
            append(",\"d\":"); append(p.day)
            append(",\"h\":"); append(p.hour)
            append(",\"mi\":"); append(p.minute)
            append(",\"unk\":"); append(p.timeUnknown)
            append(",\"pl\":"); appendJsonString(p.placeLabel)
            append(",\"lat\":"); append(p.latitude)
            append(",\"lon\":"); append(p.longitude)
            append(",\"off\":"); append(p.utcOffsetMinutes)
            append(",\"notes\":"); appendJsonString(p.notes)
            append(",\"ts\":"); append(p.createdAtMillis)
            append('}')
        }
        append(']')
    }

    fun decode(json: String): List<SavedBirthPerson> {
        val parser = JsonParser(json)
        val root = parser.parseValue()
        parser.expectEnd()
        val list = root as? List<*> ?: throw IllegalArgumentException("Expected JSON array")
        return list.map { entry ->
            @Suppress("UNCHECKED_CAST")
            val obj = entry as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object")
            val id = (obj["id"] as? String)?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Missing id")
            val name = SavedBirthPersonValidator.sanitizeName((obj["name"] as? String) ?: "")
            require(name.isNotEmpty()) { "Blank name" }
            val y = (obj["y"] as? Number)?.toInt() ?: throw IllegalArgumentException("Missing y")
            val mo = (obj["mo"] as? Number)?.toInt() ?: throw IllegalArgumentException("Missing mo")
            val d = (obj["d"] as? Number)?.toInt() ?: throw IllegalArgumentException("Missing d")
            val h = (obj["h"] as? Number)?.toInt() ?: 12
            val mi = (obj["mi"] as? Number)?.toInt() ?: 0
            val unk = (obj["unk"] as? Boolean) ?: false
            val pl = SavedBirthPersonValidator.sanitizePlace((obj["pl"] as? String) ?: "")
            val lat = (obj["lat"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing lat")
            val lon = (obj["lon"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing lon")
            val off = (obj["off"] as? Number)?.toInt() ?: BirthdaySkyEngine.INDIA_UTC_OFFSET_MINUTES
            val notes = SavedBirthPersonValidator.sanitizeNotes((obj["notes"] as? String) ?: "")
            val ts = (obj["ts"] as? Number)?.toLong() ?: 0L
            val person = SavedBirthPerson(
                id = id,
                name = name,
                year = y,
                month1Based = mo,
                day = d,
                hour = h,
                minute = mi,
                timeUnknown = unk,
                placeLabel = pl,
                latitude = lat,
                longitude = lon,
                utcOffsetMinutes = off,
                notes = notes,
                createdAtMillis = ts,
            )
            require(SavedBirthPersonValidator.isValid(person)) { "Invalid birth entry" }
            person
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
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end")
            return when (input[pos]) {
                '[' -> parseArray()
                '{' -> parseObject()
                '"' -> parseString()
                'n' -> parseNull()
                't', 'f' -> parseBool()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected token")
            }
        }

        fun expectEnd() {
            skipWs()
            if (pos != input.length) throw IllegalArgumentException("Trailing content")
        }

        private fun parseArray(): List<Any?> {
            pos++
            skipWs()
            val out = mutableListOf<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return out
            }
            while (true) {
                out.add(parseValue())
                skipWs()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return out
                    }
                    else -> throw IllegalArgumentException("Expected , or ]")
                }
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (pos >= input.length || input[pos] != '"') throw IllegalArgumentException("Expected key")
                val k = parseString()
                skipWs()
                if (pos >= input.length || input[pos] != ':') throw IllegalArgumentException("Expected :")
                pos++
                map[k] = parseValue()
                skipWs()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected , or }")
                }
            }
        }

        private fun parseString(): String {
            pos++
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
                                if (pos + 4 > input.length) throw IllegalArgumentException("Bad unicode")
                                sb.append(input.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Bad escape: $esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNull(): Any? {
            if (!input.startsWith("null", pos)) throw IllegalArgumentException("Bad null")
            pos += 4
            return null
        }

        private fun parseBool(): Boolean = when {
            input.startsWith("true", pos) -> {
                pos += 4
                true
            }
            input.startsWith("false", pos) -> {
                pos += 5
                false
            }
            else -> throw IllegalArgumentException("Bad bool")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val token = input.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}

/**
 * AES-256-GCM encrypted offline file storage for up to 20 saved birth skies.
 * Uses the app's existing [AesGcmCryptoHelper] and [AndroidKeystoreKeyProvider].
 * Never logs personal names, dates, or birth coordinates.
 */
class EncryptedFileBirthdaySkyRepository(
    private val storageFile: File,
    private val keyProvider: SecretKeyProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BirthdaySkyRepository {

    private val crypto = AesGcmCryptoHelper(keyProvider)
    private val mutex = Mutex()
    private val _peopleState = MutableStateFlow<BirthdayPeopleLoadState>(BirthdayPeopleLoadState.Loading)
    override val peopleState: Flow<BirthdayPeopleLoadState> = _peopleState.asStateFlow()

    @Volatile
    private var initialized = false

    private suspend fun ensureLoadedLocked(): MutableList<SavedBirthPerson>? {
        if (initialized) {
            return (_peopleState.value as? BirthdayPeopleLoadState.Ready)?.people?.toMutableList()
        }
        return withContext(ioDispatcher) {
            val loaded = readFromDisk()
            initialized = true
            _peopleState.value = loaded
            (loaded as? BirthdayPeopleLoadState.Ready)?.people?.toMutableList()
        }
    }

    suspend fun loadIfNeeded() {
        mutex.withLock { ensureLoadedLocked() }
    }

    override suspend fun savePerson(person: SavedBirthPerson): SaveBirthPersonResult = mutex.withLock {
        val sanitized = person.copy(
            id = person.id.ifBlank { UUID.randomUUID().toString() },
            name = SavedBirthPersonValidator.sanitizeName(person.name),
            placeLabel = SavedBirthPersonValidator.sanitizePlace(person.placeLabel),
            notes = SavedBirthPersonValidator.sanitizeNotes(person.notes),
            hour = if (person.timeUnknown) 12 else person.hour.coerceIn(0, 23),
            minute = if (person.timeUnknown) 0 else person.minute.coerceIn(0, 59),
        )
        if (!SavedBirthPersonValidator.isValid(sanitized)) return@withLock SaveBirthPersonResult.INVALID_INPUT

        val current = ensureLoadedLocked() ?: return@withLock SaveBirthPersonResult.INVALID_INPUT
        val existingIdx = current.indexOfFirst { it.id == sanitized.id }
        if (existingIdx >= 0) {
            current[existingIdx] = sanitized
        } else {
            if (current.size >= BirthdaySkyRepository.MAX_PEOPLE) {
                return@withLock SaveBirthPersonResult.STORAGE_FULL
            }
            current.add(0, sanitized)
        }
        val sorted = current.sortedByDescending { it.createdAtMillis }
        withContext(ioDispatcher) { writeToDisk(sorted) }
        _peopleState.value = BirthdayPeopleLoadState.Ready(sorted)
        SaveBirthPersonResult.SUCCESS
    }

    override suspend fun deletePerson(id: String) = mutex.withLock {
        val current = ensureLoadedLocked() ?: return@withLock
        val updated = current.filterNot { it.id == id }
        withContext(ioDispatcher) { writeToDisk(updated) }
        _peopleState.value = BirthdayPeopleLoadState.Ready(updated)
    }

    override suspend fun deleteAllPeople() = mutex.withLock {
        withContext(ioDispatcher) {
            if (storageFile.exists()) storageFile.delete()
            val temp = File(storageFile.parentFile, TEMP_FILE_NAME)
            if (temp.exists()) temp.delete()
        }
        initialized = true
        _peopleState.value = BirthdayPeopleLoadState.Ready(emptyList())
    }

    override suspend fun resetCorruptedStorage() = mutex.withLock {
        withContext(ioDispatcher) {
            if (storageFile.exists()) storageFile.delete()
            val temp = File(storageFile.parentFile, TEMP_FILE_NAME)
            if (temp.exists()) temp.delete()
            keyProvider.resetKey()
        }
        initialized = true
        _peopleState.value = BirthdayPeopleLoadState.Ready(emptyList())
    }

    private fun readFromDisk(): BirthdayPeopleLoadState {
        if (!storageFile.exists()) return BirthdayPeopleLoadState.Ready(emptyList())
        return try {
            val payload = storageFile.readBytes()
            if (payload.isEmpty()) return BirthdayPeopleLoadState.Ready(emptyList())
            val plaintext = crypto.decrypt(payload)
            val people = BirthdayPeopleJsonCodec.decode(plaintext.toString(Charsets.UTF_8))
                .take(BirthdaySkyRepository.MAX_PEOPLE)
                .sortedByDescending { it.createdAtMillis }
            BirthdayPeopleLoadState.Ready(people)
        } catch (_: Exception) {
            BirthdayPeopleLoadState.DecryptionFailed
        }
    }

    private fun writeToDisk(people: List<SavedBirthPerson>) {
        val jsonBytes = BirthdayPeopleJsonCodec.encode(people).toByteArray(Charsets.UTF_8)
        val encrypted = crypto.encrypt(jsonBytes)
        val parent = storageFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = File(parent, TEMP_FILE_NAME)
        FileOutputStream(tempFile).use { fos ->
            fos.write(encrypted)
            fos.fd.sync()
        }
        if (!tempFile.renameTo(storageFile)) {
            val backup = File(parent, "$FILE_NAME.bak")
            val hadExisting = storageFile.exists()
            if (hadExisting) {
                backup.delete()
                storageFile.renameTo(backup)
            }
            if (!tempFile.renameTo(storageFile)) {
                if (hadExisting && backup.exists() && !storageFile.exists()) {
                    backup.renameTo(storageFile)
                }
                tempFile.delete()
                throw IllegalStateException("Atomic rename failed for $FILE_NAME")
            }
            backup.delete()
        }
    }

    companion object {
        private const val FILE_NAME = "birthday_sky_people.enc"
        private const val TEMP_FILE_NAME = "birthday_sky_people.enc.tmp"
        private const val KEYSTORE_ALIAS = "compass_birthday_sky_aes_gcm_v1"

        @Volatile
        private var instance: EncryptedFileBirthdaySkyRepository? = null

        fun getInstance(context: Context): EncryptedFileBirthdaySkyRepository {
            return instance ?: synchronized(this) {
                instance ?: EncryptedFileBirthdaySkyRepository(
                    storageFile = File(context.applicationContext.filesDir, FILE_NAME),
                    keyProvider = AndroidKeystoreKeyProvider(KEYSTORE_ALIAS),
                ).also { instance = it }
            }
        }
    }
}

class InMemoryBirthdaySkyRepository(
    initialPeople: List<SavedBirthPerson> = emptyList(),
) : BirthdaySkyRepository {
    private val _peopleState = MutableStateFlow<BirthdayPeopleLoadState>(
        BirthdayPeopleLoadState.Ready(initialPeople),
    )
    override val peopleState: Flow<BirthdayPeopleLoadState> = _peopleState.asStateFlow()

    override suspend fun savePerson(person: SavedBirthPerson): SaveBirthPersonResult {
        val sanitized = person.copy(
            id = person.id.ifBlank { UUID.randomUUID().toString() },
            name = SavedBirthPersonValidator.sanitizeName(person.name),
            placeLabel = SavedBirthPersonValidator.sanitizePlace(person.placeLabel),
            notes = SavedBirthPersonValidator.sanitizeNotes(person.notes),
            hour = if (person.timeUnknown) 12 else person.hour.coerceIn(0, 23),
            minute = if (person.timeUnknown) 0 else person.minute.coerceIn(0, 59),
        )
        if (!SavedBirthPersonValidator.isValid(sanitized)) return SaveBirthPersonResult.INVALID_INPUT
        val current = (_peopleState.value as? BirthdayPeopleLoadState.Ready)?.people?.toMutableList()
            ?: mutableListOf()
        val idx = current.indexOfFirst { it.id == sanitized.id }
        if (idx >= 0) {
            current[idx] = sanitized
        } else {
            if (current.size >= BirthdaySkyRepository.MAX_PEOPLE) {
                return SaveBirthPersonResult.STORAGE_FULL
            }
            current.add(0, sanitized)
        }
        _peopleState.value = BirthdayPeopleLoadState.Ready(current.sortedByDescending { it.createdAtMillis })
        return SaveBirthPersonResult.SUCCESS
    }

    override suspend fun deletePerson(id: String) {
        val current = (_peopleState.value as? BirthdayPeopleLoadState.Ready)?.people ?: return
        _peopleState.value = BirthdayPeopleLoadState.Ready(current.filterNot { it.id == id })
    }

    override suspend fun deleteAllPeople() {
        _peopleState.value = BirthdayPeopleLoadState.Ready(emptyList())
    }

    override suspend fun resetCorruptedStorage() {
        _peopleState.value = BirthdayPeopleLoadState.Ready(emptyList())
    }
}
