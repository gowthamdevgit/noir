package com.company.noir.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NoirColors {
    val Background = Color(0xFF000000)
    val SurfaceSecondary = Color(0xFF0A0A0D)
    val Card = Color(0xFF121216)
    val Elevated = Color(0xFF1A1A21)
    val Glass = Color(0xDD111116)
    val GlassStrong = Color(0xEE0D0D12)
    val Border = Color(0xFF26262F)
    val BorderSubtle = Color(0x18FFFFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextTertiary = Color(0xFF71717A)
    val Success = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
    val Crimson = Color(0xFFFF334B)
    val ElectricBlue = Color(0xFF38BDF8)
    val Monochrome = Color(0xFFE4E4E7)
}

object NoirRadius {
    val Small = 10.dp
    val Medium = 16.dp
    val Large = 22.dp
    val Pill = 28.dp
}

val LocalNoirAccent = staticCompositionLocalOf { NoirColors.Crimson }

fun parseHexColor(hex: String, fallback: Color = NoirColors.Crimson): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

fun Modifier.noirCardSurface(
    shape: Shape = RoundedCornerShape(NoirRadius.Medium),
    borderColor: Color = NoirColors.BorderSubtle,
    borderWidth: Dp = 0.75.dp
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            colors = listOf(Color(0xFF15151B), NoirColors.Card)
        )
    )
    .border(borderWidth, borderColor, shape)

fun Modifier.noirGlassSurface(
    shape: Shape = RoundedCornerShape(NoirRadius.Pill),
    borderColor: Color = Color.White.copy(alpha = 0.12f),
    borderWidth: Dp = 0.75.dp
): Modifier = this
    .clip(shape)
    .background(NoirColors.GlassStrong)
    .border(borderWidth, borderColor, shape)

private val NoirTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp,
        color = NoirColors.TextPrimary
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = NoirColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
        color = NoirColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = NoirColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        color = NoirColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = NoirColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NoirColors.TextTertiary
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        color = NoirColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp,
        color = NoirColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.5.sp,
        color = NoirColors.TextSecondary
    )
)

private val NoirShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(NoirRadius.Small),
    medium = RoundedCornerShape(NoirRadius.Medium),
    large = RoundedCornerShape(NoirRadius.Large),
    extraLarge = RoundedCornerShape(NoirRadius.Pill)
)

@Composable
fun NoirTheme(
    accentHex: String = "#FF334B",
    content: @Composable () -> Unit
) {
    val accent = parseHexColor(accentHex)
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = if (accentHex.equals("#E4E4E7", true)) Color.Black else Color.White,
        secondary = NoirColors.Elevated,
        onSecondary = NoirColors.TextPrimary,
        background = NoirColors.Background,
        onBackground = NoirColors.TextPrimary,
        surface = NoirColors.SurfaceSecondary,
        onSurface = NoirColors.TextPrimary,
        surfaceVariant = NoirColors.Card,
        onSurfaceVariant = NoirColors.TextSecondary,
        outline = NoirColors.Border,
        outlineVariant = NoirColors.BorderSubtle,
        error = NoirColors.Error
    )

    CompositionLocalProvider(LocalNoirAccent provides accent) {
        MaterialTheme(
            colorScheme = scheme,
            typography = NoirTypography,
            shapes = NoirShapes,
            content = content
        )
    }
}
