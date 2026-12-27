package com.compass.app.data

import android.content.Context
import com.compass.app.utils.BacktrackPoint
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
                    val oldest = sortedExisting.minByOrNull { it.createdAtMillis }
                        ?: return@withLock SaveBacktrackPathResult.InvalidInput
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
                is BacktrackLoadState.DecryptionFailed -> throw WaypointDecryptionException("Backtrack paths unreadable")
                is BacktrackLoadState.Loading -> emptyList()
            }
            is BacktrackLoadState.DecryptionFailed -> throw WaypointDecryptionException("Backtrack paths unreadable")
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
        java.io.FileOutputStream(tmp).use { out ->
            out.write(encryptedBytes)
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(storageFile)) {
            val backup = File(filesDir, "$FILE_NAME.bak")
            val hadExisting = storageFile.exists()
            if (hadExisting) {
                backup.delete()
                storageFile.renameTo(backup)
            }
            if (!tmp.renameTo(storageFile)) {
                if (hadExisting && backup.exists() && !storageFile.exists()) {
                    backup.renameTo(storageFile)
                }
                tmp.delete()
                throw IllegalStateException("Atomic rename failed for $FILE_NAME")
            }
            backup.delete()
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
            val oldest = sortedExisting.minByOrNull { it.createdAtMillis }
                ?: return SaveBacktrackPathResult.InvalidInput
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
