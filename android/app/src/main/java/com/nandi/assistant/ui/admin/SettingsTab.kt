package com.nandi.assistant.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.settings.AssistantOptions
import com.nandi.assistant.settings.MicSensitivity
import com.nandi.assistant.ui.VoiceViewModel
import com.nandi.assistant.ui.components.ListActionRow
import com.nandi.assistant.ui.components.ListDropdownRow
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListSwitchRow
import com.nandi.assistant.ui.components.SectionLabel
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.components.NandiSecretField
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHint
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
    val savedKey = remember(hasKey, keyTest.message) { voice.savedKey().orEmpty() }
    var keyInput by remember(savedKey) { mutableStateOf(savedKey) }

    PageColumn(modifier) {
        SectionLabel("Gemini API key")
        NandiSecretField(
            value = keyInput,
            onValueChange = { keyInput = it },
            placeholder = "Paste your key"
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                enabled = keyInput.isNotBlank() && keyInput.trim() != savedKey && !keyTest.running,
                onClick = { voice.testAndSaveApiKey(keyInput) { } }
            ) { Text(if (keyTest.running) "Checking..." else "Save") }
            if (hasKey) {
                OutlinedButton(shape = AppButtonShape, enabled = !keyTest.running, onClick = voice::testApiKey) {
                    Text("Test saved key")
                }
                OutlinedButton(shape = AppButtonShape, onClick = voice::removeApiKey) { Text("Remove", color = NandiError) }
            }
        }
        keyTest.message?.let {
            Spacer(Modifier.height(8.dp))
            SettingsHint(it)
        }

        val libraryVoices by voice.libraryVoices.collectAsStateWithLifecycle()
        LaunchedEffect(settings.languageCode, hasKey) { voice.loadVoices(settings.languageCode) }
        val builtIn = AssistantOptions.voices.map { it.name to "${it.name} (${it.style})" }
        val extra = libraryVoices.filterNot { AssistantOptions.isApprovedVoice(it.id) }
            .map { it.id to if (it.detail.isEmpty()) it.name else "${it.name} (${it.detail})" }
        val saved = if ((builtIn + extra).none { it.first == settings.voiceName }) listOf(settings.voiceName to settings.voiceName) else emptyList()

        SectionLabel("Assistant")
        ListGroup {
            ListDropdownRow("Voice", saved + builtIn + extra, settings.voiceName, voice::setVoice)
            ListDropdownRow(
                "Thinking level",
                AssistantOptions.ThinkingLevel.entries.map { it.name to it.label },
                settings.thinkingLevel.name,
                onSelect = { voice.setThinkingLevel(AssistantOptions.ThinkingLevel.fromStoredValue(it)) }
            )
            ListDropdownRow("Language", AssistantOptions.languages.map { it.code to it.label }, settings.languageCode, voice::setLanguage)
            ListDropdownRow(
                "Microphone sensitivity",
                MicSensitivity.entries.map { it.name to it.label },
                settings.micSensitivity.name,
                onSelect = { voice.setMicSensitivity(MicSensitivity.fromStoredValue(it)) },
                showDivider = false
            )
        }
        // The model, conversation length and retrieval tuning are not shown: they stay at their stored values.

        SectionLabel("Behaviour")
        ListGroup {
            ListSwitchRow(
                "Include nearby text", settings.nearbySections, voice::setNearbySections,
                hint = "Adds a little text from before and after each match so an answer is not cut off mid-topic."
            )
            ListSwitchRow(
                "Barge-in", settings.bargeInEnabled, voice::setBargeIn,
                hint = "Talk over the assistant to interrupt it. Turn off if its voice echoes back on the speaker."
            )
            ListSwitchRow(
                "Send crash reports", settings.telemetryEnabled, admin::setTelemetryEnabled,
                hint = "Stack traces and simple counts only. Never questions, documents or the key.",
                showDivider = false
            )
        }

        Spacer(Modifier.height(16.dp))
        ListGroup {
            ListActionRow("Clear conversation", NandiIcons.Delete, color = NandiError, onClick = voice::onNewConversation)
        }
        Spacer(Modifier.height(24.dp))
    }
}
