@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.fieldmate.app.BuildConfig
import com.fieldmate.app.FieldMateApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.BighaPreset
import com.fieldmate.app.geo.DistanceUnit

const val PRIVACY_URL = "https://github.com/indstp/field-measure-app/blob/main/PRIVACY.md"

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
            Text(
                "Units from around the world. Tap to change.",
                style = MaterialTheme.typography.bodySmall,
            )
            var pickArea by remember { mutableStateOf(false) }
            ListItem(
                headlineContent = { Text(settings.areaUnit.label) },
                supportingContent = { Text(settings.areaUnit.region.label) },
                trailingContent = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.clickable { pickArea = true },
            )
            if (pickArea) AreaUnitPicker(
                current = settings.areaUnit,
                onDismiss = { pickArea = false },
                onPick = { u -> app.settings.update { it.copy(areaUnit = u) }; pickArea = false },
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("Distance unit")
            DistanceUnit.entries.forEach { u ->
                Choice(u.label, settings.distanceUnit == u) { app.settings.update { it.copy(distanceUnit = u) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            if (settings.areaUnit == AreaUnit.BIGHA) {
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
            }

            Section("Land value")
            Text(
                "Type a price to see an estimated value for every field (shown on the field card and in PDF reports). Leave 0 to hide it.",
                style = MaterialTheme.typography.bodySmall,
            )
            var rateText by remember { mutableStateOf(if (settings.rate > 0) settings.rate.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
            var pickRateUnit by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                var pickCurrency by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { pickCurrency = true }, modifier = Modifier.width(110.dp)) {
                    Text(settings.currency, maxLines = 1)
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change currency")
                }
                if (pickCurrency) CurrencyPicker(
                    onDismiss = { pickCurrency = false },
                    onPick = { sym, code ->
                        // Keep the default price meaningful: convert it too when today's rates are known.
                        val fx = app.fx.rates.value
                        val r = if (settings.rate > 0) fx.convert(settings.rate, settings.currencyCode, code) ?: settings.rate else settings.rate
                        app.settings.update { it.copy(currency = sym, currencyCode = code, rate = r) }
                        if (r > 0) rateText = java.math.BigDecimal(r).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                        pickCurrency = false
                    },
                )
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { t ->
                        rateText = t.filter { it.isDigit() || it == '.' }
                        app.settings.update { it.copy(rate = rateText.toDoubleOrNull() ?: 0.0) }
                    },
                    label = { Text("Price per ${settings.rateUnit.short}") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(onClick = { pickRateUnit = true }) { Text("Price unit: ${settings.rateUnit.label}") }
            if (pickRateUnit) AreaUnitPicker(
                current = settings.rateUnit,
                onDismiss = { pickRateUnit = false },
                onPick = { u -> app.settings.update { it.copy(rateUnit = u) }; pickRateUnit = false },
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("Tools")
            var showConverter by remember { mutableStateOf(false) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val ctx = LocalContext.current
            val backup = remember { com.fieldmate.app.data.Backup(ctx, app.database.dao(), app.photos) }
            val backupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) scope.launch {
                    val msg = runCatching { "Backed up ${backup.write(uri)} item(s)" }.getOrElse { "Backup failed: ${it.message}" }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            val restoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) scope.launch {
                    val msg = runCatching {
                        val r = backup.restore(uri)
                        "Restored ${r.fields} item(s) and ${r.photos} photo(s)" + if (r.skipped > 0) ", ${r.skipped} already here" else ""
                    }.getOrElse { "Restore failed: ${it.message}" }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            ListItem(
                headlineContent = { Text("Area converter") },
                supportingContent = { Text("Convert between all 48 area units") },
                modifier = Modifier.clickable { showConverter = true },
            )
            ListItem(
                headlineContent = { Text("Back up everything") },
                supportingContent = { Text("Fields, folders, placemarks and photos in one file. Keep it on Drive or send it to a new phone.") },
                modifier = Modifier.clickable { backupLauncher.launch(backup.suggestedName()) },
            )
            ListItem(
                headlineContent = { Text("Restore from backup") },
                supportingContent = { Text("Adds the backup's fields to this phone. Fields already here are skipped.") },
                modifier = Modifier.clickable { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
            )
            if (showConverter) UnitConverterDialog(settings.areaUnit, settings.bighaSqFt, onDismiss = { showConverter = false })
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("Placemarks")
            Row(
                Modifier.fillMaxWidth().clickable {
                    app.settings.update { it.copy(autoCornerNumbers = !it.autoCornerNumbers) }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Number corners automatically")
                    Text(
                        "When you save a field, put placemarks 1, 2, 3… on its corners. Exports also offer numbered corners.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = settings.autoCornerNumbers,
                    onCheckedChange = { v -> app.settings.update { it.copy(autoCornerNumbers = v) } },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section("About")
            Text(
                "FieldMate – your field companion. It measures land on the map and keeps your KML files organised. " +
                    "Everything is stored on this phone. Maps by Google.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
            var showChanges by remember { mutableStateOf(false) }
            val context = LocalContext.current
            Row(Modifier.padding(top = 4.dp)) {
                TextButton(onClick = { showChanges = true }) { Text("What's new") }
                TextButton(onClick = {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL))
                    )
                }) { Text("Privacy policy") }
            }
            if (showChanges) {
                val text = remember {
                    runCatching { context.assets.open("CHANGELOG.md").bufferedReader().readText() }
                        .getOrDefault("No changelog found.")
                        .lines().filterNot { it.startsWith("# ") }.joinToString("\n")
                        .replace("## ", "").replace("### ", "").trim()
                }
                AlertDialog(
                    onDismissRequest = { showChanges = false },
                    title = { Text("What's new") },
                    text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = { TextButton(onClick = { showChanges = false }) { Text("Close") } },
                )
            }
        }
    }
}

@Composable
fun AreaUnitPicker(current: AreaUnit, onDismiss: () -> Unit, onPick: (AreaUnit) -> Unit) {
    var query by remember { mutableStateOf("") }
    val groups = AreaUnit.entries.filter { it.matches(query) }.groupBy { it.region }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Area unit") },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Search, e.g. kanal, rai, Brazil") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 440.dp).padding(top = 8.dp)) {
                    groups.forEach { (region, units) ->
                        item(key = "h" + region.name) {
                            Text(
                                region.label, style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                            )
                        }
                        items(units, key = { it.name }) { u -> Choice(u.label, u == current) { onPick(u) } }
                    }
                    if (groups.isEmpty()) item { Text("No unit matches \"$query\".") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Every world currency, searchable by name, code or country; your own region's comes first. */
@Composable
fun CurrencyPicker(onDismiss: () -> Unit, onPick: (symbol: String, code: String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val locale = java.util.Locale.getDefault()
    val all = remember {
        val home = runCatching { java.util.Currency.getInstance(locale) }.getOrNull()
        val list = java.util.Currency.getAvailableCurrencies()
            .sortedBy { it.getDisplayName(locale) }
        (listOfNotNull(home) + list.filter { it != home })
    }
    fun symbolOf(c: java.util.Currency): String {
        val sym = c.getSymbol(locale)
        // Where the phone has no symbol for it, use a well-known one or the code itself.
        return when {
            sym != c.currencyCode -> sym
            c.currencyCode == "INR" -> "₹"; c.currencyCode == "NPR" -> "रु"; c.currencyCode == "EUR" -> "€"
            c.currencyCode == "GBP" -> "£"; c.currencyCode == "JPY" -> "¥"; c.currencyCode == "USD" -> "$"
            else -> c.currencyCode + " "
        }
    }
    val shown = all.filter {
        query.isBlank() || it.getDisplayName(locale).contains(query, true) || it.currencyCode.contains(query, true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Currency") },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Search, e.g. dollar, EUR, naira") }, modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.currencyCode }) { c ->
                        ListItem(
                            headlineContent = { Text(c.getDisplayName(locale)) },
                            supportingContent = { Text(c.currencyCode) },
                            trailingContent = { Text(symbolOf(c).trim()) },
                            modifier = Modifier.clickable { onPick(symbolOf(c), c.currencyCode) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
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
