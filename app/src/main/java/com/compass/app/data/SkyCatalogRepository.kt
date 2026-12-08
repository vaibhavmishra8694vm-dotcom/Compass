package com.compass.app.data

import android.content.Context
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyPlanetEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class SkyStar(
    val id: Int,
    val name: String,
    val bayer: String,
    val constellationAbbr: String,
    val raHoursJ2000: Double,
    val decDegJ2000: Double,
    val magnitude: Double,
    val bv: Double,
    val spectralType: String,
    val distanceLy: Double,
    val unitVec: SkyAstronomyMath.Vec3,
    val argbColor: Int
)

data class SkyConstellation(
    val abbr: String,
    val name: String,
    val labelRaHoursJ2000: Double,
    val labelDecDegJ2000: Double,
    val labelUnitVec: SkyAstronomyMath.Vec3,
    val lines: List<Pair<Int, Int>>
)

enum class SkyDsoType(val code: String, val label: String) {
    GALAXY("GX", "Galaxy"),
    GLOBULAR_CLUSTER("GC", "Globular Cluster"),
    OPEN_CLUSTER("OC", "Open Cluster"),
    EMISSION_NEBULA("EN", "Nebula"),
    PLANETARY_NEBULA("PN", "Planetary Nebula"),
    SUPERNOVA_REMNANT("SN", "Supernova Remnant"),
    ASTERISM("AS", "Star Cloud / Asterism");

    companion object {
        fun fromCode(code: String): SkyDsoType =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: OPEN_CLUSTER
    }
}

data class SkyDso(
    val id: String,
    val name: String,
    val type: SkyDsoType,
    val constellationAbbr: String,
    val raHoursJ2000: Double,
    val decDegJ2000: Double,
    val magnitude: Double,
    val unitVec: SkyAstronomyMath.Vec3
) {
    val displayName: String
        get() = if (name.isBlank()) id else "$id · $name"
}

data class SkyMeteorShower(
    val id: String,
    val name: String,
    val peakMonth: Int,
    val peakDay: Int,
    val startMonth: Int,
    val startDay: Int,
    val endMonth: Int,
    val endDay: Int,
    val raHoursJ2000: Double,
    val decDegJ2000: Double,
    val zhr: Int,
    val speedKms: Int,
    val unitVec: SkyAstronomyMath.Vec3
) {
    /** Returns true if the given 1-based month/day falls inside the shower's active window. */
    fun isActiveOn(month: Int, day: Int): Boolean {
        val current = month * 100 + day
        val start = startMonth * 100 + startDay
        val end = endMonth * 100 + endDay
        return if (start <= end) {
            current in start..end
        } else {
            // Year-wrapping showers (e.g. Quadrantids Dec 28 - Jan 12)
            current >= start || current <= end
        }
    }
}

data class SkyCatalog(
    val stars: List<SkyStar>,
    val starsById: Map<Int, SkyStar>,
    val constellations: List<SkyConstellation>,
    val constellationsByAbbr: Map<String, SkyConstellation>,
    val dsos: List<SkyDso>,
    val meteorShowers: List<SkyMeteorShower>,
    val milkyWayCenter: List<SkyAstronomyMath.Vec3>,
    val milkyWayNorthEdge: List<SkyAstronomyMath.Vec3>,
    val milkyWaySouthEdge: List<SkyAstronomyMath.Vec3>,
    val eclipticRing: List<SkyAstronomyMath.Vec3>,
    val equatorRing: List<SkyAstronomyMath.Vec3>
)

/**
 * Verified Indian / traditional astronomical names (Saptarishi, Dhruva, Agastya, Vyadha,
 * 27 Nakshatras + Abhijit, 12 Rashis, Trishanku, Navagraha).
 *
 * All entries map exclusively to verified star IDs and constellation abbreviations present
 * in the bundled offline catalogs. String keys also exist in strings.xml for localization.
 */
object SkyIndianNames {

    data class TraditionalName(
        val primary: String,
        val subtitle: String? = null,
        val aliases: List<String> = emptyList()
    )

