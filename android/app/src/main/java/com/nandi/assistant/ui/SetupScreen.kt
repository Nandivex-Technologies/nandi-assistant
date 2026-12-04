package com.nandi.assistant.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListRow
import com.nandi.assistant.ui.components.NandiSecretField
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.components.SquareButton
import com.nandi.assistant.ui.home.ActivationCard
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary

fun hasMicPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * First-run setup in two steps, activation code and then the Gemini key. Each step is one title, one card and one main
 * button. Home replaces it once both are done.
 */
@Composable
fun SetupScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    val license by voice.license.collectAsStateWithLifecycle()
    val hasKey by voice.hasKey.collectAsStateWithLifecycle()
    val keyTest by voice.keyTest.collectAsStateWithLifecycle()
    var keyInput by remember { mutableStateOf("") }
    val allowed = license == LicenseState.ACTIVE || license == LicenseState.NOT_REQUIRED

    var showHelp by remember { mutableStateOf(false) }
    var reporting by rememberSaveable { mutableStateOf(false) }
    var step by rememberSaveable { mutableIntStateOf(1) }

    // An accepted code leads straight on to the key. Coming back to step 1 afterwards stays there.
    LaunchedEffect(allowed) { step = if (allowed) 2 else 1 }
    // Back goes to the previous step; on the first step it leaves the app, like any setup flow.
    BackHandler(enabled = step > 1) { step = 1 }

    if (showHelp) KeyHelpDialog(onClose = { showHelp = false })
    if (reporting) BugReportDialog(voice, onClose = { reporting = false })

    PageColumn(modifier.imePadding()) {
        Row(Modifier.padding(top = 44.dp).fillMaxWidth().height(AppTopBarHeight), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp)) {
                if (step > 1) SquareButton(NandiIcons.ArrowBack, "Back") { step = 1 }
            }
            StepDots(step, Modifier.weight(1f))
            Spacer(Modifier.size(40.dp))
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(320)) { it / 4 * direction } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(220)) { -it / 4 * direction } + fadeOut(tween(160)))
            },
            label = "setup step"
        ) { shown ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(36.dp))
                Image(painterResource(R.drawable.nandi_emblem), contentDescription = BrandConfig.ASSISTANT_NAME, modifier = Modifier.size(88.dp))
                Spacer(Modifier.height(20.dp))
                Text(
                    if (shown == 1) "Activate Nandi" else "Add your Gemini key",
                    color = NandiTextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (shown == 1) "Enter the code from your email." else "It stays on this phone.",
                    color = NandiTextMuted, fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))

                if (shown == 1) {
                    PageCard {
                        if (allowed) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(NandiIcons.Check, contentDescription = null, tint = NandiAccent, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("This phone is activated", color = NandiTextPrimary, fontSize = 15.sp)
                            }
                            SetupButton("Continue", onClick = { step = 2 })
                        } else {
                            ActivationCard(license, voice)
                        }
                    }
                } else {
                    PageCard {
                        NandiSecretField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            placeholder = if (hasKey) "Paste a new key" else "Paste your key"
                        )
                        keyTest.message?.let {
                            Spacer(Modifier.height(8.dp))
                            SettingsHint(it)
                        }
                        Spacer(Modifier.height(14.dp))
                        SetupButton(
                            "Save and start",
                            enabled = keyInput.isNotBlank(),
                            busy = keyTest.running,
                            onClick = { voice.testAndSaveApiKey(keyInput) { keyInput = "" } }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    ListGroup { ListRow("How to get a free key", showDivider = false, onClick = { showHelp = true }) }
                }
            }
        }

        // The menu is closed during setup, so someone stuck here can still send the bug report form.
        TextButton(onClick = { reporting = true }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp)) {
            Text("Need help? Report a problem", color = NandiAccent, fontSize = 14.sp)
        }

        Spacer(Modifier.height(12.dp))
        Text(
            BrandConfig.DEVELOPED_BY, color = NandiTextMuted, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
    }
}

/** Where the person is in the setup: the current step is a short bar, the others are dots. */
@Composable
private fun StepDots(step: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = "Step $step of 2" }, horizontalArrangement = Arrangement.Center) {
        for (i in 1..2) {
            val width by animateDpAsState(if (i == step) 28.dp else 8.dp, label = "step dot")
            Box(
                Modifier.padding(horizontal = 3.dp).size(width, 8.dp)
                    .background(if (i <= step) NandiAccentFill else NandiOutline, CircleShape)
            )
        }
    }
}

/** The one main button of a setup step. While [busy] it shows a spinner and cannot be tapped again. */
@Composable
internal fun SetupButton(text: String, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Button(
        shape = AppButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        onClick = onClick
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = NandiAccent, strokeWidth = 2.5.dp)
        else Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Step by step, with pictures: where to get a free Gemini API key. Pictures have personal details covered. */
@Composable
internal fun KeyHelpDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    // Small button pictures are shown at a fixed small height so they are not blown up; screens fill the width.
    val smallHeight = mapOf(R.drawable.key_step_1 to 52.dp, R.drawable.key_step_4 to 84.dp, R.drawable.key_step_5 to 44.dp)
    val steps = listOf(
        "Open Google AI Studio with the button below and tap Get started." to R.drawable.key_step_1,
        "Sign in with your Google account." to null,
        "Tick the first box and tap Continue." to R.drawable.key_step_3,
        "Tap the key icon on the left." to R.drawable.key_step_4,
        "Tap Create API key." to R.drawable.key_step_5,
        "Keep the name, pick a project and tap Create key." to R.drawable.key_step_6,
        "Tap your new key, then tap Copy key." to R.drawable.key_step_8,
        "Come back to Nandi, paste the key in the box and tap Save." to null
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("How to get your key", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                steps.forEachIndexed { index, (text, picture) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${index + 1}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                            Text(text, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                        if (picture != null) {
                            val small = smallHeight[picture]
                            Image(
                                painterResource(picture),
                                contentDescription = "Step ${index + 1}",
                                contentScale = if (small != null) ContentScale.Fit else ContentScale.FillWidth,
                                alignment = Alignment.CenterStart,
                                modifier = (if (small != null) Modifier.height(small) else Modifier.fillMaxWidth()).clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
                Text("The key is free to create. It stays on this phone and goes only to Google, never to NandiVex.", fontSize = 13.sp, color = NandiTextMuted, lineHeight = 18.sp)
            }
        },
        confirmButton = {
            Button(
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
            ) { Text("Open Google AI Studio") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
