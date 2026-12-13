package com.compass.app.ui.sky

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.compass.app.data.AppSettings
import com.compass.app.data.SkyCatalog
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyCameraBasisEnu
import com.compass.app.utils.SkyPlanetEngine
import com.compass.app.utils.SkyProjectionAndEvents
import java.util.Calendar
import java.util.SimpleTimeZone
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class SkyViewMode {
    LOOK_AROUND,
    DOME,
}

enum class PoleFinderMode {
    NONE,
    POLARIS_NORTH,
    SOUTHERN_CROSS,
}

@Immutable
data class SkyRenderSnapshot(
    val timeMillis: Long,
    val jd: Double,
    val lstDeg: Double,
    val latDeg: Double,
    val lonDeg: Double,
    val matrix: SkyAstronomyMath.SkyTransformMatrix,
    val planets: List<SkyPlanetEngine.PlanetState>,
    val sun: SkyPlanetEngine.SunState,
    val moon: SkyPlanetEngine.MoonState,
    val month1Based: Int,
    val dayOfMonth: Int,
)

fun buildSkyRenderSnapshot(
    timeMillis: Long,
    latDeg: Double,
    lonDeg: Double,
): SkyRenderSnapshot = buildSkyRenderSnapshotWithDeltaT(
    timeMillis = timeMillis,
    latDeg = latDeg,
    lonDeg = lonDeg,
    utcOffsetMinutes = null,
)

/**
 * Builds a [SkyRenderSnapshot] using Delta T (TT = UT + ΔT) for Sun, Moon, and planetary ephemerides
 * while using UT for Earth rotation (GMST/LST/horizon matrix). Suitable for 1900–2100 historical skies.
 */
fun buildSkyRenderSnapshotWithDeltaT(
    timeMillis: Long,
    latDeg: Double,
    lonDeg: Double,
    utcOffsetMinutes: Int? = null,
): SkyRenderSnapshot {
    val jdUT = PlannerAstronomy.julianDateFromMillis(timeMillis)
    val jdTT = PlannerAstronomy.jdTTFromJdUT(jdUT)
    val lst = SkyAstronomyMath.lstDegrees(jdUT, lonDeg)
    val mat = SkyAstronomyMath.buildJ2000ToHorizontalMatrix(jdUT, latDeg, lonDeg)

    val planets = SkyPlanetEngine.PlanetId.entries.map { SkyPlanetEngine.computePlanet(it, jdTT) }

    val sunPos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, timeMillis, latDeg, lonDeg, 0.0, applyRefraction = false)
    val sunEcl = PlannerAstronomy.sunGeocentricEcliptic(jdTT)
    val sunDistAu = sunPos.distanceKm / 149_597_870.7
    val sun = SkyPlanetEngine.SunState(
        raHoursDate = sunPos.raHours,
        decDegDate = sunPos.decDeg,
        eclipticLongitudeDeg = sunEcl.apparentLongitudeDeg,
        distanceAu = sunDistAu,
        lightTimeMinutes = sunDistAu * SkyAstronomyMath.AU_IN_LIGHT_MINUTES,
    )

    val moonPos = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, timeMillis, latDeg, lonDeg, 0.0, applyRefraction = false)
    val moonEcl = PlannerAstronomy.moonGeocentricEcliptic(jdTT)
    val degToRad = PI / 180.0
    val dRa = (sunPos.raHours - moonPos.raHours) * 15.0 * degToRad
    val decS = sunPos.decDeg * degToRad
    val decM = moonPos.decDeg * degToRad
    val chiDeg = SkyAstronomyMath.normalizeDeg360(
        atan2(
            cos(decS) * sin(dRa),
            sin(decS) * cos(decM) - cos(decS) * sin(decM) * cos(dRa),
        ) * (180.0 / PI),
    )
    val moon = SkyPlanetEngine.MoonState(
        raHoursDate = moonPos.raHours,
        decDegDate = moonPos.decDeg,
        eclipticLongitudeDeg = moonEcl.apparentLongitudeDeg,
        distanceKm = moonPos.distanceKm,
        phaseFraction = moonPos.phaseFraction,
        illuminationPercent = (moonPos.illuminationFraction * 100.0).toInt().coerceIn(0, 100),
        isWaxing = moonPos.isWaxing,
        brightLimbPositionAngleDeg = chiDeg,
    )

    val tz = if (utcOffsetMinutes != null) {
        SimpleTimeZone(utcOffsetMinutes * 60_000, "UTC")
    } else {
        TimeZone.getDefault()
    }
    val cal = Calendar.getInstance(tz).apply { this.timeInMillis = timeMillis }
    return SkyRenderSnapshot(
        timeMillis = timeMillis,
        jd = jdUT,
        lstDeg = lst,
        latDeg = latDeg,
        lonDeg = lonDeg,
        matrix = mat,
        planets = planets,
        sun = sun,
        moon = moon,
        month1Based = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
    )
}

/**
 * 60 fps allocation-light planetarium Canvas supporting Dome & Stereographic Look-Around modes,
 * Night Vision Red palette, optional transparent AR overlay, drag pan, pinch zoom (10..120 deg),
 * hit-testing, 24h trajectory path, Find-It arrow & <2 deg green lock ring, and Pole Finder guides.
 */