    // Verified star ID -> Indian / Vedic name (Nakshatra yogataras + Saptarishi + famous stars)
    val starNamesById: Map<Int, TraditionalName> = mapOf(
        // Famous traditional stars
        47 to TraditionalName("Dhruva", "Pole Star", listOf("Dhruva Tara", "Polaris")),
        2 to TraditionalName("Agastya", "Canopus"),
        1 to TraditionalName("Vyadha", "Mrigavyadha / Lubdhaka", listOf("Mrigavyadha", "Lubdhaka")),
        // Saptarishi (7 Big Dipper stars + Arundhati)
        33 to TraditionalName("Kratu", "Saptarishi", listOf("Saptarishi")),
        77 to TraditionalName("Pulaha", "Saptarishi", listOf("Saptarishi")),
        81 to TraditionalName("Pulastya", "Saptarishi", listOf("Saptarishi")),
        196 to TraditionalName("Atri", "Saptarishi", listOf("Saptarishi")),
        32 to TraditionalName("Angiras", "Saptarishi", listOf("Saptarishi")),
        71 to TraditionalName("Vasishtha", "Saptarishi", listOf("Saptarishi", "Vashistha")),
        38 to TraditionalName("Marichi", "Saptarishi", listOf("Saptarishi")),
        206 to TraditionalName("Arundhati", "Saptarishi companion", listOf("Saptarishi")),
        // 27 Nakshatra yogataras (+ Abhijit)
        100 to TraditionalName("Ashwini", "Nakshatra 1", listOf("Asvini")),
        294 to TraditionalName("Bharani", "Nakshatra 2"),
        123 to TraditionalName("Krittika", "Nakshatra 3", listOf("Kritika")),
        14 to TraditionalName("Rohini", "Nakshatra 4"),
        211 to TraditionalName("Mrigashirsha", "Nakshatra 5", listOf("Mrigashira")),
        9 to TraditionalName("Ardra", "Nakshatra 6"),
        17 to TraditionalName("Punarvasu", "Nakshatra 7"),
        297 to TraditionalName("Pushya", "Nakshatra 8"),
        364 to TraditionalName("Ashlesha", "Nakshatra 9"),
        21 to TraditionalName("Magha", "Nakshatra 10"),
        92 to TraditionalName("Purva Phalguni", "Nakshatra 11"),
        61 to TraditionalName("Uttara Phalguni", "Nakshatra 12"),
        139 to TraditionalName("Hasta", "Nakshatra 13"),
        16 to TraditionalName("Chitra", "Nakshatra 14"),
        4 to TraditionalName("Swati", "Nakshatra 15", listOf("Svati")),
        112 to TraditionalName("Vishakha", "Nakshatra 16"),
        73 to TraditionalName("Anuradha", "Nakshatra 17"),
        15 to TraditionalName("Jyeshtha", "Nakshatra 18", listOf("Jyestha")),
        25 to TraditionalName("Mula", "Nakshatra 19", listOf("Moola")),
        101 to TraditionalName("Purva Ashadha", "Nakshatra 20"),
        51 to TraditionalName("Uttara Ashadha", "Nakshatra 21"),
        5 to TraditionalName("Abhijit", "Traditional 28th Nakshatra"),
        12 to TraditionalName("Shravana", "Nakshatra 22", listOf("Sravana")),
        336 to TraditionalName("Dhanishtha", "Nakshatra 23", listOf("Dhanishta")),
        273 to TraditionalName("Shatabhisha", "Nakshatra 24", listOf("Shatataraka")),
        87 to TraditionalName("Purva Bhadrapada", "Nakshatra 25"),
        124 to TraditionalName("Uttara Bhadrapada", "Nakshatra 26"),
        289 to TraditionalName("Revati", "Nakshatra 27")
    )

    // 12 Rashis + iconic traditional constellation names
    val constellationNamesByAbbr: Map<String, TraditionalName> = mapOf(
        "Ari" to TraditionalName("Mesha", "Rashi 1"),
        "Tau" to TraditionalName("Vrishabha", "Rashi 2"),
        "Gem" to TraditionalName("Mithuna", "Rashi 3"),
        "Cnc" to TraditionalName("Karka", "Rashi 4", listOf("Karkata")),
        "Leo" to TraditionalName("Simha", "Rashi 5"),
        "Vir" to TraditionalName("Kanya", "Rashi 6"),
        "Lib" to TraditionalName("Tula", "Rashi 7"),
        "Sco" to TraditionalName("Vrishchika", "Rashi 8"),
        "Sgr" to TraditionalName("Dhanu", "Rashi 9", listOf("Dhanus")),
        "Cap" to TraditionalName("Makara", "Rashi 10"),
        "Aqr" to TraditionalName("Kumbha", "Rashi 11"),
        "Psc" to TraditionalName("Meena", "Rashi 12", listOf("Mina")),
        "UMa" to TraditionalName("Saptarishi", "Great Bear", listOf("Saptarshi", "Big Dipper")),
        "UMi" to TraditionalName("Dhruva Matsya", "Little Bear"),
        "Cru" to TraditionalName("Trishanku", "Southern Cross"),
        "Ori" to TraditionalName("Mriga", "Kalpurush", listOf("Kalpurush", "Kalapurusha"))
    )

    val dsoNamesById: Map<String, TraditionalName> = mapOf(
        "M45" to TraditionalName("Krittika", "Seven Sisters")
    )

