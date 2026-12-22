package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CornixKeycapGeometry
import com.example.model.CornixKeymap
import com.example.model.DecodedKey
import com.example.model.KeyCategory
import com.example.protocol.CornixLayout
import com.example.protocol.KeycodeDecoder
import com.example.ui.theme.CornixColors
import com.example.ui.theme.JetBrainsMonoFamily

enum class SplitViewMode(val label: String) {
    BOTH("全体"),
    LEFT("左 (L)"),
    RIGHT("右 (R)"),
}

/**
 * Interactive physical Cornix split keyboard renderer using exact KLE coordinates from `firmware/vial.json`.
 * Supports full split view as well as zoomed Left-only / Right-only inspection on compact screens.
 */
@Composable
fun CornixKeyboardView(
    keymap: CornixKeymap,
    layer: Int,
    viewMode: SplitViewMode,
    layerAccent: Color,
    selectedKeyId: String?,
    onKeyClick: (CornixKeycapGeometry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleKeys = remember(viewMode) {
        when (viewMode) {
            SplitViewMode.BOTH -> CornixLayout.physicalKeys
            SplitViewMode.LEFT -> CornixLayout.physicalKeys.filter { !it.isRightHalf }
            SplitViewMode.RIGHT -> CornixLayout.physicalKeys.filter { it.isRightHalf }
        }
    }

    val bounds = remember(viewMode) {
        when (viewMode) {
            SplitViewMode.BOTH -> QuadBounds(minX = -0.15f, maxX = 14.65f, minY = -0.10f, maxY = 5.15f)
            SplitViewMode.LEFT -> QuadBounds(minX = -0.15f, maxX = 7.15f, minY = -0.10f, maxY = 5.15f)
            SplitViewMode.RIGHT -> QuadBounds(minX = 7.35f, maxX = 14.65f, minY = -0.10f, maxY = 5.15f)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0A0E18),
        border = BorderStroke(1.dp, CornixColors.CardBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
        ) {
            val spanX = bounds.maxX - bounds.minX
            val spanY = bounds.maxY - bounds.minY
            val unitDp: Dp = (maxWidth / spanX).coerceAtMost(58.dp)
            val boardWidth = unitDp * spanX
            val boardHeight = unitDp * spanY
            val gapDp = (unitDp * 0.08f).coerceIn(1.5.dp, 4.dp)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = boardWidth, height = boardHeight)
                    .testTag("cornix_keyboard_canvas"),
            ) {
                visibleKeys.forEach { geo ->
                    val rawCode = keymap.keycodeAt(layer, geo.row, geo.col)
                    val decoded = remember(rawCode) { KeycodeDecoder.decode(rawCode) }
                    val fallbackBase = remember(layer, rawCode, keymap) {
                        if (rawCode == 0x0001 && layer > 0) {
                            KeycodeDecoder.decode(keymap.keycodeAt(0, geo.row, geo.col))
                        } else {
                            null
                        }
                    }

                    val keyX = unitDp * (geo.x - bounds.minX)
                    val keyY = unitDp * (geo.y - bounds.minY)
                    val keyW = unitDp * geo.width - gapDp
                    val keyH = unitDp * geo.height - gapDp
                    val isSelected = selectedKeyId == geo.id

                    KeycapTile(
                        geo = geo,
                        decoded = decoded,
                        fallbackBase = fallbackBase,
                        layerAccent = layerAccent,
                        isSelected = isSelected,
                        unitDp = unitDp,
                        onClick = { onKeyClick(geo) },
                        modifier = Modifier
                            .offset(x = keyX + gapDp * 0.5f, y = keyY + gapDp * 0.5f)
                            .size(width = keyW, height = keyH)
                            .graphicsLayer {
                                if (geo.rotationDeg != 0f) {
                                    rotationZ = geo.rotationDeg
                                    transformOrigin = TransformOrigin.Center
                                }
                            },
                    )
                }
            }
        }
    }
}

private data class QuadBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
)

@Composable
private fun KeycapTile(
    geo: CornixKeycapGeometry,
    decoded: DecodedKey,
    fallbackBase: DecodedKey?,
    layerAccent: Color,
    isSelected: Boolean,
    unitDp: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = unitDp < 34.dp
    val corner = if (compact) 5.dp else 8.dp
    val shape = RoundedCornerShape(corner)

    val (fillColor, borderColor, textColor) = when {
        isSelected -> Triple(
            layerAccent.copy(alpha = 0.28f),
            layerAccent,
            Color.White,
        )
        decoded.category == KeyCategory.NONE -> Triple(
            Color(0xFF0E121C),
            Color(0xFF1A2233),
            CornixColors.Muted.copy(alpha = 0.35f),
        )
        decoded.category == KeyCategory.TRANSPARENT -> Triple(
            Color(0xFF101522),
            Color(0xFF202A40),
            CornixColors.Muted.copy(alpha = 0.55f),
        )
        decoded.category == KeyCategory.LAYER -> Triple(
            layerAccent.copy(alpha = 0.16f),
            layerAccent.copy(alpha = 0.65f),
            layerAccent,
        )
        decoded.category == KeyCategory.CUSTOM_BT -> Triple(
            CornixColors.RightEmerald.copy(alpha = 0.16f),
            CornixColors.RightEmerald.copy(alpha = 0.60f),
            CornixColors.RightEmerald,
        )
        decoded.category == KeyCategory.TAP_DANCE -> Triple(
            CornixColors.NixieWarm.copy(alpha = 0.18f),
            CornixColors.NixieWarm.copy(alpha = 0.70f),
            CornixColors.NixieCore,
        )
        decoded.category == KeyCategory.MODIFIER -> Triple(
            Color(0xFF192238),
            Color(0xFF33476B),
            Color(0xFFA8C7FF),
        )
        decoded.category == KeyCategory.MEDIA -> Triple(
            Color(0xFF201A33),
            Color(0xFF564488),
            Color(0xFFD5BEFF),
        )
        else -> Triple(
            Color(0xFF171E2E),
            Color(0xFF2B3752),
            CornixColors.TextPrimary,
        )
    }

    val primaryText = when {
        decoded.category == KeyCategory.NONE -> "·"
        decoded.category == KeyCategory.TRANSPARENT && fallbackBase != null && fallbackBase.primary.isNotEmpty() ->
            fallbackBase.primary
        else -> decoded.primary
    }

    val primarySize = when {
        compact && primaryText.length >= 4 -> 6.5.sp
        compact && primaryText.length >= 2 -> 7.5.sp
        compact -> 9.sp
        primaryText.length >= 5 -> 8.5.sp
        primaryText.length >= 3 -> 10.sp
        else -> 12.sp
    }

    val secondarySize = if (compact) 5.5.sp else 7.5.sp
    val desc = "キー ${geo.row},${geo.col}: ${decoded.description}"

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(if (isSelected) 1.8.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc }
            .padding(horizontal = 2.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (decoded.secondary != null) {
                Text(
                    text = decoded.secondary,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = secondarySize,
                    lineHeight = secondarySize * 1.1f,
                    color = if (decoded.category == KeyCategory.LAYER) layerAccent else CornixColors.NixieWarm,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = primaryText,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = if (decoded.category == KeyCategory.TRANSPARENT) FontWeight.Normal else FontWeight.SemiBold,
                fontSize = primarySize,
                lineHeight = primarySize * 1.1f,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
            )
        }
    }
}
