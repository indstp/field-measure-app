@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.settings

import com.fieldmate.app.i18n.tr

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
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import com.fieldmate.app.ui.tour.tourTarget
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WorkspacePremium
import com.fieldmate.app.ui.pro.findActivity
import androidx.compose.material.icons.automirrored.filled.HelpOutline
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

    // The guided tour scrolls to the part of Settings it is talking about.
    val scroll = rememberScrollState()
    val tourSpots = remember { HashMap<String, Int>() }
    val tourTarget = com.fieldmate.app.ui.tour.Tour.current?.target
    androidx.compose.runtime.LaunchedEffect(tourTarget) {
        val y = tourTarget?.let { tourSpots[it] } ?: return@LaunchedEffect
        scroll.animateScrollTo((y - 120).coerceAtLeast(0))
    }
    fun Modifier.spot(id: String) = this.tourTarget(id)
        .then(Modifier.onGloballyPositioned { tourSpots[id] = it.positionInParent().y.toInt() })

    Scaffold(topBar = { TopAppBar(title = { Text(tr("Settings")) }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(16.dp)
        ) {
            // The one thing to buy: no ads.
            val isPro by app.pro.isPro.collectAsStateWithLifecycle()
            ListItem(
                headlineContent = { Text(if (isPro) tr("Ads are removed") else tr("Remove ads")) },
                supportingContent = {
                    Text(if (isPro) tr("Thank you! There are no ads in the app.") else tr("Every feature is free for everyone. Pay only if you want no ads."))
                },
                leadingContent = { Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { com.fieldmate.app.ui.pro.ProUi.open() },
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Language"))
            var pickLang by remember { mutableStateOf(false) }
            ListItem(
                headlineContent = {
                    Text(
                        if (settings.language.isBlank()) tr("Same as phone") + " · " + (com.fieldmate.app.i18n.I18n.LANGUAGES.firstOrNull { it.first == com.fieldmate.app.i18n.I18n.lang }?.second ?: "English")
                        else com.fieldmate.app.i18n.I18n.LANGUAGES.firstOrNull { it.first == settings.language }?.second ?: settings.language
                    )
                },
                leadingContent = { Icon(Icons.Filled.Translate, contentDescription = null) },
                trailingContent = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.clickable { pickLang = true },
            )
            if (pickLang) {
                AlertDialog(
                    onDismissRequest = { pickLang = false },
                    title = { Text(tr("Language")) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Choice(tr("Same as phone"), settings.language.isBlank()) {
                                app.settings.update { it.copy(language = "") }; pickLang = false
                            }
                            com.fieldmate.app.i18n.I18n.LANGUAGES.forEach { (code, name) ->
                                Choice(name, settings.language == code) {
                                    app.settings.update { it.copy(language = code) }; pickLang = false
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { pickLang = false }) { Text(tr("Close")) } },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Help"))
            ListItem(
                headlineContent = { Text(tr("Guided tour")) },
                supportingContent = { Text(tr("A short walk through the main tools: measuring, GPS camera and KML files. Also on the ? button on the map.")) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { com.fieldmate.app.ui.tour.Tour.start() },
            )
            ListItem(
                headlineContent = { Text(tr("Practice measuring a field")) },
                supportingContent = { Text(tr("A hands-on lesson: tap corners, drag to fix them, undo and save.")) },
                leadingContent = { Icon(Icons.Filled.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { com.fieldmate.app.ui.tour.MeasureLesson.request() },
            )
            val helpContext = LocalContext.current
            ListItem(
                headlineContent = { Text(tr("Suggest a feature")) },
                supportingContent = { Text(tr("Tell us what would make FieldMate better. Opens your email app.")) },
                leadingContent = { Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { com.fieldmate.app.suggestFeature(helpContext) },
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Appearance"))
            com.fieldmate.app.data.ThemeMode.entries.forEach { m ->
                Choice(tr(m.label), settings.theme == m) { app.settings.update { it.copy(theme = m) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Area unit"), Modifier.spot("units"))
            Text(
                tr("Units from around the world. Tap to change."),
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

            Section(tr("Distance unit"))
            DistanceUnit.entries.forEach { u ->
                Choice(u.label, settings.distanceUnit == u) { app.settings.update { it.copy(distanceUnit = u) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            if (settings.areaUnit == AreaUnit.BIGHA) {
            Section(tr("Bigha size"))
            Text(
                tr("A bigha is a different size in each region. Pick yours, or type the size in square feet."),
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
                label = { Text(tr("Custom: 1 bigha = ? sq ft")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            }

            Section(tr("Land value"), Modifier.spot("land_value"))
            Text(
                tr("Type a price to see an estimated value for every field (shown on the field card and in PDF reports). Leave 0 to hide it."),
                style = MaterialTheme.typography.bodySmall,
            )
            var rateText by remember { mutableStateOf(if (settings.rate > 0) settings.rate.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
            var pickRateUnit by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                var pickCurrency by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { pickCurrency = true }, modifier = Modifier.width(110.dp)) {
                    Text(settings.currency, maxLines = 1)
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = tr("Change currency"))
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
                    label = { Text((tr("Price per") + " ${settings.rateUnit.short}")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(onClick = { pickRateUnit = true }) { Text((tr("Price unit") + ": ${settings.rateUnit.label}")) }
            if (pickRateUnit) AreaUnitPicker(
                current = settings.rateUnit,
                onDismiss = { pickRateUnit = false },
                onPick = { u -> app.settings.update { it.copy(rateUnit = u) }; pickRateUnit = false },
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Tools"))
            var showConverter by remember { mutableStateOf(false) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val ctx = LocalContext.current
            val backup = remember { com.fieldmate.app.data.Backup(ctx, app.database.dao(), app.photos) }
            val backupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) scope.launch {
                    val msg = runCatching { (tr("Backed up") + " ${backup.write(uri)} item(s)") }.getOrElse { (tr("Backup failed") + ": ${it.message}") }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            val restoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) scope.launch {
                    val msg = runCatching {
                        val r = backup.restore(uri)
                        (tr("Restored") + " ${r.fields} item(s) and ${r.photos} photo(s)") + if (r.skipped > 0) ", ${r.skipped} already here" else ""
                    }.getOrElse { (tr("Restore failed") + ": ${it.message}") }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            ListItem(
                headlineContent = { Text(tr("Area converter")) },
                supportingContent = { Text(tr("Convert between all 48 area units")) },
                modifier = Modifier.clickable { showConverter = true },
            )
            ListItem(
                headlineContent = { Text(tr("Back up everything")) },
                supportingContent = { Text(tr("Fields, folders, placemarks and photos in one file. Keep it on Drive or send it to a new phone.")) },
                modifier = Modifier.clickable { backupLauncher.launch(backup.suggestedName()) },
            )
            ListItem(
                headlineContent = { Text(tr("Restore from backup")) },
                supportingContent = { Text(tr("Adds the backup's fields to this phone. Fields already here are skipped.")) },
                modifier = Modifier.clickable { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
            )
            if (showConverter) UnitConverterDialog(settings.areaUnit, settings.bighaSqFt, onDismiss = { showConverter = false })
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Touch sensitivity"))
            com.fieldmate.app.ui.map.TapSensitivity.entries.forEach { s ->
                Choice(tr(s.label) + ": " + tr(s.detail), settings.tapSensitivity == s) { app.settings.update { it.copy(tapSensitivity = s) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("Placemarks"))
            Row(
                Modifier.fillMaxWidth().clickable {
                    app.settings.update { it.copy(autoCornerNumbers = !it.autoCornerNumbers) }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Number corners automatically"))
                    Text(
                        tr("When you save a field, put placemarks 1, 2, 3… on its corners. Exports also offer numbered corners."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = settings.autoCornerNumbers,
                    onCheckedChange = { v -> app.settings.update { it.copy(autoCornerNumbers = v) } },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Section(tr("About"))
            Text(
                tr("FieldMate – your field companion. It measures land on the map and keeps your KML files organised. ") +
                    tr("Everything is stored on this phone. Maps by Google."),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                (tr("Version") + " ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
            var showChanges by remember { mutableStateOf(false) }
            val context = LocalContext.current
            Row(Modifier.padding(top = 4.dp)) {
                TextButton(onClick = { showChanges = true }) { Text(tr("What's new")) }
                TextButton(onClick = {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL))
                    )
                }) { Text(tr("Privacy policy")) }
            }
            if (com.fieldmate.app.MoreApps.PAPERPILOT_IS_PUBLIC) {
                ListItem(
                    headlineContent = { Text(tr("More apps by Himora Labs")) },
                    supportingContent = { Text("PaperPilot") },
                    modifier = Modifier.clickable { com.fieldmate.app.MoreApps.open(context) },
                )
            }
            // Google's consent form asks apps to let people change their ad choices later.
            val privacyChoices by com.fieldmate.app.ads.Ads.privacyOptionsRequired.collectAsStateWithLifecycle()
            if (privacyChoices) {
                TextButton(onClick = {
                    context.findActivity()
                        ?.let { com.fieldmate.app.ads.Ads.showPrivacyOptions(it) }
                }) { Text(tr("Ad privacy choices")) }
            }
            com.fieldmate.app.ads.BannerAd(Modifier.padding(top = 16.dp))
            if (showChanges) {
                val text = remember {
                    runCatching { context.assets.open("CHANGELOG.md").bufferedReader().readText() }
                        .getOrDefault(tr("No changelog found."))
                        .lines().filterNot { it.startsWith("# ") }.joinToString("\n")
                        .replace("## ", "").replace("### ", "").trim()
                }
                AlertDialog(
                    onDismissRequest = { showChanges = false },
                    title = { Text(tr("What's new")) },
                    text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = { TextButton(onClick = { showChanges = false }) { Text(tr("Close")) } },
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
        title = { Text(tr("Area unit")) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text(tr("Search, e.g. kanal, rai, Brazil")) },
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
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
        title = { Text(tr("Currency")) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(tr("Search, e.g. dollar, EUR, naira")) }, modifier = Modifier.fillMaxWidth(),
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}

@Composable
private fun Section(title: String, modifier: Modifier = Modifier) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(bottom = 4.dp))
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
