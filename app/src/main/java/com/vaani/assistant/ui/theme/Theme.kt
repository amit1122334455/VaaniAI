package com.vaani.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
 * Reactive app-wide palette supporting both crisp editorial Light Themes
 * and Matte Dark Themes instantaneously across the entire app.
 */
object VaaniColors {
    var activeTheme by mutableStateOf(AppThemeId.MATTE_EDITORIAL)
        private set

    fun applyTheme(theme: AppThemeId) {
        activeTheme = theme
    }

    val IsLight: Boolean get() = activeTheme.isLight
    val Background: Color get() = Color(activeTheme.bgHex)
    val Surface: Color get() = Color(activeTheme.surfaceHex)
    val SurfaceElevated: Color get() = Color(activeTheme.elevatedHex)
    val SurfaceInput: Color get() = if (activeTheme.isLight) Color(0xFFFFFFFF) else Color(activeTheme.surfaceHex)
    val Border: Color get() = Color(activeTheme.borderHex)
    val BorderSubtle: Color get() = Color(activeTheme.borderHex).copy(alpha = if (activeTheme.isLight) 0.72f else 0.55f)

    val Bone: Color get() = Color(activeTheme.primaryHex)
    val Taupe: Color get() = Color(activeTheme.secondaryHex)
    val Muted: Color get() = Color(activeTheme.secondaryHex).copy(alpha = if (activeTheme.isLight) 0.76f else 0.62f)

    val DustyRed: Color get() = Color(activeTheme.accentHex)
    val DustyRedSoft: Color get() = Color(activeTheme.accentHex).copy(alpha = if (activeTheme.isLight) 0.12f else 0.16f)
    val Sage: Color get() = if (activeTheme.isLight) Color(0xFF2F7D4E) else Color(0xFF6E9E7A)
    val SageSoft: Color get() = if (activeTheme.isLight) Color(0x1C2F7D4E) else Color(0x246E9E7A)
    val Ochre: Color get() = if (activeTheme.isLight) Color(0xFFA86F24) else Color(0xFFC99D66)
    val OchreSoft: Color get() = if (activeTheme.isLight) Color(0x1EA86F24) else Color(0x24C99D66)
}

private val VaaniTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp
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
        letterSpacing = 0.2.sp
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
    val colorScheme = if (themeId.isLight) {
        lightColorScheme(
            primary = VaaniColors.Bone,
            onPrimary = VaaniColors.Surface,
            secondary = VaaniColors.Taupe,
            onSecondary = VaaniColors.Surface,
            tertiary = VaaniColors.DustyRed,
            onTertiary = Color.White,
            background = VaaniColors.Background,
            onBackground = VaaniColors.Bone,
            surface = VaaniColors.Surface,
            onSurface = VaaniColors.Bone,
            surfaceVariant = VaaniColors.SurfaceElevated,
            onSurfaceVariant = VaaniColors.Taupe,
            outline = VaaniColors.Border,
            error = VaaniColors.DustyRed,
            onError = Color.White
        )
    } else {
        darkColorScheme(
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
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaaniTypography,
        content = content
    )
}
