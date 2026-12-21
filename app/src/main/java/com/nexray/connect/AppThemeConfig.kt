package com.nexray.connect

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class AppPalette(
    val isDark: Boolean,
    val amoledBlack: Boolean,
    val bg: Color,
    val surface: Color,
    val nav: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val stroke: Color,
    val accent: Color,
    val ringOuter: Color
)

data class AccentPreset(
    val key: String,
    val title: String,
    val darkColor: Color,
    val lightColor: Color
)

object AppThemeConfig {
    val accentPresets = listOf(
        AccentPreset("blue", "Синий iOS", Color(0xFF0A84FF), Color(0xFF007AFF)),
        AccentPreset("green", "Изумрудный", Color(0xFF30D158), Color(0xFF34C759)),
        AccentPreset("purple", "Фиолетовый", Color(0xFFBF5AF2), Color(0xFFAF52DE)),
        AccentPreset("orange", "Оранжевый", Color(0xFFFF9F0A), Color(0xFFFF9500))
    )

    const val GlassCardAlphaDark = 0.78f
    const val GlassNavAlphaDark = 0.86f
    const val GlassCardAlphaLight = 0.85f
    const val GlassNavAlphaLight = 0.92f

    val CardRadius = 20.dp
    val NavBarRadius = 24.dp
    val ItemRadius = 13.dp
    val ButtonRadius = 15.dp
    val BorderWidth = 0.8.dp

    fun darkPalette(amoledBlack: Boolean = false, accentKey: String = "blue"): AppPalette {
        val preset = accentPresets.firstOrNull { it.key == accentKey } ?: accentPresets.first()
        return AppPalette(
            isDark = true,
            amoledBlack = amoledBlack,
            bg = if (amoledBlack) Color.Black else Color(0xFF050608),
            surface = Color(0xFF1C1C1E).copy(alpha = GlassCardAlphaDark),
            nav = Color(0xFF1C1C1E).copy(alpha = GlassNavAlphaDark),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF8E8E93),
            stroke = Color.White.copy(alpha = 0.12f),
            accent = preset.darkColor,
            ringOuter = Color(0xFF1C1C1E).copy(alpha = 0.60f)
        )
    }

    fun lightPalette(accentKey: String = "blue"): AppPalette {
        val preset = accentPresets.firstOrNull { it.key == accentKey } ?: accentPresets.first()
        return AppPalette(
            isDark = false,
            amoledBlack = false,
            bg = Color(0xFFF2F2F7),
            surface = Color(0xFFFFFFFF).copy(alpha = GlassCardAlphaLight),
            nav = Color(0xFFFFFFFF).copy(alpha = GlassNavAlphaLight),
            textPrimary = Color(0xFF000000),
            textSecondary = Color(0xFF8E8E93),
            stroke = Color.Black.copy(alpha = 0.08f),
            accent = preset.lightColor,
            ringOuter = Color(0xFFE5E5EA)
        )
    }

    fun screenBackgroundBrush(palette: AppPalette): Brush {
        if (palette.isDark && palette.amoledBlack) {
            return Brush.verticalGradient(listOf(Color.Black, Color.Black))
        }
        return if (palette.isDark) {
            Brush.radialGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.22f),
                    palette.accent.copy(alpha = 0.06f),
                    palette.bg
                ),
                center = Offset(540f, 120f),
                radius = 1150f
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.08f),
                    palette.bg
                )
            )
        }
    }
}

val LocalAppColors = staticCompositionLocalOf {
    AppThemeConfig.darkPalette(amoledBlack = false, accentKey = "blue")
}
