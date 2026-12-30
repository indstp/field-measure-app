@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.fieldmate.app.ui.library

import com.fieldmate.app.i18n.tr

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.geo.Units
import com.fieldmate.app.formats.ExportFormat
import com.fieldmate.app.ui.share.ShareFormatDialog
import com.fieldmate.app.ui.tour.tourTarget
import java.text.DateFormat
import java.util.Date

/** Dialogs the library can show. */
private sealed interface LibDialog {
    data class Share(val ids: Set<Long>) : LibDialog
    data class SaveToDevice(val ids: Set<Long>) : LibDialog
    data class Move(val ids: Set<Long>) : LibDialog
    data class Tag(val ids: Set<Long>) : LibDialog
    data class Delete(val ids: Set<Long>) : LibDialog
    data class Rename(val shape: ShapeEntity) : LibDialog
    data object NewFolder : LibDialog
    data object ManageFolders : LibDialog
    data class RenameFolder(val folder: FolderEntity) : LibDialog
    data class DeleteFolder(val folder: FolderEntity) : LibDialog
}

@Composable
fun LibraryScreen(onOpenShape: (Long) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val vm: LibraryViewModel = viewModel(factory = viewModelFactory {
        initializer { LibraryViewModel(app.database.dao(), app.transfer) }
    })
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle()

    var dialog by remember { mutableStateOf<LibDialog?>(null) }
    var showFilter by remember { mutableStateOf(false) }
    var showPortfolio by remember { mutableStateOf(false) }
    if (showPortfolio) com.fieldmate.app.ui.value.PortfolioDialog(onDismiss = { showPortfolio = false })
    var pendingSaveIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingSaveFormat by remember { mutableStateOf(ExportFormat.KML) }
    var pendingSaveOptions by remember { mutableStateOf(com.fieldmate.app.formats.PlacemarkOptions()) }

    LaunchedEffect(message) {
        message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); vm.consumeMessage() }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) app.requestImport(uris)
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) vm.saveToDevice(uri, pendingSaveIds, pendingSaveFormat, pendingSaveOptions)
    }

    val selecting = state.selected.isNotEmpty()
    BackHandler(enabled = selecting) { vm.clearSelection() }

    Scaffold(
        // One banner pinned under the list, above the tabs. The Scaffold keeps it from covering any row.
        // Hidden while selecting files, so the selection tools have the screen to themselves.
        bottomBar = { if (!selecting) com.fieldmate.app.ads.BannerAd(compact = true) },
        topBar = {
            if (selecting) {
                SelectionBar(
                    count = state.selected.size,
                    onClose = vm::clearSelection,
                    onSelectAll = vm::selectAllVisible,
                    onShare = { dialog = LibDialog.Share(state.selected) },
                    onSave = { dialog = LibDialog.SaveToDevice(state.selected) },
                    onMove = { dialog = LibDialog.Move(state.selected) },
                    onTag = { dialog = LibDialog.Tag(state.selected) },
                    onDuplicate = { vm.duplicate(state.selected) },
                    onDelete = { dialog = LibDialog.Delete(state.selected) },
                )
            } else {
                var sortMenu by remember { mutableStateOf(false) }
                TopAppBar(
                    title = { Text("My files (${state.totalCount})") },
                    actions = {
                        IconButton(onClick = { showPortfolio = true }, modifier = Modifier.tourTarget("portfolio")) {
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = tr("My land value"))
                        }
                        IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.tourTarget("import")) {
                            Icon(Icons.Filled.FileOpen, contentDescription = tr("Import KML or KMZ"))
                        }
                        IconButton(onClick = { showFilter = true }) {
                            BadgedBox(badge = {
                                if (state.advanced.activeCount > 0) Badge { Text("${state.advanced.activeCount}") }
                            }) { Icon(Icons.Filled.FilterList, contentDescription = tr("Filter")) }
                        }
                        IconButton(onClick = { dialog = LibDialog.ManageFolders }) {
                            Icon(Icons.Filled.Folder, contentDescription = tr("Manage folders"))
                        }
                        Box {
                            IconButton(onClick = { sortMenu = true }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = tr("Sort"))
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                SortOrder.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text((if (s == state.sort) "✓ " else "") + s.label) },
                                        onClick = { vm.setSort(s); sortMenu = false },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).tourTarget("files_search"),
                placeholder = { Text(tr("Search names, notes, tags")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Clear search"))
                    }
                },
                singleLine = true,
            )
            FilledTonalButton(
                onClick = { importLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp),
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Open map PDF"))
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.filter == FolderFilter.All,
                        onClick = { vm.setFilter(FolderFilter.All) },
                        label = { Text((tr("All") + " ${state.totalCount}")) },
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter == FolderFilter.Unfiled,
                        onClick = { vm.setFilter(FolderFilter.Unfiled) },
                        label = { Text((tr("Unfiled") + " ${state.folderCounts[null] ?: 0}")) },
                    )
                }
                items(state.folders, key = { it.id }) { f ->
                    FilterChip(
                        selected = state.filter == FolderFilter.In(f.id),
                        onClick = { vm.setFilter(FolderFilter.In(f.id)) },
                        label = { Text("${f.name} ${state.folderCounts[f.id] ?: 0}") },
                        leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, Modifier.size(18.dp)) },
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { dialog = LibDialog.NewFolder },
                        label = { Text(tr("New folder")) },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, Modifier.size(18.dp)) },
                    )
                }
            }
            if (state.allTags.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.allTags) { t ->
                        FilterChip(
                            selected = state.tag.equals(t, ignoreCase = true),
                            onClick = { vm.setTag(if (state.tag.equals(t, ignoreCase = true)) null else t) },
                            label = { Text("#$t") },
                        )
                    }
                }
            }

            if (state.advanced.activeCount > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${state.advanced.activeCount} filter(s) on · ${state.shapes.size} shown",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.setAdvanced(AdvancedFilter()) }) { Text(tr("Clear filters")) }
                }
            }
            if (state.shapes.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.totalCount == 0) tr("No saved measurements yet.\nMeasure a field on the map, or import KML/KMZ files with the open-file button.")
                        else tr("Nothing matches this search or filter."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                if (!selecting) {
                    Text(
                        tr("Tip: long-press to select several files, then share, move, tag or delete them together."),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val folderNames = state.folders.associate { it.id to it.name }
                // One ad card after the 4th field, only once there are 5 or more, never while selecting.
                val showAd = !selecting && state.shapes.size >= 5
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(state.shapes, key = { _, it -> it.id }) { index, shape ->
                        ShapeRow(
                            shape = shape,
                            folderName = shape.folderId?.let { folderNames[it] },
                            settings = settings,
                            selecting = selecting,
                            selected = shape.id in state.selected,
                            onClick = { if (selecting) vm.toggleSelect(shape.id) else onOpenShape(shape.id) },
                            onLongClick = { vm.toggleSelect(shape.id) },
                            onShare = { dialog = LibDialog.Share(setOf(shape.id)) },
                            onRename = { dialog = LibDialog.Rename(shape) },
                            onMove = { dialog = LibDialog.Move(setOf(shape.id)) },
                            onDuplicate = { vm.duplicate(setOf(shape.id)) },
                            onDelete = { dialog = LibDialog.Delete(setOf(shape.id)) },
                        )
                        HorizontalDivider()
                        if (showAd && index == 3) com.fieldmate.app.ads.NativeAdCard()
                    }
                }
            }
        }
    }

    if (showFilter) {
        FilterSheet(
            initial = state.advanced,
            folders = state.folders,
            tags = state.allTags,
            maxArea = state.maxArea,
            maxLength = state.maxLength,
            settings = settings,
            matching = { a -> vm.countMatching(a) },
            onApply = { vm.setAdvanced(it); showFilter = false },
            onDismiss = { showFilter = false },
        )
    }

    when (val d = dialog) {
        null -> Unit
        is LibDialog.Share -> ShareFormatDialog(
            count = d.ids.size,
            placemarkCount = d.ids.sumOf { state.placemarkCounts[it] ?: 0 },
            cornerOption = settings.autoCornerNumbers,
            onDismiss = { dialog = null },
            onPick = { format, separate, pm -> vm.share(d.ids, format, separate, pm); dialog = null; vm.clearSelection() },
        )
        is LibDialog.SaveToDevice -> ShareFormatDialog(
            count = d.ids.size,
            saving = true,
            placemarkCount = d.ids.sumOf { state.placemarkCounts[it] ?: 0 },
            cornerOption = settings.autoCornerNumbers,
            onDismiss = { dialog = null },
            onPick = { format, _, pm ->
                pendingSaveIds = d.ids
                pendingSaveFormat = format
                pendingSaveOptions = pm
                dialog = null
                saveLauncher.launch(vm.suggestedFileName(d.ids, format))
            },
        )
        is LibDialog.Move -> MoveDialog(
            count = d.ids.size,
            folders = state.folders,
            onDismiss = { dialog = null },
            onMove = { folderId, newName -> vm.moveShapes(d.ids, folderId, newName); dialog = null },
        )
        is LibDialog.Tag -> TagDialog(
            count = d.ids.size,
            existing = state.allTags,
            onDismiss = { dialog = null },
            onApply = { tags, remove -> vm.addTags(d.ids, tags, remove); dialog = null },
        )
        is LibDialog.Delete -> ConfirmDialog(
            title = (tr("Delete") + " ${d.ids.size} item(s)?"),
            text = tr("This cannot be undone. Export or share them first if you need a copy."),
            confirm = tr("Delete"),
            onDismiss = { dialog = null },
            onConfirm = { vm.deleteShapes(d.ids); dialog = null },
        )
        is LibDialog.Rename -> TextInputDialog(
            title = tr("Rename"),
            initial = d.shape.name,
            onDismiss = { dialog = null },
            onDone = { vm.rename(d.shape, it); dialog = null },
        )
        LibDialog.NewFolder -> TextInputDialog(
            title = tr("New folder"),
            initial = "",
            onDismiss = { dialog = null },
            onDone = { vm.createFolder(it); dialog = null },
        )
        LibDialog.ManageFolders -> ManageFoldersDialog(
            folders = state.folders,
            counts = state.folderCounts,
            onDismiss = { dialog = null },
            onNew = { dialog = LibDialog.NewFolder },
            onRename = { dialog = LibDialog.RenameFolder(it) },
            onDelete = { dialog = LibDialog.DeleteFolder(it) },
        )
        is LibDialog.RenameFolder -> TextInputDialog(
            title = tr("Rename folder"),
            initial = d.folder.name,
            onDismiss = { dialog = LibDialog.ManageFolders },
            onDone = { vm.renameFolder(d.folder.id, it); dialog = LibDialog.ManageFolders },
        )
        is LibDialog.DeleteFolder -> ChoiceDialog(
            title = "Delete folder \"${d.folder.name}\"?",
            options = listOf(tr("Keep its files (move them to Unfiled)"), tr("Delete the files too")),
            onDismiss = { dialog = LibDialog.ManageFolders },
            onPick = { i -> vm.deleteFolder(d.folder.id, deleteContents = i == 1); dialog = LibDialog.ManageFolders },
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onMove: () -> Unit,
    onTag: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text("$count selected") },
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = tr("Cancel selection")) }
        },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Filled.SelectAll, contentDescription = tr("Select all")) }
            IconButton(onClick = onShare) { Icon(Icons.Filled.Share, contentDescription = tr("Share")) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("More")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Save to device")) }, onClick = { menu = false; onSave() })
                    DropdownMenuItem(text = { Text(tr("Move to folder")) }, onClick = { menu = false; onMove() })
                    DropdownMenuItem(text = { Text(tr("Add or remove tags")) }, onClick = { menu = false; onTag() })
                    DropdownMenuItem(text = { Text(tr("Duplicate")) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(tr("Delete")) }, onClick = { menu = false; onDelete() })
                }
            }
        },
    )
}

