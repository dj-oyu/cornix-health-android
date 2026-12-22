package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CornixColors
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NotoSansJpFamily
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature Cornix Health Hero HUD ported from `src/mini.rs`:
 * - Dual inward liquid battery gauges (Left = Electric Cyan, Right = Vivid Emerald, Amber <50%, Crimson <20%)
 * - Subtle rising Ben-Day halftone bubbles inside filled liquid regions
 * - Center 8-segment glowing Nixie LED active layer digit with custom layer color pilot dot
 * - Bottom Morse / Tap-Dance live pulse bar when active
 */
@Composable
fun MiniLiquidHud(
    leftPct: Int?,
    rightPct: Int?,
    activeLayer: Int?,
    layerName: String,
    layerAccent: Color,
    connModeLabel: String,
    morseState: Int,
    morsePattern: Int,
    modifier: Modifier = Modifier,
) {
    val leftAnim by animateFloatAsState(
        targetValue = (leftPct?.coerceIn(0, 100) ?: 0) / 100f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "leftLiquid",
    )
    val rightAnim by animateFloatAsState(
        targetValue = (rightPct?.coerceIn(0, 100) ?: 0) / 100f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "rightLiquid",
    )

    val infinite = rememberInfiniteTransition(label = "hudAnim")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    val shape = RoundedCornerShape(20.dp)
    val accessibilitySummary = buildString {
        append("左バッテリー ")
        append(leftPct?.let { "$it%" } ?: "未取得")
        append("、右バッテリー ")
        append(rightPct?.let { "$it%" } ?: "未取得")
        append("、アクティブレイヤー ")
        append(activeLayer?.let { layerName } ?: "未接続")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(shape)
            .background(Color(0xFF070A12))
            .border(1.dp, CornixColors.CardBorder, shape)
            .semantics { contentDescription = accessibilitySummary },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val mid = w * 0.5f

            // Subtle ambient obsidian base
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0F1C), Color(0xFF06080F)),
                ),
            )

            // Left liquid fill (outer left -> center)
            if (leftPct != null && leftAnim > 0.005f) {
                val fillW = mid * leftAnim
                val (deep, bright) = liquidGradientColors(leftPct, isLeft = true)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(deep, bright),
                        startX = 0f,
                        endX = fillW,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillW, h),
                )
                drawRect(
                    color = Color.White.copy(alpha = 0.07f),
                    topLeft = Offset.Zero,
                    size = Size(fillW, h * 0.28f),
                )
                drawBenDayBubbles(
                    xStart = 0f,
                    width = fillW,
                    height = h,
                    isLeft = true,
                    t = animPhase,
                    seed = 1.3f,
                )
            }

            // Right liquid fill (outer right -> center)
            if (rightPct != null && rightAnim > 0.005f) {
                val fillW = mid * rightAnim
                val startX = w - fillW
                val (deep, bright) = liquidGradientColors(rightPct, isLeft = false)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(bright, deep),
                        startX = startX,
                        endX = w,
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(fillW, h),
                )
                drawRect(
                    color = Color.White.copy(alpha = 0.07f),
                    topLeft = Offset(startX, 0f),
                    size = Size(fillW, h * 0.28f),
                )
                drawBenDayBubbles(
                    xStart = startX,
                    width = fillW,
                    height = h,
                    isLeft = false,
                    t = animPhase,
                    seed = 4.7f,
                )
            }

            // Center hairline divider
            drawLine(
                color = Color.White.copy(alpha = 0.12f),
                start = Offset(mid, 12f),
                end = Offset(mid, h - 12f),
                strokeWidth = 1.5f,
            )

            // Nixie 8-segment glowing active layer digit in center
            drawNixie8SegmentDigit(
                center = Offset(mid, h * 0.48f),
                digitHeight = h * 0.50f,
                digit = activeLayer,
                pilotDotColor = if (activeLayer != null) layerAccent else null,
                animTime = animPhase,
            )

            // Live Morse / Tap-Dance glowing edge line
            if (morseState != 0) {
                val glowColor = if (morseState == 1 || morseState == 3) {
                    Color(0xFFFFAE2E)
                } else {
                    Color(0xFFFF7A1A)
                }
                drawRect(
                    color = glowColor,
                    topLeft = Offset(w * 0.12f, h - 6f),
                    size = Size(w * 0.76f, 4f),
                )
            }
        }

        // Crisp foreground corner telemetry labels
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "L HALF",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Text(
                    text = leftPct?.let { "$it%" } ?: "--%",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "R HALF",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Text(
                    text = rightPct?.let { "$it%" } ?: "--%",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White,
                )
            }
        }

        // Bottom pill caption (layer name + output mode)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = connModeLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.72f),
            )
            Text(
                text = if (activeLayer != null) layerName else "待機中",
                fontFamily = NotoSansJpFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = if (activeLayer != null) CornixColors.NixieCore else CornixColors.Muted,
            )
            Text(
                text = if (morseState != 0 && morsePattern > 1) "TD ACTIVE" else "RMK",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = if (morseState != 0) CornixColors.NixieWarm else Color.White.copy(alpha = 0.65f),
            )
        }
    }
}

