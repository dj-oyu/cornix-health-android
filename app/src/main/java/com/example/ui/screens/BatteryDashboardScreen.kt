package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BleDeviceCandidate
import com.example.model.CORNIX_BT_SLOTS
import com.example.model.CORNIX_LAYER_COUNT
import com.example.protocol.CornixProtocol
import com.example.ui.CornixUiState
import com.example.ui.components.MiniLiquidHud
import com.example.ui.theme.CornixColors
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryDashboardScreen(
    state: CornixUiState,
    onRefresh: () -> Unit,
    onConnectUsb: () -> Unit,
    onOpenBleSheet: () -> Unit,
    onCloseBleSheet: () -> Unit,
    onStartBleScan: () -> Unit,
    onConnectBleDevice: (String) -> Unit,
    onDisconnectBle: () -> Unit,
    onSetOutputMode: (Int) -> Unit,
    onSwitchBtProfile: (Int) -> Unit,
    onSetCentralDelay: (Int) -> Unit,
    onSetLedBrightness: (Int) -> Unit,
    onSetChargeBrightness: (Int) -> Unit,
    onToggleLedFlag: (Int) -> Unit,
    onPreviewLed: (Int) -> Unit,
    onJumpToLayerInKeymap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = state.telemetry
    val activeLayer = t?.activeLayer
    val activeLayerColor = activeLayer
        ?.let { CornixColors.layerColor(state.settings.layerColors.getOrElse(it) { 0 }) }
        ?: CornixColors.Muted
    val activeLayerName = activeLayer?.let { state.settings.layerDisplayName(it) } ?: "--"

    val connModeLabel = when {
        t != null && t.connMode == 0 -> "USB 優先"
        t != null && t.connMode == 1 -> "BLE BT${t.activeBleProfile}"
        state.usbStatus.isAttached -> "USB 接続"
        state.bleStatus.isConnected -> "BLE 接続"
        else -> "未接続"
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("battery_dashboard_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CORNIX HEALTH",
                            style = MaterialTheme.typography.headlineSmall,
                            color = CornixColors.TextPrimary,
                        )
                        val subtitle = when {
                            t != null -> "カスタムFW proto v${t.protocolVersion} / リアルタイム Push (${state.lastCheckedAt})"
                            state.bleStatus.isConnected -> "BLE 接続中・左の残量のみ (${state.lastCheckedAt})"
                            state.usbStatus.isAttached -> "USB OTG 検出済み (${state.lastCheckedAt})"
                            else -> "USB OTG または BLE で Cornix に接続してください"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (t != null || state.bleStatus.isConnected) CornixColors.OkGreen else CornixColors.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.desc_refresh),
                            tint = CornixColors.LeftCyan,
                        )
                    }
                }
            }

            // Signature Hero HUD (dual inward liquid battery + 8-segment Nixie digit)
            item {
                MiniLiquidHud(
                    leftPct = state.effectiveLeftBatteryPct,
                    rightPct = state.effectiveRightBatteryPct,
                    activeLayer = activeLayer,
                    layerName = activeLayerName,
                    layerAccent = activeLayerColor,
                    connModeLabel = connModeLabel,
                    morseState = t?.morseState ?: 0,
                    morsePattern = t?.morsePattern ?: 1,
                    modifier = Modifier.testTag("mini_liquid_hud"),
                )
            }

            // Quick hardware connection bar (USB OTG & BLE)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenBleSheet,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ble_connect_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (state.bleStatus.isConnected) {
                                CornixColors.RightEmerald.copy(alpha = 0.18f)
                            } else {
                                CornixColors.SurfaceElevated
                            },
                            contentColor = if (state.bleStatus.isConnected) {
                                CornixColors.RightEmerald
                            } else {
                                CornixColors.TextPrimary
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = if (state.bleStatus.isConnected) {
                                Icons.Rounded.BluetoothConnected
                            } else {
                                Icons.Rounded.Bluetooth
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.bleStatus.isConnected) {
                                state.bleStatus.deviceName ?: "BLE 接続中"
                            } else {
                                stringResource(R.string.action_scan_ble)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FilledTonalButton(
                        onClick = onConnectUsb,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("usb_connect_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (state.usbStatus.isHealthConnected) {
                                CornixColors.UsbBlue.copy(alpha = 0.20f)
                            } else {
                                CornixColors.SurfaceElevated
                            },
                            contentColor = if (state.usbStatus.isHealthConnected) {
                                CornixColors.UsbBlue
                            } else {
                                CornixColors.TextPrimary
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Usb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                state.usbStatus.isHealthConnected -> "USB HID 接続中"
                                state.usbStatus.isAttached -> "USB 許可を要求"
                                else -> stringResource(R.string.action_connect_usb)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Dual Battery Telemetry Cards (Left / Right)
            item {
                val leftPct = state.effectiveLeftBatteryPct
                val rightPct = state.effectiveRightBatteryPct

                val leftLine1 = t?.leftBatMv?.let { String.format(Locale.US, "%.2f V", it / 1000f) }
                    ?: if (state.bleStatus.isConnected) "BLE Battery Service" else "電圧データ待ち"
                val leftLine2 = when {
                    t?.leftBatPct != null -> if (state.usbStatus.isHealthConnected) "リアルタイム (USB HID)" else "リアルタイム (BLE)"
                    state.bleStatus.isConnected && state.bleStatus.batteryPercent != null ->
                        "BLE 取得 (${state.bleStatus.batteryUpdatedAt ?: "--"})"
                    else -> "USB または BLE で接続"
                }

                val rightLine1 = when {
                    t?.rightBatMv != null -> String.format(Locale.US, "%.2f V", t.rightBatMv / 1000f)
                    t != null && t.splitConnected -> "受信待ち (最大30秒)"
                    t != null -> "右ハーフ未接続"
                    else -> "カスタムFW個別監視"
                }
                val rightLine2 = when {
                    t?.rightBatPct != null -> "リアルタイム (BLE Split)"
                    t?.splitConnected == true -> "L↔R 接続済み"
                    state.bleStatus.isConnected -> "BLE は health-0.14 以降で対応"
                    else -> "USB または BLE で接続"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BatteryHalfCard(
                        title = "バッテリー L（左）",
                        subtitleTag = "CENTRAL",
                        percent = leftPct,
                        line1 = leftLine1,
                        line2 = leftLine2,
                        isLeft = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("battery_left_card"),
                    )
                    BatteryHalfCard(
                        title = "バッテリー R（右）",
                        subtitleTag = "PERIPHERAL",
                        percent = rightPct,
                        line1 = rightLine1,
                        line2 = rightLine2,
                        isLeft = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("battery_right_card"),
                    )
                }
            }

            // Connection Status Badges + Active Layer Card (side-by-side on wide screens)
            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ConnectionOverviewCard(state = state, modifier = Modifier.weight(1f))
                        ActiveLayerCard(
                            state = state,
                            onLayerClick = onJumpToLayerInKeymap,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                item { ConnectionOverviewCard(state = state) }
                item {
                    ActiveLayerCard(
                        state = state,
                        onLayerClick = onJumpToLayerInKeymap,
                    )
                }
            }

            // Output Mode & Bluetooth Profile Switcher
            item {
                OutputAndBtProfileCard(
                    state = state,
                    onSetOutputMode = onSetOutputMode,
                    onSwitchBtProfile = onSwitchBtProfile,
                )
            }

            // LED & Left-Half De-skew Hardware Controls
            item {
                HardwareControlsCard(
                    state = state,
                    onSetCentralDelay = onSetCentralDelay,
                    onSetLedBrightness = onSetLedBrightness,
                    onSetChargeBrightness = onSetChargeBrightness,
                    onToggleLedFlag = onToggleLedFlag,
                    onPreviewLed = onPreviewLed,
                )
            }

            // Diagnostics & Uptime footer
            item {
                DiagnosticsFooter(state = state)
            }
        }
    }

    // BLE Device Picker Bottom Sheet
    if (state.showBleSheet) {
        ModalBottomSheet(
            onDismissRequest = onCloseBleSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = CornixColors.Surface,
            contentColor = CornixColors.TextPrimary,
        ) {
            BleDevicePickerSheet(
                state = state,
                onStartScan = onStartBleScan,
                onConnect = onConnectBleDevice,
                onDisconnect = onDisconnectBle,
                onClose = onCloseBleSheet,
            )
        }
    }
}

@Composable
private fun BatteryHalfCard(
    title: String,
    subtitleTag: String,
    percent: Int?,
    line1: String,
    line2: String,
    isLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = CornixColors.batteryTone(percent, isLeft)
    val animatedProgress by animateFloatAsState(
        targetValue = (percent?.coerceIn(0, 100) ?: 0) / 100f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 300f),
        label = "batBar",
    )
    val icon: ImageVector = when {
        percent == null -> Icons.Rounded.BatteryChargingFull
        percent < 20 -> Icons.Rounded.BatteryAlert
        else -> Icons.Rounded.BatteryFull
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CornixColors.Surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (percent != null) accent.copy(alpha = 0.45f) else CornixColors.CardBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CornixColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = percent?.let { "$it%" } ?: "--%",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    color = accent,
                )
                Text(
                    text = subtitleTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = CornixColors.Muted,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = CornixColors.PillOff,
            )

            Text(
                text = line1,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = CornixColors.TextPrimary.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = line2,
                style = MaterialTheme.typography.bodySmall,
                color = CornixColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConnectionOverviewCard(
    state: CornixUiState,
    modifier: Modifier = Modifier,
) {
    val t = state.telemetry
    val usbActive = t?.connMode == 0 || (t == null && state.usbStatus.isAttached && !state.bleStatus.isConnected)
    val bleActive = t?.connMode == 1 || (t == null && state.bleStatus.isConnected)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StatusPillCard(
            label = "USB OTG",
            value = when {
                state.usbStatus.isHealthConnected -> "接続中"
                state.usbStatus.isAttached -> "認識済み"
                else -> "未接続"
            },
            sub = when {
                t != null && t.connMode == 0 -> "● 現在の出力先"
                t != null -> "給電 / テレメトリ中"
                state.usbStatus.isAttached -> "VID_E118 / PID_0001"
                else -> "ケーブル未検出"
            },
            accent = if (state.usbStatus.isAttached) CornixColors.UsbBlue else CornixColors.Muted,
            glow = usbActive,
            modifier = Modifier.weight(1f),
        )

        val splitText = when {
            t?.splitConnected == true -> "L↔R 接続中"
            t != null -> "L↔R 切断"
            state.bleStatus.isConnected -> "左の残量のみ（FW 0.14 未満）"
            else -> "Battery Service"
        }
        StatusPillCard(
            label = "BLE / SPLIT",
            value = when {
                t?.bleHostConnected == true -> "BLE 接続中"
                state.bleStatus.isConnected -> "接続中"
                state.bleStatus.isConnecting -> "接続中..."
                state.bleStatus.isWaitingForDevice -> "接続待ち"
                t?.connMode == 1 -> "アドバタイズ中"
                else -> "未接続"
            },
            sub = if (bleActive) "● $splitText" else splitText,
            accent = when {
                state.bleStatus.isConnected || t?.bleHostConnected == true -> CornixColors.OkGreen
                t?.connMode == 1 -> CornixColors.WarnAmber
                else -> CornixColors.Muted
            },
            glow = bleActive,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusPillCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    glow: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface,
        border = BorderStroke(
            width = if (glow) 1.5.dp else 1.dp,
            color = if (glow) accent.copy(alpha = 0.8f) else CornixColors.CardBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = CornixColors.Muted,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = CornixColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActiveLayerCard(
    state: CornixUiState,
    onLayerClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = state.telemetry
    val activeLayer = t?.activeLayer
    val activeColor = activeLayer
        ?.let { CornixColors.layerColor(state.settings.layerColors.getOrElse(it) { 0 }) }
        ?: CornixColors.Muted

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_active_layer),
                    style = MaterialTheme.typography.titleSmall,
                    color = CornixColors.TextSecondary,
                )
                Text(
                    text = activeLayer?.let { state.settings.layerDisplayName(it) } ?: "未接続 (--)",
                    style = MaterialTheme.typography.titleMedium,
                    color = activeColor,
                )
            }

            // 10 clickable layer pills (tapping jumps directly to that layer in the Keymap tab!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (i in 0 until CORNIX_LAYER_COUNT) {
                    val isActive = activeLayer == i
                    val isHeld = t != null && ((t.layerMask and (1 shl i)) != 0)
                    val isDefault = t?.defaultLayer == i
                    val col = CornixColors.layerColor(state.settings.layerColors.getOrElse(i) { 0 })
                    val bg = when {
                        isActive -> col
                        isHeld -> CornixColors.PillHeld
                        else -> CornixColors.PillOff
                    }
                    val fg = when {
                        isActive -> Color(0xFF0A0D14)
                        isHeld -> Color.White
                        else -> CornixColors.Muted
                    }
                    val borderCol = when {
                        isDefault -> CornixColors.OkGreen
                        isActive -> col
                        else -> CornixColors.CardBorder
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { onLayerClick(i) }
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(bg)
                            .border(if (isDefault) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$i",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = fg,
                        )
                    }
                }
            }

            // Live Morse / Tap-Dance indicator row
            val morseLabel = if (t != null && t.morseState != 0) {
                val tdName = if (t.morseIndex == 0xFF) "TapHold" else "TD(${t.morseIndex})"
                val stText = when (t.morseState) {
                    1 -> "判定中"
                    2 -> "ホールド"
                    3 -> "連打待ち"
                    4 -> "保持中"
                    else -> ""
                }
                val pat = CornixProtocol.formatMorseSymbols(t.morsePattern)
                "$tdName  $pat  $stText"
            } else {
                "TD / Morse  ―  （レイヤー番号タップでキーマップ表示）"
            }
            Text(
                text = morseLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (t != null && t.morseState != 0) CornixColors.NixieWarm else CornixColors.Muted,
            )
        }
    }
}

