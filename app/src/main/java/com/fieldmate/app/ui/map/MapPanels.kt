package com.fieldmate.app.ui.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fieldmate.app.data.PlacemarkEntity
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.CoordFormat
import com.fieldmate.app.geo.LatLng
import java.util.Locale

fun shareText(context: Context, text: String) {
    context.startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

/** Card showing the coordinates of any spot (long-press on the map) or a corner. */
@Composable
fun PointInfoCard(
    title: String,
    point: LatLng,
    insideField: String?,
    onAddMarker: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Card(modifier.padding(12.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close") }
            }
            if (insideField != null) Text("Inside: $insideField", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.size(4.dp))
            listOf(CoordFormat.decimal(point), CoordFormat.dms(point), "UTM " + CoordFormat.utm(point)).forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(line.removePrefix("UTM ")))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.ContentCopy, "Copy", Modifier.size(18.dp)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { shareText(context, CoordFormat.all(point)) }) {
                    Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Share")
                }
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CoordFormat.mapsLink(point))))
                }) { Icon(Icons.Filled.Map, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Maps") }
                if (onAddMarker != null) {
                    Button(onClick = onAddMarker) { Text("Save marker") }
                }
            }
        }
    }
}

/** Editable list of corners: change numbers, reorder, delete, add, or paste many. */
@Composable
fun CoordinatesListDialog(
    points: List<LatLng>,
    editable: Boolean,
    onDismiss: () -> Unit,
    onApply: (List<LatLng>) -> Unit,
    /** Read-only mode: opens export with a numbered placemark on each corner. */
    onExport: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val rows = remember { mutableStateListOf<Pair<String, String>>().apply {
        addAll(points.map { String.format(Locale.US, "%.7f", it.lat) to String.format(Locale.US, "%.7f", it.lng) })
    } }
    var paste by remember { mutableStateOf(false) }
    val parsed = rows.mapNotNull { (a, b) ->
        val lat = a.trim().toDoubleOrNull(); val lng = b.trim().toDoubleOrNull()
        if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) LatLng(lat, lng) else null
    }
    val allValid = parsed.size == rows.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editable) "Coordinates" else "Corner coordinates") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    itemsIndexed(rows) { i, (lat, lng) ->
                        if (editable) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", modifier = Modifier.width(24.dp), style = MaterialTheme.typography.labelMedium)
                                OutlinedTextField(
                                    value = lat, onValueChange = { rows[i] = it to lng }, singleLine = true,
                                    label = { Text("Lat") }, modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.bodySmall,
                                )
                                Spacer(Modifier.width(4.dp))
                                OutlinedTextField(
                                    value = lng, onValueChange = { rows[i] = lat to it }, singleLine = true,
                                    label = { Text("Lon") }, modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.bodySmall,
                                )
                                Column {
                                    IconButton(onClick = { if (i > 0) { val r = rows.removeAt(i); rows.add(i - 1, r) } }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.ArrowUpward, "Move up", Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { if (i < rows.size - 1) { val r = rows.removeAt(i); rows.add(i + 1, r) } }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.ArrowDownward, "Move down", Modifier.size(16.dp))
                                    }
                                }
                                IconButton(onClick = { rows.removeAt(i) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.Delete, "Delete", Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Text("${i + 1}.  $lat, $lng", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                if (editable) {
                    Row {
                        TextButton(onClick = {
                            val last = parsed.lastOrNull()
                            rows.add((last?.let { String.format(Locale.US, "%.7f", it.lat) } ?: "") to (last?.let { String.format(Locale.US, "%.7f", it.lng) } ?: ""))
                        }) { Icon(Icons.Filled.Add, null); Text("Add coordinate") }
                        TextButton(onClick = { paste = true }) { Text("Paste many") }
                    }
                    if (!allValid) Text("Fix the highlighted numbers: latitude −90…90, longitude −180…180.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (editable) TextButton(onClick = { onApply(parsed) }, enabled = allValid && parsed.isNotEmpty()) { Text("Done") }
            else {
                TextButton(onClick = {
                    shareText(context, points.mapIndexed { i, p -> "${i + 1}. ${CoordFormat.decimal(p)}" }.joinToString("\n"))
                }) { Text("Share text") }
                if (onExport != null) TextButton(onClick = onExport) { Text("Export / save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (editable) "Cancel" else "Close") } },
    )

    if (paste) {
        var text by remember { mutableStateOf("") }
        val pts = MapViewModel.parseCoordinates(text)
        AlertDialog(
            onDismissRequest = { paste = false },
            title = { Text("Paste coordinates") },
            text = {
                Column {
                    Text("One per line: latitude, longitude", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = text, onValueChange = { text = it }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    Text("${pts.size} valid point(s)", style = MaterialTheme.typography.labelMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pts.forEach { rows.add(String.format(Locale.US, "%.7f", it.lat) to String.format(Locale.US, "%.7f", it.lng)) }
                    paste = false
                }, enabled = pts.isNotEmpty()) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { paste = false }) { Text("Cancel") } },
        )
    }
}

/** Pick a saved field to merge with; overlapping fields are listed first. */
@Composable
fun MergePickDialog(candidates: List<Pair<ShapeEntity, Boolean>>, areaText: (Double) -> String, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge with which field?") },
        text = {
            if (candidates.isEmpty()) Text("There are no other saved fields.")
            else LazyColumn(Modifier.heightIn(max = 400.dp)) {
                itemsIndexed(candidates) { _, (s, touches) ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(s.id) },
                        headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(areaText(s.areaSqM) + if (touches) " · touches this field" else " · not touching") },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Banner and buttons while drawing a split line. */
@Composable
fun SplitPanel(fieldName: String, points: Int, onUndo: () -> Unit, onCancel: () -> Unit, onSplit: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shadowElevation = 4.dp, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)) {
        Column(Modifier.statusBarsPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ContentCut, null)
                Spacer(Modifier.width(8.dp))
                Text("Split \"$fieldName\"", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "Tap points to draw a line across the field, from outside one side to outside the other. ($points point(s))",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
                OutlinedButton(onClick = onUndo, enabled = points > 0) { Icon(Icons.AutoMirrored.Filled.Undo, null) }
                Button(onClick = onSplit, enabled = points >= 2) { Text("Split") }
            }
        }
    }
}

/** Bottom panel for adding, naming and sharing placemarks of a field. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlacemarkPanel(
    field: ShapeEntity,
    placemarks: List<PlacemarkEntity>,
    addByTap: Boolean,
    onAddByTap: (Boolean) -> Unit,
    onNumberCorners: () -> Unit,
    onRenumber: () -> Unit,
    onClear: () -> Unit,
    onUndo: () -> Unit,
    onFocus: (PlacemarkEntity) -> Unit,
    onEdit: (PlacemarkEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onShare: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    val nextNumber = (placemarks.mapNotNull { it.name.trim().toIntOrNull() }.maxOrNull() ?: 0) + 1
    Card(modifier.padding(10.dp).fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Placemarks · ${placemarks.size}", style = MaterialTheme.typography.titleMedium)
                    Text(field.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onShare, enabled = placemarks.isNotEmpty()) { Icon(Icons.Filled.Share, "Share placemarks") }
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Renumber 1, 2, 3…") }, onClick = { menu = false; onRenumber() })
                    }
                }
                Button(onClick = onDone) { Text("Save") }
            }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                if (field.shapeType != ShapeType.POINT) {
                    OutlinedButton(onClick = onNumberCorners) {
                        Icon(Icons.Filled.FormatListNumbered, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("All corners")
                    }
                }
                FilterChip(
                    selected = addByTap, onClick = { onAddByTap(!addByTap) },
                    label = { Text(if (addByTap) "Tap map: adds $nextNumber" else "Tap map to add") },
                    leadingIcon = { Icon(Icons.Filled.TouchApp, null, Modifier.size(18.dp)) },
                )
                OutlinedButton(onClick = onUndo, enabled = placemarks.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Undo")
                }
                OutlinedButton(onClick = onClear, enabled = placemarks.isNotEmpty()) {
                    Icon(Icons.Filled.DeleteSweep, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Clear all")
                }
            }
            if (placemarks.isEmpty()) {
                Text(
                    "Tap \"All corners\" to number every corner, then tap the map to add more points. " +
                        "Numbers carry on from the last one. Long-press a pin to drag it.",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                TextButton(onClick = { showList = !showList }) {
                    Icon(if (showList) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showList) "Hide list" else "Show list (${placemarks.size})")
                }
                if (showList) LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    itemsIndexed(placemarks, key = { _, pm -> pm.id }) { _, pm ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onFocus(pm) }) {
                            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                                Text(pm.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(CoordFormat.decimal(LatLng(pm.lat, pm.lng)), style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace)
                            }
                            IconButton(onClick = { onEdit(pm) }) { Icon(Icons.Filled.Edit, "Rename", Modifier.size(18.dp)) }
                            IconButton(onClick = { onDelete(pm.id) }) { Icon(Icons.Filled.Delete, "Delete", Modifier.size(18.dp)) }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun PlacemarkEditDialog(pm: PlacemarkEntity, onDismiss: () -> Unit, onSave: (String, String) -> Unit, onDelete: () -> Unit) {
    var name by remember(pm.id) { mutableStateOf(pm.name) }
    var notes by remember(pm.id) { mutableStateOf(pm.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Placemark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name or number") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Description") })
                Text(CoordFormat.decimal(LatLng(pm.lat, pm.lng)), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text(CoordFormat.dms(LatLng(pm.lat, pm.lng)), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, notes) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
