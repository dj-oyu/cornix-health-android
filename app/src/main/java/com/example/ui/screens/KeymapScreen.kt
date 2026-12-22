package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CORNIX_LAYER_COUNT
import com.example.model.ComboEntry
import com.example.model.CornixKeycapGeometry
import com.example.model.EncoderMapping
import com.example.model.TapDanceEntry
import com.example.protocol.KeycodeDecoder
import com.example.ui.CornixUiState
import com.example.ui.components.CornixKeyboardView
import com.example.ui.components.SplitViewMode
import com.example.ui.theme.CornixColors
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun KeymapScreen(
    state: CornixUiState,
    onSelectLayer: (Int) -> Unit,
    onToggleFollowActiveLayer: () -> Unit,
    onReadLiveKeymap: () -> Unit,
    onImportVilClick: () -> Unit,
    onResetKeymap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewMode by remember { mutableStateOf(SplitViewMode.BOTH) }
    var selectedGeo by remember { mutableStateOf<CornixKeycapGeometry?>(null) }

    val layer = state.selectedLayer
    val layerColor = CornixColors.layerColor(state.settings.layerColors.getOrElse(layer) { 0 })
    val activeHardwareLayer = state.telemetry?.activeLayer

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("keymap_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + source info
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CORNIX KEYMAP",
                        style = MaterialTheme.typography.headlineSmall,
                        color = CornixColors.TextPrimary,
                    )
                    Text(
                        text = state.keymap.sourceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = CornixColors.LeftCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Follow active hardware layer toggle pill
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onToggleFollowActiveLayer)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (state.followActiveLayer) {
                                CornixColors.OkGreen.copy(alpha = 0.16f)
                            } else {
                                CornixColors.SurfaceElevated
                            },
                        )
                        .border(
                            1.dp,
                            if (state.followActiveLayer) CornixColors.OkGreen else CornixColors.CardBorder,
                            RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 10.dp)
                        .testTag("follow_layer_toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = if (state.followActiveLayer) CornixColors.OkGreen else CornixColors.Muted,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (state.followActiveLayer) "実機連動 ON" else "実機連動 OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.followActiveLayer) CornixColors.OkGreen else CornixColors.Muted,
                        )
                    }
                }
            }
        }

        // Action row: Read live Vial / Import .vil / Reset
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onReadLiveKeymap,
                    enabled = !state.isLoadingKeymap,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("read_vial_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (state.canReadLiveKeymap) {
                            CornixColors.LeftCyan.copy(alpha = 0.20f)
                        } else {
                            CornixColors.SurfaceElevated
                        },
                        contentColor = if (state.canReadLiveKeymap) CornixColors.LeftCyan else CornixColors.TextPrimary,
                    ),
                ) {
                    if (state.isLoadingKeymap) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_read_vial), maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onImportVilClick,
                    enabled = !state.isLoadingKeymap,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_vil_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CornixColors.SurfaceElevated,
                        contentColor = CornixColors.TextPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_import_vil), maxLines = 1)
                }

                IconButton(
                    onClick = onResetKeymap,
                    modifier = Modifier
                        .testTag("reset_keymap_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.action_reset_keymap),
                        tint = CornixColors.Muted,
                    )
                }
            }
        }

        // Layer selector strip (L0..L9)
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("layer_selector_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(CORNIX_LAYER_COUNT) { idx ->
                    val isSelected = idx == layer
                    val isHardwareActive = idx == activeHardwareLayer
                    val accent = CornixColors.layerColor(state.settings.layerColors.getOrElse(idx) { 0 })
                    val shortName = state.settings.layerShortName(idx)

                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onSelectLayer(idx) }
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) accent else CornixColors.Surface)
                            .border(
                                width = if (isSelected || isHardwareActive) 1.5.dp else 1.dp,
                                color = if (isSelected || isHardwareActive) accent else CornixColors.CardBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 12.dp)
                            .testTag("layer_tab_$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isHardwareActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color(0xFF070B12) else accent),
                                )
                            }
                            Text(
                                text = "L$idx",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (isSelected) Color(0xFF070B12) else accent,
                            )
                            if (shortName != "L$idx") {
                                Text(
                                    text = shortName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) Color(0xFF070B12) else CornixColors.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Split view mode selector (Both / Left / Right) for effortless portrait zoom
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.settings.layerDisplayName(layer),
                    style = MaterialTheme.typography.titleMedium,
                    color = layerColor,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SplitViewMode.entries.forEach { mode ->
                        val active = viewMode == mode
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { viewMode = mode }
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) layerColor.copy(alpha = 0.22f) else CornixColors.Surface)
                                .border(
                                    1.dp,
                                    if (active) layerColor else CornixColors.CardBorder,
                                    RoundedCornerShape(9.dp),
                                )
                                .padding(horizontal = 10.dp)
                                .testTag("split_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) layerColor else CornixColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Interactive Physical Split Cornix Keyboard Board
        item {
            CornixKeyboardView(
                keymap = state.keymap,
                layer = layer,
                viewMode = viewMode,
                layerAccent = layerColor,
                selectedKeyId = selectedGeo?.id,
                onKeyClick = { clicked ->
                    selectedGeo = if (selectedGeo?.id == clicked.id) null else clicked
                },
            )
        }

        // Selected Key Detail Inspector Card
        item {
            AnimatedVisibility(visible = selectedGeo != null) {
                selectedGeo?.let { geo ->
                    KeyDetailInspectorCard(
                        geo = geo,
                        layer = layer,
                        state = state,
                        layerAccent = layerColor,
                        onJumpToLayer = onSelectLayer,
                        onClose = { selectedGeo = null },
                    )
                }
            }
        }

        // Rotary Encoders (Left & Right)
        item {
            val leftEnc = state.keymap.encoderAt(layer, 0)
            val rightEnc = state.keymap.encoderAt(layer, 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EncoderCard(
                    title = stringResource(R.string.label_encoder_left),
                    mapping = leftEnc,
                    accent = CornixColors.LeftCyan,
                    modifier = Modifier.weight(1f),
                )
                EncoderCard(
                    title = stringResource(R.string.label_encoder_right),
                    mapping = rightEnc,
                    accent = CornixColors.RightEmerald,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Tap Dance table (if present in loaded keymap)
        if (state.keymap.tapDances.isNotEmpty()) {
            item {
                TapDanceSummaryCard(entries = state.keymap.tapDances)
            }
        }

        // Combos table (if present in loaded keymap)
        if (state.keymap.combos.isNotEmpty()) {
            item {
                ComboSummaryCard(entries = state.keymap.combos)
            }
        }

        // Legend card
        item {
            KeyCategoryLegend()
        }
    }
}

@Composable
private fun KeyDetailInspectorCard(
    geo: CornixKeycapGeometry,
    layer: Int,
    state: CornixUiState,
    layerAccent: Color,
    onJumpToLayer: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val rawCode = state.keymap.keycodeAt(layer, geo.row, geo.col)
    val decoded = remember(rawCode) { KeycodeDecoder.decode(rawCode) }
    val baseResolved = if (rawCode == 0x0001 && layer > 0) {
        KeycodeDecoder.decode(state.keymap.keycodeAt(0, geo.row, geo.col))
    } else {
        null
    }

    // Extract target layer if this key switches/activates a layer
    val targetLayer: Int? = when (rawCode and 0xFFFF) {
        in 0x4000..0x4FFF -> (rawCode ushr 8) and 0x0F
        in 0x5200..0x529F -> rawCode and 0x0F
        else -> null
    }

    // Find matching TapDance definition if TD(n)
    val tdEntry = if ((rawCode and 0xFF00) == 0x5700) {
        val tdIdx = rawCode and 0xFF
        state.keymap.tapDances.firstOrNull { it.index == tdIdx }
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("key_inspector_card"),
        shape = RoundedCornerShape(16.dp),
        color = CornixColors.SurfaceElevated,
        border = BorderStroke(1.5.dp, layerAccent.copy(alpha = 0.75f)),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(if (geo.isRightHalf) "右ハーフ" else "左ハーフ")
                            append("  •  Matrix (${geo.row}, ${geo.col})  •  0x%04X".format(rawCode and 0xFFFF))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = CornixColors.Muted,
                    )
                    Text(
                        text = "${decoded.qmkName}  —  ${decoded.description}",
                        style = MaterialTheme.typography.titleSmall,
                        color = CornixColors.TextPrimary,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.desc_close_inspector),
                        tint = CornixColors.Muted,
                    )
                }
            }

            if (baseResolved != null) {
                Text(
                    text = "透過時の実動作 (L0): ${baseResolved.qmkName} (${baseResolved.description})",
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.LeftCyan,
                )
            }

            if (tdEntry != null) {
                Text(
                    text = "TD(${tdEntry.index}) [${tdEntry.tappingTermMs}ms]  " +
                        "Tap: ${KeycodeDecoder.decode(tdEntry.onTap).primary.ifEmpty { "-" }} / " +
                        "Hold: ${KeycodeDecoder.decode(tdEntry.onHold).primary.ifEmpty { "-" }} / " +
                        "2x: ${KeycodeDecoder.decode(tdEntry.onDoubleTap).primary.ifEmpty { "-" }} / " +
                        "Tap+Hold: ${KeycodeDecoder.decode(tdEntry.onTapHold).primary.ifEmpty { "-" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CornixColors.NixieCore,
                )
            }

            if (targetLayer != null && targetLayer in 0 until CORNIX_LAYER_COUNT && targetLayer != layer) {
                OutlinedButton(
                    onClick = { onJumpToLayer(targetLayer) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("${state.settings.layerDisplayName(targetLayer)} を開く")
                }
            }
        }
    }
}

