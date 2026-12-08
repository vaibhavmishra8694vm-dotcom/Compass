package com.compass.app.ui.sky

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.compass.app.data.AppSettings
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyDsoType
import com.compass.app.data.SkyIndianNames
import com.compass.app.data.SkyLabelDensity
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal class SkyCanvasResources {
    val xy = FloatArray(2)
    val xy2 = FloatArray(2)
    val azAlt = DoubleArray(2)
    val azAlt2 = DoubleArray(2)
    val scratchPath = Path()
    val dashedEffect: PathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
    val dsoDashEffect: PathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)

    val starLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 26f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    val conLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 28f
        letterSpacing = 0.08f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val planetLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 30f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val smallGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 22f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
}

internal fun nightTintColor(normal: Color, isRed: Boolean, redAlpha: Float = normal.alpha): Color =
    if (isRed) Color(0.85f, 0.08f, 0.08f, redAlpha) else normal

internal fun DrawScope.drawSkyGridAndBands(
    cat: SkyCatalog,
    snap: SkyRenderSnapshot,
    cfg: AppSettings,
    mode: SkyViewMode,
    fovDeg: Double,
    isArOverlay: Boolean,
    res: SkyCanvasResources,
    project: (Double, Double, FloatArray, Float) -> Boolean,
) {
    val w = size.width
    val isRed = cfg.skyNightVisionRed
    val gridAltAzColor = nightTintColor(Color(0x288ECAE6), isRed, 0.20f)
    val gridRaDecColor = nightTintColor(Color(0x28A78BFA), isRed, 0.20f)
    val equatorColor = nightTintColor(Color(0x6638BDF8), isRed, 0.40f)
    val eclipticColor = nightTintColor(Color(0x88FBBF24), isRed, 0.45f)

    if (cfg.skyShowMilkyWay && !isArOverlay) {
        val mwOuter = nightTintColor(Color(0x168FB8FF), isRed, 0.10f)
        val mwCore = nightTintColor(Color(0x20BBD6FF), isRed, 0.14f)
        drawClosedCelestialBand(
            vectors = cat.milkyWayCenter,
            snap = snap,
            azAltBuf = res.azAlt,
            xyBuf = res.xy,
            xy2Buf = res.xy2,
            color = mwCore,
            strokeWidth = if (mode == SkyViewMode.DOME) 26f else (46f * (65f / fovDeg.toFloat()).coerceIn(0.6f, 2.2f)),
            project = project,
        )
        drawClosedCelestialBand(
            vectors = cat.milkyWayNorthEdge,
            snap = snap,
            azAltBuf = res.azAlt,
            xyBuf = res.xy,
            xy2Buf = res.xy2,
            color = mwOuter,
            strokeWidth = 14f,
            project = project,
        )
        drawClosedCelestialBand(
            vectors = cat.milkyWaySouthEdge,
            snap = snap,
            azAltBuf = res.azAlt,
            xyBuf = res.xy,
            xy2Buf = res.xy2,
            color = mwOuter,
            strokeWidth = 14f,
            project = project,
        )
    }

    if (cfg.skyShowAltAzGrid) {
        for (altStep in listOf(0.0, 30.0, 60.0)) {
            drawAzimuthRing(altStep, gridAltAzColor, 1.5f, null, res.xy, res.xy2, project)
        }
        for (azStep in 0 until 360 step 30) {
            var prevOk = false
            for (alt in 0..90 step 10) {
                val ok = project(azStep.toDouble(), alt.toDouble(), res.xy, 120f)
                if (ok && prevOk && hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.6f) {
                    drawLine(gridAltAzColor, Offset(res.xy2[0], res.xy2[1]), Offset(res.xy[0], res.xy[1]), strokeWidth = 1.4f)
                }
                res.xy2[0] = res.xy[0]; res.xy2[1] = res.xy[1]
                prevOk = ok
            }
        }
    }

    if (cfg.skyShowRaDecGrid) {
        for (dec in listOf(-60.0, -30.0, 30.0, 60.0)) {
            var prevOk = false
            for (i in 0..48) {
                val raH = i * 0.5
                val hor = SkyAstronomyMath.equatorialToHorizontal(raH, dec, snap.latDeg, snap.lstDeg, false)
                val ok = project(hor.azimuthDeg, hor.altitudeDeg, res.xy, 120f)
                if (ok && prevOk && hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.5f) {
                    drawLine(gridRaDecColor, Offset(res.xy2[0], res.xy2[1]), Offset(res.xy[0], res.xy[1]), strokeWidth = 1.3f)
                }
                res.xy2[0] = res.xy[0]; res.xy2[1] = res.xy[1]
                prevOk = ok
            }
        }
        for (raH in 0 until 24 step 2) {
            var prevOk = false
            for (dec in -75..75 step 15) {
                val hor = SkyAstronomyMath.equatorialToHorizontal(raH.toDouble(), dec.toDouble(), snap.latDeg, snap.lstDeg, false)
                val ok = project(hor.azimuthDeg, hor.altitudeDeg, res.xy, 120f)
                if (ok && prevOk && hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.5f) {
                    drawLine(gridRaDecColor, Offset(res.xy2[0], res.xy2[1]), Offset(res.xy[0], res.xy[1]), strokeWidth = 1.3f)
                }
                res.xy2[0] = res.xy[0]; res.xy2[1] = res.xy[1]
                prevOk = ok
            }
        }
    }

    if (cfg.skyShowEquator) {
        drawClosedCelestialBand(
            vectors = cat.equatorRing,
            snap = snap,
            azAltBuf = res.azAlt,
            xyBuf = res.xy,
            xy2Buf = res.xy2,
            color = equatorColor,
            strokeWidth = 2.0f,
            pathEffect = res.dashedEffect,
            project = project,
        )
    }
    if (cfg.skyShowEcliptic) {
        drawClosedCelestialBand(
            vectors = cat.eclipticRing,
            snap = snap,
            azAltBuf = res.azAlt,
            xyBuf = res.xy,
            xy2Buf = res.xy2,
            color = eclipticColor,
            strokeWidth = 2.2f,
            pathEffect = res.dashedEffect,
            project = project,
        )
    }
}

