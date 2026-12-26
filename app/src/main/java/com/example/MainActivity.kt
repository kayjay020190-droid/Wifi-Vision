package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppTab
import com.example.data.ObstructionState
import com.example.ui.WaveSightViewModel
import com.example.ui.components.StatusPill
import com.example.ui.screens.NetworksScreen
import com.example.ui.screens.PhysicsGuideSheet
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.RoomScreen
import com.example.ui.screens.SignalScreen
import com.example.ui.theme.LocalRfColors
import com.example.ui.theme.WaveSightTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: WaveSightViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            WaveSightTheme(darkTheme = uiState.preferences.isDarkTheme) {
                WaveSightApp(
                    viewModel = viewModel,
                    uiState = uiState
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaveSightApp(
    viewModel: WaveSightViewModel,
    uiState: com.example.data.WaveSightUiState
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val cs = MaterialTheme.colorScheme
    val rf = LocalRfColors.current

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onPermissionsResult()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startSensing()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopSensing()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopSensing()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.feedbackMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.hapticPulse.collect { state ->
            val feedbackType = if (state == ObstructionState.OBSTRUCTION) {
                HapticFeedbackType.LongPress
            } else {
                HapticFeedbackType.TextHandleMove
            }
            haptics.performHapticFeedback(feedbackType)
        }
    }

    if (uiState.currentTab != AppTab.RADAR) {
        BackHandler { viewModel.selectTab(AppTab.RADAR) }
    }

    val openWifiSettings = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
        }
        Unit
    }
    val openLocationSettings = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
        Unit
    }
    val requestPermissions = {
        permissionLauncher.launch(requiredPermissions)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = cs.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = cs.background,
                        titleContentColor = cs.onBackground
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        val liveLabel = when {
                            !uiState.capabilities.hasPermissions -> "LOCKED"
                            uiState.connectedLink.isConnected -> "LIVE • ${uiState.connectedLink.band.label}"
                            uiState.capabilities.wifiEnabled -> "NO LINK"
                            else -> "WIFI OFF"
                        }
                        val liveColor = when {
                            uiState.connectedLink.isConnected && uiState.capabilities.hasPermissions -> rf.nominal
                            !uiState.capabilities.wifiEnabled -> cs.error
                            else -> cs.onSurfaceVariant
                        }
                        val liveContainer = when {
                            uiState.connectedLink.isConnected && uiState.capabilities.hasPermissions -> rf.nominalContainer
                            !uiState.capabilities.wifiEnabled -> cs.errorContainer
                            else -> cs.surfaceContainerHigh
                        }
                        StatusPill(
                            label = liveLabel,
                            accentColor = liveColor,
                            containerColor = liveContainer
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = { viewModel.setShowGuideSheet(true) },
                            modifier = Modifier.testTag("physics_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.cd_physics_guide),
                                tint = cs.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = cs.surfaceContainerLow,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = cs.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.currentTab) {
                        AppTab.RADAR -> RadarScreen(
                            uiState = uiState,
                            onRequestPermissions = requestPermissions,
                            onOpenWifiSettings = openWifiSettings,
                            onOpenLocationSettings = openLocationSettings,
                            onCalibrateClick = viewModel::startBaselineCalibration,
                            onScanClick = { viewModel.triggerWifiScan(silentIfThrottled = false) },
                            onClearMapClick = viewModel::clearPolarMap
                        )
                        AppTab.ROOM -> RoomScreen(
                            uiState = uiState,
                            onRequestPermissions = requestPermissions,
                            onViewModeChange = viewModel::setRoomViewMode,
                            onRoomSizeChange = viewModel::setRoomSize,
                            onToggleSkeleton = viewModel::setShowSkeleton,
                            onToggleEditMode = viewModel::setEditingRoom,
                            onSelectLandmarkType = viewModel::setSelectedLandmarkType,
                            onFloorTap = viewModel::addOrRemoveLandmarkAt,
                            onUndoLandmark = viewModel::undoLastLandmark,
                            onClearLandmarks = viewModel::clearLandmarks
                        )
                        AppTab.SIGNAL -> SignalScreen(
                            uiState = uiState,
                            onRequestPermissions = requestPermissions,
                            onSelectSensitivity = viewModel::setSensitivityPreset,
                            onToggleHaptics = viewModel::setHapticsEnabled
                        )
                        AppTab.NETWORKS -> NetworksScreen(
                            uiState = uiState,
                            onRequestPermissions = requestPermissions,
                            onFilterChange = viewModel::setNetworkFilter,
                            onSortChange = viewModel::setNetworkSort,
                            onScanClick = { viewModel.triggerWifiScan(silentIfThrottled = false) },
                            onSelectNetwork = viewModel::selectNetwork,
                            onPinBearing = viewModel::mapSelectedNetworkToCurrentHeading,
                            onRunRtt = viewModel::runRttRanging
                        )
                    }
                }
            }
        }
    }

    if (uiState.showGuideSheet) {
        PhysicsGuideSheet(
            uiState = uiState,
            onDismiss = { viewModel.setShowGuideSheet(false) },
            onToggleTheme = viewModel::setDarkTheme
        )
    }

    if (uiState.showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowPermissionRationale(false) },
            title = { Text("Wi-Fi Sensing Permission") },
            text = { Text(stringResource(R.string.permission_note)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setShowPermissionRationale(false)
                        requestPermissions()
                    }
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setShowPermissionRationale(false) }) {
                    Text("Not now")
                }
            }
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.RADAR -> if (selected) Icons.Rounded.Radar else Icons.Outlined.Radar
    AppTab.ROOM -> if (selected) Icons.Rounded.ViewInAr else Icons.Outlined.ViewInAr
    AppTab.SIGNAL -> if (selected) Icons.Rounded.ShowChart else Icons.Outlined.ShowChart
    AppTab.NETWORKS -> if (selected) Icons.Rounded.WifiFind else Icons.Outlined.WifiFind
}
