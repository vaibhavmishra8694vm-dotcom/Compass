package com.compass.app

import com.compass.app.data.BirthdayPeopleLoadState
import com.compass.app.data.BirthdaySkyRepository
import com.compass.app.data.EncryptedFileBirthdaySkyRepository
import com.compass.app.data.SaveBirthPersonResult
import com.compass.app.data.SavedBirthPerson
import com.compass.app.data.SecretKeyProvider
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyHighlightType
import com.compass.app.utils.SkyPlanetEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.math.abs

/**
 * Pure-JVM unit tests for Birthday Sky (Sky on a Date) astronomy math, UTC offset conversions,
 * Ascendant (Lagna), sidereal/tropical planetary positions, and AES-256-GCM encrypted people storage.
 */
class BirthdaySkyEngineAndRepoTest {

    // -------------------------------------------------------------------------
    // 1. Julian Day — Jean Meeus, Astronomical Algorithms (2nd ed.), Ch. 7, Example 7.a
    // -------------------------------------------------------------------------

    @Test
    fun julianDay_j2000AndSputnik1_matchMeeusChapter7() {
        // J2000.0 epoch: 2000 January 1, 12:00 TT -> JD 2451545.0
        val jdJ2000 = PlannerAstronomy.julianDayFromCalendar(2000, 1, 1.5)
        assertEquals(2_451_545.0, jdJ2000, 1e-9)

        // Meeus Ch. 7, Example 7.a: 1957 October 4.81 (launch of Sputnik 1) -> JD 2436116.31
        val jdSputnik = PlannerAstronomy.julianDayFromCalendar(1957, 10, 4.81)
        assertEquals(2_436_116.31, jdSputnik, 1e-9)

        // Also confirm consistency with epoch millis conversion for 2000-01-01 12:00 UTC
        val millisJ2000 = BirthdaySkyEngine.localToUtcMillis(2000, 1, 1, 12, 0, 0)
        assertEquals(2_451_545.0, PlannerAstronomy.julianDateFromMillis(millisJ2000), 1e-9)
    }

    // -------------------------------------------------------------------------
    // 2. GMST — Jean Meeus, Astronomical Algorithms (2nd ed.), Ch. 12, Example 12.a
    // -------------------------------------------------------------------------

    @Test
    fun gmst_1987April10_0hUT_matchesMeeusExample12aWithin10ms() {
        // Source: Meeus Ch. 12, Example 12.a: 1987 April 10, 0h UT (JD 2446895.5)
        // Reference value: 13h 10m 46.3668s
        val jd = PlannerAstronomy.julianDayFromCalendar(1987, 4, 10.0)
        assertEquals(2_446_895.5, jd, 1e-9)

        val gmstHours = SkyAstronomyMath.gmstHours(jd)
        val expectedHours = 13.0 + 10.0 / 60.0 + 46.3668 / 3600.0
        val diffSeconds = abs(gmstHours - expectedHours) * 3600.0
        assertTrue(
            "Expected GMST within 0.01 s of 13h 10m 46.3668s, diff was $diffSeconds s",
            diffSeconds <= 0.01,
        )
    }

    // -------------------------------------------------------------------------
    // 3. Ascendant (Lagna) — Exact closed-form checks, symmetry, range, and high-lat guard
    // -------------------------------------------------------------------------

    @Test
    fun ascendant_exactEquatorialChecks_symmetryRangeAndHighLatGuard() {
        val eps = 23.4392911

        // At equator (lat = 0°): RAMC = 0° -> ASC = 90°; RAMC = 90° -> ASC = 180°
        val asc0 = BirthdaySkyEngine.computeAscendantDeg(ramcDeg = 0.0, trueObliquityDeg = eps, latDeg = 0.0)
        assertNotNull(asc0)
        assertEquals(90.0, asc0 ?: -1.0, 1e-9)

        val asc90 = BirthdaySkyEngine.computeAscendantDeg(ramcDeg = 90.0, trueObliquityDeg = eps, latDeg = 0.0)
        assertNotNull(asc90)
        assertEquals(180.0, asc90 ?: -1.0, 1e-9)

        // Antipodal symmetry: ASC(RAMC + 180°, -lat) == (ASC(RAMC, lat) + 180°) mod 360
        for (lat in listOf(-60.0, -35.0, -10.0, 0.0, 12.97, 28.61, 51.51, 65.0)) {
            for (ramc in 0 until 360 step 15) {
                val a = BirthdaySkyEngine.computeAscendantDeg(ramc.toDouble(), eps, lat)
                val b = BirthdaySkyEngine.computeAscendantDeg((ramc + 180.0) % 360.0, eps, -lat)
                assertNotNull(a)
                assertNotNull(b)
                val av = a ?: -1.0
                val bv = b ?: -1.0
                assertTrue("Ascendant out of [0, 360): $av", av in 0.0..<360.0)
                val expectedB = PlannerAstronomy.normalizeDegrees(av + 180.0)
                val diff = abs(PlannerAstronomy.shortestSignedDeltaDeg(expectedB, bv))
                assertTrue("Symmetry violated at ramc=$ramc lat=$lat: diff=$diff", diff < 1e-6)
            }
        }

        // High latitudes above 66° (including ±90° poles) must return null cleanly without throwing
        for (highLat in listOf(66.1, 70.0, 89.999, 90.0, -66.5, -80.0, -90.0)) {
            assertNull(
                "Expected ascendant undefined for lat=$highLat",
                BirthdaySkyEngine.computeAscendantDeg(45.0, eps, highLat),
            )
        }
    }

