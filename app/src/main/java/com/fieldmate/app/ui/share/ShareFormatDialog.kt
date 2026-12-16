package com.fieldmate.app.ui.share

import com.fieldmate.app.i18n.tr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment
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
import com.fieldmate.app.formats.PlacemarkOptions

/**
 * "Choose format" list for sharing or saving any number of shapes. For several shapes,
 * formats that allow it then ask: one file for all, or one file per shape.
 */
@Composable
fun ShareFormatDialog(
    count: Int,
    saving: Boolean = false,
    /** Placemarks in the selection: >0 shows a count, -1 means "may have some", 0 hides the option. */
    placemarkCount: Int = 0,
    title: String? = null,
    /** Shows tr("Number every corner"); the value is whether it starts ticked. Null hides it. */
    cornerOption: Boolean? = null,
    onDismiss: () -> Unit,
    onPick: (format: ExportFormat, separate: Boolean, placemarks: PlacemarkOptions) -> Unit,
) {
    var chosen by remember { mutableStateOf<ExportFormat?>(null) }
    var withSaved by remember { mutableStateOf(true) }
    var withCorners by remember { mutableStateOf(cornerOption ?: false) }
    val withPlacemarks = PlacemarkOptions(saved = withSaved, corners = withCorners)
    val formats = if (saving) ExportFormat.entries.filter { it != ExportFormat.LINK } else ExportFormat.entries
    val current = chosen
    if (current == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title ?: if (saving) (tr("Save") + " $count item(s) as") else (tr("Share") + " $count item(s) as")) },
            text = {
              Column {
                if (placemarkCount != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = withSaved, onCheckedChange = { withSaved = it })
                        Text(if (placemarkCount > 0) "Include placemarks ($placemarkCount)" else tr("Include placemarks, if any"))
                    }
                }
                if (cornerOption != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = withCorners, onCheckedChange = { withCorners = it })
                        Text(tr("Add a numbered placemark on every corner"))
                    }
                }
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(formats) { f ->
                        ListItem(
                            modifier = Modifier.clickable {
                                if (!saving && count > 1 && f.canSplit) chosen = f else onPick(f, false, withPlacemarks)
                            },
                            headlineContent = { Text(f.label) },
                            supportingContent = { Text(f.detail) },
                        )
                    }
                }
              }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
        )
    } else {
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(current.label) },
            text = {
                Column {
                    ListItem(
                        modifier = Modifier.clickable { onPick(current, false, withPlacemarks) },
                        leadingContent = { Icon(Icons.Filled.Layers, null) },
                        headlineContent = { Text((tr("One file with all") + " $count")) },
                        supportingContent = { Text(tr("Easiest to open on a computer")) },
                    )
                    ListItem(
                        modifier = Modifier.clickable { onPick(current, true, withPlacemarks) },
                        leadingContent = { Icon(Icons.Filled.FilterNone, null) },
                        headlineContent = { Text("$count separate files") },
                        supportingContent = { Text(tr("One file for each field")) },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chosen = null }) { Text(tr("Back")) } },
        )
    }
}
