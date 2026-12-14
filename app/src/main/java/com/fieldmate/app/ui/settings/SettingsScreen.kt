@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.BighaPreset
import com.fieldmate.app.geo.DistanceUnit

@Composable
fun SettingsScreen() {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val settings by app.settings.settings.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Section("Area unit")
            AreaUnit.entries.forEach { u ->
                Choice(u.label, settings.areaUnit == u) { app.settings.update { it.copy(areaUnit = u) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("Distance unit")
            DistanceUnit.entries.forEach { u ->
                Choice(u.label, settings.distanceUnit == u) { app.settings.update { it.copy(distanceUnit = u) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("Bigha size")
            Text(
                "A bigha is a different size in each region. Pick yours, or type the size in square feet.",
                style = MaterialTheme.typography.bodySmall,
            )
            BighaPreset.entries.forEach { p ->
                Choice(p.label, settings.bighaSqFt == p.sqFt) { app.settings.update { it.copy(bighaSqFt = p.sqFt) } }
            }
            var custom by remember { mutableStateOf(settings.bighaSqFt.toLong().toString()) }
            OutlinedTextField(
                value = custom,
                onValueChange = { text ->
                    custom = text.filter { it.isDigit() || it == '.' }
                    custom.toDoubleOrNull()?.takeIf { it > 0 }?.let { v -> app.settings.update { it.copy(bighaSqFt = v) } }
                },
                label = { Text("Custom: 1 bigha = ? sq ft") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("About")
            Text(
                "FieldMate measures land on the map and keeps your KML files organised. " +
                    "Everything is stored on this phone. Map data © OpenStreetMap contributors.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
