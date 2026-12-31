package com.fieldmate.app.ui.importer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.formats.FileTransfer
import com.fieldmate.app.formats.FolderChoice
import com.fieldmate.app.formats.MapPlot
import com.fieldmate.app.formats.ParsedFile
import com.fieldmate.app.formats.ParsedShape
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportItem(
    val key: Int,
    val shape: ParsedShape,
    val fileName: String,
    val duplicate: Boolean,
) {
    val area: Double = if (shape.type == ShapeType.AREA) Geo.area(shape.points) else 0.0
    val length: Double = when (shape.type) {
        ShapeType.AREA -> Geo.perimeter(shape.points)
        ShapeType.DISTANCE -> Geo.pathLength(shape.points)
        ShapeType.POINT -> 0.0
    }
}

data class ImportState(
    val loading: Boolean = true,
    val files: List<ParsedFile> = emptyList(),
    val items: List<ImportItem> = emptyList(),
    val visible: List<ImportItem> = emptyList(),
    val selected: Set<Int> = emptySet(),
    val query: String = "",
    val type: ShapeType? = null,
    val hideDuplicates: Boolean = false,
    val folders: List<FolderEntity> = emptyList(),
    val folderCounts: Map<Long?, Int> = emptyMap(),
    val importing: Boolean = false,
    val doneCount: Int? = null,
    /** Shapes already in My files, as [FileTransfer.duplicateKey]. */
    val savedKeys: Set<String> = emptySet(),
    /** Files with a map PDF that is still open. */
    val plotFiles: List<ParsedFile> = emptyList(),
) {
    val selectedItems get() = items.filter { it.key in selected }
    val fileFolders: List<String> get() = selectedItems.mapNotNull { it.shape.folderName }.distinctBy { it.lowercase() }
}

private data class Local(
    val loading: Boolean = true,
    val files: List<ParsedFile> = emptyList(),
    val items: List<ImportItem> = emptyList(),
    val selected: Set<Int> = emptySet(),
    val query: String = "",
    val type: ShapeType? = null,
    val hideDuplicates: Boolean = false,
    val importing: Boolean = false,
    val doneCount: Int? = null,
    val savedKeys: Set<String> = emptySet(),
    val plotFiles: List<ParsedFile> = emptyList(),
)

class ImportViewModel(private val dao: FieldDao, private val transfer: FileTransfer) : ViewModel() {
    private val local = MutableStateFlow(Local())
    private var loadedUris: List<Uri>? = null

    val state: StateFlow<ImportState> = combine(local, dao.observeFolders(), dao.observeShapes()) { l, folders, shapes ->
        val q = l.query.trim().lowercase()
        ImportState(
            loading = l.loading,
            files = l.files,
            items = l.items,
            visible = l.items.filter { item ->
                (l.type == null || item.shape.type == l.type) &&
                    (!l.hideDuplicates || !item.duplicate) &&
                    (q.isEmpty() || item.shape.name.lowercase().contains(q) || item.fileName.lowercase().contains(q) ||
                        (item.shape.folderName?.lowercase()?.contains(q) == true))
            },
            selected = l.selected,
            query = l.query,
            type = l.type,
            hideDuplicates = l.hideDuplicates,
            folders = folders,
            folderCounts = shapes.groupingBy { it.folderId }.eachCount(),
            importing = l.importing,
            doneCount = l.doneCount,
            savedKeys = l.savedKeys,
            plotFiles = l.plotFiles,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ImportState())

    fun load(uris: List<Uri>) {
        if (uris.isEmpty() || uris == loadedUris) return
        loadedUris = uris
        local.value = Local(loading = true)
        viewModelScope.launch {
            val files = transfer.parse(uris)
            val existing = transfer.existingKeys()
            var key = 0
            val items = files.flatMap { f ->
                f.shapes.map { s -> ImportItem(key++, s, f.name, FileTransfer.duplicateKey(s.name, s.points) in existing) }
            }
            local.value = Local(
                loading = false, files = files, items = items,
                selected = items.filter { !it.duplicate }.map { it.key }.toSet(),
                savedKeys = existing, plotFiles = files.filter { it.plotMap != null },
            )
        }
    }

    fun closePlotFile() = local.update { it.copy(plotFiles = it.plotFiles.drop(1)) }

    fun isSaved(plot: MapPlot, savedKeys: Set<String>) = FileTransfer.duplicateKey(plotName(plot), plot.points) in savedKeys

    /** Saves one plot of a map PDF as a field, in a folder named after the PDF. */
    fun savePlot(file: ParsedFile, plot: MapPlot) {
        val map = file.plotMap ?: return
        val shape = ParsedShape(
            name = plotName(plot),
            description = file.name + " · " + setName(map, plot.set) + "\n" + tr("Measured from the map drawing. The official land record may differ."),
            type = ShapeType.AREA, points = plot.points,
            folderName = file.name.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "").trim().ifEmpty { null },
            color = map.sets[plot.set].color, tags = "", surveyNo = plot.number.orEmpty(),
        )
        val key = FileTransfer.duplicateKey(shape.name, shape.points)
        if (key in local.value.savedKeys) return
        local.update { it.copy(savedKeys = it.savedKeys + key) }
        viewModelScope.launch { transfer.importShapes(listOf(shape), FolderChoice.KeepFromFile, "") }
    }

    fun setQuery(q: String) = local.update { it.copy(query = q) }
    fun setType(t: ShapeType?) = local.update { it.copy(type = t) }
    fun setHideDuplicates(v: Boolean) = local.update { it.copy(hideDuplicates = v) }
    fun toggle(key: Int) = local.update { if (key in it.selected) it.copy(selected = it.selected - key) else it.copy(selected = it.selected + key) }

    /** Selects every visible item, or clears them if all are already selected. */
    fun toggleAllVisible() {
        val visible = state.value.visible.map { it.key }.toSet()
        local.update {
            if (it.selected.containsAll(visible)) it.copy(selected = it.selected - visible) else it.copy(selected = it.selected + visible)
        }
    }

    fun rename(key: Int, name: String) = local.update { l ->
        l.copy(items = l.items.map { if (it.key == key) it.copy(shape = it.shape.copy(name = name.trim().ifEmpty { it.shape.name })) else it })
    }

    fun import(folder: FolderChoice, tags: String) {
        val chosen = state.value.selectedItems
        if (chosen.isEmpty()) return
        local.update { it.copy(importing = true) }
        viewModelScope.launch {
            val n = transfer.importShapes(chosen.map { it.shape }, folder, tags)
            local.update { it.copy(importing = false, doneCount = n) }
        }
    }
}
