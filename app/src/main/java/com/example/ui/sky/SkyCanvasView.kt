package com.example.ui.sky

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.example.data.AppSettings
import com.example.data.SkyCatalog
import com.example.data.SkyDsoType
import com.example.data.SkyIndianNames
import com.example.data.SkyLabelDensity
import com.example.utils.SkyAstronomyMath
import com.example.utils.SkyPlanetEngine
import com.example.utils.SkyProjectionAndEvents
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SkyViewMode {
    LOOK_AROUND,
    DOME
}

enum class PoleFinderMode {
    NONE,
    POLARIS_NORTH,
    SOUTHERN_CROSS
}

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
    val dayOfMonth: Int
)

fun buildSkyRenderSnapshot(
    timeMillis: Long,
    latDeg: Double,
    lonDeg: Double
): SkyRenderSnapshot {
    val jd = SkyAstronomyMath.julianDate(timeMillis)
    val lst = SkyAstronomyMath.lstDegrees(jd, lonDeg)
    val mat = SkyAstronomyMath.buildJ2000ToHorizontalMatrix(jd, latDeg, lonDeg)
    val cal = Calendar.getInstance(TimeZone.getDefault()).apply { this.timeInMillis = timeMillis }
    return SkyRenderSnapshot(
        timeMillis = timeMillis,
        jd = jd,
        lstDeg = lst,
        latDeg = latDeg,
        lonDeg = lonDeg,
        matrix = mat,
        planets = SkyPlanetEngine.computeAllPlanets(timeMillis),
        sun = SkyPlanetEngine.computeSun(timeMillis),
        moon = SkyPlanetEngine.computeMoon(timeMillis),
        month1Based = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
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
    centerAzDeg: Double,
    centerAltDeg: Double,
    rollDeg: Double,
    fovDeg: Double,
    isArOverlay: Boolean,
    selectedTarget: SkyProjectionAndEvents.SkyTarget?,
    findTarget: SkyProjectionAndEvents.SkyTarget?,
    pathPoints: List<SkyProjectionAndEvents.SkyPathPoint>,
    poleFinderMode: PoleFinderMode,
    onManualPanZoom: (deltaAzDeg: Double, deltaAltDeg: Double, newFovDeg: Double) -> Unit,
    onObjectTapped: (SkyProjectionAndEvents.SkyTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestCatalog by rememberUpdatedState(catalog)
    val latestSnapshot by rememberUpdatedState(snapshot)
    val latestSettings by rememberUpdatedState(settings)
    val latestViewMode by rememberUpdatedState(viewMode)
    val latestCenterAz by rememberUpdatedState(centerAzDeg)
    val latestCenterAlt by rememberUpdatedState(centerAltDeg)
    val latestRoll by rememberUpdatedState(rollDeg)
    val latestFov by rememberUpdatedState(fovDeg)
    val latestFindTarget by rememberUpdatedState(findTarget)
    val latestSelected by rememberUpdatedState(selectedTarget)
    val latestPath by rememberUpdatedState(pathPoints)
    val latestPoleFinder by rememberUpdatedState(poleFinderMode)

    // Reusable scratch buffers (zero allocation inside Canvas onDraw)
    val xy = remember { FloatArray(2) }
    val xy2 = remember { FloatArray(2) }
    val azAlt = remember { DoubleArray(2) }
    val azAlt2 = remember { DoubleArray(2) }
    val scratchPath = remember { Path() }

    val starLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }
    val conLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 28f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val planetLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val cardinalPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val smallGridPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }

    val redMode = settings.skyNightVisionRed

    val bgModifier = if (isArOverlay) {
        modifier.fillMaxSize()
    } else if (redMode) {
        modifier.fillMaxSize().background(Color(0xFF070000))
    } else {
        modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color(0xFF020612), Color(0xFF071229), Color(0xFF0D1D3A))
            )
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
                        onManualPanZoom(dAz, 0.0, newFov)
                    } else {
                        val dAz = -pan.x * degPerPx
                        val dAlt = pan.y * degPerPx
                        onManualPanZoom(dAz, dAlt, newFov)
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
                        centerAzDeg = latestCenterAz,
                        centerAltDeg = latestCenterAlt,
                        rollDeg = latestRoll,
                        fovDeg = latestFov
                    )
                    if (hit != null) {
                        onObjectTapped(hit)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val snap = latestSnapshot
        val cat = latestCatalog
        val cfg = latestSettings
        val mode = latestViewMode
        val isRed = cfg.skyNightVisionRed

        val camera = if (mode == SkyViewMode.LOOK_AROUND) {
            SkyProjectionAndEvents.StereographicCamera(
                centerAzDeg = latestCenterAz,
                centerAltDeg = latestCenterAlt,
                fovDeg = latestFov,
                rollDeg = latestRoll,
                width = w,
                height = h
            )
        } else null

        fun projectAzAlt(az: Double, alt: Double, out: FloatArray, margin: Float = 80f): Boolean {
            return if (camera != null) {
                camera.projectAzAlt(az, alt, out, margin)
            } else {
                SkyProjectionAndEvents.projectDome(az, alt, w, h, latestCenterAz, out)
            }
        }

        // Helper colors honoring Night Vision Red mode
        fun nightTint(normal: Color, redAlpha: Float = normal.alpha): Color =
            if (isRed) Color(0.85f, 0.08f, 0.08f, redAlpha) else normal

        val lineConstellationColor = nightTint(Color(0x557BB2FF), 0.38f)
        val gridAltAzColor = nightTint(Color(0x288ECAE6), 0.20f)
        val gridRaDecColor = nightTint(Color(0x28A78BFA), 0.20f)
        val equatorColor = nightTint(Color(0x6638BDF8), 0.40f)
        val eclipticColor = nightTint(Color(0x88FBBF24), 0.45f)
        val horizonStrokeColor = nightTint(Color(0xAA4FD1C5), 0.55f)
        val groundFillColor = if (isArOverlay) {
            Color(0x33000000)
        } else if (isRed) {
            Color(0xCC120101)
        } else {
            Color(0xBF050A14)
        }

        val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

        // Dome outer circle boundary
        if (mode == SkyViewMode.DOME && !isArOverlay) {
            val domeR = SkyProjectionAndEvents.domeRadius(w, h)
            drawCircle(
                color = if (isRed) Color(0xFF140202) else Color(0xFF061026),
                radius = domeR,
                center = Offset(w * 0.5f, h * 0.5f)
            )
        }

        // 1. Milky Way Band (mathematical galactic plane +/-10 deg)
        if (cfg.skyShowMilkyWay && !isArOverlay) {
            val mwOuter = nightTint(Color(0x168FB8FF), 0.10f)
            val mwCore = nightTint(Color(0x20BBD6FF), 0.14f)
            drawClosedCelestialBand(
                vectors = cat.milkyWayCenter,
                snap = snap,
                azAltBuf = azAlt,
                xyBuf = xy,
                xy2Buf = xy2,
                color = mwCore,
                strokeWidth = if (mode == SkyViewMode.DOME) 26f else (46f * (65f / latestFov.toFloat()).coerceIn(0.6f, 2.2f)),
                project = ::projectAzAlt
            )
            drawClosedCelestialBand(
                vectors = cat.milkyWayNorthEdge,
                snap = snap,
                azAltBuf = azAlt,
                xyBuf = xy,
                xy2Buf = xy2,
                color = mwOuter,
                strokeWidth = 14f,
                project = ::projectAzAlt
            )
            drawClosedCelestialBand(
                vectors = cat.milkyWaySouthEdge,
                snap = snap,
                azAltBuf = azAlt,
                xyBuf = xy,
                xy2Buf = xy2,
                color = mwOuter,
                strokeWidth = 14f,
                project = ::projectAzAlt
            )
        }

        // 2. Alt/Az Grid
        if (cfg.skyShowAltAzGrid) {
            for (altStep in listOf(0.0, 30.0, 60.0)) {
                drawAzimuthRing(altStep, gridAltAzColor, 1.5f, null, xy, xy2, ::projectAzAlt)
            }
            for (azStep in 0 until 360 step 30) {
                var prevOk = false
                for (alt in 0..90 step 10) {
                    val ok = projectAzAlt(azStep.toDouble(), alt.toDouble(), xy, 120f)
                    if (ok && prevOk && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.6f) {
                        drawLine(gridAltAzColor, Offset(xy2[0], xy2[1]), Offset(xy[0], xy[1]), strokeWidth = 1.4f)
                    }
                    xy2[0] = xy[0]; xy2[1] = xy[1]
                    prevOk = ok
                }
            }
        }

        // 3. RA/Dec Grid
        if (cfg.skyShowRaDecGrid) {
            for (dec in listOf(-60.0, -30.0, 30.0, 60.0)) {
                var prevOk = false
                for (i in 0..48) {
                    val raH = i * 0.5
                    val hor = SkyAstronomyMath.equatorialToHorizontal(raH, dec, snap.latDeg, snap.lstDeg, false)
                    val ok = projectAzAlt(hor.azimuthDeg, hor.altitudeDeg, xy, 120f)
                    if (ok && prevOk && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.5f) {
                        drawLine(gridRaDecColor, Offset(xy2[0], xy2[1]), Offset(xy[0], xy[1]), strokeWidth = 1.3f)
                    }
                    xy2[0] = xy[0]; xy2[1] = xy[1]
                    prevOk = ok
                }
            }
            for (raH in 0 until 24 step 2) {
                var prevOk = false
                for (dec in -75..75 step 15) {
                    val hor = SkyAstronomyMath.equatorialToHorizontal(raH.toDouble(), dec.toDouble(), snap.latDeg, snap.lstDeg, false)
                    val ok = projectAzAlt(hor.azimuthDeg, hor.altitudeDeg, xy, 120f)
                    if (ok && prevOk && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.5f) {
                        drawLine(gridRaDecColor, Offset(xy2[0], xy2[1]), Offset(xy[0], xy[1]), strokeWidth = 1.3f)
                    }
                    xy2[0] = xy[0]; xy2[1] = xy[1]
                    prevOk = ok
                }
            }
        }

        // 4. Celestial Equator & Ecliptic
        if (cfg.skyShowEquator) {
            drawClosedCelestialBand(
                vectors = cat.equatorRing,
                snap = snap,
                azAltBuf = azAlt,
                xyBuf = xy,
                xy2Buf = xy2,
                color = equatorColor,
                strokeWidth = 2.0f,
                pathEffect = dashedEffect,
                project = ::projectAzAlt
            )
        }
        if (cfg.skyShowEcliptic) {
            drawClosedCelestialBand(
                vectors = cat.eclipticRing,
                snap = snap,
                azAltBuf = azAlt,
                xyBuf = xy,
                xy2Buf = xy2,
                color = eclipticColor,
                strokeWidth = 2.2f,
                pathEffect = dashedEffect,
                project = ::projectAzAlt
            )
        }

        // 5. Constellation Lines
        if (cfg.skyShowConstellationLines) {
            for (con in cat.constellations) {
                if (con.lines.isEmpty()) continue
                for ((idA, idB) in con.lines) {
                    val sA = cat.starsById[idA] ?: continue
                    val sB = cat.starsById[idB] ?: continue
                    snap.matrix.j2000ToAzAlt(sA.unitVec.x, sA.unitVec.y, sA.unitVec.z, true, azAlt)
                    snap.matrix.j2000ToAzAlt(sB.unitVec.x, sB.unitVec.y, sB.unitVec.z, true, azAlt2)
                    if (mode == SkyViewMode.DOME && azAlt[1] < -2.0 && azAlt2[1] < -2.0) continue
                    val okA = projectAzAlt(azAlt[0], azAlt[1], xy, 150f)
                    val okB = projectAzAlt(azAlt2[0], azAlt2[1], xy2, 150f)
                    if (okA && okB && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.7f) {
                        drawLine(
                            color = lineConstellationColor,
                            start = Offset(xy[0], xy[1]),
                            end = Offset(xy2[0], xy2[1]),
                            strokeWidth = 2.0f
                        )
                    }
                }
            }
        }

        // 6. Stars (magnitude-sized & B-V colored, culled by FOV and magLimit)
        val magLimit = cfg.skyMagnitudeLimit.toDouble()
        val starLabelMagCutoff = when (cfg.skyLabelDensity) {
            SkyLabelDensity.MINIMAL -> 0.9
            SkyLabelDensity.NORMAL -> 1.85
            SkyLabelDensity.DETAILED -> 2.75
        }
        starLabelPaint.color = if (isRed) 0xCCFF4444.toInt() else 0xCCDDE8FF.toInt()
        starLabelPaint.textSize = if (mode == SkyViewMode.DOME) 22f else 26f

        for (star in cat.stars) {
            if (star.magnitude > magLimit) continue
            snap.matrix.j2000ToAzAlt(star.unitVec.x, star.unitVec.y, star.unitVec.z, true, azAlt)
            if (mode == SkyViewMode.DOME && azAlt[1] < 0.0) continue
            if (!projectAzAlt(azAlt[0], azAlt[1], xy, 24f)) continue

            val sx = xy[0]
            val sy = xy[1]
            val dimmed = azAlt[1] < 0.0
            val radius = ((magLimit - star.magnitude).coerceIn(0.0, 6.5) * 1.12 + 1.35).toFloat()
            val baseColor = if (isRed) {
                Color(0xFFE52222)
            } else {
                Color(star.argbColor)
            }
            val finalColor = if (dimmed) baseColor.copy(alpha = 0.35f) else baseColor

            // Soft diffraction glow on very bright stars (mag < 1.2)
            if (star.magnitude < 1.2 && !dimmed) {
                drawCircle(
                    color = finalColor.copy(alpha = 0.24f),
                    radius = radius * 2.5f,
                    center = Offset(sx, sy)
                )
            }
            drawCircle(color = finalColor, radius = radius, center = Offset(sx, sy))

            if (cfg.skyShowStarLabels && !dimmed && star.magnitude <= starLabelMagCutoff) {
                val indian = SkyIndianNames.starNamesById[star.id]?.primary
                val label = SkyIndianNames.formatLabel(star.name, indian, cfg.skyNamesLanguage)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(label, sx + radius + 6f, sy + 6f, starLabelPaint)
                }
            }
        }

        // 7. Constellation Labels
        if (cfg.skyShowConstellationLabels) {
            conLabelPaint.color = if (isRed) 0x99CC2828.toInt() else 0x998AB4F8.toInt()
            conLabelPaint.textSize = if (mode == SkyViewMode.DOME) 22f else 27f
            for (con in cat.constellations) {
                if (cfg.skyLabelDensity == SkyLabelDensity.MINIMAL && con.lines.isEmpty()) continue
                snap.matrix.j2000ToAzAlt(con.labelUnitVec.x, con.labelUnitVec.y, con.labelUnitVec.z, true, azAlt)
                if (azAlt[1] < 2.0) continue
                if (!projectAzAlt(azAlt[0], azAlt[1], xy, 40f)) continue
                val indian = SkyIndianNames.constellationNamesByAbbr[con.abbr]?.primary
                val text = SkyIndianNames.formatLabel(con.name, indian, cfg.skyNamesLanguage)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(text, xy[0], xy[1], conLabelPaint)
                }
            }
        }

        // 8. Deep Sky Objects (Messier + showpieces)
        if (cfg.skyShowDsos) {
            val dsoColor = nightTint(Color(0xCC5CE1E6), 0.72f)
            smallGridPaint.color = if (isRed) 0xBBDD3030.toInt() else 0xBB7CE8EC.toInt()
            val dsoMagCutoff = if (latestFov <= 40.0) 10.5 else if (latestFov <= 70.0) 8.5 else 6.5
            for (dso in cat.dsos) {
                if (dso.magnitude > dsoMagCutoff) continue
                snap.matrix.j2000ToAzAlt(dso.unitVec.x, dso.unitVec.y, dso.unitVec.z, true, azAlt)
                if (mode == SkyViewMode.DOME && azAlt[1] < 0.0) continue
                if (!projectAzAlt(azAlt[0], azAlt[1], xy, 30f)) continue
                val sx = xy[0]; val sy = xy[1]
                val c = if (azAlt[1] < 0.0) dsoColor.copy(alpha = 0.25f) else dsoColor
                drawDsoSymbol(dso.type, Offset(sx, sy), c)
                if (azAlt[1] >= 0.0 && (dso.magnitude <= 5.5 || latestFov <= 55.0)) {
                    val label = if (dso.name.isNotBlank() && latestFov <= 45.0) "${dso.id} ${dso.name}" else dso.id
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(label, sx + 12f, sy + 6f, smallGridPaint)
                    }
                }
            }
        }

        // 9. Active Meteor Shower Radiants
        if (cfg.skyShowMeteorShowers) {
            val radiantColor = nightTint(Color(0xFFF59E0B), 0.85f)
            smallGridPaint.color = if (isRed) 0xDDFF3333.toInt() else 0xDDFBBF24.toInt()
            for (sh in cat.meteorShowers) {
                if (!sh.isActiveOn(snap.month1Based, snap.dayOfMonth)) continue
                snap.matrix.j2000ToAzAlt(sh.unitVec.x, sh.unitVec.y, sh.unitVec.z, true, azAlt)
                if (azAlt[1] < -2.0) continue
                if (!projectAzAlt(azAlt[0], azAlt[1], xy, 40f)) continue
                val sx = xy[0]; val sy = xy[1]
                for (ray in 0 until 6) {
                    val a = ray * (PI / 3.0)
                    drawLine(
                        color = radiantColor,
                        start = Offset(sx + (cos(a) * 5.0).toFloat(), sy + (sin(a) * 5.0).toFloat()),
                        end = Offset(sx + (cos(a) * 14.0).toFloat(), sy + (sin(a) * 14.0).toFloat()),
                        strokeWidth = 2f
                    )
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText("${sh.name} Radiant", sx + 16f, sy + 6f, smallGridPaint)
                }
            }
        }

        // 10. Ground Horizon Veil, Line, Cardinals & Zenith/Nadir
        if (cfg.skyShowHorizon) {
            if (mode == SkyViewMode.DOME) {
                val domeR = SkyProjectionAndEvents.domeRadius(w, h)
                drawCircle(
                    color = horizonStrokeColor,
                    radius = domeR,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 2.5f)
                )
            } else {
                // Dim translucent ground strip below horizon
                scratchPath.reset()
                var started = false
                var firstX = 0f
                var lastX = w
                for (azStep in 0..360 step 5) {
                    val ok = projectAzAlt(azStep.toDouble(), 0.0, xy, w)
                    if (ok && xy[0] >= -w && xy[0] <= 2f * w && xy[1] >= -h && xy[1] <= 2f * h) {
                        if (!started) {
                            scratchPath.moveTo(xy[0], xy[1])
                            firstX = xy[0]
                            started = true
                        } else if (hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.45f) {
                            scratchPath.lineTo(xy[0], xy[1])
                            lastX = xy[0]
                        }
                        xy2[0] = xy[0]; xy2[1] = xy[1]
                    }
                }
                if (started && latestCenterAlt < 45.0) {
                    scratchPath.lineTo(lastX, h + 100f)
                    scratchPath.lineTo(firstX, h + 100f)
                    scratchPath.close()
                    drawPath(scratchPath, color = groundFillColor)
                }
                drawAzimuthRing(0.0, horizonStrokeColor, 2.5f, null, xy, xy2, ::projectAzAlt)
            }

            // Cardinals N/E/S/W & Intercardinals
            cardinalPaint.color = if (isRed) 0xEEFF3333.toInt() else 0xEE5CE1E6.toInt()
            val cardinals = listOf(
                0.0 to "N", 45.0 to "NE", 90.0 to "E", 135.0 to "SE",
                180.0 to "S", 225.0 to "SW", 270.0 to "W", 315.0 to "NW"
            )
            for ((az, label) in cardinals) {
                val isPrimary = label.length == 1
                cardinalPaint.textSize = if (isPrimary) 32f else 22f
                val altPos = if (mode == SkyViewMode.DOME) -4.5 else 2.2
                if (projectAzAlt(az, altPos, xy, 40f)) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(label, xy[0], xy[1] + 10f, cardinalPaint)
                    }
                }
            }

            // Zenith & Nadir markers
            smallGridPaint.color = if (isRed) 0x99FF4444.toInt() else 0x99A5F3FC.toInt()
            if (projectAzAlt(0.0, 90.0, xy, 20f)) {
                drawLine(horizonStrokeColor, Offset(xy[0] - 8f, xy[1]), Offset(xy[0] + 8f, xy[1]), 2f)
                drawLine(horizonStrokeColor, Offset(xy[0], xy[1] - 8f), Offset(xy[0], xy[1] + 8f), 2f)
                drawIntoCanvas { it.nativeCanvas.drawText("Z", xy[0] + 10f, xy[1] - 6f, smallGridPaint) }
            }
            if (mode == SkyViewMode.LOOK_AROUND && projectAzAlt(0.0, -90.0, xy, 20f)) {
                drawCircle(horizonStrokeColor.copy(alpha = 0.45f), 6f, Offset(xy[0], xy[1]), style = Stroke(1.8f))
                drawIntoCanvas { it.nativeCanvas.drawText("Nadir", xy[0] + 10f, xy[1] + 6f, smallGridPaint) }
            }
        }

        // 11. Planets
        if (cfg.skyShowPlanets) {
            planetLabelPaint.color = if (isRed) 0xFFFF3838.toInt() else 0xFFFFF3C4.toInt()
            for (planet in snap.planets) {
                val hor = SkyAstronomyMath.equatorialToHorizontal(
                    planet.raHoursDate, planet.decDegDate, snap.latDeg, snap.lstDeg, true
                )
                if (mode == SkyViewMode.DOME && hor.altitudeDeg < -1.0) continue
                if (!projectAzAlt(hor.azimuthDeg, hor.altitudeDeg, xy, 40f)) continue
                val sx = xy[0]; val sy = xy[1]
                val discR = (10.5 - planet.magnitude * 0.65).coerceIn(5.5, 13.0).toFloat()
                val pColor = if (isRed) Color(0xFFFF2E2E) else Color(planet.id.argbColor)
                val alpha = if (hor.altitudeDeg < 0.0) 0.4f else 1.0f

                drawCircle(pColor.copy(alpha = 0.28f * alpha), discR * 2.0f, Offset(sx, sy))
                drawCircle(pColor.copy(alpha = alpha), discR, Offset(sx, sy))
                if (planet.id == SkyPlanetEngine.PlanetId.SATURN) {
                    drawOval(
                        color = pColor.copy(alpha = 0.85f * alpha),
                        topLeft = Offset(sx - discR * 1.9f, sy - discR * 0.55f),
                        size = Size(discR * 3.8f, discR * 1.1f),
                        style = Stroke(width = 2.2f)
                    )
                }
                val indian = SkyIndianNames.planetNames[planet.id]?.primary
                val label = SkyIndianNames.formatLabel(planet.id.englishName, indian, cfg.skyNamesLanguage)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(label, sx + discR + 8f, sy + 8f, planetLabelPaint)
                }
            }
        }

        // 12. Sun & Moon (with accurate lit phase!)
        if (cfg.skyShowSunMoon) {
            val sunHor = SkyAstronomyMath.equatorialToHorizontal(
                snap.sun.raHoursDate, snap.sun.decDegDate, snap.latDeg, snap.lstDeg, true
            )
            if ((mode != SkyViewMode.DOME || sunHor.altitudeDeg >= -1.0) &&
                projectAzAlt(sunHor.azimuthDeg, sunHor.altitudeDeg, xy, 60f)
            ) {
                val sx = xy[0]; val sy = xy[1]
                val sunColor = if (isRed) Color(0xFFFF3838) else Color(0xFFFFD54F)
                val alpha = if (sunHor.altitudeDeg < 0.0) 0.35f else 1.0f
                drawCircle(sunColor.copy(alpha = 0.25f * alpha), 28f, Offset(sx, sy))
                drawCircle(sunColor.copy(alpha = alpha), 15f, Offset(sx, sy))
                planetLabelPaint.color = if (isRed) 0xFFFF4444.toInt() else 0xFFFFE082.toInt()
                val label = SkyIndianNames.formatLabel("Sun", SkyIndianNames.sunName.primary, cfg.skyNamesLanguage)
                drawIntoCanvas { it.nativeCanvas.drawText(label, sx + 20f, sy + 8f, planetLabelPaint) }
            }

            val moonGeo = SkyAstronomyMath.equatorialToHorizontal(
                snap.moon.raHoursDate, snap.moon.decDegDate, snap.latDeg, snap.lstDeg, false
            )
            val moonTopoAlt = SkyAstronomyMath.applyLunarParallaxDeg(moonGeo.altitudeDeg, snap.moon.distanceKm)
            val moonAlt = moonTopoAlt + SkyAstronomyMath.atmosphericRefractionDeg(moonTopoAlt)
            if ((mode != SkyViewMode.DOME || moonAlt >= -1.0) &&
                projectAzAlt(moonGeo.azimuthDeg, moonAlt, xy, 60f)
            ) {
                val mx = xy[0]; val my = xy[1]
                val alpha = if (moonAlt < 0.0) 0.4f else 1.0f
                drawMoonPhaseDisc(
                    center = Offset(mx, my),
                    radius = 15f,
                    phaseFraction = snap.moon.phaseFraction,
                    isRed = isRed,
                    alpha = alpha,
                    path = scratchPath
                )
                planetLabelPaint.color = if (isRed) 0xFFFF4444.toInt() else 0xFFF1F5F9.toInt()
                val label = SkyIndianNames.formatLabel("Moon", SkyIndianNames.moonName.primary, cfg.skyNamesLanguage)
                drawIntoCanvas { it.nativeCanvas.drawText(label, mx + 20f, my + 8f, planetLabelPaint) }
            }
        }

        // 13. 24-Hour Trajectory Path ("Show path")
        if (latestPath.size >= 2) {
            val pathColor = nightTint(Color(0xFF38BDF8), 0.85f)
            smallGridPaint.color = if (isRed) 0xEEFF4040.toInt() else 0xEE7DD3FC.toInt()
            var prevOk = false
            for (pt in latestPath) {
                val ok = projectAzAlt(pt.azDeg, pt.altDeg, xy, 100f)
                if (ok && prevOk && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < w * 0.6f) {
                    drawLine(
                        color = if (pt.altDeg >= 0.0) pathColor else pathColor.copy(alpha = 0.35f),
                        start = Offset(xy2[0], xy2[1]),
                        end = Offset(xy[0], xy[1]),
                        strokeWidth = 3.0f,
                        pathEffect = if (pt.altDeg < 0.0) dashedEffect else null
                    )
                }
                if (ok && pt.hourOffset % 2 == 0) {
                    drawCircle(pathColor, 4.5f, Offset(xy[0], xy[1]))
                    if (pt.hourOffset % 4 == 0 && pt.hourOffset > 0) {
                        drawIntoCanvas {
                            it.nativeCanvas.drawText("+${pt.hourOffset}h", xy[0] + 7f, xy[1] - 6f, smallGridPaint)
                        }
                    }
                }
                xy2[0] = xy[0]; xy2[1] = xy[1]
                prevOk = ok
            }
        }

        // 14. Pole Finder Pointer Overlay (Saptarishi -> Polaris OR Southern Cross -> SCP)
        if (latestPoleFinder == PoleFinderMode.POLARIS_NORTH) {
            val dubhe = cat.starsById[33]
            val merak = cat.starsById[77]
            val polaris = cat.starsById[47]
            if (dubhe != null && merak != null && polaris != null) {
                snap.matrix.j2000ToAzAlt(merak.unitVec.x, merak.unitVec.y, merak.unitVec.z, true, azAlt)
                snap.matrix.j2000ToAzAlt(dubhe.unitVec.x, dubhe.unitVec.y, dubhe.unitVec.z, true, azAlt2)
                val guideColor = nightTint(Color(0xFF34D399), 0.9f)
                val okM = projectAzAlt(azAlt[0], azAlt[1], xy, 180f)
                val okD = projectAzAlt(azAlt2[0], azAlt2[1], xy2, 180f)
                if (okM && okD) {
                    drawLine(guideColor, Offset(xy[0], xy[1]), Offset(xy2[0], xy2[1]), strokeWidth = 4f)
                }
                snap.matrix.j2000ToAzAlt(polaris.unitVec.x, polaris.unitVec.y, polaris.unitVec.z, true, azAlt)
                val okP = projectAzAlt(azAlt[0], azAlt[1], xy, 180f)
                if (okD && okP) {
                    drawLine(
                        guideColor,
                        Offset(xy2[0], xy2[1]),
                        Offset(xy[0], xy[1]),
                        strokeWidth = 3.5f,
                        pathEffect = dashedEffect
                    )
                }
                if (okP) {
                    drawCircle(guideColor, 20f, Offset(xy[0], xy[1]), style = Stroke(3.5f))
                }
            }
        } else if (latestPoleFinder == PoleFinderMode.SOUTHERN_CROSS) {
            val gacrux = cat.starsById[24]
            val acrux = cat.starsById[13]
            if (gacrux != null && acrux != null) {
                val guideColor = nightTint(Color(0xFF34D399), 0.9f)
                snap.matrix.j2000ToAzAlt(gacrux.unitVec.x, gacrux.unitVec.y, gacrux.unitVec.z, true, azAlt)
                snap.matrix.j2000ToAzAlt(acrux.unitVec.x, acrux.unitVec.y, acrux.unitVec.z, true, azAlt2)
                val okG = projectAzAlt(azAlt[0], azAlt[1], xy, 180f)
                val okA = projectAzAlt(azAlt2[0], azAlt2[1], xy2, 180f)
                if (okG && okA) {
                    drawLine(guideColor, Offset(xy[0], xy[1]), Offset(xy2[0], xy2[1]), strokeWidth = 4f)
                }
                // South Celestial Pole (Dec = -90)
                val scpHor = SkyAstronomyMath.equatorialToHorizontal(0.0, -90.0, snap.latDeg, snap.lstDeg, false)
                val okScp = projectAzAlt(scpHor.azimuthDeg, scpHor.altitudeDeg, xy, 180f)
                if (okA && okScp) {
                    drawLine(
                        guideColor,
                        Offset(xy2[0], xy2[1]),
                        Offset(xy[0], xy[1]),
                        strokeWidth = 3.5f,
                        pathEffect = dashedEffect
                    )
                    drawCircle(guideColor, 18f, Offset(xy[0], xy[1]), style = Stroke(3.5f))
                }
            }
        }

        // 15. Selected Target Highlight Ring
        latestSelected?.let { sel ->
            val hor = SkyAstronomyMath.equatorialToHorizontal(
                sel.raHoursDate, sel.decDegDate, snap.latDeg, snap.lstDeg, true
            )
            if (projectAzAlt(hor.azimuthDeg, hor.altitudeDeg, xy, 40f)) {
                val ringColor = nightTint(Color(0xFF60A5FA), 0.95f)
                drawCircle(ringColor, 20f, Offset(xy[0], xy[1]), style = Stroke(3f))
            }
        }

        // 16. Find-It Guidance Arrow & < 2 deg Green Target Lock Ring
        latestFindTarget?.let { target ->
            val targetHor = SkyAstronomyMath.equatorialToHorizontal(
                target.raHoursDate, target.decDegDate, snap.latDeg, snap.lstDeg, true
            )
            val sepDeg = SkyAstronomyMath.angularSeparationHorizontalDeg(
                latestCenterAz, latestCenterAlt, targetHor.azimuthDeg, targetHor.altitudeDeg
            )
            val isLocked = mode == SkyViewMode.LOOK_AROUND && sepDeg <= 2.0
            val ringColor = when {
                isRed -> Color(0xFFFF3B3B)
                isLocked -> Color(0xFF22C55E)
                else -> Color(0xFFF59E0B)
            }

            if (projectAzAlt(targetHor.azimuthDeg, targetHor.altitudeDeg, xy, 0f)) {
                drawCircle(ringColor, 26f, Offset(xy[0], xy[1]), style = Stroke(3.5f))
                drawCircle(ringColor.copy(alpha = 0.25f), 34f, Offset(xy[0], xy[1]), style = Stroke(1.8f))
            }

            if (mode == SkyViewMode.LOOK_AROUND) {
                val cx = w * 0.5f
                val cy = h * 0.5f
                if (isLocked) {
                    drawCircle(ringColor, 46f, Offset(cx, cy), style = Stroke(5f))
                } else {
                    // Draw center reticle + directional arrow pointing toward target
                    drawCircle(ringColor.copy(alpha = 0.55f), 28f, Offset(cx, cy), style = Stroke(2.2f))
                    val dAz = SkyAstronomyMath.normalizeDeg180(targetHor.azimuthDeg - latestCenterAz)
                    val dAlt = targetHor.altitudeDeg - latestCenterAlt
                    val angle = atan2(-dAlt, dAz)
                    val arrowDist = min(w, h) * 0.28f
                    val tipX = cx + (cos(angle) * arrowDist).toFloat()
                    val tipY = cy + (sin(angle) * arrowDist).toFloat()
                    val tailX = cx + (cos(angle) * (arrowDist - 36f)).toFloat()
                    val tailY = cy + (sin(angle) * (arrowDist - 36f)).toFloat()

                    drawLine(ringColor, Offset(tailX, tailY), Offset(tipX, tipY), strokeWidth = 5f)
                    val leftWingX = tipX - (cos(angle - 0.55) * 18.0).toFloat()
                    val leftWingY = tipY - (sin(angle - 0.55) * 18.0).toFloat()
                    val rightWingX = tipX - (cos(angle + 0.55) * 18.0).toFloat()
                    val rightWingY = tipY - (sin(angle + 0.55) * 18.0).toFloat()
                    drawLine(ringColor, Offset(tipX, tipY), Offset(leftWingX, leftWingY), strokeWidth = 5f)
                    drawLine(ringColor, Offset(tipX, tipY), Offset(rightWingX, rightWingY), strokeWidth = 5f)
                }
            }
        }
    }
}

