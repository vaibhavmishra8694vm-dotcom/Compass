package com.compass.app.data

import android.content.Context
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
        java.io.FileOutputStream(tempFile).use { out ->
            out.write(encrypted)
            out.flush()
            out.fd.sync()
        }
        if (!tempFile.renameTo(storageFile)) {
            val backup = File(storageFile.parentFile, "$STORAGE_FILE_NAME.bak")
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
                throw IllegalStateException("Unable to replace encrypted waypoint file")
            }
            backup.delete()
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
