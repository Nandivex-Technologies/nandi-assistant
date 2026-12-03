package com.nandi.assistant.ui.home

import com.nandi.assistant.ui.icons.NandiIcons
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.update.isRequired
import com.nandi.assistant.ui.VoiceViewModel
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary
import com.nandi.assistant.voice.session.VoiceState
import kotlinx.coroutines.delay

/** Good morning / afternoon / evening by the phone's clock, with the buyer's first name when the code carried one. */
private fun timeGreeting(name: String?): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val part = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val first = name?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() }
    return if (first != null) "$part, $first!" else part
}

/**
 * The home page: the assistant's name as a small caption, a big greeting (or the session
 * timer while a conversation runs), the live voice ribbon, one status line, and the round mic button at the bottom.
 * There is no transcript. The gradient behind it is drawn by the caller so it also sits under the top bar.
 */
@Composable
fun HomeScreen(
    viewModel: VoiceViewModel,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val license by viewModel.license.collectAsStateWithLifecycle()
    val ownerName by viewModel.ownerName.collectAsStateWithLifecycle()
    val level by viewModel.voiceLevel.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val updateRequired = update.isRequired

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Notifications are optional (the foreground service runs without them). The mic is not.
        if (result[Manifest.permission.RECORD_AUDIO] == true) viewModel.onMicTapped()
    }
    val onMicClick = {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted || state.isSessionActive) {
            viewModel.onMicTapped()
        } else {
            val wanted = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(wanted.toTypedArray())
        }
    }

    val allowed = license == LicenseState.ACTIVE || license == LicenseState.NOT_REQUIRED
    val sessionActive = state.isSessionActive
    var sessionStartMs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(sessionActive) { sessionStartMs = if (sessionActive) System.currentTimeMillis() else null }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val availableHeight = maxHeight
        val compact = availableHeight < 480.dp
        Column(
            Modifier.fillMaxSize().padding(bottom = 112.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(if (compact) 0.dp else availableHeight * 0.13f))
            Text(
                settings.assistantName,
                color = NandiTextMuted,
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(if (compact) 12.dp else 28.dp))
            when (state.voiceState) {
                VoiceState.IDLE, VoiceState.ERROR -> BigLine(timeGreeting(ownerName), compact)
                VoiceState.CONNECTING, VoiceState.RESETTING ->
                    BigLine(if (state.canSpeakEarly) "Go ahead, speak" else "Just a moment...", compact)
                VoiceState.LISTENING, VoiceState.PROCESSING, VoiceState.SPEAKING -> SessionTimer(sessionStartMs, compact)
            }
            VoiceRibbon(
                state.voiceState, { level },
                Modifier.widthIn(max = 900.dp).fillMaxWidth()
                    .height(if (compact) 80.dp else (availableHeight * 0.28f).coerceIn(160.dp, 270.dp))
            )

            when {
                updateRequired -> Unit
                !allowed -> Column(Modifier.padding(horizontal = 16.dp)) { ActivationCard(license, viewModel) }
                !hasKey -> NotSetUp(onOpenSettings)
                else -> {
                    StatusLine(state.voiceState, state.isMicMuted, state.errorMessage)
                    state.activeTool?.takeIf { state.voiceState != VoiceState.SPEAKING }?.let { ToolChip(it) }
                }
            }
            if (allowed && hasKey && state.errorMessage != null) {
                TextButton(onClick = viewModel::onDismissError) { Text("Dismiss", color = NandiAccent) }
            }

            Spacer(Modifier.height(if (compact) 12.dp else 28.dp))
            Box48 {
                if (sessionActive) {
                    IconButton(onClick = viewModel::onMuteToggled) {
                        Icon(
                            if (state.isMicMuted) NandiIcons.MicOff else NandiIcons.Mic,
                            contentDescription = if (state.isMicMuted) "Unmute" else "Mute",
                            tint = if (state.isMicMuted) NandiError else NandiTextSecondary
                        )
                    }
                }
            }
        }
        // Over the page, not in the scrolling column, so a pending update can never make Home taller.
        UpdatePill(
            update, onClick = onOpenUpdate,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
        )
        // Drawn before the mic button, so the mic stays on top and tappable while a picture is up.
        ImageOverlay(state.shownImage, onClose = viewModel::onCloseImage, modifier = Modifier.fillMaxSize())
        if (allowed && hasKey && !updateRequired) {
            MicButton(
                voiceState = state.voiceState,
                onClick = onMicClick,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)
            )
        }
    }
}

/** A fixed 48 dp slot, so the page does not jump when the mute button appears. */
@Composable
private fun Box48(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun BigLine(text: String, compact: Boolean) {
    Text(
        text = text,
        color = NandiTextPrimary,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Light),
        fontSize = if (compact) 24.sp else 30.sp,
        lineHeight = if (compact) 32.sp else 40.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 28.dp)
    )
}

/** Elapsed time for the active session, shown as m:ss. */
@Composable
private fun SessionTimer(sessionStartTimeMs: Long?, compact: Boolean) {
    var elapsedSeconds by remember(sessionStartTimeMs) { mutableLongStateOf(0L) }
    LaunchedEffect(sessionStartTimeMs) {
        val start = sessionStartTimeMs ?: return@LaunchedEffect
        while (true) {
            elapsedSeconds = (System.currentTimeMillis() - start) / 1000
            delay(1000)
        }
    }
    Text(
        text = "%d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60),
        color = NandiAccent,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Light),
        fontSize = if (compact) 28.sp else 36.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 28.dp)
    )
}

@Composable
private fun StatusLine(voiceState: VoiceState, micMuted: Boolean, errorMessage: String?) {
    val (label, color) = when {
        voiceState == VoiceState.ERROR -> (errorMessage ?: "Something went wrong") to NandiError
        voiceState == VoiceState.CONNECTING -> "Connecting... Tap the mic to cancel." to NandiTextSecondary
        voiceState == VoiceState.RESETTING -> "Refreshing the connection... Tap the mic to cancel." to NandiTextSecondary
        micMuted && voiceState == VoiceState.LISTENING -> "Your mic is muted." to NandiError
        voiceState == VoiceState.LISTENING -> "Listening..." to NandiAccent
        voiceState == VoiceState.PROCESSING -> "Thinking..." to NandiTextSecondary
        voiceState == VoiceState.SPEAKING -> "Speaking..." to NandiAccent
        else -> "Tap the mic to talk." to NandiTextSecondary
    }
    Text(
        text = label,
        color = color,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth(0.85f)
    )
}

/** Shows which tool the assistant is running, so a document lookup is visible and not only "thinking". */
@Composable
private fun ToolChip(name: String) {
    Row(
        Modifier.padding(top = 14.dp)
            .clip(RoundedCornerShape(50))
            .background(NandiAccent.copy(alpha = 0.16f))
            .border(BorderStroke(1.dp, NandiAccent.copy(alpha = 0.5f)), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NandiAccent)
        Spacer(Modifier.width(10.dp))
        Text(
            "Using: $name", color = NandiTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NotSetUp(onOpenSettings: () -> Unit) {
    Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Nandi is not set up yet. Add the Gemini API key in Settings and the documents in Knowledge.",
            color = NandiError,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Button(
            shape = AppButtonShape,
            colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
            onClick = onOpenSettings
        ) { Text("Open settings") }
    }
}
