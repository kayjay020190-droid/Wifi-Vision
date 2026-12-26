package com.example

import com.example.data.BaselineCalibration
import com.example.data.LandmarkType
import com.example.data.ObstructionState
import com.example.data.PolarBin
import com.example.data.RoomLandmark
import com.example.data.RoomMath
import com.example.data.RoomViewMode
import com.example.data.SensitivityPreset
import com.example.data.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomMathTest {

    @Test
    fun `2D floor tap inverse projection round-trips accurately`() {
        val w = 800f
        val h = 600f
        val roomSize = 6f
        val worldPt = Vec3(1.5f, 0f, -1.0f)
        val screenPt = RoomMath.projectToScreen(
            point = worldPt,
            viewMode = RoomViewMode.ROOM_2D,
            canvasWidth = w,
            canvasHeight = h,
            roomSizeMeters = roomSize,
            yawDeg = 0f,
            pitchDeg = 0f,
            zoom = 1f
        )
        val recovered = RoomMath.screenToFloorSnapped(
            tap = screenPt,
            viewMode = RoomViewMode.ROOM_2D,
            canvasWidth = w,
            canvasHeight = h,
            roomSizeMeters = roomSize,
            yawDeg = 0f,
            pitchDeg = 0f,
            zoom = 1f
        )
        assertNotNull(recovered)
        assertEquals(1.5f, recovered!!.first, 0.01f)
        assertEquals(-1.0f, recovered.second, 0.01f)
    }

    @Test
    fun `3D floor tap inverse projection snaps to tapped world coordinates`() {
        val w = 900f
        val h = 700f
        val roomSize = 6f
        val worldPt = Vec3(-1.0f, 0f, 1.5f)
        val screenPt = RoomMath.projectToScreen(
            point = worldPt,
            viewMode = RoomViewMode.ROOM_3D,
            canvasWidth = w,
            canvasHeight = h,
            roomSizeMeters = roomSize,
            yawDeg = 32f,
            pitchDeg = 32f,
            zoom = 1f
        )
        val recovered = RoomMath.screenToFloorSnapped(
            tap = screenPt,
            viewMode = RoomViewMode.ROOM_3D,
            canvasWidth = w,
            canvasHeight = h,
            roomSizeMeters = roomSize,
            yawDeg = 32f,
            pitchDeg = 32f,
            zoom = 1f
        )
        assertNotNull(recovered)
        assertEquals(-1.0f, recovered!!.first, 0.01f)
        assertEquals(1.5f, recovered.second, 0.01f)
    }

    @Test
    fun `operator and target skeletons produce finite joints and 17 bones`() {
        val operator = RoomMath.buildOperatorSkeleton(facingAzimuthDeg = 45f, breathPhase = 0.25f)
        assertEquals(17, operator.bonePairs().size)
        operator.allJoints().forEach { j ->
            assertTrue("Expected finite joint coordinate", j.x.isFinite() && j.y.isFinite() && j.z.isFinite())
        }

        val now = 100_000L
        val baseline = BaselineCalibration(isCalibrated = true, meanDbm = -58f, stdDevDbm = 0.9f, sampleCount = 12, calibratedAtMs = now)
        val bins = List(36) { idx ->
            if (idx == 18) PolarBin(idx, idx * 10f, averageRssi = -68f, peakDeltaDbm = -7.2f, maxVariance = 1.1f, sampleCount = 4, lastUpdatedMs = now)
            else PolarBin(idx, idx * 10f)
        }
        val targets = RoomMath.extractTrackedTargets(
            polarBins = bins,
            baseline = baseline,
            currentState = ObstructionState.MOTION,
            currentDeltaDbm = -3.0f,
            currentVarianceSigma = 3.5f,
            azimuthDeg = 20f,
            preset = SensitivityPreset.MEDIUM,
            roomSizeMeters = 6f,
            previousTargets = emptyList(),
            nowMs = now
        )
        assertEquals(2, targets.size)
        assertEquals("T-01", targets[0].id)
        assertEquals("T-02", targets[1].id)

        val skeleton = RoomMath.buildTargetSkeleton(targets[0], animPhase = 0.5f)
        assertEquals(17, skeleton.bonePairs().size)
        skeleton.allJoints().forEach { j ->
            assertTrue(j.x.isFinite() && j.y.isFinite() && j.z.isFinite())
        }
    }

    @Test
    fun `extractTrackedTargets returns empty when uncalibrated`() {
        val targets = RoomMath.extractTrackedTargets(
            polarBins = List(36) { PolarBin(it, it * 10f) },
            baseline = BaselineCalibration(isCalibrated = false),
            currentState = ObstructionState.MOTION,
            currentDeltaDbm = -6f,
            currentVarianceSigma = 4f,
            azimuthDeg = 0f,
            preset = SensitivityPreset.MEDIUM,
            roomSizeMeters = 6f,
            previousTargets = emptyList(),
            nowMs = 50_000L
        )
        assertTrue(targets.isEmpty())
    }

    @Test
    fun `landmark serialization round-trips and ignores malformed records`() {
        val items = listOf(
            RoomLandmark(1L, LandmarkType.WALL, -1.5f, 0.5f, 90f),
            RoomLandmark(2L, LandmarkType.METAL, 1.0f, -2.0f, 0f)
        )
        val encoded = RoomMath.serializeLandmarks(items)
        val decoded = RoomMath.deserializeLandmarks("$encoded;broken|entry;9|UNKNOWN|0|0")
        assertEquals(2, decoded.size)
        assertEquals(LandmarkType.WALL, decoded[0].type)
        assertEquals(90f, decoded[0].rotationDeg, 0.01f)
        assertEquals(LandmarkType.METAL, decoded[1].type)
    }
}