@Composable
private fun OutputAndBtProfileCard(
    state: CornixUiState,
    onSetOutputMode: (Int) -> Unit,
    onSwitchBtProfile: (Int) -> Unit,
) {
    val t = state.telemetry
    val canSwitch = state.canSendHardwareCommands
    val currentMode = t?.connMode
    val currentBt = t?.activeBleProfile

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_output_switcher),
                    style = MaterialTheme.typography.titleSmall,
                    color = CornixColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactModeChip(
                        label = "USB 優先",
                        active = currentMode == 0,
                        enabled = canSwitch,
                        accent = CornixColors.UsbBlue,
                        onClick = { onSetOutputMode(0) },
                        testTag = "mode_usb_button",
                    )
                    CompactModeChip(
                        label = "BLE 優先",
                        active = currentMode == 1,
                        enabled = canSwitch,
                        accent = CornixColors.OkGreen,
                        onClick = { onSetOutputMode(1) },
                        testTag = "mode_ble_button",
                    )
                }
            }

            for (i in 0 until CORNIX_BT_SLOTS) {
                val isSelected = currentBt == i
                val isBtActive = isSelected && currentMode == 1
                val isBtSaved = isSelected && currentMode == 0
                val accent = when {
                    isBtActive -> CornixColors.OkGreen
                    isBtSaved -> CornixColors.UsbBlue
                    else -> CornixColors.Muted
                }
                val bg = when {
                    isBtActive -> CornixColors.OkGreen.copy(alpha = 0.14f)
                    isBtSaved -> CornixColors.UsbBlue.copy(alpha = 0.08f)
                    else -> CornixColors.PillOff
                }
                val border = when {
                    isBtActive -> CornixColors.OkGreen
                    isBtSaved -> CornixColors.UsbBlue.copy(alpha = 0.5f)
                    else -> CornixColors.CardBorder
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .border(1.dp, border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Text(
                            text = "BT$i",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = accent,
                        )
                        Text(
                            text = state.settings.btNames.getOrElse(i) { "Slot $i" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CornixColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompactModeChip(
                        label = when {
                            isBtActive -> "選択中"
                            isBtSaved -> "BLEへ"
                            else -> "切替"
                        },
                        active = isBtActive,
                        enabled = canSwitch,
                        accent = CornixColors.OkGreen,
                        onClick = { onSwitchBtProfile(i) },
                        testTag = "bt_slot_${i}_button",
                    )
                }
            }
        }
    }
}

