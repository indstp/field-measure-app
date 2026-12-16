@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.value

import com.fieldmate.app.i18n.tr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.LandValueEntity
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.data.ValueKind
import com.fieldmate.app.geo.Money
import com.fieldmate.app.geo.Units
import com.fieldmate.app.geo.ValueMath
import com.fieldmate.app.ui.settings.AreaUnitPicker
import kotlinx.coroutines.launch

private val Up = Color(0xFF2E7D32)
private val Down = Color(0xFFC62828)

/** Full-screen value history for one field: summary, charts and every recorded price. */
@Composable
fun ValueHistoryDialog(field: ShapeEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val dao = app.database.dao()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val entries by remember(field.id) { dao.observeValues(field.id) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<LandValueEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val cur = settings.currency
    val fx by app.fx.rates.collectAsStateWithLifecycle()
    val rateOf = fx.rateIn(settings.currencyCode)
    androidx.compose.runtime.LaunchedEffect(Unit) { app.fx.refresh() }
    val money = { v: Double -> Money.format(v, cur) }
    val compact = { v: Double -> Money.compact(v, cur) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Land value · ${field.name}", maxLines = 1) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) } },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("Add value")) })
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    tr("Area ") + Units.formatArea(field.areaSqM, settings.areaUnit, settings.bighaSqFt) +
                        " · created " + shortDate(field.createdAt),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val summary = ValueMath.summary(entries, field.areaSqM, settings.bighaSqFt, rateOf)
                if (summary == null) {
                    Card {
                        Column(Modifier.padding(16.dp)) {
                            Text(tr("Follow this field's value over time"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                tr("Add what you paid, today's market price, the government (circle) rate or an offer. ") +
                                    tr("Add new prices whenever they change and FieldMate shows how much the land has gained, ") +
                                    "its yearly growth and charts of the change.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { adding = true }) { Text(tr("Add the first value")) }
                        }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat(tr("Current value"), money(summary.latest))
                        if (entries.size > 1) {
                            Stat(
                                tr("Change"), (if (summary.change >= 0) "+" else "−") + money(kotlin.math.abs(summary.change)) +
                                    (summary.changePct?.let { "  " + ValueMath.percent(it) } ?: ""),
                                if (summary.change >= 0) Up else Down,
                            )
                            summary.perYear?.let { Stat(tr("Growth per year"), ValueMath.percent(it), if (it >= 0) Up else Down) }
                        }
                        val latest = entries.last()
                        Stat(tr("Price"), money(rateOf(latest)) + " / " + ValueMath.unitOf(latest).short)
                    }
                    val series = entries.map { it.date to ValueMath.total(it, field.areaSqM, settings.bighaSqFt, rateOf) }
                    if (entries.size > 1) {
                        Text(tr("Value over time"), style = MaterialTheme.typography.titleSmall)
                        ValueLineChart(series, compact)
                        Text(tr("Change between entries"), style = MaterialTheme.typography.titleSmall)
                        ChangeBarChart(series, compact)
                    }
                    if (fx.needsConversion(entries, settings.currencyCode)) FxNote(fx, settings.currencyCode)
                    Text(tr("History"), style = MaterialTheme.typography.titleSmall)
                    entries.reversed().forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { editing = e }) {
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(money(ValueMath.total(e, field.areaSqM, settings.bighaSqFt, rateOf)), fontWeight = FontWeight.SemiBold)
                                Text(
                                    shortDate(e.date) + " · " + tr(e.valueKind.label) + " · " + money(rateOf(e)) + " / " + ValueMath.unitOf(e).short,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { editing = e }) { Icon(Icons.Filled.Edit, tr("Edit")) }
                            IconButton(onClick = { scope.launch { dao.deleteValue(e.id) } }) { Icon(Icons.Filled.Delete, tr("Delete")) }
                        }
                        HorizontalDivider()
                    }
                    Spacer(Modifier.height(72.dp))
                }
            }
        }
    }

    if (adding || editing != null) {
        ValueEntryDialog(
            field = field, settings = settings, existing = editing, rateOf = rateOf,
            onDismiss = { adding = false; editing = null },
            onSave = { e ->
                scope.launch { if (e.id == 0L) dao.insertValues(listOf(e)) else dao.updateValue(e) }
                adding = false; editing = null
            },
        )
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color = Color.Unspecified) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

/** Add or change one price: date, what it is, price per unit or total, and a note. */
@Composable
fun ValueEntryDialog(
    field: ShapeEntity,
    settings: UserSettings,
    existing: LandValueEntity?,
    rateOf: (LandValueEntity) -> Double = { it.rate },
    onDismiss: () -> Unit,
    onSave: (LandValueEntity) -> Unit,
) {
    var date by remember { mutableStateOf(existing?.date ?: System.currentTimeMillis()) }
    var kind by remember { mutableStateOf(existing?.valueKind ?: ValueKind.MARKET) }
    var unit by remember { mutableStateOf(existing?.let { ValueMath.unitOf(it) } ?: settings.rateUnit) }
    var perUnit by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf(existing?.let(rateOf)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var pickDate by remember { mutableStateOf(false) }
    var pickUnit by remember { mutableStateOf(false) }
    val value = amount.replace(",", "").toDoubleOrNull()
    val unitsInField = Units.convertArea(field.areaSqM, unit, settings.bighaSqFt)
    val rate = value?.let { if (perUnit) it else if (unitsInField > 0) it / unitsInField else null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) tr("Add value") else tr("Edit value")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate = true }) { Text(tr("Date: ") + shortDate(date)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ValueKind.entries.forEach { k -> FilterChip(selected = k == kind, onClick = { kind = k }, label = { Text(tr(k.label)) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = perUnit, onClick = {
                        if (!perUnit && value != null && unitsInField > 0) amount = trim(value / unitsInField)
                        perUnit = true
                    }, label = { Text(tr("Price per unit")) })
                    FilterChip(selected = !perUnit, onClick = {
                        if (perUnit && value != null) amount = trim(value * unitsInField)
                        perUnit = false
                    }, label = { Text(tr("Total price")) })
                }
                OutlinedTextField(
                    value = amount, onValueChange = { t -> amount = t.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text(if (perUnit) "${settings.currency} per ${unit.short}" else "${settings.currency} for the whole field") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { pickUnit = true }) { Text((tr("Unit") + ": ${unit.label}")) }
                if (rate != null) {
                    Text(
                        tr("Field value: ") + Money.format(rate * unitsInField, settings.currency) +
                            "  (" + Money.format(rate, settings.currency) + " / " + unit.short + ")",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    )
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(tr("Note (optional)")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = rate != null && rate > 0, onClick = {
                onSave(
                    LandValueEntity(
                        id = existing?.id ?: 0, shapeId = field.id, date = date, rate = rate ?: 0.0,
                        rateUnit = unit.name, currency = settings.currencyCode, kind = kind.name, note = note.trim(),
                    )
                )
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { date = it }; pickDate = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(tr("Cancel")) } },
        ) { DatePicker(state) }
    }
    if (pickUnit) AreaUnitPicker(current = unit, onDismiss = { pickUnit = false }, onPick = { unit = it; pickUnit = false })
}

private fun trim(v: Double): String = java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
