package com.nexray.connect

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val nav: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val stroke: Color,
    val accent: Color,
    val ringOuter: Color
)

object AppThemeConfig {
    // 1. Фирменные акцентные цвета Apple (iOS System Blue)
    val AppleBlueDark = Color(0xFF0A84FF)
    val AppleBlueLight = Color(0xFF007AFF)

    // 2. Уровни прозрачности «стекла» (от 0.0f до 1.0f)
    const val GlassCardAlphaDark = 0.78f
    const val GlassNavAlphaDark = 0.86f
    const val GlassCardAlphaLight = 0.85f
    const val GlassNavAlphaLight = 0.92f

    // 3. Радиусы скругления и обводка в стиле iOS
    val CardRadius = 20.dp
    val NavBarRadius = 24.dp
    val ItemRadius = 13.dp
    val ButtonRadius = 15.dp
    val BorderWidth = 0.8.dp

    // 4. Готовые палитры
    fun darkPalette(amoledBlack: Boolean = false): AppPalette = AppPalette(
        isDark = true,
        bg = if (amoledBlack) Color.Black else Color(0xFF050608),
        surface = Color(0xFF1C1C1E).copy(alpha = GlassCardAlphaDark),
        nav = Color(0xFF1C1C1E).copy(alpha = GlassNavAlphaDark),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF8E8E93),
        stroke = Color.White.copy(alpha = 0.12f),
        accent = AppleBlueDark,
        ringOuter = Color(0xFF1C1C1E).copy(alpha = 0.60f)
    )

    fun lightPalette(): AppPalette = AppPalette(
        isDark = false,
        bg = Color(0xFFF2F2F7),
        surface = Color(0xFFFFFFFF).copy(alpha = GlassCardAlphaLight),
        nav = Color(0xFFFFFFFF).copy(alpha = GlassNavAlphaLight),
        textPrimary = Color(0xFF000000),
        textSecondary = Color(0xFF8E8E93),
        stroke = Color.Black.copy(alpha = 0.08f),
        accent = AppleBlueLight,
        ringOuter = Color(0xFFE5E5EA)
    )
}

val LocalAppColors = staticCompositionLocalOf {
    AppThemeConfig.darkPalette(amoledBlack = false)
}