    val planetNames: Map<SkyPlanetEngine.PlanetId, TraditionalName> = mapOf(
        SkyPlanetEngine.PlanetId.MERCURY to TraditionalName("Budha"),
        SkyPlanetEngine.PlanetId.VENUS to TraditionalName("Shukra"),
        SkyPlanetEngine.PlanetId.MARS to TraditionalName("Mangala", aliases = listOf("Mangal")),
        SkyPlanetEngine.PlanetId.JUPITER to TraditionalName("Brihaspati", aliases = listOf("Guru")),
        SkyPlanetEngine.PlanetId.SATURN to TraditionalName("Shani"),
        SkyPlanetEngine.PlanetId.URANUS to TraditionalName("Aruna"),
        SkyPlanetEngine.PlanetId.NEPTUNE to TraditionalName("Varuna")
    )

    val sunName = TraditionalName("Surya", aliases = listOf("Ravi"))
    val moonName = TraditionalName("Chandra", aliases = listOf("Soma"))

    fun formatLabel(
        english: String,
        indian: String?,
        mode: SkyNamesLanguage
    ): String {
        if (indian.isNullOrBlank()) return english
        return when (mode) {
            SkyNamesLanguage.ENGLISH -> english
            SkyNamesLanguage.INDIAN -> indian
            SkyNamesLanguage.BOTH -> if (indian.equals(english, ignoreCase = true)) {
                english
            } else {
                "$english ($indian)"
            }
        }
    }
}

/**
 * Loads and caches bundled offline astronomy catalogs from `assets/sky/`.
 * Also exposes pure [parseCatalog] for deterministic JVM unit tests.
 */
object SkyCatalogRepository {

    private const val STARS_ASSET = "sky/stars_v1.csv"
    private const val CONSTELLATIONS_ASSET = "sky/constellations_v1.csv"
    private const val DSOS_ASSET = "sky/messier_v1.csv"
    private const val METEOR_SHOWERS_ASSET = "sky/meteor_showers_v1.csv"

    @Volatile
    private var cachedCatalog: SkyCatalog? = null

    suspend fun loadCatalog(context: Context): SkyCatalog {
        cachedCatalog?.let { return it }
        return withContext(Dispatchers.IO) {
            cachedCatalog?.let { return@withContext it }
            val appCtx = context.applicationContext
            val starsLines = readAssetLines(appCtx, STARS_ASSET)
            val conLines = readAssetLines(appCtx, CONSTELLATIONS_ASSET)
            val dsoLines = readAssetLines(appCtx, DSOS_ASSET)
            val meteorLines = readAssetLines(appCtx, METEOR_SHOWERS_ASSET)
            parseCatalog(starsLines, conLines, dsoLines, meteorLines).also {
                cachedCatalog = it
            }
        }
    }

