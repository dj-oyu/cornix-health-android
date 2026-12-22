package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val NotoSansJpFamily = FontFamily(
    Font(R.font.noto_sans_jp, FontWeight.Normal),
    Font(R.font.noto_sans_jp, FontWeight.Medium),
    Font(R.font.noto_sans_jp, FontWeight.Bold),
)

object CornixColors {
    val Background = Color(0xFF0B0E17)
    val Surface = Color(0xFF131826)
    val SurfaceElevated = Color(0xFF1A2133)
    val CardBorder = Color(0xFF263047)
    val PillOff = Color(0xFF0E121D)
    val PillHeld = Color(0xFF23395B)

    val LeftCyan = Color(0xFF06E0FF)
    val LeftCyanDeep = Color(0xFF06698F)
    val RightEmerald = Color(0xFF3DFF99)
    val RightEmeraldDeep = Color(0xFF0E7449)

    val UsbBlue = Color(0xFF6BA3FF)
    val OkGreen = Color(0xFF47D68F)
    val WarnAmber = Color(0xFFF2B84B)
    val ErrCrimson = Color(0xFFF56B7A)
    val Muted = Color(0xFF8C97B2)
    val NixieWarm = Color(0xFFFF9F1C)
    val NixieCore = Color(0xFFFFF0CC)

    val TextPrimary = Color(0xFFF1F5FC)
    val TextSecondary = Color(0xFFA7B2CB)

    val LayerPaletteNames = listOf("青", "緑", "黄", "紫", "水", "赤")
    val LayerPalette = listOf(
        Color(0xFF6BA3FF), // 青
        Color(0xFF47D68F), // 緑
        Color(0xFFF2B84B), // 黄
        Color(0xFFBA8FFA), // 紫
        Color(0xFF52D1EB), // 水
        Color(0xFFF56B7A), // 赤
    )

    fun layerColor(paletteIndex: Int): Color =
        LayerPalette[paletteIndex.floorMod(LayerPalette.size)]

    fun batteryTone(pct: Int?, isLeft: Boolean): Color = when {
        pct == null -> Muted
        pct < 20 -> ErrCrimson
        pct < 50 -> WarnAmber
        isLeft -> LeftCyan
        else -> RightEmerald
    }
}

private fun Int.floorMod(m: Int): Int = ((this % m) + m) % m

private val CornixDarkColorScheme = darkColorScheme(
    primary = CornixColors.LeftCyan,
    onPrimary = Color(0xFF04131A),
    primaryContainer = Color(0xFF0E3447),
    onPrimaryContainer = Color(0xFFC5F4FF),
    secondary = CornixColors.RightEmerald,
    onSecondary = Color(0xFF041C11),
    secondaryContainer = Color(0xFF0E3D28),
    onSecondaryContainer = Color(0xFFC7FFE0),
    tertiary = CornixColors.NixieWarm,
    onTertiary = Color(0xFF1F1100),
    background = CornixColors.Background,
    onBackground = CornixColors.TextPrimary,
    surface = CornixColors.Surface,
    onSurface = CornixColors.TextPrimary,
    surfaceVariant = CornixColors.SurfaceElevated,
    onSurfaceVariant = CornixColors.TextSecondary,
    outline = CornixColors.CardBorder,
    error = CornixColors.ErrCrimson,
    onError = Color(0xFF2B0509),
)

private val CornixTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = NotoSansJpFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = NotoSansJpFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = NotoSansJpFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = NotoSansJpFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 13.sp,
    ),
)

@Composable
fun CornixMonitorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CornixDarkColorScheme,
        typography = CornixTypography,
        content = content,
    )
}
