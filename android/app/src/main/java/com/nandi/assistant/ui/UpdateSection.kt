package com.nandi.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.update.UpdateState
import com.nandi.assistant.update.isRequired
import com.nandi.assistant.update.pendingRelease

/**
 * The update card on the About page: when nothing is waiting it says so and can look again. When a newer build is
 * waiting it shows its version and size, the progress, and the button for the next step (download, install, or try
 * again). What the release brought is listed under "What's new" on the same page.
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("You are up to date", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    OutlinedButton(shape = AppButtonShape, onClick = viewModel::onCheckUpdates) { Text("Check") }
                }
                return@Column
            }
            Text(
                if (state.isRequired) "Please update to keep using Nandi" else "A new version is ready",
                style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center
            )
            val size = if (release.apkBytes > 0) ", ${(release.apkBytes / (1024 * 1024)).coerceAtLeast(1)} MB" else ""
            Text("Version ${release.versionName}$size", fontSize = 12.sp, color = NandiTextMuted)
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

