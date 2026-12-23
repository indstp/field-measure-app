@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.importer

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.formats.MapPlot
import com.fieldmate.app.formats.PlotMap
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Units
import com.fieldmate.app.i18n.tr

/** Finds plots on a map PDF by number or by touching the map, and shows their areas. */
@Composable
fun PlotMapScreen(
    fileName: String,
    map: PlotMap,
    settings: UserSettings,
    isSaved: (MapPlot) -> Boolean,
    onSave: (MapPlot) -> Unit,
    onOpenFiles: () -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var set by rememberSaveable { mutableStateOf<Int?>(null) }
    var picked by rememberSaveable { mutableStateOf<List<Int>>(emptyList()) }
    val focusManager = LocalFocusManager.current

    val shown = remember(map, query, set, picked) {
        if (query.isNotBlank()) map.find(query, set) else picked.map { map.plots[it] }.filter { set == null || it.set == set }
    }
    // The plots the map should move to. A plot touched on the map is already in view.
    var target by remember(map) { mutableStateOf(Target(emptyList())) }
    LaunchedEffect(query, set) { if (query.isNotBlank()) target = Target(shown) }

    // Leaves room for the map on small phones.
    val listMax = minOf(280.dp, LocalConfiguration.current.screenHeightDp.dp * 0.34f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("Map PDF"))
                        Text(fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, tr("Close")) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; picked = emptyList() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                label = { Text(tr("Plot number")) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, tr("Clear")) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    // Numbers such as 51/2 or 51A need the full keyboard.
                    keyboardType = if (map.plots.all { p -> p.number.orEmpty().all { it.isDigit() } }) KeyboardType.Number else KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            if (map.sets.size > 1) {
                LazyRow(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item { FilterChip(selected = set == null, onClick = { set = null }, label = { Text(tr("All")) }) }
                    itemsIndexed(map.sets) { i, s ->
                        FilterChip(
                            selected = set == i,
                            onClick = { set = if (set == i) null else i },
                            leadingIcon = { ColorDot(s.color) },
                            label = { Text(setName(map, i) + " · ${s.count}") },
                        )
                    }
                }
            } else Spacer(Modifier.size(8.dp))

            PlotCanvas(
                map, set, shown, target,
                onTap = { hits ->
                    focusManager.clearFocus()
                    query = ""
                    picked = hits.map { it.id }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )

            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (shown.isEmpty()) {
                        Text(
                            tr(if (query.isBlank()) "Type a plot number, or tap a plot on the map." else "No plot with this number on this map."),
                            Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        LazyColumn(Modifier.heightIn(max = listMax), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(shown, key = { it.id }) { plot ->
                                PlotCard(
                                    plot, setName(map, plot.set), map.sets[plot.set].color, settings, isSaved(plot),
                                    onShow = { focusManager.clearFocus(); target = Target(listOf(plot)) },
                                    onSave = { onSave(plot) },
                                    onOpenFiles = onOpenFiles,
                                )
                            }
                        }
                        Text(
                            tr("Measured from the map drawing. The official land record may differ."),
                            Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorDot(color: Int) {
    Box(Modifier.size(14.dp).background(Color(color), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

@Composable
private fun PlotCard(
    plot: MapPlot, setName: String, color: Int, settings: UserSettings, saved: Boolean,
    onShow: () -> Unit, onSave: () -> Unit, onOpenFiles: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onShow)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(color)
                Spacer(Modifier.width(8.dp))
                Text(plotName(plot), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(setName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        Units.formatArea(plot.area, settings.areaUnit, settings.bighaSqFt),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        listOf(AreaUnit.SQ_M, AreaUnit.CENT, AreaUnit.ACRE, AreaUnit.SQ_FT).filter { it != settings.areaUnit }
                            .joinToString(" · ") { Units.formatArea(plot.area, it, settings.bighaSqFt) },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        tr("Perimeter") + ": " + Units.formatDistance(plot.perimeter, settings.distanceUnit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (saved) OutlinedButton(onClick = onOpenFiles) { Text(tr("My files")) }
                else Button(onClick = onSave) { Text(tr("Save")) }
            }
        }
    }
}

internal fun plotName(plot: MapPlot): String = plot.number?.let { tr("Plot") + " " + it } ?: tr("Plot without a number")

/** "Red lines", or "Red lines 2" when an earlier set has the same colour. */
internal fun setName(map: PlotMap, index: Int): String {
    val names = map.sets.map { colorName(it.color) }
    val same = names.take(index).count { it == names[index] }
    return tr(names[index]) + if (same > 0) " ${same + 1}" else ""
}

private fun colorName(color: Int): String {
    val max = maxOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
    val min = minOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
    if (max < 60) return "Black lines"
    if (max - min < 40) return "Grey lines"
    val hsv = FloatArray(3).also { AndroidColor.colorToHSV(color, it) }
    return when {
        hsv[0] < 15 || hsv[0] >= 340 -> "Red lines"
        hsv[0] < 45 -> "Orange lines"
        hsv[0] < 70 -> "Yellow lines"
        hsv[0] < 170 -> "Green lines"
        hsv[0] < 260 -> "Blue lines"
        else -> "Purple lines"
    }
}

/** Plots to move to. A new one each time, so asking for the same plot again moves the map back to it. */
private class Target(val plots: List<MapPlot>)

/** The part of the page in view: [scale] is pixels per point, ([x], [y]) the page position at the top left (y down). */
private data class View(val scale: Float, val x: Float, val y: Float)

/** Draws the plots like the paper map: dark lines on white, also in dark mode. Pinch to zoom, drag to move. */
@Composable
private fun PlotCanvas(
    map: PlotMap, set: Int?, selected: List<MapPlot>, target: Target,
    onTap: (List<MapPlot>) -> Unit, modifier: Modifier,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var view by remember(map) { mutableStateOf<View?>(null) }
    val currentSet by rememberUpdatedState(set)
    val currentOnTap by rememberUpdatedState(onTap)

    // Page y goes up and screen y goes down, so outlines are kept with y turned over.
    fun path(plots: List<MapPlot>) = Path().apply {
        plots.forEach { p ->
            for (i in p.ring.indices step 2) {
                val x = p.ring[i].toFloat(); val y = -p.ring[i + 1].toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
    val setPaths = remember(map) { map.sets.indices.map { s -> path(map.plots.filter { it.set == s }) } }
    val selectedPaths = remember(selected) { selected.map { it to path(listOf(it)) } }

    /** Shows [plots] in the middle, with [part] of the screen filled by them. */
    fun fit(plots: List<MapPlot>, part: Float): View? {
        if (plots.isEmpty() || size.width == 0 || size.height == 0) return null
        val x0 = plots.minOf { it.minX }.toFloat(); val x1 = plots.maxOf { it.maxX }.toFloat()
        val y0 = -plots.maxOf { it.maxY }.toFloat(); val y1 = -plots.minOf { it.minY }.toFloat()
        val scale = part * minOf(size.width / maxOf(x1 - x0, 1f), size.height / maxOf(y1 - y0, 1f))
        return View(scale, (x0 + x1) / 2 - size.width / scale / 2, (y0 + y1) / 2 - size.height / scale / 2)
    }
    val whole = remember(map, size) { fit(map.plots, 0.95f) }
    LaunchedEffect(target, whole) { (fit(target.plots, 0.45f) ?: view ?: whole)?.let { view = it } }

    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize().clipToBounds().background(Color.White)
                .onSizeChanged { size = it }
                .pointerInput(map) {
                    detectTransformGestures { center, pan, zoom, _ ->
                        val v = view ?: return@detectTransformGestures
                        val smallest = whole?.scale ?: v.scale
                        val scale = (v.scale * zoom).coerceIn(smallest * 0.8f, smallest * 80f)
                        // The page position under the fingers stays under the fingers.
                        view = View(
                            scale,
                            v.x + center.x / v.scale - (center.x + pan.x) / scale,
                            v.y + center.y / v.scale - (center.y + pan.y) / scale,
                        )
                    }
                }
                .pointerInput(map) {
                    detectTapGestures { p ->
                        view?.let { v -> currentOnTap(map.at((v.x + p.x / v.scale).toDouble(), -(v.y + p.y / v.scale).toDouble(), currentSet)) }
                    }
                },
        ) {
            val v = view ?: return@Canvas
            withTransform({ scale(v.scale, v.scale, Offset.Zero); translate(-v.x, -v.y) }) {
                selectedPaths.forEach { (plot, path) -> drawPath(path, Color(map.sets[plot.set].color).copy(alpha = 0.3f)) }
                setPaths.forEachIndexed { s, path ->
                    if (set == null || set == s) drawPath(path, Color(map.sets[s].color), style = Stroke(1.dp.toPx() / v.scale))
                }
                selectedPaths.forEach { (plot, path) -> drawPath(path, Color(map.sets[plot.set].color), style = Stroke(3.dp.toPx() / v.scale)) }
            }
            // A number is written once its plot is big enough on the screen to hold it and no other number is there.
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 12.sp.toPx() }
            val chosen = selected.mapTo(HashSet()) { it.id }
            val written = ArrayList<Rect>()
            for (plot in selected + map.plots.filter { it.id !in chosen }) {
                val number = plot.number ?: continue
                if (set != null && set != plot.set) continue
                val left = (plot.minX.toFloat() - v.x) * v.scale; val right = (plot.maxX.toFloat() - v.x) * v.scale
                val top = (-plot.maxY.toFloat() - v.y) * v.scale; val bottom = (-plot.minY.toFloat() - v.y) * v.scale
                if (right < 0 || left > this.size.width || bottom < 0 || top > this.size.height) continue
                val isChosen = plot.id in chosen
                val width = paint.measureText(number)
                if (!isChosen && (right - left < width * 1.5f || bottom - top < paint.textSize * 1.3f)) continue
                val x = (plot.labelX.toFloat() - v.x) * v.scale; val y = (-plot.labelY.toFloat() - v.y) * v.scale
                val box = Rect(x - width / 2, y - paint.textSize / 2, x + width / 2, y + paint.textSize / 2)
                if (!isChosen && written.any { it.overlaps(box) }) continue
                written += box
                paint.color = Color(map.sets[plot.set].color).let { c -> Color(c.red * 0.7f, c.green * 0.7f, c.blue * 0.7f) }.toArgb()
                paint.typeface = if (isChosen) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                drawContext.canvas.nativeCanvas.drawText(number, x, y + paint.textSize * 0.35f, paint)
            }
        }
        SmallFloatingActionButton(
            onClick = { view = whole },
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        ) { Icon(Icons.Filled.ZoomOutMap, tr("Show the whole map")) }
    }
}
