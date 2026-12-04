package com.nandi.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.ui.AppTopBarHeight
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiSurfaceElevated
import com.nandi.assistant.ui.theme.NandiTextPrimary

/** The bar of an opened item: back on the left, the item's own actions on the right. */
@Composable
fun DetailTopBar(
    onBack: () -> Unit,
    backIcon: ImageVector = NandiIcons.ArrowBack,
    backLabel: String = "Back",
    actions: @Composable RowScope.() -> Unit
) {
    Row(
        Modifier.padding(top = 44.dp).fillMaxWidth().height(AppTopBarHeight).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SquareButton(backIcon, backLabel, onClick = onBack)
        Box(Modifier.weight(1f))
        actions()
    }
}

/** The rounded square icon button used in the top bars. */
@Composable
fun SquareButton(icon: ImageVector, label: String, tint: Color = NandiTextPrimary, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier.size(40.dp).clip(shape).background(NandiSurfaceElevated).border(BorderStroke(1.dp, NandiOutline), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp)) }
}

/** A small tag such as a file type or a size. */
@Composable
fun Chip(text: String, color: Color = NandiAccent) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.background(color.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Asks once more before something is removed. */
@Composable
fun ConfirmDialog(title: String, message: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = NandiError) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
