package com.compass.app

import com.compass.app.data.AlignmentPlan
import com.compass.app.data.EncryptedFilePlannerRepository
import com.compass.app.data.PlannerLoadState
import com.compass.app.data.PlannerRepository
import com.compass.app.data.SavePlanResult
import com.compass.app.data.SecretKeyProvider
import com.compass.app.utils.PlannerBodyChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class PlannerRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestKeyProvider : SecretKeyProvider {
        private var key: SecretKey = generate()
        override fun getOrCreateKey(): SecretKey = key
        override fun resetKey() {
            key = generate()
        }
        private fun generate(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }

    private fun samplePlan(index: Int): AlignmentPlan = AlignmentPlan(
        id = "plan-$index",
        name = "Golden Bridge #$index",
        observerLat = 37.8270,
        observerLon = -122.4994,
        observerElevationMeters = 45.0,
        observerHeightMeters = 1.6,
        targetName = "South Tower",
        targetLat = 37.8199,
        targetLon = -122.4783,
        targetAzimuthDeg = 112.5,
        targetTopElevationDeg = 6.2,
        targetBaseElevationDeg = 0.0,
        targetAngularWidthDeg = 1.1,
        targetHeightMeters = 227.0,
        targetWidthMeters = 27.0,
        targetDistanceMeters = 2_015.0,
        bodyChoice = PlannerBodyChoice.BOTH,
        notes = "Bring 400mm lens",
        createdAtMillis = 1_700_000_000_000L + index * 1_000L,
    )

    @Test
    fun encryptedRoundTrip_enforces20PlanCap_andNoPlaintextOnDisk() = runBlocking {
        val file = File(tempFolder.root, "planner_plans.enc")
        val keyProvider = TestKeyProvider()
        val repo = EncryptedFilePlannerRepository(file, keyProvider)

        for (i in 1..PlannerRepository.MAX_PLANS) {
            assertEquals(SavePlanResult.SUCCESS, repo.savePlan(samplePlan(i)))
        }
        // 21st plan should be rejected with STORAGE_FULL
        assertEquals(SavePlanResult.STORAGE_FULL, repo.savePlan(samplePlan(21)))

        // Raw file bytes must not contain plaintext name or coordinates
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("Golden Bridge"))
        assertFalse(raw.contains("37.827"))

        // Reload with fresh repository instance using same key
        val reloaded = EncryptedFilePlannerRepository(file, keyProvider)
        reloaded.loadIfNeeded()
        val state = reloaded.plansState.first()
        assertTrue(state is PlannerLoadState.Ready)
        val plans = (state as PlannerLoadState.Ready).plans
        assertEquals(PlannerRepository.MAX_PLANS, plans.size)
        assertEquals("Golden Bridge #20", plans.first().name)

        // Delete one plan and verify new plan fits
        reloaded.deletePlan("plan-1")
        assertEquals(SavePlanResult.SUCCESS, reloaded.savePlan(samplePlan(21)))
    }

    @Test
    fun corruptedFileTriggersDecryptionFailedAndCleanReset() = runBlocking {
        val file = File(tempFolder.root, "planner_plans.enc")
        file.writeBytes(ByteArray(64) { 0x5A })
        val keyProvider = TestKeyProvider()
        val repo = EncryptedFilePlannerRepository(file, keyProvider)
        repo.loadIfNeeded()
        assertEquals(PlannerLoadState.DecryptionFailed, repo.plansState.first())

        repo.resetCorruptedStorage()
        val afterReset = repo.plansState.first()
        assertTrue(afterReset is PlannerLoadState.Ready && afterReset.plans.isEmpty())
    }
}