    private fun readAssetLines(context: Context, assetPath: String): List<String> {
        return context.assets.open(assetPath).use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readLines()
        }
    }

    /** Pure parser suitable for both Android assets and JVM unit tests. */
    fun parseCatalog(
        starsLines: List<String>,
        constellationsLines: List<String>,
        dsosLines: List<String>,
        meteorShowerLines: List<String>
    ): SkyCatalog {
        val stars = parseStars(starsLines)
        val starsById = stars.associateBy { it.id }
        val constellations = parseConstellations(constellationsLines)
        val constellationsByAbbr = constellations.associateBy { it.abbr }
        val dsos = parseDsos(dsosLines)
        val showers = parseMeteorShowers(meteorShowerLines)

        val milkyCenter = SkyAstronomyMath.buildGalacticParallelVectors(0.0, 96)
        val milkyNorth = SkyAstronomyMath.buildGalacticParallelVectors(10.0, 96)
        val milkySouth = SkyAstronomyMath.buildGalacticParallelVectors(-10.0, 96)
        val ecliptic = SkyAstronomyMath.buildEclipticVectors(96)
        val equator = List(96) { idx ->
            SkyAstronomyMath.equatorialToUnitVec(idx * 24.0 / 96.0, 0.0)
        }

        return SkyCatalog(
            stars = stars,
            starsById = starsById,
            constellations = constellations,
            constellationsByAbbr = constellationsByAbbr,
            dsos = dsos,
            meteorShowers = showers,
            milkyWayCenter = milkyCenter,
            milkyWayNorthEdge = milkyNorth,
            milkyWaySouthEdge = milkySouth,
            eclipticRing = ecliptic,
            equatorRing = equator
        )
    }

    private fun parseStars(lines: List<String>): List<SkyStar> {
        val result = ArrayList<SkyStar>(lines.size)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(',')
            if (parts.size < 10) continue
            val id = parts[0].trim().toIntOrNull() ?: continue
            val name = parts[1].trim()
            val bayer = parts[2].trim()
            val con = parts[3].trim()
            val raH = parts[4].trim().toDoubleOrNull() ?: continue
            val decDeg = parts[5].trim().toDoubleOrNull() ?: continue
            val mag = parts[6].trim().toDoubleOrNull() ?: continue
            val bv = parts[7].trim().toDoubleOrNull() ?: 0.0
            val sp = parts[8].trim()
            val distLy = parts[9].trim().toDoubleOrNull() ?: 0.0
            if (raH < 0.0 || raH >= 24.0 || decDeg < -90.0 || decDeg > 90.0) continue

            result.add(
                SkyStar(
                    id = id,
                    name = name,
                    bayer = bayer,
                    constellationAbbr = con,
                    raHoursJ2000 = raH,
                    decDegJ2000 = decDeg,
                    magnitude = mag,
                    bv = bv,
                    spectralType = sp,
                    distanceLy = distLy,
                    unitVec = SkyAstronomyMath.equatorialToUnitVec(raH, decDeg),
                    argbColor = SkyAstronomyMath.bvToArgb(bv)
                )
            )
        }
        return result
    }

    private fun parseConstellations(lines: List<String>): List<SkyConstellation> {
        val result = ArrayList<SkyConstellation>(90)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(',')
            if (parts.size < 4) continue
            val abbr = parts[0].trim()
            val name = parts[1].trim()
            val raH = parts[2].trim().toDoubleOrNull() ?: continue
            val decDeg = parts[3].trim().toDoubleOrNull() ?: continue
            val pairsRaw = if (parts.size >= 5) parts[4].trim() else ""
            val pairs = if (pairsRaw.isEmpty()) {
                emptyList()
            } else {
                pairsRaw.split(';').mapNotNull { seg ->
                    val endpoints = seg.split('-')
                    if (endpoints.size == 2) {
                        val a = endpoints[0].trim().toIntOrNull()
                        val b = endpoints[1].trim().toIntOrNull()
                        if (a != null && b != null) a to b else null
                    } else {
                        null
                    }
                }
            }
            result.add(
                SkyConstellation(
                    abbr = abbr,
                    name = name,
                    labelRaHoursJ2000 = raH,
                    labelDecDegJ2000 = decDeg,
                    labelUnitVec = SkyAstronomyMath.equatorialToUnitVec(raH, decDeg),
                    lines = pairs
                )
            )
        }
        return result
    }

    private fun parseDsos(lines: List<String>): List<SkyDso> {
        val result = ArrayList<SkyDso>(lines.size)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(',')
            if (parts.size < 7) continue
            val id = parts[0].trim()
            val name = parts[1].trim()
            val type = SkyDsoType.fromCode(parts[2])
            val con = parts[3].trim()
            val raH = parts[4].trim().toDoubleOrNull() ?: continue
            val decDeg = parts[5].trim().toDoubleOrNull() ?: continue
            val mag = parts[6].trim().toDoubleOrNull() ?: continue
            if (raH < 0.0 || raH >= 24.0 || decDeg < -90.0 || decDeg > 90.0) continue

            result.add(
                SkyDso(
                    id = id,
                    name = name,
                    type = type,
                    constellationAbbr = con,
                    raHoursJ2000 = raH,
                    decDegJ2000 = decDeg,
                    magnitude = mag,
                    unitVec = SkyAstronomyMath.equatorialToUnitVec(raH, decDeg)
                )
            )
        }
        return result
    }

    private fun parseMeteorShowers(lines: List<String>): List<SkyMeteorShower> {
        val result = ArrayList<SkyMeteorShower>(lines.size)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(',')
            if (parts.size < 12) continue
            val id = parts[0].trim()
            val name = parts[1].trim()
            val peakM = parts[2].trim().toIntOrNull() ?: continue
            val peakD = parts[3].trim().toIntOrNull() ?: continue
            val startM = parts[4].trim().toIntOrNull() ?: continue
            val startD = parts[5].trim().toIntOrNull() ?: continue
            val endM = parts[6].trim().toIntOrNull() ?: continue
            val endD = parts[7].trim().toIntOrNull() ?: continue
            val raH = parts[8].trim().toDoubleOrNull() ?: continue
            val decDeg = parts[9].trim().toDoubleOrNull() ?: continue
            val zhr = parts[10].trim().toIntOrNull() ?: 10
            val speed = parts[11].trim().toIntOrNull() ?: 35

            result.add(
                SkyMeteorShower(
                    id = id,
                    name = name,
                    peakMonth = peakM,
                    peakDay = peakD,
                    startMonth = startM,
                    startDay = startD,
                    endMonth = endM,
                    endDay = endD,
                    raHoursJ2000 = raH,
                    decDegJ2000 = decDeg,
                    zhr = zhr,
                    speedKms = speed,
                    unitVec = SkyAstronomyMath.equatorialToUnitVec(raH, decDeg)
                )
            )
        }
        return result
    }
}