private fun liquidGradientColors(pct: Int, isLeft: Boolean): Pair<Color, Color> = when {
    pct < 20 -> Color(0xFF7D1320) to Color(0xFFD92B3E)
    pct < 50 -> Color(0xFF7A4B0A) to Color(0xFFD68D18)
    isLeft -> Color(0xFF044466) to Color(0xFF099CC2)
    else -> Color(0xFF094E32) to Color(0xFF18A666)
}

private fun DrawScope.drawBenDayBubbles(
    xStart: Float,
    width: Float,
    height: Float,
    isLeft: Boolean,
    t: Float,
    seed: Float,
) {
    if (width < 20f) return
    val step = 16f
    val pocketY1 = height - (((t * 0.22f + seed) % 1f) * (height + 40f)) + 20f
    val pocketY2 = height - (((t * 0.16f + seed * 1.7f) % 1f) * (height + 40f)) + 20f
    val pocketX1 = width * 0.34f + sin(t * 1.2f + seed) * 14f
    val pocketX2 = width * 0.68f + cos(t * 0.9f + seed) * 12f

    var row = 0
    var y = step * 0.5f
    while (y < height) {
        val xOff = if (row % 2 == 1) step * 0.5f else 0f
        var lx = xOff + 4f
        while (lx < width - 4f) {
            val edgeT = if (isLeft) lx / width else 1f - (lx / width)
            val d1 = kotlin.math.hypot(lx - pocketX1, y - pocketY1)
            val d2 = kotlin.math.hypot(lx - pocketX2, y - pocketY2)
            val boost = ((1f - (d1 / 44f).coerceIn(0f, 1f)) + (1f - (d2 / 48f).coerceIn(0f, 1f))) * 1.4f
            val r = (1.1f + edgeT * 2.2f + boost).coerceAtMost(4.5f)
            drawCircle(
                color = Color.Black.copy(alpha = 0.14f + edgeT * 0.12f),
                radius = r,
                center = Offset(xStart + lx, y),
            )
            lx += step
        }
        y += step
        row++
    }
}

private fun segmentMask(digit: Int?): Int = when (digit) {
    0 -> 0b011_1111
    1 -> 0b000_0110
    2 -> 0b101_1011
    3 -> 0b100_1111
    4 -> 0b110_0110
    5 -> 0b110_1101
    6 -> 0b111_1101
    7 -> 0b000_0111
    8 -> 0b111_1111
    9 -> 0b110_1111
    else -> 0b100_0000 // '-'
}