private fun DrawScope.drawClosedCelestialBand(
    vectors: List<SkyAstronomyMath.Vec3>,
    snap: SkyRenderSnapshot,
    azAltBuf: DoubleArray,
    xyBuf: FloatArray,
    xy2Buf: FloatArray,
    color: Color,
    strokeWidth: Float,
    pathEffect: PathEffect? = null,
    project: (Double, Double, FloatArray, Float) -> Boolean
) {
    if (vectors.size < 2) return
    val maxJump = size.width * 0.55f
    var prevOk = false
    for (i in 0..vectors.size) {
        val v = vectors[i % vectors.size]
        snap.matrix.j2000ToAzAlt(v.x, v.y, v.z, false, azAltBuf)
        val ok = project(azAltBuf[0], azAltBuf[1], xyBuf, 140f)
        if (ok && prevOk && hypot(xyBuf[0] - xy2Buf[0], xyBuf[1] - xy2Buf[1]) < maxJump) {
            drawLine(
                color = color,
                start = Offset(xy2Buf[0], xy2Buf[1]),
                end = Offset(xyBuf[0], xyBuf[1]),
                strokeWidth = strokeWidth,
                pathEffect = pathEffect
            )
        }
        xy2Buf[0] = xyBuf[0]
        xy2Buf[1] = xyBuf[1]
        prevOk = ok
    }
}

