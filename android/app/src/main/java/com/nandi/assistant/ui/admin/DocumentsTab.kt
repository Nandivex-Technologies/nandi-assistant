package com.nandi.assistant.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.knowledge.store.Dataset
import com.nandi.assistant.knowledge.store.DatasetStatus
import com.nandi.assistant.ui.components.NandiCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** Some pickers report Markdown as a generic binary file, so that type is allowed and the file name decides. */
private val PICKER_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "text/plain",
    "text/markdown",
    "text/x-markdown",
    "application/octet-stream"
)

/** The Knowledge page: documents and pictures behind a two-way switch. Tapping an item opens it. */
@Composable
fun DocumentsTab(viewModel: AdminViewModel, modifier: Modifier = Modifier) {
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val images by viewModel.images.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    PageColumn(modifier) {
        Spacer(Modifier.height(12.dp))
        Switcher(listOf("Documents" to datasets.size, "Pictures" to images.size), tab) { tab = it }
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (fadeIn() + slideInHorizontally { side * it / 6 }) togetherWith fadeOut()
            },
            label = "knowledgeTab"
        ) { shown ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (shown == 0) DocumentList(viewModel, datasets) else ImagesSection(viewModel)
            }
        }
    }
}

@Composable
private fun DocumentList(viewModel: AdminViewModel, datasets: List<Dataset>) {
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addDocuments(listOf(uri))
    }
    val busy = datasets.any {
        it.status == DatasetStatus.EXTRACTING || it.status == DatasetStatus.EMBEDDING || it.status == DatasetStatus.QUEUED
    }

    if (datasets.isEmpty()) EmptyState(NandiIcons.Document, "No documents yet")
    datasets.forEach { dataset -> key(dataset.id) { DocumentCard(dataset) { viewModel.openDocument(dataset.id) } } }
    AddButton("Add document", NandiIcons.UploadFile, enabled = !busy && hasKey) { picker.launch(PICKER_TYPES) }
    if (!hasKey) SettingsHint(AdminViewModel.NO_KEY_MESSAGE, Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun DocumentCard(dataset: Dataset, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val failed = dataset.status == DatasetStatus.FAILED
    Row(
        Modifier.fillMaxWidth().clip(shape).background(NandiCard).border(BorderStroke(1.dp, NandiOutline), shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).background(NandiAccent.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(NandiIcons.Document, contentDescription = null, tint = NandiAccent, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                dataset.title, color = NandiTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (dataset.status == DatasetStatus.READY) "${dataset.type.label} · ${DatasetLabels.size(dataset.sizeBytes)}"
                else DatasetLabels.status(dataset),
                color = if (failed) NandiError else NandiTextMuted, fontSize = 12.sp, maxLines = 2
            )
            if (dataset.status == DatasetStatus.EXTRACTING) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
            if (dataset.status == DatasetStatus.EMBEDDING) {
                // Progress is measured once per batch; the bar glides to each new value and never runs ahead of it.
                val shown = animateFloatAsState(
                    dataset.progress.coerceIn(0f, 1f), ProgressIndicatorDefaults.ProgressAnimationSpec, label = "prepare"
                )
                LinearProgressIndicator(progress = { shown.value }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        Icon(NandiIcons.ChevronRight, contentDescription = null, tint = NandiTextMuted, modifier = Modifier.size(20.dp))
    }
}

/** The two-way switch at the top of the page, each side with how many it holds. */
@Composable
private fun Switcher(items: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().clip(shape).background(NandiCard).border(BorderStroke(1.dp, NandiOutline), shape).padding(4.dp)) {
        items.forEachIndexed { index, (label, count) ->
            val on = index == selected
            val fill by animateColorAsState(if (on) NandiAccentFill else Color.Transparent, label = "switcher")
            Text(
                "$label  $count",
                color = if (on) Color.White else NandiTextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(shape).background(fill).clickable { onSelect(index) }.padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
internal fun EmptyState(icon: ImageVector, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = NandiTextMuted, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text(text, color = NandiTextMuted, fontSize = 14.sp)
    }
}

@Composable
internal fun AddButton(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = AppButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = NandiAccentFill, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(50.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}
