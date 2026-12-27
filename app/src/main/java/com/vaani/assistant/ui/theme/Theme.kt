package com.vaani.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vaani.assistant.data.model.AppThemeId

/**
 * Reactive app-wide color palette supporting instant live theme switching
 * across all 4 tabs, avatar glow, voice orb, and bottom-sheet overlays.
 */
object VaaniColors {
    var activeTheme by mutableStateOf(AppThemeId.MATTE_EDITORIAL)
        private set

    fun applyTheme(theme: AppThemeId) {
        activeTheme = theme
    }

    val Background: Color get() = Color(activeTheme.bgHex)
    val Surface: Color get() = Color(activeTheme.surfaceHex)
    val SurfaceElevated: Color get() = Color(activeTheme.elevatedHex)
    val SurfaceInput: Color get() = Color(activeTheme.surfaceHex)
    val Border: Color get() = Color(activeTheme.borderHex)
    val BorderSubtle: Color get() = Color(activeTheme.borderHex).copy(alpha = 0.55f)

    val Bone: Color get() = Color(activeTheme.primaryHex)
    val Taupe: Color get() = Color(activeTheme.secondaryHex)
    val Muted: Color get() = Color(activeTheme.secondaryHex).copy(alpha = 0.62f)

    val DustyRed: Color get() = Color(activeTheme.accentHex)
    val DustyRedSoft: Color get() = Color(activeTheme.accentHex).copy(alpha = 0.16f)
    val Sage = Color(0xFF6E9E7A)
    val SageSoft = Color(0x246E9E7A)
    val Ochre = Color(0xFFC99D66)
    val OchreSoft = Color(0x24C99D66)
}

private val VaaniTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun VaaniTheme(
    themeId: AppThemeId = VaaniColors.activeTheme,
    content: @Composable () -> Unit
) {
    VaaniColors.applyTheme(themeId)
    val colorScheme = darkColorScheme(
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaaniTypography,
        content = content
    )
}
