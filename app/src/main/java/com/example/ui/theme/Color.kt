package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class PocketColors(
    val isDark: Boolean,
    val paper50: Color,
    val paper100: Color,
    val paper200: Color,
    val paper300: Color,
    val ink950: Color,
    val ink900: Color,
    val ink800: Color,
    val ink700: Color,
    val ink600: Color,
    val brand50: Color,
    val brand100: Color,
    val brand200: Color,
    val brand300: Color,
    val brand400: Color,
    val brand500: Color,
    val brand600: Color,
    val brand700: Color,
    val brand800: Color,
    val amberGlow: Color,
    val coral: Color,
    val coralSoft: Color,
    val mint: Color
)

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF0B6B54)): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = when (clean.length) {
            6 -> ("FF$clean").toLong(16)
            8 -> clean.toLong(16)
            else -> return fallback
        }
        Color(value)
    } catch (_: Exception) {
        fallback
    }
}

fun buildPocketColors(isDark: Boolean, accent: String): PocketColors {
    val lightBase = PocketColors(
        isDark = false,
        paper50 = Color(0xFFFFFFFF),
        paper100 = Color(0xFFEEF2EE),
        paper200 = Color(0xFFE2E9E1),
        paper300 = Color(0xFFCFD9CE),
        ink950 = Color(0xFF06110E),
        ink900 = Color(0xFF0D1C18),
        ink800 = Color(0xFF1D322C),
        ink700 = Color(0xFF35514A),
        ink600 = Color(0xFF5D7A71),
        brand50 = Color(0xFFEAF6F1),
        brand100 = Color(0xFFCFEADB),
        brand200 = Color(0xFF9ED6BD),
        brand300 = Color(0xFF63BD9B),
        brand400 = Color(0xFF2F9E7D),
        brand500 = Color(0xFF12866A),
        brand600 = Color(0xFF0B6B54),
        brand700 = Color(0xFF0A5644),
        brand800 = Color(0xFF084335),
        amberGlow = Color(0xFFE39A2C),
        coral = Color(0xFFDC4C3F),
        coralSoft = Color(0xFFFBE9E7),
        mint = Color(0xFF23C395)
    )

    val darkBase = PocketColors(
        isDark = true,
        paper50 = Color(0xFF16211E),
        paper100 = Color(0xFF0B1310),
        paper200 = Color(0xFF1E2C27),
        paper300 = Color(0xFF2E4039),
        ink950 = Color(0xFF040907),
        ink900 = Color(0xFFEDF5F1),
        ink800 = Color(0xFFD8E5DF),
        ink700 = Color(0xFFB3C6BE),
        ink600 = Color(0xFF8BA39A),
        brand50 = Color(0xFF122A22),
        brand100 = Color(0xFF17362B),
        brand200 = Color(0xFF245040),
        brand300 = Color(0xFF3A7A61),
        brand400 = Color(0xFF58AD8B),
        brand500 = Color(0xFF79C8A8),
        brand600 = Color(0xFF1FB98C),
        brand700 = Color(0xFF86DCBB),
        brand800 = Color(0xFFA9E8D1),
        amberGlow = Color(0xFFF2B455),
        coral = Color(0xFFFF7A6C),
        coralSoft = Color(0xFF3A1F1C),
        mint = Color(0xFF4EE0B0)
    )

    val base = if (isDark) darkBase else lightBase
    return when (accent.lowercase()) {
        "indigo" -> if (!isDark) {
            base.copy(
                brand50 = Color(0xFFECEFFE),
                brand100 = Color(0xFFD9DFFC),
                brand200 = Color(0xFFB9C4F8),
                brand300 = Color(0xFF93A6F5),
                brand400 = Color(0xFF6B82EE),
                brand500 = Color(0xFF4A61DC),
                brand600 = Color(0xFF3B4CC4),
                brand700 = Color(0xFF303DA0),
                brand800 = Color(0xFF232D78),
                mint = Color(0xFF6B82EE)
            )
        } else {
            base.copy(
                brand50 = Color(0xFF171D33),
                brand100 = Color(0xFF1E2745),
                brand200 = Color(0xFF2C3A68),
                brand300 = Color(0xFF4A5F9E),
                brand400 = Color(0xFF7189E8),
                brand500 = Color(0xFF93A6F5),
                brand600 = Color(0xFF6F87EC),
                brand700 = Color(0xFFA9B8F8),
                brand800 = Color(0xFFC5D0FA),
                mint = Color(0xFF93A6F5)
            )
        }
        "rose" -> if (!isDark) {
            base.copy(
                brand50 = Color(0xFFFDEEF1),
                brand100 = Color(0xFFFBDAE0),
                brand200 = Color(0xFFF6BCC7),
                brand300 = Color(0xFFF2A1AE),
                brand400 = Color(0xFFE5758A),
                brand500 = Color(0xFFD1506A),
                brand600 = Color(0xFFB83A55),
                brand700 = Color(0xFF962E45),
                brand800 = Color(0xFF752235),
                mint = Color(0xFFE5758A)
            )
        } else {
            base.copy(
                brand50 = Color(0xFF331A20),
                brand100 = Color(0xFF43222A),
                brand200 = Color(0xFF663341),
                brand300 = Color(0xFF9C4D61),
                brand400 = Color(0xFFE07F94),
                brand500 = Color(0xFFF0A1B1),
                brand600 = Color(0xFFE2708A),
                brand700 = Color(0xFFF5B9C5),
                brand800 = Color(0xFFFAD1D9),
                mint = Color(0xFFF0A1B1)
            )
        }
        else -> base
    }
}
