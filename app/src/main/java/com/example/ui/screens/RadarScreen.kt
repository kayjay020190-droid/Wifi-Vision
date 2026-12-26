package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ObstructionState
import com.example.data.RfMath
import com.example.data.WaveSightUiState
import com.example.ui.components.MetricCard
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.RadarPolarCanvas
import com.example.ui.components.StatusPill
import com.example.ui.components.obstructionColor
import com.example.ui.components.obstructionContainerColor
import com.example.ui.theme.LocalRfColors

@Composable
fun RadarScreen(
    uiState: WaveSightUiState,
    onRequestPermissions: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onCalibrateClick: () -> Unit,
    onScanClick: () -> Unit,
    onClearMapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rfColors = LocalRfColors.current
    val cs = MaterialTheme.colorScheme
    val stateColor = obstructionColor(uiState.obstructionState)
    val stateContainer = obstructionContainerColor(uiState.obstructionState)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.capabilities.hasPermissions) {
                item {
                    PermissionOnboardingCard(onEnableClick = onRequestPermissions)
                }
            } else {
                // Hardware warning banners when Wi-Fi or Location Services are disabled
                if (!uiState.capabilities.wifiEnabled) {
                    item {
                        HardwareAlertCard(
                            icon = Icons.Rounded.WifiOff,
                            title = "Wi-Fi Radio Disabled",
                            body = "Turn on Wi-Fi so WaveSight can measure real link attenuation and nearby access points.",
                            actionLabel = stringResource(R.string.action_open_wifi_settings),
                            onAction = onOpenWifiSettings,
                            tag = "open_wifi_settings_button"
                        )
                    }
                } else if (!uiState.capabilities.locationServicesEnabled) {
                    item {
                        HardwareAlertCard(
                            icon = Icons.Rounded.LocationOff,
                            title = "Location Services Off",
                            body = "Android hides Wi-Fi scan results while Location Services are disabled. Live connected RSSI still works when connected.",
                            actionLabel = stringResource(R.string.action_open_location_settings),
                            onAction = onOpenLocationSettings,
                            tag = "open_location_settings_button"
                        )
                    }
                }

                // Live status classification banner
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = stateContainer,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(stateColor)
                                    )
                                    Text(
                                        text = uiState.obstructionState.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = stateColor
                                    )
                                }
                                if (uiState.hasAzimuthLock) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Explore,
                                            contentDescription = null,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = RfMath.formatAzimuth(uiState.azimuthDeg),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Text(
                                text = uiState.obstructionState.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            AnimatedVisibility(visible = uiState.isCalibrating) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { uiState.calibrationProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = cs.primary,
                                        trackColor = cs.surfaceContainerHighest
                                    )
                                    Text(
                                        text = "Hold phone still for baseline lock (${(uiState.calibrationProgress * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // Hero 360-degree Polar RF Field Radar Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = cs.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Directional RF Field",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = if (uiState.connectedLink.isConnected) {
                                            val ssid = uiState.connectedLink.ssid.ifBlank { "Connected AP" }
                                            "$ssid • ${uiState.connectedLink.band.label}"
                                        } else {
                                            "Rotate device while connected to map sectors"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill(
                                    label = if (uiState.baseline.isCalibrated) "LOCKED" else "FREE",
                                    accentColor = if (uiState.baseline.isCalibrated) rfColors.nominal else cs.onSurfaceVariant,
                                    containerColor = if (uiState.baseline.isCalibrated) rfColors.nominalContainer else cs.surfaceContainerHigh
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 360.dp)
                                    .align(Alignment.CenterHorizontally)
                            ) {
                                RadarPolarCanvas(
                                    azimuthDeg = uiState.azimuthDeg,
                                    hasAzimuthLock = uiState.hasAzimuthLock,
                                    polarBins = uiState.polarBins,
                                    networks = uiState.networks,
                                    baselineCalibrated = uiState.baseline.isCalibrated,
                                    preset = uiState.preferences.sensitivityPreset,
                                    obstructionState = uiState.obstructionState,
                                    isActive = uiState.connectedLink.isConnected,
                                    contentDescriptionText = stringResource(R.string.cd_radar_canvas)
                                )
                            }

                            // Legend row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                LegendDot(label = "Clear", color = rfColors.nominal)
                                LegendDot(label = "Motion", color = rfColors.warning)
                                LegendDot(label = "Shadow", color = rfColors.alert)
                                LegendDot(label = "Pinned AP", color = cs.primary)
                            }
                        }
                    }
                }

                // Live Numeric Telemetry Strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = "Live RSSI",
                            value = RfMath.formatDbm(uiState.smoothedRssiDbm ?: uiState.currentRssiDbm),
                            accentColor = cs.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Delta",
                            value = if (uiState.baseline.isCalibrated) {
                                RfMath.formatDelta(uiState.currentDeltaDbm)
                            } else {
                                "--"
                            },
                            accentColor = when (uiState.obstructionState) {
                                ObstructionState.OBSTRUCTION -> rfColors.alert
                                ObstructionState.MULTIPATH -> rfColors.warning
                                else -> rfColors.nominal
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Variance",
                            value = if (uiState.connectedLink.isConnected) {
                                RfMath.formatSigma(uiState.currentVarianceSigma)
                            } else {
                                "--"
                            },
                            accentColor = if (uiState.currentVarianceSigma >= uiState.preferences.sensitivityPreset.motionSigmaThreshold) {
                                rfColors.warning
                            } else {
                                cs.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Primary Action Controls
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCalibrateClick,
                            enabled = !uiState.isCalibrating && uiState.connectedLink.isConnected,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("calibrate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Adjust,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isCalibrating) "Sampling…" else stringResource(R.string.action_calibrate),
                                maxLines = 1
                            )
                        }
                        FilledTonalButton(
                            onClick = onScanClick,
                            enabled = uiState.capabilities.wifiEnabled && !uiState.isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scan_aps_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.scanCooldownSec > 0) "${uiState.scanCooldownSec}s" else stringResource(R.string.action_scan),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Secondary row: Clear map & Baseline info
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val baselineText = if (uiState.baseline.isCalibrated) {
                            "Baseline ${RfMath.formatDbm(uiState.baseline.meanDbm)} (±${String.format("%.1f", uiState.baseline.stdDevDbm)} dB)"
                        } else {
                            "No baseline • ${uiState.networks.size} APs cached"
                        }
                        Text(
                            text = baselineText,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onClearMapClick,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_map_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_clear_map), maxLines = 1)
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun LegendDot(
    label: String,
    color: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HardwareAlertCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    tag: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(tag)
            ) {
                Text(actionLabel)
            }
        }
    }
}