    // -------------------------------------------------------------------------
    // 4. Moon Phase — April 2024 New Moon & Full Moon (USNO / NASA ephemeris)
    // -------------------------------------------------------------------------

    @Test
    fun moonPhases_april2024NewAndFullMoon_within10Minutes() {
        // Source: USNO / NASA Astronomical Almanac 2024:
        // - New Moon (Total Solar Eclipse): 2024-04-08 18:21 UTC
        // - Full Moon: 2024-04-23 23:49 UTC
        val approxNew = BirthdaySkyEngine.localToUtcMillis(2024, 4, 8, 12, 0, 0)
        val expectedNew = BirthdaySkyEngine.localToUtcMillis(2024, 4, 8, 18, 21, 0)
        val computedNew = PlannerAstronomy.findNearestMoonPhaseMillis(approxNew, targetElongationDeg = 0.0)
        val newErrMin = abs(computedNew - expectedNew) / 60_000.0
        assertTrue("New Moon error $newErrMin min exceeded 10 min", newErrMin <= 10.0)

        val approxFull = BirthdaySkyEngine.localToUtcMillis(2024, 4, 23, 12, 0, 0)
        val expectedFull = BirthdaySkyEngine.localToUtcMillis(2024, 4, 23, 23, 49, 0)
        val computedFull = PlannerAstronomy.findNearestMoonPhaseMillis(approxFull, targetElongationDeg = 180.0)
        val fullErrMin = abs(computedFull - expectedFull) / 60_000.0
        assertTrue("Full Moon error $fullErrMin min exceeded 10 min", fullErrMin <= 10.0)

        // Day summary highlights should detect New Moon on 2024-04-08 UTC and Full Moon on 2024-04-23 UTC
        val newDaySummary = BirthdaySkyEngine.computeDaySummary(
            utcMillis = expectedNew,
            year = 2024,
            month1Based = 4,
            day = 8,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            utcOffsetMinutes = 0,
        )
        assertTrue(newDaySummary.highlights.any { it.type == SkyHighlightType.NEW_MOON })

        val fullDaySummary = BirthdaySkyEngine.computeDaySummary(
            utcMillis = expectedFull,
            year = 2024,
            month1Based = 4,
            day = 23,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            utcOffsetMinutes = 0,
        )
        assertTrue(fullDaySummary.highlights.any { it.type == SkyHighlightType.FULL_MOON })
    }

    // -------------------------------------------------------------------------
    // 5. UTC Offset Round Trip & Date Picker 1900..2100 Limits
    // -------------------------------------------------------------------------

    @Test
    fun utcOffsetConversion_roundTripAndDateLimits_areExact() {
        assertEquals(1900, BirthdaySkyEngine.clampYear(1850))
        assertEquals(1900, BirthdaySkyEngine.clampYear(1900))
        assertEquals(2024, BirthdaySkyEngine.clampYear(2024))
        assertEquals(2100, BirthdaySkyEngine.clampYear(2100))
        assertEquals(2100, BirthdaySkyEngine.clampYear(2200))

        // Leap year edge cases: 1900 is NOT a leap year, 2000 IS a leap year, 2100 is NOT a leap year
        assertEquals(28, BirthdaySkyEngine.daysInMonth(1900, 2))
        assertEquals(29, BirthdaySkyEngine.daysInMonth(2000, 2))
        assertEquals(28, BirthdaySkyEngine.daysInMonth(2100, 2))

        val testCases = listOf(
            listOf(1900, 1, 1, 0, 15, 330),
            listOf(1947, 8, 15, 0, 0, 330),
            listOf(1969, 7, 20, 20, 17, 0),
            listOf(2000, 2, 29, 23, 59, -300),
            listOf(2024, 11, 5, 6, 45, 345), // Nepal +05:45
            listOf(2100, 12, 31, 23, 30, 840), // +14:00
            listOf(1995, 6, 12, 3, 20, -720), // -12:00
        )
        for (tc in testCases) {
            val y = tc[0]
            val mo = tc[1]
            val d = tc[2]
            val h = tc[3]
            val mi = tc[4]
            val off = tc[5]
            val utc = BirthdaySkyEngine.localToUtcMillis(y, mo, d, h, mi, off)
            val back = BirthdaySkyEngine.utcToLocalParts(utc, off)
            assertEquals(y, back.year)
            assertEquals(mo, back.month1Based)
            assertEquals(d, back.day)
            assertEquals(h, back.hour)
            assertEquals(mi, back.minute)

            val formatted = BirthdaySkyEngine.formatUtcOffset(off)
            assertEquals(off, BirthdaySkyEngine.parseUtcOffsetMinutes(formatted))
        }
    }

