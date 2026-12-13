package com.compass.app.ui.sky

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.compass.app.data.AppSettings
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyIndianNames
import com.compass.app.utils.EnuVec3
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyCameraBasisEnu
import com.compass.app.utils.SkyNorthEdgeMath
import com.compass.app.utils.SkyPlanetEngine
import com.compass.app.utils.SkyProjectionAndEvents
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

internal fun DrawScope.drawSkySolarSystemAndGuidance(
    cat: SkyCatalog,
    snap: SkyRenderSnapshot,
    cfg: AppSettings,
    mode: SkyViewMode,
    camera: SkyProjectionAndEvents.StereographicCamera?,
    selectedTarget: SkyProjectionAndEvents.SkyTarget?,
    findTarget: SkyProjectionAndEvents.SkyTarget?,
    pathPoints: List<SkyProjectionAndEvents.SkyPathPoint>,
    poleFinderMode: PoleFinderMode,
    res: SkyCanvasResources,
    project: (Double, Double, FloatArray, Float) -> Boolean,
) {
    val w = size.width
    val h = size.height
    val isRed = cfg.skyNightVisionRed

    if (cfg.skyShowPlanets) {
        res.planetLabelPaint.color = if (isRed) 0xFFFF3838.toInt() else 0xFFFFF3C4.toInt()
        for (planet in snap.planets) {
            val hor = SkyAstronomyMath.equatorialToHorizontal(
                planet.raHoursDate, planet.decDegDate, snap.latDeg, snap.lstDeg, true,
            )
            if (mode == SkyViewMode.DOME && hor.altitudeDeg < -1.0) continue
            if (!project(hor.azimuthDeg, hor.altitudeDeg, res.xy, 40f)) continue
            val sx = res.xy[0]; val sy = res.xy[1]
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
                    style = Stroke(width = 2.2f),
                )
            }
            val indian = SkyIndianNames.planetNames[planet.id]?.primary
            val label = SkyIndianNames.formatLabel(planet.id.englishName, indian, cfg.skyNamesLanguage)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(label, sx + discR + 8f, sy + 8f, res.planetLabelPaint)
            }
        }
    }

    if (cfg.skyShowSunMoon) {
        val sunHor = SkyAstronomyMath.equatorialToHorizontal(
            snap.sun.raHoursDate, snap.sun.decDegDate, snap.latDeg, snap.lstDeg, true,
        )
        if ((mode != SkyViewMode.DOME || sunHor.altitudeDeg >= -1.0) &&
            project(sunHor.azimuthDeg, sunHor.altitudeDeg, res.xy, 60f)
        ) {
            val sx = res.xy[0]; val sy = res.xy[1]
            val sunColor = if (isRed) Color(0xFFFF3838) else Color(0xFFFFD54F)
            val alpha = if (sunHor.altitudeDeg < 0.0) 0.35f else 1.0f
            drawCircle(sunColor.copy(alpha = 0.25f * alpha), 28f, Offset(sx, sy))
            drawCircle(sunColor.copy(alpha = alpha), 15f, Offset(sx, sy))
            res.planetLabelPaint.color = if (isRed) 0xFFFF4444.toInt() else 0xFFFFE082.toInt()
            val label = SkyIndianNames.formatLabel("Sun", SkyIndianNames.sunName.primary, cfg.skyNamesLanguage)
            drawIntoCanvas { it.nativeCanvas.drawText(label, sx + 20f, sy + 8f, res.planetLabelPaint) }
        }

        val moonGeo = SkyAstronomyMath.equatorialToHorizontal(
            snap.moon.raHoursDate, snap.moon.decDegDate, snap.latDeg, snap.lstDeg, false,
        )
        val moonTopoAlt = SkyAstronomyMath.applyLunarParallaxDeg(moonGeo.altitudeDeg, snap.moon.distanceKm)
        val moonAlt = moonTopoAlt + SkyAstronomyMath.atmosphericRefractionDeg(moonTopoAlt)
        if ((mode != SkyViewMode.DOME || moonAlt >= -1.0) &&
            project(moonGeo.azimuthDeg, moonAlt, res.xy, 60f)
        ) {
            val mx = res.xy[0]; val my = res.xy[1]
            val alpha = if (moonAlt < 0.0) 0.4f else 1.0f
            drawMoonPhaseDisc(
                center = Offset(mx, my),
                radius = 15f,
                phaseFraction = snap.moon.phaseFraction,
                isRed = isRed,
                alpha = alpha,
                path = res.scratchPath,
            )
            res.planetLabelPaint.color = if (isRed) 0xFFFF4444.toInt() else 0xFFF1F5F9.toInt()
            val label = SkyIndianNames.formatLabel("Moon", SkyIndianNames.moonName.primary, cfg.skyNamesLanguage)
            drawIntoCanvas { it.nativeCanvas.drawText(label, mx + 20f, my + 8f, res.planetLabelPaint) }
        }
    }

    if (pathPoints.size >= 2) {
        val pathColor = nightTintColor(Color(0xFF38BDF8), isRed, 0.85f)
        res.smallGridPaint.color = if (isRed) 0xEEFF4040.toInt() else 0xEE7DD3FC.toInt()
        var prevOk = false
        for (pt in pathPoints) {
            val ok = project(pt.azDeg, pt.altDeg, res.xy, 100f)
            if (ok && prevOk && hypot(res.xy[0] - res.xy2[0], res.xy[1] - res.xy2[1]) < w * 0.6f) {
                drawLine(
                    color = if (pt.altDeg >= 0.0) pathColor else pathColor.copy(alpha = 0.35f),
                    start = Offset(res.xy2[0], res.xy2[1]),
                    end = Offset(res.xy[0], res.xy[1]),
                    strokeWidth = 3.0f,
                    pathEffect = if (pt.altDeg < 0.0) res.dashedEffect else null,
                )
            }
            if (ok && pt.hourOffset % 2 == 0) {
                drawCircle(pathColor, 4.5f, Offset(res.xy[0], res.xy[1]))
                if (pt.hourOffset % 4 == 0 && pt.hourOffset > 0) {
                    drawIntoCanvas {
                        it.nativeCanvas.drawText("+${pt.hourOffset}h", res.xy[0] + 7f, res.xy[1] - 6f, res.smallGridPaint)
                    }
                }
            }
            res.xy2[0] = res.xy[0]; res.xy2[1] = res.xy[1]
            prevOk = ok
        }
    }

    if (poleFinderMode == PoleFinderMode.POLARIS_NORTH) {
        val dubhe = cat.starsById[33]
        val merak = cat.starsById[77]
        val polaris = cat.starsById[47]
        if (dubhe != null && merak != null && polaris != null) {
            snap.matrix.j2000ToAzAlt(merak.unitVec.x, merak.unitVec.y, merak.unitVec.z, true, res.azAlt)
            snap.matrix.j2000ToAzAlt(dubhe.unitVec.x, dubhe.unitVec.y, dubhe.unitVec.z, true, res.azAlt2)
            val guideColor = nightTintColor(Color(0xFF34D399), isRed, 0.9f)
            val okM = project(res.azAlt[0], res.azAlt[1], res.xy, 180f)
            val okD = project(res.azAlt2[0], res.azAlt2[1], res.xy2, 180f)
            if (okM && okD) {
                drawLine(guideColor, Offset(res.xy[0], res.xy[1]), Offset(res.xy2[0], res.xy2[1]), strokeWidth = 4f)
            }
            snap.matrix.j2000ToAzAlt(polaris.unitVec.x, polaris.unitVec.y, polaris.unitVec.z, true, res.azAlt)
            val okP = project(res.azAlt[0], res.azAlt[1], res.xy, 180f)
            if (okD && okP) {
                drawLine(
                    guideColor,
                    Offset(res.xy2[0], res.xy2[1]),
                    Offset(res.xy[0], res.xy[1]),
                    strokeWidth = 3.5f,
                    pathEffect = res.dashedEffect,
                )
            }
            if (okP) {
                drawCircle(guideColor, 20f, Offset(res.xy[0], res.xy[1]), style = Stroke(3.5f))
            }
        }
    } else if (poleFinderMode == PoleFinderMode.SOUTHERN_CROSS) {
        val gacrux = cat.starsById[24]
        val acrux = cat.starsById[13]
        if (gacrux != null && acrux != null) {
            val guideColor = nightTintColor(Color(0xFF34D399), isRed, 0.9f)
            snap.matrix.j2000ToAzAlt(gacrux.unitVec.x, gacrux.unitVec.y, gacrux.unitVec.z, true, res.azAlt)
            snap.matrix.j2000ToAzAlt(acrux.unitVec.x, acrux.unitVec.y, acrux.unitVec.z, true, res.azAlt2)
            val okG = project(res.azAlt[0], res.azAlt[1], res.xy, 180f)
            val okA = project(res.azAlt2[0], res.azAlt2[1], res.xy2, 180f)
            if (okG && okA) {
                drawLine(guideColor, Offset(res.xy[0], res.xy[1]), Offset(res.xy2[0], res.xy2[1]), strokeWidth = 4f)
            }
            val scpHor = SkyAstronomyMath.equatorialToHorizontal(0.0, -90.0, snap.latDeg, snap.lstDeg, false)
            val okScp = project(scpHor.azimuthDeg, scpHor.altitudeDeg, res.xy, 180f)
            if (okA && okScp) {
                drawLine(
                    guideColor,
                    Offset(res.xy2[0], res.xy2[1]),
                    Offset(res.xy[0], res.xy[1]),
                    strokeWidth = 3.5f,
                    pathEffect = res.dashedEffect,
                )
                drawCircle(guideColor, 18f, Offset(res.xy[0], res.xy[1]), style = Stroke(3.5f))
            }
        }
    }

    selectedTarget?.let { sel ->
        val hor = SkyAstronomyMath.equatorialToHorizontal(
            sel.raHoursDate, sel.decDegDate, snap.latDeg, snap.lstDeg, true,
        )
        if (project(hor.azimuthDeg, hor.altitudeDeg, res.xy, 40f)) {
            val ringColor = nightTintColor(Color(0xFF60A5FA), isRed, 0.95f)
            drawCircle(ringColor, 20f, Offset(res.xy[0], res.xy[1]), style = Stroke(3f))
        }
    }

    findTarget?.let { target ->
        val targetHor = SkyAstronomyMath.equatorialToHorizontal(
            target.raHoursDate, target.decDegDate, snap.latDeg, snap.lstDeg, true,
        )
        val targetEnu = EnuVec3.fromAzAlt(targetHor.azimuthDeg, targetHor.altitudeDeg)
        val sepDeg = if (camera != null) {
            Math.toDegrees(acos(camera.basisEnu.forward.dot(targetEnu).coerceIn(-1.0, 1.0)))
        } else {
            90.0
        }
        val isLocked = mode == SkyViewMode.LOOK_AROUND && camera != null && sepDeg <= 2.0
        val ringColor = when {
            isRed -> Color(0xFFFF3B3B)
            isLocked -> Color(0xFF22C55E)
            else -> Color(0xFFF59E0B)
        }

        if (project(targetHor.azimuthDeg, targetHor.altitudeDeg, res.xy, 0f)) {
            drawCircle(ringColor, 26f, Offset(res.xy[0], res.xy[1]), style = Stroke(3.5f))
            drawCircle(ringColor.copy(alpha = 0.25f), 34f, Offset(res.xy[0], res.xy[1]), style = Stroke(1.8f))
        }

        if (mode == SkyViewMode.LOOK_AROUND && camera != null) {
            val cx = w * 0.5f
            val cy = h * 0.5f
            if (isLocked) {
                drawCircle(ringColor, 46f, Offset(cx, cy), style = Stroke(5f))
            } else {
                drawCircle(ringColor.copy(alpha = 0.55f), 28f, Offset(cx, cy), style = Stroke(2.2f))
                val xCam = targetEnu.dot(camera.basisEnu.right)
                val yCam = targetEnu.dot(camera.basisEnu.up)
                val angle = if (hypot(xCam, yCam) > 1e-6) atan2(-yCam, xCam) else -PI * 0.5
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

    // Screen-edge "N" pointer so users can always orient toward True North (especially near zenith)
    if (mode == SkyViewMode.LOOK_AROUND && camera != null) {
        drawNorthEdgePointer(
            camera = camera,
            isRed = isRed,
            res = res,
        )
    }
}

private fun DrawScope.drawNorthEdgePointer(
    camera: SkyProjectionAndEvents.StereographicCamera,
    isRed: Boolean,
    res: SkyCanvasResources,
) {
    val w = size.width
    val h = size.height
    val topInset = (h * 0.14f).coerceIn(110f, 220f)
    val bottomInset = (h * 0.14f).coerceIn(120f, 230f)
    val sideInset = 34f
    val indicator = SkyNorthEdgeMath.computeNorthEdgeIndicator(
        basis = camera.basisEnu,
        fovDeg = camera.fovDeg,
        width = w,
        height = h,
        insetLeft = sideInset,
        insetTop = topInset,
        insetRight = sideInset,
        insetBottom = bottomInset,
    )
    if (!indicator.visible) return

    val badgeBg = if (isRed) Color(0xCC2A0404) else Color(0xCC0B1730)
    val accent = if (isRed) Color(0xFFFF3838) else Color(0xFF38BDF8)
    val radius = 19f
    val center = Offset(indicator.x, indicator.y)

    // Small outward chevron pointing directly toward True North along the edge
    val a = indicator.angleRad.toDouble()
    val tipDist = radius + 9f
    val baseDist = radius + 1f
    val tip = Offset(
        center.x + (cos(a) * tipDist).toFloat(),
        center.y + (sin(a) * tipDist).toFloat(),
    )
    val leftWing = Offset(
        center.x + (cos(a - 0.36) * baseDist).toFloat(),
        center.y + (sin(a - 0.36) * baseDist).toFloat(),
    )
    val rightWing = Offset(
        center.x + (cos(a + 0.36) * baseDist).toFloat(),
        center.y + (sin(a + 0.36) * baseDist).toFloat(),
    )
    res.scratchPath.reset()
    res.scratchPath.moveTo(tip.x, tip.y)
    res.scratchPath.lineTo(leftWing.x, leftWing.y)
    res.scratchPath.lineTo(rightWing.x, rightWing.y)
    res.scratchPath.close()
    drawPath(res.scratchPath, color = accent)

    drawCircle(color = badgeBg, radius = radius, center = center)
    drawCircle(color = accent.copy(alpha = 0.85f), radius = radius, center = center, style = Stroke(2.2f))

    // Upright "N" text relative to the screen
    res.cardinalPaint.color = if (isRed) 0xFFFF4D4D.toInt() else 0xFFE0F2FE.toInt()
    res.cardinalPaint.textSize = 24f
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText("N", center.x, center.y + 8.5f, res.cardinalPaint)
    }
}

private fun DrawScope.drawMoonPhaseDisc(
    center: Offset,
    radius: Float,
    phaseFraction: Double,
    isRed: Boolean,
    alpha: Float,
    path: Path,
) {
    val litColor = if (isRed) Color(0xFFFF3838).copy(alpha = alpha) else Color(0xFFF8FAFC).copy(alpha = alpha)
    val darkColor = if (isRed) Color(0xFF2B0606).copy(alpha = alpha) else Color(0xFF1E293B).copy(alpha = alpha)

    drawCircle(color = darkColor, radius = radius, center = center)
    drawCircle(color = litColor.copy(alpha = 0.35f * alpha), radius = radius, center = center, style = Stroke(1.5f))

    val f = ((phaseFraction % 1.0) + 1.0) % 1.0
    val angle = f * 2.0 * PI
    val termX = (cos(angle) * radius).toFloat()
    val waxing = f < 0.5

    path.reset()
    val oval = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    if (waxing) {
        path.arcTo(oval, -90f, 180f, true)
        val innerWidth = abs(termX).coerceAtLeast(0.5f)
        val innerOval = Rect(center.x - innerWidth, center.y - radius, center.x + innerWidth, center.y + radius)
        if (termX > 0f) {
            path.arcTo(innerOval, 90f, -180f, false)
        } else {
            path.arcTo(innerOval, 90f, 180f, false)
        }
    } else {
        path.arcTo(oval, 90f, 180f, true)
        val innerWidth = abs(termX).coerceAtLeast(0.5f)
        val innerOval = Rect(center.x - innerWidth, center.y - radius, center.x + innerWidth, center.y + radius)
        if (termX < 0f) {
            path.arcTo(innerOval, -90f, 180f, false)
        } else {
            path.arcTo(innerOval, -90f, -180f, false)
        }
    }
    path.close()
    drawPath(path, color = litColor)
}

internal fun hitTestSkyObject(
    tap: Offset,
    width: Float,
    height: Float,
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    settings: AppSettings,
    viewMode: SkyViewMode,
    cameraBasis: SkyCameraBasisEnu,
    domeNorthAzDeg: Double,
    fovDeg: Double,
): SkyProjectionAndEvents.SkyTarget? {
    val xy = FloatArray(2)
    val azAlt = DoubleArray(2)
    val camera = if (viewMode == SkyViewMode.LOOK_AROUND) {
        SkyProjectionAndEvents.StereographicCamera.fromBasisEnu(cameraBasis, fovDeg, width, height)
    } else null

    fun project(az: Double, alt: Double): Boolean = if (camera != null) {
        camera.projectAzAlt(az, alt, xy, 40f)
    } else {
        SkyProjectionAndEvents.projectDome(az, alt, width, height, domeNorthAzDeg, xy)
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
