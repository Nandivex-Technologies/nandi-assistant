package com.nandi.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiAccentFill
import com.nandi.assistant.ui.theme.NandiFieldBackground
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiSurface
import com.nandi.assistant.ui.theme.NandiSurfaceElevated
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** The scrolling column every page of the menu is built on, with the same side margins on all of them. */
@Composable
fun PageColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        content()
        Spacer(Modifier.height(24.dp))
    }
}

/** A rounded card with a soft border, the container used for each group on a page. */
@Composable
fun PageCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(NandiSurface)
            .border(BorderStroke(1.dp, NandiOutline), shape).padding(16.dp),
        content = content
    )
}

/** Heading above a group of settings. */
@Composable
fun SettingsHeading(text: String) {
    Text(
        text, color = NandiTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 2.dp, top = 22.dp, bottom = 10.dp)
    )
}

/** A short muted line under a heading or beside a field. */
@Composable
fun SettingsHint(text: String, modifier: Modifier = Modifier) {
    Text(text, color = NandiTextMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = modifier)
}

/** Shared field styling so every input has the same filled background and accent outline when focused. */
@Composable
fun nandiTextFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = NandiFieldBackground,
    unfocusedContainerColor = NandiFieldBackground,
    focusedTextColor = NandiTextPrimary,
    unfocusedTextColor = NandiTextSecondary,
    focusedIndicatorColor = NandiAccent,
    unfocusedIndicatorColor = NandiOutline,
    cursorColor = NandiAccent,
    focusedLabelColor = NandiAccent,
    unfocusedLabelColor = NandiAccent,
    focusedPlaceholderColor = NandiTextMuted,
    unfocusedPlaceholderColor = NandiTextMuted
)

/** An outlined text field wearing [nandiTextFieldColors]. */
@Composable
fun NandiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: String? = null,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        colors = nandiTextFieldColors()
    )
}

/** A full-width card with a title, a hint and an on/off switch. */
@Composable
fun ToggleCard(title: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String = "") {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(NandiSurface, shape)
            .border(BorderStroke(1.dp, NandiOutline), shape)
            .clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = NandiTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (hint.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(hint, color = NandiTextMuted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.size(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = NandiAccentFill, checkedThumbColor = Color.White,
                uncheckedTrackColor = NandiOutline, uncheckedBorderColor = NandiOutline, uncheckedThumbColor = Color.White
            )
        )
    }
}

/** A read-only field that opens a dropdown of [options] (id to label). The pick is reported by id. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NandiDropdown(
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selectedId }?.second ?: selectedId,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = nandiTextFieldColors()
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp).background(NandiSurfaceElevated)
        ) {
            options.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text, color = if (id == selectedId) NandiAccent else NandiTextSecondary) },
                    onClick = { expanded = false; onSelect(id) }
                )
            }
        }
    }
}