    // -------------------------------------------------------------------------
    // 6. Sidereal == (Tropical - Ayanamsa) mod 360 & Approximate Flag Outside 1900..2050
    // -------------------------------------------------------------------------

    @Test
    fun birthSummary_siderealEqualsTropicalMinusAyanamsa_andApproximateFlag() {
        val utc1995 = BirthdaySkyEngine.localToUtcMillis(1995, 8, 15, 21, 30, 330)
        val summary = BirthdaySkyEngine.computeBirthSummary(
            utcMillis = utc1995,
            year = 1995,
            month1Based = 8,
            day = 15,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            utcOffsetMinutes = 330,
            ayanamsaSystem = AyanamsaSystem.LAHIRI,
        )

        assertEquals(9, summary.bodies.size) // Sun, Moon, 7 planets
        assertFalse(summary.hasApproximatePlanets)
        assertNotNull(summary.tropicalAscendant)
        assertNotNull(summary.siderealAscendant)

        val tropAsc = summary.tropicalAscendant ?: error("Expected tropical ascendant")
        val sidAsc = summary.siderealAscendant ?: error("Expected sidereal ascendant")
        val expectedSidAsc = PlannerAstronomy.normalizeDegrees(tropAsc.longitudeDeg - summary.ayanamsaDeg)
        assertEquals(expectedSidAsc, sidAsc.longitudeDeg, 1e-9)

        for (body in summary.bodies) {
            val expectedSid = PlannerAstronomy.normalizeDegrees(body.tropical.longitudeDeg - summary.ayanamsaDeg)
            assertEquals(
                "Sidereal mismatch for ${body.englishName}",
                expectedSid,
                body.sidereal.longitudeDeg,
                1e-9,
            )
            assertEquals((body.sidereal.longitudeDeg / 30.0).toInt().coerceIn(0, 11), body.sidereal.rashiIndex0To11)
        }

        // Year 2075 is outside 1900..2050 -> planets must be flagged approximate
        val utc2075 = BirthdaySkyEngine.localToUtcMillis(2075, 5, 10, 12, 0, 330)
        val futureSummary = BirthdaySkyEngine.computeBirthSummary(
            utcMillis = utc2075,
            year = 2075,
            month1Based = 5,
            day = 10,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            utcOffsetMinutes = 330,
        )
        assertTrue(futureSummary.hasApproximatePlanets)
        assertTrue(futureSummary.bodies.filter { it.key.startsWith("planet_") }.all { it.isApproximate })
        assertTrue(futureSummary.bodies.filter { it.key == "sun" || it.key == "moon" }.none { it.isApproximate })
    }

    // -------------------------------------------------------------------------
    // 7. Planet Retrograde Flag — Verified Opposition & Inferior Conjunction Intervals
    // -------------------------------------------------------------------------

    @Test
    fun planetRetrograde_matchesVerifiedMarsAndMercuryIntervals() {
        // Mars was at opposition on 2022-12-08 (retrograde 2022-10-30 to 2023-01-12; direct on 2022-07-01)
        val marsRetroJd = PlannerAstronomy.jdTTFromJdUT(
            PlannerAstronomy.julianDayFromCalendar(2022, 12, 8.0),
        )
        val marsDirectJd = PlannerAstronomy.jdTTFromJdUT(
            PlannerAstronomy.julianDayFromCalendar(2022, 7, 1.0),
        )
        assertTrue("Mars should be retrograde at 2022-12-08 opposition", BirthdaySkyEngine.isPlanetRetrograde(SkyPlanetEngine.PlanetId.MARS, marsRetroJd))
        assertFalse("Mars should be direct on 2022-07-01", BirthdaySkyEngine.isPlanetRetrograde(SkyPlanetEngine.PlanetId.MARS, marsDirectJd))

        // Mercury inferior conjunction on 2024-04-12 (retrograde 2024-04-01 to 2024-04-25; direct on 2024-05-15)
        val mercuryRetroJd = PlannerAstronomy.jdTTFromJdUT(
            PlannerAstronomy.julianDayFromCalendar(2024, 4, 12.0),
        )
        val mercuryDirectJd = PlannerAstronomy.jdTTFromJdUT(
            PlannerAstronomy.julianDayFromCalendar(2024, 5, 15.0),
        )
        assertTrue("Mercury should be retrograde on 2024-04-12", BirthdaySkyEngine.isPlanetRetrograde(SkyPlanetEngine.PlanetId.MERCURY, mercuryRetroJd))
        assertFalse("Mercury should be direct on 2024-05-15", BirthdaySkyEngine.isPlanetRetrograde(SkyPlanetEngine.PlanetId.MERCURY, mercuryDirectJd))
    }