private fun DrawScope.drawAzimuthRing(
    altDeg: Double,
    color: Color,
    strokeWidth: Float,
    pathEffect: PathEffect?,
    xy: FloatArray,
    xy2: FloatArray,
    project: (Double, Double, FloatArray, Float) -> Boolean
) {
    val maxJump = size.width * 0.55f
    var prevOk = false
    for (az in 0..360 step 5) {
        val ok = project(az.toDouble(), altDeg, xy, 140f)
        if (ok && prevOk && hypot(xy[0] - xy2[0], xy[1] - xy2[1]) < maxJump) {
            drawLine(
                color = color,
                start = Offset(xy2[0], xy2[1]),
                end = Offset(xy[0], xy[1]),
                strokeWidth = strokeWidth,
                pathEffect = pathEffect
            )
        }
        xy2[0] = xy[0]
        xy2[1] = xy[1]
        prevOk = ok
    }
}

private fun DrawScope.drawDsoSymbol(type: SkyDsoType, center: Offset, color: Color) {
    when (type) {
        SkyDsoType.GALAXY -> {
            drawOval(
                color = color,
                topLeft = Offset(center.x - 10f, center.y - 5.5f),
                size = Size(20f, 11f),
                style = Stroke(2f)
            )
        }
        SkyDsoType.GLOBULAR_CLUSTER -> {
            drawCircle(color, 7.5f, center, style = Stroke(2f))
            drawLine(color, Offset(center.x - 7.5f, center.y), Offset(center.x + 7.5f, center.y), 1.5f)
            drawLine(color, Offset(center.x, center.y - 7.5f), Offset(center.x, center.y + 7.5f), 1.5f)
        }
        SkyDsoType.OPEN_CLUSTER, SkyDsoType.ASTERISM -> {
            drawCircle(
                color = color,
                radius = 8f,
                center = center,
                style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
            )
        }
        SkyDsoType.PLANETARY_NEBULA -> {
            drawCircle(color, 6f, center, style = Stroke(2f))
            drawCircle(color, 2f, center)
        }
        SkyDsoType.EMISSION_NEBULA, SkyDsoType.SUPERNOVA_REMNANT -> {
            drawRect(
                color = color,
                topLeft = Offset(center.x - 7f, center.y - 7f),
                size = Size(14f, 14f),
                style = Stroke(2f)
            )
        }
    }
}

