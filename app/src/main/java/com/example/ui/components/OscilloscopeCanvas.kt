package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BaselineCalibration
import com.example.data.RssiSample
import com.example.data.SensitivityPreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalRfColors
import kotlin.math.max
import kotlin.math.min

@Composable
fun OscilloscopeCanvas(
    samples: List<RssiSample>,
    baseline: BaselineCalibration,
    preset: SensitivityPreset,
    contentDescriptionText: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val rfColors = LocalRfColors.current
    val textMeasurer = rememberTextMeasurer()

    val axisStyle = remember(colorScheme.onSurfaceVariant) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = colorScheme.onSurfaceVariant
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        val leftPad = 42.dp.toPx()
        val rightPad = 10.dp.toPx()
        val topPad = 12.dp.toPx()
        val bottomPad = 44.dp.toPx()

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val rssiHeight = (size.height - topPad - bottomPad - 10.dp.toPx()).coerceAtLeast(1f)
        val varianceTop = topPad + rssiHeight + 14.dp.toPx()
        val varianceHeight = (size.height - varianceTop - 6.dp.toPx()).coerceAtLeast(12f)

        // Compute dynamic Y bounds around real signal range
        val minVal = samples.minOfOrNull { min(it.rawDbm, it.smoothedDbm) } ?: -80f
        val maxVal = samples.maxOfOrNull { max(it.rawDbm, it.smoothedDbm) } ?: -40f
        val baseCenter = if (baseline.isCalibrated) baseline.meanDbm else (minVal + maxVal) / 2f
        val span = max(18f, max(absDiff(maxVal, baseCenter), absDiff(minVal, baseCenter)) * 2.4f)
        val yMin = (baseCenter - span / 2f).coerceAtMost(-95f)
        val yMax = (baseCenter + span / 2f).coerceAtLeast(-25f)

        fun mapY(dbm: Float): Float {
            val norm = ((dbm - yMin) / (yMax - yMin)).coerceIn(0f, 1f)
            return topPad + rssiHeight * (1f - norm)
        }

        // Horizontal grid lines & dBm labels
        val gridCount = 4
        for (i in 0..gridCount) {
            val frac = i / gridCount.toFloat()
            val y = topPad + rssiHeight * frac
            val valDbm = yMax - (yMax - yMin) * frac
            drawLine(
                color = colorScheme.outline.copy(alpha = 0.25f),
                start = Offset(leftPad, y),
                end = Offset(leftPad + chartWidth, y),
                strokeWidth = 1.dp.toPx()
            )
            val label = textMeasurer.measure("${valDbm.toInt()}", axisStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(2.dp.toPx(), y - label.size.height / 2f)
            )
        }

        // Baseline & attenuation threshold zone
        if (baseline.isCalibrated) {
            val baseY = mapY(baseline.meanDbm)
            val thresholdY = mapY(baseline.meanDbm - preset.attenuationThresholdDb)
            drawRect(
                color = rfColors.alert.copy(alpha = 0.08f),
                topLeft = Offset(leftPad, thresholdY),
                size = androidx.compose.ui.geometry.Size(
                    chartWidth,
                    (topPad + rssiHeight - thresholdY).coerceAtLeast(0f)
                )
            )
            drawLine(
                color = rfColors.nominal.copy(alpha = 0.8f),
                start = Offset(leftPad, baseY),
                end = Offset(leftPad + chartWidth, baseY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
            drawLine(
                color = rfColors.alert.copy(alpha = 0.65f),
                start = Offset(leftPad, thresholdY),
                end = Offset(leftPad + chartWidth, thresholdY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
            )
        }

        if (samples.size >= 2) {
            val stepX = chartWidth / (samples.size - 1).coerceAtLeast(1)

            // Raw RSSI faint line
            val rawPath = Path()
            samples.forEachIndexed { idx, s ->
                val x = leftPad + idx * stepX
                val y = mapY(s.rawDbm)
                if (idx == 0) rawPath.moveTo(x, y) else rawPath.lineTo(x, y)
            }
            drawPath(
                path = rawPath,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Smoothed RSSI primary curve + area fill
            val smoothPath = Path()
            val fillPath = Path()
            samples.forEachIndexed { idx, s ->
                val x = leftPad + idx * stepX
                val y = mapY(s.smoothedDbm)
                if (idx == 0) {
                    smoothPath.moveTo(x, y)
                    fillPath.moveTo(x, topPad + rssiHeight)
                    fillPath.lineTo(x, y)
                } else {
                    smoothPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            val lastX = leftPad + (samples.size - 1) * stepX
            fillPath.lineTo(lastX, topPad + rssiHeight)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = topPad,
                    endY = topPad + rssiHeight
                )
            )
            drawPath(
                path = smoothPath,
                color = colorScheme.primary,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Latest live sample cursor
            val latest = samples.last()
            val latestY = mapY(latest.smoothedDbm)
            drawCircle(
                color = colorScheme.primary.copy(alpha = 0.28f),
                radius = 8.dp.toPx(),
                center = Offset(lastX, latestY)
            )
            drawCircle(
                color = colorScheme.primary,
                radius = 3.5.dp.toPx(),
                center = Offset(lastX, latestY)
            )

            // Lower variance (σ) motion strip
            val varLabel = textMeasurer.measure("σ", axisStyle)
            drawText(
                textLayoutResult = varLabel,
                topLeft = Offset(10.dp.toPx(), varianceTop + varianceHeight / 2f - varLabel.size.height / 2f)
            )
            val maxSigma = max(preset.motionSigmaThreshold * 1.8f, samples.maxOfOrNull { it.varianceSigma } ?: 4f)
            val threshY = varianceTop + varianceHeight * (1f - (preset.motionSigmaThreshold / maxSigma).coerceIn(0f, 1f))
            drawLine(
                color = rfColors.warning.copy(alpha = 0.45f),
                start = Offset(leftPad, threshY),
                end = Offset(leftPad + chartWidth, threshY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
            )

            val barWidth = (chartWidth / samples.size).coerceAtLeast(1.8f) * 0.65f
            samples.forEachIndexed { idx, s ->
                val x = leftPad + idx * stepX
                val norm = (s.varianceSigma / maxSigma).coerceIn(0f, 1f)
                val barH = norm * varianceHeight
                val barColor = if (s.varianceSigma >= preset.motionSigmaThreshold) {
                    rfColors.warning
                } else {
                    rfColors.nominal.copy(alpha = 0.65f)
                }
                drawLine(
                    color = barColor,
                    start = Offset(x, varianceTop + varianceHeight),
                    end = Offset(x, varianceTop + varianceHeight - barH),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun absDiff(a: Float, b: Float): Float = if (a > b) a - b else b - a
