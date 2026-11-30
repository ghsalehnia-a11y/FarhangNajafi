package ir.farhangnajafi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

import ir.farhangnajafi.model.AppThemeMode

data class NajafiPalette(
    val background: Color,
    val surface: Color,
    val subtleSurface: Color,
    val border: Color,
    val ink: Color,
    val mutedInk: Color,
    val accent: Color,
    val again: Color = Color(0xFFBE123C),
    val hard: Color = Color(0xFFB45309),
    val good: Color = Color(0xFF0F766E),
    val easy: Color = Color(0xFF0369A1)
)

object NajafiColors {
    val Classic = NajafiPalette(
        background = Color(0xFFFAF8F2),
        surface = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFFF2EFE4),
        border = Color(0xFFE6DFCE),
        ink = Color(0xFF1C1917),
        mutedInk = Color(0xFF5C554B),
        accent = Color(0xFF0D9488)
    )

    val Dark = NajafiPalette(
        background = Color(0xFF0B1120),
        surface = Color(0xFF11192B),
        subtleSurface = Color(0xFF1A253B),
        border = Color(0xFF28364F),
        ink = Color(0xFFF8FAFC),
        mutedInk = Color(0xFF94A3B8),
        accent = Color(0xFF14B8A6)
    )

    val Light = NajafiPalette(
        background = Color(0xFFF5FAFF),
        surface = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFFEAF4FF),
        border = Color(0xFFD6E7F8),
        ink = Color(0xFF0F172A),
        mutedInk = Color(0xFF475569),
        accent = Color(0xFF0284C7)
    )

    val NajafGold = NajafiPalette(
        background = Color(0xFFFFFDF5),
        surface = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFFFEF3C7),
        border = Color(0xFFF3DFAA),
        ink = Color(0xFF271A06),
        mutedInk = Color(0xFF6B5022),
        accent = Color(0xFFD97706)
    )

    val OliveGarden = NajafiPalette(
        background = Color(0xFFF2FBF6),
        surface = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFFE2F6EC),
        border = Color(0xFFC4E8D5),
        ink = Color(0xFF0F291E),
        mutedInk = Color(0xFF3A6351),
        accent = Color(0xFF059669)
    )

    val RoyalIndigo = NajafiPalette(
        background = Color(0xFF0E1028),
        surface = Color(0xFF171A3C),
        subtleSurface = Color(0xFF232859),
        border = Color(0xFF333A78),
        ink = Color(0xFFF5F7FF),
        mutedInk = Color(0xFFA4AEE6),
        accent = Color(0xFF6366F1)
    )

    val RoseClay = NajafiPalette(
        background = Color(0xFFFFF6F7),
        surface = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFFFFE9EC),
        border = Color(0xFFF7CCD3),
        ink = Color(0xFF2B1218),
        mutedInk = Color(0xFF76424E),
        accent = Color(0xFFE11D48)
    )

    var current: NajafiPalette = Classic
        private set

    val Background: Color get() = current.background
    val Surface: Color get() = current.surface
    val SubtleSurface: Color get() = current.subtleSurface
    val Border: Color get() = current.border
    val Ink: Color get() = current.ink
    val MutedInk: Color get() = current.mutedInk
    val Accent: Color get() = current.accent
    val Again: Color get() = current.again
    val Hard: Color get() = current.hard
    val Good: Color get() = current.good
    val Easy: Color get() = current.easy

    fun applyTheme(mode: AppThemeMode, accentOverrideHex: String? = null) {
        val base = when (mode) {
            AppThemeMode.CLASSIC -> Classic
            AppThemeMode.DARK -> Dark
            AppThemeMode.LIGHT -> Light
            AppThemeMode.NAJAF_GOLD -> NajafGold
            AppThemeMode.OLIVE_GARDEN -> OliveGarden
            AppThemeMode.ROYAL_INDIGO -> RoyalIndigo
            AppThemeMode.ROSE_CLAY -> RoseClay
        }
        val overrideColor = parseHexColorOrNull(accentOverrideHex)
        current = if (overrideColor != null) base.copy(accent = overrideColor) else base
    }

    private fun parseHexColorOrNull(hex: String?): Color? {
        if (hex == null) return null
        val cleaned = hex.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        return cleaned.toLongOrNull(16)?.let { rgb -> Color(0xFF000000L or rgb) }
    }
}

@Composable
fun FarhangNajafiTheme(
    themeMode: AppThemeMode = AppThemeMode.CLASSIC,
    accentOverrideHex: String? = null,
    content: @Composable () -> Unit
) {
    NajafiColors.applyTheme(themeMode, accentOverrideHex)
    val palette = NajafiColors.current
    val colorScheme = if (themeMode.isDark) {
        androidx.compose.material3.darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            outline = palette.border
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            outline = palette.border
        )
    }

    val baseFont = FontFamily.SansSerif
    val typography = Typography(
        headlineLarge = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.Bold, fontSize = 30.sp),
        headlineMedium = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
        titleMedium = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        bodyLarge = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.Normal, fontSize = 16.sp),
        bodyMedium = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.Normal, fontSize = 14.sp),
        labelLarge = TextStyle(fontFamily = baseFont, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