private fun DrawScope.drawNixie8SegmentDigit(
    center: Offset,
    digitHeight: Float,
    digit: Int?,
    pilotDotColor: Color?,
    animTime: Float,
) {
    val slant = 0.11f
    val w = digitHeight * 0.54f
    val halfW = w * 0.5f
    val halfH = digitHeight * 0.5f
    val thick = (digitHeight * 0.145f).coerceAtLeast(8f)
    val gap = 3.2f
    val hLen = w - thick * 0.9f - gap
    val vLen = halfH - thick * 0.5f - gap * 1.1f
    val ox = center.x - 6f
    val oy = center.y

    val mask = segmentMask(digit)
    val unlitPath = Path()
    val litPath = Path()

    for (i in 0 until 7) {
        val target = if ((mask and (1 shl i)) != 0) litPath else unlitPath
        when (i) {
            0 -> addHexH(target, ox + halfH * slant, oy - halfH, hLen, thick, slant)
            1 -> addHexV(target, ox + halfW, oy - halfH * 0.5f, vLen, thick, slant, -halfH * 0.5f)
            2 -> addHexV(target, ox + halfW, oy + halfH * 0.5f, vLen, thick, slant, halfH * 0.5f)
            3 -> addHexH(target, ox - halfH * slant, oy + halfH, hLen, thick, slant)
            4 -> addHexV(target, ox - halfW, oy + halfH * 0.5f, vLen, thick, slant, halfH * 0.5f)
            5 -> addHexV(target, ox - halfW, oy - halfH * 0.5f, vLen, thick, slant, -halfH * 0.5f)
            else -> addHexH(target, ox, oy, hLen, thick, slant)
        }
    }

    val flicker = 0.96f + 0.04f * sin(animTime * 2.4f) * cos(animTime * 5.7f + 0.8f)

    // Warm plasma aura behind digit
    drawCircle(
        color = Color(0xFFFF570A).copy(alpha = 0.16f * flicker),
        radius = digitHeight * 0.62f,
        center = Offset(ox, oy),
    )

    // Unlit metallic wire cathodes
    drawPath(unlitPath, color = Color(0xFF1A100A).copy(alpha = 0.30f))
    drawPath(unlitPath, color = Color.Black.copy(alpha = 0.22f), style = Stroke(width = 1.2f))

    // Multi-pass Nixie discharge glow
    drawPath(litPath, color = Color(0xFFFF4005).copy(alpha = 0.22f * flicker), style = Stroke(width = 18f))
    drawPath(litPath, color = Color(0xFFFF700F).copy(alpha = 0.44f * flicker), style = Stroke(width = 9f))
    drawPath(litPath, color = Color(0xFFFFB838).copy(alpha = 0.88f * flicker), style = Stroke(width = 4f))
    drawPath(litPath, color = Color(0xFFFFF0CC))

    // 8th segment pilot dot (custom layer color)
    val dotCenter = Offset(ox + halfW + 16f, oy + halfH - thick * 0.35f)
    val dotR = (thick * 0.50f).coerceAtLeast(5.5f)
    if (pilotDotColor != null) {
        drawCircle(pilotDotColor.copy(alpha = 0.28f * flicker), radius = dotR * 2.2f, center = dotCenter)
        drawCircle(pilotDotColor, radius = dotR, center = dotCenter)
        drawCircle(Color.White.copy(alpha = 0.90f), radius = dotR * 0.42f, center = dotCenter)
    } else {
        drawCircle(Color(0xFF1A100A).copy(alpha = 0.35f), radius = dotR, center = dotCenter)
    }
}

private fun addHexH(path: Path, cx: Float, cy: Float, len: Float, thick: Float, slant: Float) {
    val hw = len * 0.5f
    val ht = thick * 0.5f
    val cap = ht * 0.92f
    fun x(dx: Float, dy: Float) = cx + dx - dy * slant
    path.moveTo(x(-hw, 0f), cy)
    path.lineTo(x(-hw + cap, -ht), cy - ht)
    path.lineTo(x(hw - cap, -ht), cy - ht)
    path.lineTo(x(hw, 0f), cy)
    path.lineTo(x(hw - cap, ht), cy + ht)
    path.lineTo(x(-hw + cap, ht), cy + ht)
    path.close()
}

private fun addHexV(
    path: Path,
    cx: Float,
    cy: Float,
    len: Float,
    thick: Float,
    slant: Float,
    dyBase: Float,
) {
    val hl = len * 0.5f
    val ht = thick * 0.5f
    val cap = ht * 0.92f
    fun x(dx: Float, dy: Float) = cx + dx - (dyBase + dy) * slant
    path.moveTo(x(0f, -hl), cy - hl)
    path.lineTo(x(ht, -hl + cap), cy - hl + cap)
    path.lineTo(x(ht, hl - cap), cy + hl - cap)
    path.lineTo(x(0f, hl), cy + hl)
    path.lineTo(x(-ht, hl - cap), cy + hl - cap)
    path.lineTo(x(-ht, -hl + cap), cy - hl + cap)
    path.close()
}
