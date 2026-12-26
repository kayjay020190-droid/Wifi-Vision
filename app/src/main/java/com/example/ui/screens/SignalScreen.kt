package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DisturbanceEvent
import com.example.data.RfMath
import com.example.data.SensitivityPreset
import com.example.data.WaveSightUiState
import com.example.ui.components.OscilloscopeCanvas
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.StatusPill
import com.example.ui.components.obstructionColor
import com.example.ui.components.obstructionContainerColor
import com.example.ui.theme.LocalRfColors

@Composable
fun SignalScreen(
    uiState: WaveSightUiState,
    onRequestPermissions: () -> Unit,
    onSelectSensitivity: (SensitivityPreset) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current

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
                item { PermissionOnboardingCard(onEnableClick = onRequestPermissions) }
            } else {
                // Dual-trace Oscilloscope Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "RSSI & Motion Trace",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface
                                    )
                                }
                                StatusPill(
                                    label = "${uiState.samples.size} pts",
                                    accentColor = cs.primary,
                                    containerColor = cs.primaryContainer
                                )
                            }

                            OscilloscopeCanvas(
                                samples = uiState.samples,
                                baseline = uiState.baseline,
                                preset = uiState.preferences.sensitivityPreset,
                                contentDescriptionText = stringResource(R.string.cd_oscilloscope)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Top: RSSI (dBm) • Dashed: Baseline / Drop",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = "Bottom: σ variance",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rf.warning
                                )
                            }
                        }
                    }
                }

                // Connected Wi-Fi Link Telemetry
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Router,
                                    contentDescription = null,
                                    tint = rf.nominal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Active Link Telemetry",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurface
                                )
                            }
                            if (uiState.connectedLink.isConnected) {
                                val link = uiState.connectedLink
                                TelemetryRow("Network", link.ssid.ifBlank { "Hidden / Restricted" })
                                TelemetryRow("BSSID", link.bssid.ifBlank { "Restricted" })
                                TelemetryRow(
                                    "Band & Channel",
                                    "${link.band.label} • Ch ${link.channel} (${link.frequencyMhz} MHz)"
                                )
                                val speedText = if (link.txLinkSpeedMbps > 0 && link.rxLinkSpeedMbps > 0) {
                                    "Tx ${link.txLinkSpeedMbps} / Rx ${link.rxLinkSpeedMbps} Mbps"
                                } else {
                                    "${link.linkSpeedMbps} Mbps"
                                }
                                TelemetryRow("Link Rate", speedText)
                                TelemetryRow(
                                    "802.11mc RTT",
                                    if (uiState.capabilities.isRttAvailable) "Supported & Ready"
                                    else if (uiState.capabilities.hasRttHardware) "Hardware present (off)"
                                    else "Not supported on device"
                                )
                            } else {
                                Text(
                                    text = "Not connected to a Wi-Fi access point. Connect to start live 350 ms RSSI sampling.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Detection Sensitivity & Haptics
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = rf.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Detection Sensitivity",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SensitivityPreset.entries.forEach { preset ->
                                    val selected = preset == uiState.preferences.sensitivityPreset
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectSensitivity(preset) },
                                        label = { Text(preset.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sensitivity_${preset.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = "Drop threshold ≥ ${uiState.preferences.sensitivityPreset.attenuationThresholdDb} dB • Motion variance ≥ ${uiState.preferences.sensitivityPreset.motionSigmaThreshold} σ",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            HorizontalDivider(color = cs.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Haptic Disturbance Pulse",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurface
                                        )
                                        Text(
                                            text = "Subtle buzz on new obstruction or motion event",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = uiState.preferences.hapticsEnabled,
                                    onCheckedChange = onToggleHaptics,
                                    modifier = Modifier.testTag("haptics_switch")
                                )
                            }
                        }
                    }
                }

                // Event Log Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Disturbance Log",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                        }
                        Text(
                            text = "${uiState.events.size} events",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                if (uiState.events.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = cs.surfaceContainer
                        ) {
                            Text(
                                text = if (uiState.baseline.isCalibrated) {
                                    "Monitoring quietly — walk between your phone and router or place an object in the path to log an event."
                                } else {
                                    "Calibrate your room baseline on the Radar tab to begin logging real disturbance events."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(uiState.events, key = { it.id }) { event ->
                        DisturbanceEventRow(event = event)
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DisturbanceEventRow(event: DisturbanceEvent) {
    val accent = obstructionColor(event.state)
    val container = obstructionContainerColor(event.state)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        label = event.state.label.uppercase(),
                        accentColor = accent,
                        containerColor = container
                    )
                    Text(
                        text = RfMath.formatTimestamp(event.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = event.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = RfMath.formatDelta(event.peakDeltaDbm),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                event.azimuthDeg?.let { deg ->
                    Text(
                        text = RfMath.formatAzimuth(deg),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