    // -------------------------------------------------------------------------
    // 8. Encrypted Storage Round Trip (AES-256-GCM, 20-person limit, tamper detection)
    // -------------------------------------------------------------------------

    @Test
    fun encryptedBirthdayRepository_roundTripCapAndTamperDetection() = runBlocking {
        val tempDir = Files.createTempDirectory("birthday_sky_repo_test").toFile()
        try {
            val file = File(tempDir, "birthday_sky_people.enc")
            val keyProvider = TestAesKeyProvider()
            val repo = EncryptedFileBirthdaySkyRepository(file, keyProvider, Dispatchers.Unconfined)

            val person1 = SavedBirthPerson(
                id = "p-1",
                name = "Aarav Sharma",
                year = 1998,
                month1Based = 11,
                day = 14,
                hour = 6,
                minute = 45,
                timeUnknown = false,
                placeLabel = "Varanasi, India",
                latitude = 25.3176,
                longitude = 82.9739,
                utcOffsetMinutes = 330,
                notes = "Morning birth",
                createdAtMillis = 1_700_000_000_000L,
            )

            assertEquals(SaveBirthPersonResult.SUCCESS, repo.savePerson(person1))
            assertTrue("Encrypted file should exist on disk", file.exists())

            // Verify raw disk bytes do NOT contain plaintext personal data
            val rawText = file.readBytes().toString(Charsets.UTF_8)
            assertFalse("Plaintext name leaked to disk", rawText.contains("Aarav"))
            assertFalse("Plaintext place leaked to disk", rawText.contains("Varanasi"))

            // Reload via a brand new repository instance sharing the same key
            val reloadedRepo = EncryptedFileBirthdaySkyRepository(file, keyProvider, Dispatchers.Unconfined)
            reloadedRepo.loadIfNeeded()
            val loadedState = reloadedRepo.peopleState.first() as BirthdayPeopleLoadState.Ready
            assertEquals(1, loadedState.people.size)
            assertEquals(person1, loadedState.people.first())

            // Fill up to MAX_PEOPLE (20) and verify 21st returns STORAGE_FULL
            for (i in 2..BirthdaySkyRepository.MAX_PEOPLE) {
                val res = reloadedRepo.savePerson(
                    person1.copy(id = "p-$i", name = "Person $i", createdAtMillis = 1_700_000_000_000L + i),
                )
                assertEquals(SaveBirthPersonResult.SUCCESS, res)
            }
            val overflow = reloadedRepo.savePerson(
                person1.copy(id = "p-21", name = "Person 21", createdAtMillis = 1_700_000_000_999L),
            )
            assertEquals(SaveBirthPersonResult.STORAGE_FULL, overflow)

            // Delete one and confirm count drops to 19
            reloadedRepo.deletePerson("p-1")
            val afterDelete = reloadedRepo.peopleState.first() as BirthdayPeopleLoadState.Ready
            assertEquals(19, afterDelete.people.size)

            // Tamper with ciphertext -> GCM auth tag failure -> DecryptionFailed
            val bytes = file.readBytes()
            bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
            file.writeBytes(bytes)
            val tamperedRepo = EncryptedFileBirthdaySkyRepository(file, keyProvider, Dispatchers.Unconfined)
            tamperedRepo.loadIfNeeded()
            assertEquals(BirthdayPeopleLoadState.DecryptionFailed, tamperedRepo.peopleState.first())

            // Delete all cleans up file and resets to empty Ready list
            tamperedRepo.deleteAllPeople()
            assertFalse(file.exists())
            val cleared = tamperedRepo.peopleState.first() as BirthdayPeopleLoadState.Ready
            assertTrue(cleared.people.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private class TestAesKeyProvider : SecretKeyProvider {
        private var key: SecretKey = generate()

        override fun getOrCreateKey(): SecretKey = key

        override fun resetKey() {
            key = generate()
        }

        private fun generate(): SecretKey {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            return gen.generateKey()
        }
    }
}
