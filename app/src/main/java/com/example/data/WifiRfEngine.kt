package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.view.Display
import android.view.Surface
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware-backed Wi-Fi signal and orientation sensor engine.
 * Reads real Android WifiManager, ConnectivityManager, WifiRttManager, and SensorManager data.
 * Never fabricates or simulates RSSI readings or scan results.
 */
class WifiRfEngine(private val context: Context) {

    private val appContext = context.applicationContext
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager: DisplayManager? =
        appContext.getSystemService(DisplayManager::class.java)
    private val rttManager: WifiRttManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            appContext.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        } else {
            null
        }

    private val _azimuthDeg = MutableStateFlow(0f)
    val azimuthDeg: StateFlow<Float> = _azimuthDeg.asStateFlow()

    private val _hasAzimuthLock = MutableStateFlow(false)
    val hasAzimuthLock: StateFlow<Boolean> = _hasAzimuthLock.asStateFlow()

    private val _scanResults = MutableStateFlow<List<ScanResult>>(emptyList())
    val scanResults: StateFlow<List<ScanResult>> = _scanResults.asStateFlow()

    private val _scanUpdatedAtMs = MutableStateFlow(0L)
    val scanUpdatedAtMs: StateFlow<Long> = _scanUpdatedAtMs.asStateFlow()

    @Volatile
    private var latestCallbackWifiInfo: WifiInfo? = null

    private var receiversRegistered = false
    private var networkCallbackRegistered = false
    private var sensorRegistered = false

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var smoothedAzimuth: Float? = null

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR ||
                event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR
            ) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val rotation = displayManager
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                    ?.rotation ?: Surface.ROTATION_0

                val (axisX, axisY) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }

                SensorManager.remapCoordinateSystem(
                    rotationMatrix,
                    axisX,
                    axisY,
                    remappedMatrix
                )
                SensorManager.getOrientation(remappedMatrix, orientationAngles)
                val rawDeg = ((Math.toDegrees(orientationAngles[0].toDouble()).toFloat()) + 360f) % 360f
                val prev = smoothedAzimuth
                val next = if (prev == null) {
                    rawDeg
                } else {
                    var diff = rawDeg - prev
                    if (diff > 180f) diff -= 360f
                    if (diff < -180f) diff += 360f
                    ((prev + diff * 0.22f) + 360f) % 360f
                }
                smoothedAzimuth = next
                _azimuthDeg.value = next
                _hasAzimuthLock.value = true
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                refreshCachedScanResults()
            }
        }
    }

    private val networkCallback: ConnectivityManager.NetworkCallback? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    latestCallbackWifiInfo = networkCapabilities.transportInfo as? WifiInfo
                }

                override fun onLost(network: Network) {
                    latestCallbackWifiInfo = null
                }
            }
        } else {
            null
        }

    fun hasRequiredPermissions(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearbyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return fineGranted && nearbyGranted
    }

    fun getDeviceCapabilities(): DeviceCapabilities {
        val pm = appContext.packageManager
        val wifiEnabled = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)
        val locationEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { locationManager?.isLocationEnabled == true }.getOrDefault(false)
        } else {
            runCatching {
                locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true ||
                    locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
            }.getOrDefault(false)
        }
        val hasRotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
        val hasRttHardware = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
        val isRttAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasRttHardware) {
            runCatching { rttManager?.isAvailable == true }.getOrDefault(false)
        } else {
            false
        }

        return DeviceCapabilities(
            wifiEnabled = wifiEnabled,
            locationServicesEnabled = locationEnabled,
            hasPermissions = hasRequiredPermissions(),
            hasRotationSensor = hasRotationSensor,
            hasRttHardware = hasRttHardware,
            isRttAvailable = isRttAvailable,
            androidApiLevel = Build.VERSION.SDK_INT
        )
    }

    fun start() {
        registerSensors()
        registerWifiReceivers()
        refreshCachedScanResults()
    }

    fun stop() {
        if (sensorRegistered) {
            sensorManager?.unregisterListener(sensorListener)
            sensorRegistered = false
        }
        if (receiversRegistered) {
            runCatching { appContext.unregisterReceiver(scanReceiver) }
            receiversRegistered = false
        }
        val cb = networkCallback
        if (networkCallbackRegistered && cb != null) {
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
            networkCallbackRegistered = false
        }
    }

    private fun registerSensors() {
        if (sensorRegistered || sensorManager == null) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        if (sensor != null) {
            sensorManager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)
            sensorRegistered = true
        }
    }

    private fun registerWifiReceivers() {
        if (!receiversRegistered) {
            val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            ContextCompat.registerReceiver(
                appContext,
                scanReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiversRegistered = true
        }
        val cb = networkCallback
        val cm = connectivityManager
        if (!networkCallbackRegistered &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            cb != null &&
            cm != null
        ) {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            runCatching {
                cm.registerNetworkCallback(request, cb)
                networkCallbackRegistered = true
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun readConnectedLinkInfo(): ConnectedLinkInfo {
        if (!hasRequiredPermissions() && wifiManager?.isWifiEnabled != true) {
            return ConnectedLinkInfo(isConnected = false, timestampMs = System.currentTimeMillis())
        }
        val info: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            latestCallbackWifiInfo ?: runCatching { wifiManager?.connectionInfo }.getOrNull()
        } else {
            runCatching { wifiManager?.connectionInfo }.getOrNull()
        }

        if (info == null || info.rssi <= -127 || info.networkId == -1 && info.frequency <= 0) {
            return ConnectedLinkInfo(isConnected = false, timestampMs = System.currentTimeMillis())
        }

        val freq = info.frequency
        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.txLinkSpeedMbps else -1
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.rxLinkSpeedMbps else -1
        val safeBssid = info.bssid?.takeIf { it != "02:00:00:00:00:00" } ?: ""
        val safeSsid = RfMath.cleanSsid(info.ssid)

        return ConnectedLinkInfo(
            isConnected = true,
            ssid = safeSsid,
            bssid = safeBssid,
            rssiDbm = info.rssi,
            frequencyMhz = freq,
            band = RfMath.frequencyToBand(freq),
            channel = RfMath.frequencyToChannel(freq),
            linkSpeedMbps = info.linkSpeed,
            txLinkSpeedMbps = txSpeed,
            rxLinkSpeedMbps = rxSpeed,
            timestampMs = System.currentTimeMillis()
        )
    }

    @Suppress("DEPRECATION")
    fun triggerActiveScan(): Boolean {
        if (!hasRequiredPermissions()) return false
        return runCatching { wifiManager?.startScan() == true }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun refreshCachedScanResults() {
        if (!hasRequiredPermissions()) {
            _scanResults.value = emptyList()
            return
        }
        val results = runCatching { wifiManager?.scanResults ?: emptyList() }.getOrDefault(emptyList())
        _scanResults.value = results.filter { !it.BSSID.isNullOrBlank() }
        _scanUpdatedAtMs.value = System.currentTimeMillis()
    }

    @SuppressLint("MissingPermission")
    fun runRttRanging(
        bssid: String,
        onResult: (RttRangeState) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onResult(RttRangeState.Error("802.11mc RTT requires Android 9 or newer"))
            return
        }
        if (!hasRequiredPermissions()) {
            onResult(RttRangeState.Error("Location and Nearby Wi-Fi permissions required"))
            return
        }
        val manager = rttManager
        if (manager == null || !manager.isAvailable) {
            onResult(RttRangeState.Error("Wi-Fi RTT is unavailable on this device"))
            return
        }
        val targetScan = _scanResults.value.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }
        if (targetScan == null) {
            onResult(RttRangeState.Error("Access point no longer in scan cache"))
            return
        }
        if (!targetScan.is80211mcResponder) {
            onResult(RttRangeState.Error("Access point does not advertise 802.11mc RTT"))
            return
        }

        val request = RangingRequest.Builder()
            .addAccessPoint(targetScan)
            .build()

        onResult(RttRangeState.Ranging)
        runCatching {
            manager.startRanging(
                request,
                ContextCompat.getMainExecutor(appContext),
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {
                        onResult(RttRangeState.Error("RTT ranging failed (code $code)"))
                    }

                    override fun onRangingResults(results: MutableList<RangingResult>) {
                        val match = results.firstOrNull()
                        if (match != null && match.status == RangingResult.STATUS_SUCCESS) {
                            onResult(
                                RttRangeState.Success(
                                    bssid = bssid,
                                    distanceMeters = match.distanceMm / 1000f,
                                    stdDevMeters = match.distanceStdDevMm / 1000f,
                                    rssiDbm = match.rssi,
                                    timestampMs = System.currentTimeMillis()
                                )
                            )
                        } else {
                            val status = match?.status ?: -1
                            onResult(RttRangeState.Error("RTT responder did not reply (status $status)"))
                        }
                    }
                }
            )
        }.onFailure { err ->
            onResult(RttRangeState.Error(err.localizedMessage ?: "RTT ranging error"))
        }
    }

    fun getDisplaySsid(result: ScanResult): String {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.wifiSsid?.toString()
        } else {
            @Suppress("DEPRECATION")
            result.SSID
        }
        return RfMath.cleanSsid(raw)
    }
}
