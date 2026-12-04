package com.nandi.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.unit.IntOffset
import com.nandi.assistant.ui.admin.DocumentScreen
import com.nandi.assistant.ui.admin.PictureScreen
import com.nandi.assistant.ui.home.AppBackground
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
import com.nandi.assistant.ui.home.HomeScreen
import com.nandi.assistant.update.UpdateState
import kotlinx.coroutines.launch

/**
 * The whole app: a slim top bar with the menu button, the left menu and the page chosen in it.
 * There is no PIN and nothing is hidden. Every page is one tap away in the menu.
 */
@Composable
fun NandiNavHost(voice: VoiceViewModel) {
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
            // Needed to route replies to Bluetooth earphones.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.BLUETOOTH_CONNECT)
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

    val document by admin.document.collectAsStateWithLifecycle()
    val picture by admin.openPicture.collectAsStateWithLifecycle()
    // An opened document or picture covers the whole page, with its own bar.
    val detail: Detail? = document?.let { Detail.Document(it.id) } ?: picture?.let { Detail.Picture(it) }
    LaunchedEffect(needsSetup) { if (needsSetup) { admin.closeDocument(); admin.closePicture() } }
    val saved = rememberSaveableStateHolder()

    // Back closes the menu first, then returns to Home, then leaves the app. An opened item handles its own back.
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && detail == null && page != NavPage.HOME) { page = NavPage.HOME }

    Box(Modifier.fillMaxSize()) {
    // The moving gradient sits behind everything, on every page.
    AppBackground(Modifier.fillMaxSize())
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !needsSetup && detail == null,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.fillMaxWidth(0.75f)) {
                AppDrawerContent(
                    selected = page,
                    assistantName = settings.assistantName,
                    updateBadge = update != UpdateState.Idle,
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
            snackbarHost = { SnackbarHost(snackbar) },
            // The top bars keep their own room under the hidden status bar, so the page adds none at the top.
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        ) { padding ->
            // Opening an item slides it in from the right; closing it slides back.
            AnimatedContent(
                targetState = detail,
                modifier = Modifier.padding(padding).fillMaxSize(),
                transitionSpec = { pageTransition(if (targetState != null) 1 else -1, vertical = false) },
                label = "detail"
            ) { open ->
                when (open) {
                    is Detail.Document -> {
                        // Kept while the screen slides away, when the state is already cleared.
                        val last = remember { arrayOfNulls<AdminViewModel.DocumentState>(1) }
                        document?.takeIf { it.id == open.id }?.let { last[0] = it }
                        last[0]?.let { DocumentScreen(admin, it, Modifier.fillMaxSize()) }
                    }
                    is Detail.Picture -> PictureScreen(admin, open.id, Modifier.fillMaxSize())
                    null -> saved.SaveableStateProvider("pages") {
                        Column(Modifier.fillMaxSize()) {
                            if (!needsSetup) AppTopBar(
                                title = if (page == NavPage.HOME) "" else page.label,
                                onMenuClick = { scope.launch { drawer.open() } }
                            )
                            // Each page rises into place as the one before it fades out.
                            AnimatedContent(
                                targetState = page,
                                modifier = Modifier.weight(1f),
                                transitionSpec = { pageTransition(1, vertical = true) },
                                label = "page"
                            ) { shown ->
                                val content = Modifier.fillMaxSize()
                                when (shown) {
                                    NavPage.HOME -> if (needsSetup) SetupScreen(voice, content) else HomeScreen(
                                        voice,
                                        onOpenSettings = { page = NavPage.SETTINGS },
                                        onOpenUpdate = { page = NavPage.ABOUT },
                                        modifier = content
                                    )
                                    NavPage.KNOWLEDGE -> DocumentsTab(admin, content)
                                    NavPage.SETTINGS -> SettingsTab(voice, admin, content)
                                    NavPage.HELP -> HelpScreen(voice, content)
                                    NavPage.LEGAL -> LegalScreen(content)
                                    NavPage.ABOUT -> AboutScreen(voice, content)
                                    NavPage.PROFILE -> ProfileScreen(voice, content)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** What can be opened on top of a page. */
private sealed interface Detail {
    data class Document(val id: Long) : Detail
    data class Picture(val id: Long) : Detail
}

/**
 * The old screen leaves quickly and the new one arrives just after, so two see-through screens never lie on top of
 * each other. [direction] is 1 going forward and -1 going back.
 */
private fun pageTransition(direction: Int, vertical: Boolean): ContentTransform {
    val spec = tween<IntOffset>(320, delayMillis = 90)
    val enter = fadeIn(tween(260, delayMillis = 90)) +
        if (vertical) slideInVertically(spec) { it / 14 } else slideInHorizontally(spec) { direction * it / 4 }
    return enter togetherWith fadeOut(tween(90))
}
