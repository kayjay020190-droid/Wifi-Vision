package com.example.data

import androidx.annotation.StringRes
import com.example.R

enum class AppTab(
    val route: String,
    @param:StringRes val labelRes: Int
) {
    RADAR("radar", R.string.nav_radar),
    ROOM("room", R.string.nav_room),
    SIGNAL("signal", R.string.nav_signal),
    NETWORKS("networks", R.string.nav_networks)
}

enum class WifiBand(val label: String) {
    BAND_2_4("2.4 GHz"),
    BAND_5("5 GHz"),
    BAND_6("6 GHz"),
    UNKNOWN("Unknown")
}

enum class ObstructionState(
    val label: String,
    val detail: String
) {
    UNAVAILABLE("No Signal", "Connect to Wi-Fi or grant permissions to begin sensing"),
    UNCALIBRATED("Uncalibrated", "Tap Calibrate in a quiet spot to set baseline"),
    CALIBRATING("Calibrating", "Sampling ambient RF noise floor…"),
    CLEAR("Clear Path", "Signal stable near calibrated room baseline"),
    MULTIPATH("Multipath Shift", "Mild reflection or diffraction detected"),
    MOTION("Motion Pulse", "Rapid RSSI variance — object or body moving"),
    OBSTRUCTION("Obstruction", "Sustained signal attenuation / line-of-sight shadow")
}

enum class SensitivityPreset(
    val label: String,
    val attenuationThresholdDb: Float,
    val motionSigmaThreshold: Float
) {
    HIGH("High", 2.5f, 1.4f),
    MEDIUM("Balanced", 4.5f, 2.2f),
    LOW("Steady", 7.0f, 3.2f)
}

enum class NetworkFilter(val label: String) {
    ALL("All"),
    GHZ_2_4("2.4 GHz"),
    GHZ_5("5 GHz"),
    GHZ_6("6 GHz"),
    RTT("802.11mc RTT")
}

enum class NetworkSort(val label: String) {
    STRENGTH("Strongest"),
    DELTA("Largest ΔdBm"),
    FREQUENCY("Frequency")
}

data class ConnectedLinkInfo(
    val isConnected: Boolean = false,
    val ssid: String = "",
    val bssid: String = "",
    val rssiDbm: Int = -100,
    val frequencyMhz: Int = 0,
    val band: WifiBand = WifiBand.UNKNOWN,
    val channel: Int = 0,
    val linkSpeedMbps: Int = 0,
    val txLinkSpeedMbps: Int = -1,
    val rxLinkSpeedMbps: Int = -1,
    val timestampMs: Long = 0L
)

data class RssiSample(
    val timestampMs: Long,
    val rawDbm: Float,
    val smoothedDbm: Float,
    val deltaDbm: Float,
    val varianceSigma: Float,
    val azimuthDeg: Float,
    val state: ObstructionState
)

data class PolarBin(
    val sectorIndex: Int,
    val centerDeg: Float,
    val averageRssi: Float? = null,
    val peakDeltaDbm: Float = 0f,
    val maxVariance: Float = 0f,
    val sampleCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

data class DisturbanceEvent(
    val id: Long,
    val timestampMs: Long,
    val state: ObstructionState,
    val peakDeltaDbm: Float,
    val peakVariance: Float,
    val azimuthDeg: Float?,
    val summary: String
)

data class ScannedNetwork(
    val bssid: String,
    val ssid: String,
    val levelDbm: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val band: WifiBand,
    val security: String,
    val isRttResponder: Boolean,
    val estimatedDistanceM: Float,
    val baselineDbm: Float? = null,
    val deltaDbm: Float? = null,
    val mappedAzimuthDeg: Float? = null,
    val lastSeenMs: Long = 0L
)

sealed interface RttRangeState {
    data object Idle : RttRangeState
    data object Ranging : RttRangeState
    data class Success(
        val bssid: String,
        val distanceMeters: Float,
        val stdDevMeters: Float,
        val rssiDbm: Int,
        val timestampMs: Long
    ) : RttRangeState
    data class Error(val message: String) : RttRangeState
}

data class DeviceCapabilities(
    val wifiEnabled: Boolean = false,
    val locationServicesEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val hasRotationSensor: Boolean = false,
    val hasRttHardware: Boolean = false,
    val isRttAvailable: Boolean = false,
    val androidApiLevel: Int = 0
)

data class AppPreferences(
    val isDarkTheme: Boolean = true,
    val sensitivityPreset: SensitivityPreset = SensitivityPreset.MEDIUM,
    val hapticsEnabled: Boolean = true,
    val roomViewMode: RoomViewMode = RoomViewMode.ROOM_3D,
    val roomSize: RoomSize = RoomSize.MEDIUM,
    val showSkeleton: Boolean = true,
    val roomLandmarks: List<RoomLandmark> = emptyList()
)

data class BaselineCalibration(
    val isCalibrated: Boolean = false,
    val meanDbm: Float = -60f,
    val stdDevDbm: Float = 1f,
    val sampleCount: Int = 0,
    val calibratedAtMs: Long = 0L
)

data class WaveSightUiState(
    val currentTab: AppTab = AppTab.RADAR,
    val capabilities: DeviceCapabilities = DeviceCapabilities(),
    val preferences: AppPreferences = AppPreferences(),
    val connectedLink: ConnectedLinkInfo = ConnectedLinkInfo(),
    val azimuthDeg: Float = 0f,
    val hasAzimuthLock: Boolean = false,
    val currentRssiDbm: Float? = null,
    val smoothedRssiDbm: Float? = null,
    val currentDeltaDbm: Float = 0f,
    val currentVarianceSigma: Float = 0f,
    val obstructionState: ObstructionState = ObstructionState.UNAVAILABLE,
    val baseline: BaselineCalibration = BaselineCalibration(),
    val isCalibrating: Boolean = false,
    val calibrationProgress: Float = 0f,
    val samples: List<RssiSample> = emptyList(),
    val polarBins: List<PolarBin> = List(36) { index ->
        PolarBin(sectorIndex = index, centerDeg = index * 10f)
    },
    val events: List<DisturbanceEvent> = emptyList(),
    val networks: List<ScannedNetwork> = emptyList(),
    val networkFilter: NetworkFilter = NetworkFilter.ALL,
    val networkSort: NetworkSort = NetworkSort.STRENGTH,
    val selectedNetworkBssid: String? = null,
    val isScanning: Boolean = false,
    val scanCooldownSec: Int = 0,
    val lastScanStatus: String? = null,
    val rttState: RttRangeState = RttRangeState.Idle,
    val showGuideSheet: Boolean = false,
    val showPermissionRationale: Boolean = false,
    val trackedTargets: List<TrackedSkeletonEntity> = emptyList(),
    val isEditingRoom: Boolean = false,
    val selectedLandmarkType: LandmarkType = LandmarkType.WALL
)
