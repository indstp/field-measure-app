@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.library

import com.fieldmate.app.i18n.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.geo.Units
import java.text.DateFormat
import java.util.Date

@Composable
fun FilterSheet(
    initial: AdvancedFilter,
    folders: List<FolderEntity>,
    tags: List<String>,
    maxArea: Double,
    maxLength: Double,
    settings: UserSettings,
    matching: (AdvancedFilter) -> Int,
    onApply: (AdvancedFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var f by remember { mutableStateOf(initial) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            Text(tr("Filter"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            Section(tr("Type"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(ShapeType.AREA to tr("Fields"), ShapeType.DISTANCE to tr("Distances"), ShapeType.POINT to tr("Markers")).forEach { (t, label) ->
                    FilterChip(
                        selected = t in f.types,
                        onClick = { f = f.copy(types = if (t in f.types) f.types - t else f.types + t) },
                        label = { Text(label) },
                    )
                }
            }

            Section(tr("Folders"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val options: List<Pair<Long?, String>> = listOf<Pair<Long?, String>>(null to tr("Unfiled")) + folders.map { it.id to it.name }
                options.forEach { (id, name) ->
                    FilterChip(
                        selected = id in f.folders,
                        onClick = { f = f.copy(folders = if (id in f.folders) f.folders - id else f.folders + id) },
                        label = { Text(name) },
                    )
                }
            }

            if (tags.isNotEmpty()) {
                Section(tr("Tags"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { t ->
                        FilterChip(
                            selected = t in f.tags,
                            onClick = { f = f.copy(tags = if (t in f.tags) f.tags - t else f.tags + t) },
                            label = { Text("#$t") },
                        )
                    }
                }
            }

            Section(tr("Notes"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NotesFilter.entries.forEach { n ->
                    FilterChip(selected = f.notes == n, onClick = { f = f.copy(notes = n) }, label = { Text(n.label) })
                }
            }

            Section(tr("Placemarks"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NotesFilter.entries.forEach { n ->
                    FilterChip(
                        selected = f.placemarks == n, onClick = { f = f.copy(placemarks = n) },
                        label = { Text(n.label.replace("notes", "placemarks")) },
                    )
                }
            }

            Section(tr("Date created"))
            val df = DateFormat.getDateInstance(DateFormat.MEDIUM)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickFrom = true }) { Text(f.dateFrom?.let { tr("From ") + df.format(Date(it)) } ?: tr("From any date")) }
                OutlinedButton(onClick = { pickTo = true }) { Text(f.dateTo?.let { tr("To ") + df.format(Date(it)) } ?: tr("To any date")) }
            }
            if (f.dateFrom != null || f.dateTo != null) {
                TextButton(onClick = { f = f.copy(dateFrom = null, dateTo = null) }) { Text(tr("Clear dates")) }
            }

            if (maxArea > 0) {
                Section(tr("Area"))
                val maxU = Units.convertArea(maxArea, settings.areaUnit, settings.bighaSqFt).toFloat()
                val toU = { sqm: Double -> Units.convertArea(sqm, settings.areaUnit, settings.bighaSqFt).toFloat() }
                val fromU = { u: Float -> maxArea * (u / maxU) }
                val lo = f.areaMin?.let(toU) ?: 0f
                val hi = f.areaMax?.let(toU) ?: maxU
                Text(
                    Units.formatArea(f.areaMin ?: 0.0, settings.areaUnit, settings.bighaSqFt) + "  –  " +
                        Units.formatArea(f.areaMax ?: maxArea, settings.areaUnit, settings.bighaSqFt),
                    style = MaterialTheme.typography.bodyMedium,
                )
                RangeSlider(
                    value = lo.coerceIn(0f, maxU)..hi.coerceIn(0f, maxU),
                    onValueChange = { r ->
                        f = f.copy(
                            areaMin = if (r.start <= 0f) null else fromU(r.start),
                            areaMax = if (r.endInclusive >= maxU) null else fromU(r.endInclusive),
                        )
                    },
                    valueRange = 0f..maxU,
                )
            }

            if (maxLength > 0) {
                Section(tr("Perimeter or length"))
                val maxL = maxLength.toFloat()
                Text(
                    Units.formatDistance(f.lengthMin ?: 0.0, settings.distanceUnit) + "  –  " +
                        Units.formatDistance(f.lengthMax ?: maxLength, settings.distanceUnit),
                    style = MaterialTheme.typography.bodyMedium,
                )
                RangeSlider(
                    value = (f.lengthMin?.toFloat() ?: 0f).coerceIn(0f, maxL)..(f.lengthMax?.toFloat() ?: maxL).coerceIn(0f, maxL),
                    onValueChange = { r ->
                        f = f.copy(
                            lengthMin = if (r.start <= 0f) null else r.start.toDouble(),
                            lengthMax = if (r.endInclusive >= maxL) null else r.endInclusive.toDouble(),
                        )
                    },
                    valueRange = 0f..maxL,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { f = AdvancedFilter() }, modifier = Modifier.weight(1f)) { Text(tr("Clear")) }
                Button(onClick = { onApply(f) }, modifier = Modifier.weight(1f)) { Text((tr("Show") + " ${matching(f)}")) }
            }
        }
    }

    if (pickFrom || pickTo) {
        val state = rememberDatePickerState(initialSelectedDateMillis = if (pickFrom) f.dateFrom else f.dateTo)
        DatePickerDialog(
            onDismissRequest = { pickFrom = false; pickTo = false },
            confirmButton = {
                TextButton(onClick = {
                    val ms = state.selectedDateMillis
                    f = if (pickFrom) f.copy(dateFrom = ms) else f.copy(dateTo = ms?.plus(24L * 3600 * 1000 - 1))
                    pickFrom = false; pickTo = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickFrom = false; pickTo = false }) { Text(tr("Cancel")) } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
}
