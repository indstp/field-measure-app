package com.fieldmate.app.ui.library

import com.fieldmate.app.i18n.tr

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.Tags
import com.fieldmate.app.formats.ExportFormat
import com.fieldmate.app.formats.PlacemarkOptions
import com.fieldmate.app.formats.FileTransfer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SortOrder(private val english: String) {
    NEWEST("Recently changed"),
    OLDEST("Oldest first"),
    NAME("Name A–Z"),
    AREA("Largest area"),
    ;

    val label: String get() = tr(english)
}

/** Which folder the list is showing. */
sealed interface FolderFilter {
    data object All : FolderFilter
    data object Unfiled : FolderFilter
    data class In(val id: Long) : FolderFilter
}

data class LibraryState(
    val shapes: List<ShapeEntity> = emptyList(),
    val totalCount: Int = 0,
    val folders: List<FolderEntity> = emptyList(),
    val folderCounts: Map<Long?, Int> = emptyMap(),
    val allTags: List<String> = emptyList(),
    val query: String = "",
    val filter: FolderFilter = FolderFilter.All,
    val tag: String? = null,
    val sort: SortOrder = SortOrder.NEWEST,
    val selected: Set<Long> = emptySet(),
    val advanced: AdvancedFilter = AdvancedFilter(),
    val maxArea: Double = 0.0,
    val maxLength: Double = 0.0,
    val placemarkCounts: Map<Long, Int> = emptyMap(),
)

enum class NotesFilter(val label: String) { ANY(tr("All")), WITH(tr("With notes")), WITHOUT(tr("Without notes")) }

/** Extra filters from the filter sheet. Ranges are in square metres / metres; null means no limit. */
data class AdvancedFilter(
    val types: Set<ShapeType> = emptySet(),
    val folders: Set<Long?> = emptySet(),
    val tags: Set<String> = emptySet(),
    val notes: NotesFilter = NotesFilter.ANY,
    val placemarks: NotesFilter = NotesFilter.ANY,
    val dateFrom: Long? = null,
    val dateTo: Long? = null,
    val areaMin: Double? = null,
    val areaMax: Double? = null,
    val lengthMin: Double? = null,
    val lengthMax: Double? = null,
) {
    val activeCount: Int
        get() = listOf(
            types.isNotEmpty(), folders.isNotEmpty(), tags.isNotEmpty(), notes != NotesFilter.ANY,
            placemarks != NotesFilter.ANY, dateFrom != null || dateTo != null,
            areaMin != null || areaMax != null, lengthMin != null || lengthMax != null,
        ).count { it }

    fun matches(s: ShapeEntity, placemarkCount: Int): Boolean {
        if (types.isNotEmpty() && s.shapeType !in types) return false
        if (folders.isNotEmpty() && s.folderId !in folders) return false
        if (tags.isNotEmpty() && s.tagList.none { t -> tags.any { it.equals(t, ignoreCase = true) } }) return false
        when (notes) {
            NotesFilter.WITH -> if (s.notes.isBlank()) return false
            NotesFilter.WITHOUT -> if (s.notes.isNotBlank()) return false
            NotesFilter.ANY -> Unit
        }
        when (placemarks) {
            NotesFilter.WITH -> if (placemarkCount == 0) return false
            NotesFilter.WITHOUT -> if (placemarkCount > 0) return false
            NotesFilter.ANY -> Unit
        }
        if (dateFrom != null && s.createdAt < dateFrom) return false
        if (dateTo != null && s.createdAt > dateTo) return false
        if (areaMin != null && s.areaSqM < areaMin) return false
        if (areaMax != null && s.areaSqM > areaMax) return false
        if (lengthMin != null && s.lengthM < lengthMin) return false
        if (lengthMax != null && s.lengthM > lengthMax) return false
        return true
    }
}

private data class Filters(
    val query: String = "",
    val filter: FolderFilter = FolderFilter.All,
    val tag: String? = null,
    val sort: SortOrder = SortOrder.NEWEST,
    val advanced: AdvancedFilter = AdvancedFilter(),
)

class LibraryViewModel(private val dao: FieldDao, private val transfer: FileTransfer) : ViewModel() {
    private val filters = MutableStateFlow(Filters())
    private val selected = MutableStateFlow<Set<Long>>(emptySet())
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val state: StateFlow<LibraryState> = combine(
        dao.observeShapes(), dao.observeFolders(), filters, selected, dao.observePlacemarkCounts(),
    ) { shapes, folders, f, sel, pmCounts ->
        val placemarkCount = pmCounts.associate { it.shapeId to it.count }
        allShapes = shapes
        val q = f.query.trim().lowercase()
        val visible = shapes
            .asSequence()
            .filter {
                when (val ff = f.filter) {
                    FolderFilter.All -> true
                    FolderFilter.Unfiled -> it.folderId == null
                    is FolderFilter.In -> it.folderId == ff.id
                }
            }
            .filter { f.tag == null || it.tagList.any { t -> t.equals(f.tag, ignoreCase = true) } }
            .filter { f.advanced.matches(it, placemarkCount[it.id] ?: 0) }
            .filter {
                q.isEmpty() || it.name.lowercase().contains(q) || it.notes.lowercase().contains(q) ||
                    it.tags.lowercase().contains(q)
            }
            .toList()
            .let { list ->
                when (f.sort) {
                    SortOrder.NEWEST -> list.sortedByDescending { it.updatedAt }
                    SortOrder.OLDEST -> list.sortedBy { it.createdAt }
                    SortOrder.NAME -> list.sortedBy { it.name.lowercase() }
                    SortOrder.AREA -> list.sortedByDescending { it.areaSqM }
                }
            }
        val ids = shapes.map { it.id }.toSet()
        LibraryState(
            shapes = visible,
            totalCount = shapes.size,
            folders = folders,
            folderCounts = shapes.groupingBy { it.folderId }.eachCount(),
            allTags = shapes.flatMap { it.tagList }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() },
            query = f.query,
            filter = f.filter,
            tag = f.tag,
            sort = f.sort,
            advanced = f.advanced,
            maxArea = shapes.maxOfOrNull { it.areaSqM } ?: 0.0,
            maxLength = shapes.maxOfOrNull { it.lengthM } ?: 0.0,
            placemarkCounts = placemarkCount,
            selected = sel intersect ids,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryState())

