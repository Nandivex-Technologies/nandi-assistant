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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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

/** Card fill: a little see-through, so the moving page gradient shows through every group. */
val NandiCard: Color get() = NandiSurface.copy(alpha = 0.78f)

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
        modifier.fillMaxWidth().clip(shape).background(NandiCard)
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
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null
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
        trailingIcon = trailingIcon,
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

/** A field for a secret: shows dots only, with an eye button to reveal or hide what was typed. */
@Composable
fun NandiSecretField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    var visible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    NandiTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = placeholder,
        singleLine = true,
        visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
            autoCorrectEnabled = false
        ),
        trailingIcon = {
            androidx.compose.material3.IconButton(onClick = { visible = !visible }) {
                androidx.compose.material3.Icon(
                    if (visible) com.nandi.assistant.ui.icons.NandiIcons.VisibilityOff else com.nandi.assistant.ui.icons.NandiIcons.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key"
                )
            }
        }
    )
}

/** One card holding several titled paragraphs, separated by thin lines. Used for policy-style text. */
@Composable
fun InfoCard(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(NandiCard).border(BorderStroke(1.dp, NandiOutline), shape)) {
        items.forEachIndexed { i, (title, body) ->
            if (i > 0) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(1.dp).background(NandiOutline))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(title, color = NandiTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(body, color = NandiTextSecondary, fontSize = 13.5.sp, lineHeight = 20.sp)
            }
        }
    }
}

/** A group of plain list rows in one rounded container, like the lists in a system settings page. */
@Composable
fun ListGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(NandiCard).border(BorderStroke(1.dp, NandiOutline), shape),
        content = content
    )
}

/** One row of a [ListGroup]: a title on the left, then either a muted value or an arrow when it opens something. */
@Composable
fun ListRow(title: String, value: String? = null, showDivider: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = NandiTextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (value != null) Text(value, color = NandiTextMuted, fontSize = 14.sp)
            if (onClick != null) {
                androidx.compose.material3.Icon(
                    com.nandi.assistant.ui.icons.NandiIcons.ChevronRight, contentDescription = null,
                    tint = NandiTextMuted, modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showDivider) androidx.compose.foundation.layout.Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(NandiOutline))
    }
}

/** A small capital-letter label above a [ListGroup], with an optional hint line under it. */
@Composable
fun SectionLabel(text: String, hint: String? = null) {
    Column(Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp)) {
        Text(text.uppercase(), color = NandiTextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Text(hint, color = NandiTextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** The thin line between two rows of a [ListGroup]. */
@Composable
fun ListDivider() {
    androidx.compose.foundation.layout.Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(NandiOutline))
}

/** A row with a title, an optional hint and an on/off switch. */
@Composable
fun ListSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String = "", showDivider: Boolean = true) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = NandiTextPrimary, fontSize = 15.sp)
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
        if (showDivider) ListDivider()
    }
}

/** A row showing the current choice on the right; tapping it opens a bottom sheet of [options] (id to label). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDropdownRow(
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    showDivider: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable { expanded = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = NandiTextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(
                (options.firstOrNull { it.first == selectedId }?.second ?: selectedId).substringBefore(" ("),
                color = NandiTextMuted, fontSize = 14.sp
            )
            androidx.compose.material3.Icon(
                com.nandi.assistant.ui.icons.NandiIcons.ChevronRight, contentDescription = null,
                tint = NandiTextMuted, modifier = Modifier.size(20.dp)
            )
        }
        if (showDivider) ListDivider()
    }
    if (expanded) {
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NandiSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Text(
                title, color = NandiTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { (id, text) ->
                    val selected = id == selectedId
                    val main = text.substringBefore(" (")
                    val sub = if (text.contains(" (")) text.substringAfter(" (").removeSuffix(")") else ""
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .background(if (selected) NandiAccent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { expanded = false; onSelect(id) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(main, color = if (selected) NandiAccent else NandiTextPrimary, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            if (sub.isNotEmpty()) Text(sub, color = NandiTextMuted, fontSize = 13.sp)
                        }
                        if (selected) {
                            androidx.compose.material3.Icon(
                                com.nandi.assistant.ui.icons.NandiIcons.Check, contentDescription = "Selected",
                                tint = NandiAccent, modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A row that does something when tapped: an icon and a title in the accent colour, such as "Add document". */
@Composable
fun ListActionRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean = true,
    color: Color = NandiAccent,
    showDivider: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (enabled) color else NandiTextMuted
    Column(Modifier.fillMaxWidth()) {
        if (showDivider) ListDivider()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(12.dp))
            Text(title, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** A quiet line inside a [ListGroup], for an empty list. */
@Composable
fun ListEmptyRow(text: String) {
    Text(text, color = NandiTextMuted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
}
