package com.compass.app

import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyCatalogRepository
import com.compass.app.data.SkyIndianNames
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyPlanetEngine
import com.compass.app.utils.SkyProjectionAndEvents
import com.compass.app.utils.SunMoonUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class SkyMapAstronomyTest {

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, 0)
        return cal.timeInMillis
    }

    private fun resolveSkyAsset(fileName: String): File {
        val candidates = listOf(
            File("src/main/assets/sky/$fileName"),
            File("app/src/main/assets/sky/$fileName")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate sky asset $fileName from cwd=${File(".").absolutePath}")
    }

    private fun loadBundledCatalog(): SkyCatalog {
        return SkyCatalogRepository.parseCatalog(
            starsLines = resolveSkyAsset("stars_v1.csv").readLines(),
            constellationsLines = resolveSkyAsset("constellations_v1.csv").readLines(),
            dsosLines = resolveSkyAsset("messier_v1.csv").readLines(),
            meteorShowerLines = resolveSkyAsset("meteor_showers_v1.csv").readLines()
        )
    }

    @Test
    fun gmstAtJ2000MatchesStandardValue() {
        val gmstDeg = SkyAstronomyMath.gmstDegrees(SkyAstronomyMath.J2000_JD)
        val gmstHours = SkyAstronomyMath.gmstHours(SkyAstronomyMath.J2000_JD)
        assertEquals(280.46061837, gmstDeg, 0.001)
        assertEquals(18.69737456, gmstHours, 0.0001)
    }

    @Test
    fun polarisAltitudeMatchesObserverLatitude() {
        // Polaris J2000: RA 2.53030 h, Dec +89.26411 deg
        val latitudes = listOf(10.0, 28.6139, 40.7128, 60.0)
        val times = listOf(
            utcMillis(2025, 1, 15, 0, 0),
            utcMillis(2025, 4, 15, 6, 0),
            utcMillis(2025, 7, 15, 12, 0),
            utcMillis(2025, 10, 15, 18, 0)
        )
        for (lat in latitudes) {
            for (t in times) {
                val jd = SkyAstronomyMath.julianDate(t)
                val lst = SkyAstronomyMath.lstDegrees(jd, 77.2090)
                val pol = SkyAstronomyMath.precessJ2000ToDate(2.53030, 89.26411, jd)
                val hor = SkyAstronomyMath.equatorialToHorizontal(
                    raHours = pol.raHours,
                    decDeg = pol.decDeg,
                    latDeg = lat,
                    lstDeg = lst,
                    applyRefraction = false
                )
                assertTrue(
                    "Polaris altitude ${hor.altitudeDeg} should be within 1.5 deg of latitude $lat",
                    abs(hor.altitudeDeg - lat) < 1.5
                )
                val distFromNorth = abs(SkyAstronomyMath.normalizeDeg180(hor.azimuthDeg))
                assertTrue(
                    "Polaris azimuth ${hor.azimuthDeg} should be close to North (lat=$lat)",
                    distFromNorth < 2.5
                )
            }
        }
    }

    @Test
    fun zenithWhenLstEqualsRaAndLatEqualsDec_andRoundTrip() {
        val lat = 28.6
        val lstDeg = 123.45
        val raHours = lstDeg / 15.0

        val zenith = SkyAstronomyMath.equatorialToHorizontal(
            raHours = raHours,
            decDeg = lat,
            latDeg = lat,
            lstDeg = lstDeg,
            applyRefraction = false
        )
        assertEquals(90.0, zenith.altitudeDeg, 0.001)

        // Round-trip equatorial <-> horizontal (both with and without atmospheric refraction)
        val cases = listOf(
            Triple(5.9195, 7.4071, 28.6139),
            Triple(18.6156, 38.7837, 40.7128),
            Triple(6.7525, -16.7161, -33.8688),
            Triple(12.4433, -63.0991, -33.8688)
        )
        for ((ra, dec, observerLat) in cases) {
            for (refraction in listOf(false, true)) {
                val hor = SkyAstronomyMath.equatorialToHorizontal(
                    raHours = ra,
                    decDeg = dec,
                    latDeg = observerLat,
                    lstDeg = 95.0,
                    applyRefraction = refraction
                )
                val back = SkyAstronomyMath.horizontalToEquatorial(
                    azDeg = hor.azimuthDeg,
                    altDeg = hor.altitudeDeg,
                    latDeg = observerLat,
                    lstDeg = 95.0,
                    removeRefraction = refraction
                )
                val sep = SkyAstronomyMath.angularSeparationDeg(ra, dec, back.raHours, back.decDeg)
                assertTrue(
                    "Round-trip separation $sep deg exceeded 0.01 deg (refraction=$refraction)",
                    sep < 0.01
                )
            }
        }

        // Fast 3x3 J2000->Horizontal matrix agrees with precess + equatorialToHorizontal
        val jd = SkyAstronomyMath.julianDate(utcMillis(2026, 6, 21, 18, 30))
        val mat = SkyAstronomyMath.buildJ2000ToHorizontalMatrix(jd, 28.6139, 77.2090)
        val lst = SkyAstronomyMath.lstDegrees(jd, 77.2090)
        val out = DoubleArray(2)
        for ((ra, dec, _) in cases) {
            val vec = SkyAstronomyMath.equatorialToUnitVec(ra, dec)
            mat.j2000ToAzAlt(vec.x, vec.y, vec.z, applyRefraction = true, outAzAlt = out)
            val precessed = SkyAstronomyMath.precessJ2000ToDate(ra, dec, jd)
            val ref = SkyAstronomyMath.equatorialToHorizontal(precessed.raHours, precessed.decDeg, 28.6139, lst, true)
            val sep = SkyAstronomyMath.angularSeparationHorizontalDeg(out[0], out[1], ref.azimuthDeg, ref.altitudeDeg)
            assertTrue("Matrix vs scalar mismatch: $sep deg", sep < 0.01)
        }
    }

    @Test
    fun sunAndMoonMatchSunMoonUtils() {
        val dates = listOf(
            utcMillis(2025, 3, 20, 10, 0),
            utcMillis(2025, 6, 21, 16, 30),
            utcMillis(2025, 9, 22, 22, 15),
            utcMillis(2025, 12, 21, 4, 45)
        )
        val locations = listOf(
            28.6139 to 77.2090,
            51.5074 to -0.1278,
            -33.8688 to 151.2093
        )
        for ((lat, lon) in locations) {
            for (t in dates) {
                val jd = SkyAstronomyMath.julianDate(t)
                val lst = SkyAstronomyMath.lstDegrees(jd, lon)

                val skySun = SkyPlanetEngine.computeSun(t)
                val skySunHor = SkyAstronomyMath.equatorialToHorizontal(
                    skySun.raHoursDate, skySun.decDegDate, lat, lst, applyRefraction = false
                )
                val refSun = SunMoonUtils.sunPosition(lat, lon, t)
                val sunSep = SkyAstronomyMath.angularSeparationHorizontalDeg(
                    skySunHor.azimuthDeg, skySunHor.altitudeDeg,
                    refSun.azimuthDegrees, refSun.altitudeDegrees
                )
                // SunMoonUtils uses simplified SunCalc GMST (~0.52 deg drift in 2025 vs IAU 1982 GMST);
                // altitude and sky agreement remains well within 0.65 deg across all dates/latitudes.
                assertTrue("Sun mismatch $sunSep deg (> 0.65 deg)", sunSep < 0.65)

                val skyMoon = SkyPlanetEngine.computeMoon(t)
                val skyMoonGeo = SkyAstronomyMath.equatorialToHorizontal(
                    skyMoon.raHoursDate, skyMoon.decDegDate, lat, lst, applyRefraction = false
                )
                val skyMoonTopoAlt = SkyAstronomyMath.applyLunarParallaxDeg(
                    skyMoonGeo.altitudeDeg, skyMoon.distanceKm
                )
                val refMoon = SunMoonUtils.moonPosition(lat, lon, t)
                val moonSep = SkyAstronomyMath.angularSeparationHorizontalDeg(
                    skyMoonGeo.azimuthDeg, skyMoonTopoAlt,
                    refMoon.azimuthDegrees, refMoon.altitudeDegrees
                )
                assertTrue("Moon mismatch $moonSep deg (> 0.75 deg)", moonSep < 0.75)
            }
        }

        // Verify Sun declination at 2025 equinoxes and solstices to < 0.35 deg
        assertEquals(0.0, SkyPlanetEngine.computeSun(utcMillis(2025, 3, 20, 9, 1)).decDegDate, 0.35)
        assertEquals(23.44, SkyPlanetEngine.computeSun(utcMillis(2025, 6, 21, 2, 42)).decDegDate, 0.35)
        assertEquals(0.0, SkyPlanetEngine.computeSun(utcMillis(2025, 9, 22, 18, 19)).decDegDate, 0.35)
        assertEquals(-23.44, SkyPlanetEngine.computeSun(utcMillis(2025, 12, 21, 15, 3)).decDegDate, 0.35)
    }

    @Test
    fun planetsOver20YearsElongationRetrogradeAndKnownOpposition() {
        val startJd = SkyAstronomyMath.julianDate(utcMillis(2005, 1, 1, 0, 0))
        val totalDays = 7305 // 20 years

        var mercuryMaxElong = 0.0
        var venusMaxElong = 0.0
        var marsOppositions = 0
        var jupiterOppositions = 0
        var saturnOppositions = 0
        var marsRetrogradeDays = 0
        var marsProgradeDays = 0
        var jupiterRetrogradeDays = 0
        var prevMarsLon = Double.NaN
        var prevJupLon = Double.NaN
        var prevMarsElong = 0.0
        var prevJupElong = 0.0
        var prevSatElong = 0.0

        for (day in 0..totalDays) {
            val jd = startJd + day
            val merc = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.MERCURY, jd)
            val ven = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.VENUS, jd)
            val mars = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.MARS, jd)
            val jup = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.JUPITER, jd)
            val sat = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.SATURN, jd)

            if (merc.elongationDeg > mercuryMaxElong) mercuryMaxElong = merc.elongationDeg
            if (ven.elongationDeg > venusMaxElong) venusMaxElong = ven.elongationDeg

            if (!prevMarsLon.isNaN()) {
                val dMars = SkyAstronomyMath.normalizeDeg180(mars.eclipticLongitudeDeg - prevMarsLon)
                if (dMars < 0.0) marsRetrogradeDays++ else marsProgradeDays++
                val dJup = SkyAstronomyMath.normalizeDeg180(jup.eclipticLongitudeDeg - prevJupLon)
                if (dJup < 0.0) jupiterRetrogradeDays++
            }
            if (prevMarsElong <= 175.0 && mars.elongationDeg > 175.0) marsOppositions++
            if (prevJupElong <= 176.0 && jup.elongationDeg > 176.0) jupiterOppositions++
            if (prevSatElong <= 176.0 && sat.elongationDeg > 176.0) saturnOppositions++

            prevMarsLon = mars.eclipticLongitudeDeg
            prevJupLon = jup.eclipticLongitudeDeg
            prevMarsElong = mars.elongationDeg
            prevJupElong = jup.elongationDeg
            prevSatElong = sat.elongationDeg
        }

        // Inferior planet elongation bounds
        assertTrue("Mercury max elongation $mercuryMaxElong out of bounds", mercuryMaxElong in 24.0..28.5)
        assertTrue("Venus max elongation $venusMaxElong out of bounds", venusMaxElong in 44.0..48.0)

        // Outer planets reach opposition and show both prograde & retrograde motion
        assertTrue("Mars oppositions ($marsOppositions) should be >= 8 in 20 years", marsOppositions >= 8)
        assertTrue("Jupiter oppositions ($jupiterOppositions) should be >= 16 in 20 years", jupiterOppositions >= 16)
        assertTrue("Saturn oppositions ($saturnOppositions) should be >= 18 in 20 years", saturnOppositions >= 18)
        assertTrue("Mars should exhibit retrograde loops", marsRetrogradeDays > 400)
        assertTrue("Mars should mostly advance prograde", marsProgradeDays > marsRetrogradeDays * 5)
        assertTrue("Jupiter should exhibit retrograde loops", jupiterRetrogradeDays > 1500)

        // Known historical oppositions & Great Conjunction
        val jupOppJd = SkyAstronomyMath.julianDate(utcMillis(2022, 9, 26, 19, 0))
        val jupOpp = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.JUPITER, jupOppJd)
        assertTrue("Jupiter 2022-09-26 opposition elong=${jupOpp.elongationDeg}", jupOpp.elongationDeg > 177.5)

        val marsOppJd = SkyAstronomyMath.julianDate(utcMillis(2022, 12, 8, 5, 0))
        val marsOpp = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.MARS, marsOppJd)
        assertTrue("Mars 2022-12-08 opposition elong=${marsOpp.elongationDeg}", marsOpp.elongationDeg > 177.0)

        val gcJd = SkyAstronomyMath.julianDate(utcMillis(2020, 12, 21, 18, 0))
        val gcJup = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.JUPITER, gcJd)
        val gcSat = SkyPlanetEngine.computePlanet(SkyPlanetEngine.PlanetId.SATURN, gcJd)
        val gcSep = SkyAstronomyMath.angularSeparationDeg(
            gcJup.raHoursDate, gcJup.decDegDate, gcSat.raHoursDate, gcSat.decDegDate
        )
        assertTrue("2020-12-21 Great Conjunction separation=$gcSep deg (expected < 1.0 deg)", gcSep < 1.0)
    }

    @Test
    fun precessionMovesAtExpectedRateAndRoundTripsNearPole() {
        val jd2050 = SkyAstronomyMath.julianDate(utcMillis(2050, 1, 1, 12, 0))

        // Vernal equinox star moves ~50.3 arcsec/yr along ecliptic (~2515 arcsec in 50 years)
        val eqShift = SkyAstronomyMath.precessJ2000ToDate(0.0, 0.0, jd2050)
        val sepArcsec = SkyAstronomyMath.angularSeparationDeg(0.0, 0.0, eqShift.raHours, eqShift.decDeg) * 3600.0
        val rateArcsecPerYear = sepArcsec / 50.0
        assertEquals(50.29, rateArcsecPerYear, 0.5)

        // Polaris approaches the North Celestial Pole between J2000 (+89.264 deg) and 2050 (~+89.49 deg)
        val pol2050 = SkyAstronomyMath.precessJ2000ToDate(2.53030, 89.26411, jd2050)
        assertTrue("Polaris 2050 Dec ${pol2050.decDeg} should be > 89.45 deg", pol2050.decDeg > 89.45)
        assertTrue("Polaris 2050 Dec ${pol2050.decDeg} should be < 89.55 deg", pol2050.decDeg < 89.55)

        // Inverse precession round-trip near the pole
        val polBack = SkyAstronomyMath.precessDateToJ2000(pol2050.raHours, pol2050.decDeg, jd2050)
        val backSep = SkyAstronomyMath.angularSeparationDeg(2.53030, 89.26411, polBack.raHours, polBack.decDeg)
        assertTrue("Polaris inverse precession error $backSep deg", backSep < 0.001)
    }

    @Test
    fun riseTransitSetCircumpolarAndNeverRising() {
        val refTime = utcMillis(2025, 6, 15, 12, 0)

        // High northern latitude (+80 deg)
        val polarisNorth = SkyAstronomyMath.computeRiseTransitSet(2.5303, 89.264, 80.0, 0.0, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR, polarisNorth.status)

        val dubheNorth = SkyAstronomyMath.computeRiseTransitSet(11.0621, 61.751, 80.0, 0.0, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR, dubheNorth.status)

        val acruxNorth = SkyAstronomyMath.computeRiseTransitSet(12.4433, -63.099, 80.0, 0.0, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.NEVER_RISES, acruxNorth.status)

        // High southern latitude (-80 deg)
        val acruxSouth = SkyAstronomyMath.computeRiseTransitSet(12.4433, -63.099, -80.0, 0.0, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR, acruxSouth.status)

        val polarisSouth = SkyAstronomyMath.computeRiseTransitSet(2.5303, 89.264, -80.0, 0.0, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.NEVER_RISES, polarisSouth.status)

        // Mid-latitude (+28.6 deg): Betelgeuse rises and sets normally
        val betelgeuse = SkyAstronomyMath.computeRiseTransitSet(5.9195, 7.4071, 28.6, 77.2, refTime)
        assertEquals(SkyAstronomyMath.RiseSetStatus.NORMAL, betelgeuse.status)
        assertNotNull(betelgeuse.riseTimeMillis)
        assertNotNull(betelgeuse.setTimeMillis)
        assertTrue(betelgeuse.riseTimeMillis!! < betelgeuse.transitTimeMillis)
        assertTrue(betelgeuse.transitTimeMillis < betelgeuse.setTimeMillis!!)
    }

    @Test
    fun domeAndStereographicProjectionRoundTrip() {
        val w = 1080f
        val h = 1920f
        val testPoints = listOf(
            0.0 to 45.0,
            90.0 to 30.0,
            180.0 to 60.0,
            270.0 to 15.0,
            315.0 to 75.0
        )

        // Dome projection round-trip across north rotations
        for (northRot in listOf(0.0, 42.5, 210.0)) {
            for ((az, alt) in testPoints) {
                val pt = SkyProjectionAndEvents.domeSkyToScreen(az, alt, w, h, northRot)
                assertTrue(pt.visible)
                val back = SkyProjectionAndEvents.domeScreenToSky(pt.x, pt.y, w, h, northRot)
                assertNotNull(back)
                val sep = SkyAstronomyMath.angularSeparationHorizontalDeg(az, alt, back!!.azimuthDeg, back.altitudeDeg)
                assertTrue("Dome round-trip error $sep deg", sep < 0.05)
            }
        }

        // Stereographic projection round-trip across FOVs and rolls
        val buf = FloatArray(2)
        val cameraConfigs = listOf(
            Triple(180.0, 35.0, 0.0),
            Triple(45.0, 50.0, 22.0),
            Triple(290.0, 15.0, -30.0)
        )
        for ((cAz, cAlt, roll) in cameraConfigs) {
            for (fov in listOf(20.0, 65.0, 110.0)) {
                val cam = SkyProjectionAndEvents.StereographicCamera(cAz, cAlt, fov, roll, w, h)
                val localPoints = listOf(
                    cAz to cAlt,
                    SkyAstronomyMath.normalizeDeg360(cAz + 8.0) to (cAlt + 6.0).coerceAtMost(85.0),
                    SkyAstronomyMath.normalizeDeg360(cAz - 10.0) to (cAlt - 7.0).coerceAtLeast(-80.0)
                )
                for ((az, alt) in localPoints) {
                    val vis = cam.projectAzAlt(az, alt, buf, marginPx = 200f)
                    assertTrue(vis)
                    val back = cam.screenToSky(buf[0], buf[1])
                    val sep = SkyAstronomyMath.angularSeparationHorizontalDeg(az, alt, back.azimuthDeg, back.altitudeDeg)
                    assertTrue("Stereographic round-trip error $sep deg (fov=$fov, roll=$roll)", sep < 0.05)
                }
            }
        }
    }

    @Test
    fun bundledCatalogCsvValidation() {
        val catalog = loadBundledCatalog()

        // Stars validation
        assertTrue("Expected >= 300 stars, found ${catalog.stars.size}", catalog.stars.size >= 300)
        assertEquals("Duplicate star IDs detected", catalog.stars.size, catalog.starsById.size)
        for (star in catalog.stars) {
            assertTrue("Star ${star.id} RA out of bounds: ${star.raHoursJ2000}", star.raHoursJ2000 in 0.0..24.0 && star.raHoursJ2000 < 24.0)
            assertTrue("Star ${star.id} Dec out of bounds: ${star.decDegJ2000}", star.decDegJ2000 in -90.0..90.0)
        }

        // Spot-check Betelgeuse and Rigel against verified J2000 coordinates
        val betelgeuse = catalog.stars.firstOrNull { it.name.equals("Betelgeuse", ignoreCase = true) }
        assertNotNull("Betelgeuse missing from catalog", betelgeuse)
        val betSep = SkyAstronomyMath.angularSeparationDeg(
            betelgeuse!!.raHoursJ2000, betelgeuse.decDegJ2000, 5.91953, 7.40706
        )
        assertTrue("Betelgeuse J2000 mismatch $betSep deg", betSep < 0.05)

        val rigel = catalog.stars.firstOrNull { it.name.equals("Rigel", ignoreCase = true) }
        assertNotNull("Rigel missing from catalog", rigel)
        val rigelSep = SkyAstronomyMath.angularSeparationDeg(
            rigel!!.raHoursJ2000, rigel.decDegJ2000, 5.24230, -8.20164
        )
        assertTrue("Rigel J2000 mismatch $rigelSep deg", rigelSep < 0.05)

        // Constellations validation: all 88 IAU constellations + every line endpoint exists in starsById
        assertEquals("Expected all 88 IAU constellations", 88, catalog.constellations.size)
        assertEquals("Duplicate constellation abbreviations", 88, catalog.constellationsByAbbr.size)
        for (con in catalog.constellations) {
            assertTrue("Con ${con.abbr} RA out of bounds", con.labelRaHoursJ2000 in 0.0..24.0 && con.labelRaHoursJ2000 < 24.0)
            assertTrue("Con ${con.abbr} Dec out of bounds", con.labelDecDegJ2000 in -90.0..90.0)
            for ((a, b) in con.lines) {
                assertTrue("Constellation ${con.abbr} line endpoint $a missing in stars catalog", catalog.starsById.containsKey(a))
                assertTrue("Constellation ${con.abbr} line endpoint $b missing in stars catalog", catalog.starsById.containsKey(b))
            }
        }

        // DSOs validation: all 110 Messier objects M1..M110 + no duplicates
        assertTrue("Expected >= 110 DSOs, found ${catalog.dsos.size}", catalog.dsos.size >= 110)
        val dsoIds = catalog.dsos.map { it.id }.toSet()
        assertEquals("Duplicate DSO IDs detected", catalog.dsos.size, dsoIds.size)
        for (m in 1..110) {
            assertTrue("Missing Messier object M$m", dsoIds.contains("M$m"))
        }
        val m1 = catalog.dsos.first { it.id == "M1" }
        assertEquals(22.0145, m1.decDegJ2000, 0.1)
        for (dso in catalog.dsos) {
            assertTrue("DSO ${dso.id} RA out of bounds", dso.raHoursJ2000 in 0.0..24.0 && dso.raHoursJ2000 < 24.0)
            assertTrue("DSO ${dso.id} Dec out of bounds", dso.decDegJ2000 in -90.0..90.0)
        }

        // Meteor showers validation
        assertTrue("Expected >= 10 meteor showers", catalog.meteorShowers.size >= 10)
        for (sh in catalog.meteorShowers) {
            assertTrue("Shower ${sh.id} peakMonth invalid", sh.peakMonth in 1..12)
            assertTrue("Shower ${sh.id} peakDay invalid", sh.peakDay in 1..31)
            assertTrue("Shower ${sh.id} RA out of bounds", sh.raHoursJ2000 in 0.0..24.0 && sh.raHoursJ2000 < 24.0)
            assertTrue("Shower ${sh.id} Dec out of bounds", sh.decDegJ2000 in -90.0..90.0)
        }

        // Verify Indian traditional mappings reference real catalog IDs
        for (starId in SkyIndianNames.starNamesById.keys) {
            assertTrue("Indian star mapping $starId missing from stars_v1.csv", catalog.starsById.containsKey(starId))
        }
        for (abbr in SkyIndianNames.constellationNamesByAbbr.keys) {
            assertTrue("Indian constellation mapping $abbr missing from constellations_v1.csv", catalog.constellationsByAbbr.containsKey(abbr))
        }
    }

    @Test
    fun searchFindsIndianAndEnglishNames() {
        val catalog = loadBundledCatalog()
        val now = utcMillis(2025, 11, 15, 20, 0)

        val saptarishi = SkyProjectionAndEvents.searchTargets("Saptarishi", catalog, now)
        assertTrue("Search should find Saptarishi", saptarishi.isNotEmpty())
        assertTrue(
            "Saptarishi should match Ursa Major or Big Dipper stars",
            saptarishi.any { it.constellationAbbr == "UMa" || it.id == "con_UMa" }
        )

        val dhruva = SkyProjectionAndEvents.searchTargets("Dhruva", catalog, now)
        assertTrue("Search should find Dhruva (Polaris)", dhruva.any { it.englishName.equals("Polaris", ignoreCase = true) })

        val sirius = SkyProjectionAndEvents.searchTargets("Sirius", catalog, now)
        assertTrue("Search should find Sirius", sirius.any { it.englishName.equals("Sirius", ignoreCase = true) })

        val rohini = SkyProjectionAndEvents.searchTargets("Rohini", catalog, now)
        assertTrue("Search should find Rohini (Aldebaran)", rohini.any { it.englishName.equals("Aldebaran", ignoreCase = true) })

        val m31 = SkyProjectionAndEvents.searchTargets("M31", catalog, now)
        assertTrue("Search should find M31", m31.any { it.id == "dso_M31" })

        val jupiter = SkyProjectionAndEvents.searchTargets("Jupiter", catalog, now)
        assertTrue("Search should find Jupiter", jupiter.any { it.id == "planet_jupiter" })
    }

    @Test
    fun eventScannerFindsMoonPhasesInOrderWithSynodicSpacing() {
        val catalog = loadBundledCatalog()
        val start = utcMillis(2025, 1, 1, 0, 0)
        val events = SkyProjectionAndEvents.scanUpcomingEvents(start, catalog, daysAhead = 95)

        val moonPhases = events.filter { it.type == SkyProjectionAndEvents.SkyEventType.MOON_PHASE }
        assertTrue("Expected at least 11 moon quarter phases in 95 days, got ${moonPhases.size}", moonPhases.size >= 11)

        val expectedCycle = listOf("New Moon", "First Quarter Moon", "Full Moon", "Last Quarter Moon")
        for (i in 1 until moonPhases.size) {
            val prevIdx = expectedCycle.indexOf(moonPhases[i - 1].title)
            val curIdx = expectedCycle.indexOf(moonPhases[i].title)
            assertTrue("Unknown moon phase title: ${moonPhases[i].title}", prevIdx >= 0 && curIdx >= 0)
            assertEquals("Moon phases out of order at index $i", (prevIdx + 1) % 4, curIdx)

            val deltaDays = (moonPhases[i].timeMillis - moonPhases[i - 1].timeMillis) / 86_400_000.0
            assertTrue("Quarter spacing $deltaDays days out of range", deltaDays in 5.5..9.5)
        }

        // Check full-to-full (same phase) synodic month spacing (~29.53 +/- 1.0 days)
        val fullMoons = moonPhases.filter { it.title == "Full Moon" }
        assertTrue("Expected at least 3 Full Moons in 95 days", fullMoons.size >= 3)
        for (i in 1 until fullMoons.size) {
            val synodicDays = (fullMoons[i].timeMillis - fullMoons[i - 1].timeMillis) / 86_400_000.0
            assertEquals(29.53, synodicDays, 1.0)
        }
    }
}
