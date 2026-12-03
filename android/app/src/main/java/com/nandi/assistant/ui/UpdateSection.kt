package com.nandi.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary
import com.nandi.assistant.update.AppVersion
import com.nandi.assistant.update.ReleaseNote
import com.nandi.assistant.update.UpdateState
import com.nandi.assistant.update.isRequired
import com.nandi.assistant.update.pendingRelease

/**
 * The update card on the About page: whether a newer build is waiting, its size and notes, the progress, and the
 * button for the next step (update, install, or try again). When nothing is waiting it says so and can look again.
 * The installed version is not repeated here: the About page lists it just below.
 */
@Composable
fun UpdateSection(viewModel: VoiceViewModel) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val release = state.pendingRelease

    PageCard {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (release == null) {
                Text("You are up to date", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(shape = AppButtonShape, onClick = viewModel::onCheckUpdates) { Text("Check for updates") }
                return@Column
            }
            Text(
                if (state.isRequired) "Please update to keep using Nandi" else "A new version is ready",
                style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center
            )
            val size = if (release.apkBytes > 0) ", ${(release.apkBytes / (1024 * 1024)).coerceAtLeast(1)} MB" else ""
            Text("Version ${release.versionName}$size", fontSize = 12.sp, color = NandiTextMuted)
            if (release.notes.isNotBlank()) {
                Text(release.notes, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
            }
            when (val s = state) {
                is UpdateState.Downloading ->
                    LinearProgressIndicator(progress = { s.fraction }, modifier = Modifier.fillMaxWidth())
                is UpdateState.Failed -> Text(
                    s.message, color = NandiError, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
                )
                else -> Unit
            }
            if (state !is UpdateState.Downloading) {
                Button(shape = AppButtonShape, onClick = viewModel::onUpdateTapped) {
                    Text(
                        when (state) {
                            is UpdateState.Ready -> "Install"
                            is UpdateState.Failed -> "Try again"
                            else -> "Download"
                        }
                    )
                }
            }
        }
    }
}

/** One card per released version, newest first, saying what it brought and whether it is installed or still to come. */
@Composable
fun ReleaseHistory(viewModel: VoiceViewModel, installed: String) {
    val history by viewModel.releaseHistory.collectAsStateWithLifecycle()
    val installedCode = remember(installed) { AppVersion.codeOf(installed) }
    if (history.isEmpty()) return
    SettingsHeading("What's new")
    history.forEach { note ->
        val status = when {
            installedCode == null -> null
            note.versionCode == installedCode -> "Installed"
            note.versionCode > installedCode -> "New"
            else -> null
        }
        PageCard(Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Version ${note.versionName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (status != null) Text(status, fontSize = 12.sp, color = if (status == "New") NandiAccent else NandiTextMuted)
            }
            if (note.date.isNotEmpty()) Text(note.date, fontSize = 12.sp, color = NandiTextMuted)
            if (note.notes.isNotBlank()) {
                Text(
                    note.notes, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
