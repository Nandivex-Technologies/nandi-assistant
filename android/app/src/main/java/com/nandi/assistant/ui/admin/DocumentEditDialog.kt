package com.nandi.assistant.ui.admin

import com.nandi.assistant.ui.icons.NandiIcons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nandi.assistant.knowledge.store.DocumentEditor
import com.nandi.assistant.ui.components.nandiTextFieldColors

/**
 * Edit form for one document: the title, then every chunk as its own box so the person can read
 * how the document was cut, fix a chunk, delete it or add one. Unchanged chunks keep their embeddings on save.
 */
@Composable
fun DocumentEditDialog(
    state: AdminViewModel.EditState,
    onSave: (title: String, blocks: List<DocumentEditor.Block>) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(state.id) { mutableStateOf(state.title) }
    val original = remember(state.id) { state.blocks.map { it.text.trim() } }
    val blocks = remember(state.id) { mutableStateListOf<DocumentEditor.Block>().apply { addAll(state.blocks) } }
    val changed = blocks.count { it.originalIndex == null || it.text.trim() !in original }
    val saving = state.saving

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text("Edit document") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                    colors = nandiTextFieldColors(),
                    label = { Text("Title") }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "${blocks.size} chunks, $changed changed. Only changed chunks are re-embedded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                blocks.forEachIndexed { index, block ->
                    Spacer(Modifier.height(8.dp))
                    val edited = block.originalIndex == null || block.text.trim() !in original
                    OutlinedTextField(
                        value = block.text,
                        onValueChange = { blocks[index] = block.copy(text = it) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving,
                        colors = nandiTextFieldColors(),
                        label = { Text("Chunk ${index + 1}" + if (edited) " (edited)" else "") },
                        trailingIcon = {
                            IconButton(onClick = { blocks.removeAt(index) }, enabled = !saving) {
                                Icon(NandiIcons.Delete, contentDescription = "Delete chunk ${index + 1}")
                            }
                        }
                    )
                }
                TextButton(onClick = { blocks.add(DocumentEditor.Block(null, "")) }, enabled = !saving) { Text("Add chunk") }
                state.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (saving) {
                    Spacer(Modifier.height(12.dp))
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, blocks.toList()) },
                enabled = !saving && title.isNotBlank() && blocks.any { it.text.isNotBlank() }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}
