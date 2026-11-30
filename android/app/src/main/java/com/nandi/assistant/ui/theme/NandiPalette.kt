package com.nandi.assistant.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Every colour the screens use, as one light set and one dark set. The Nandi* getters below read the palette that is active, so a page never needs to know
 * which theme it is in. [accent] is for text, icons and outlines, [accentFill] is for backgrounds that carry white text.
 */
@Immutable
class NandiPalette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val outline: Color,
    val fieldBackground: Color,
    val selectedBg: Color,
    val accent: Color,
    val accentFill: Color,
    val error: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

// Light: Nandi blue on a cold steel-grey page, near-black text.
val LightPalette = NandiPalette(
    dark = false,
    background = Color(0xFFEEF1F4),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE4E8ED),
    outline = Color(0xFFCDD4DC),
    fieldBackground = Color(0xFFE8ECF0),
    selectedBg = Color(0xFFE1E7FF),
    accent = Color(0xFF2F49D8),
    accentFill = Color(0xFF3D5AFE),
    error = Color(0xFFB3261E),
    textPrimary = Color(0xFF12151A),
    textSecondary = Color(0xFF444C58),
    textMuted = Color(0xFF5F6876)
)

// Dark: the same blue on a gunmetal page, soft off-white text.
val DarkPalette = NandiPalette(
    dark = true,
    background = Color(0xFF0C0E12),
    surface = Color(0xFF14171D),
    surfaceElevated = Color(0xFF1C2028),
    outline = Color(0xFF2B313B),
    fieldBackground = Color(0xFF171B22),
    selectedBg = Color(0xFF1A2040),
    accent = Color(0xFF8C9EFF),
    accentFill = Color(0xFF3D5AFE),
    error = Color(0xFFFF8A80),
    textPrimary = Color(0xFFECEFF3),
    textSecondary = Color(0xFFB4BCC8),
    textMuted = Color(0xFF8A93A1)
)

/** The palette in use. A snapshot state, so every screen that read a colour redraws when the theme changes. */
object ActivePalette {
    var current by mutableStateOf(LightPalette)
}

val NandiBackground: Color get() = ActivePalette.current.background
val NandiSurface: Color get() = ActivePalette.current.surface
val NandiSurfaceElevated: Color get() = ActivePalette.current.surfaceElevated
val NandiOutline: Color get() = ActivePalette.current.outline
val NandiFieldBackground: Color get() = ActivePalette.current.fieldBackground
val NandiSelectedBg: Color get() = ActivePalette.current.selectedBg
val NandiAccent: Color get() = ActivePalette.current.accent
val NandiAccentFill: Color get() = ActivePalette.current.accentFill
val NandiError: Color get() = ActivePalette.current.error
val NandiTextPrimary: Color get() = ActivePalette.current.textPrimary
val NandiTextSecondary: Color get() = ActivePalette.current.textSecondary
val NandiTextMuted: Color get() = ActivePalette.current.textMuted
