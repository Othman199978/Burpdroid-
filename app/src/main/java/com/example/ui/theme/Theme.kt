package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// Semantic Tactical Workbench Palette (Material 3 Dark)
val BgObsidian = Color(0xFF0B0E14)
val SurfaceSlate = Color(0xFF121721)
val SurfaceElevated = Color(0xFF1A2130)
val SurfaceHighest = Color(0xFF232C3F)
val BorderSubtle = Color(0xFF263044)

val BurpOrange = Color(0xFFFF7A2F)
val BurpOrangeDark = Color(0xFF421C06)
val CyberCyan = Color(0xFF38BDF8)
val CyberCyanDark = Color(0xFF0C2B3D)
val EmeraldOk = Color(0xFF34D399)
val EmeraldDark = Color(0xFF0A2E22)
val AmberWarn = Color(0xFFFBBF24)
val AmberDark = Color(0xFF382906)
val CoralRed = Color(0xFFF87171)
val CoralDark = Color(0xFF3B1212)

val TextPrimary = Color(0xFFE6ECF5)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

private val BurpDroidColorScheme = darkColorScheme(
    primary = BurpOrange,
    onPrimary = Color(0xFF1C0A00),
    primaryContainer = BurpOrangeDark,
    onPrimaryContainer = Color(0xFFFFD3B8),
    secondary = CyberCyan,
    onSecondary = Color(0xFF001F2E),
    secondaryContainer = CyberCyanDark,
    onSecondaryContainer = Color(0xFFBDEBFF),
    tertiary = EmeraldOk,
    onTertiary = Color(0xFF002116),
    tertiaryContainer = EmeraldDark,
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = SurfaceSlate,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgObsidian,
    surfaceContainerLow = Color(0xFF0F141D),
    surfaceContainer = SurfaceSlate,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
    outline = BorderSubtle,
    outlineVariant = Color(0xFF1E2638),
    error = CoralRed,
    onError = Color(0xFF310000),
    errorContainer = CoralDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val BurpDroidLightColorScheme = lightColorScheme(
    primary = Color(0xFFD95B0E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE4D3),
    onPrimaryContainer = Color(0xFF431600),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFF059669),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEBF0F6),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE7EDF5),
    surfaceContainerHighest = Color(0xFFDDE5F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val DisplayFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val BurpDroidTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)

val BurpDroidShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

val MonoCodeStyle = TextStyle(
    fontFamily = MonoFontFamily,
    fontSize = 12.sp,
    lineHeight = 17.sp,
    color = TextPrimary
)

@Composable
fun BurpDroidTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) BurpDroidColorScheme else BurpDroidLightColorScheme,
        typography = BurpDroidTypography,
        shapes = BurpDroidShapes,
        content = content
    )
}
