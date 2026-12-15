package com.fieldmate.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.kml.ExportFormat
import com.fieldmate.app.kml.FileTransfer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MapState(
    /** True while drawing or changing a shape; false while just looking at saved fields. */
    val editing: Boolean = false,
    val mode: ShapeType = ShapeType.AREA,
    val points: List<LatLng> = emptyList(),
    val undo: List<List<LatLng>> = emptyList(),
    val redo: List<List<LatLng>> = emptyList(),
    val selectedVertex: Int = -1,
    /** The saved shape being changed, or null for a new one. */
    val editingShape: ShapeEntity? = null,
    /** The saved shape picked on the map while browsing. */
    val selectedShapeId: Long? = null,
    val recording: Boolean = false,
    /** Increases each time the map should zoom to [fitPoints]. */
    val fitRequest: Int = 0,
    val fitPoints: List<LatLng> = emptyList(),
    val message: String? = null,
) {
    val area: Double get() = if (mode == ShapeType.AREA) Geo.area(points) else 0.0
    val length: Double get() = when (mode) {
        ShapeType.AREA -> Geo.perimeter(points)
        ShapeType.DISTANCE -> Geo.pathLength(points)
        ShapeType.POINT -> 0.0
    }
    val canSave: Boolean get() = when (mode) {
        ShapeType.AREA -> points.size >= 3
        ShapeType.DISTANCE -> points.size >= 2
        ShapeType.POINT -> points.size == 1
    }
}

class MapViewModel(private val dao: FieldDao, private val transfer: FileTransfer) : ViewModel() {
    private val _state = MutableStateFlow(MapState())
    val state: StateFlow<MapState> = _state.asStateFlow()

    val folders: StateFlow<List<FolderEntity>> =
        dao.observeFolders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shapes: StateFlow<List<ShapeEntity>> =
        dao.observeShapes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var focusedId: Long? = null

    /** Shows a saved shape (opened from My files) and zooms to it. */
    fun focus(shapeId: Long?) {
        if (shapeId == null || shapeId == focusedId) return
        focusedId = shapeId
        viewModelScope.launch {
            val shape = dao.getShape(shapeId) ?: return@launch
            _state.update {
                MapState(selectedShapeId = shape.id, fitRequest = it.fitRequest + 1, fitPoints = shape.latLngs)
            }
        }
    }

    fun selectShape(id: Long?) = _state.update { if (it.editing) it else it.copy(selectedShapeId = id) }

    fun fitAll() {
        val all = shapes.value.flatMap { it.latLngs }
        if (all.isEmpty()) return
        _state.update { it.copy(fitRequest = it.fitRequest + 1, fitPoints = all) }
    }

    fun startNew(mode: ShapeType) = _state.update {
        MapState(editing = true, mode = mode, fitRequest = it.fitRequest)
    }

    fun startEdit(shapeId: Long) {
        viewModelScope.launch {
            val shape = dao.getShape(shapeId) ?: return@launch
            _state.update {
                MapState(
                    editing = true,
                    mode = shape.shapeType,
                    points = shape.latLngs,
                    editingShape = shape,
                    selectedShapeId = shape.id,
                    fitRequest = it.fitRequest,
                )
            }
        }
    }

    fun cancelEdit() = _state.update {
        MapState(selectedShapeId = it.editingShape?.id, fitRequest = it.fitRequest)
    }

    private fun change(newPoints: List<LatLng>, selected: Int) = _state.update {
        it.copy(points = newPoints, undo = (it.undo + listOf(it.points)).takeLast(200), redo = emptyList(), selectedVertex = selected)
    }

    fun addPoint(p: LatLng) {
        val s = _state.value
        if (!s.editing) return
        if (s.mode == ShapeType.POINT) change(listOf(p), 0) else change(s.points + p, s.points.size)
    }

    fun addPoints(list: List<LatLng>) {
        val s = _state.value
        if (!s.editing || list.isEmpty()) return
        val next = if (s.mode == ShapeType.POINT) list.take(1) else s.points + list
        change(next, next.size - 1)
        _state.update { it.copy(fitRequest = it.fitRequest + 1, fitPoints = next) }
    }

    fun selectVertex(i: Int) = _state.update { it.copy(selectedVertex = i) }

    /** Saves an undo step once, when a drag begins. */
    fun beginDrag() = _state.update { it.copy(undo = (it.undo + listOf(it.points)).takeLast(200), redo = emptyList()) }

    /** Live position while dragging (no undo step per movement). */
    fun dragVertex(i: Int, p: LatLng) = _state.update {
        if (i !in it.points.indices) it
        else it.copy(points = it.points.toMutableList().also { l -> l[i] = p }, selectedVertex = i)
    }

