package com.fieldmate.app.ui.settings

import com.fieldmate.app.i18n.tr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Units
import java.util.Locale

/** Converts an area typed in one unit into every other unit, for example 2 bigha into acres, kanal and m². */
@Composable
fun UnitConverterDialog(start: AreaUnit, bighaSqFt: Double, startSqM: Double? = null, onDismiss: () -> Unit) {
    var from by remember { mutableStateOf(start) }
    var text by remember {
        mutableStateOf(startSqM?.let { fmt(Units.convertArea(it, start, bighaSqFt)) } ?: "1")
    }
    var picking by remember { mutableStateOf(false) }
    val value = text.replace(",", "").toDoubleOrNull()
    val sqM = value?.let { v -> from.sqM?.let { v * it } ?: (v * bighaSqFt / 10.763910417) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Area converter")) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text, onValueChange = { t -> text = t.filter { it.isDigit() || it == '.' || it == ',' } },
                        label = { Text(tr("Amount")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(from.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = tr("Change unit"))
                }
                HorizontalDivider()
                if (sqM == null) Text(tr("Type a number."), modifier = Modifier.padding(top = 8.dp))
                else LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(AreaUnit.entries.filter { it != from }) { u ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(u.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                fmt(Units.convertArea(sqM, u, bighaSqFt)) + " " + u.short,
                                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
    if (picking) AreaUnitPicker(current = from, onDismiss = { picking = false }, onPick = { u ->
        // Keep the same land area when the unit changes.
        if (sqM != null) text = fmt(Units.convertArea(sqM, u, bighaSqFt))
        from = u; picking = false
    })
}

private fun fmt(v: Double): String = when {
    v >= 1000 -> String.format(Locale.US, "%,.2f", v)
    v >= 1 -> String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
    else -> String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
}
