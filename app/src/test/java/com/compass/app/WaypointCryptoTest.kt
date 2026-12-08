package com.compass.app

import com.compass.app.data.AesGcmCryptoHelper
import com.compass.app.data.EncryptedFileWaypointRepository
import com.compass.app.data.SecretKeyProvider
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointDecryptionException
import com.compass.app.data.WaypointJsonCodec
import com.compass.app.data.WaypointValidator
import com.compass.app.data.WaypointsLoadState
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

private class FakeJvmSecretKeyProvider : SecretKeyProvider {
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
class WaypointCryptoTest {

    @Test
    fun aesGcmHelper_roundTripUsesUniqueIvPerEncryption() {
        val keyProvider = FakeJvmSecretKeyProvider()
        val helper = AesGcmCryptoHelper(keyProvider)
        val plaintext = """[{"id":"1","name":"Base Camp"}]""".toByteArray(StandardCharsets.UTF_8)

        val encrypted1 = helper.encrypt(plaintext)
        val encrypted2 = helper.encrypt(plaintext)

        assertFalse(encrypted1.contentEquals(encrypted2))
        val iv1 = encrypted1.copyOfRange(2, 14)
        val iv2 = encrypted2.copyOfRange(2, 14)
        assertFalse(iv1.contentEquals(iv2))

        assertTrue(plaintext.contentEquals(helper.decrypt(encrypted1)))
        assertTrue(plaintext.contentEquals(helper.decrypt(encrypted2)))
    }

    @Test(expected = WaypointDecryptionException::class)
    fun aesGcmHelper_throwsOnTamperedCiphertext() {
        val helper = AesGcmCryptoHelper(FakeJvmSecretKeyProvider())
        val encrypted = helper.encrypt("secret-waypoint".toByteArray(StandardCharsets.UTF_8))
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0xFF).toByte()
        helper.decrypt(encrypted)
    }

    @Test(expected = WaypointDecryptionException::class)
    fun aesGcmHelper_throwsWhenKeyChanged() {
        val keyProvider = FakeJvmSecretKeyProvider()
        val helper = AesGcmCryptoHelper(keyProvider)
        val encrypted = helper.encrypt("secret-waypoint".toByteArray(StandardCharsets.UTF_8))
        keyProvider.resetKey()
        helper.decrypt(encrypted)
    }

    @Test(expected = WaypointDecryptionException::class)
    fun aesGcmHelper_throwsOnTruncatedPayload() {
        val helper = AesGcmCryptoHelper(FakeJvmSecretKeyProvider())
        helper.decrypt(byteArrayOf(1, 12, 0, 1, 2))
    }

    @Test
    fun jsonCodec_roundTripsSpecialCharactersAndNullableAltitude() {
        val waypoints = listOf(
            Waypoint(
                id = "wp-1",
                name = "Summit \"Ridge\" \\ Camp",
                latitude = 45.1234,
                longitude = -121.5678,
                altitude = 1842.5,
                note = "Line 1\nLine 2",
                createdAt = 1_700_000_000_000L,
            ),
            Waypoint(
                id = "wp-2",
                name = "Harbor",
                latitude = -33.8568,
                longitude = 151.2153,
                altitude = null,
                note = "",
                createdAt = 1_700_000_100_000L,
            ),
        )

        val encoded = WaypointJsonCodec.encode(waypoints)
        val decoded = WaypointJsonCodec.decode(encoded)
        assertEquals(waypoints, decoded)
    }

