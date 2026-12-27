package com.compass.app.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.compass.app.utils.PlannerBodyChoice
import com.compass.app.utils.PlannerTargetSpec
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
data class AlignmentPlan(
    val id: String,
    val name: String,
    val observerLat: Double,
    val observerLon: Double,
    val observerElevationMeters: Double = 0.0,
    val observerHeightMeters: Double = 1.6,
    val targetName: String,
    val targetLat: Double? = null,
    val targetLon: Double? = null,
    val targetAzimuthDeg: Double,
    val targetTopElevationDeg: Double,
    val targetBaseElevationDeg: Double = 0.0,
    val targetAngularWidthDeg: Double = 1.0,
    val targetHeightMeters: Double = 50.0,
    val targetWidthMeters: Double = 20.0,
    val targetDistanceMeters: Double? = null,
    val bodyChoice: PlannerBodyChoice = PlannerBodyChoice.BOTH,
    val notes: String = "",
    val createdAtMillis: Long,
) {
    fun toTargetSpec(): PlannerTargetSpec = PlannerTargetSpec(
        name = targetName,
        azimuthDeg = targetAzimuthDeg,
        topElevationDeg = targetTopElevationDeg,
        baseElevationDeg = targetBaseElevationDeg,
        angularWidthDeg = targetAngularWidthDeg,
        distanceMeters = targetDistanceMeters,
        targetLat = targetLat,
        targetLon = targetLon,
        targetTopHeightMeters = targetHeightMeters,
        targetBaseHeightMeters = 0.0,
        targetWidthMeters = targetWidthMeters,
    )
}

sealed interface PlannerLoadState {
    data object Loading : PlannerLoadState
    data class Ready(val plans: List<AlignmentPlan>) : PlannerLoadState
    data object DecryptionFailed : PlannerLoadState
}

enum class SavePlanResult {
    SUCCESS,
    STORAGE_FULL,
    INVALID_INPUT,
}

interface PlannerRepository {
    val plansState: Flow<PlannerLoadState>

    suspend fun savePlan(plan: AlignmentPlan): SavePlanResult
    suspend fun deletePlan(id: String)
    suspend fun deleteAllPlans()
    suspend fun resetCorruptedStorage()

    companion object {
        const val MAX_PLANS = 20
        const val MAX_NAME_LENGTH = 60
        const val MAX_NOTES_LENGTH = 240
    }
}