@Composable
private fun ShapeRow(
    shape: ShapeEntity,
    folderName: String?,
    settings: UserSettings,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val measure = when (shape.shapeType) {
        ShapeType.AREA -> Units.formatArea(shape.areaSqM, settings.areaUnit, settings.bighaSqFt) +
            " · " + Units.formatDistance(shape.lengthM, settings.distanceUnit)
        ShapeType.DISTANCE -> Units.formatDistance(shape.lengthM, settings.distanceUnit)
        ShapeType.POINT -> tr("Point")
    }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(shape.updatedAt))
    ListItem(
        modifier = Modifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        leadingContent = {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                Box(Modifier.size(20.dp).background(Color(shape.color), CircleShape))
            }
        },
        headlineContent = { Text(shape.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(measure)
                val extra = listOfNotNull(folderName?.let { "📁 $it" }, date).joinToString(" · ")
                Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (shape.tagList.isNotEmpty()) {
                    Text(
                        shape.tagList.joinToString(" ") { "#$it" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingContent = {
            if (!selecting) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Options")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Share")) }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text(tr("Rename")) }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text(tr("Move to folder")) }, onClick = { menu = false; onMove() })
                    DropdownMenuItem(text = { Text(tr("Duplicate")) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(tr("Delete")) }, onClick = { menu = false; onDelete() })
                }
            }
        },
    )
}

