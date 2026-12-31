@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fieldmate.app.geo.DistanceUnit
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.ReadyShape
import com.fieldmate.app.geo.ShapeDraft
import com.fieldmate.app.geo.SizeField
import com.fieldmate.app.i18n.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Units a shape's size can be typed in, with the size of a round step in metres for the first numbers shown. */
private val SHAPE_UNITS = mapOf(DistanceUnit.METRE to 1.0, DistanceUnit.FOOT to 0.3, DistanceUnit.YARD to 0.9)

/** The user's own distance unit when shapes can be typed in it, otherwise metres. */
fun shapeUnitFor(unit: DistanceUnit) = if (unit in SHAPE_UNITS) unit else DistanceUnit.METRE

/** "12", "12.5": at most two decimals, none when it is whole. */
fun sizeText(v: Double): String = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

/** A typed size: a plain number, with a comma or a point for decimals. */
fun parseSize(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** The typed value of [field] in metres (or as a count), or null when it can't be used. */
fun readSize(field: SizeField, text: String, unit: DistanceUnit): Double? {
    val v = parseSize(text) ?: return null
    val whole = field.isLength || field == SizeField.ANGLE || v % 1.0 == 0.0
    return (if (field.isLength) v * unit.metres else v).takeIf { whole && it in field.min..field.max }
}

/** A small drawing of the shape, made from the same outline that goes on the map. */
@Composable
fun ShapeIcon(kind: ReadyShape, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    if (kind == ReadyShape.TEXT) { Icon(Icons.Filled.TextFields, null, modifier, tint = tint); return }
    val outlines = remember(kind) {
        val wide = mapOf(SizeField.WIDTH to 14.0, SizeField.LENGTH to 9.0, SizeField.COLUMNS to 2.0, SizeField.ROWS to 2.0)
        val sizes = if (kind == ReadyShape.ARROW) mapOf(SizeField.WIDTH to 9.0, SizeField.LENGTH to 14.0) else wide
        ShapeDraft(kind, sizes, LatLng(0.0, 0.0)).local()
    }
    Canvas(modifier) {
        val all = outlines.flatten()
        val left = all.minOf { it.x }; val right = all.maxOf { it.x }
        val low = all.minOf { it.y }; val high = all.maxOf { it.y }
        val line = 2.dp.toPx()
        val scale = (size.minDimension - line * 2) / maxOf(right - left, high - low).toFloat()
        outlines.forEach { o ->
            val path = Path()
            o.forEachIndexed { i, p ->
                val x = size.width / 2 + (p.x - (left + right) / 2).toFloat() * scale
                val y = size.height / 2 - (p.y - (low + high) / 2).toFloat() * scale
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, tint.copy(alpha = 0.18f))
            drawPath(path, tint, style = Stroke(line, join = StrokeJoin.Round))
        }
    }
}

/** The two other ways to begin a measurement, just above the toolbar. */
@Composable
fun StartChips(showShapes: Boolean, drawing: Boolean, onShapes: () -> Unit, onDraw: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showShapes) StartChip(Icons.Filled.Category, tr("Shapes"), false, Modifier.weight(1f, fill = false), onShapes)
        StartChip(Icons.Filled.Gesture, if (drawing) tr("Stop drawing") else tr("Draw with a finger"), drawing, Modifier.weight(1f, fill = false), onDraw)
    }
}

