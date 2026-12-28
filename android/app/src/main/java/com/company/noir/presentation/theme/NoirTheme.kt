package com.company.noir.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NoirColors {
    val Background = Color(0xFF000000)
    val SurfaceSecondary = Color(0xFF0B0B0D)
    val Card = Color(0xFF131316)
    val Elevated = Color(0xFF1A1A1F)
    val Border = Color(0xFF26262B)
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

val LocalNoirAccent = staticCompositionLocalOf { NoirColors.Crimson }

fun parseHexColor(hex: String, fallback: Color = NoirColors.Crimson): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

private val NoirTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        color = NoirColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = NoirColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = NoirColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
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
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = NoirColors.TextPrimary
    )
)

private val NoirShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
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
