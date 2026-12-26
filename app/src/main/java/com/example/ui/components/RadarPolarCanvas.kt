package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ObstructionState
import com.example.data.PolarBin
import com.example.data.RfMath
import com.example.data.ScannedNetwork
import com.example.data.SensitivityPreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalRfColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun RadarPolarCanvas(
    azimuthDeg: Float,
    hasAzimuthLock: Boolean,
    polarBins: List<PolarBin>,
    networks: List<ScannedNetwork>,
    baselineCalibrated: Boolean,
    preset: SensitivityPreset,
    obstructionState: ObstructionState,
    isActive: Boolean,
    contentDescriptionText: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val rfColors = LocalRfColors.current
    val textMeasurer = rememberTextMeasurer()

    val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )
    val sweepAngleOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_sweep"
    )

    val labelStyle = remember(colorScheme.onSurfaceVariant) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = colorScheme.onSurfaceVariant
        )
    }
    val northStyle = remember(colorScheme.primary) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = colorScheme.primary
        )
    }

    val stateColor = when (obstructionState) {
        ObstructionState.CLEAR -> rfColors.nominal
        ObstructionState.MULTIPATH, ObstructionState.MOTION -> rfColors.warning
        ObstructionState.OBSTRUCTION -> rfColors.alert
        ObstructionState.CALIBRATING -> colorScheme.primary
        ObstructionState.UNCALIBRATED, ObstructionState.UNAVAILABLE -> colorScheme.onSurfaceVariant
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = min(size.width, size.height) * 0.43f

        // Deep atmospheric radial backdrop inside the scope
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colorScheme.primary.copy(alpha = 0.08f),
                    colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                    colorScheme.surfaceContainerLow
                ),
                center = center,
                radius = outerRadius * 1.12f
            ),
            radius = outerRadius * 1.05f,
            center = center
        )

        // Outer compass bezel ring
        drawCircle(
            color = colorScheme.outline,
            radius = outerRadius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Concentric attenuation rings (-30 / -50 / -70 / -90 dBm)
        val ringFractions = listOf(0.25f, 0.5f, 0.75f)
        val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
        ringFractions.forEach { frac ->
            drawCircle(
                color = colorScheme.outline.copy(alpha = 0.42f),
                radius = outerRadius * frac,
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = dashedEffect)
            )
        }

        // Crosshair axes rotating with live phone heading if locked
        val headingRotation = if (hasAzimuthLock) -azimuthDeg else 0f
        for (i in 0 until 4) {
            val rad = (i * 90f + headingRotation - 90f) * (PI / 180.0)
            val end = Offset(
                x = center.x + (cos(rad) * outerRadius).toFloat(),
                y = center.y + (sin(rad) * outerRadius).toFloat()
            )
            drawLine(
                color = colorScheme.outline.copy(alpha = 0.35f),
                start = center,
                end = end,
                strokeWidth = 1.dp.toPx()
            )
        }

        // Fine degree ticks around the outer bezel
        for (deg in 0 until 360 step 10) {
            val isMajor = deg % 30 == 0
            val rad = (deg + headingRotation - 90f) * (PI / 180.0)
            val innerR = outerRadius - if (isMajor) 8.dp.toPx() else 4.dp.toPx()
            val start = Offset(
                x = center.x + (cos(rad) * innerR).toFloat(),
                y = center.y + (sin(rad) * innerR).toFloat()
            )
            val end = Offset(
                x = center.x + (cos(rad) * outerRadius).toFloat(),
                y = center.y + (sin(rad) * outerRadius).toFloat()
            )
            drawLine(
                color = if (isMajor) colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                else colorScheme.outline.copy(alpha = 0.45f),
                start = start,
                end = end,
                strokeWidth = if (isMajor) 1.4.dp.toPx() else 0.8.dp.toPx()
            )
        }

        // Plot real directional polar attenuation sectors (36 sectors x 10 degrees)
        polarBins.forEach { bin ->
            if (bin.sampleCount > 0 && bin.averageRssi != null) {
                val quality = RfMath.rssiToQualityFraction(bin.averageRssi.toInt())
                val radiusScale = 0.22f + quality * 0.76f
                val sectorRadius = outerRadius * radiusScale
                val attenuation = -bin.peakDeltaDbm
                val sectorColor = when {
                    baselineCalibrated && attenuation >= preset.attenuationThresholdDb -> rfColors.alert
                    baselineCalibrated && bin.maxVariance >= preset.motionSigmaThreshold -> rfColors.warning
                    baselineCalibrated && abs(bin.peakDeltaDbm) >= preset.attenuationThresholdDb * 0.55f -> rfColors.warning
                    else -> rfColors.nominal
                }
                val startAngle = bin.centerDeg - 5f + headingRotation - 90f
                val alphaFill = if (sectorColor == rfColors.alert) 0.36f else 0.22f
                drawArc(
                    color = sectorColor.copy(alpha = alphaFill),
                    startAngle = startAngle,
                    sweepAngle = 9.5f,
                    useCenter = true,
                    topLeft = Offset(center.x - sectorRadius, center.y - sectorRadius),
                    size = Size(sectorRadius * 2f, sectorRadius * 2f)
                )
                drawArc(
                    color = sectorColor.copy(alpha = 0.78f),
                    startAngle = startAngle,
                    sweepAngle = 9.5f,
                    useCenter = false,
                    topLeft = Offset(center.x - sectorRadius, center.y - sectorRadius),
                    size = Size(sectorRadius * 2f, sectorRadius * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Expanding live RF pulse ring
        if (isActive) {
            val pulseR = outerRadius * (0.14f + pulsePhase * 0.86f)
            drawCircle(
                color = stateColor.copy(alpha = (1f - pulsePhase) * 0.42f),
                radius = pulseR,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Sweep wedge beam
        if (isActive) {
            val beamAngle = if (hasAzimuthLock) -90f else sweepAngleOffset - 90f
            drawArc(
                brush = Brush.radialGradient(
                    colors = listOf(
                        stateColor.copy(alpha = 0.28f),
                        stateColor.copy(alpha = 0.04f)
                    ),
                    center = center,
                    radius = outerRadius
                ),
                startAngle = beamAngle - 24f,
                sweepAngle = 24f,
                useCenter = true,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f)
            )
            val beamRad = beamAngle * (PI / 180.0)
            drawLine(
                color = stateColor.copy(alpha = 0.9f),
                start = center,
                end = Offset(
                    x = center.x + (cos(beamRad) * outerRadius).toFloat(),
                    y = center.y + (sin(beamRad) * outerRadius).toFloat()
                ),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Plot pinned nearby Access Points (only those explicitly mapped to a heading by user)
        networks.forEach { net ->
            val mappedDeg = net.mappedAzimuthDeg ?: return@forEach
            val distFrac = (1f - RfMath.rssiToQualityFraction(net.levelDbm)).coerceIn(0.22f, 0.92f)
            val rad = (mappedDeg + headingRotation - 90f) * (PI / 180.0)
            val point = Offset(
                x = center.x + (cos(rad) * outerRadius * distFrac).toFloat(),
                y = center.y + (sin(rad) * outerRadius * distFrac).toFloat()
            )
            val dotColor = if (net.isRttResponder) rfColors.nominal else colorScheme.primary
            drawCircle(
                color = dotColor.copy(alpha = 0.25f),
                radius = 9.dp.toPx(),
                center = point
            )
            drawCircle(
                color = dotColor,
                radius = 4.dp.toPx(),
                center = point
            )
        }

        // Forward phone heading cone indicator at top of bezel
        val coneTop = Offset(center.x, center.y - outerRadius - 6.dp.toPx())
        drawCircle(
            color = colorScheme.primary,
            radius = 3.5.dp.toPx(),
            center = coneTop
        )

        // Center device node
        drawCircle(
            color = stateColor.copy(alpha = 0.22f),
            radius = 16.dp.toPx(),
            center = center
        )
        drawCircle(
            color = stateColor,
            radius = 6.dp.toPx(),
            center = center
        )
        drawCircle(
            color = colorScheme.surfaceContainerLowest,
            radius = 2.5.dp.toPx(),
            center = center
        )

        // Cardinal labels (rotate with live heading when azimuth sensor is available)
        val cardinals = listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)
        cardinals.forEach { (label, deg) ->
            val rad = (deg + headingRotation - 90f) * (PI / 180.0)
            val r = outerRadius + 16.dp.toPx()
            val style = if (label == "N") northStyle else labelStyle
            val layout = textMeasurer.measure(label, style)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = center.x + (cos(rad) * r).toFloat() - layout.size.width / 2f,
                    y = center.y + (sin(rad) * r).toFloat() - layout.size.height / 2f
                )
            )
        }

        // Subtle ring scale markers
        val ringLabels = listOf("-40" to 0.25f, "-60" to 0.5f, "-80" to 0.75f)
        ringLabels.forEach { (text, frac) ->
            val layout = textMeasurer.measure(text, labelStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = center.x + 6.dp.toPx(),
                    y = center.y - outerRadius * frac + 2.dp.toPx()
                )
            )
        }
    }
}
