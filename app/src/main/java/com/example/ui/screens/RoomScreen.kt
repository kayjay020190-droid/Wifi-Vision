package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LandmarkType
import com.example.data.RfMath
import com.example.data.RoomSize
import com.example.data.RoomViewMode
import com.example.data.TrackedSkeletonEntity
import com.example.data.WaveSightUiState
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.RoomScanCanvas
import com.example.ui.components.StatusPill
import com.example.ui.components.obstructionColor
import com.example.ui.components.obstructionContainerColor
import com.example.ui.theme.LocalRfColors

@Composable
fun RoomScreen(
    uiState: WaveSightUiState,
    onRequestPermissions: () -> Unit,
    onViewModeChange: (RoomViewMode) -> Unit,
    onRoomSizeChange: (RoomSize) -> Unit,
    onToggleSkeleton: (Boolean) -> Unit,
    onToggleEditMode: (Boolean) -> Unit,
    onSelectLandmarkType: (LandmarkType) -> Unit,
    onFloorTap: (Float, Float) -> Unit,
    onUndoLandmark: () -> Unit,
    onClearLandmarks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current
    val prefs = uiState.preferences

    var yawDeg by remember { mutableFloatStateOf(32f) }
    var pitchDeg by remember { mutableFloatStateOf(32f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("room_lazy_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.capabilities.hasPermissions) {
                item { PermissionOnboardingCard(onEnableClick = onRequestPermissions) }
            } else {
                // Header with 2D / 3D Segmented Toggle & Camera Reset
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Spatial Room Map",
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (uiState.isEditingRoom) {
                                    "Tap floor to place or remove ${prefs.roomLandmarks.size} object(s)"
                                } else if (prefs.roomViewMode == RoomViewMode.ROOM_3D) {
                                    "Drag to orbit • Pinch to zoom"
                                } else {
                                    "Top-down RF blueprint • Pinch to zoom"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.testTag("room_view_toggle")
                        ) {
                            RoomViewMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = prefs.roomViewMode == mode,
                                    onClick = { onViewModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = RoomViewMode.entries.size
                                    ),
                                    modifier = Modifier.testTag("mode_${mode.name.lowercase()}")
                                ) {
                                    Text(mode.label)
                                }
                            }
                        }
                    }
                }

                // Hero Interactive 2D / 3D Room Canvas Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(MaterialTheme.shapes.extraLarge)
                        ) {
                            RoomScanCanvas(
                                viewMode = prefs.roomViewMode,
                                roomSizeMeters = prefs.roomSize.meters,
                                yawDeg = yawDeg,
                                pitchDeg = pitchDeg,
                                zoom = zoom,
                                azimuthDeg = uiState.azimuthDeg,
                                polarBins = uiState.polarBins,
                                baselineCalibrated = uiState.baseline.isCalibrated,
                                preset = prefs.sensitivityPreset,
                                networks = uiState.networks,
                                landmarks = prefs.roomLandmarks,
                                trackedTargets = uiState.trackedTargets,
                                showSkeleton = prefs.showSkeleton,
                                isEditingRoom = uiState.isEditingRoom,
                                obstructionState = uiState.obstructionState,
                                onOrbitDrag = { dYaw, dPitch, zFactor ->
                                    yawDeg = (yawDeg + dYaw) % 360f
                                    pitchDeg = (pitchDeg + dPitch).coerceIn(10f, 76f)
                                    zoom = (zoom * zFactor).coerceIn(0.7f, 2.1f)
                                },
                                onFloorTap = onFloorTap,
                                contentDescriptionText = stringResource(R.string.cd_room_canvas)
                            )

                            // Top-left live RF estimate pill
                            StatusPill(
                                label = if (prefs.showSkeleton) "RF POSE EST" else "RAW SCAN",
                                accentColor = if (uiState.trackedTargets.isNotEmpty()) rf.warning else cs.primary,
                                containerColor = cs.surfaceContainerLowest.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                            )

                            // Top-right Reset camera button
                            IconButton(
                                onClick = {
                                    yawDeg = 32f
                                    pitchDeg = 32f
                                    zoom = 1.0f
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .testTag("reset_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset camera view",
                                    tint = cs.onSurfaceVariant
                                )
                            }

                            // Bottom-left compact target count badge
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = cs.surfaceContainerLowest.copy(alpha = 0.82f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "${uiState.trackedTargets.size} tracked • ${prefs.roomSize.label} room",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Control Chips: Skeleton Toggle, Edit Room, Room Size
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = prefs.showSkeleton,
                            onClick = { onToggleSkeleton(!prefs.showSkeleton) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AccessibilityNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Skeleton") },
                            modifier = Modifier.testTag("toggle_skeleton_chip")
                        )
                        FilterChip(
                            selected = uiState.isEditingRoom,
                            onClick = { onToggleEditMode(!uiState.isEditingRoom) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.EditLocationAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (uiState.isEditingRoom) "Done Editing" else "Edit Layout") },
                            modifier = Modifier.testTag("toggle_edit_room_chip")
                        )
                        RoomSize.entries.forEach { size ->
                            FilterChip(
                                selected = prefs.roomSize == size,
                                onClick = { onRoomSizeChange(size) },
                                label = { Text(size.label) },
                                modifier = Modifier.testTag("room_size_${size.name.lowercase()}")
                            )
                        }
                    }
                }

                // Landmark Placement Toolbar when Edit Layout is active
                item {
                    AnimatedVisibility(visible = uiState.isEditingRoom) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Place Room Objects",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    Row {
                                        TextButton(
                                            onClick = onUndoLandmark,
                                            enabled = prefs.roomLandmarks.isNotEmpty(),
                                            modifier = Modifier.testTag("undo_landmark_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Undo")
                                        }
                                        TextButton(
                                            onClick = onClearLandmarks,
                                            enabled = prefs.roomLandmarks.isNotEmpty(),
                                            modifier = Modifier.testTag("clear_landmarks_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Clear")
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LandmarkType.entries.forEach { type ->
                                        FilterChip(
                                            selected = uiState.selectedLandmarkType == type,
                                            onClick = { onSelectLandmarkType(type) },
                                            label = { Text(type.label, maxLines = 1) },
                                            modifier = Modifier.testTag("landmark_${type.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Tracking System Header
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
                                imageVector = Icons.Rounded.ViewInAr,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Movement Tracking System",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                        }
                        Text(
                            text = "${uiState.trackedTargets.size} active",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                if (uiState.trackedTargets.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = cs.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (uiState.baseline.isCalibrated) {
                                        "No active RF disturbance detected"
                                    } else {
                                        "Calibrate baseline to activate tracking"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "Your phone operator skeleton rotates live with the compass. When calibrated Wi-Fi attenuation (ΔdB) or motion variance (σ) spikes, a tracked RF disturbance skeleton appears on that bearing with a trajectory trail.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.trackedTargets, key = { it.id }) { target ->
                        TrackedTargetCard(entity = target)
                    }
                }

                // Honest physics note
                item {
                    HorizontalDivider(color = cs.outlineVariant)
                    Text(
                        text = "About the Tracking Skeleton: Consumer Android Wi-Fi radios measure RSSI attenuation, variance, and compass bearing—not raw CSI joint phase. The kinematic skeleton visualizes the estimated position and motion energy of detected RF disturbances.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun TrackedTargetCard(entity: TrackedSkeletonEntity) {
    val cs = MaterialTheme.colorScheme
    val accent = obstructionColor(entity.state)
    val container = obstructionContainerColor(entity.state)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tracked_target_${entity.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    StatusPill(
                        label = entity.id,
                        accentColor = accent,
                        containerColor = container
                    )
                    Text(
                        text = entity.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                }
                Text(
                    text = "${entity.confidencePercent}% conf",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TargetStat("Bearing", RfMath.formatAzimuth(entity.azimuthDeg))
                TargetStat("Est. Range", RfMath.formatDistance(entity.distanceMeters))
                TargetStat("Delta", RfMath.formatDelta(entity.deltaDbm))
                TargetStat("Motion", RfMath.formatSigma(entity.varianceSigma))
            }
        }
    }
}

@Composable
private fun TargetStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
