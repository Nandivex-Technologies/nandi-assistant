package com.nandi.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.update.isRequired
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
    val context = LocalContext.current
    val license by voice.license.collectAsStateWithLifecycle()
    val hasKey by voice.hasKey.collectAsStateWithLifecycle()
    val profile by voice.profile.collectAsStateWithLifecycle()
    val ownerName by voice.ownerName.collectAsStateWithLifecycle()
    var micGranted by remember { mutableStateOf(hasMicPermission(context)) }
    // Coming back from the system settings after granting the microphone there.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) micGranted = hasMicPermission(context) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Ask for the microphone (and notifications) as soon as the app opens, not only when setup reaches that step.
    val openingPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        micGranted = hasMicPermission(context)
    }
    LaunchedEffect(Unit) {
        val wanted = buildList {
            if (!hasMicPermission(context)) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (wanted.isNotEmpty()) openingPermissions.launch(wanted.toTypedArray())
    }
    val licensed = license ==LicenseState.ACTIVE || license == LicenseState.NOT_REQUIRED
    val needsSetup = !update.isRequired && !(licensed && hasKey)

    LaunchedEffect(Unit) { admin.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { voice.activated.collect { snackbar.showSnackbar("Code accepted. Nandi is activated on this phone.") } }

    // While setup is unfinished nothing else is reachable: no menu, no other page.
    LaunchedEffect(needsSetup) { if (needsSetup) { page = NavPage.HOME; drawer.snapTo(DrawerValue.Closed) } }

    // Back closes the menu first, then returns to Home, then leaves the app.
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && page != NavPage.HOME) { page = NavPage.HOME }

    Box(Modifier.fillMaxSize()) {
    // The home gradient sits behind everything, including the top bar.
    if (page == NavPage.HOME) HomeBackground(isDarkTheme, Modifier.fillMaxSize())
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !needsSetup,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.fillMaxWidth(0.75f)) {
                AppDrawerContent(
                    selected = page,
                    assistantName = settings.assistantName,
                    updateBadge = update != UpdateState.Idle,
                    drawerOpen = drawer.isOpen,
                    profile = profile,
                    ownerName = ownerName,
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
                if (!needsSetup) AppTopBar(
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
                NavPage.HOME -> if (needsSetup) SetupScreen(voice, content) else HomeScreen(
                    voice,
                    onOpenSettings = { page = NavPage.SETTINGS },
                    onOpenUpdate = { page = NavPage.ABOUT },
                    modifier = content
                )
                NavPage.KNOWLEDGE -> DocumentsTab(admin, content)
                NavPage.SETTINGS -> SettingsTab(voice, admin, content)
                NavPage.LEGAL -> LegalScreen(content)
                NavPage.ABOUT -> AboutScreen(voice, content)
                NavPage.PROFILE -> ProfileScreen(voice, content)
            }
        }
    }
    }
}
