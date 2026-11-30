package com.nandi.assistant.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.settings.ApiKeyFormat
import com.nandi.assistant.settings.AssistantOptions
import com.nandi.assistant.settings.MicSensitivity
import com.nandi.assistant.ui.VoiceViewModel
import com.nandi.assistant.ui.components.NandiDropdown
import com.nandi.assistant.ui.components.NandiTextField
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.components.ToggleCard
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiError

/** The Gemini key, voice options, session length and telemetry. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(voice: VoiceViewModel, admin: AdminViewModel, modifier: Modifier = Modifier) {
    val settings by voice.settings.collectAsStateWithLifecycle()
    val hasKey by voice.hasKey.collectAsStateWithLifecycle()
    val keyTest by voice.keyTest.collectAsStateWithLifecycle()
    var keyInput by remember { mutableStateOf("") }
    var keyError by remember { mutableStateOf<String?>(null) }

    PageColumn(modifier) {
        SettingsHeading("Gemini API key")
        NandiTextField(
            value = keyInput,
            onValueChange = { keyInput = it; keyError = null },
            placeholder = if (hasKey) "A key is saved. Paste a new one to replace it." else "Paste your key",
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            isError = keyError != null,
            supportingText = keyError
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                enabled = keyInput.isNotBlank(),
                onClick = {
                    keyError = when {
                        ApiKeyFormat.clean(keyInput) == null ->
                            "That does not look like a complete API key. Copy it again from Google AI Studio."
                        voice.saveApiKey(keyInput) -> { keyInput = ""; null }
                        else -> "The key looks fine, but this phone could not store it securely. Try again or restart the app."
                    }
                }
            ) { Text("Save key") }
            if (hasKey) {
                OutlinedButton(shape = AppButtonShape, enabled = !keyTest.running, onClick = voice::testApiKey) {
                    Text(if (keyTest.running) "Testing..." else "Test key")
                }
                OutlinedButton(shape = AppButtonShape, onClick = voice::removeApiKey) { Text("Remove", color = NandiError) }
            }
        }
        keyTest.message?.let {
            Spacer(Modifier.height(8.dp))
            SettingsHint(it)
        }

        SettingsHeading("Voice")
        NandiDropdown(AssistantOptions.voices.map { it.name to "${it.name} (${it.style})" }, settings.voiceName, voice::setVoice)
        SettingsHeading("Language")
        NandiDropdown(AssistantOptions.languages.map { it.code to it.label }, settings.languageCode, voice::setLanguage)
        SettingsHeading("Microphone sensitivity")
        NandiDropdown(
            MicSensitivity.entries.map { it.name to it.label },
            settings.micSensitivity.name,
            onSelect = { voice.setMicSensitivity(MicSensitivity.fromStoredValue(it)) }
        )
        // The model, conversation length and retrieval tuning are not shown: they stay at their stored values.
        Spacer(Modifier.height(22.dp))
        ToggleCard(
            title = "Include nearby text",
            hint = "Adds a little text from before and after each match so an answer is not cut off mid-topic.",
            checked = settings.nearbySections,
            onChange = voice::setNearbySections
        )
        Spacer(Modifier.height(10.dp))
        ToggleCard(
            title = "Barge-in",
            hint = "Talk over the assistant to interrupt it. Turn off if its voice echoes back on the speaker.",
            checked = settings.bargeInEnabled,
            onChange = voice::setBargeIn
        )
        Spacer(Modifier.height(10.dp))
        ToggleCard(
            title = "Send crash reports",
            hint = "Stack traces and simple counts only. Never questions, documents or the key.",
            checked = settings.telemetryEnabled,
            onChange = admin::setTelemetryEnabled
        )

        Spacer(Modifier.height(22.dp))
        OutlinedButton(shape = AppButtonShape, onClick = voice::onNewConversation) { Text("Clear conversation") }
        Spacer(Modifier.height(24.dp))
    }
}
