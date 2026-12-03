package com.nandi.assistant

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nandi.assistant.ui.NandiNavHost
import com.nandi.assistant.ui.VoiceViewModel
import com.nandi.assistant.ui.theme.ActivePalette
import com.nandi.assistant.ui.theme.NandiBackground
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTheme
import com.nandi.assistant.ui.theme.ThemeMode
import com.nandi.assistant.ui.theme.ThemePrefs
import com.nandi.assistant.ui.theme.applyWindowColors
import com.nandi.assistant.ui.theme.isDark
import com.nandi.assistant.ui.theme.paletteFor
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: VoiceViewModel by viewModels()

    private fun systemIsDark() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Know the theme before the first frame so the window never flashes the other one.
        paletteFor(ThemePrefs.load(this), systemIsDark()).also {
            ActivePalette.current = it
            applyWindowColors(this, it)
        }
        // Full-screen: hide the status bar (clock, battery, notification icons). A swipe down from the top shows it briefly.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.load(this@MainActivity)) }
            NandiTheme(themeMode) {
                Surface(modifier = Modifier.fillMaxSize(), color = NandiBackground, contentColor = NandiTextPrimary) {
                    val dark = isDark(themeMode, isSystemInDarkTheme())
                    NandiNavHost(
                        voice = viewModel,
                        isDarkTheme = dark,
                        onToggleTheme = {
                            val mode = if (dark) ThemeMode.LIGHT else ThemeMode.DARK
                            themeMode = mode
                            ThemePrefs.save(this@MainActivity, mode)
                            ActivePalette.current = paletteFor(mode, systemIsDark())
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

}