private fun DrawScope.drawMoonPhaseDisc(
    center: Offset,
    radius: Float,
    phaseFraction: Double,
    isRed: Boolean,
    alpha: Float,
    path: Path
) {
    val litColor = if (isRed) Color(0xFFFF3838).copy(alpha = alpha) else Color(0xFFF8FAFC).copy(alpha = alpha)
    val darkColor = if (isRed) Color(0xFF2B0606).copy(alpha = alpha) else Color(0xFF1E293B).copy(alpha = alpha)

    drawCircle(color = darkColor, radius = radius, center = center)
    drawCircle(color = litColor.copy(alpha = 0.35f * alpha), radius = radius, center = center, style = Stroke(1.5f))

    // phaseFraction: 0 = New, 0.25 = First Quarter (right lit), 0.5 = Full, 0.75 = Last Quarter (left lit)
    val f = ((phaseFraction % 1.0) + 1.0) % 1.0
    val angle = f * 2.0 * PI
    val termX = (cos(angle) * radius).toFloat() // +r at New, 0 at Quarter, -r at Full
    val waxing = f < 0.5

    path.reset()
    val oval = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    if (waxing) {
        // Right limb lit: arc from top (-90) to bottom (+90)
        path.arcTo(oval, -90f, 180f, true)
        val innerWidth = abs(termX).coerceAtLeast(0.5f)
        val innerOval = Rect(center.x - innerWidth, center.y - radius, center.x + innerWidth, center.y + radius)
        if (termX > 0f) {
            // Crescent: terminator curves right (+90 -> -90)
            path.arcTo(innerOval, 90f, -180f, false)
        } else {
            // Gibbous: terminator curves left (+90 -> +270)
            path.arcTo(innerOval, 90f, 180f, false)
        }
    } else {
        // Left limb lit: arc from bottom (+90) to top (+270)
        path.arcTo(oval, 90f, 180f, true)
        val innerWidth = abs(termX).coerceAtLeast(0.5f)
        val innerOval = Rect(center.x - innerWidth, center.y - radius, center.x + innerWidth, center.y + radius)
        if (termX < 0f) {
            // Gibbous: terminator curves right (-90 -> +90)
            path.arcTo(innerOval, -90f, 180f, false)
        } else {
            // Crescent: terminator curves left (-90 -> -270)
            path.arcTo(innerOval, -90f, -180f, false)
        }
    }
    path.close()
    drawPath(path, color = litColor)
}

