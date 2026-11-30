package com.nandi.assistant.ui.theme

import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** What the person picked: follow the phone, or always light, or always dark. */
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** The choice is kept in a tiny preferences file so it is known before the first frame is drawn. */
object ThemePrefs {
    private const val FILE = "ui_prefs"
    private const val KEY = "theme_mode"

    fun load(context: Context): ThemeMode =
        ThemeMode.fromName(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
    }
}

fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && systemDark)

fun paletteFor(mode: ThemeMode, systemDark: Boolean): NandiPalette = if (isDark(mode, systemDark)) DarkPalette else LightPalette

private fun colorSchemeFor(p: NandiPalette) =
    if (p.dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = Color.White,
            secondary = p.accent, onSecondary = Color.White,
            background = p.background, onBackground = p.textPrimary,
            surface = p.surface, onSurface = p.textPrimary,
            surfaceVariant = p.surfaceElevated, onSurfaceVariant = p.textSecondary,
            surfaceTint = p.accent,
            surfaceContainerLowest = p.background, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
            surfaceContainerHigh = p.surfaceElevated, surfaceContainerHighest = p.surfaceElevated,
            primaryContainer = p.selectedBg, onPrimaryContainer = p.accent,
            secondaryContainer = p.selectedBg, onSecondaryContainer = p.accent,
            outline = p.outline, outlineVariant = p.outline,
            error = p.error, onError = Color.Black,
            errorContainer = Color(0xFF3A1A1A), onErrorContainer = p.error,
            inverseSurface = p.textPrimary, inverseOnSurface = p.background, inversePrimary = p.accentFill,
            scrim = Color.Black
        )
    } else {
        lightColorScheme(
            primary = p.accentFill, onPrimary = Color.White,
            secondary = p.accent, onSecondary = Color.White,
            background = p.background, onBackground = p.textPrimary,
            surface = p.surface, onSurface = p.textPrimary,
            surfaceVariant = p.surfaceElevated, onSurfaceVariant = p.textSecondary,
            surfaceTint = p.accent,
            surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
            surfaceContainerHigh = p.surfaceElevated, surfaceContainerHighest = p.surfaceElevated,
            primaryContainer = p.selectedBg, onPrimaryContainer = p.accent,
            secondaryContainer = p.selectedBg, onSecondaryContainer = p.accent,
            outline = p.outline, outlineVariant = p.outline,
            error = p.error, onError = Color.White,
            errorContainer = Color(0xFFFCE4E1), onErrorContainer = p.error,
            inverseSurface = p.textPrimary, inverseOnSurface = p.background, inversePrimary = p.accent,
            scrim = Color.Black
        )
    }

/** Every button: a slight corner, about 12% of the button height, instead of a full pill. */
val AppButtonShape = RoundedCornerShape(6.dp)

// Softer, rounder corners everywhere: text fields, menus and dialogs all read these.
private val NandiShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Paints the window behind Compose and the system bars to match the page, so no edge flashes the other theme. */
fun applyWindowColors(activity: Activity, palette: NandiPalette) {
    val window = activity.window
    window.setBackgroundDrawable(ColorDrawable(palette.background.toArgb()))
    @Suppress("DEPRECATION")
    window.statusBarColor = palette.background.toArgb()
    @Suppress("DEPRECATION")
    window.navigationBarColor = palette.background.toArgb()
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !palette.dark
        isAppearanceLightNavigationBars = !palette.dark
    }
}

@Composable
fun NandiTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    // The palette is written outside composition (here and when the person picks a mode), never while composing, so
    // every screen that read a colour is told to redraw. MainActivity sets it before the first frame.
    LaunchedEffect(mode, systemDark) {
        val wanted = paletteFor(mode, systemDark)
        if (ActivePalette.current !== wanted) ActivePalette.current = wanted
    }
    val palette = ActivePalette.current
    val view = LocalView.current
    SideEffect { (view.context as? Activity)?.let { applyWindowColors(it, palette) } }
    MaterialTheme(colorScheme = colorSchemeFor(palette), shapes = NandiShapes, content = content)
}
