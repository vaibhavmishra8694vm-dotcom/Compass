package com.compass.app.ui.panchang

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.utils.DishaDirection
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.DishashoolVerdict
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun InteractiveDirectionPicker(
    selectedBearingDeg: Double,
    dishashoolDirection: DishaDirection,
    toleranceHalfAngleDeg: Double,
    onSelectBearing: (Double) -> Unit,
) {
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val needleColor = MaterialTheme.colorScheme.primary
    val sectorColor = MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(184.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(164.dp)
                    .testTag("dishashool_interactive_compass")
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = (offset.x - cx).toDouble()
                            val dy = (offset.y - cy).toDouble()
                            val angleDeg = (Math.toDegrees(atan2(dx, -dy)) + 360.0) % 360.0
                            onSelectBearing(angleDeg)
                        }
                    },
            ) {
                val radius = size.minDimension / 2f - 6f
                val center = Offset(size.width / 2f, size.height / 2f)

                val startAngle = (dishashoolDirection.centerDegrees - toleranceHalfAngleDeg - 90.0).toFloat()
                val sweepAngle = (toleranceHalfAngleDeg * 2.0).toFloat()
                drawArc(
                    color = sectorColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                )

                drawCircle(
                    color = ringColor,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                for (deg in listOf(0, 90, 180, 270)) {
                    val rad = Math.toRadians(deg - 90.0)
                    val inner = radius * 0.84f
                    drawLine(
                        color = ringColor,
                        start = Offset(center.x + (inner * cos(rad)).toFloat(), center.y + (inner * sin(rad)).toFloat()),
                        end = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                val selRad = Math.toRadians(selectedBearingDeg - 90.0)
                val tip = Offset(
                    center.x + (radius * 0.82f * cos(selRad)).toFloat(),
                    center.y + (radius * 0.82f * sin(selRad)).toFloat(),
                )
                drawLine(
                    color = needleColor,
                    start = center,
                    end = tip,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(color = needleColor, radius = 5.dp.toPx(), center = tip)
                drawCircle(color = needleColor, radius = 4.dp.toPx(), center = center)
            }
            Text("N", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = labelColor, modifier = Modifier.align(Alignment.TopCenter))
            Text("S", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = labelColor, modifier = Modifier.align(Alignment.BottomCenter))
            Text("E", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = labelColor, modifier = Modifier.align(Alignment.CenterEnd))
            Text("W", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = labelColor, modifier = Modifier.align(Alignment.CenterStart))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "N" to 0.0, "NE" to 45.0, "E" to 90.0, "SE" to 135.0,
                "S" to 180.0, "SW" to 225.0, "W" to 270.0, "NW" to 315.0,
            ).forEach { (code, deg) ->
                val isSelected = DishashoolEngine.angularDistanceDeg(selectedBearingDeg, deg) < 11.25
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectBearing(deg) },
                    label = { Text(code) },
                )
            }
        }
    }
}

@Composable
internal fun dishashoolVerdictPresentation(
    verdict: DishashoolVerdict,
    isDark: Boolean,
): Triple<Color, Color, String> = when (verdict) {
    DishashoolVerdict.APPLIES -> Triple(
        MaterialTheme.colorScheme.errorContainer,
        MaterialTheme.colorScheme.onErrorContainer,
        stringResource(R.string.dishashool_verdict_applies),
    )
    DishashoolVerdict.BORDERLINE -> Triple(
        if (isDark) Color(0xFF4A3708) else Color(0xFFFFF0C2),
        if (isDark) Color(0xFFFFDE8A) else Color(0xFF6B4C00),
        stringResource(R.string.dishashool_verdict_borderline),
    )
    DishashoolVerdict.DOES_NOT_APPLY -> Triple(
        if (isDark) Color(0xFF103A24) else Color(0xFFD6F5E3),
        if (isDark) Color(0xFF8BE2B0) else Color(0xFF0E5A32),
        stringResource(R.string.dishashool_verdict_clear),
    )
}

@Composable
internal fun dishashoolWeekStatusPresentation(
    verdict: DishashoolVerdict,
    isDark: Boolean,
): Triple<Color, Color, String> = when (verdict) {
    DishashoolVerdict.APPLIES -> Triple(
        MaterialTheme.colorScheme.errorContainer,
        MaterialTheme.colorScheme.onErrorContainer,
        stringResource(R.string.dishashool_week_affected),
    )
    DishashoolVerdict.BORDERLINE -> Triple(
        if (isDark) Color(0xFF4A3708) else Color(0xFFFFF0C2),
        if (isDark) Color(0xFFFFDE8A) else Color(0xFF6B4C00),
        stringResource(R.string.dishashool_week_borderline),
    )
    DishashoolVerdict.DOES_NOT_APPLY -> Triple(
        if (isDark) Color(0xFF103A24) else Color(0xFFD6F5E3),
        if (isDark) Color(0xFF8BE2B0) else Color(0xFF0E5A32),
        stringResource(R.string.dishashool_week_clear),
    )
}
