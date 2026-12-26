package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LandmarkType
import com.example.data.ObstructionState
import com.example.data.PolarBin
import com.example.data.RfMath
import com.example.data.RoomLandmark
import com.example.data.RoomMath
import com.example.data.RoomViewMode
import com.example.data.ScannedNetwork
import com.example.data.SensitivityPreset
import com.example.data.SkeletonJoints
import com.example.data.TrackedSkeletonEntity
import com.example.data.Vec3
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalRfColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RoomScanCanvas(
    viewMode: RoomViewMode,
    roomSizeMeters: Float,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    azimuthDeg: Float,
    polarBins: List<PolarBin>,
    baselineCalibrated: Boolean,
    preset: SensitivityPreset,
    networks: List<ScannedNetwork>,
    landmarks: List<RoomLandmark>,
    trackedTargets: List<TrackedSkeletonEntity>,
    showSkeleton: Boolean,
    isEditingRoom: Boolean,
    obstructionState: ObstructionState,
    onOrbitDrag: (deltaYaw: Float, deltaPitch: Float, zoomFactor: Float) -> Unit,
    onFloorTap: (xMeters: Float, zMeters: Float) -> Unit,
    contentDescriptionText: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current
    val textMeasurer = rememberTextMeasurer()

    val currentViewMode by rememberUpdatedState(viewMode)
    val currentRoomSize by rememberUpdatedState(roomSizeMeters)
    val currentYaw by rememberUpdatedState(yawDeg)
    val currentPitch by rememberUpdatedState(pitchDeg)
    val currentZoom by rememberUpdatedState(zoom)
    val currentOnOrbit by rememberUpdatedState(onOrbitDrag)
    val currentOnFloorTap by rememberUpdatedState(onFloorTap)

    val animTransition = rememberInfiniteTransition(label = "room_anim")
    val animPhase by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeleton_phase"
    )
    val scanPulse by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floor_pulse"
    )

    val tagStyle = remember(cs.onSurface) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = cs.onSurface
        )
    }
    val mutedTagStyle = remember(cs.onSurfaceVariant) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = cs.onSurfaceVariant
        )
    }

    val gestureModifier = Modifier
        .pointerInput(isEditingRoom) {
            if (!isEditingRoom) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    if (currentViewMode == RoomViewMode.ROOM_3D) {
                        currentOnOrbit(pan.x * 0.35f, pan.y * 0.28f, gestureZoom)
                    } else {
                        currentOnOrbit(0f, 0f, gestureZoom)
                    }
                }
            }
        }
        .pointerInput(isEditingRoom) {
            if (isEditingRoom) {
                detectTapGestures { offset ->
                    val floorPt = RoomMath.screenToFloorSnapped(
                        tap = offset,
                        viewMode = currentViewMode,
                        canvasWidth = size.width.toFloat(),
                        canvasHeight = size.height.toFloat(),
                        roomSizeMeters = currentRoomSize,
                        yawDeg = currentYaw,
                        pitchDeg = currentPitch,
                        zoom = currentZoom
                    )
                    if (floorPt != null) {
                        currentOnFloorTap(floorPt.first, floorPt.second)
                    }
                }
            }
        }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(gestureModifier)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        val half = roomSizeMeters / 2f
        val ceilingH = 2.6f

        fun proj(v: Vec3): Offset = RoomMath.projectToScreen(
            point = v,
            viewMode = viewMode,
            canvasWidth = size.width,
            canvasHeight = size.height,
            roomSizeMeters = roomSizeMeters,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            zoom = zoom
        )

        // Subtle atmospheric backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    cs.primary.copy(alpha = 0.08f),
                    cs.surfaceContainerLowest
                ),
                center = Offset(size.width / 2f, size.height * 0.52f),
                radius = maxOf(size.width, size.height) * 0.65f
            )
        )

        // Floor plane fill
        val fl = proj(Vec3(-half, 0f, -half))
        val fr = proj(Vec3(half, 0f, -half))
        val br = proj(Vec3(half, 0f, half))
        val bl = proj(Vec3(-half, 0f, half))
        val floorPath = Path().apply {
            moveTo(fl.x, fl.y)
            lineTo(fr.x, fr.y)
            lineTo(br.x, br.y)
            lineTo(bl.x, bl.y)
            close()
        }
        drawPath(floorPath, color = cs.surfaceContainer.copy(alpha = 0.72f))

        // Floor 1m grid lines (+0.5m dashed edit grid when editing)
        val gridStep = if (isEditingRoom) 0.5f else 1f
        var g = -half
        while (g <= half + 0.01f) {
            val isMajor = abs(g - Math.round(g).toFloat()) < 0.05f
            val isCenter = abs(g) < 0.05f
            val lineColor = when {
                isCenter -> cs.primary.copy(alpha = 0.34f)
                isMajor -> cs.outline.copy(alpha = 0.42f)
                else -> cs.outline.copy(alpha = 0.2f)
            }
            val widthPx = if (isMajor) 1.dp.toPx() else 0.7.dp.toPx()
            drawLine(lineColor, proj(Vec3(g, 0f, -half)), proj(Vec3(g, 0f, half)), strokeWidth = widthPx)
            drawLine(lineColor, proj(Vec3(-half, 0f, g)), proj(Vec3(half, 0f, g)), strokeWidth = widthPx)
            g += gridStep
        }

        // Room perimeter walls wireframe in 3D
        if (viewMode == RoomViewMode.ROOM_3D) {
            val c1 = proj(Vec3(-half, ceilingH, -half))
            val c2 = proj(Vec3(half, ceilingH, -half))
            val c3 = proj(Vec3(half, ceilingH, half))
            val c4 = proj(Vec3(-half, ceilingH, half))
            val wallStroke = cs.outline.copy(alpha = 0.38f)
            val wallDash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            // Vertical corners
            drawLine(wallStroke, fl, c1, strokeWidth = 1.dp.toPx())
            drawLine(wallStroke, fr, c2, strokeWidth = 1.dp.toPx())
            drawLine(wallStroke, br, c3, strokeWidth = 1.dp.toPx())
            drawLine(wallStroke, bl, c4, strokeWidth = 1.dp.toPx())
            // Ceiling perimeter
            drawLine(wallStroke, c1, c2, strokeWidth = 1.dp.toPx(), pathEffect = wallDash)
            drawLine(wallStroke, c2, c3, strokeWidth = 1.dp.toPx(), pathEffect = wallDash)
            drawLine(wallStroke, c3, c4, strokeWidth = 1.dp.toPx(), pathEffect = wallDash)
            drawLine(wallStroke, c4, c1, strokeWidth = 1.dp.toPx(), pathEffect = wallDash)
        }

        // Outer floor border
        drawPath(floorPath, color = cs.primary.copy(alpha = 0.45f), style = Stroke(width = 1.4.dp.toPx()))

        // Compass N marker on north wall edge
        val northPt = proj(Vec3(0f, if (viewMode == RoomViewMode.ROOM_3D) 0.15f else 0f, -half - 0.28f))
        val northLayout = textMeasurer.measure("N • ${roomSizeMeters.toInt()}m", mutedTagStyle)
        drawText(
            northLayout,
            topLeft = Offset(northPt.x - northLayout.size.width / 2f, northPt.y - northLayout.size.height / 2f)
        )

        // Real RF polar scan footprint on floor + 3D volumetric attenuation columns
        polarBins.forEach { bin ->
            if (bin.sampleCount > 0 && bin.averageRssi != null) {
                val quality = RfMath.rssiToQualityFraction(bin.averageRssi.toInt())
                val radiusM = (0.65f + quality * (half - 0.85f)).coerceIn(0.6f, half - 0.2f)
                val attenuation = (-bin.peakDeltaDbm).coerceAtLeast(0f)
                val isShadow = baselineCalibrated && attenuation >= preset.attenuationThresholdDb
                val isMotion = baselineCalibrated && (bin.maxVariance >= preset.motionSigmaThreshold ||
                    abs(bin.peakDeltaDbm) >= preset.attenuationThresholdDb * 0.55f)
                val sectorColor = when {
                    isShadow -> rf.alert
                    isMotion -> rf.warning
                    else -> rf.nominal
                }

                val r1 = (bin.centerDeg - 4.5f) * (PI / 180.0)
                val r2 = (bin.centerDeg + 4.5f) * (PI / 180.0)
                val p0 = proj(Vec3(0f, 0.01f, 0f))
                val p1 = proj(Vec3((sin(r1) * radiusM).toFloat(), 0.01f, (-cos(r1) * radiusM).toFloat()))
                val p2 = proj(Vec3((sin(r2) * radiusM).toFloat(), 0.01f, (-cos(r2) * radiusM).toFloat()))

                val wedge = Path().apply {
                    moveTo(p0.x, p0.y)
                    lineTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    close()
                }
                drawPath(wedge, color = sectorColor.copy(alpha = if (isShadow) 0.28f else 0.14f))

                // Subtle 3D attenuation ridge wall rising where signal shadows are stronger
                if (viewMode == RoomViewMode.ROOM_3D) {
                    val colH = when {
                        isShadow -> (0.75f + (attenuation / 12f)).coerceIn(0.6f, 1.9f)
                        isMotion -> 0.48f
                        else -> 0.18f
                    }
                    val t1 = proj(Vec3((sin(r1) * radiusM).toFloat(), colH, (-cos(r1) * radiusM).toFloat()))
                    val t2 = proj(Vec3((sin(r2) * radiusM).toFloat(), colH, (-cos(r2) * radiusM).toFloat()))
                    val wall = Path().apply {
                        moveTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(t2.x, t2.y)
                        lineTo(t1.x, t1.y)
                        close()
                    }
                    drawPath(wall, color = sectorColor.copy(alpha = if (isShadow) 0.34f else 0.18f))
                    drawLine(sectorColor.copy(alpha = 0.78f), t1, t2, strokeWidth = 1.6.dp.toPx())
                } else {
                    drawLine(sectorColor.copy(alpha = 0.8f), p1, p2, strokeWidth = 2.dp.toPx())
                }
            }
        }

        // Subtle live expanding RF pulse ring on floor around operator
        val pulseR = 0.4f + scanPulse * (half - 0.5f)
        val pulseColor = when (obstructionState) {
            ObstructionState.OBSTRUCTION -> rf.alert
            ObstructionState.MOTION, ObstructionState.MULTIPATH -> rf.warning
            ObstructionState.CLEAR -> rf.nominal
            else -> cs.primary
        }
        drawFloorCircle(
            center = Vec3(0f, 0.02f, 0f),
            radiusM = pulseR,
            color = pulseColor.copy(alpha = (1f - scanPulse) * 0.38f),
            strokeWidth = 1.4.dp.toPx(),
            proj = ::proj
        )

        // Forward phone heading cone on floor
        val coneHalfAngle = 22f
        val coneLen = half * 0.85f
        val cL = (azimuthDeg - coneHalfAngle) * (PI / 180.0)
        val cR = (azimuthDeg + coneHalfAngle) * (PI / 180.0)
        val originFloor = proj(Vec3(0f, 0.03f, 0f))
        val coneP1 = proj(Vec3((sin(cL) * coneLen).toFloat(), 0.03f, (-cos(cL) * coneLen).toFloat()))
        val coneP2 = proj(Vec3((sin(cR) * coneLen).toFloat(), 0.03f, (-cos(cR) * coneLen).toFloat()))
        val conePath = Path().apply {
            moveTo(originFloor.x, originFloor.y)
            lineTo(coneP1.x, coneP1.y)
            lineTo(coneP2.x, coneP2.y)
            close()
        }
        drawPath(conePath, color = cs.primary.copy(alpha = 0.12f))
        drawLine(cs.primary.copy(alpha = 0.45f), originFloor, coneP1, strokeWidth = 1.dp.toPx())
        drawLine(cs.primary.copy(alpha = 0.45f), originFloor, coneP2, strokeWidth = 1.dp.toPx())

        // User-placed room landmarks (Walls, Desks, Doors, Metal objects)
        landmarks.forEach { landmark ->
            drawLandmarkBox(
                landmark = landmark,
                viewMode = viewMode,
                csPrimary = cs.primary,
                csSurface = cs.surfaceContainerHighest,
                csOutline = cs.outline,
                rfWarning = rf.warning,
                rfAlert = rf.alert,
                proj = ::proj,
                textMeasurer = textMeasurer,
                labelStyle = mutedTagStyle
            )
        }

        // Pinned Wi-Fi Access Points + real LOS beam to phone
        val beamDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), -animPhase * 28f)
        networks.forEach { net ->
            val deg = net.mappedAzimuthDeg ?: return@forEach
            val distM = net.estimatedDistanceM.coerceIn(1.2f, half - 0.35f)
            val rad = deg * (PI / 180.0)
            val rx = (sin(rad) * distM).toFloat()
            val rz = (-cos(rad) * distM).toFloat()
            val basePos = proj(Vec3(rx, 0f, rz))
            val topPos = proj(Vec3(rx, if (viewMode == RoomViewMode.ROOM_3D) 1.35f else 0f, rz))
            val apColor = if (net.isRttResponder) rf.nominal else cs.primary
            val delta = net.deltaDbm ?: 0f
            val beamColor = if (delta <= -preset.attenuationThresholdDb) rf.alert else apColor.copy(alpha = 0.72f)

            drawLine(apColor.copy(alpha = 0.65f), basePos, topPos, strokeWidth = 2.dp.toPx())
            drawLine(
                color = beamColor,
                start = proj(Vec3(0f, if (viewMode == RoomViewMode.ROOM_3D) 1.18f else 0f, 0f)),
                end = topPos,
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = beamDash
            )
            drawCircle(apColor.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = topPos)
            drawCircle(apColor, radius = 4.5.dp.toPx(), center = topPos)

            val apLabel = net.ssid.ifBlank { "AP" }.take(8)
            val layout = textMeasurer.measure("$apLabel ${net.levelDbm}", mutedTagStyle)
            drawText(
                layout,
                topLeft = Offset(topPos.x - layout.size.width / 2f, topPos.y - layout.size.height - 8.dp.toPx())
            )
        }

        // Tracked RF disturbance targets (trail ribbons, bounding boxes, and tracking skeletons)
        trackedTargets.forEach { target ->
            val targetColor = when (target.state) {
                ObstructionState.OBSTRUCTION -> rf.alert
                ObstructionState.MOTION, ObstructionState.MULTIPATH -> rf.warning
                else -> rf.nominal
            }

            // Trajectory breadcrumb trail
            if (target.trail.size >= 2) {
                val trailPath = Path()
                target.trail.forEachIndexed { idx, pt ->
                    val screenPt = proj(Vec3(pt.xMeters, 0.04f, pt.zMeters))
                    if (idx == 0) trailPath.moveTo(screenPt.x, screenPt.y)
                    else trailPath.lineTo(screenPt.x, screenPt.y)
                }
                drawPath(
                    path = trailPath,
                    color = targetColor.copy(alpha = 0.62f),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                    )
                )
            }

            // Ground footprint ring
            drawFloorCircle(
                center = Vec3(target.xMeters, 0.03f, target.zMeters),
                radiusM = 0.45f,
                color = targetColor.copy(alpha = 0.8f),
                strokeWidth = 1.8.dp.toPx(),
                proj = ::proj
            )

            if (showSkeleton) {
                if (viewMode == RoomViewMode.ROOM_3D) {
                    drawTrackingBoundingBox(
                        centerX = target.xMeters,
                        centerZ = target.zMeters,
                        halfWidth = 0.34f,
                        height = 1.82f,
                        color = targetColor.copy(alpha = 0.45f),
                        proj = ::proj
                    )
                    val skeleton = RoomMath.buildTargetSkeleton(target, animPhase)
                    drawSkeleton(
                        joints = skeleton,
                        boneColor = targetColor,
                        jointColor = targetColor,
                        highlightHead = true,
                        proj = ::proj
                    )
                } else {
                    // 2D top-down articulated shoulder/arm/head silhouette + facing arrow
                    val skeleton = RoomMath.buildTargetSkeleton(target, animPhase)
                    drawSkeletonTopDown(skeleton, targetColor, ::proj)
                }
            } else {
                val markerPos = proj(Vec3(target.xMeters, if (viewMode == RoomViewMode.ROOM_3D) 1.0f else 0f, target.zMeters))
                drawCircle(targetColor.copy(alpha = 0.3f), radius = 12.dp.toPx(), center = markerPos)
                drawCircle(targetColor, radius = 5.dp.toPx(), center = markerPos)
            }

            // Floating target ID tag
            val tagPos = proj(Vec3(target.xMeters, if (viewMode == RoomViewMode.ROOM_3D) 1.98f else -0.58f, target.zMeters))
            val tagText = "${target.id} • ${RfMath.formatDistance(target.distanceMeters)} • ${target.confidencePercent}%"
            val tagLayout = textMeasurer.measure(tagText, tagStyle)
            drawRoundRect(
                color = cs.surfaceContainerLowest.copy(alpha = 0.85f),
                topLeft = Offset(
                    tagPos.x - tagLayout.size.width / 2f - 5.dp.toPx(),
                    tagPos.y - tagLayout.size.height - 4.dp.toPx()
                ),
                size = androidx.compose.ui.geometry.Size(
                    tagLayout.size.width + 10.dp.toPx(),
                    tagLayout.size.height + 6.dp.toPx()
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
            )
            drawText(
                tagLayout,
                topLeft = Offset(
                    tagPos.x - tagLayout.size.width / 2f,
                    tagPos.y - tagLayout.size.height - 1.dp.toPx()
                )
            )
        }

        // Operator (user holding phone) skeleton at room center
        drawFloorCircle(
            center = Vec3(0f, 0.03f, 0f),
            radiusM = 0.36f,
            color = cs.primary.copy(alpha = 0.72f),
            strokeWidth = 1.6.dp.toPx(),
            proj = ::proj
        )
        if (showSkeleton) {
            val opSkeleton = RoomMath.buildOperatorSkeleton(azimuthDeg, animPhase)
            if (viewMode == RoomViewMode.ROOM_3D) {
                drawSkeleton(
                    joints = opSkeleton,
                    boneColor = cs.primary,
                    jointColor = cs.onPrimaryContainer,
                    highlightHead = false,
                    proj = ::proj
                )
            } else {
                drawSkeletonTopDown(opSkeleton, cs.primary, ::proj)
            }
            // Small glowing phone node held in front of operator
            val phonePos = proj(
                Vec3(
                    (opSkeleton.leftWrist.x + opSkeleton.rightWrist.x) / 2f,
                    if (viewMode == RoomViewMode.ROOM_3D) opSkeleton.leftWrist.y else 0f,
                    (opSkeleton.leftWrist.z + opSkeleton.rightWrist.z) / 2f
                )
            )
            drawCircle(cs.secondary, radius = 3.5.dp.toPx(), center = phonePos)
        } else {
            val opDot = proj(Vec3(0f, 0f, 0f))
            drawCircle(cs.primary, radius = 6.dp.toPx(), center = opDot)
        }

        val youPos = proj(Vec3(0f, if (viewMode == RoomViewMode.ROOM_3D) 1.88f else 0.52f, 0f))
        val youLayout = textMeasurer.measure("YOU", mutedTagStyle)
        drawText(
            youLayout,
            topLeft = Offset(youPos.x - youLayout.size.width / 2f, youPos.y - youLayout.size.height / 2f)
        )
    }
}

