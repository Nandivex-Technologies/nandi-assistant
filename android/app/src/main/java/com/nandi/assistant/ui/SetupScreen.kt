package com.nandi.assistant.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.nandi.assistant.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.ui.components.NandiSecretField
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.home.ActivationCard
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary

fun hasMicPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** First-run setup: activation code, Gemini key and permissions on one page. Home replaces it once the required steps are done. */
@Composable
fun SetupScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val license by voice.license.collectAsStateWithLifecycle()
    val hasKey by voice.hasKey.collectAsStateWithLifecycle()
    val keyTest by voice.keyTest.collectAsStateWithLifecycle()
    var keyInput by remember { mutableStateOf("") }
    val allowed = license == LicenseState.ACTIVE || license == LicenseState.NOT_REQUIRED

    var showHelp by remember { mutableStateOf(false) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    val stepDone = if (step == 1) allowed else hasKey

    // Back goes to the previous step; on the first step it leaves the app, like any setup flow.
    BackHandler(enabled = step > 1) { step -= 1 }

    if (showHelp) KeyHelpDialog(onClose = { showHelp = false })

    PageColumn(modifier) {
        Spacer(Modifier.height(24.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Image(painterResource(R.drawable.nandi_emblem), contentDescription = "Nandi", modifier = Modifier.size(84.dp))
            Spacer(Modifier.height(12.dp))
            Text("Welcome to Nandi", color = NandiTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Your voice assistant. Let's set it up in 2 quick steps.", color = NandiTextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (i in 1..2) Box(Modifier.weight(1f).height(5.dp).background(if (i <= step) NandiAccentFill else NandiOutline, CircleShape))
        }
        Spacer(Modifier.height(6.dp))
        SettingsHint("Step $step of 2")
        Spacer(Modifier.height(14.dp))

        if (step == 1) StepCard(1, "Activation code", done = allowed) {
            if (allowed) SettingsHint("Code accepted. This phone is activated.") else ActivationCard(license, voice)
        }

        if (step == 2) StepCard(2, "Gemini API key", done = hasKey) {
            NandiSecretField(
                value = keyInput,
                onValueChange = { keyInput = it },
                placeholder = if (hasKey) "A key is saved. Paste a new one to replace it." else "Paste your key"
            )
            Spacer(Modifier.height(10.dp))
            Button(
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                enabled = keyInput.isNotBlank() && !keyTest.running,
                onClick = { voice.testAndSaveApiKey(keyInput) { keyInput = "" } }
            ) { Text(if (keyTest.running) "Checking..." else "Save") }
            TextButton(onClick = { showHelp = true }) { Text("How to get it", color = NandiAccentFill, fontWeight = FontWeight.SemiBold) }
            keyTest.message?.let {
                Spacer(Modifier.height(8.dp))
                SettingsHint(it)
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 1) OutlinedButton(shape = AppButtonShape, onClick = { step -= 1 }) { Text("Back") }
            if (step < 2) {
                Button(
                    shape = AppButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                    enabled = stepDone,
                    modifier = Modifier.weight(1f),
                    onClick = { step += 1 }
                ) { Text("Continue") }
            } else {
                SettingsHint("Nandi opens as soon as the key is saved.", Modifier.weight(1f).align(Alignment.CenterVertically))
            }
        }
    }
}

@Composable
private fun StepCard(number: Int, title: String, done: Boolean, content: @Composable () -> Unit) {
    PageCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).background(if (done) NandiAccentFill else NandiOutline, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(if (done) "✓" else "$number", color = if (done) Color.White else NandiTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text(title, color = NandiTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

/** Step by step, with pictures: where to get a free Gemini API key. Pictures have personal details covered. */
@Composable
private fun KeyHelpDialog(onClose: () -> Unit) {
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
