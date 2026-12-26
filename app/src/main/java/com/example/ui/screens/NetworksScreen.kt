package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.NetworkFilter
import com.example.data.NetworkSort
import com.example.data.RfMath
import com.example.data.RttRangeState
import com.example.data.ScannedNetwork
import com.example.data.WaveSightUiState
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.RttBadge
import com.example.ui.components.SignalBarsCanvas
import com.example.ui.filterAndSortNetworks
import com.example.ui.theme.LocalRfColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworksScreen(
    uiState: WaveSightUiState,
    onRequestPermissions: () -> Unit,
    onFilterChange: (NetworkFilter) -> Unit,
    onSortChange: (NetworkSort) -> Unit,
    onScanClick: () -> Unit,
    onSelectNetwork: (String?) -> Unit,
    onPinBearing: (String) -> Unit,
    onRunRtt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val displayed = remember(uiState.networks, uiState.networkFilter, uiState.networkSort) {
        filterAndSortNetworks(uiState.networks, uiState.networkFilter, uiState.networkSort)
    }
    val selectedNetwork = remember(uiState.networks, uiState.selectedNetworkBssid) {
        uiState.networks.firstOrNull { it.bssid == uiState.selectedNetworkBssid }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.capabilities.hasPermissions) {
                item { PermissionOnboardingCard(onEnableClick = onRequestPermissions) }
            } else {
                // Header with scan CTA and sort cycle
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Nearby RF Nodes",
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface
                            )
                            Text(
                                text = "${displayed.size} visible • ${uiState.lastScanStatus ?: "Ready to scan"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onScanClick,
                            enabled = uiState.capabilities.wifiEnabled && !uiState.isScanning,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("networks_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.scanCooldownSec > 0) "${uiState.scanCooldownSec}s" else stringResource(R.string.action_scan)
                            )
                        }
                    }
                }

                // Filter chip row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NetworkFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = filter == uiState.networkFilter,
                                onClick = { onFilterChange(filter) },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // Sort row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Distances are FSPL estimates (indoor walls affect accuracy)",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val values = NetworkSort.entries
                                val next = values[(values.indexOf(uiState.networkSort) + 1) % values.size]
                                onSortChange(next)
                            },
                            modifier = Modifier.testTag("sort_networks_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(uiState.networkSort.label)
                        }
                    }
                }

                if (displayed.isEmpty()) {
                    item { EmptyNetworksCard(onScanClick = onScanClick) }
                } else {
                    items(displayed, key = { it.bssid }) { net ->
                        NetworkItemCard(
                            network = net,
                            isCurrentConnection = net.bssid.equals(uiState.connectedLink.bssid, ignoreCase = true),
                            onClick = { onSelectNetwork(net.bssid) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }

    if (selectedNetwork != null) {
        ModalBottomSheet(
            onDismissRequest = { onSelectNetwork(null) },
            containerColor = cs.surfaceContainerLow
        ) {
            ApDetailSheetContent(
                network = selectedNetwork,
                currentAzimuth = uiState.azimuthDeg,
                isRttAvailable = uiState.capabilities.isRttAvailable,
                rttState = uiState.rttState,
                onPinBearing = { onPinBearing(selectedNetwork.bssid) },
                onRunRtt = { onRunRtt(selectedNetwork.bssid) }
            )
        }
    }
}

@Composable
private fun NetworkItemCard(
    network: ScannedNetwork,
    isCurrentConnection: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current
    val displaySsid = network.ssid.ifBlank { "Hidden Network" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("network_card_${network.bssid}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentConnection) cs.primaryContainer.copy(alpha = 0.28f)
            else cs.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SignalBarsCanvas(rssiDbm = network.levelDbm)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displaySsid,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (network.isRttResponder) {
                        RttBadge()
                    }
                }
                Text(
                    text = "${network.band.label} • Ch ${network.channel} • ${network.security}${network.mappedAzimuthDeg?.let { " • ${RfMath.formatAzimuth(it)}" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${network.levelDbm} dBm",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurface
                )
                val delta = network.deltaDbm
                if (delta != null && abs(delta) >= 0.5f) {
                    Text(
                        text = RfMath.formatDelta(delta),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (delta < -2.5f) rf.alert else rf.nominal
                    )
                } else {
                    Text(
                        text = RfMath.formatDistance(network.estimatedDistanceM),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyNetworksCard(onScanClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_rf_empty_scan_1798309489967)
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_rf_empty_scan_1798309489967,
                contentDescription = stringResource(R.string.cd_empty_scan),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
            )
            Text(
                text = stringResource(R.string.empty_networks_title),
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface
            )
            Text(
                text = stringResource(R.string.empty_networks_body),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Button(
                onClick = onScanClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_scan_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_scan))
            }
        }
    }
}

@Composable
private fun ApDetailSheetContent(
    network: ScannedNetwork,
    currentAzimuth: Float,
    isRttAvailable: Boolean,
    rttState: RttRangeState,
    onPinBearing: () -> Unit,
    onRunRtt: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = network.ssid.ifBlank { "Hidden Network" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = cs.onSurface
                )
                Text(
                    text = network.bssid,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
            if (network.isRttResponder) RttBadge()
        }

        HorizontalDivider(color = cs.outlineVariant)

        DetailPair("Signal Level", "${network.levelDbm} dBm")
        DetailPair("Band / Channel", "${network.band.label} • Ch ${network.channel} (${network.frequencyMhz} MHz)")
        DetailPair("Security", network.security)
        DetailPair("FSPL Estimate", "${RfMath.formatDistance(network.estimatedDistanceM)} (approx.)")
        network.baselineDbm?.let { base ->
            DetailPair(
                "vs. Baseline",
                "${RfMath.formatDelta(network.deltaDbm ?: 0f)} (from ${RfMath.formatDbm(base)})"
            )
        }
        DetailPair(
            "Radar Bearing",
            network.mappedAzimuthDeg?.let { RfMath.formatAzimuth(it) } ?: "Not pinned yet"
        )

        FilledTonalButton(
            onClick = onPinBearing,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("pin_bearing_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Explore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pin to Heading (${RfMath.formatAzimuth(currentAzimuth)})")
        }

        if (network.isRttResponder) {
            Button(
                onClick = onRunRtt,
                enabled = isRttAvailable && rttState !is RttRangeState.Ranging,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_rtt_button")
            ) {
                if (rttState is RttRangeState.Ranging) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = cs.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Measuring RTT…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Straighten,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Measure 802.11mc Distance")
                }
            }

            when (rttState) {
                is RttRangeState.Success -> {
                    if (rttState.bssid.equals(network.bssid, ignoreCase = true)) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = rf.nominalContainer
                        ) {
                            Text(
                                text = "RTT Distance: ${String.format("%.2f m", rttState.distanceMeters)} (±${String.format("%.2f m", rttState.stdDevMeters)}) • ${rttState.rssiDbm} dBm",
                                style = MaterialTheme.typography.labelMedium,
                                color = rf.nominal,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
                is RttRangeState.Error -> {
                    Text(
                        text = rttState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error
                    )
                }
                else -> Unit
            }
        } else {
            Text(
                text = "This access point does not advertise 802.11mc Wi-Fi RTT Time-of-Flight ranging.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailPair(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