internal fun DrawScope.drawSkyConstellationsAndStars(
    cat: SkyCatalog,
    snap: SkyRenderSnapshot,
    cfg: AppSettings,
    mode: SkyViewMode,
    res: SkyCanvasResources,
    project: (Double, Double, FloatArray, Float) -> Boolean,
) {
    val w = size.width
    val isRed = cfg.skyNightVisionRed
    val lineConstellationColor = nightTintColor(Color(0x557BB2FF), isRed, 0.38f)

    if (cfg.skyShowConstellationLines) {
        for (con in cat.constellations) {
            if (con.lines.isEmpty()) continue
            for ((idA, idB) in con.lines) {
                val sA = cat.starsById[idA] ?: continue
                val sB = cat.starsById[idB] ?: continue
                snap.matrix.j2000ToAzAlt(sA.unitVec.x, sA.unitVec.y, sA.unitVec.z, true, res.azAlt)
                snap.matrix.j2000ToAzAlt(sB.unitVec.x, sB.unitVec.y, sB.unitVec.z, true, res.azAlt2)
                if (mode == SkyViewMode.DOME && res.azAlt[1] < -2.0 && res.azAlt2[1] < -2.0) continue
                val okA = project(res.azAlt[0], res.azAlt[1], res.xy, 150f)
                val okB = project(res.azAlt2[0], res.azAlt2[1], res.xy2, 150f)
                if (okA && okB && hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.7f) {
                    drawLine(
                        color = lineConstellationColor,
                        start = Offset(res.xy[0], res.xy[1]),
                        end = Offset(res.xy2[0], res.xy2[1]),
                        strokeWidth = 2.0f,
                    )
                }
            }
        }
    }

    val magLimit = cfg.skyMagnitudeLimit.toDouble()
    val starLabelMagCutoff = when (cfg.skyLabelDensity) {
        SkyLabelDensity.MINIMAL -> 0.9
        SkyLabelDensity.NORMAL -> 1.85
        SkyLabelDensity.DETAILED -> 2.75
    }
    res.starLabelPaint.color = if (isRed) 0xCCFF4444.toInt() else 0xCCDDE8FF.toInt()
    res.starLabelPaint.textSize = if (mode == SkyViewMode.DOME) 22f else 26f

    for (star in cat.stars) {
        if (star.magnitude > magLimit) continue
        snap.matrix.j2000ToAzAlt(star.unitVec.x, star.unitVec.y, star.unitVec.z, true, res.azAlt)
        if (mode == SkyViewMode.DOME && res.azAlt[1] < 0.0) continue
        if (!project(res.azAlt[0], res.azAlt[1], res.xy, 24f)) continue

        val sx = res.xy[0]
        val sy = res.xy[1]
        val dimmed = res.azAlt[1] < 0.0
        val radius = ((magLimit - star.magnitude).coerceIn(0.0, 6.5) * 1.12 + 1.35).toFloat()
        val baseColor = if (isRed) Color(0xFFE52222) else Color(star.argbColor)
        val finalColor = if (dimmed) baseColor.copy(alpha = 0.35f) else baseColor

        if (star.magnitude < 1.2 && !dimmed) {
            drawCircle(
                color = finalColor.copy(alpha = 0.24f),
                radius = radius * 2.5f,
                center = Offset(sx, sy),
            )
        }
        drawCircle(color = finalColor, radius = radius, center = Offset(sx, sy))

        if (cfg.skyShowStarLabels && !dimmed && star.magnitude <= starLabelMagCutoff) {
            val indian = SkyIndianNames.starNamesById[star.id]?.primary
            val label = SkyIndianNames.formatLabel(star.name, indian, cfg.skyNamesLanguage)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(label, sx + radius + 6f, sy + 6f, res.starLabelPaint)
            }
        }
    }

    if (cfg.skyShowConstellationLabels) {
        res.conLabelPaint.color = if (isRed) 0x99CC2828.toInt() else 0x998AB4F8.toInt()
        res.conLabelPaint.textSize = if (mode == SkyViewMode.DOME) 22f else 27f
        for (con in cat.constellations) {
            if (cfg.skyLabelDensity == SkyLabelDensity.MINIMAL && con.lines.isEmpty()) continue
            snap.matrix.j2000ToAzAlt(con.labelUnitVec.x, con.labelUnitVec.y, con.labelUnitVec.z, true, res.azAlt)
            if (res.azAlt[1] < 2.0) continue
            if (!project(res.azAlt[0], res.azAlt[1], res.xy, 40f)) continue
            val indian = SkyIndianNames.constellationNamesByAbbr[con.abbr]?.primary
            val text = SkyIndianNames.formatLabel(con.name, indian, cfg.skyNamesLanguage)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(text, res.xy[0], res.xy[1], res.conLabelPaint)
            }
        }
    }
}

