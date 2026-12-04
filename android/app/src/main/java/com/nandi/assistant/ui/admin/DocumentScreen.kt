package com.nandi.assistant.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.knowledge.store.DocumentEditor
import com.nandi.assistant.ui.components.Chip
import com.nandi.assistant.ui.components.ConfirmDialog
import com.nandi.assistant.ui.components.DetailTopBar
import com.nandi.assistant.ui.components.MarkdownText
import com.nandi.assistant.ui.components.NandiCard
import com.nandi.assistant.ui.components.SquareButton
import com.nandi.assistant.ui.components.nandiTextFieldColors
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary

/** One opened document: shown rendered for reading, with its raw text only while it is being edited. */
@Composable
fun DocumentScreen(viewModel: AdminViewModel, state: AdminViewModel.DocumentState, modifier: Modifier = Modifier) {
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val dataset = datasets.firstOrNull { it.id == state.id }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(state.id, dataset?.status, state.blocks == null) {
        if (dataset?.status == DatasetStatus.READY && state.blocks == null) viewModel.loadDocument(state.id)
    }
    BackHandler(onBack = viewModel::closeDocument)

    Crossfade(state.editing, modifier = modifier, label = "documentMode") { editing ->
        if (editing && state.blocks != null) Editor(viewModel, state, state.blocks)
        else Reader(viewModel, state, dataset, onDelete = { confirmDelete = true })
    }

    if (confirmDelete && dataset != null) {
        ConfirmDialog(
            "Delete document?", "\"${dataset.title}\" will be removed from this phone.", "Delete",
            onConfirm = {
                confirmDelete = false
                viewModel.delete(dataset)
                viewModel.closeDocument()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Reader(viewModel: AdminViewModel, state: AdminViewModel.DocumentState, dataset: Dataset?, onDelete: () -> Unit) {
    val sections = remember(state.blocks) { state.blocks?.let(DocumentPreview::sections) }
    Column(Modifier.fillMaxSize()) {
        DetailTopBar(onBack = viewModel::closeDocument) {
            if (state.blocks != null) SquareButton(NandiIcons.Edit, "Edit document") { viewModel.setEditing(true) }
            if (dataset != null) SquareButton(NandiIcons.Delete, "Delete document", NandiError, onDelete)
        }
        if (dataset == null) return@Column
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Heading(dataset) }
            when {
                dataset.status != DatasetStatus.READY -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            DatasetLabels.status(dataset), fontSize = 14.sp,
                            color = if (dataset.status == DatasetStatus.FAILED) NandiError else NandiTextMuted
                        )
                        if (dataset.status == DatasetStatus.FAILED) {
                            OutlinedButton(shape = AppButtonShape, onClick = { viewModel.retry(dataset) }) { Text("Try again") }
                        }
                    }
                }
                sections == null -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                else -> items(sections) { section ->
                    SectionCard {
                        section.heading?.let {
                            Text(it, color = NandiAccent, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                        MarkdownText(section.text)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Heading(dataset: Dataset) {
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(dataset.title, color = NandiTextPrimary, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DatasetLabels.details(dataset).split(", ").forEach { Chip(it) }
        }
    }
}

/** One editable chunk with a key that stays with it when others are removed. */
private data class Draft(val key: Int, val block: DocumentEditor.Block)

@Composable
private fun Editor(viewModel: AdminViewModel, state: AdminViewModel.DocumentState, original: List<DocumentEditor.Block>) {
    var title by remember(state.id) { mutableStateOf(state.title) }
    val drafts = remember(state.id) {
        mutableStateListOf<Draft>().apply { addAll(original.mapIndexed { index, block -> Draft(index, block) }) }
    }
    var nextKey by remember(state.id) { mutableIntStateOf(original.size) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val saving = state.saving
    val changed = title != state.title || drafts.map { it.block } != original
    val leave = { if (changed) confirmDiscard = true else viewModel.setEditing(false) }
    BackHandler { leave() }

    Column(Modifier.fillMaxSize().imePadding()) {
        DetailTopBar(onBack = { leave() }, backIcon = NandiIcons.Close, backLabel = "Stop editing") {
            if (saving) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Button(
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
                enabled = !saving && changed && title.isNotBlank() && drafts.any { it.block.text.isNotBlank() },
                onClick = { viewModel.saveEdit(title, drafts.map { it.block }) }
            ) { Text("Save") }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, enabled = !saving, colors = nandiTextFieldColors(), label = { Text("Title") }
                )
                state.error?.let { Text(it, color = NandiError, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
            itemsIndexed(drafts, key = { _, draft -> draft.key }) { index, draft ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Section ${index + 1}", color = NandiTextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { drafts.remove(draft) }, enabled = !saving, modifier = Modifier.size(32.dp)) {
                            Icon(
                                NandiIcons.Delete, contentDescription = "Delete section ${index + 1}",
                                tint = NandiError, modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft.block.text,
                        onValueChange = { drafts[index] = draft.copy(block = draft.block.copy(text = it)) },
                        modifier = Modifier.fillMaxWidth(), enabled = !saving, colors = nandiTextFieldColors(),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)
                    )
                }
            }
            item {
                TextButton(onClick = { drafts.add(Draft(nextKey++, DocumentEditor.Block(null, ""))) }, enabled = !saving) {
                    Text("Add section")
                }
            }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            "Discard changes?", "Your edits have not been saved.", "Discard",
            onConfirm = {
                confirmDiscard = false
                viewModel.setEditing(false)
            },
            onDismiss = { confirmDiscard = false }
        )
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(NandiCard).border(BorderStroke(1.dp, NandiOutline), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}