object PlannerPlanValidator {
    fun sanitizeName(raw: String): String =
        raw.replace(Regex("[\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(PlannerRepository.MAX_NAME_LENGTH)

    fun sanitizeNotes(raw: String): String =
        raw.replace("\r\n", "\n")
            .trim()
            .take(PlannerRepository.MAX_NOTES_LENGTH)

    fun isValid(plan: AlignmentPlan): Boolean {
        if (plan.id.isBlank()) return false
        if (sanitizeName(plan.name).isEmpty()) return false
        if (!plan.observerLat.isFinite() || plan.observerLat !in -90.0..90.0) return false
        if (!plan.observerLon.isFinite() || plan.observerLon !in -180.0..180.0) return false
        if (!plan.observerElevationMeters.isFinite() || !plan.observerHeightMeters.isFinite()) return false
        if (!plan.targetAzimuthDeg.isFinite() || !plan.targetTopElevationDeg.isFinite()) return false
        if (!plan.targetBaseElevationDeg.isFinite() || !plan.targetAngularWidthDeg.isFinite()) return false
        if (!plan.targetHeightMeters.isFinite() || !plan.targetWidthMeters.isFinite()) return false
        if (plan.targetDistanceMeters != null && !plan.targetDistanceMeters.isFinite()) return false
        if (plan.targetLat != null && (!plan.targetLat.isFinite() || plan.targetLat !in -90.0..90.0)) return false
        if (plan.targetLon != null && (!plan.targetLon.isFinite() || plan.targetLon !in -180.0..180.0)) return false
        return true
    }
}

/**
 * Pure-Kotlin JSON codec for [AlignmentPlan] lists (zero Android org.json dependency).
 */
internal object PlannerJsonCodec {
    fun encode(plans: List<AlignmentPlan>): String = buildString {
        append('[')
        plans.forEachIndexed { idx, p ->
            if (idx > 0) append(',')
            append('{')
            append("\"id\":"); appendJsonString(p.id)
            append(",\"name\":"); appendJsonString(p.name)
            append(",\"obsLat\":"); append(p.observerLat)
            append(",\"obsLon\":"); append(p.observerLon)
            append(",\"obsElev\":"); append(p.observerElevationMeters)
            append(",\"obsH\":"); append(p.observerHeightMeters)
            append(",\"tName\":"); appendJsonString(p.targetName)
            append(",\"tLat\":"); append(p.targetLat?.toString() ?: "null")
            append(",\"tLon\":"); append(p.targetLon?.toString() ?: "null")
            append(",\"tAz\":"); append(p.targetAzimuthDeg)
            append(",\"tTopEl\":"); append(p.targetTopElevationDeg)
            append(",\"tBaseEl\":"); append(p.targetBaseElevationDeg)
            append(",\"tAngW\":"); append(p.targetAngularWidthDeg)
            append(",\"tH\":"); append(p.targetHeightMeters)
            append(",\"tW\":"); append(p.targetWidthMeters)
            append(",\"tDist\":"); append(p.targetDistanceMeters?.toString() ?: "null")
            append(",\"body\":"); appendJsonString(p.bodyChoice.name)
            append(",\"notes\":"); appendJsonString(p.notes)
            append(",\"ts\":"); append(p.createdAtMillis)
            append('}')
        }
        append(']')
    }

    fun decode(json: String): List<AlignmentPlan> {
        val parser = SimpleJsonParser(json)
        val root = parser.parseValue()
        parser.expectEnd()
        val list = root as? List<*> ?: throw IllegalArgumentException("Expected JSON array")
        return list.map { entry ->
            @Suppress("UNCHECKED_CAST")
            val obj = entry as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object")
            val id = (obj["id"] as? String)?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Missing id")
            val name = PlannerPlanValidator.sanitizeName((obj["name"] as? String) ?: "")
            require(name.isNotEmpty()) { "Blank name" }
            val obsLat = (obj["obsLat"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing obsLat")
            val obsLon = (obj["obsLon"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing obsLon")
            val obsElev = (obj["obsElev"] as? Number)?.toDouble() ?: 0.0
            val obsH = (obj["obsH"] as? Number)?.toDouble() ?: 1.6
            val tName = PlannerPlanValidator.sanitizeName((obj["tName"] as? String) ?: name)
            val tLat = (obj["tLat"] as? Number)?.toDouble()
            val tLon = (obj["tLon"] as? Number)?.toDouble()
            val tAz = (obj["tAz"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing tAz")
            val tTopEl = (obj["tTopEl"] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing tTopEl")
            val tBaseEl = (obj["tBaseEl"] as? Number)?.toDouble() ?: 0.0
            val tAngW = (obj["tAngW"] as? Number)?.toDouble() ?: 1.0
            val tH = (obj["tH"] as? Number)?.toDouble() ?: 50.0
            val tW = (obj["tW"] as? Number)?.toDouble() ?: 20.0
            val tDist = (obj["tDist"] as? Number)?.toDouble()
            val bodyRaw = obj["body"] as? String
            val body = runCatching {
                if (bodyRaw != null) PlannerBodyChoice.valueOf(bodyRaw) else PlannerBodyChoice.BOTH
            }.getOrDefault(PlannerBodyChoice.BOTH)
            val notes = PlannerPlanValidator.sanitizeNotes((obj["notes"] as? String) ?: "")
            val ts = (obj["ts"] as? Number)?.toLong() ?: 0L
            val plan = AlignmentPlan(
                id = id,
                name = name,
                observerLat = obsLat,
                observerLon = obsLon,
                observerElevationMeters = obsElev,
                observerHeightMeters = obsH,
                targetName = tName,
                targetLat = tLat,
                targetLon = tLon,
                targetAzimuthDeg = tAz,
                targetTopElevationDeg = tTopEl,
                targetBaseElevationDeg = tBaseEl,
                targetAngularWidthDeg = tAngW,
                targetHeightMeters = tH,
                targetWidthMeters = tW,
                targetDistanceMeters = tDist,
                bodyChoice = body,
                notes = notes,
                createdAtMillis = ts,
            )
            require(PlannerPlanValidator.isValid(plan)) { "Invalid plan entry" }
            plan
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

    private class SimpleJsonParser(private val input: String) {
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
 * AES-256-GCM encrypted offline file storage for up to 20 alignment plans.
 * Never logs coordinates or plan names.
 */
class EncryptedFilePlannerRepository(
    private val storageFile: File,
    private val keyProvider: SecretKeyProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlannerRepository {

    private val crypto = AesGcmCryptoHelper(keyProvider)
    private val mutex = Mutex()
    private val _plansState = MutableStateFlow<PlannerLoadState>(PlannerLoadState.Loading)
    override val plansState: Flow<PlannerLoadState> = _plansState.asStateFlow()

    @Volatile
    private var initialized = false

    private suspend fun ensureLoadedLocked(): MutableList<AlignmentPlan>? {
        if (initialized) {
            return (_plansState.value as? PlannerLoadState.Ready)?.plans?.toMutableList()
        }
        return withContext(ioDispatcher) {
            val loaded = readFromDisk()
            initialized = true
            _plansState.value = loaded
            (loaded as? PlannerLoadState.Ready)?.plans?.toMutableList()
        }
    }

    suspend fun loadIfNeeded() {
        mutex.withLock { ensureLoadedLocked() }
    }

    override suspend fun savePlan(plan: AlignmentPlan): SavePlanResult = mutex.withLock {
        val sanitized = plan.copy(
            id = plan.id.ifBlank { UUID.randomUUID().toString() },
            name = PlannerPlanValidator.sanitizeName(plan.name),
            targetName = PlannerPlanValidator.sanitizeName(plan.targetName.ifBlank { plan.name }),
            notes = PlannerPlanValidator.sanitizeNotes(plan.notes),
        )
        if (!PlannerPlanValidator.isValid(sanitized)) return@withLock SavePlanResult.INVALID_INPUT

        val current = ensureLoadedLocked() ?: return@withLock SavePlanResult.INVALID_INPUT
        val existingIdx = current.indexOfFirst { it.id == sanitized.id }
        if (existingIdx >= 0) {
            current[existingIdx] = sanitized
        } else {
            if (current.size >= PlannerRepository.MAX_PLANS) {
                return@withLock SavePlanResult.STORAGE_FULL
            }
            current.add(0, sanitized)
        }
        val sorted = current.sortedByDescending { it.createdAtMillis }
        withContext(ioDispatcher) { writeToDisk(sorted) }
        _plansState.value = PlannerLoadState.Ready(sorted)
        SavePlanResult.SUCCESS
    }

    override suspend fun deletePlan(id: String) = mutex.withLock {
        val current = ensureLoadedLocked() ?: return@withLock
        val updated = current.filterNot { it.id == id }
        withContext(ioDispatcher) { writeToDisk(updated) }
        _plansState.value = PlannerLoadState.Ready(updated)
    }

    override suspend fun deleteAllPlans() = mutex.withLock {
        withContext(ioDispatcher) {
            if (storageFile.exists()) storageFile.delete()
            val temp = File(storageFile.parentFile, TEMP_FILE_NAME)
            if (temp.exists()) temp.delete()
        }
        initialized = true
        _plansState.value = PlannerLoadState.Ready(emptyList())
    }

    override suspend fun resetCorruptedStorage() = mutex.withLock {
        withContext(ioDispatcher) {
            if (storageFile.exists()) storageFile.delete()
            val temp = File(storageFile.parentFile, TEMP_FILE_NAME)
            if (temp.exists()) temp.delete()
            keyProvider.resetKey()
        }
        initialized = true
        _plansState.value = PlannerLoadState.Ready(emptyList())
    }

    private fun readFromDisk(): PlannerLoadState {
        if (!storageFile.exists()) return PlannerLoadState.Ready(emptyList())
        return try {
            val payload = storageFile.readBytes()
            if (payload.isEmpty()) return PlannerLoadState.Ready(emptyList())
            val plaintext = crypto.decrypt(payload)
            val plans = PlannerJsonCodec.decode(plaintext.toString(Charsets.UTF_8))
                .take(PlannerRepository.MAX_PLANS)
                .sortedByDescending { it.createdAtMillis }
            PlannerLoadState.Ready(plans)
        } catch (_: Exception) {
            PlannerLoadState.DecryptionFailed
        }
    }

    private fun writeToDisk(plans: List<AlignmentPlan>) {
        val jsonBytes = PlannerJsonCodec.encode(plans).toByteArray(Charsets.UTF_8)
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
        private const val FILE_NAME = "planner_plans.enc"
        private const val TEMP_FILE_NAME = "planner_plans.enc.tmp"
        private const val KEYSTORE_ALIAS = "compass_planner_aes_gcm_v1"

        @Volatile
        private var instance: EncryptedFilePlannerRepository? = null

        fun getInstance(context: Context): EncryptedFilePlannerRepository {
            return instance ?: synchronized(this) {
                instance ?: EncryptedFilePlannerRepository(
                    storageFile = File(context.applicationContext.filesDir, FILE_NAME),
                    keyProvider = AndroidKeystoreKeyProvider(KEYSTORE_ALIAS),
                ).also { instance = it }
            }
        }
    }
}

class InMemoryPlannerRepository(
    initialPlans: List<AlignmentPlan> = emptyList(),
) : PlannerRepository {
    private val _plansState = MutableStateFlow<PlannerLoadState>(PlannerLoadState.Ready(initialPlans))
    override val plansState: Flow<PlannerLoadState> = _plansState.asStateFlow()

    override suspend fun savePlan(plan: AlignmentPlan): SavePlanResult {
        val sanitized = plan.copy(
            id = plan.id.ifBlank { UUID.randomUUID().toString() },
            name = PlannerPlanValidator.sanitizeName(plan.name),
            targetName = PlannerPlanValidator.sanitizeName(plan.targetName.ifBlank { plan.name }),
            notes = PlannerPlanValidator.sanitizeNotes(plan.notes),
        )
        if (!PlannerPlanValidator.isValid(sanitized)) return SavePlanResult.INVALID_INPUT
        val current = (_plansState.value as? PlannerLoadState.Ready)?.plans?.toMutableList() ?: mutableListOf()
        val idx = current.indexOfFirst { it.id == sanitized.id }
        if (idx >= 0) {
            current[idx] = sanitized
        } else {
            if (current.size >= PlannerRepository.MAX_PLANS) return SavePlanResult.STORAGE_FULL
            current.add(0, sanitized)
        }
        _plansState.value = PlannerLoadState.Ready(current.sortedByDescending { it.createdAtMillis })
        return SavePlanResult.SUCCESS
    }

    override suspend fun deletePlan(id: String) {
        val current = (_plansState.value as? PlannerLoadState.Ready)?.plans ?: return
        _plansState.value = PlannerLoadState.Ready(current.filterNot { it.id == id })
    }

    override suspend fun deleteAllPlans() {
        _plansState.value = PlannerLoadState.Ready(emptyList())
    }

    override suspend fun resetCorruptedStorage() {
        _plansState.value = PlannerLoadState.Ready(emptyList())
    }
}