/** Charging lamp brightness of the keyboard after power-on */
private const val DEFAULT_CHARGE_BRIGHTNESS = 50

@Composable
private fun LedBrightnessSlider(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value.toFloat(),
        onValueChange = { raw ->
            val next = (raw / 5f).roundToInt() * 5
            if (next != value) onChange(next)
        },
        modifier = modifier,
        valueRange = 0f..100f,
        steps = 19,
        colors = SliderDefaults.colors(
            thumbColor = CornixColors.LeftCyan,
            activeTrackColor = CornixColors.LeftCyan,
            inactiveTrackColor = CornixColors.PillOff,
        ),
    )
}

@Composable
private fun HardwareControlsCard(
    state: CornixUiState,
    onSetCentralDelay: (Int) -> Unit,
    onSetLedBrightness: (Int) -> Unit,
    onSetChargeBrightness: (Int) -> Unit,
    onToggleLedFlag: (Int) -> Unit,
    onPreviewLed: (Int) -> Unit,
) {
    val canControl = state.canSendHardwareCommands
    val ledBrightness = state.settings.ledBrightness
    val chargeBrightness = state.settings.chargeBrightness ?: DEFAULT_CHARGE_BRIGHTNESS
    val ledFlags = state.settings.ledFlags
    val currentDelay = state.telemetry?.centralDelayMs ?: state.settings.centralDelayMs

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = CornixColors.NixieWarm,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.label_led_settings),
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.TextSecondary,
                    )
                }
                Text(
                    text = "光量 $ledBrightness%",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = if (ledBrightness > 0) CornixColors.UsbBlue else CornixColors.Muted,
                )
            }

            LedBrightnessSlider(value = ledBrightness, onChange = onSetLedBrightness)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactModeChip(
                    label = "BT切替",
                    active = (ledFlags and CornixProtocol.LED_FLAG_BT) != 0,
                    enabled = true,
                    accent = CornixColors.OkGreen,
                    onClick = { onToggleLedFlag(CornixProtocol.LED_FLAG_BT) },
                )
                CompactModeChip(
                    label = "USB",
                    active = (ledFlags and CornixProtocol.LED_FLAG_USB) != 0,
                    enabled = true,
                    accent = CornixColors.UsbBlue,
                    onClick = { onToggleLedFlag(CornixProtocol.LED_FLAG_USB) },
                )
                CompactModeChip(
                    label = "修飾",
                    active = (ledFlags and CornixProtocol.LED_FLAG_MOD) != 0,
                    enabled = true,
                    accent = CornixColors.NixieWarm,
                    onClick = { onToggleLedFlag(CornixProtocol.LED_FLAG_MOD) },
                )
                Spacer(Modifier.weight(1f))
                CompactModeChip(
                    label = "試灯",
                    active = false,
                    enabled = canControl,
                    accent = CornixColors.LeftCyan,
                    onClick = { onPreviewLed(2) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_charge_lamp),
                    style = MaterialTheme.typography.titleSmall,
                    color = CornixColors.TextSecondary,
                )
                Text(
                    text = "光量 $chargeBrightness%",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = if (chargeBrightness > 0) CornixColors.UsbBlue else CornixColors.Muted,
                )
            }

            LedBrightnessSlider(
                value = chargeBrightness,
                onChange = onSetChargeBrightness,
                modifier = Modifier.testTag("charge_brightness_slider"),
            )

            HorizontalDivider(color = CornixColors.CardBorder)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = CornixColors.LeftCyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.label_deskew_delay),
                    style = MaterialTheme.typography.titleSmall,
                    color = CornixColors.TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0, 3, 5, 7, 10).forEach { ms ->
                    CompactModeChip(
                        label = "${ms}ms",
                        active = currentDelay == ms,
                        enabled = true,
                        accent = CornixColors.LeftCyan,
                        onClick = { onSetCentralDelay(ms) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsFooter(state: CornixUiState) {
    val t = state.telemetry
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, CornixColors.CardBorder.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (t != null) {
                val mins = t.uptimeSecs / 60
                val secs = t.uptimeSecs % 60
                Text(
                    text = "稼働時間: ${mins}分 %02d秒  |  VID 0xE118 / PID 0x0001".format(secs),
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.TextSecondary,
                )
            } else if (state.bleStatus.deviceAddress != null) {
                Text(
                    text = "BLE: ${state.bleStatus.deviceName ?: "Cornix"} (${state.bleStatus.deviceAddress})",
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.TextSecondary,
                )
            } else {
                Text(
                    text = "Cornix (RMK / nRF52840) — USB OTG と BLE (health-0.14 以降) で左右の残量とレイヤーを監視",
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.Muted,
                )
            }

            state.usbStatus.error?.let {
                Text(text = "USB: $it", style = MaterialTheme.typography.bodySmall, color = CornixColors.ErrCrimson)
            }
            state.bleStatus.error?.let {
                Text(text = "BLE: $it", style = MaterialTheme.typography.bodySmall, color = CornixColors.ErrCrimson)
            }
        }
    }
}

@Composable
private fun CompactModeChip(
    label: String,
    active: Boolean,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val bg = when {
        active -> accent
        enabled -> CornixColors.SurfaceElevated
        else -> CornixColors.PillOff
    }
    val fg = when {
        active -> Color(0xFF070B12)
        enabled -> CornixColors.TextPrimary
        else -> CornixColors.Muted
    }
    val borderColor = if (active) accent else CornixColors.CardBorder

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .height(48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun BleDevicePickerSheet(
    state: CornixUiState,
    onStartScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.BluetoothSearching,
                    contentDescription = null,
                    tint = CornixColors.RightEmerald,
                )
                Text(
                    text = "BLE キーボード接続",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.desc_close_inspector),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onStartScan,
                enabled = !state.bleStatus.isScanning,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("ble_rescan_button"),
            ) {
                if (state.bleStatus.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF04131A),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("スキャン中...")
                } else {
                    Text("周辺を再スキャン")
                }
            }
            if (state.bleStatus.isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.action_disconnect))
                }
            }
        }

        if (state.bleStatus.discoveredDevices.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CornixColors.PillOff,
                border = BorderStroke(1.dp, CornixColors.CardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Cornix が見つかりません",
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.TextPrimary,
                    )
                    Text(
                        text = "キーボードの電源をオンにし、Android の Bluetooth 設定でペアリングするかアドバタイズ状態にして再スキャンしてください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = CornixColors.Muted,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.bleStatus.discoveredDevices, key = { it.address }) { dev ->
                    BleDeviceRow(
                        device = dev,
                        isCurrent = state.bleStatus.deviceAddress == dev.address && state.bleStatus.isConnected,
                        onClick = { onConnect(dev.address) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BleDeviceRow(
    device: BleDeviceCandidate,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val isCornix = device.name.contains("cornix", ignoreCase = true)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) CornixColors.RightEmerald.copy(alpha = 0.14f) else CornixColors.SurfaceElevated,
        border = BorderStroke(
            1.dp,
            when {
                isCurrent -> CornixColors.RightEmerald
                isCornix -> CornixColors.LeftCyan.copy(alpha = 0.6f)
                else -> CornixColors.CardBorder
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isCornix) CornixColors.LeftCyan else CornixColors.TextPrimary,
                )
                Text(
                    text = buildString {
                        append(device.address)
                        if (device.isBonded) append("  •  ペアリング済")
                        device.rssi?.let { append("  •  ${it}dBm") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CornixColors.Muted,
                )
            }
            Text(
                text = if (isCurrent) "接続中" else "接続",
                style = MaterialTheme.typography.labelLarge,
                color = if (isCurrent) CornixColors.RightEmerald else CornixColors.LeftCyan,
            )
        }
    }
}