internal fun DrawScope.drawSkyDsosMeteorsAndHorizon(
    cat: SkyCatalog,
    snap: SkyRenderSnapshot,
    cfg: AppSettings,
    mode: SkyViewMode,
    centerAltDeg: Double,
    fovDeg: Double,
    isArOverlay: Boolean,
    res: SkyCanvasResources,
    project: (Double, Double, FloatArray, Float) -> Boolean,
) {
    val w = size.width
    val h = size.height
    val isRed = cfg.skyNightVisionRed
    val horizonStrokeColor = nightTintColor(Color(0xAA4FD1C5), isRed, 0.55f)
    val groundFillColor = when {
        isArOverlay -> Color(0x33000000)
        isRed -> Color(0xCC120101)
        else -> Color(0xBF050A14)
    }

    if (cfg.skyShowDsos) {
        val dsoColor = nightTintColor(Color(0xCC5CE1E6), isRed, 0.72f)
        res.smallGridPaint.color = if (isRed) 0xBBDD3030.toInt() else 0xBB7CE8EC.toInt()
        val dsoMagCutoff = if (fovDeg <= 40.0) 10.5 else if (fovDeg <= 70.0) 8.5 else 6.5
        for (dso in cat.dsos) {
            if (dso.magnitude > dsoMagCutoff) continue
            snap.matrix.j2000ToAzAlt(dso.unitVec.x, dso.unitVec.y, dso.unitVec.z, true, res.azAlt)
            if (mode == SkyViewMode.DOME && res.azAlt[1] < 0.0) continue
            if (!project(res.azAlt[0], res.azAlt[1], res.xy, 30f)) continue
            val sx = res.xy[0]; val sy = res.xy[1]
            val c = if (res.azAlt[1] < 0.0) dsoColor.copy(alpha = 0.25f) else dsoColor
            drawDsoSymbol(dso.type, Offset(sx, sy), c, res.dsoDashEffect)
            if (res.azAlt[1] >= 0.0 && (dso.magnitude <= 5.5 || fovDeg <= 55.0)) {
                val label = if (dso.name.isNotBlank() && fovDeg <= 45.0) "${dso.id} ${dso.name}" else dso.id
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(label, sx + 12f, sy + 6f, res.smallGridPaint)
                }
            }
        }
    }

    if (cfg.skyShowMeteorShowers) {
        val radiantColor = nightTintColor(Color(0xFFF59E0B), isRed, 0.85f)
        res.smallGridPaint.color = if (isRed) 0xDDFF3333.toInt() else 0xDDFBBF24.toInt()
        for (sh in cat.meteorShowers) {
            if (!sh.isActiveOn(snap.month1Based, snap.dayOfMonth)) continue
            snap.matrix.j2000ToAzAlt(sh.unitVec.x, sh.unitVec.y, sh.unitVec.z, true, res.azAlt)
            if (res.azAlt[1] < -2.0) continue
            if (!project(res.azAlt[0], res.azAlt[1], res.xy, 40f)) continue
            val sx = res.xy[0]; val sy = res.xy[1]
            for (ray in 0 until 6) {
                val a = ray * (PI / 3.0)
                drawLine(
                    color = radiantColor,
                    start = Offset(sx + (cos(a) * 5.0).toFloat(), sy + (sin(a) * 5.0).toFloat()),
                    end = Offset(sx + (cos(a) * 14.0).toFloat(), sy + (sin(a) * 14.0).toFloat()),
                    strokeWidth = 2f,
                )
            }
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText("${sh.name} Radiant", sx + 16f, sy + 6f, res.smallGridPaint)
            }
        }
    }

    if (cfg.skyShowHorizon) {
        if (mode == SkyViewMode.DOME) {
            val domeR = SkyProjectionAndEvents.domeRadius(w, h)
            drawCircle(
                color = horizonStrokeColor,
                radius = domeR,
                center = Offset(w * 0.5f, h * 0.5f),
                style = Stroke(width = 2.5f),
            )
        } else {
            res.scratchPath.reset()
            var started = false
            var firstX = 0f
            var lastX = w
            for (azStep in 0..360 step 5) {
                val ok = project(azStep.toDouble(), 0.0, res.xy, w)
                if (ok && res.xy[0] >= -w && res.xy[0] <= 2f * w && res.xy[1] >= -h && res.xy[1] <= 2f * h) {
                    if (!started) {
                        res.scratchPath.moveTo(res.xy[0], res.xy[1])
                        firstX = res.xy[0]
                        started = true
                    } else if (hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.45f) {
                        res.scratchPath.lineTo(res.xy[0], res.xy[1])
                        lastX = res.xy[0]
                    }
                    res.xy2[0] = res.xy[0]; res.xy2[1] = res.xy[1]
                }
            }
            if (started && centerAltDeg < 45.0) {
                res.scratchPath.lineTo(lastX, h + 100f)
                res.scratchPath.lineTo(firstX, h + 100f)
                res.scratchPath.close()
                drawPath(res.scratchPath, color = groundFillColor)
            }
            drawAzimuthRing(0.0, horizonStrokeColor, 2.5f, null, res.xy, res.xy2, project)
        }

        res.cardinalPaint.color = if (isRed) 0xEEFF3333.toInt() else 0xEE5CE1E6.toInt()
        for ((az, label) in SKY_CARDINALS) {
            res.cardinalPaint.textSize = if (label.length == 1) 32f else 22f
            val altPos = if (mode == SkyViewMode.DOME) -4.5 else 2.2
            if (project(az, altPos, res.xy, 40f)) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(label, res.xy[0], res.xy[1] + 10f, res.cardinalPaint)
                }
            }
        }

        res.smallGridPaint.color = if (isRed) 0x99FF4444.toInt() else 0x99A5F3FC.toInt()
        if (project(0.0, 90.0, res.xy, 20f)) {
            drawLine(horizonStrokeColor, Offset(res.xy[0] - 8f, res.xy[1]), Offset(res.xy[0] + 8f, res.xy[1]), 2f)
            drawLine(horizonStrokeColor, Offset(res.xy[0], res.xy[1] - 8f), Offset(res.xy[0], res.xy[1] + 8f), 2f)
            drawIntoCanvas { it.nativeCanvas.drawText("Z", res.xy[0] + 10f, res.xy[1] - 6f, res.smallGridPaint) }
        }
        if (mode == SkyViewMode.LOOK_AROUND && project(0.0, -90.0, res.xy, 20f)) {
            drawCircle(horizonStrokeColor.copy(alpha = 0.45f), 6f, Offset(res.xy[0], res.xy[1]), style = Stroke(1.8f))
            drawIntoCanvas { it.nativeCanvas.drawText("Nadir", res.xy[0] + 10f, res.xy[1] + 6f, res.smallGridPaint) }
        }
    }
}

