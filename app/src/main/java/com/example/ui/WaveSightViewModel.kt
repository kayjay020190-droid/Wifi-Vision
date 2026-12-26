package com.example.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppTab
import com.example.data.BaselineCalibration
import com.example.data.DisturbanceEvent
import com.example.data.LandmarkType
import com.example.data.NetworkFilter
import com.example.data.NetworkSort
import com.example.data.ObstructionState
import com.example.data.PolarBin
import com.example.data.PreferencesRepository
import com.example.data.RfMath
import com.example.data.RoomLandmark
import com.example.data.RoomMath
import com.example.data.RoomSize
import com.example.data.RoomViewMode
import com.example.data.RssiSample
import com.example.data.RttRangeState
import com.example.data.ScannedNetwork
import com.example.data.SensitivityPreset
import com.example.data.WaveSightUiState
import com.example.data.WifiBand
import com.example.data.WifiRfEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class WaveSightViewModel(application: Application) : AndroidViewModel(application) {

    private val rfEngine = WifiRfEngine(application)
    private val preferencesRepo = PreferencesRepository(application)

    private val _uiState = MutableStateFlow(WaveSightUiState())
    val uiState: StateFlow<WaveSightUiState> = _uiState.asStateFlow()

    private val _feedbackMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val feedbackMessage: SharedFlow<String> = _feedbackMessage.asSharedFlow()

    private val _hapticPulse = MutableSharedFlow<ObstructionState>(extraBufferCapacity = 4)
    val hapticPulse: SharedFlow<ObstructionState> = _hapticPulse.asSharedFlow()

    private var pollingJob: Job? = null
    private var cooldownJob: Job? = null
    private var isEngineActive = false

    private val rawWindow = ArrayDeque<Float>(MAX_VARIANCE_WINDOW)
    private val calibrationSamples = mutableListOf<Float>()
    private val apBaselineMap = mutableMapOf<String, Float>()
    private val apAzimuthMap = mutableMapOf<String, Float>()
    private val samplesBuffer = ArrayDeque<RssiSample>(MAX_OSCILLOSCOPE_SAMPLES)
    private val eventsBuffer = ArrayDeque<DisturbanceEvent>(MAX_EVENTS)

    private var lastSmoothedRssi: Float? = null
    private var lastEventTimestampMs: Long = 0L
    private var nextEventId: Long = 1L
    private var calibrationStartMs: Long = 0L

    init {
        viewModelScope.launch {
            preferencesRepo.preferences.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            rfEngine.azimuthDeg.collect { deg ->
                _uiState.update { it.copy(azimuthDeg = deg) }
            }
        }
        viewModelScope.launch {
            rfEngine.hasAzimuthLock.collect { locked ->
                _uiState.update { it.copy(hasAzimuthLock = locked) }
            }
        }
        viewModelScope.launch {
            rfEngine.scanResults.collect { results ->
                val now = System.currentTimeMillis()
                val mapped = results.map { scan ->
                    val bssidKey = scan.BSSID.lowercase()
                    val baseline = apBaselineMap[bssidKey]
                    val delta = baseline?.let { scan.level - it }
                    val isRtt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        scan.is80211mcResponder
                    } else {
                        false
                    }
                    ScannedNetwork(
                        bssid = scan.BSSID,
                        ssid = rfEngine.getDisplaySsid(scan),
                        levelDbm = scan.level,
                        frequencyMhz = scan.frequency,
                        channel = RfMath.frequencyToChannel(scan.frequency),
                        band = RfMath.frequencyToBand(scan.frequency),
                        security = RfMath.parseSecurityBadge(scan.capabilities),
                        isRttResponder = isRtt,
                        estimatedDistanceM = RfMath.estimateDistanceMeters(
                            scan.level,
                            scan.frequency
                        ),
                        baselineDbm = baseline,
                        deltaDbm = delta,
                        mappedAzimuthDeg = apAzimuthMap[bssidKey],
                        lastSeenMs = now
                    )
                }
                _uiState.update {
                    it.copy(
                        networks = mapped,
                        isScanning = false
                    )
                }
            }
        }
        refreshCapabilities()
    }

    fun startSensing() {
        if (isEngineActive) {
            refreshCapabilities()
            return
        }
        isEngineActive = true
        rfEngine.start()
        refreshCapabilities()

        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                if (tick % 6 == 0) {
                    refreshCapabilities()
                }
                sampleLiveTelemetry()
                tick++
                delay(SAMPLE_INTERVAL_MS)
            }
        }
    }

    fun stopSensing() {
        isEngineActive = false
        pollingJob?.cancel()
        pollingJob = null
        rfEngine.stop()
    }

    fun refreshCapabilities() {
        val caps = rfEngine.getDeviceCapabilities()
        _uiState.update { it.copy(capabilities = caps) }
    }

    fun onPermissionsResult() {
        refreshCapabilities()
        rfEngine.refreshCachedScanResults()
        if (_uiState.value.capabilities.hasPermissions) {
            triggerWifiScan(silentIfThrottled = true)
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun setShowGuideSheet(show: Boolean) {
        _uiState.update { it.copy(showGuideSheet = show) }
    }

    fun setShowPermissionRationale(show: Boolean) {
        _uiState.update { it.copy(showPermissionRationale = show) }
    }

    fun setDarkTheme(isDark: Boolean) {
        viewModelScope.launch { preferencesRepo.setDarkTheme(isDark) }
    }

    fun setSensitivityPreset(preset: SensitivityPreset) {
        viewModelScope.launch { preferencesRepo.setSensitivityPreset(preset) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setHapticsEnabled(enabled) }
    }

    fun setNetworkFilter(filter: NetworkFilter) {
        _uiState.update { it.copy(networkFilter = filter) }
    }

    fun setNetworkSort(sort: NetworkSort) {
        _uiState.update { it.copy(networkSort = sort) }
    }

    fun selectNetwork(bssid: String?) {
        _uiState.update {
            it.copy(
                selectedNetworkBssid = bssid,
                rttState = if (bssid == null) RttRangeState.Idle else it.rttState
            )
        }
    }

    fun mapSelectedNetworkToCurrentHeading(bssid: String) {
        val deg = _uiState.value.azimuthDeg
        apAzimuthMap[bssid.lowercase()] = deg
        _uiState.update { state ->
            state.copy(
                networks = state.networks.map { net ->
                    if (net.bssid.equals(bssid, ignoreCase = true)) {
                        net.copy(mappedAzimuthDeg = deg)
                    } else {
                        net
                    }
                }
            )
        }
        _feedbackMessage.tryEmit("Pinned bearing ${RfMath.formatAzimuth(deg)}")
    }

    fun startBaselineCalibration() {
        val state = _uiState.value
        if (!state.connectedLink.isConnected) {
            _feedbackMessage.tryEmit("Connect to a Wi-Fi network before calibrating")
            return
        }
        calibrationSamples.clear()
        calibrationStartMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                isCalibrating = true,
                calibrationProgress = 0f,
                obstructionState = ObstructionState.CALIBRATING
            )
        }
    }

    fun clearPolarMap() {
        _uiState.update {
            it.copy(
                polarBins = List(36) { index ->
                    PolarBin(sectorIndex = index, centerDeg = index * 10f)
                },
                events = emptyList(),
                trackedTargets = emptyList()
            )
        }
        eventsBuffer.clear()
        _feedbackMessage.tryEmit("Cleared directional sweep map and tracked targets")
    }

    fun setRoomViewMode(mode: RoomViewMode) {
        viewModelScope.launch { preferencesRepo.setRoomViewMode(mode) }
    }

    fun setRoomSize(size: RoomSize) {
        viewModelScope.launch { preferencesRepo.setRoomSize(size) }
    }

    fun setShowSkeleton(show: Boolean) {
        viewModelScope.launch { preferencesRepo.setShowSkeleton(show) }
    }

    fun setEditingRoom(editing: Boolean) {
        _uiState.update { it.copy(isEditingRoom = editing) }
    }

    fun setSelectedLandmarkType(type: LandmarkType) {
        _uiState.update { it.copy(selectedLandmarkType = type) }
    }

    fun addOrRemoveLandmarkAt(xMeters: Float, zMeters: Float) {
        val current = _uiState.value.preferences.roomLandmarks
        // If user taps an existing landmark within 0.55m, toggle/remove it for easy editing
        val existing = current.firstOrNull {
            abs(it.xMeters - xMeters) < 0.55f && abs(it.zMeters - zMeters) < 0.55f
        }
        val updated = if (existing != null) {
            current.filterNot { it.id == existing.id }
        } else {
            val nextId = (current.maxOfOrNull { it.id } ?: 0L) + 1L
            current + RoomLandmark(
                id = nextId,
                type = _uiState.value.selectedLandmarkType,
                xMeters = xMeters,
                zMeters = zMeters,
                rotationDeg = ((Math.round(_uiState.value.azimuthDeg / 45f) * 45f) % 360f)
            )
        }
        viewModelScope.launch { preferencesRepo.setRoomLandmarks(updated) }
    }

    fun undoLastLandmark() {
        val current = _uiState.value.preferences.roomLandmarks
        if (current.isNotEmpty()) {
            viewModelScope.launch { preferencesRepo.setRoomLandmarks(current.dropLast(1)) }
        }
    }

    fun clearLandmarks() {
        viewModelScope.launch { preferencesRepo.setRoomLandmarks(emptyList()) }
        _feedbackMessage.tryEmit("Cleared room layout objects")
    }

    fun triggerWifiScan(silentIfThrottled: Boolean = false) {
        val caps = rfEngine.getDeviceCapabilities()
        if (!caps.hasPermissions) {
            _uiState.update { it.copy(showPermissionRationale = true) }
            return
        }
        if (!caps.wifiEnabled) {
            _feedbackMessage.tryEmit("Turn on Wi-Fi to scan nearby access points")
            return
        }
        if (_uiState.value.scanCooldownSec > 0 && !silentIfThrottled) {
            _feedbackMessage.tryEmit("Android scan limit active — retry in ${_uiState.value.scanCooldownSec}s")
            return
        }

        _uiState.update { it.copy(isScanning = true) }
        val started = rfEngine.triggerActiveScan()
        rfEngine.refreshCachedScanResults()

        if (started) {
            _uiState.update { it.copy(lastScanStatus = "Scan requested") }
            startScanCooldown(15)
        } else {
            _uiState.update {
                it.copy(
                    isScanning = false,
                    lastScanStatus = "Throttled by Android (showing cached results)"
                )
            }
            if (!silentIfThrottled) {
                _feedbackMessage.tryEmit(
                    "Android throttled active scan; displaying latest cached APs"
                )
            }
            startScanCooldown(10)
        }
    }

    fun runRttRanging(bssid: String) {
        rfEngine.runRttRanging(bssid) { result ->
            _uiState.update { it.copy(rttState = result) }
        }
    }

    private fun startScanCooldown(seconds: Int) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0 && isActive) {
                _uiState.update { it.copy(scanCooldownSec = remaining) }
                delay(1000L)
                remaining--
            }
            _uiState.update { it.copy(scanCooldownSec = 0) }
        }
    }

    private fun sampleLiveTelemetry() {
        val now = System.currentTimeMillis()
        val link = rfEngine.readConnectedLinkInfo()
        val state = _uiState.value

        if (!link.isConnected) {
            _uiState.update {
                it.copy(
                    connectedLink = link,
                    currentRssiDbm = null,
                    currentDeltaDbm = 0f,
                    currentVarianceSigma = 0f,
                    obstructionState = ObstructionState.UNAVAILABLE,
                    isCalibrating = false,
                    calibrationProgress = 0f
                )
            }
            return
        }

        val rawRssi = link.rssiDbm.toFloat()
        val smoothed = RfMath.emaSmooth(lastSmoothedRssi, rawRssi, alpha = 0.28f)
        lastSmoothedRssi = smoothed

        if (rawWindow.size >= MAX_VARIANCE_WINDOW) rawWindow.removeFirst()
        rawWindow.addLast(rawRssi)
        val varianceSigma = RfMath.computeStdDev(rawWindow.toList())

        var baseline = state.baseline
        var isCalibrating = state.isCalibrating
        var calProgress = state.calibrationProgress

        if (isCalibrating) {
            calibrationSamples.add(rawRssi)
            val elapsed = now - calibrationStartMs
            calProgress = (elapsed.toFloat() / CALIBRATION_DURATION_MS).coerceIn(0f, 1f)
            if (elapsed >= CALIBRATION_DURATION_MS && calibrationSamples.size >= 5) {
                val mean = RfMath.computeMean(calibrationSamples)
                val std = RfMath.computeStdDev(calibrationSamples, mean)
                baseline = BaselineCalibration(
                    isCalibrated = true,
                    meanDbm = mean,
                    stdDevDbm = std.coerceAtLeast(0.6f),
                    sampleCount = calibrationSamples.size,
                    calibratedAtMs = now
                )
                // Capture per-AP baseline snapshots from latest real scan results
                state.networks.forEach { net ->
                    apBaselineMap[net.bssid.lowercase()] = net.levelDbm.toFloat()
                }
                isCalibrating = false
                calProgress = 1f
                _feedbackMessage.tryEmit(
                    "Baseline locked at ${RfMath.formatDbm(mean)} (±${String.format("%.1f", baseline.stdDevDbm)} dB)"
                )
            }
        }

        val deltaDbm = if (baseline.isCalibrated) smoothed - baseline.meanDbm else 0f
        val classification = RfMath.classifyState(
            hasConnection = true,
            isCalibrating = isCalibrating,
            hasBaseline = baseline.isCalibrated,
            deltaDbm = deltaDbm,
            varianceSigma = varianceSigma,
            baselineStdDev = baseline.stdDevDbm,
            preset = state.preferences.sensitivityPreset
        )

        val azimuth = state.azimuthDeg
        val sample = RssiSample(
            timestampMs = now,
            rawDbm = rawRssi,
            smoothedDbm = smoothed,
            deltaDbm = deltaDbm,
            varianceSigma = varianceSigma,
            azimuthDeg = azimuth,
            state = classification
        )
        if (samplesBuffer.size >= MAX_OSCILLOSCOPE_SAMPLES) samplesBuffer.removeFirst()
        samplesBuffer.addLast(sample)

        // Update directional polar bin using live device heading + real RSSI reading
        val sector = RfMath.sectorForAzimuth(azimuth)
        val updatedBins = state.polarBins.toMutableList()
        val oldBin = updatedBins[sector]
        val newCount = oldBin.sampleCount + 1
        val nextAvg = if (oldBin.averageRssi == null) {
            smoothed
        } else {
            oldBin.averageRssi + (smoothed - oldBin.averageRssi) * 0.25f
        }
        val nextPeakDelta = if (abs(deltaDbm) > abs(oldBin.peakDeltaDbm)) {
            deltaDbm
        } else {
            oldBin.peakDeltaDbm * 0.985f
        }
        val nextMaxVar = maxOf(oldBin.maxVariance * 0.98f, varianceSigma)
        updatedBins[sector] = oldBin.copy(
            averageRssi = nextAvg,
            peakDeltaDbm = nextPeakDelta,
            maxVariance = nextMaxVar,
            sampleCount = newCount,
            lastUpdatedMs = now
        )

        // Log significant real RF disturbance events with cooldown
        if (baseline.isCalibrated &&
            !isCalibrating &&
            (classification == ObstructionState.OBSTRUCTION || classification == ObstructionState.MOTION) &&
            now - lastEventTimestampMs >= EVENT_COOLDOWN_MS
        ) {
            lastEventTimestampMs = now
            val summary = when (classification) {
                ObstructionState.OBSTRUCTION ->
                    "Line-of-sight drop of ${RfMath.formatDelta(deltaDbm)}"
                ObstructionState.MOTION ->
                    "High signal variance (${RfMath.formatSigma(varianceSigma)})"
                else -> classification.detail
            }
            val event = DisturbanceEvent(
                id = nextEventId++,
                timestampMs = now,
                state = classification,
                peakDeltaDbm = deltaDbm,
                peakVariance = varianceSigma,
                azimuthDeg = if (state.hasAzimuthLock) azimuth else null,
                summary = summary
            )
            if (eventsBuffer.size >= MAX_EVENTS) eventsBuffer.removeLast()
            eventsBuffer.addFirst(event)
            if (state.preferences.hapticsEnabled) {
                _hapticPulse.tryEmit(classification)
            }
        }

        val updatedNetworks = if (apBaselineMap.isNotEmpty()) {
            state.networks.map { net ->
                val base = apBaselineMap[net.bssid.lowercase()]
                if (base != null) net.copy(baselineDbm = base, deltaDbm = net.levelDbm - base) else net
            }
        } else {
            state.networks
        }

        val updatedTargets = RoomMath.extractTrackedTargets(
            polarBins = updatedBins,
            baseline = baseline,
            currentState = classification,
            currentDeltaDbm = deltaDbm,
            currentVarianceSigma = varianceSigma,
            azimuthDeg = azimuth,
            preset = state.preferences.sensitivityPreset,
            roomSizeMeters = state.preferences.roomSize.meters,
            previousTargets = state.trackedTargets,
            nowMs = now
        )

        _uiState.update {
            it.copy(
                connectedLink = link,
                currentRssiDbm = rawRssi,
                smoothedRssiDbm = smoothed,
                currentDeltaDbm = deltaDbm,
                currentVarianceSigma = varianceSigma,
                obstructionState = classification,
                baseline = baseline,
                isCalibrating = isCalibrating,
                calibrationProgress = calProgress,
                samples = samplesBuffer.toList(),
                polarBins = updatedBins,
                events = updatedEventsOrKeep(eventsBuffer),
                networks = updatedNetworks,
                trackedTargets = updatedTargets
            )
        }
    }

    private fun updatedEventsOrKeep(buffer: ArrayDeque<DisturbanceEvent>): List<DisturbanceEvent> {
        return buffer.toList()
    }

    override fun onCleared() {
        stopSensing()
        super.onCleared()
    }

    companion object {
        private const val SAMPLE_INTERVAL_MS = 350L
        private const val MAX_VARIANCE_WINDOW = 10
        private const val MAX_OSCILLOSCOPE_SAMPLES = 96
        private const val MAX_EVENTS = 40
        private const val CALIBRATION_DURATION_MS = 4000L
        private const val EVENT_COOLDOWN_MS = 3500L
    }
}

fun filterAndSortNetworks(
    networks: List<ScannedNetwork>,
    filter: NetworkFilter,
    sort: NetworkSort
): List<ScannedNetwork> {
    val filtered = when (filter) {
        NetworkFilter.ALL -> networks
        NetworkFilter.GHZ_2_4 -> networks.filter { it.band == WifiBand.BAND_2_4 }
        NetworkFilter.GHZ_5 -> networks.filter { it.band == WifiBand.BAND_5 }
        NetworkFilter.GHZ_6 -> networks.filter { it.band == WifiBand.BAND_6 }
        NetworkFilter.RTT -> networks.filter { it.isRttResponder }
    }
    return when (sort) {
        NetworkSort.STRENGTH -> filtered.sortedByDescending { it.levelDbm }
        NetworkSort.DELTA -> filtered.sortedByDescending { abs(it.deltaDbm ?: 0f) }
        NetworkSort.FREQUENCY -> filtered.sortedBy { it.frequencyMhz }
    }
}
