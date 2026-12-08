package com.compass.app.ui.birthday

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.compass.app.data.SkyCatalog
import com.compass.app.ui.sky.SkyRenderSnapshot
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.sin

data class BirthdaySkyShareOptions(
    val hidePlaceAndCoordinates: Boolean = true,
    val includePersonName: Boolean = false,
    val personName: String = "",
    val dateTimeText: String,
    val placeLabel: String,
    val coordinatesText: String,
    val moonSummaryLine: String,
    val footerOfflineLabel: String,
    val shareTitle: String,
    val shareChooserTitle: String,
)

/**
 * Renders the Birthday Sky dome chart (real bundled stars, constellation lines, ecliptic,
 * Sun, Moon with phase, and planets) to a PNG inside [Context.getCacheDir] and shares it
 * via [FileProvider] with zero storage or network permissions.
 */
object BirthdaySkyShareBitmap {

    private const val BITMAP_WIDTH = 1080
    private const val BITMAP_HEIGHT = 1350
    private const val SHARED_DIR = "shared_sky"
    private const val SHARED_FILE = "birthday_sky.png"

    suspend fun renderAndShare(
        context: Context,
        catalog: SkyCatalog,
        snapshot: SkyRenderSnapshot,
        options: BirthdaySkyShareOptions,
    ): Boolean {
        val file = withContext(Dispatchers.Default) {
            val bitmap = renderDomeBitmap(catalog, snapshot, options)
            try {
                val dir = File(context.cacheDir, SHARED_DIR)
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, SHARED_FILE)
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                    fos.flush()
                }
                outFile
            } finally {
                bitmap.recycle()
            }
        }

        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, options.shareTitle)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, options.shareChooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun renderDomeBitmap(
        catalog: SkyCatalog,
        snapshot: SkyRenderSnapshot,
        options: BirthdaySkyShareOptions,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(BITMAP_WIDTH, BITMAP_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = BITMAP_WIDTH.toFloat()
        val h = BITMAP_HEIGHT.toFloat()

        // Deep night gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(0xFF030712.toInt(), 0xFF0A1633.toInt(), 0xFF050B1C.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Header text
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 28f
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 24f
        }

        val headerTitle = if (options.includePersonName && options.personName.isNotBlank()) {
            "${options.personName} · ${options.shareTitle}"
        } else {
            options.shareTitle
        }
        canvas.drawText(headerTitle, w * 0.5f, 78f, titlePaint)
        canvas.drawText(options.dateTimeText, w * 0.5f, 122f, subtitlePaint)
        if (!options.hidePlaceAndCoordinates) {
            val placeLine = buildString {
                if (options.placeLabel.isNotBlank()) append(options.placeLabel)
                if (options.coordinatesText.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(options.coordinatesText)
                }
            }
            if (placeLine.isNotEmpty()) {
                canvas.drawText(placeLine, w * 0.5f, 158f, detailPaint)
            }
        }

        // Dome chart circle
        val cx = w * 0.5f
        val cy = 660f
        val domeR = 450f

        val domeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF07132B.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, domeR, domeBgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x5538BDF8
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawCircle(cx, cy, domeR, ringPaint)
        ringPaint.color = 0x2294A3B8
        ringPaint.strokeWidth = 1.5f
        canvas.drawCircle(cx, cy, domeR * (60f / 90f), ringPaint)
        canvas.drawCircle(cx, cy, domeR * (30f / 90f), ringPaint)

        // Helper projecting (az, alt) -> dome pixel inside (cx, cy, domeR) with North at top
        val outAzAlt = DoubleArray(2)
        fun projectDomePt(azDeg: Double, altDeg: Double, out: FloatArray): Boolean {
            if (altDeg < -0.5) return false
            val rFrac = ((90.0 - altDeg) / 90.0).coerceIn(0.0, 1.0).toFloat()
            val theta = Math.toRadians(azDeg)
            // Sky looking UP: North up, East left, South down, West right
            out[0] = cx - domeR * rFrac * sin(theta).toFloat()
            out[1] = cy - domeR * rFrac * cos(theta).toFloat()
            return true
        }

        // Ecliptic curve
        val eclPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55F59E0B
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val p1 = FloatArray(2)
        val p2 = FloatArray(2)
        var prevValid = false
        for (v in catalog.eclipticRing) {
            snapshot.matrix.j2000ToAzAlt(v.x, v.y, v.z, false, outAzAlt)
            val ok = projectDomePt(outAzAlt[0], outAzAlt[1], p2)
            if (ok && prevValid) {
                canvas.drawLine(p1[0], p1[1], p2[0], p2[1], eclPaint)
            }
            p1[0] = p2[0]
            p1[1] = p2[1]
            prevValid = ok
        }

        // Constellation lines
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x5560A5FA
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        val az1 = DoubleArray(2)
        val az2 = DoubleArray(2)
        for (c in catalog.constellations) {
            for ((aId, bId) in c.lines) {
                val sa = catalog.starsById[aId] ?: continue
                val sb = catalog.starsById[bId] ?: continue
                snapshot.matrix.j2000ToAzAlt(sa.unitVec.x, sa.unitVec.y, sa.unitVec.z, false, az1)
                snapshot.matrix.j2000ToAzAlt(sb.unitVec.x, sb.unitVec.y, sb.unitVec.z, false, az2)
                if (projectDomePt(az1[0], az1[1], p1) && projectDomePt(az2[0], az2[1], p2)) {
                    canvas.drawLine(p1[0], p1[1], p2[0], p2[1], linePaint)
                }
            }
        }

        // Stars
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC93C5FD.toInt()
            textSize = 18f
            textAlign = Paint.Align.LEFT
        }
        for (star in catalog.stars) {
            if (star.magnitude > 5.0) continue
            snapshot.matrix.j2000ToAzAlt(star.unitVec.x, star.unitVec.y, star.unitVec.z, false, outAzAlt)
            if (!projectDomePt(outAzAlt[0], outAzAlt[1], p1)) continue
            val radius = (4.8 - star.magnitude * 0.72).coerceIn(1.1, 5.2).toFloat()
            starPaint.color = star.argbColor
            canvas.drawCircle(p1[0], p1[1], radius, starPaint)
            if (star.magnitude <= 1.35 && star.name.isNotBlank()) {
                canvas.drawText(star.name, p1[0] + radius + 5f, p1[1] + 6f, labelPaint)
            }
        }

        // Planets
        val planetLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFDE68A.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        for (planet in snapshot.planets) {
            val hor = SkyAstronomyMath.equatorialToHorizontal(
                planet.raHoursDate, planet.decDegDate, snapshot.latDeg, snapshot.lstDeg, true,
            )
            if (!projectDomePt(hor.azimuthDeg, hor.altitudeDeg, p1)) continue
            starPaint.color = planet.id.argbColor
            canvas.drawCircle(p1[0], p1[1], 7f, starPaint)
            canvas.drawText(planet.id.englishName, p1[0] + 11f, p1[1] + 7f, planetLabelPaint)
        }

        // Sun (if above horizon)
        val sunHor = SkyAstronomyMath.equatorialToHorizontal(
            snapshot.sun.raHoursDate, snapshot.sun.decDegDate, snapshot.latDeg, snapshot.lstDeg, true,
        )
        if (projectDomePt(sunHor.azimuthDeg, sunHor.altitudeDeg, p1)) {
            starPaint.color = 0x44FBBF24
            canvas.drawCircle(p1[0], p1[1], 22f, starPaint)
            starPaint.color = 0xFFFDE047.toInt()
            canvas.drawCircle(p1[0], p1[1], 11f, starPaint)
            canvas.drawText("Sun", p1[0] + 16f, p1[1] + 7f, planetLabelPaint)
        }

        // Moon with phase (if above horizon)
        val moonHor = SkyAstronomyMath.equatorialToHorizontal(
            snapshot.moon.raHoursDate, snapshot.moon.decDegDate, snapshot.latDeg, snapshot.lstDeg, true,
        )
        if (projectDomePt(moonHor.azimuthDeg, moonHor.altitudeDeg, p1)) {
            val mr = 13f
            starPaint.color = 0xFF334155.toInt()
            canvas.drawCircle(p1[0], p1[1], mr, starPaint)
            starPaint.color = 0xFFF8FAFC.toInt()
            val illum = snapshot.moon.illuminationPercent / 100f
            val rect = RectF(p1[0] - mr, p1[1] - mr, p1[0] + mr, p1[1] + mr)
            if (illum > 0.05f) {
                val startAngle = if (snapshot.moon.isWaxing) -90f else 90f
                canvas.drawArc(rect, startAngle, 180f, true, starPaint)
                val innerW = mr * kotlin.math.abs(2f * illum - 1f)
                val innerRect = RectF(p1[0] - innerW, p1[1] - mr, p1[0] + innerW, p1[1] + mr)
                starPaint.color = if (illum >= 0.5f) 0xFFF8FAFC.toInt() else 0xFF334155.toInt()
                canvas.drawOval(innerRect, starPaint)
            }
            canvas.drawText("Moon", p1[0] + 18f, p1[1] + 7f, planetLabelPaint)
        }

        // Cardinal labels around dome perimeter (N top, E left, S bottom, W right)
        val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("N", cx, cy - domeR - 18f, cardinalPaint)
        canvas.drawText("S", cx, cy + domeR + 38f, cardinalPaint)
        canvas.drawText("E", cx - domeR - 26f, cy + 10f, cardinalPaint)
        canvas.drawText("W", cx + domeR + 26f, cy + 10f, cardinalPaint)

        // Moon summary & offline footer (never leaks coordinates when hidden)
        canvas.drawText(options.moonSummaryLine, w * 0.5f, 1210f, subtitlePaint)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 22f
        }
        canvas.drawText(options.footerOfflineLabel, w * 0.5f, 1278f, footerPaint)

        // Reference SkyProjectionAndEvents cleanly if needed (keep consistent dome geometry)
        val unusedDomeRef = SkyProjectionAndEvents.domeRadius(w, h)
        if (unusedDomeRef < 0f) return bmp
        return bmp
    }
}
