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

// Light: the NandiVex purple on a soft lavender page, as on the website and web apps.
val LightPalette = NandiPalette(
    dark = false,
    background = Color(0xFFF7F3FD),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEDE3FB),
    outline = Color(0xFFE6DEF2),
    fieldBackground = Color(0xFFF7F3FD),
    selectedBg = Color(0xFFEDE3FB),
    accent = Color(0xFF7A3CE0),
    accentFill = Color(0xFF7A3CE0),
    error = Color(0xFFB3261E),
    textPrimary = Color(0xFF1B1426),
    textSecondary = Color(0xFF4A4258),
    textMuted = Color(0xFF655C75)
)

// Dark: the same purple on a soft violet dusk, deliberately not near-black.
val DarkPalette = NandiPalette(
    dark = true,
    background = Color(0xFF251C3F),
    surface = Color(0xFF312651),
    surfaceElevated = Color(0xFF3C3061),
    outline = Color(0xFF52437D),
    fieldBackground = Color(0xFF312651),
    selectedBg = Color(0xFF463472),
    accent = Color(0xFFC9A0FF),
    accentFill = Color(0xFF7A3CE0),
    error = Color(0xFFFF8A80),
    textPrimary = Color(0xFFF3EEFB),
    textSecondary = Color(0xFFD3CBE2),
    textMuted = Color(0xFFB1A7C6)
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