@Composable
private fun StartChip(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ShapePickerDialog(onDismiss: () -> Unit, onPick: (ReadyShape) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Choose a shape")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ReadyShape.entries.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { kind ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onPick(kind) }.padding(vertical = 12.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                ShapeIcon(kind, Modifier.size(36.dp))
                                Text(
                                    tr(kind.label), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Asks for the size of a shape. [sizes] are the present ones in metres, or null for a new shape. */
@Composable
fun ShapeSizeDialog(
    kind: ReadyShape,
    sizes: Map<SizeField, Double>?,
    startUnit: DistanceUnit,
    onDismiss: () -> Unit,
    onDone: (Map<SizeField, Double>, DistanceUnit) -> Unit,
) {
    var unit by remember { mutableStateOf(startUnit) }
    val texts = remember {
        mutableStateMapOf<SizeField, String>().apply {
            kind.fields.forEach { f ->
                val now = sizes?.get(f)
                this[f] = when {
                    now != null -> sizeText(if (f.isLength) now / startUnit.metres else now)
                    f.isLength -> sizeText((f.start / SHAPE_UNITS.getValue(startUnit)).roundToInt().toDouble())
                    else -> sizeText(f.start)
                }
            }
        }
    }
    val read = kind.fields.associateWith { readSize(it, texts[it].orEmpty(), unit) }
    val plots = if (kind == ReadyShape.PLOTS) (read[SizeField.COLUMNS] ?: 0.0) * (read[SizeField.ROWS] ?: 0.0) else 0.0
    val tooMany = plots > ShapeDraft.MAX_PLOTS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(kind.label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The typed numbers stay when the unit changes: "30 × 40" is meant in whatever unit is picked.
                    SHAPE_UNITS.keys.forEach { u -> FilterChip(selected = u == unit, onClick = { unit = u }, label = { Text(tr(u.label)) }) }
                }
                kind.fields.forEach { f ->
                    val limits = if (f.isLength) sizeText(f.min / unit.metres) + " – " + sizeText(f.max / unit.metres) else sizeText(f.min) + " – " + sizeText(f.max)
                    OutlinedTextField(
                        value = texts[f].orEmpty(), onValueChange = { texts[f] = it.take(12) },
                        label = { Text(tr(f.label)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        suffix = { if (f.isLength) Text(unit.short) else if (f == SizeField.ANGLE) Text("°") },
                        isError = read[f] == null,
                        supportingText = if (read[f] == null) ({ Text(limits) }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                if (kind == ReadyShape.PLOTS) Text(
                    tr("Each plot is saved as its own field. Up to 100 plots at a time."),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tooMany) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDone(read.mapValues { it.value ?: it.key.start }, unit) },
                enabled = read.values.all { it != null } && !tooMany,
            ) { Text(tr("Place on the map")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Asks for words to show on the map. They are kept as a marker with that name, so they export like any marker. */
@Composable
fun MapTextDialog(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var words by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Text")) },
        text = {
            OutlinedTextField(
                value = words, onValueChange = { words = it.take(60) }, singleLine = true,
                label = { Text(tr("Words to show on the map")) }, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(words.trim()) }, enabled = words.isNotBlank()) { Text(tr("Place on the map")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Size, turning and "edit corners" for the shape being placed. */
@Composable
fun ShapePanel(
    draft: ShapeDraft,
    unit: DistanceUnit,
    onTurn: (Double) -> Unit,
    onSize: () -> Unit,
    onCorners: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.padding(12.dp).fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(draft.kind, Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    draft.kind.fields.filter { it != SizeField.ROAD || (draft.sizes[it] ?: 0.0) > 0 }.joinToString("  ·  ") { f ->
                        val v = draft.sizes[f] ?: f.start
                        tr(f.label) + " " + if (f.isLength) sizeText(v / unit.metres) + " " + unit.short else sizeText(v)
                    },
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                )
            }
            // Turning a circle changes nothing.
            if (draft.kind != ReadyShape.CIRCLE) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Turn") + " ${draft.turn.roundToInt() % 360}°", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(84.dp))
                IconButton(onClick = { onTurn(draft.turn - 1) }) { Icon(Icons.Filled.Remove, tr("Turn left")) }
                Slider(
                    value = draft.turn.toFloat(), valueRange = 0f..359f, modifier = Modifier.weight(1f),
                    onValueChange = { v -> v.roundToInt().toDouble().let { if (abs(it - draft.turn) >= 1) onTurn(it) } },
                )
                IconButton(onClick = { onTurn(draft.turn + 1) }) { Icon(Icons.Filled.Add, tr("Turn right")) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSize) { Text(tr("Change size")) }
                if (draft.kind != ReadyShape.PLOTS) OutlinedButton(onClick = onCorners) { Text(tr("Edit corners")) }
            }
        }
    }
}

@Composable
fun SavePlotsDialog(count: Int, onDismiss: () -> Unit, onSave: (name: String, folder: String) -> Unit) {
    val plot = tr("Plot"); val plots = tr("Plots")
    var name by remember { mutableStateOf(plot) }
    var folder by remember { mutableStateOf(plots + " " + SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date())) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Save plots") + " ($count)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text(tr("Name")) }, singleLine = true,
                    supportingText = { Text(name.trim().ifEmpty { plot }.let { "$it 1, $it 2, …" }) },
                )
                OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text(tr("New folder name")) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, folder) }) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
