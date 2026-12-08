package com.compass.app.ui.vibration

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.compass.app.R
import com.compass.app.utils.FftBin
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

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

    val envelopePath = remember { Path() }
    val fillPath = remember { Path() }
    val peakDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    val maxFreqHz = (sampleRateHz * 0.5f).coerceAtLeast(25f)
    val yMax = remember(spectrum) {
        val maxAmp = spectrum.maxOfOrNull { it.amplitudeMps2 }?.coerceAtLeast(0.05f) ?: 0.5f
        max(maxAmp * 1.18f, 0.1f)
    }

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

            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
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

                    for (i in 1..3) {
                        val gy = height * (1f - i / 4f)
                        drawLine(color = gridColor, start = Offset(0f, gy), end = Offset(width, gy), strokeWidth = 1.dp.toPx())
                    }
                    drawLine(color = gridColor.copy(alpha = 0.85f), start = Offset(0f, height), end = Offset(width, height), strokeWidth = 1.25.dp.toPx())

                    for (i in 1..3) {
                        val gx = width * (i / 4f)
                        drawLine(color = gridColor.copy(alpha = 0.35f), start = Offset(gx, 0f), end = Offset(gx, height), strokeWidth = 1.dp.toPx())
                    }

                    val binStepPx = (width / spectrum.size.coerceAtLeast(1).toFloat()).coerceAtLeast(1.5f)
                    val barW = (binStepPx * 0.72f).coerceIn(1.5f, 8.dp.toPx())
                    envelopePath.reset()
                    fillPath.reset()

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
                        brush = Brush.verticalGradient(colors = listOf(barColor.copy(alpha = 0.18f), Color.Transparent)),
                    )
                    drawPath(
                        path = envelopePath,
                        color = barColor,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    if (dominantFrequencyHz > 0f && dominantFrequencyHz <= maxFreqHz) {
                        val peakX = (dominantFrequencyHz / maxFreqHz).coerceIn(0f, 1f) * width
                        drawLine(
                            color = peakAccent,
                            start = Offset(peakX, 0f),
                            end = Offset(peakX, height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = peakDashEffect,
                        )
                    }
                }

                Text(
                    text = String.format(Locale.US, "%.2f m/s²", yMax),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = "0 Hz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = String.format(Locale.US, "%.0f Hz", maxFreqHz * 0.5f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = String.format(Locale.US, "%.0f Hz", maxFreqHz), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