private fun DrawScope.drawFloorCircle(
    center: Vec3,
    radiusM: Float,
    color: Color,
    strokeWidth: Float,
    proj: (Vec3) -> Offset
) {
    val segments = 28
    val path = Path()
    for (i in 0..segments) {
        val a = (i.toFloat() / segments) * 2f * PI.toFloat()
        val pt = proj(Vec3(center.x + cos(a) * radiusM, center.y, center.z + sin(a) * radiusM))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    drawPath(path, color = color, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawSkeleton(
    joints: SkeletonJoints,
    boneColor: Color,
    jointColor: Color,
    highlightHead: Boolean,
    proj: (Vec3) -> Offset
) {
    // Bones with soft glow under-stroke + crisp foreground stroke
    joints.bonePairs().forEach { (a, b) ->
        val pA = proj(a)
        val pB = proj(b)
        drawLine(
            color = boneColor.copy(alpha = 0.25f),
            start = pA,
            end = pB,
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = boneColor.copy(alpha = 0.94f),
            start = pA,
            end = pB,
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Joint tracking nodes
    joints.allJoints().forEach { j ->
        val pt = proj(j)
        val isHead = j == joints.head
        val r = if (isHead) 6.5.dp.toPx() else 2.8.dp.toPx()
        if (isHead) {
            drawCircle(
                color = if (highlightHead) boneColor.copy(alpha = 0.24f) else boneColor.copy(alpha = 0.14f),
                radius = r + 3.dp.toPx(),
                center = pt
            )
            drawCircle(
                color = boneColor,
                radius = r,
                center = pt,
                style = Stroke(width = 1.8.dp.toPx())
            )
        } else {
            drawCircle(color = jointColor, radius = r, center = pt)
        }
    }
}

private fun DrawScope.drawSkeletonTopDown(
    joints: SkeletonJoints,
    color: Color,
    proj: (Vec3) -> Offset
) {
    fun flatten(v: Vec3) = proj(Vec3(v.x, 0f, v.z))
    val lS = flatten(joints.leftShoulder)
    val rS = flatten(joints.rightShoulder)
    val lW = flatten(joints.leftWrist)
    val rW = flatten(joints.rightWrist)
    val head = flatten(joints.head)

    drawLine(color.copy(alpha = 0.9f), lS, rS, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color.copy(alpha = 0.75f), lS, lW, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color.copy(alpha = 0.75f), rS, rW, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(color.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = head)
    drawCircle(color, radius = 5.dp.toPx(), center = head, style = Stroke(width = 2.dp.toPx()))
    drawCircle(color, radius = 2.5.dp.toPx(), center = lW)
    drawCircle(color, radius = 2.5.dp.toPx(), center = rW)
}

private fun DrawScope.drawTrackingBoundingBox(
    centerX: Float,
    centerZ: Float,
    halfWidth: Float,
    height: Float,
    color: Color,
    proj: (Vec3) -> Offset
) {
    val cornersBottom = listOf(
        proj(Vec3(centerX - halfWidth, 0f, centerZ - halfWidth)),
        proj(Vec3(centerX + halfWidth, 0f, centerZ - halfWidth)),
        proj(Vec3(centerX + halfWidth, 0f, centerZ + halfWidth)),
        proj(Vec3(centerX - halfWidth, 0f, centerZ + halfWidth))
    )
    val cornersTop = listOf(
        proj(Vec3(centerX - halfWidth, height, centerZ - halfWidth)),
        proj(Vec3(centerX + halfWidth, height, centerZ - halfWidth)),
        proj(Vec3(centerX + halfWidth, height, centerZ + halfWidth)),
        proj(Vec3(centerX - halfWidth, height, centerZ + halfWidth))
    )
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
    for (i in 0 until 4) {
        val next = (i + 1) % 4
        drawLine(color, cornersBottom[i], cornersBottom[next], strokeWidth = 1.dp.toPx(), pathEffect = dash)
        drawLine(color, cornersTop[i], cornersTop[next], strokeWidth = 1.dp.toPx(), pathEffect = dash)
        drawLine(color, cornersBottom[i], cornersTop[i], strokeWidth = 1.dp.toPx(), pathEffect = dash)
    }
}

private fun DrawScope.drawLandmarkBox(
    landmark: RoomLandmark,
    viewMode: RoomViewMode,
    csPrimary: Color,
    csSurface: Color,
    csOutline: Color,
    rfWarning: Color,
    rfAlert: Color,
    proj: (Vec3) -> Offset,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    labelStyle: TextStyle
) {
    val hw = landmark.type.widthM / 2f
    val hd = landmark.type.depthM / 2f
    val h = landmark.type.heightM
    val rad = landmark.rotationDeg * (PI / 180.0)
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()

    fun localCorner(lx: Float, ly: Float, lz: Float): Offset {
        val wx = landmark.xMeters + lx * cosR - lz * sinR
        val wz = landmark.zMeters + lx * sinR + lz * cosR
        return proj(Vec3(wx, ly, wz))
    }

    val accent = when (landmark.type) {
        LandmarkType.WALL -> csOutline
        LandmarkType.DESK -> csPrimary
        LandmarkType.DOOR -> rfWarning
        LandmarkType.METAL -> rfAlert
    }

    val b0 = localCorner(-hw, 0f, -hd)
    val b1 = localCorner(hw, 0f, -hd)
    val b2 = localCorner(hw, 0f, hd)
    val b3 = localCorner(-hw, 0f, hd)
    val floorPoly = Path().apply {
        moveTo(b0.x, b0.y); lineTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(b3.x, b3.y); close()
    }
    drawPath(floorPoly, color = csSurface.copy(alpha = 0.78f))
    drawPath(floorPoly, color = accent.copy(alpha = 0.85f), style = Stroke(width = 1.4.dp.toPx()))

    if (viewMode == RoomViewMode.ROOM_3D) {
        val t0 = localCorner(-hw, h, -hd)
        val t1 = localCorner(hw, h, -hd)
        val t2 = localCorner(hw, h, hd)
        val t3 = localCorner(-hw, h, hd)
        val topPoly = Path().apply {
            moveTo(t0.x, t0.y); lineTo(t1.x, t1.y); lineTo(t2.x, t2.y); lineTo(t3.x, t3.y); close()
        }
        drawPath(topPoly, color = accent.copy(alpha = 0.24f))
        drawPath(topPoly, color = accent.copy(alpha = 0.9f), style = Stroke(width = 1.2.dp.toPx()))
        drawLine(accent.copy(alpha = 0.7f), b0, t0, strokeWidth = 1.dp.toPx())
        drawLine(accent.copy(alpha = 0.7f), b1, t1, strokeWidth = 1.dp.toPx())
        drawLine(accent.copy(alpha = 0.7f), b2, t2, strokeWidth = 1.dp.toPx())
        drawLine(accent.copy(alpha = 0.7f), b3, t3, strokeWidth = 1.dp.toPx())
    }

    val centerTop = proj(Vec3(landmark.xMeters, if (viewMode == RoomViewMode.ROOM_3D) h + 0.14f else 0f, landmark.zMeters))
    val layout = textMeasurer.measure(landmark.type.label, labelStyle)
    drawText(
        layout,
        topLeft = Offset(centerTop.x - layout.size.width / 2f, centerTop.y - layout.size.height / 2f)
    )
}
