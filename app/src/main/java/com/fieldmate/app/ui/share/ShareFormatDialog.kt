package com.fieldmate.app.ui.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fieldmate.app.formats.ExportFormat

/**
 * "Choose format" list for sharing or saving any number of shapes. For several shapes,
 * formats that allow it then ask: one file for all, or one file per shape.
 */
@Composable
fun ShareFormatDialog(
    count: Int,
    saving: Boolean = false,
    onDismiss: () -> Unit,
    onPick: (format: ExportFormat, separate: Boolean) -> Unit,
) {
    var chosen by remember { mutableStateOf<ExportFormat?>(null) }
    val formats = if (saving) ExportFormat.entries.filter { it != ExportFormat.LINK } else ExportFormat.entries
    val current = chosen
    if (current == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (saving) "Save $count item(s) as" else "Share $count item(s) as") },
            text = {
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(formats) { f ->
                        ListItem(
                            modifier = Modifier.clickable {
                                if (!saving && count > 1 && f.canSplit) chosen = f else onPick(f, false)
                            },
                            headlineContent = { Text(f.label) },
                            supportingContent = { Text(f.detail) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    } else {
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(current.label) },
            text = {
                Column {
                    ListItem(
                        modifier = Modifier.clickable { onPick(current, false) },
                        leadingContent = { Icon(Icons.Filled.Layers, null) },
                        headlineContent = { Text("One file with all $count") },
                        supportingContent = { Text("Easiest to open on a computer") },
                    )
                    ListItem(
                        modifier = Modifier.clickable { onPick(current, true) },
                        leadingContent = { Icon(Icons.Filled.FilterNone, null) },
                        headlineContent = { Text("$count separate files") },
                        supportingContent = { Text("One file for each field") },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Back") } },
        )
    }
}
