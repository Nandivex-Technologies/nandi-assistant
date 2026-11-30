package com.nandi.assistant.ui.admin

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.knowledge.images.ImageLibrary
import com.nandi.assistant.knowledge.store.LibraryImage
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.components.nandiTextFieldColors
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiSurfaceElevated
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pictures the assistant can show. Each has a title and a description. When the user asks to see something, the
 * assistant matches the request against the descriptions and puts the best picture on the screen.
 */
@Composable
fun ImagesSection(viewModel: AdminViewModel) {
    val images by viewModel.images.collectAsStateWithLifecycle()
    val newImage by viewModel.newImage.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<LibraryImage?>(null) }
    var pendingDelete by remember { mutableStateOf<LibraryImage?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.pickedImage(uri)
    }

    Spacer(Modifier.height(24.dp))
    SettingsHeading("Pictures")
    SettingsHint("Add a picture with a short description. When someone asks to see it, Nandi shows it on screen.")
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        shape = AppButtonShape,
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    ) {
        Icon(NandiIcons.Image, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Add picture")
    }
    Spacer(Modifier.height(12.dp))
    if (images.isEmpty()) {
        SettingsHint("No pictures yet.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            images.forEach { image ->
                ImageCard(
                    image, viewModel.imageFile(image.id),
                    onToggle = { viewModel.setImageEnabled(image, it) },
                    onEdit = { editing = image },
                    onDelete = { pendingDelete = image }
                )
            }
        }
    }

    newImage?.let { state ->
        ImageDetailsDialog(
            heading = "Add picture", initialTitle = "", initialDescription = "",
            saving = state.saving, error = state.error,
            onSave = viewModel::saveNewImage, onDismiss = viewModel::cancelNewImage
        )
    }
    editing?.let { image ->
        ImageDetailsDialog(
            heading = "Edit picture", initialTitle = image.title, initialDescription = image.description,
            saving = false, error = null,
            onSave = { title, description -> if (viewModel.updateImage(image, title, description)) editing = null },
            onDismiss = { editing = null }
        )
    }
    pendingDelete?.let { image ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Delete picture?") },
            text = { Text("\"${image.title}\" will be removed from this phone and Nandi will no longer show it.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteImage(image); pendingDelete = null }) { Text("Delete", color = NandiError) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ImageCard(
    image: LibraryImage, file: File, onToggle: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val thumbnail by produceState<ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
            }.getOrNull()
        }
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NandiSurfaceElevated),
        border = BorderStroke(1.dp, NandiAccent.copy(alpha = 0.38f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(NandiAccent.copy(alpha = 0.12f))) {
                thumbnail?.let {
                    Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(image.title, color = NandiTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    image.description, style = MaterialTheme.typography.bodySmall, color = NandiTextMuted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (!image.embedded) {
                    Text(
                        "Matched by keywords only. Edit and save to retry.",
                        style = MaterialTheme.typography.bodySmall, color = NandiTextMuted
                    )
                }
            }
            Switch(checked = image.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onEdit) { Icon(NandiIcons.Edit, contentDescription = "Edit ${image.title}", tint = NandiTextMuted) }
            IconButton(onClick = onDelete) { Icon(NandiIcons.Delete, contentDescription = "Delete ${image.title}", tint = NandiError) }
        }
    }
}

@Composable
private fun ImageDetailsDialog(
    heading: String,
    initialTitle: String,
    initialDescription: String,
    saving: Boolean,
    error: String?,
    onSave: (title: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text(heading) },
        text = {
            Column {
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(ImageLibrary.MAX_TITLE_CHARS) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                    colors = nandiTextFieldColors(), label = { Text("Title (optional)") }
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description, onValueChange = { description = it.take(ImageLibrary.MAX_DESCRIPTION_CHARS) },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !saving,
                    colors = nandiTextFieldColors(), label = { Text("Description") },
                    supportingText = { Text("What the picture shows, for example \"School building, front view\".") }
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = NandiError, style = MaterialTheme.typography.bodySmall)
                }
                if (saving) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Saving...", style = MaterialTheme.typography.bodySmall, color = NandiTextMuted)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, description) }, enabled = !saving && description.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}
