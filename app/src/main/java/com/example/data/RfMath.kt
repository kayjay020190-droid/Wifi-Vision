package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

object RfMath {

    fun frequencyToBand(freqMhz: Int): WifiBand = when (freqMhz) {
        in 2400..2500 -> WifiBand.BAND_2_4
        in 4900..5925 -> WifiBand.BAND_5
        in 5926..7125 -> WifiBand.BAND_6
        else -> WifiBand.UNKNOWN
    }

    fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    /**
     * Estimates distance using the indoor log-distance path loss approximation:
     *   RSSI = P_tx(1m) - 10 * n * log10(d)
     * Reference 1m RSSI is approximated from free-space path loss assuming ~15 dBm EIRP.
     * Note: Indoor walls, furniture, and multipath cause large real-world error.
     */
    fun estimateDistanceMeters(
        rssiDbm: Int,
        freqMhz: Int,
        pathLossExponent: Double = 2.7
    ): Float {
        if (freqMhz <= 0 || rssiDbm >= -10) return 0.5f
        val txAtOneMeter = when (frequencyToBand(freqMhz)) {
            WifiBand.BAND_2_4 -> -38.0
            WifiBand.BAND_5 -> -44.0
            WifiBand.BAND_6 -> -46.0
            WifiBand.UNKNOWN -> -41.0
        }
        val exponent = (txAtOneMeter - rssiDbm) / (10.0 * pathLossExponent)
        return 10.0.pow(exponent).toFloat().coerceIn(0.4f, 99.9f)
    }

    fun parseSecurityBadge(capabilities: String?): String {
        if (capabilities.isNullOrBlank()) return "Open"
        val upper = capabilities.uppercase(Locale.US)
        return when {
            upper.contains("SAE") || upper.contains("WPA3") -> "WPA3"
            upper.contains("WPA2") -> "WPA2"
            upper.contains("WPA") -> "WPA"
            upper.contains("WEP") -> "WEP"
            upper.contains("OWE") -> "OWE"
            else -> "Open"
        }
    }

    fun cleanSsid(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim().removeSurrounding("\"")
        return if (trimmed == "<unknown ssid>") "" else trimmed
    }

    fun emaSmooth(previous: Float?, current: Float, alpha: Float = 0.28f): Float {
        return if (previous == null) current else previous + alpha * (current - previous)
    }

    fun computeMean(values: List<Float>): Float {
        if (values.isEmpty()) return -60f
        var sum = 0.0
        for (v in values) sum += v
        return (sum / values.size).toFloat()
    }

    fun computeStdDev(values: List<Float>, mean: Float = computeMean(values)): Float {
        if (values.size < 2) return 0f
        var sumSq = 0.0
        for (v in values) {
            val d = (v - mean).toDouble()
            sumSq += d * d
        }
        return sqrt(sumSq / values.size).toFloat()
    }

    fun classifyState(
        hasConnection: Boolean,
        isCalibrating: Boolean,
        hasBaseline: Boolean,
        deltaDbm: Float,
        varianceSigma: Float,
        baselineStdDev: Float,
        preset: SensitivityPreset
    ): ObstructionState {
        if (!hasConnection) return ObstructionState.UNAVAILABLE
        if (isCalibrating) return ObstructionState.CALIBRATING
        if (!hasBaseline) return ObstructionState.UNCALIBRATED

        val dynamicMotionThreshold = maxOf(preset.motionSigmaThreshold, baselineStdDev * 2.2f)
        val attenuation = -deltaDbm // positive when signal weakens below baseline

        return when {
            attenuation >= preset.attenuationThresholdDb && varianceSigma < dynamicMotionThreshold -> {
                ObstructionState.OBSTRUCTION
            }
            varianceSigma >= dynamicMotionThreshold -> {
                ObstructionState.MOTION
            }
            abs(deltaDbm) >= preset.attenuationThresholdDb * 0.55f -> {
                ObstructionState.MULTIPATH
            }
            else -> ObstructionState.CLEAR
        }
    }

    fun formatDbm(value: Float?): String {
        return if (value == null) "--" else String.format(Locale.US, "%.0f dBm", value)
    }

    fun formatDelta(deltaDbm: Float): String {
        return String.format(Locale.US, "%+.1f dB", deltaDbm)
    }

    fun formatSigma(sigma: Float): String {
        return String.format(Locale.US, "%.2f σ", sigma)
    }

    fun formatDistance(meters: Float): String {
        return if (meters < 10f) {
            String.format(Locale.US, "~%.1f m", meters)
        } else {
            String.format(Locale.US, "~%.0f m", meters)
        }
    }

    fun formatAzimuth(deg: Float): String {
        val norm = ((deg % 360f) + 360f) % 360f
        val cardinal = when (norm) {
            in 337.5f..360f, in 0f..22.5f -> "N"
            in 22.5f..67.5f -> "NE"
            in 67.5f..112.5f -> "E"
            in 112.5f..157.5f -> "SE"
            in 157.5f..202.5f -> "S"
            in 202.5f..247.5f -> "SW"
            in 247.5f..292.5f -> "W"
            else -> "NW"
        }
        return String.format(Locale.US, "%03.0f° %s", norm, cardinal)
    }

    fun formatTimestamp(ms: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
        return formatter.format(Date(ms))
    }

    fun rssiToQualityFraction(rssiDbm: Int): Float {
        return ((rssiDbm + 95f) / 60f).coerceIn(0.05f, 1f)
    }

    fun sectorForAzimuth(azimuthDeg: Float): Int {
        val normalized = ((azimuthDeg % 360f) + 360f) % 360f
        return ((normalized / 10f).toInt()).coerceIn(0, 35)
    }
}
