package com.example

import android.Manifest
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.CornixViewModel
import com.example.ui.screens.BatteryDashboardScreen
import com.example.ui.screens.KeymapScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CornixColors
import com.example.ui.theme.CornixMonitorTheme

private enum class AppTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    BATTERY(R.string.nav_battery, Icons.Rounded.BatteryChargingFull, Icons.Outlined.BatteryStd, "nav_tab_battery"),
    KEYMAP(R.string.nav_keymap, Icons.Rounded.Keyboard, Icons.Outlined.Keyboard, "nav_tab_keymap"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
}

class MainActivity : ComponentActivity() {

    private val viewModel: CornixViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        handleUsbIntent(intent)

        setContent {
            CornixMonitorTheme {
                CornixAppShell(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbIntent(intent)
    }

    private fun handleUsbIntent(intent: Intent?) {
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.connectUsb()
        }
    }
}

@Composable
private fun CornixAppShell(viewModel: CornixViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(AppTab.BATTERY) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Return to primary Battery tab on back press from secondary tabs
    BackHandler(enabled = currentTab != AppTab.BATTERY) {
        currentTab = AppTab.BATTERY
    }

    // Attach to the paired keyboard whenever the app comes to the foreground (Bluetooth may have been off)
    LifecycleStartEffect(viewModel) {
        viewModel.connectBondedBle()
        onStopOrDispose { }
    }

    // Ask for BLE permission on launch: without it a paired keyboard shows nothing
    val startupBlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.connectBondedBle()
    }
    var askedBlePermission by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!askedBlePermission && !viewModel.hasBlePermissions()) {
            askedBlePermission = true
            startupBlePermissionLauncher.launch(viewModel.requiredBlePermissions())
        }
    }

    // BLE runtime permission launcher
    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (results.values.all { it }) {
            viewModel.openBleSheet()
        } else {
            viewModel.openBleSheet()
        }
    }

    // Notification runtime permission launcher (Android 13+)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.toggleLowBatteryNotify(true)
    }

    // Zero-permission SAF picker for Vial `.vil` / `.json` files
    val vilPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importVilFile(uri)
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val msg = uiState.statusNotice
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissNotice()
        }
    }

    fun requestBleAndOpen() {
        if (viewModel.hasBlePermissions()) {
            viewModel.openBleSheet()
        } else {
            blePermissionLauncher.launch(viewModel.requiredBlePermissions())
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = CornixColors.Surface,
                    contentColor = CornixColors.TextPrimary,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.titleRes),
                                )
                            },
                            label = { Text(stringResource(tab.titleRes)) },
                            modifier = Modifier.testTag(tab.tag),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color(0xFF04131A),
                                selectedTextColor = CornixColors.LeftCyan,
                                indicatorColor = CornixColors.LeftCyan,
                                unselectedIconColor = CornixColors.Muted,
                                unselectedTextColor = CornixColors.Muted,
                            ),
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = CornixColors.Background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                ) { innerPadding ->
                    TabContent(
                        currentTab = currentTab,
                        state = uiState,
                        viewModel = viewModel,
                        onOpenBle = ::requestBleAndOpen,
                        onImportVil = { vilPickerLauncher.launch(arrayOf("*/*")) },
                        onJumpToKeymapLayer = { layer ->
                            viewModel.selectLayer(layer)
                            currentTab = AppTab.KEYMAP
                        },
                        onRequestNotifToggle = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.toggleLowBatteryNotify(enabled)
                            }
                        },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = CornixColors.Background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = CornixColors.Surface,
                        contentColor = CornixColors.TextPrimary,
                        tonalElevation = 0.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.tag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color(0xFF04131A),
                                    selectedTextColor = CornixColors.LeftCyan,
                                    indicatorColor = CornixColors.LeftCyan,
                                    unselectedIconColor = CornixColors.Muted,
                                    unselectedTextColor = CornixColors.Muted,
                                ),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                TabContent(
                    currentTab = currentTab,
                    state = uiState,
                    viewModel = viewModel,
                    onOpenBle = ::requestBleAndOpen,
                    onImportVil = { vilPickerLauncher.launch(arrayOf("*/*")) },
                    onJumpToKeymapLayer = { layer ->
                        viewModel.selectLayer(layer)
                        currentTab = AppTab.KEYMAP
                    },
                    onRequestNotifToggle = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.toggleLowBatteryNotify(enabled)
                        }
                    },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun TabContent(
    currentTab: AppTab,
    state: com.example.ui.CornixUiState,
    viewModel: CornixViewModel,
    onOpenBle: () -> Unit,
    onImportVil: () -> Unit,
    onJumpToKeymapLayer: (Int) -> Unit,
    onRequestNotifToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (currentTab) {
        AppTab.BATTERY -> BatteryDashboardScreen(
            state = state,
            onRefresh = viewModel::refreshAll,
            onConnectUsb = viewModel::connectUsb,
            onOpenBleSheet = onOpenBle,
            onCloseBleSheet = viewModel::closeBleSheet,
            onStartBleScan = viewModel::startBleScan,
            onConnectBleDevice = viewModel::connectBleDevice,
            onDisconnectBle = viewModel::disconnectBle,
            onSetOutputMode = viewModel::setOutputMode,
            onSwitchBtProfile = viewModel::switchBtProfile,
            onSetCentralDelay = viewModel::setCentralDelayMs,
            onSetLedBrightness = viewModel::setLedBrightness,
            onSetChargeBrightness = viewModel::setChargeBrightness,
            onToggleLedFlag = viewModel::toggleLedFlag,
            onPreviewLed = viewModel::previewLed,
            onJumpToLayerInKeymap = onJumpToKeymapLayer,
            modifier = modifier,
        )
        AppTab.KEYMAP -> KeymapScreen(
            state = state,
            onSelectLayer = viewModel::selectLayer,
            onToggleFollowActiveLayer = viewModel::toggleFollowActiveLayer,
            onReadLiveKeymap = viewModel::readLiveKeymap,
            onImportVilClick = onImportVil,
            onResetKeymap = viewModel::resetKeymapToDefault,
            modifier = modifier,
        )
        AppTab.SETTINGS -> SettingsScreen(
            state = state,
            onToggleLowBatteryNotify = onRequestNotifToggle,
            onUpdateLowBatteryThreshold = viewModel::updateLowBatteryThreshold,
            onUpdateBtName = viewModel::updateBtSlotName,
            onUpdateLayerName = viewModel::updateLayerName,
            onCycleLayerColor = viewModel::cycleLayerColor,
            modifier = modifier,
        )
    }
}
