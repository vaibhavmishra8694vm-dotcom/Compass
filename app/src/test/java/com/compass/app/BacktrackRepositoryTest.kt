package com.compass.app

import com.compass.app.data.BacktrackJsonCodec
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.BacktrackPathValidator
import com.compass.app.data.EncryptedFileBacktrackRepository
import com.compass.app.data.SaveBacktrackPathResult
import com.compass.app.data.SecretKeyProvider
import com.compass.app.utils.BacktrackPoint
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeBacktrackSecretKeyProvider : SecretKeyProvider {
    private var key: SecretKey = generateAes256Key()
    var resetCount: Int = 0
        private set

    override fun getOrCreateKey(): SecretKey = key

    override fun resetKey() {
        resetCount++
        key = generateAes256Key()
    }

    private fun generateAes256Key(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        return generator.generateKey()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BacktrackRepositoryTest {

    private fun samplePoints(): List<BacktrackPoint> = listOf(
        BacktrackPoint(47.6062, -122.3321, 5f, 1_700_000_000_000L),
        BacktrackPoint(47.6065, -122.3324, 6f, 1_700_000_030_000L),
    )

    @Test
    fun `json codec round trips backtrack paths safely`() {
        val path = BacktrackPath(
            id = "bt-1",
            name = "Ridge \"Loop\"",
            createdAtMillis = 1_700_000_000_000L,
            durationMillis = 120_000L,
            distanceMeters = 345.5,
            points = samplePoints(),
        )
        val encoded = BacktrackJsonCodec.encode(listOf(path))
        val decoded = BacktrackJsonCodec.decode(encoded)
        assertEquals(listOf(path), decoded)
    }

    @Test
    fun `encrypted repository stores no plaintext, enforces 5-path limit, supports replace oldest, and recovers from corruption`() = runTest {
        val tempDir = Files.createTempDirectory("backtrack_repo_test").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val keyProvider = FakeBacktrackSecretKeyProvider()
            var nextId = 1

            val repo = EncryptedFileBacktrackRepository(
                filesDir = tempDir,
                keyProvider = keyProvider,
                ioDispatcher = dispatcher,
                idGenerator = { "bt-${nextId++}" },
            )
            advanceUntilIdle()
            assertEquals(BacktrackLoadState.Ready(emptyList()), repo.pathsState.value)

            // Save 5 paths with oldest timestamp at index 1
            for (i in 1..5) {
                val res = repo.savePath(
                    name = "Trail $i",
                    createdAtMillis = 1_000_000L * i,
                    durationMillis = 60_000L * i,
                    distanceMeters = 100.0 * i,
                    points = samplePoints(),
                )
                assertTrue(res is SaveBacktrackPathResult.Success)
            }
            advanceUntilIdle()

            val file = File(tempDir, "backtrack_paths.enc")
            assertTrue(file.exists())
            val rawCiphertext = String(file.readBytes(), StandardCharsets.UTF_8)
            assertFalse(rawCiphertext.contains("Trail 1"))
            assertFalse(rawCiphertext.contains("47.6062"))

            // 6th save returns StorageFull identifying oldest path ("Trail 1")
            val fullRes = repo.savePath(
                name = "Trail 6",
                createdAtMillis = 6_000_000L,
                durationMillis = 360_000L,
                distanceMeters = 600.0,
                points = samplePoints(),
                replaceOldestIfFull = false,
            )
            assertTrue(fullRes is SaveBacktrackPathResult.StorageFull)
            assertEquals("Trail 1", (fullRes as SaveBacktrackPathResult.StorageFull).oldestPath.name)

            // Replace oldest deletes Trail 1 and stores Trail 6
            val replaceRes = repo.savePath(
                name = "Trail 6",
                createdAtMillis = 6_000_000L,
                durationMillis = 360_000L,
                distanceMeters = 600.0,
                points = samplePoints(),
                replaceOldestIfFull = true,
            )
            assertTrue(replaceRes is SaveBacktrackPathResult.Success)
            val readyAfterReplace = repo.pathsState.value as BacktrackLoadState.Ready
            assertEquals(5, readyAfterReplace.paths.size)
            assertFalse(readyAfterReplace.paths.any { it.name == "Trail 1" })
            assertTrue(readyAfterReplace.paths.any { it.name == "Trail 6" })

            // Reload from disk using same keyProvider
            val reloaded = EncryptedFileBacktrackRepository(
                filesDir = tempDir,
                keyProvider = keyProvider,
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()
            val reloadedReady = reloaded.pathsState.value as BacktrackLoadState.Ready
            assertEquals(5, reloadedReady.paths.size)

            // Delete single path
            val idToDelete = reloadedReady.paths.first().id
            reloaded.deletePath(idToDelete)
            advanceUntilIdle()
            assertEquals(4, (reloaded.pathsState.value as BacktrackLoadState.Ready).paths.size)

            // Corrupt file and verify DecryptionFailed + deleteAllPaths recovery
            file.writeBytes(ByteArray(36) { 0x5A })
            reloaded.reloadFromDisk()
            assertEquals(BacktrackLoadState.DecryptionFailed, reloaded.pathsState.value)

            val prevReset = keyProvider.resetCount
            reloaded.deleteAllPaths()
            advanceUntilIdle()
            assertNotEquals(prevReset, keyProvider.resetCount)
            assertFalse(file.exists())
            assertEquals(BacktrackLoadState.Ready(emptyList()), reloaded.pathsState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `validator clamps long names to 40 chars and rejects out of range coordinates`() = runTest {
        val tempDir = Files.createTempDirectory("backtrack_val_test").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repo = EncryptedFileBacktrackRepository(
                filesDir = tempDir,
                keyProvider = FakeBacktrackSecretKeyProvider(),
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()

            assertEquals(40, BacktrackPathValidator.sanitizeName("  ${"A".repeat(65)}  ").length)

            val badRes = repo.savePath(
                name = "Bad",
                createdAtMillis = 1_000L,
                durationMillis = 10_000L,
                distanceMeters = 100.0,
                points = listOf(BacktrackPoint(95.0, 0.0, 5f, 1_000L)),
            )
            assertEquals(SaveBacktrackPathResult.InvalidInput, badRes)

            val goodRes = repo.savePath(
                name = "Z".repeat(55),
                createdAtMillis = 2_000L,
                durationMillis = 10_000L,
                distanceMeters = 100.0,
                points = samplePoints(),
            )
            assertTrue(goodRes is SaveBacktrackPathResult.Success)
            assertEquals("Z".repeat(40), (goodRes as SaveBacktrackPathResult.Success).path.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
