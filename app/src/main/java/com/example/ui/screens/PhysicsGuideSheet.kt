package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.WaveSightUiState
import com.example.ui.components.CapabilityCheckRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhysicsGuideSheet(
    uiState: WaveSightUiState,
    onDismiss: () -> Unit,
    onToggleTheme: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.guide_title),
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onSurface
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = cs.surfaceContainer
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "How WaveSight Sees Obstructions",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.primary
                    )
                    Text(
                        text = "Walls, metal, furniture, and human bodies absorb and scatter 2.4/5 GHz radio waves. By calibrating a quiet baseline (μ, σ) and fusing real-time RSSI attenuation (ΔdB) and short-term variance (σ) with your device's compass heading, WaveSight highlights signal shadows and movement pulses.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Hardware transparency: consumer Android phones do not expose raw 802.11 Channel State Information (CSI) subcarrier phase, so this app maps true RF attenuation shadows, motion variance, and 802.11mc RTT ranging when supported — never fabricated silhouettes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Device Readiness",
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )
            val caps = uiState.capabilities
            CapabilityCheckRow(
                title = "Wi-Fi Radio",
                subtitle = if (caps.wifiEnabled) "Enabled and reading link metrics" else "Disabled in system settings",
                isAvailable = caps.wifiEnabled
            )
            CapabilityCheckRow(
                title = "Runtime Permissions",
                subtitle = if (caps.hasPermissions) "Location & Nearby Wi-Fi granted" else "Required to read AP scan results",
                isAvailable = caps.hasPermissions
            )
            CapabilityCheckRow(
                title = "Location Services",
                subtitle = if (caps.locationServicesEnabled) "On (scan results allowed)" else "Off (Android may suppress AP list)",
                isAvailable = caps.locationServicesEnabled
            )
            CapabilityCheckRow(
                title = "Rotation Vector Sensor",
                subtitle = if (caps.hasRotationSensor) "Compass heading fused to polar map" else "Unavailable — sweep uses static view",
                isAvailable = caps.hasRotationSensor
            )
            CapabilityCheckRow(
                title = "802.11mc Wi-Fi RTT",
                subtitle = if (caps.isRttAvailable) "Meter-level ToF ranging ready" else "Not supported by this device",
                isAvailable = caps.isRttAvailable
            )

            HorizontalDivider(color = cs.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Dark Lab Theme",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Switch between obsidian RF lab and light paper mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.preferences.isDarkTheme,
                    onCheckedChange = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_switch")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
