package com.nandi.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.ui.admin.AdminViewModel
import com.nandi.assistant.ui.admin.DocumentsTab
import com.nandi.assistant.ui.admin.SettingsTab
import com.nandi.assistant.ui.home.HomeBackground
import com.nandi.assistant.ui.home.HomeScreen
import com.nandi.assistant.update.UpdateState
import kotlinx.coroutines.launch

/**
 * The whole app: a slim top bar with the menu button, the left menu and the page chosen in it.
 * There is no PIN and nothing is hidden. Every page is one tap away in the menu.
 */
@Composable
fun NandiNavHost(voice: VoiceViewModel, isDarkTheme: Boolean, onToggleTheme: () -> Unit) {
    val admin: AdminViewModel = hiltViewModel()
    val settings by voice.settings.collectAsStateWithLifecycle()
    val update by voice.update.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(NavPage.HOME) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { admin.messages.collect { snackbar.showSnackbar(it) } }

    // Back closes the menu first, then returns to Home, then leaves the app.
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && page != NavPage.HOME) { page = NavPage.HOME }

    Box(Modifier.fillMaxSize()) {
    // The home gradient sits behind everything, including the top bar.
    if (page == NavPage.HOME) HomeBackground(isDarkTheme, Modifier.fillMaxSize())
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                AppDrawerContent(
                    selected = page,
                    assistantName = settings.assistantName,
                    updateBadge = update != UpdateState.Idle,
                    onSelect = { selected ->
                        page = selected
                        scope.launch { drawer.close() }
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                AppTopBar(
                    title = if (page == NavPage.HOME) "" else page.label,
                    onMenuClick = { scope.launch { drawer.open() } },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme
                )
            },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            val content = Modifier.padding(padding).fillMaxSize()
            when (page) {
                NavPage.HOME -> HomeScreen(
                    voice,
                    onOpenSettings = { page = NavPage.SETTINGS },
                    onOpenUpdate = { page = NavPage.UPDATE },
                    modifier = content
                )
                NavPage.KNOWLEDGE -> DocumentsTab(admin, content)
                NavPage.SETTINGS -> SettingsTab(voice, admin, content)
                NavPage.UPDATE -> UpdateScreen(voice, content)
                NavPage.ABOUT -> AboutScreen(content)
            }
        }
    }
    }
}