private fun hitTestSkyObject(
    tap: Offset,
    width: Float,
    height: Float,
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    settings: AppSettings,
    viewMode: SkyViewMode,
    centerAzDeg: Double,
    centerAltDeg: Double,
    rollDeg: Double,
    fovDeg: Double
): SkyProjectionAndEvents.SkyTarget? {
    val xy = FloatArray(2)
    val azAlt = DoubleArray(2)
    val camera = if (viewMode == SkyViewMode.LOOK_AROUND) {
        SkyProjectionAndEvents.StereographicCamera(centerAzDeg, centerAltDeg, fovDeg, rollDeg, width, height)
    } else null

    fun project(az: Double, alt: Double): Boolean = if (camera != null) {
        camera.projectAzAlt(az, alt, xy, 40f)
    } else {
        SkyProjectionAndEvents.projectDome(az, alt, width, height, centerAzDeg, xy)
    }

    val maxDistPx = 56f
    var bestDist = maxDistPx
    var bestTarget: SkyProjectionAndEvents.SkyTarget? = null

    fun checkCandidate(dist: Float, priorityBonus: Float, builder: () -> SkyProjectionAndEvents.SkyTarget) {
        val effective = dist - priorityBonus
        if (dist <= maxDistPx && effective < bestDist) {
            bestDist = effective
            bestTarget = builder()
        }
    }

    if (settings.skyShowSunMoon) {
        val sunH = SkyAstronomyMath.equatorialToHorizontal(snapshot.sun.raHoursDate, snapshot.sun.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
        if (project(sunH.azimuthDeg, sunH.altitudeDeg)) {
            checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), 14f) {
                SkyProjectionAndEvents.buildSunTarget(snapshot.timeMillis)
            }
        }
        val moonGeo = SkyAstronomyMath.equatorialToHorizontal(snapshot.moon.raHoursDate, snapshot.moon.decDegDate, snapshot.latDeg, snapshot.lstDeg, false)
        val moonTopoAlt = SkyAstronomyMath.applyLunarParallaxDeg(moonGeo.altitudeDeg, snapshot.moon.distanceKm)
        val moonAlt = moonTopoAlt + SkyAstronomyMath.atmosphericRefractionDeg(moonTopoAlt)
        if (project(moonGeo.azimuthDeg, moonAlt)) {
            checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), 14f) {
                SkyProjectionAndEvents.buildMoonTarget(snapshot.timeMillis)
            }
        }
    }

    if (settings.skyShowPlanets) {
        for (p in snapshot.planets) {
            val h = SkyAstronomyMath.equatorialToHorizontal(p.raHoursDate, p.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
            if (project(h.azimuthDeg, h.altitudeDeg)) {
                checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), 12f) {
                    SkyProjectionAndEvents.buildPlanetTarget(p)
                }
            }
        }
    }

    for (star in catalog.stars) {
        if (star.magnitude > settings.skyMagnitudeLimit) continue
        snapshot.matrix.j2000ToAzAlt(star.unitVec.x, star.unitVec.y, star.unitVec.z, true, azAlt)
        if (viewMode == SkyViewMode.DOME && azAlt[1] < 0.0) continue
        if (project(azAlt[0], azAlt[1])) {
            val bonus = ((4.0 - star.magnitude).coerceIn(0.0, 6.0) * 1.5).toFloat()
            checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), bonus) {
                SkyProjectionAndEvents.buildStarTarget(star, snapshot.jd)
            }
        }
    }

    if (settings.skyShowDsos) {
        for (dso in catalog.dsos) {
            snapshot.matrix.j2000ToAzAlt(dso.unitVec.x, dso.unitVec.y, dso.unitVec.z, true, azAlt)
            if (viewMode == SkyViewMode.DOME && azAlt[1] < 0.0) continue
            if (project(azAlt[0], azAlt[1])) {
                checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), 2f) {
                    SkyProjectionAndEvents.buildDsoTarget(dso, snapshot.jd)
                }
            }
        }
    }

    if (settings.skyShowMeteorShowers) {
        for (sh in catalog.meteorShowers) {
            if (!sh.isActiveOn(snapshot.month1Based, snapshot.dayOfMonth)) continue
            snapshot.matrix.j2000ToAzAlt(sh.unitVec.x, sh.unitVec.y, sh.unitVec.z, true, azAlt)
            if (project(azAlt[0], azAlt[1])) {
                checkCandidate(hypot(xy[0] - tap.x, xy[1] - tap.y), 4f) {
                    SkyProjectionAndEvents.buildMeteorTarget(sh, snapshot.jd)
                }
            }
        }
    }

    return bestTarget
}
