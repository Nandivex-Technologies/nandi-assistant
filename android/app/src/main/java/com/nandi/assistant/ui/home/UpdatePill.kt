package com.nandi.assistant.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.update.UpdateState
import com.nandi.assistant.update.isRequired

/**
 * One line on Home that says a newer build exists. The details and the download are on the Update page, which a tap opens.
 * It is a small chip drawn over the page, so it never makes the Home page taller.
 */
@Composable
fun UpdatePill(state: UpdateState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = when (state) {
        UpdateState.Idle -> return
        is UpdateState.Available -> if (state.isRequired) "Update required" else "Update available"
        is UpdateState.Downloading -> "Downloading update"
        is UpdateState.Ready -> "Update ready to install"
        is UpdateState.Failed -> "Update failed, tap to retry"
    }
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape)
            .background(NandiAccent.copy(alpha = 0.16f))
            .border(BorderStroke(1.dp, NandiAccent.copy(alpha = 0.5f)), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(8.dp).background(NandiAccent, CircleShape))
        Spacer(Modifier.size(10.dp))
        Text(
            label, color = NandiTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