    fun insertVertex(index: Int, p: LatLng) {
        val s = _state.value
        val i = index.coerceIn(0, s.points.size)
        change(s.points.toMutableList().also { it.add(i, p) }, i)
    }

    fun deleteSelectedVertex() {
        val s = _state.value
        if (s.selectedVertex !in s.points.indices) return
        val next = s.points.toMutableList().also { it.removeAt(s.selectedVertex) }
        change(next, if (next.isEmpty()) -1 else (s.selectedVertex - 1).coerceAtLeast(0))
    }

    fun undo() = _state.update {
        if (it.undo.isEmpty()) it
        else it.copy(points = it.undo.last(), undo = it.undo.dropLast(1), redo = it.redo + listOf(it.points), selectedVertex = -1)
    }

    fun redo() = _state.update {
        if (it.redo.isEmpty()) it
        else it.copy(points = it.redo.last(), redo = it.redo.dropLast(1), undo = it.undo + listOf(it.points), selectedVertex = -1)
    }

    fun clearPoints() {
        if (_state.value.points.isNotEmpty()) change(emptyList(), -1)
        setRecording(false)
    }

    fun setRecording(on: Boolean) = _state.update { it.copy(recording = on) }

    /** Adds a GPS fix while walking, skipping jitter closer than 2 m to the last point. */
    fun onGpsFix(p: LatLng, accuracyM: Float) {
        val s = _state.value
        if (!s.recording || !s.editing || accuracyM > 25f) return
        val last = s.points.lastOrNull()
        if (last != null && Geo.distance(last, p) < 2.0) return
        addPoint(p)
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun share(shapeId: Long) = viewModelScope.launch {
        try {
            transfer.share(transfer.buildFiles(listOf(shapeId), ExportFormat.ONE_KML))
        } catch (e: Exception) {
            _state.update { it.copy(message = "Could not share: ${e.message}") }
        }
    }

    fun importFiles(uris: List<android.net.Uri>) = viewModelScope.launch {
        val r = transfer.import(uris)
        _state.update {
            it.copy(message = "Imported ${r.shapes} shape(s)" + if (r.failed > 0) ", ${r.failed} file(s) failed" else "")
        }
        kotlinx.coroutines.delay(300)
        fitAll()
    }

    fun delete(shapeId: Long) = viewModelScope.launch {
        dao.deleteShapes(listOf(shapeId))
        _state.update { it.copy(selectedShapeId = null, message = "Deleted") }
    }

    fun save(name: String, folderId: Long?, newFolderName: String?, tags: String, notes: String, color: Int, asCopy: Boolean) {
        val s = _state.value
        if (!s.canSave) return
        viewModelScope.launch {
            val targetFolder = if (!newFolderName.isNullOrBlank()) {
                dao.insertFolder(FolderEntity(name = newFolderName.trim()))
            } else folderId
            val now = System.currentTimeMillis()
            val base = s.editingShape
            val entity = ShapeEntity(
                id = if (base != null && !asCopy) base.id else 0,
                name = name.trim().ifEmpty { "Untitled" },
                notes = notes.trim(),
                type = s.mode.name,
                points = PointCodec.encode(s.points),
                color = color,
                folderId = targetFolder,
                tags = tags,
                areaSqM = s.area,
                lengthM = s.length,
                createdAt = if (base != null && !asCopy) base.createdAt else now,
                updatedAt = now,
            )
            val id = if (entity.id == 0L) dao.insertShape(entity) else { dao.updateShape(entity); entity.id }
            _state.update {
                MapState(selectedShapeId = id, fitRequest = it.fitRequest, message = "Saved \"${entity.name}\"")
            }
        }
    }

    companion object {
        val COLORS = listOf(
            FileTransfer.DEFAULT_COLOR,
            0xFF43A047.toInt(),
            0xFF1565C0.toInt(),
            0xFFC62828.toInt(),
            0xFFF9A825.toInt(),
            0xFF6A1B9A.toInt(),
            0xFFEF6C00.toInt(),
            0xFF00838F.toInt(),
        )

        /** Reads "lat, lng" pairs, one per line (also accepts spaces or semicolons). */
        fun parseCoordinates(text: String): List<LatLng> = text.lines().mapNotNull { line ->
            val nums = line.split(Regex("[,;\\s]+")).mapNotNull { it.trim().toDoubleOrNull() }
            if (nums.size < 2) return@mapNotNull null
            val (lat, lng) = nums
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) null else LatLng(lat, lng)
        }
    }
}
