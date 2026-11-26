package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.FftBin
import com.example.utils.MmiScale
import com.example.utils.STANDARD_GRAVITY_MPS2
import com.example.utils.VibrationGraphPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * 60 FPS live 3-axis scrolling seismogram plotting high-pass/band-pass filtered X, Y, Z
 * acceleration waveforms plus vector magnitude and clear dashed `±T` adaptive trigger
 * threshold lines.
 */
@Composable
fun SeismogramLiveGraph(
    points: List<VibrationGraphPoint>,
    windowSeconds: Int,
    thresholdMps2: Float,
    isTriggered: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val magColor = if (isTriggered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val axisXColor = if (isDarkTheme) Color(0xFF4DD0E1) else Color(0xFF00838F)
    val axisYColor = if (isDarkTheme) Color(0xFFFFB74D) else Color(0xFFEF6C00)
    val axisZColor = if (isDarkTheme) Color(0xFFCE93D8) else Color(0xFF6A1B9A)
    val (_, warnColor) = semanticWarningColors(isDarkTheme)
    val (_, errorColor) = semanticErrorColors(isDarkTheme)
    val thresholdColor = if (isTriggered) errorColor else warnColor

    val description = stringResource(R.string.vibration_seismogram_description)

    val maxAbsObserved = points.fold(0f) { acc, pt ->
        max(
            acc,
            max(
                pt.magnitudeMps2,
                max(abs(pt.ax), max(abs(pt.ay), abs(pt.az))),
            ),
        )
    }
    val yLimit = max(max(thresholdMps2 * 1.45f, maxAbsObserved * 1.15f), 0.35f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
            .testTag("vibration_seismogram_graph"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TraceLegendDot(label = "X", color = axisXColor)
                TraceLegendDot(label = "Y", color = axisYColor)
                TraceLegendDot(label = "Z", color = axisZColor)
                TraceLegendDot(label = "|a|", color = magColor)
            }

            Surface(
                shape = CircleShape,
                color = thresholdColor.copy(alpha = 0.16f),
            ) {
                Text(
                    text = stringResource(R.string.vibration_threshold_badge, thresholdMps2),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = thresholdColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkTheme) 0.45f else 0.55f)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                val width = size.width
                val height = size.height
                if (width <= 1f || height <= 1f) return@Canvas

                val midY = height * 0.5f
                val halfH = height * 0.46f

                fun valueToY(v: Float): Float {
                    val norm = (v / yLimit).coerceIn(-1f, 1f)
                    return midY - norm * halfH
                }

                // Horizontal gridlines (+50%, 0, -50%)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, valueToY(yLimit * 0.5f)),
                    end = Offset(width, valueToY(yLimit * 0.5f)),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = zeroLineColor,
                    start = Offset(0f, midY),
                    end = Offset(width, midY),
                    strokeWidth = 1.25.dp.toPx(),
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, valueToY(-yLimit * 0.5f)),
                    end = Offset(width, valueToY(-yLimit * 0.5f)),
                    strokeWidth = 1.dp.toPx(),
                )

                // Vertical time gridlines (4 divisions)
                for (i in 1..3) {
                    val gx = width * (i / 4f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.35f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Clear dashed adaptive trigger threshold lines (+T and -T)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                val posThreshY = valueToY(thresholdMps2)
                val negThreshY = valueToY(-thresholdMps2)
                drawLine(
                    color = thresholdColor.copy(alpha = 0.9f),
                    start = Offset(0f, posThreshY),
                    end = Offset(width, posThreshY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect,
                )
                drawLine(
                    color = thresholdColor.copy(alpha = 0.55f),
                    start = Offset(0f, negThreshY),
                    end = Offset(width, negThreshY),
                    strokeWidth = 1.25.dp.toPx(),
                    pathEffect = dashEffect,
                )

                if (points.size >= 2) {
                    val latestNs = points.last().timestampNs
                    val spanNs = (windowSeconds.coerceAtLeast(1) * 1_000_000_000L).toFloat()

                    val pathX = Path()
                    val pathY = Path()
                    val pathZ = Path()
                    val pathMag = Path()

                    points.forEachIndexed { idx, pt ->
                        val ageNs = (latestNs - pt.timestampNs).coerceAtLeast(0L).toFloat()
                        val x = width * (1f - (ageNs / spanNs).coerceIn(0f, 1f))
                        val yX = valueToY(pt.ax)
                        val yY = valueToY(pt.ay)
                        val yZ = valueToY(pt.az)
                        val yM = valueToY(pt.magnitudeMps2)
                        if (idx == 0) {
                            pathX.moveTo(x, yX)
                            pathY.moveTo(x, yY)
                            pathZ.moveTo(x, yZ)
                            pathMag.moveTo(x, yM)
                        } else {
                            pathX.lineTo(x, yX)
                            pathY.lineTo(x, yY)
                            pathZ.lineTo(x, yZ)
                            pathMag.lineTo(x, yM)
                        }
                    }

                    val axisStroke = Stroke(
                        width = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    drawPath(path = pathX, color = axisXColor.copy(alpha = 0.85f), style = axisStroke)
                    drawPath(path = pathY, color = axisYColor.copy(alpha = 0.85f), style = axisStroke)
                    drawPath(path = pathZ, color = axisZColor.copy(alpha = 0.85f), style = axisStroke)

                    drawPath(
                        path = pathMag,
                        color = magColor,
                        style = Stroke(
                            width = 2.1.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            // Corner Y-scale & window readout
            Text(
                text = String.format(Locale.US, "±%.2f m/s²", yLimit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = "-${windowSeconds}s → 0s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * 60 FPS live FFT Frequency Spectrum graph (`Hz` vs Acceleration Amplitude `m/s²`)
 * with dominant frequency vertical marker and peak readout badge.
 */
@Composable
fun FftSpectrumGraph(
    spectrum: List<FftBin>,
    dominantFrequencyHz: Float,
    sampleRateHz: Float,
    fftWindowSize: Int,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val barColor = MaterialTheme.colorScheme.primary
    val peakAccent = MaterialTheme.colorScheme.tertiary
    val description = stringResource(R.string.vibration_fft_description)

    val maxFreqHz = (sampleRateHz * 0.5f).coerceAtLeast(25f)
    val maxAmp = spectrum.maxOfOrNull { it.amplitudeMps2 }?.coerceAtLeast(0.05f) ?: 0.5f
    val yMax = max(maxAmp * 1.18f, 0.1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
            .testTag("vibration_fft_graph"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "N = $fftWindowSize • Hann FFT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = if (dominantFrequencyHz > 0f) {
                        stringResource(R.string.vibration_peak_freq_badge, dominantFrequencyHz)
                    } else {
                        "— Hz"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkTheme) 0.45f else 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            if (spectrum.isEmpty()) {
                Text(
                    text = stringResource(R.string.vibration_fft_collecting, fftWindowSize),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 18.dp),
                ) {
                    val width = size.width
                    val height = size.height
                    if (width <= 1f || height <= 1f) return@Canvas

                    // Horizontal amplitude gridlines
                    for (i in 1..3) {
                        val gy = height * (1f - i / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, gy),
                            end = Offset(width, gy),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    // Baseline
                    drawLine(
                        color = gridColor.copy(alpha = 0.85f),
                        start = Offset(0f, height),
                        end = Offset(width, height),
                        strokeWidth = 1.25.dp.toPx(),
                    )

                    // Vertical frequency gridlines (25%, 50%, 75%)
                    for (i in 1..3) {
                        val gx = width * (i / 4f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.35f),
                            start = Offset(gx, 0f),
                            end = Offset(gx, height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val binStepPx = (width / spectrum.size.coerceAtLeast(1).toFloat()).coerceAtLeast(1.5f)
                    val barW = (binStepPx * 0.72f).coerceIn(1.5f, 8.dp.toPx())
                    val envelopePath = Path()
                    val fillPath = Path()

                    spectrum.forEachIndexed { idx, bin ->
                        val x = ((bin.frequencyHz / maxFreqHz).coerceIn(0f, 1f)) * width
                        val ampFrac = (bin.amplitudeMps2 / yMax).coerceIn(0f, 1f)
                        val topY = height * (1f - ampFrac)
                        val isNearPeak = dominantFrequencyHz > 0f &&
                            abs(bin.frequencyHz - dominantFrequencyHz) <= (maxFreqHz / spectrum.size.coerceAtLeast(1)) * 1.5f

                        drawRoundRect(
                            color = if (isNearPeak) peakAccent else barColor.copy(alpha = 0.65f),
                            topLeft = Offset((x - barW * 0.5f).coerceAtLeast(0f), topY),
                            size = Size(barW, (height - topY).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )

                        if (idx == 0) {
                            envelopePath.moveTo(x, topY)
                            fillPath.moveTo(x, height)
                            fillPath.lineTo(x, topY)
                        } else {
                            envelopePath.lineTo(x, topY)
                            fillPath.lineTo(x, topY)
                        }
                    }
                    val lastX = ((spectrum.last().frequencyHz / maxFreqHz).coerceIn(0f, 1f)) * width
                    fillPath.lineTo(lastX, height)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(barColor.copy(alpha = 0.18f), Color.Transparent),
                        ),
                    )
                    drawPath(
                        path = envelopePath,
                        color = barColor,
                        style = Stroke(
                            width = 1.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )

                    // Dominant frequency vertical marker
                    if (dominantFrequencyHz > 0f && dominantFrequencyHz <= maxFreqHz) {
                        val peakX = (dominantFrequencyHz / maxFreqHz).coerceIn(0f, 1f) * width
                        drawLine(
                            color = peakAccent,
                            start = Offset(peakX, 0f),
                            end = Offset(peakX, height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                        )
                    }
                }

                // Scale labels
                Text(
                    text = String.format(Locale.US, "%.2f m/s²", yMax),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "0 Hz",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f Hz", maxFreqHz * 0.5f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f Hz", maxFreqHz),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Color-coded Modified Mercalli Intensity (MMI I..XII) badge and PGA card component.
 */
@Composable
fun MmiIntensityBadge(
    mmi: MmiScale,
    pgaMps2: Float,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    val (targetBg, targetFg) = when (mmi) {
        MmiScale.I, MmiScale.II, MmiScale.III -> goodBg to goodFg
        MmiScale.IV, MmiScale.V -> warnBg to warnFg
        else -> errBg to errFg
    }
    val containerColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(220),
        label = "mmi_badge_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetFg,
        animationSpec = tween(220),
        label = "mmi_badge_fg",
    )

    val pgaG = pgaMps2 / STANDARD_GRAVITY_MPS2

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vibration_mmi_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                    modifier = Modifier.size(54.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = mmi.roman,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = contentColor,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.vibration_mmi_card_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${stringResource(R.string.vibration_mmi_label, mmi.roman)} • ${mmi.descriptor}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.vibration_metric_pga),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = String.format(Locale.US, "%.2f m/s²", pgaMps2),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = String.format(Locale.US, "%.3f g", pgaG),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TraceLegendDot(
    label: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
