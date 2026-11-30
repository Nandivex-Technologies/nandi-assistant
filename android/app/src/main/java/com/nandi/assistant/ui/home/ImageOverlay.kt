package com.nandi.assistant.ui.home

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.voice.session.ShownImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The picture the assistant was asked to show, over the Home page. It fades in when [image] appears and fades out
 * when the controller clears it (the next question is not about a picture). Tapping the picture or its close button
 * also closes it. It leaves the bottom of the screen free, so the mic button stays usable underneath.
 */
@Composable
fun ImageOverlay(image: ShownImage?, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Keep the last picture while the fade-out runs, because the state is already null by then.
    val last = remember { arrayOfNulls<ShownImage>(1) }
    if (image != null) last[0] = image
    val visible = image != null
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val shown = image ?: last[0] ?: return@AnimatedVisibility
        val bitmap by produceState<ImageBitmap?>(null, shown.path) {
            value = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(shown.path)?.asImageBitmap() }.getOrNull()
            }
        }
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.88f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
        ) {
            Column(
                Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 64.dp, bottom = 128.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                bitmap?.let {
                    Image(
                        bitmap = it,
                        contentDescription = shown.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(16.dp))
                    )
                }
                Text(
                    shown.title,
                    color = NandiTextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 8.dp)) {
                Icon(NandiIcons.Close, contentDescription = "Close picture", tint = NandiTextPrimary, modifier = Modifier.size(26.dp))
            }
        }
    }
}
