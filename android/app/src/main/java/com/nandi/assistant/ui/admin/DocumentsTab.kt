package com.nandi.assistant.ui.admin

import com.nandi.assistant.ui.icons.NandiIcons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.ListActionRow
import com.nandi.assistant.ui.components.ListDivider
import com.nandi.assistant.ui.components.ListEmptyRow
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.SectionLabel
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiSurfaceElevated
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary
import androidx.compose.ui.unit.sp

/**
 * Knowledge documents: one "Add document" button, a progress block while a file is being
 * read and prepared, and a list of cards with the document's name, an edit button (chunk by chunk) and a delete button.
 * PDF, Word (.docx), text and Markdown files can be added.
 */
/** Some pickers report Markdown as a generic binary file, so that type is allowed and the file name decides. */
private val PICKER_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "text/plain",
    "text/markdown",
    "text/x-markdown",
    "application/octet-stream"
)

@Composable
fun DocumentsTab(viewModel: AdminViewModel, modifier: Modifier = Modifier) {
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<Dataset?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addDocuments(listOf(uri))
    }
    val working = datasets.firstOrNull {
        it.status == DatasetStatus.EXTRACTING || it.status == DatasetStatus.EMBEDDING
    } ?: datasets.firstOrNull { it.status == DatasetStatus.QUEUED }

    PageColumn(modifier) {
        SectionLabel("Documents")
        if (working != null) {
            // Keyed, so the next document's bar starts at its own value instead of running back from the last one.
            key(working.id) { PreparingBlock(working) }
            Spacer(Modifier.height(12.dp))
        }
        ListGroup {
            if (datasets.isEmpty()) {
                ListEmptyRow("No documents yet.")
                ListDivider()
            }
            datasets.forEach { dataset ->
                DocumentRow(
                    dataset,
                    onEdit = { viewModel.startEdit(dataset) },
                    onRetry = { viewModel.retry(dataset) },
                    onDelete = { pendingDelete = dataset }
                )
                ListDivider()
            }
            ListActionRow("Add document", NandiIcons.UploadFile, enabled = working == null && hasKey) { picker.launch(PICKER_TYPES) }
        }
        if (!hasKey) {
            Spacer(Modifier.height(8.dp))
            SettingsHint(AdminViewModel.NO_KEY_MESSAGE, Modifier.padding(horizontal = 4.dp))
        }
        ImagesSection(viewModel)
    }

    val editing by viewModel.edit.collectAsStateWithLifecycle()
    editing?.let { state ->
        DocumentEditDialog(state, onSave = viewModel::saveEdit, onDismiss = viewModel::cancelEdit)
    }

    pendingDelete?.let { dataset ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Delete document?") },
            text = { Text("\"${dataset.title}\" will no longer be searchable by the assistant.") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(dataset); pendingDelete = null }) {
                    Text("Delete", color = NandiError)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

/** "Queued" until its turn comes, "Reading your document" while Gemini reads it, then a bar while the sections are embedded. */
@Composable
private fun PreparingBlock(dataset: Dataset) {
    if (dataset.status == DatasetStatus.EMBEDDING) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                DatasetLabels.working(dataset.status),
                style = MaterialTheme.typography.bodyMedium,
                color = NandiTextSecondary
            )
            Spacer(Modifier.height(6.dp))
            // Progress is measured once per batch; the bar glides to each new value and never runs ahead of it.
            val shown = animateFloatAsState(
                dataset.progress.coerceIn(0f, 1f), ProgressIndicatorDefaults.ProgressAnimationSpec, label = "prepare"
            )
            if (dataset.progress <= 0f) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { shown.value }, modifier = Modifier.fillMaxWidth())
            dataset.statusDetail?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = NandiTextMuted)
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    DatasetLabels.working(dataset.status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NandiTextSecondary
                )
                Text(
                    dataset.statusDetail?.takeIf { it.isNotBlank() }
                        ?: if (dataset.status == DatasetStatus.QUEUED) "Starts when the phone is online and free."
                        else "This can take a minute for long files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NandiTextMuted
                )
            }
        }
    }
}

@Composable
private fun DocumentRow(dataset: Dataset, onEdit: () -> Unit, onRetry: () -> Unit, onDelete: () -> Unit) {
    val failed = dataset.status == DatasetStatus.FAILED
    val waiting = dataset.status == DatasetStatus.WAITING_FOR_NETWORK
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(NandiIcons.Document, contentDescription = null, tint = NandiAccent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(dataset.title, color = NandiTextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 2)
            if (dataset.status == DatasetStatus.READY) {
                IconButton(onClick = onEdit) {
                    Icon(NandiIcons.Edit, contentDescription = "Edit ${dataset.title}", tint = NandiTextMuted)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(NandiIcons.Delete, contentDescription = "Delete ${dataset.title}", tint = NandiError)
            }
        }
        // A finished document shows only its name. A problem needs a line of explanation.
        if (failed || waiting) {
            Text(
                DatasetLabels.status(dataset),
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) NandiError else NandiTextMuted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            if (failed) TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}
