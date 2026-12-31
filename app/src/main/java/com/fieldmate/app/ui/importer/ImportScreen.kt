@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.importer

import com.fieldmate.app.i18n.tr

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SnippetFolder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.formats.FileTransfer
import com.fieldmate.app.formats.FolderChoice
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Units
import kotlin.math.cos

@Composable
fun ImportScreen(onClose: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val vm: ImportViewModel = viewModel(factory = viewModelFactory {
        initializer { ImportViewModel(app.database.dao(), app.transfer) }
    })
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val pending by app.pendingImport.collectAsStateWithLifecycle()

    LaunchedEffect(pending) {
        if (pending.isNotEmpty()) {
            vm.load(pending)
            app.pendingImport.value = emptyList()
        }
    }
    LaunchedEffect(state.doneCount) {
        state.doneCount?.let {
            Toast.makeText(context, (tr("Imported") + " $it item(s)"), Toast.LENGTH_SHORT).show()
            onDone()
        }
    }

    state.plotFiles.firstOrNull()?.let { file ->
        // Once the last map is closed, only other files or problems are left to show, if any.
        val close = {
            if (state.plotFiles.size == 1 && state.items.isEmpty() && state.files.none { it.error != null }) onClose() else vm.closePlotFile()
        }
        BackHandler(onBack = close)
        key(file) {
            PlotMapScreen(
                fileName = file.name, map = file.plotMap!!, settings = settings,
                isSaved = { vm.isSaved(it, state.savedKeys) },
                onSave = { plot -> vm.savePlot(file, plot); Toast.makeText(context, tr("Saved"), Toast.LENGTH_SHORT).show() },
                onOpenFiles = onDone,
                onClose = close,
            )
        }
        return
    }

    var showAssign by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ImportItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("Import"))
                        if (!state.loading) Text(
                            "${state.selected.size} of ${state.items.size} selected",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, tr("Cancel")) } },
                actions = {
                    IconButton(onClick = vm::toggleAllVisible, enabled = state.visible.isNotEmpty()) {
                        Icon(Icons.Filled.SelectAll, tr("Select all or none"))
                    }
                },
            )
        },
        bottomBar = {
            if (!state.loading && state.items.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = { showAssign = true },
                        enabled = state.selected.isNotEmpty() && !state.importing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(12.dp),
                    ) { Text("Import selected (${state.selected.size})") }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.size(12.dp))
                        Text(tr("Reading files…"))
                    }
                }
                return@Column
            }

            // Files read, with any problems.
            state.files.filter { it.error != null }.forEach { f ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(f.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tr(f.error ?: ""), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (state.items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(tr("Nothing to import. FieldMate reads KML, KMZ, GeoJSON, GPX, zipped Shapefiles, CSV and WKT files."))
                }
                return@Column
            }
            val okFiles = state.files.filter { it.error == null && it.plotMap == null }
            Text(
                "${state.items.size} item(s) found in ${okFiles.size} file(s)" +
                    state.items.count { it.duplicate }.let { if (it > 0) " · $it already in My files (not selected)" else "" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                placeholder = { Text(tr("Search names, files, folders")) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val counts = state.items.groupingBy { it.shape.type }.eachCount()
                item { FilterChip(selected = state.type == null, onClick = { vm.setType(null) }, label = { Text((tr("All") + " ${state.items.size}")) }) }
                listOf(ShapeType.AREA to tr("Fields"), ShapeType.DISTANCE to tr("Distances"), ShapeType.POINT to tr("Markers")).forEach { (t, label) ->
                    val n = counts[t] ?: 0
                    if (n > 0) item { FilterChip(selected = state.type == t, onClick = { vm.setType(if (state.type == t) null else t) }, label = { Text("$label $n") }) }
                }
                if (state.items.any { it.duplicate }) item {
                    FilterChip(selected = state.hideDuplicates, onClick = { vm.setHideDuplicates(!state.hideDuplicates) }, label = { Text(tr("Hide already saved")) })
                }
            }

            LazyColumn(Modifier.fillMaxSize()) {
                items(state.visible, key = { it.key }) { item ->
                    val selected = item.key in state.selected
                    ListItem(
                        modifier = Modifier.clickable { vm.toggle(item.key) },
                        colors = ListItemDefaults.colors(
                            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent,
                        ),
                        leadingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = selected, onCheckedChange = { vm.toggle(item.key) })
                                ShapeThumbnail(item.shape.points, item.shape.type, item.shape.color ?: FileTransfer.DEFAULT_COLOR)
                            }
                        },
                        headlineContent = { Text(item.shape.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column {
                                Text(
                                    when (item.shape.type) {
                                        ShapeType.AREA -> Units.formatArea(item.area, settings.areaUnit, settings.bighaSqFt) +
                                            " · " + Units.formatDistance(item.length, settings.distanceUnit)
                                        ShapeType.DISTANCE -> Units.formatDistance(item.length, settings.distanceUnit)
                                        ShapeType.POINT -> tr("Marker")
                                    }
                                )
                                Text(
                                    listOfNotNull(item.fileName, item.shape.folderName?.let { "📁 $it" }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (item.duplicate) Text(
                                    tr("Already in My files"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                        trailingContent = {
                            IconButton(onClick = { renaming = item }) { Icon(Icons.Filled.Edit, tr("Rename before importing")) }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    renaming?.let { item ->
        var text by remember(item.key) { mutableStateOf(item.shape.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(tr("Rename")) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(item.key, text); renaming = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(tr("Cancel")) } },
        )
    }

    if (showAssign) {
        AssignFolderDialog(
            count = state.selected.size,
            fileFolders = state.fileFolders,
            folders = state.folders,
            counts = state.folderCounts,
            onDismiss = { showAssign = false },
            onImport = { choice, tags -> showAssign = false; vm.import(choice, tags) },
        )
    }
}

/** Small drawing of a shape, scaled to fit. */
@Composable
private fun ShapeThumbnail(points: List<LatLng>, type: ShapeType, color: Int) {
    val c = Color(color or 0xFF000000.toInt())
    Box(
        Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(40.dp)) {
            if (points.isEmpty()) return@Canvas
            val lat0 = points.sumOf { it.lat } / points.size
            val kx = cos(Math.toRadians(lat0))
            val xs = points.map { it.lng * kx }; val ys = points.map { it.lat }
            val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
            val span = maxOf(maxX - minX, maxY - minY).takeIf { it > 0 } ?: 1.0
            val s = (size.minDimension * 0.9f) / span.toFloat()
            val cx = size.width / 2; val cy = size.height / 2
            val mx = (minX + maxX) / 2; val my = (minY + maxY) / 2
            val pts = points.indices.map { Offset(cx + ((xs[it] - mx) * s).toFloat(), cy - ((ys[it] - my) * s).toFloat()) }
            if (type == ShapeType.POINT || pts.size == 1) {
                drawCircle(c, radius = 6.dp.toPx(), center = Offset(cx, cy))
                return@Canvas
            }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
                if (type == ShapeType.AREA) close()
            }
            if (type == ShapeType.AREA) drawPath(path, c.copy(alpha = 0.35f))
            drawPath(path, c, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Composable
private fun AssignFolderDialog(
    count: Int,
    fileFolders: List<String>,
    folders: List<FolderEntity>,
    counts: Map<Long?, Int>,
    onDismiss: () -> Unit,
    onImport: (FolderChoice, String) -> Unit,
) {
    var choice by remember { mutableStateOf<FolderChoice>(if (fileFolders.isNotEmpty()) FolderChoice.KeepFromFile else FolderChoice.None) }
    var search by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf("") }
    val shown = folders.filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }

    @Composable
    fun option(selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, trailing: String?, onClick: () -> Unit) {
        ListItem(
            modifier = Modifier
                .clickable(onClick = onClick)
                .border(if (selected) 2.dp else 0.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp)),
            leadingContent = { Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
            headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (sub != null) {
                { Text(sub, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            } else null,
            trailingContent = if (trailing != null) {
                { Text(trailing, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else null,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((tr("Put") + " $count item(s) in")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    placeholder = { Text(tr("Search folders")) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    if (fileFolders.isNotEmpty() && search.isBlank()) item {
                        option(
                            choice == FolderChoice.KeepFromFile && !creating, Icons.Filled.SnippetFolder,
                            tr("Keep folders from the file"),
                            fileFolders.take(4).joinToString(", ") + if (fileFolders.size > 4) "…" else "",
                            null,
                        ) { choice = FolderChoice.KeepFromFile; creating = false }
                    }
                    if (search.isBlank()) item {
                        option(choice == FolderChoice.None && !creating, Icons.Filled.FolderOff, tr("Without folder"), null, "${counts[null] ?: 0}") {
                            choice = FolderChoice.None; creating = false
                        }
                    }
                    items(shown, key = { it.id }) { f ->
                        option(choice == FolderChoice.Existing(f.id) && !creating, Icons.Filled.Folder, f.name, null, "${counts[f.id] ?: 0}") {
                            choice = FolderChoice.Existing(f.id); creating = false
                        }
                    }
                    item {
                        option(creating, Icons.Filled.CreateNewFolder, tr("New folder"), null, null) {
                            creating = true
                            if (newName.isBlank()) newName = search
                        }
                    }
                }
                if (creating) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text(tr("New folder name")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it },
                    label = { Text(tr("Add tags to all (optional)")) },
                    placeholder = { Text("e.g. survey, 2026") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onImport(if (creating) FolderChoice.New(newName) else choice, tags) },
                enabled = !creating || newName.isNotBlank(),
            ) { Text(tr("Import")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Back")) } },
    )
}
