package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CORNIX_BT_SLOTS
import com.example.model.CORNIX_LAYER_COUNT
import com.example.ui.CornixUiState
import com.example.ui.theme.CornixColors
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun SettingsScreen(
    state: CornixUiState,
    onToggleLowBatteryNotify: (Boolean) -> Unit,
    onUpdateLowBatteryThreshold: (Int) -> Unit,
    onUpdateBtName: (Int, String) -> Unit,
    onUpdateLayerName: (Int, String) -> Unit,
    onCycleLayerColor: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = state.settings

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "SETTINGS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CornixColors.TextPrimary,
                )
                Text(
                    text = "レイヤー表示名・カラー・Bluetooth スロット愛称・通知設定（自動保存）",
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.Muted,
                )
            }
        }

        // Low Battery Alert Card
        item {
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_low_battery_alert),
                                style = MaterialTheme.typography.titleSmall,
                                color = CornixColors.TextPrimary,
                            )
                            Text(
                                text = "L / R いずれかが ${s.lowBatteryThreshold}% 以下でローカル通知",
                                style = MaterialTheme.typography.bodySmall,
                                color = CornixColors.Muted,
                            )
                        }
                        Switch(
                            checked = s.notifyLowBattery,
                            onCheckedChange = onToggleLowBatteryNotify,
                            modifier = Modifier.testTag("low_battery_notify_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF04131A),
                                checkedTrackColor = CornixColors.LeftCyan,
                            ),
                        )
                    }

                    Slider(
                        value = s.lowBatteryThreshold.toFloat(),
                        onValueChange = { onUpdateLowBatteryThreshold((it / 5f).toInt() * 5) },
                        valueRange = 5f..50f,
                        steps = 8,
                        enabled = s.notifyLowBattery,
                        colors = SliderDefaults.colors(
                            thumbColor = CornixColors.WarnAmber,
                            activeTrackColor = CornixColors.WarnAmber,
                            inactiveTrackColor = CornixColors.PillOff,
                        ),
                    )
                }
            }
        }

        // BT Slot Nicknames Card
        item {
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
                    Text(
                        text = stringResource(R.string.label_bt_slot_names),
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.TextPrimary,
                    )
                    for (i in 0 until CORNIX_BT_SLOTS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "BT$i",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = CornixColors.RightEmerald,
                                modifier = Modifier.width(34.dp),
                            )
                            OutlinedTextField(
                                value = s.btNames.getOrElse(i) { "" },
                                onValueChange = { onUpdateBtName(i, it) },
                                singleLine = true,
                                placeholder = { Text("接続先デバイス名") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bt_name_input_$i"),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CornixColors.LeftCyan,
                                    unfocusedBorderColor = CornixColors.CardBorder,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Layer Names & Colors Customization Card
        item {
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
                    Text(
                        text = stringResource(R.string.label_layer_customization),
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.TextPrimary,
                    )
                    for (i in 0 until CORNIX_LAYER_COUNT) {
                        val colorIdx = s.layerColors.getOrElse(i) { 0 }
                        val swatch = CornixColors.layerColor(colorIdx)
                        val colorName = CornixColors.LayerPaletteNames[colorIdx % CornixColors.LayerPaletteNames.size]
                        val colorDesc = stringResource(R.string.desc_layer_color)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "L$i",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = CornixColors.Muted,
                                modifier = Modifier.width(24.dp),
                            )

                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .width(48.dp)
                                    .clickable { onCycleLayerColor(i) }
                                    .padding(vertical = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(swatch)
                                    .semantics { contentDescription = "L$i $colorDesc ($colorName)" }
                                    .testTag("layer_color_button_$i"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = colorName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF070B12),
                                )
                            }

                            OutlinedTextField(
                                value = s.layerNames.getOrElse(i) { "" },
                                onValueChange = { onUpdateLayerName(i, it) },
                                singleLine = true,
                                placeholder = { Text("レイヤー $i の名前") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("layer_name_input_$i"),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = swatch,
                                    unfocusedBorderColor = CornixColors.CardBorder,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Cornix Hardware Reference Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CornixColors.Surface.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, CornixColors.CardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Cornix ハードウェア仕様",
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.LeftCyan,
                    )
                    Text(
                        text = "MCU: nRF52840 (Split BLE)  |  VID 0xE118 / PID 0x0001",
                        style = MaterialTheme.typography.labelSmall,
                        color = CornixColors.TextSecondary,
                    )
                    Text(
                        text = "Matrix: 8×7 (48 Keys + 2 Rotary Encoders)  |  10 Layers",
                        style = MaterialTheme.typography.labelSmall,
                        color = CornixColors.TextSecondary,
                    )
                    Text(
                        text = "HID Telemetry: 0xFF61:0x61  |  Vial: 0xFF60:0x61  |  BLE BAS: 0x180F",
                        style = MaterialTheme.typography.labelSmall,
                        color = CornixColors.Muted,
                    )
                }
            }
        }
    }
}
