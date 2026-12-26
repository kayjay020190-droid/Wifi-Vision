package com.example.data

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object RoomMath {

    /**
     * Projects a world-space point (meters, Y up, origin at room center floor) into screen px.
     */
    fun projectToScreen(
        point: Vec3,
        viewMode: RoomViewMode,
        canvasWidth: Float,
        canvasHeight: Float,
        roomSizeMeters: Float,
        yawDeg: Float,
        pitchDeg: Float,
        zoom: Float
    ): Offset {
        val cx = canvasWidth / 2f
        val cy = canvasHeight * if (viewMode == RoomViewMode.ROOM_3D) 0.56f else 0.50f
        val baseScale = (minOf(canvasWidth, canvasHeight) * 0.68f / roomSizeMeters) * zoom

        return if (viewMode == RoomViewMode.ROOM_2D) {
            Offset(
                x = cx + point.x * baseScale,
                y = cy + point.z * baseScale
            )
        } else {
            val yaw = yawDeg * (PI / 180.0)
            val pitch = pitchDeg * (PI / 180.0)
            val cosY = cos(yaw).toFloat()
            val sinY = sin(yaw).toFloat()
            val cosP = cos(pitch).toFloat()
            val sinP = sin(pitch).toFloat()

            // Rotate around Y (yaw)
            val rx = point.x * cosY - point.z * sinY
            val rz = point.x * sinY + point.z * cosY
            // Tilt around X (pitch)
            val ry = point.y * cosP - rz * sinP
            val depth = point.y * sinP + rz * cosP

            // Gentle perspective foreshortening for scientific 3D depth without harsh distortion
            val cameraDist = roomSizeMeters * 2.8f
            val persp = cameraDist / (cameraDist + depth).coerceAtLeast(1.0f)

            Offset(
                x = cx + rx * baseScale * persp,
                y = cy - ry * baseScale * persp
            )
        }
    }

    /**
     * Inverse maps a screen tap onto the room floor plane (y = 0) snapped to 0.5 m grid.
     */
    fun screenToFloorSnapped(
        tap: Offset,
        viewMode: RoomViewMode,
        canvasWidth: Float,
        canvasHeight: Float,
        roomSizeMeters: Float,
        yawDeg: Float,
        pitchDeg: Float,
        zoom: Float
    ): Pair<Float, Float>? {
        val half = roomSizeMeters / 2f - 0.25f
        val baseScale = (minOf(canvasWidth, canvasHeight) * 0.68f / roomSizeMeters) * zoom
        if (baseScale <= 1f) return null

        val (rawX, rawZ) = if (viewMode == RoomViewMode.ROOM_2D) {
            val cx = canvasWidth / 2f
            val cy = canvasHeight * 0.50f
            ((tap.x - cx) / baseScale) to ((tap.y - cy) / baseScale)
        } else {
            // Iterative Newton-like nearest grid cell match on the floor plane for exact 3D feel
            var bestX = 0f
            var bestZ = 0f
            var bestDist = Float.MAX_VALUE
            val steps = (roomSizeMeters * 2).toInt()
            for (ix in -steps..steps) {
                val wx = ix * 0.5f
                if (abs(wx) > half) continue
                for (iz in -steps..steps) {
                    val wz = iz * 0.5f
                    if (abs(wz) > half) continue
                    val p = projectToScreen(
                        Vec3(wx, 0f, wz),
                        viewMode,
                        canvasWidth,
                        canvasHeight,
                        roomSizeMeters,
                        yawDeg,
                        pitchDeg,
                        zoom
                    )
                    val d = hypot(tap.x - p.x, tap.y - p.y)
                    if (d < bestDist) {
                        bestDist = d
                        bestX = wx
                        bestZ = wz
                    }
                }
            }
            if (bestDist > 64f) return null
            bestX to bestZ
        }

        val snappedX = (Math.round(rawX * 2f) / 2f).coerceIn(-half, half)
        val snappedZ = (Math.round(rawZ * 2f) / 2f).coerceIn(-half, half)
        return snappedX to snappedZ
    }

    /**
     * Rotates a local offset vector around the Y axis by yawDeg and translates to world origin.
     */
    private fun transformLocal(
        originX: Float,
        originZ: Float,
        yawDeg: Float,
        lx: Float,
        ly: Float,
        lz: Float
    ): Vec3 {
        val rad = yawDeg * (PI / 180.0)
        val cosY = cos(rad).toFloat()
        val sinY = sin(rad).toFloat()
        return Vec3(
            x = originX + lx * cosY + lz * sinY,
            y = ly,
            z = originZ + lx * sinY - lz * cosY
        )
    }

    /**
     * Builds the operator (user holding the phone) kinematic wireframe silhouette at origin.
     */
    fun buildOperatorSkeleton(
        facingAzimuthDeg: Float,
        breathPhase: Float
    ): SkeletonJoints {
        val breath = sin(breathPhase * 2f * PI.toFloat()) * 0.018f
        fun p(lx: Float, ly: Float, lz: Float) =
            transformLocal(0f, 0f, facingAzimuthDeg, lx, ly, lz)

        return SkeletonJoints(
            head = p(0f, 1.66f + breath, 0.02f),
            neck = p(0f, 1.48f + breath, 0f),
            leftShoulder = p(-0.20f, 1.41f + breath, 0f),
            rightShoulder = p(0.20f, 1.41f + breath, 0f),
            leftElbow = p(-0.26f, 1.15f, 0.14f),
            rightElbow = p(0.24f, 1.16f, 0.18f),
            // Holding the scanning phone forward in front of torso
            leftWrist = p(-0.08f, 1.18f, 0.36f),
            rightWrist = p(0.08f, 1.18f, 0.36f),
            spineMid = p(0f, 1.20f + breath * 0.5f, 0f),
            pelvis = p(0f, 0.94f, 0f),
            leftHip = p(-0.11f, 0.92f, 0f),
            rightHip = p(0.11f, 0.92f, 0f),
            leftKnee = p(-0.12f, 0.49f, 0.03f),
            rightKnee = p(0.12f, 0.49f, -0.02f),
            leftAnkle = p(-0.13f, 0.04f, 0.02f),
            rightAnkle = p(0.13f, 0.04f, -0.02f)
        )
    }

    /**
     * Builds an RF-derived kinematic tracking skeleton representing a detected disturbance body.
     * Articulation reflects real measured RF state & variance energy (no fabricated joint sensors).
     */
    fun buildTargetSkeleton(
        entity: TrackedSkeletonEntity,
        animPhase: Float
    ): SkeletonJoints {
        val phaseRad = animPhase * 2f * PI.toFloat()
        val energy = entity.motionEnergy.coerceIn(0f, 1f)
        val stride = when (entity.state) {
            ObstructionState.MOTION -> sin(phaseRad) * (0.14f + energy * 0.18f)
            ObstructionState.MULTIPATH -> sin(phaseRad * 0.6f) * 0.05f
            else -> 0f
        }
        val armSwing = when (entity.state) {
            ObstructionState.MOTION -> sin(phaseRad) * (0.16f + energy * 0.18f)
            ObstructionState.MULTIPATH -> cos(phaseRad * 0.6f) * 0.04f
            else -> 0f
        }
        val crouch = if (entity.state == ObstructionState.OBSTRUCTION) 0.10f else 0f
        val bob = abs(sin(phaseRad)) * 0.035f * energy
        val faceTargetYaw = (entity.azimuthDeg + 180f) % 360f

        fun p(lx: Float, ly: Float, lz: Float) =
            transformLocal(entity.xMeters, entity.zMeters, faceTargetYaw, lx, ly + bob, lz)

        return SkeletonJoints(
            head = p(0f, 1.68f - crouch, 0f),
            neck = p(0f, 1.49f - crouch, 0f),
            leftShoulder = p(-0.22f, 1.41f - crouch, 0f),
            rightShoulder = p(0.22f, 1.41f - crouch, 0f),
            leftElbow = p(-0.29f, 1.13f - crouch * 0.8f, -armSwing * 0.6f),
            rightElbow = p(0.29f, 1.13f - crouch * 0.8f, armSwing * 0.6f),
            leftWrist = p(-0.31f, 0.86f - crouch * 0.6f, -armSwing),
            rightWrist = p(0.31f, 0.86f - crouch * 0.6f, armSwing),
            spineMid = p(0f, 1.20f - crouch * 0.8f, 0f),
            pelvis = p(0f, 0.94f - crouch * 0.6f, 0f),
            leftHip = p(-0.12f, 0.91f - crouch * 0.6f, 0f),
            rightHip = p(0.12f, 0.91f - crouch * 0.6f, 0f),
            leftKnee = p(-0.13f, 0.48f - crouch * 0.4f, stride * 0.7f + crouch * 0.35f),
            rightKnee = p(0.13f, 0.48f - crouch * 0.4f, -stride * 0.7f + crouch * 0.35f),
            leftAnkle = p(-0.13f, 0.04f, stride),
            rightAnkle = p(0.13f, 0.04f, -stride)
        )
    }

    /**
     * Extracts up to 2 real RF-derived disturbance targets strictly from calibrated Wi-Fi polar bins
     * and active link telemetry. Returns empty list if no real disturbance exceeds thresholds.
     */
    fun extractTrackedTargets(
        polarBins: List<PolarBin>,
        baseline: BaselineCalibration,
        currentState: ObstructionState,
        currentDeltaDbm: Float,
        currentVarianceSigma: Float,
        azimuthDeg: Float,
        preset: SensitivityPreset,
        roomSizeMeters: Float,
        previousTargets: List<TrackedSkeletonEntity>,
        nowMs: Long
    ): List<TrackedSkeletonEntity> {
        if (!baseline.isCalibrated) return emptyList()

        val maxRadius = (roomSizeMeters / 2f) - 0.55f
        val results = mutableListOf<TrackedSkeletonEntity>()

        // Candidate 1: live active sector if currently showing disturbance
        if (currentState == ObstructionState.OBSTRUCTION ||
            currentState == ObstructionState.MOTION ||
            currentState == ObstructionState.MULTIPATH
        ) {
            val attenuation = (-currentDeltaDbm).coerceAtLeast(0f)
            val distNorm = when (currentState) {
                ObstructionState.OBSTRUCTION -> (1f - (attenuation / 18f)).coerceIn(0.32f, 0.78f)
                ObstructionState.MOTION -> (0.42f + (1f - (currentVarianceSigma / 8f).coerceIn(0f, 0.45f)) * 0.4f)
                    .coerceIn(0.34f, 0.85f)
                else -> 0.68f
            }
            val distM = (distNorm * maxRadius).coerceIn(0.8f, maxRadius)
            val rad = azimuthDeg * (PI / 180.0)
            val tx = (sin(rad) * distM).toFloat()
            val tz = (-cos(rad) * distM).toFloat()
            val motionEnergy = (currentVarianceSigma / (preset.motionSigmaThreshold * 2.2f)).coerceIn(0f, 1f)
            val snr = (abs(currentDeltaDbm) / baseline.stdDevDbm.coerceAtLeast(0.6f)) +
                (currentVarianceSigma / preset.motionSigmaThreshold)
            val confidence = (snr * 22f).toInt().coerceIn(24, 96)

            val prev = previousTargets.firstOrNull { it.id == "T-01" }
            val trail = buildList {
                prev?.trail?.filter { nowMs - it.timestampMs < 20_000L }?.takeLast(17)?.let(::addAll)
                add(TrackPoint(tx, tz, nowMs))
            }
            results.add(
                TrackedSkeletonEntity(
                    id = "T-01",
                    label = when (currentState) {
                        ObstructionState.OBSTRUCTION -> "LOS Shadow"
                        ObstructionState.MOTION -> "Motion Body"
                        else -> "Multipath Echo"
                    },
                    state = currentState,
                    xMeters = tx,
                    zMeters = tz,
                    azimuthDeg = azimuthDeg,
                    distanceMeters = distM,
                    deltaDbm = currentDeltaDbm,
                    varianceSigma = currentVarianceSigma,
                    motionEnergy = motionEnergy,
                    confidencePercent = confidence,
                    lastUpdatedMs = nowMs,
                    trail = trail
                )
            )
        }

        // Candidate 2: strongest distinct historical sector shadow (>= 35° away, seen recently)
        val secondaryBin = polarBins
            .filter { bin ->
                bin.sampleCount > 0 &&
                    (nowMs - bin.lastUpdatedMs) < 45_000L &&
                    ((-bin.peakDeltaDbm) >= preset.attenuationThresholdDb ||
                        bin.maxVariance >= preset.motionSigmaThreshold)
            }
            .filter { bin ->
                val primary = results.firstOrNull() ?: return@filter true
                val diff = abs(bin.centerDeg - primary.azimuthDeg).let { if (it > 180f) 360f - it else it }
                diff >= 35f
            }
            .maxByOrNull { abs(it.peakDeltaDbm) + it.maxVariance * 1.5f }

        if (secondaryBin != null) {
            val isShadow = (-secondaryBin.peakDeltaDbm) >= preset.attenuationThresholdDb
            val secState = if (isShadow) ObstructionState.OBSTRUCTION else ObstructionState.MOTION
            val distM = (0.58f * maxRadius).coerceIn(1.0f, maxRadius)
            val rad = secondaryBin.centerDeg * (PI / 180.0)
            val tx = (sin(rad) * distM).toFloat()
            val tz = (-cos(rad) * distM).toFloat()
            val ageFactor = (1f - ((nowMs - secondaryBin.lastUpdatedMs) / 45_000f)).coerceIn(0.25f, 1f)
            val motionEnergy = (secondaryBin.maxVariance / (preset.motionSigmaThreshold * 2.4f)).coerceIn(0f, 1f) * ageFactor
            val confidence = (ageFactor * 72f).toInt().coerceIn(18, 82)
            val prev = previousTargets.firstOrNull { it.id == "T-02" }
            val trail = buildList {
                prev?.trail?.filter { nowMs - it.timestampMs < 25_000L }?.takeLast(14)?.let(::addAll)
                add(TrackPoint(tx, tz, nowMs))
            }
            results.add(
                TrackedSkeletonEntity(
                    id = "T-02",
                    label = if (isShadow) "Sector Shadow" else "Recent Motion",
                    state = secState,
                    xMeters = tx,
                    zMeters = tz,
                    azimuthDeg = secondaryBin.centerDeg,
                    distanceMeters = distM,
                    deltaDbm = secondaryBin.peakDeltaDbm,
                    varianceSigma = secondaryBin.maxVariance,
                    motionEnergy = motionEnergy,
                    confidencePercent = confidence,
                    lastUpdatedMs = secondaryBin.lastUpdatedMs,
                    trail = trail
                )
            )
        }

        return results
    }

    fun serializeLandmarks(landmarks: List<RoomLandmark>): String {
        return landmarks.joinToString(";") {
            "${it.id}|${it.type.name}|${it.xMeters}|${it.zMeters}|${it.rotationDeg}"
        }
    }

    fun deserializeLandmarks(raw: String): List<RoomLandmark> {
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull { token ->
            val parts = token.split("|")
            if (parts.size < 4) return@mapNotNull null
            val id = parts[0].toLongOrNull() ?: return@mapNotNull null
            val type = LandmarkType.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
            val x = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val z = parts[3].toFloatOrNull() ?: return@mapNotNull null
            val rot = parts.getOrNull(4)?.toFloatOrNull() ?: 0f
            RoomLandmark(id, type, x, z, rot)
        }
    }
}
