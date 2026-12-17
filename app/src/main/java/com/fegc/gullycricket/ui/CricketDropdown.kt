package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact single-choice selector. All options remain available by scrolling. */
@Composable
internal fun <T> CricketDropdown(
    label: String,
    selected: T?,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "Select"
) {
    var expanded by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val menuWidth = maxWidth
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled && options.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(selected?.let(optionLabel) ?: placeholder, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        CricketOptionMenu(expanded && enabled, { expanded = false }, menuWidth, options, selected, optionLabel) {
            expanded = false
            onSelect(it)
        }
    }
}

/** One input for both saved options and freely typed names. No duplicate roster fields. */
@Composable
internal fun <T> CricketNameField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    selected: T? = null,
    readOnly: Boolean = false,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val menuWidth = maxWidth
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            label = { Text(label) }, singleLine = true,
            readOnly = readOnly, enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = if (options.isNotEmpty() && !readOnly) {
                { IconButton(onClick = { expanded = true }, enabled = enabled) {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose $label")
                } }
            } else null
        )
        CricketOptionMenu(expanded && enabled && !readOnly, { expanded = false }, menuWidth,
            options, selected, optionLabel) {
            expanded = false
            onSelect(it)
        }
    }
}

@Composable
private fun <T> CricketOptionMenu(
    expanded: Boolean, onDismiss: () -> Unit, menuWidth: Dp,
    options: List<T>, selected: T?, optionLabel: (T) -> String, onSelect: (T) -> Unit
) {
    var query by remember(expanded) { mutableStateOf("") }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss,
        modifier = Modifier.width(menuWidth).heightIn(max = 360.dp)) {
        if (options.size > 8) {
            OutlinedTextField(query, { query = it }, label = { Text("Search options") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp))
        }
        val visible = options.filter { optionLabel(it).contains(query.trim(), ignoreCase = true) }
        if (visible.isEmpty()) {
            Text("No matching options", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
        }
        visible.forEach { option ->
            DropdownMenuItem(
                text = { Text(optionLabel(option), style = MaterialTheme.typography.bodyMedium) },
                onClick = { onSelect(option) },
                trailingIcon = if (option == selected) {
                    { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                } else null
            )
        }
    }
}

internal fun String.cricketOptionLabel(): String =
    lowercase(java.util.Locale.ROOT).replace('_', ' ').replaceFirstChar { it.uppercase() }
