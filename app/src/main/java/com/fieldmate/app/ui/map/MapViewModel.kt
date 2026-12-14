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
import com.fieldmate.app.kml.FileTransfer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MapState(
    val mode: ShapeType = ShapeType.AREA,
    val points: List<LatLng> = emptyList(),
    val redo: List<LatLng> = emptyList(),
    val editing: ShapeEntity? = null,
    val recording: Boolean = false,
    /** Increases each time the map should zoom to fit the current shape. */
    val fitRequest: Int = 0,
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

class MapViewModel(private val dao: FieldDao) : ViewModel() {
    private val _state = MutableStateFlow(MapState())
    val state: StateFlow<MapState> = _state.asStateFlow()

    val folders: StateFlow<List<FolderEntity>> =
        dao.observeFolders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var loadedId: Long? = null

    fun load(shapeId: Long?) {
        if (shapeId == null || shapeId == loadedId) return
        loadedId = shapeId
        viewModelScope.launch {
            val shape = dao.getShape(shapeId) ?: return@launch
            _state.update {
                MapState(
                    mode = shape.shapeType,
                    points = shape.latLngs,
                    editing = shape,
                    fitRequest = it.fitRequest + 1,
                )
            }
        }
    }

    fun setMode(mode: ShapeType) = _state.update {
        val pts = if (mode == ShapeType.POINT) it.points.take(1) else it.points
        it.copy(mode = mode, points = pts, redo = emptyList())
    }

    fun addPoint(p: LatLng) = _state.update {
        if (it.mode == ShapeType.POINT) it.copy(points = listOf(p), redo = emptyList())
        else it.copy(points = it.points + p, redo = emptyList())
    }

    fun movePoint(index: Int, p: LatLng) = _state.update {
        if (index !in it.points.indices) it
        else it.copy(points = it.points.toMutableList().also { list -> list[index] = p })
    }

    fun undo() = _state.update {
        if (it.points.isEmpty()) it
        else it.copy(points = it.points.dropLast(1), redo = it.redo + it.points.last())
    }

    fun redo() = _state.update {
        if (it.redo.isEmpty()) it
        else it.copy(points = it.points + it.redo.last(), redo = it.redo.dropLast(1))
    }

    fun clear() = _state.update { it.copy(points = emptyList(), redo = emptyList(), recording = false) }

    /** Starts a brand new measurement (forgets the shape being edited). */
    fun newShape() {
        loadedId = null
        _state.update { MapState(mode = it.mode) }
    }

    fun setRecording(on: Boolean) = _state.update { it.copy(recording = on) }

    /** Adds a GPS fix while walking, skipping jitter closer than 2 m to the last point. */
    fun onGpsFix(p: LatLng, accuracyM: Float) {
        val s = _state.value
        if (!s.recording || accuracyM > 25f) return
        val last = s.points.lastOrNull()
        if (last != null && Geo.distance(last, p) < 2.0) return
        addPoint(p)
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun save(name: String, folderId: Long?, newFolderName: String?, tags: String, notes: String, color: Int, asCopy: Boolean) {
        val s = _state.value
        if (!s.canSave) return
        viewModelScope.launch {
            val targetFolder = if (!newFolderName.isNullOrBlank()) {
                dao.insertFolder(FolderEntity(name = newFolderName.trim()))
            } else folderId
            val now = System.currentTimeMillis()
            val base = s.editing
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
            val saved = if (entity.id == 0L) {
                entity.copy(id = dao.insertShape(entity))
            } else {
                dao.updateShape(entity); entity
            }
            loadedId = saved.id
            _state.update { it.copy(editing = saved, message = "Saved \"${saved.name}\"") }
        }
    }

    companion object {
        val COLORS = listOf(
            FileTransfer.DEFAULT_COLOR,
            0xFF1565C0.toInt(),
            0xFFC62828.toInt(),
            0xFFF9A825.toInt(),
            0xFF6A1B9A.toInt(),
            0xFFEF6C00.toInt(),
            0xFF00838F.toInt(),
            0xFF37474F.toInt(),
        )
    }
}
