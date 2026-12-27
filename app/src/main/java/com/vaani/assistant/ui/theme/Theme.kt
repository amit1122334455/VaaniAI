package com.vaani.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Matte Editorial Dark Palette (aligned with user preference)
object VaaniColors {
    val Background = Color(0xFF0B0C0E)
    val Surface = Color(0xFF131519)
    val SurfaceElevated = Color(0xFF1B1E24)
    val SurfaceInput = Color(0xFF171A20)
    val Border = Color(0xFF282B33)
    val BorderSubtle = Color(0xFF1F2229)

    val Bone = Color(0xFFE6E3DC)
    val Taupe = Color(0xFFB8B1A6)
    val Muted = Color(0xFF7B766E)

    val DustyRed = Color(0xFFD65C56)
    val DustyRedSoft = Color(0x28D65C56)
    val Sage = Color(0xFF6E9E7A)
    val SageSoft = Color(0x246E9E7A)
    val Ochre = Color(0xFFC99D66)
    val OchreSoft = Color(0x24C99D66)
}

private val VaaniColorScheme = darkColorScheme(
    primary = VaaniColors.Bone,
    onPrimary = VaaniColors.Background,
    secondary = VaaniColors.Taupe,
    onSecondary = VaaniColors.Background,
    tertiary = VaaniColors.DustyRed,
    onTertiary = VaaniColors.Bone,
    background = VaaniColors.Background,
    onBackground = VaaniColors.Bone,
    surface = VaaniColors.Surface,
    onSurface = VaaniColors.Bone,
    surfaceVariant = VaaniColors.SurfaceElevated,
    onSurfaceVariant = VaaniColors.Taupe,
    outline = VaaniColors.Border,
    error = VaaniColors.DustyRed,
    onError = VaaniColors.Bone
)

private val VaaniTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
        color = VaaniColors.Bone
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        color = VaaniColors.Bone
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = VaaniColors.Bone
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        color = VaaniColors.Taupe
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
        color = VaaniColors.Taupe
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        color = VaaniColors.Muted
    )
)

@Composable
fun VaaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VaaniColorScheme,
        typography = VaaniTypography,
        content = content
    )
}
