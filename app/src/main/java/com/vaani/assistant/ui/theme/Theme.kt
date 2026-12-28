package com.vaani.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vaani.assistant.data.model.AppThemeId

/**
 * CompositionLocal forcing instant, reliable recomposition of every screen
 * whenever the user switches Light ↔ Dark or picks a new Studio Palette.
 */
val LocalAppTheme = staticCompositionLocalOf { AppThemeId.AURORA_GLASS }

/**
 * Reactive Studio color palette inspired by flagship frosted-glass interfaces:
 * Aurora Glass (Obsidian-Midnight + Electric Cyan/Violet Dark default) and Aurora Mist (Light).
 */
object VaaniColors {
    var activeTheme by mutableStateOf(AppThemeId.AURORA_GLASS)
        private set

    fun applyTheme(theme: AppThemeId) {
        activeTheme = theme
    }

    val IsLight: Boolean get() = activeTheme.isLight
    val Background: Color get() = Color(activeTheme.bgHex)
    val Surface: Color get() = Color(activeTheme.surfaceHex)
    val SurfaceElevated: Color get() = Color(activeTheme.elevatedHex)
    val SurfaceInput: Color get() = if (activeTheme.isLight) Color(0xFFEAF2FA) else Color(0xFF121C30)
    val GlassSurface: Color get() = if (activeTheme.isLight) Color(0xF2FFFFFF) else Color(0xDB0E1526)
    val GlassDock: Color get() = if (activeTheme.isLight) Color(0xF7FFFFFF) else Color(0xE80C1222)
    val Border: Color get() = Color(activeTheme.borderHex)
    val BorderSubtle: Color get() = if (activeTheme.isLight) {
        Color(0xFF0B1424).copy(alpha = 0.08f)
    } else {
        Color(0xFF7DD3FC).copy(alpha = 0.14f)
    }
    val CardShadow: Color get() = if (activeTheme.isLight) {
        Color(0xFF0E2A47).copy(alpha = 0.08f)
    } else {
        Color(0xFF02040A).copy(alpha = 0.55f)
    }

    val AuroraViolet: Color = Color(0xFF8B5CF6)
    val AuroraCyan: Color = Color(0xFF22D3EE)

    val Bone: Color get() = Color(activeTheme.primaryHex)
    val Taupe: Color get() = Color(activeTheme.secondaryHex)
    val Muted: Color get() = Color(activeTheme.secondaryHex).copy(alpha = if (activeTheme.isLight) 0.78f else 0.72f)

    val DustyRed: Color get() = Color(activeTheme.accentHex)
    val DustyRedSoft: Color get() = Color(activeTheme.accentHex).copy(alpha = if (activeTheme.isLight) 0.11f else 0.16f)
    val Sage: Color get() = if (activeTheme.isLight) Color(0xFF1F8A55) else Color(0xFF5FC78B)
    val SageSoft: Color get() = if (activeTheme.isLight) Color(0x161F8A55) else Color(0x225FC78B)
    val Ochre: Color get() = if (activeTheme.isLight) Color(0xFFC2781A) else Color(0xFFEBAB5A)
    val OchreSoft: Color get() = if (activeTheme.isLight) Color(0x18C2781A) else Color(0x22EBAB5A)
    val Cobalt: Color get() = if (activeTheme.isLight) Color(0xFF2B69E8) else Color(0xFF6DA0FF)
    val CobaltSoft: Color get() = if (activeTheme.isLight) Color(0x162B69E8) else Color(0x226DA0FF)
    val OnAccent: Color get() = Color.White
}

private val StudioTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.6).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.75.sp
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
            onPrimary = Color.White,
            secondary = VaaniColors.Taupe,
            onSecondary = Color.White,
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
    }

    CompositionLocalProvider(LocalAppTheme provides themeId) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            content = content
        )
    }
}