@Composable
private fun ChoiceDialog(title: String, options: List<String>, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { i, o ->
                    TextButton(onClick = { onPick(i) }, modifier = Modifier.fillMaxWidth()) {
                        Text(o, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun MoveDialog(count: Int, folders: List<FolderEntity>, onDismiss: () -> Unit, onMove: (Long?, String?) -> Unit) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((tr("Move") + " $count item(s) to")) },
        text = {
            LazyColumn {
                item {
                    TextButton(onClick = { onMove(null, null) }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Unfiled"), modifier = Modifier.fillMaxWidth())
                    }
                }
                items(folders, key = { it.id }) { f ->
                    TextButton(onClick = { onMove(f.id, null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("📁 ${f.name}", modifier = Modifier.fillMaxWidth())
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newName, onValueChange = { newName = it },
                            label = { Text(tr("Or a new folder")) }, singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { onMove(null, newName) }, enabled = newName.isNotBlank()) { Text(tr("Create")) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun TagDialog(count: Int, existing: List<String>, onDismiss: () -> Unit, onApply: (String, Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((tr("Tags for") + " $count item(s)")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text(tr("Tags, separated by commas")) }, singleLine = true,
                )
                if (existing.isNotEmpty()) {
                    Text(tr("Existing tags (tap to add):"), style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existing) { t ->
                            FilterChip(
                                selected = false,
                                onClick = { text = if (text.isBlank()) t else "$text, $t" },
                                label = { Text("#$t") },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onApply(text, true) }, enabled = text.isNotBlank()) { Text(tr("Remove")) }
                TextButton(onClick = { onApply(text, false) }, enabled = text.isNotBlank()) { Text(tr("Add")) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun ManageFoldersDialog(
    folders: List<FolderEntity>,
    counts: Map<Long?, Int>,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onRename: (FolderEntity) -> Unit,
    onDelete: (FolderEntity) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Folders")) },
        text = {
            if (folders.isEmpty()) {
                Text(tr("No folders yet. Create one to group your fields, for example by village, client or season."))
            } else LazyColumn {
                items(folders, key = { it.id }) { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📁 ${f.name} (${counts[f.id] ?: 0})", modifier = Modifier.weight(1f))
                        TextButton(onClick = { onRename(f) }) { Text(tr("Rename")) }
                        TextButton(onClick = { onDelete(f) }) { Text(tr("Delete")) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text(tr("New folder")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}

@Composable
private fun TextInputDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