private val SKY_CARDINALS = listOf(
    0.0 to "N", 45.0 to "NE", 90.0 to "E", 135.0 to "SE",
    180.0 to "S", 225.0 to "SW", 270.0 to "W", 315.0 to "NW",
)

private fun DrawScope.drawClosedCelestialBand(
    vectors: List<SkyAstronomyMath.Vec3>,
    snap: SkyRenderSnapshot,
    azAltBuf: DoubleArray,
    xyBuf: FloatArray,
    xy2Buf: FloatArray,
    color: Color,
    strokeWidth: Float,
    pathEffect: PathEffect? = null,
    project: (Double, Double, FloatArray, Float) -> Boolean,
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
                pathEffect = pathEffect,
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
    project: (Double, Double, FloatArray, Float) -> Boolean,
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
                pathEffect = pathEffect,
            )
        }
        xy2[0] = xy[0]
        xy2[1] = xy[1]
        prevOk = ok
    }
}

private fun DrawScope.drawDsoSymbol(
    type: SkyDsoType,
    center: Offset,
    color: Color,
    dsoDashEffect: PathEffect,
) {
    when (type) {
        SkyDsoType.GALAXY -> {
            drawOval(
                color = color,
                topLeft = Offset(center.x - 10f, center.y - 5.5f),
                size = Size(20f, 11f),
                style = Stroke(2f),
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
                style = Stroke(width = 2f, pathEffect = dsoDashEffect),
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
                style = Stroke(2f),
            )
        }
    }
}