@Composable
private fun EncoderCard(
    title: String,
    mapping: EncoderMapping,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val ccw = remember(mapping.ccw) { KeycodeDecoder.decode(mapping.ccw) }
    val cw = remember(mapping.cw) { KeycodeDecoder.decode(mapping.cw) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.RotateLeft,
                        contentDescription = "反時計回り",
                        tint = CornixColors.Muted,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = ccw.primary.ifEmpty { "―" },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = CornixColors.TextPrimary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = cw.primary.ifEmpty { "―" },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = CornixColors.TextPrimary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                        contentDescription = "時計回り",
                        tint = CornixColors.Muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TapDanceSummaryCard(entries: List<TapDanceEntry>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${stringResource(R.string.label_tap_dance)} (${entries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = CornixColors.NixieWarm,
            )
            entries.forEach { td ->
                val tap = KeycodeDecoder.decode(td.onTap).primary.ifEmpty { "-" }
                val hold = KeycodeDecoder.decode(td.onHold).primary.ifEmpty { "-" }
                val dbl = KeycodeDecoder.decode(td.onDoubleTap).primary.ifEmpty { "-" }
                Text(
                    text = "TD(${td.index})  Tap:$tap  Hold:$hold  2x:$dbl  (${td.tappingTermMs}ms)",
                    style = MaterialTheme.typography.labelMedium,
                    color = CornixColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun ComboSummaryCard(entries: List<ComboEntry>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface,
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${stringResource(R.string.label_combos)} (${entries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = CornixColors.LeftCyan,
            )
            entries.forEach { combo ->
                val keys = combo.triggerKeys.joinToString(" + ") { KeycodeDecoder.decode(it).primary }
                val out = KeycodeDecoder.decode(combo.outputKey).primary
                Text(
                    text = "#${combo.index}  $keys  →  $out",
                    style = MaterialTheme.typography.labelMedium,
                    color = CornixColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun KeyCategoryLegend() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CornixColors.Surface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, CornixColors.CardBorder.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LegendDot("レイヤー", CornixColors.UsbBlue)
            LegendDot("修飾キー", Color(0xFFA8C7FF))
            LegendDot("BT/出力", CornixColors.RightEmerald)
            LegendDot("TapDance", CornixColors.NixieWarm)
            LegendDot("透過", CornixColors.Muted)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CornixColors.TextSecondary,
        )
    }
}