    @Test
    fun encryptedRepository_persistsAndRecoversSafelyFromCorruption() = runTest {
        val tempDir = Files.createTempDirectory("waypoint_repo_test").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val keyProvider = FakeJvmSecretKeyProvider()
            var nextId = 1

            val repo = EncryptedFileWaypointRepository(
                filesDir = tempDir,
                keyProvider = keyProvider,
                ioDispatcher = dispatcher,
                clock = { 123456L },
                idGenerator = { "id-${nextId++}" },
            )
            advanceUntilIdle()

            assertEquals(WaypointsLoadState.Ready(emptyList()), repo.waypointsState.value)

            repo.addWaypoint("Lookout", 47.6062, -122.3321, 55.0, "North trailhead")
            repo.renameWaypoint("id-1", "Eagle Lookout")
            advanceUntilIdle()

            val file = File(tempDir, "waypoints.enc")
            assertTrue(file.exists())
            // Verify raw encrypted file never contains plaintext name or coordinates
            val rawString = String(file.readBytes(), StandardCharsets.UTF_8)
            assertFalse(rawString.contains("Eagle Lookout"))
            assertFalse(rawString.contains("47.6062"))

            // Reload from disk using same keyProvider
            val reloadedRepo = EncryptedFileWaypointRepository(
                filesDir = tempDir,
                keyProvider = keyProvider,
                ioDispatcher = dispatcher,
            )
            advanceUntilIdle()
            val ready = reloadedRepo.waypointsState.value as WaypointsLoadState.Ready
            assertEquals(1, ready.waypoints.size)
            assertEquals("Eagle Lookout", ready.waypoints.first().name)
            assertEquals(55.0, ready.waypoints.first().altitude!!, 0.001)

            // Corrupt encrypted file on disk and verify safe failure state + reset
            file.writeBytes(ByteArray(40) { 0x42 })
            reloadedRepo.reloadFromDisk()
            assertEquals(WaypointsLoadState.DecryptionFailed, reloadedRepo.waypointsState.value)

            val previousResetCount = keyProvider.resetCount
            reloadedRepo.resetSavedPlaces()
            assertNotEquals(previousResetCount, keyProvider.resetCount)
            assertFalse(file.exists())
            assertEquals(WaypointsLoadState.Ready(emptyList()), reloadedRepo.waypointsState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun waypointValidator_enforcesLengthLimitsAndCoordinateBounds() {
        val longName = "  ${"A".repeat(60)}  "
        val longNote = "  ${"N".repeat(260)}  "
        assertEquals(40, WaypointValidator.sanitizeName(longName).length)
        assertEquals(200, WaypointValidator.sanitizeNote(longNote).length)

        assertTrue(WaypointValidator.isValidCoordinates(90.0, -180.0, 0.0))
        assertTrue(WaypointValidator.isValidCoordinates(-90.0, 180.0, null))
        assertFalse(WaypointValidator.isValidCoordinates(90.01, 0.0, null))
        assertFalse(WaypointValidator.isValidCoordinates(-90.01, 0.0, null))
        assertFalse(WaypointValidator.isValidCoordinates(0.0, 180.01, null))
        assertFalse(WaypointValidator.isValidCoordinates(0.0, -180.01, null))
        assertFalse(WaypointValidator.isValidCoordinates(Double.NaN, 0.0, null))
        assertFalse(WaypointValidator.isValidCoordinates(0.0, Double.POSITIVE_INFINITY, null))
        assertFalse(WaypointValidator.isValidCoordinates(0.0, 0.0, Double.NEGATIVE_INFINITY))
    }

    @Test
    fun encryptedRepository_clampsNameAndNoteAndRejectsInvalidCoordinates() = runTest {
        val tempDir = Files.createTempDirectory("waypoint_validation_test").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val keyProvider = FakeJvmSecretKeyProvider()
            var nextId = 1

            val repo = EncryptedFileWaypointRepository(
                filesDir = tempDir,
                keyProvider = keyProvider,
                ioDispatcher = dispatcher,
                clock = { 999L },
                idGenerator = { "val-${nextId++}" },
            )
            advanceUntilIdle()

            repo.addWaypoint("X".repeat(55), 37.422, -122.084, 12.0, "Y".repeat(240))
            // Invalid coordinates throw IllegalArgumentException and never mutate repository state
            assertTrue(runCatching { repo.addWaypoint("Invalid Lat", 95.0, 0.0, null, "note") }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { repo.addWaypoint("Invalid Lon", 0.0, -190.0, null, "note") }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { repo.addWaypoint("NaN Coord", Double.NaN, 0.0, null, "note") }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { repo.addWaypoint("Infinite Alt", 0.0, 0.0, Double.POSITIVE_INFINITY, "note") }.exceptionOrNull() is IllegalArgumentException)
            repo.renameWaypoint("val-1", "Z".repeat(55))
            advanceUntilIdle()

            val ready = repo.waypointsState.value as WaypointsLoadState.Ready
            assertEquals(1, ready.waypoints.size)
            assertEquals("Z".repeat(40), ready.waypoints.first().name)
            assertEquals("Y".repeat(200), ready.waypoints.first().note)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun jsonCodec_rejectsOutOfRangePersistedCoordinates() {
        val invalidJson = """[{"id":"1","name":"Bad","latitude":91.5,"longitude":0.0,"altitude":null,"note":"","createdAt":1}]"""
        WaypointJsonCodec.decode(invalidJson)
    }

    @Test
    fun jsonCodec_clampsOversizedPersistedNameAndNote() {
        val oversizedJson = """[{"id":"1","name":"${"B".repeat(50)}","latitude":10.0,"longitude":20.0,"altitude":null,"note":"${"C".repeat(250)}","createdAt":1}]"""
        val decoded = WaypointJsonCodec.decode(oversizedJson)
        assertEquals(1, decoded.size)
        assertEquals(40, decoded.first().name.length)
        assertEquals(200, decoded.first().note.length)
    }
}
