package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.AppPreferences
import com.example.data.BaselineCalibration
import com.example.data.DeviceCapabilities
import com.example.data.LandmarkType
import com.example.data.ObstructionState
import com.example.data.PolarBin
import com.example.data.RoomLandmark
import com.example.data.RoomViewMode
import com.example.data.TrackedSkeletonEntity
import com.example.data.WaveSightUiState
import com.example.ui.screens.RoomScreen
import com.example.ui.theme.WaveSightTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WaveSightRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app renders all four tabs and opens physics guide without error`() {
        composeRule.onNodeWithText("WaveSight").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_radar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_room").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_signal").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_networks").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_room").performClick()
        composeRule.onNodeWithText("See the RF Field Around You").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_signal").performClick()
        composeRule.onNodeWithTag("nav_networks").performClick()

        composeRule.onNodeWithTag("physics_guide_button").performClick()
        composeRule.onNodeWithText("Physics & Capabilities").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomScreenRenderTest {

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

    @Test
    fun `room screen renders 3D scene, tracking skeletons, and edit controls cleanly`() {
        var toggled2d = false
        var toggledSkeleton = false
        var toggledEdit = false

        val fakeState = WaveSightUiState(
            capabilities = DeviceCapabilities(
                wifiEnabled = true,
                locationServicesEnabled = true,
                hasPermissions = true,
                hasRotationSensor = true
            ),
            preferences = AppPreferences(
                roomViewMode = RoomViewMode.ROOM_3D,
                showSkeleton = true,
                roomLandmarks = listOf(
                    RoomLandmark(1L, LandmarkType.WALL, -1.5f, 0.0f, 0f),
                    RoomLandmark(2L, LandmarkType.DESK, 1.0f, 1.0f, 90f)
                )
            ),
            baseline = BaselineCalibration(isCalibrated = true, meanDbm = -58f, stdDevDbm = 0.8f),
            polarBins = List(36) { idx ->
                if (idx in 0..2) PolarBin(idx, idx * 10f, -66f, -7f, 3.2f, 5, 1000L)
                else PolarBin(idx, idx * 10f)
            },
            trackedTargets = listOf(
                TrackedSkeletonEntity(
                    id = "T-01",
                    label = "Motion Body",
                    state = ObstructionState.MOTION,
                    xMeters = 0.6f,
                    zMeters = -1.6f,
                    azimuthDeg = 20f,
                    distanceMeters = 1.7f,
                    deltaDbm = -5.4f,
                    varianceSigma = 3.6f,
                    motionEnergy = 0.8f,
                    confidencePercent = 84,
                    lastUpdatedMs = 1000L
                )
            ),
            isEditingRoom = true
        )

        composeRule.setContent {
            WaveSightTheme {
                RoomScreen(
                    uiState = fakeState,
                    onRequestPermissions = {},
                    onViewModeChange = { if (it == RoomViewMode.ROOM_2D) toggled2d = true },
                    onRoomSizeChange = {},
                    onToggleSkeleton = { toggledSkeleton = true },
                    onToggleEditMode = { toggledEdit = true },
                    onSelectLandmarkType = {},
                    onFloorTap = { _, _ -> },
                    onUndoLandmark = {},
                    onClearLandmarks = {}
                )
            }
        }

        composeRule.onNodeWithText("Spatial Room Map").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_room_2d").performClick()
        composeRule.onNodeWithTag("room_lazy_list")
            .performScrollToNode(hasTestTag("toggle_skeleton_chip"))
        composeRule.onNodeWithTag("toggle_skeleton_chip").performClick()
        composeRule.onNodeWithTag("toggle_edit_room_chip").performClick()
        composeRule.onNodeWithTag("room_lazy_list")
            .performScrollToNode(hasTestTag("landmark_wall"))
        composeRule.onNodeWithTag("landmark_wall").assertIsDisplayed()
        composeRule.onNodeWithTag("landmark_metal").assertIsDisplayed()
        composeRule.onNodeWithTag("room_lazy_list")
            .performScrollToNode(hasTestTag("tracked_target_T-01"))
        composeRule.onNodeWithTag("tracked_target_T-01").assertIsDisplayed()

        assertTrue("Expected 2D toggle callback", toggled2d)
        assertTrue("Expected skeleton toggle callback", toggledSkeleton)
        assertTrue("Expected edit mode toggle callback", toggledEdit)
    }
}
