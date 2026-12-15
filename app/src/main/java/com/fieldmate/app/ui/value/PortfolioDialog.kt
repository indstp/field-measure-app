@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.value

import com.fieldmate.app.i18n.tr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.Money
import com.fieldmate.app.geo.Units
import com.fieldmate.app.geo.ValueMath

/** All fields with a recorded value: total worth, how it changed, and each field's share. */
@Composable
fun PortfolioDialog(onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val dao = app.database.dao()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val shapes by remember { dao.observeShapes() }.collectAsState(initial = emptyList())
    val values by remember { dao.observeAllValues() }.collectAsState(initial = emptyList())
    var open by remember { mutableStateOf<ShapeEntity?>(null) }
    val byId = shapes.associateBy { it.id }
    val cur = settings.currency
    val fx by app.fx.rates.collectAsStateWithLifecycle()
    val rateOf = fx.rateIn(settings.currencyCode)
    androidx.compose.runtime.LaunchedEffect(Unit) { app.fx.refresh() }
    val valued = values.groupBy { it.shapeId }.mapNotNull { (id, list) ->
        val s = byId[id] ?: return@mapNotNull null
        s to ValueMath.summary(list, s.areaSqM, settings.bighaSqFt, rateOf)!!
    }.sortedByDescending { it.second.latest }
    val series = ValueMath.portfolio(values, { byId[it]?.areaSqM }, settings.bighaSqFt, rateOf)
    val total = valued.sumOf { it.second.latest }
    val totalFirst = valued.sumOf { it.second.first }
    val totalArea = valued.sumOf { it.first.areaSqM }
    val unvalued = shapes.count { it.shapeType == ShapeType.AREA && byId[it.id] != null && valued.none { v -> v.first.id == it.id } }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(
                title = { Text(tr("My land value")) },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) } },
            )
        }) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (valued.isEmpty()) {
                    Text(
                        tr("No values yet. Open a field on the map, tap Value, and add what it is worth. ") +
                            tr("Your total land value and how it grows will show here."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    return@Column
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(tr("Total value"), Money.format(total, cur))
                    Tile(tr("Fields"), "${valued.size} · " + Units.formatArea(totalArea, settings.areaUnit, settings.bighaSqFt))
                    if (totalFirst > 0 && series.size > 1) {
                        val pct = (total - totalFirst) / totalFirst
                        Tile(tr("Change since first"), ValueMath.percent(pct), if (pct >= 0) Color(0xFF2E7D32) else Color(0xFFC62828))
                    }
                    if (totalArea > 0) Tile(tr("Average"), Money.format(total / Units.convertArea(totalArea, settings.rateUnit, settings.bighaSqFt), cur) + " / " + settings.rateUnit.short)
                }
                if (series.size > 1) {
                    Text(tr("Total value over time"), style = MaterialTheme.typography.titleSmall)
                    ValueLineChart(series, { Money.compact(it, cur) })
                }
                Text(tr("Fields by value"), style = MaterialTheme.typography.titleSmall)
                valued.forEach { (s, sum) ->
                    Row(Modifier.fillMaxWidth().clickable { open = s }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                Units.formatArea(s.areaSqM, settings.areaUnit, settings.bighaSqFt) +
                                    (sum.changePct?.takeIf { sum.years > 0 }?.let { " · " + ValueMath.percent(it) } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Money.format(sum.latest, cur), fontWeight = FontWeight.SemiBold)
                            if (total > 0) Text(String.format(java.util.Locale.US, "%.0f%% of total", sum.latest / total * 100), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    HorizontalDivider()
                }
                if (fx.needsConversion(values, settings.currencyCode)) FxNote(fx, settings.currencyCode)
                if (unvalued > 0) Text("$unvalued field(s) have no value yet.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    open?.let { ValueHistoryDialog(field = it, onDismiss = { open = null }) }
}

@Composable
private fun Tile(label: String, value: String, color: Color = Color.Unspecified) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
