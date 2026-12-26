package com.example

import com.example.data.NetworkFilter
import com.example.data.NetworkSort
import com.example.data.ObstructionState
import com.example.data.RfMath
import com.example.data.ScannedNetwork
import com.example.data.SensitivityPreset
import com.example.data.WifiBand
import com.example.ui.filterAndSortNetworks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RfMathTest {

    @Test
    fun `frequency maps to correct Wi-Fi band and channel`() {
        assertEquals(WifiBand.BAND_2_4, RfMath.frequencyToBand(2412))
        assertEquals(1, RfMath.frequencyToChannel(2412))
        assertEquals(14, RfMath.frequencyToChannel(2484))
        assertEquals(WifiBand.BAND_5, RfMath.frequencyToBand(5180))
        assertEquals(36, RfMath.frequencyToChannel(5180))
        assertEquals(WifiBand.BAND_6, RfMath.frequencyToBand(5975))
        assertEquals(5, RfMath.frequencyToChannel(5975))
        assertEquals(WifiBand.UNKNOWN, RfMath.frequencyToBand(900))
    }

    @Test
    fun `estimateDistanceMeters increases as signal weakens and stays bounded`() {
        val close = RfMath.estimateDistanceMeters(-45, 5180)
        val far = RfMath.estimateDistanceMeters(-75, 5180)
        assertTrue("Expected farther AP to have larger FSPL distance", far > close)
        val maxClamped = RfMath.estimateDistanceMeters(-120, 2412)
        assertTrue(maxClamped <= 99.9f)
        val minClamped = RfMath.estimateDistanceMeters(-5, 2412)
        assertTrue(minClamped >= 0.4f)
    }

    @Test
    fun `classifyState detects obstruction, motion, multipath, and clear accurately`() {
        val preset = SensitivityPreset.MEDIUM
        assertEquals(
            ObstructionState.UNAVAILABLE,
            RfMath.classifyState(false, false, false, 0f, 0f, 1f, preset)
        )
        assertEquals(
            ObstructionState.CALIBRATING,
            RfMath.classifyState(true, true, false, 0f, 0f, 1f, preset)
        )
        assertEquals(
            ObstructionState.UNCALIBRATED,
            RfMath.classifyState(true, false, false, 0f, 0f, 1f, preset)
        )
        assertEquals(
            ObstructionState.CLEAR,
            RfMath.classifyState(true, false, true, -0.8f, 0.7f, 0.8f, preset)
        )
        assertEquals(
            ObstructionState.MULTIPATH,
            RfMath.classifyState(true, false, true, -2.8f, 0.8f, 0.8f, preset)
        )
        assertEquals(
            ObstructionState.MOTION,
            RfMath.classifyState(true, false, true, -1.5f, 3.1f, 0.8f, preset)
        )
        assertEquals(
            ObstructionState.OBSTRUCTION,
            RfMath.classifyState(true, false, true, -6.5f, 0.9f, 0.8f, preset)
        )
    }

    @Test
    fun `security badge and azimuth helpers handle edge inputs`() {
        assertEquals("WPA3", RfMath.parseSecurityBadge("[WPA2-PSK+SAE][ESS]"))
        assertEquals("WPA2", RfMath.parseSecurityBadge("[WPA2-PSK-CCMP][ESS]"))
        assertEquals("Open", RfMath.parseSecurityBadge(""))
        assertEquals("000° N", RfMath.formatAzimuth(360f))
        assertEquals("090° E", RfMath.formatAzimuth(90f))
        assertEquals(35, RfMath.sectorForAzimuth(355f))
        assertEquals(35, RfMath.sectorForAzimuth(-1f))
    }

    @Test
    fun `filterAndSortNetworks filters by band and RTT and sorts properly`() {
        val sample = listOf(
            ScannedNetwork("aa", "TwoG", -62, 2412, 1, WifiBand.BAND_2_4, "WPA2", false, 4f, deltaDbm = -1.0f),
            ScannedNetwork("bb", "FiveG", -50, 5180, 36, WifiBand.BAND_5, "WPA3", true, 2f, deltaDbm = -6.0f),
            ScannedNetwork("cc", "SixG", -70, 5975, 5, WifiBand.BAND_6, "WPA3", false, 6f, deltaDbm = -3.0f)
        )
        assertEquals(1, filterAndSortNetworks(sample, NetworkFilter.RTT, NetworkSort.STRENGTH).size)
        assertEquals(
            "bb",
            filterAndSortNetworks(sample, NetworkFilter.ALL, NetworkSort.STRENGTH).first().bssid
        )
        assertEquals(
            "bb",
            filterAndSortNetworks(sample, NetworkFilter.ALL, NetworkSort.DELTA).first().bssid
        )
        assertEquals(
            "aa",
            filterAndSortNetworks(sample, NetworkFilter.ALL, NetworkSort.FREQUENCY).first().bssid
        )
    }
}
