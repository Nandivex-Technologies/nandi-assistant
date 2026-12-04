package com.nandi.assistant.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val NandiColors = lightColorScheme(
    primary = NandiAccentFill, onPrimary = Color.White,
    secondary = NandiAccent, onSecondary = Color.White,
    background = NandiBackground, onBackground = NandiTextPrimary,
    surface = NandiSurface, onSurface = NandiTextPrimary,
    surfaceVariant = NandiSurfaceElevated, onSurfaceVariant = NandiTextSecondary,
    surfaceTint = NandiAccent,
    surfaceContainerLowest = NandiSurface, surfaceContainerLow = NandiSurface, surfaceContainer = NandiSurface,
    surfaceContainerHigh = NandiSurfaceElevated, surfaceContainerHighest = NandiSurfaceElevated,
    primaryContainer = NandiSelectedBg, onPrimaryContainer = NandiAccent,
    secondaryContainer = NandiSelectedBg, onSecondaryContainer = NandiAccent,
    outline = NandiOutline, outlineVariant = NandiOutline,
    error = NandiError, onError = Color.White,
    errorContainer = Color(0xFFF2D6D6), onErrorContainer = NandiError,
    inverseSurface = NandiTextPrimary, inverseOnSurface = NandiBackground, inversePrimary = NandiSelectedBg,
    scrim = Color.Black
)

/** Every button is a full pill, like the buttons on the NandiVex website. */
val AppButtonShape = RoundedCornerShape(50)

// Softer, rounder corners everywhere: text fields, menus and dialogs all read these.
private val NandiShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Paints the window behind Compose and the system bars to match the page, with dark icons on them. */
fun applyWindowColors(activity: Activity) {
    val window = activity.window
    window.setBackgroundDrawable(ColorDrawable(NandiBackground.toArgb()))
    @Suppress("DEPRECATION")
    window.statusBarColor = NandiBackground.toArgb()
    @Suppress("DEPRECATION")
    window.navigationBarColor = NandiBackground.toArgb()
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = true
        isAppearanceLightNavigationBars = true
    }
}

@Composable
fun NandiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NandiColors, shapes = NandiShapes, content = content)
}
