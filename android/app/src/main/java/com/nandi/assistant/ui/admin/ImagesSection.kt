package com.nandi.assistant.ui.admin

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.knowledge.images.ImageLibrary
import com.nandi.assistant.knowledge.store.LibraryImage
import com.nandi.assistant.ui.components.ConfirmDialog
import com.nandi.assistant.ui.components.DetailTopBar
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListSwitchRow
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SquareButton
import com.nandi.assistant.ui.components.nandiTextFieldColors
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pictures the assistant can show, as a two-column grid. When the user asks to see something, the assistant matches
 * the request against the descriptions and puts the best picture on the screen. Tapping a picture opens it.
 */
@Composable
fun ImagesSection(viewModel: AdminViewModel) {
    val images by viewModel.images.collectAsStateWithLifecycle()
    val newImage by viewModel.newImage.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.pickedImage(uri)
    }

    if (images.isEmpty()) EmptyState(NandiIcons.Image, "No pictures yet")
    images.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { image ->
                key(image.id) {
                    PictureTile(image, viewModel.imageFile(image.id), Modifier.weight(1f)) { viewModel.openPicture(image.id) }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    AddButton("Add picture", NandiIcons.Image) {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    newImage?.let { state ->
        ImageDetailsDialog(
            heading = "Add picture", initialTitle = "", initialDescription = "",
            saving = state.saving, error = state.error,
            onSave = viewModel::saveNewImage, onDismiss = viewModel::cancelNewImage
        )
    }
}

/** One opened picture: large, with its words and the switch below, and edit and delete in its own bar. */
@Composable
fun PictureScreen(viewModel: AdminViewModel, id: Long, modifier: Modifier = Modifier) {
    val images by viewModel.images.collectAsStateWithLifecycle()
    val image = images.firstOrNull { it.id == id }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(onBack = viewModel::closePicture)

    Column(modifier.fillMaxSize()) {
        DetailTopBar(onBack = viewModel::closePicture) {
            if (image != null) {
                SquareButton(NandiIcons.Edit, "Edit picture") { editing = true }
                SquareButton(NandiIcons.Delete, "Delete picture", NandiError) { confirmDelete = true }
            }
        }
        if (image == null) return@Column
        PageColumn {
            Spacer(Modifier.height(12.dp))
            val bitmap by thumbnail(viewModel.imageFile(image.id), sample = 1)
            bitmap?.let {
                Image(
                    it, contentDescription = image.title, contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(image.title, color = NandiTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(image.description, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
            if (!image.embedded) {
                Spacer(Modifier.height(6.dp))
                Text("Keyword match only. Save again to retry.", color = NandiTextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            ListGroup {
                ListSwitchRow("Show when asked", image.enabled, { viewModel.setImageEnabled(image, it) }, showDivider = false)
            }
        }
    }

    if (image != null && editing) {
        ImageDetailsDialog(
            heading = "Edit picture", initialTitle = image.title, initialDescription = image.description,
            saving = false, error = null,
            onSave = { title, description -> if (viewModel.updateImage(image, title, description)) editing = false },
            onDismiss = { editing = false }
        )
    }
    if (image != null && confirmDelete) {
        ConfirmDialog(
            "Delete picture?", "\"${image.title}\" will be removed from this phone.", "Delete",
            onConfirm = {
                confirmDelete = false
                viewModel.deleteImage(image)
                viewModel.closePicture()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun thumbnail(file: File, sample: Int) = produceState<ImageBitmap?>(null, file.path, sample) {
    value = withContext(Dispatchers.IO) {
        runCatching {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
private fun PictureTile(image: LibraryImage, file: File, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val bitmap by thumbnail(file, sample = 2)
    Box(
        modifier.aspectRatio(1f).clip(shape).background(NandiAccent.copy(alpha = 0.14f))
            .border(BorderStroke(1.dp, NandiOutline), shape).clickable(onClick = onClick)
            .alpha(if (image.enabled) 1f else 0.45f)
    ) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Text(
            image.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 10.dp)
        )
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
                    colors = nandiTextFieldColors(), label = { Text("What it shows") }
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = NandiError, fontSize = 12.sp)
                }
                if (saving) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Saving...", fontSize = 12.sp, color = NandiTextMuted)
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