    fun setQuery(q: String) = filters.update { it.copy(query = q) }
    fun setFilter(f: FolderFilter) = filters.update { it.copy(filter = f) }
    fun setTag(tag: String?) = filters.update { it.copy(tag = tag) }
    fun setSort(s: SortOrder) = filters.update { it.copy(sort = s) }
    fun setAdvanced(a: AdvancedFilter) = filters.update { it.copy(advanced = a) }

    private var allShapes: List<ShapeEntity> = emptyList()

    /** How many saved items a filter would show (ignoring search and folder chips). */
    fun countMatching(a: AdvancedFilter): Int =
        allShapes.count { a.matches(it, state.value.placemarkCounts[it.id] ?: 0) }

    fun toggleSelect(id: Long) = selected.update { if (id in it) it - id else it + id }
    fun selectAllVisible() = selected.update { it + state.value.shapes.map { s -> s.id } }
    fun clearSelection() = selected.update { emptySet() }

    fun consumeMessage() { _message.value = null }

    fun deleteShapes(ids: Collection<Long>) = viewModelScope.launch {
        dao.deleteShapes(ids.toList())
        selected.update { it - ids.toSet() }
        _message.value = (tr("Deleted") + " ${ids.size} item(s)")
    }

    fun moveShapes(ids: Collection<Long>, folderId: Long?, newFolderName: String?) = viewModelScope.launch {
        val target = if (!newFolderName.isNullOrBlank()) dao.insertFolder(FolderEntity(name = newFolderName.trim())) else folderId
        dao.moveShapes(ids.toList(), target)
        selected.update { emptySet() }
        _message.value = (tr("Moved") + " ${ids.size} item(s)")
    }

    fun addTags(ids: Collection<Long>, tagsText: String, remove: Boolean) = viewModelScope.launch {
        val change = Tags.parse(tagsText)
        if (change.isEmpty()) return@launch
        val now = System.currentTimeMillis()
        val updated = dao.getShapes(ids.toList()).map { s ->
            val current = s.tagList
            val next = if (remove) current.filter { t -> change.none { it.equals(t, ignoreCase = true) } }
            else current + change.filter { c -> current.none { it.equals(c, ignoreCase = true) } }
            s.copy(tags = Tags.join(next), updatedAt = now)
        }
        dao.updateShapes(updated)
        _message.value = if (remove) (tr("Removed tags from") + " ${ids.size} item(s)") else (tr("Tagged") + " ${ids.size} item(s)")
    }

    fun rename(shape: ShapeEntity, name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        dao.updateShape(shape.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
    }

    fun duplicate(ids: Collection<Long>) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        val originals = dao.getShapes(ids.toList())
        val copies = originals.map { it.copy(id = 0, name = "${it.name} (copy)", createdAt = now, updatedAt = now) }
        val newIds = dao.insertShapes(copies)
        val pms = dao.getPlacemarks(originals.map { it.id }).groupBy { it.shapeId }
        originals.forEachIndexed { i, o ->
            pms[o.id]?.let { list -> dao.insertPlacemarks(list.map { it.copy(id = 0, shapeId = newIds[i]) }) }
        }
        selected.update { emptySet() }
        _message.value = (tr("Duplicated") + " ${copies.size} item(s)")
    }

    fun createFolder(name: String) = viewModelScope.launch {
        if (name.isNotBlank()) dao.insertFolder(FolderEntity(name = name.trim()))
    }

    fun renameFolder(id: Long, name: String) = viewModelScope.launch {
        if (name.isNotBlank()) dao.renameFolder(id, name.trim())
    }

    fun deleteFolder(id: Long, deleteContents: Boolean) = viewModelScope.launch {
        dao.deleteFolder(id, deleteContents)
        if (filters.value.filter == FolderFilter.In(id)) setFilter(FolderFilter.All)
    }

    fun share(ids: Collection<Long>, format: ExportFormat, separate: Boolean, placemarks: PlacemarkOptions = PlacemarkOptions()) = viewModelScope.launch {
        try {
            transfer.share(transfer.export(ids.toList(), format, separate, placemarks))
        } catch (e: Exception) {
            _message.value = (tr("Could not share") + ": ${e.message}")
        }
    }

    fun saveToDevice(uri: Uri, ids: Collection<Long>, format: ExportFormat, placemarks: PlacemarkOptions = PlacemarkOptions()) = viewModelScope.launch {
        try {
            transfer.saveTo(uri, ids.toList(), format, placemarks)
            _message.value = (tr("Saved") + " ${ids.size} item(s) to file")
        } catch (e: Exception) {
            _message.value = (tr("Could not save") + ": ${e.message}")
        }
    }

    fun suggestedFileName(ids: Collection<Long>, format: ExportFormat): String {
        val names = state.value.shapes.filter { it.id in ids }.map { it.name }
        val f = if (format == ExportFormat.IMAGE && ids.size > 1) "zip" else format.extension
        return transfer.suggestedFileName(ids.toList(), names, format).substringBeforeLast('.') + "." + f
    }
}