@Composable
fun SkyCanvasView(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    settings: AppSettings,
    viewMode: SkyViewMode,
    cameraBasis: SkyCameraBasisEnu,
    domeNorthAzDeg: Double,
    fovDeg: Double,
    isArOverlay: Boolean,
    selectedTarget: SkyProjectionAndEvents.SkyTarget?,
    findTarget: SkyProjectionAndEvents.SkyTarget?,
    pathPoints: List<SkyProjectionAndEvents.SkyPathPoint>,
    poleFinderMode: PoleFinderMode,
    onManualPanZoom: (deltaAzDeg: Double, deltaAltDeg: Double, newFovDeg: Double) -> Unit,
    onObjectTapped: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestCatalog by rememberUpdatedState(catalog)
    val latestSnapshot by rememberUpdatedState(snapshot)
    val latestSettings by rememberUpdatedState(settings)
    val latestViewMode by rememberUpdatedState(viewMode)
    val latestCameraBasis by rememberUpdatedState(cameraBasis)
    val latestDomeNorthAz by rememberUpdatedState(domeNorthAzDeg)
    val latestFov by rememberUpdatedState(fovDeg)
    val latestFindTarget by rememberUpdatedState(findTarget)
    val latestSelected by rememberUpdatedState(selectedTarget)
    val latestPath by rememberUpdatedState(pathPoints)
    val latestPoleFinder by rememberUpdatedState(poleFinderMode)
    val latestOnManualPanZoom by rememberUpdatedState(onManualPanZoom)
    val latestOnObjectTapped by rememberUpdatedState(onObjectTapped)

    val resources = remember { SkyCanvasResources() }
    val redMode = settings.skyNightVisionRed

    val bgModifier = if (isArOverlay) {
        modifier.fillMaxSize()
    } else if (redMode) {
        modifier.fillMaxSize().background(Color(0xFF070000))
    } else {
        modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color(0xFF020612), Color(0xFF071229), Color(0xFF0D1D3A)),
            ),
        )
    }

    Canvas(
        modifier = bgModifier
            .testTag("sky_map_canvas")
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val curFov = latestFov
                    val newFov = (curFov / zoom.toDouble()).coerceIn(10.0, 120.0)
                    val w = size.width.coerceAtLeast(1).toDouble()
                    val degPerPx = curFov / w
                    if (latestViewMode == SkyViewMode.DOME) {
                        val dAz = -pan.x * 0.25
                        latestOnManualPanZoom(dAz, 0.0, newFov)
                    } else {
                        val dAz = -pan.x * degPerPx
                        val dAlt = pan.y * degPerPx
                        latestOnManualPanZoom(dAz, dAlt, newFov)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val hit = hitTestSkyObject(
                        tap = offset,
                        width = size.width.toFloat(),
                        height = size.height.toFloat(),
                        catalog = latestCatalog,
                        snapshot = latestSnapshot,
                        settings = latestSettings,
                        viewMode = latestViewMode,
                        cameraBasis = latestCameraBasis,
                        domeNorthAzDeg = latestDomeNorthAz,
                        fovDeg = latestFov,
                    )
                    if (hit != null) {
                        latestOnObjectTapped(hit)
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val snap = latestSnapshot
        val cat = latestCatalog
        val cfg = latestSettings
        val mode = latestViewMode
        val basis = latestCameraBasis
        val isRed = cfg.skyNightVisionRed

        val camera = if (mode == SkyViewMode.LOOK_AROUND) {
            SkyProjectionAndEvents.StereographicCamera.fromBasisEnu(
                basisEnu = basis,
                fovDeg = latestFov,
                width = w,
                height = h,
            )
        } else null

        fun projectAzAlt(az: Double, alt: Double, out: FloatArray, margin: Float = 80f): Boolean {
            return if (camera != null) {
                camera.projectAzAlt(az, alt, out, margin)
            } else {
                SkyProjectionAndEvents.projectDome(az, alt, w, h, latestDomeNorthAz, out)
            }
        }

        if (mode == SkyViewMode.DOME && !isArOverlay) {
            val domeR = SkyProjectionAndEvents.domeRadius(w, h)
            drawCircle(
                color = if (isRed) Color(0xFF140202) else Color(0xFF061026),
                radius = domeR,
                center = Offset(w * 0.5f, h * 0.5f),
            )
        }

        drawSkyGridAndBands(
            cat = cat,
            snap = snap,
            cfg = cfg,
            mode = mode,
            fovDeg = latestFov,
            isArOverlay = isArOverlay,
            res = resources,
            project = ::projectAzAlt,
        )
        drawSkyConstellationsAndStars(
            cat = cat,
            snap = snap,
            cfg = cfg,
            mode = mode,
            res = resources,
            project = ::projectAzAlt,
        )
        drawSkyDsosMeteorsAndHorizon(
            cat = cat,
            snap = snap,
            cfg = cfg,
            mode = mode,
            centerAltDeg = basis.forward.elevationDeg(),
            fovDeg = latestFov,
            isArOverlay = isArOverlay,
            res = resources,
            project = ::projectAzAlt,
        )
        drawSkySolarSystemAndGuidance(
            cat = cat,
            snap = snap,
            cfg = cfg,
            mode = mode,
            camera = camera,
            selectedTarget = latestSelected,
            findTarget = latestFindTarget,
            pathPoints = latestPath,
            poleFinderMode = latestPoleFinder,
            res = resources,
            project = ::projectAzAlt,
        )
    }
}
