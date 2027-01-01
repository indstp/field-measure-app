package com.fieldmate.app.ui.map

import com.fieldmate.app.i18n.tr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.ReadyShape
import com.fieldmate.app.geo.ShapeDraft
import com.fieldmate.app.geo.SizeField
import com.fieldmate.app.formats.ExportFormat
import com.fieldmate.app.formats.FileTransfer
import com.fieldmate.app.formats.PlacemarkOptions
import com.fieldmate.app.formats.cornerPlacemarks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.fieldmate.app.data.PlacemarkEntity
import com.fieldmate.app.geo.GeometryOps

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
    /** True while GPS adds points automatically as you walk. */
    val recording: Boolean = false,
    /** True while the walk-to-measure panel is open (recording or paused). */
    val gpsOn: Boolean = false,
    /** Walk mode where you press a button at each corner instead of tracking the whole path. */
    val gpsCornersOnly: Boolean = false,
    val gpsFix: LatLng? = null,
    /** Accuracy of the last GPS fix in metres, or null before the first fix. */
    val gpsAccuracy: Float? = null,
    /** Increases each time the map should zoom to [fitPoints]. */
    val fitRequest: Int = 0,
    val fitPoints: List<LatLng> = emptyList(),
    val message: String? = null,
    /** Extra tool active on the map. */
    val tool: MapTool = MapTool.NONE,
    /** Line being drawn to split a field. */
    val splitLine: List<LatLng> = emptyList(),
    /** The saved shape whose placemarks are being edited. */
    val placemarkShape: ShapeEntity? = null,
    val placemarkAddByTap: Boolean = true,
    /** A spot whose coordinates are being shown. */
    val inspect: LatLng? = null,
    /** A ready-made shape being placed; it stays apart from [points] until it is saved or its corners are edited. */
    val draft: ShapeDraft? = null,
    /** Words being placed on the map: a marker whose name they become. */
    val caption: String = "",
    /** True while other saved fields are hidden, until this measurement ends. */
    val hideOthers: Boolean = false,
) {
    /** What saving would store as one shape. */
    val outline: List<LatLng> get() = draft?.frame ?: points
    /** True while the next finger stroke draws the outline. */
    val drawing: Boolean get() = editing && tool == MapTool.DRAW && points.isEmpty() && draft == null && !gpsOn && mode != ShapeType.POINT
    val area: Double get() = when {
        draft != null -> draft.outlines.sumOf { Geo.area(it) }
        mode == ShapeType.AREA -> Geo.area(points)
        else -> 0.0
    }
    val length: Double get() = if (draft != null) Geo.perimeter(draft.frame) else when (mode) {
        ShapeType.AREA -> Geo.perimeter(points)
        ShapeType.DISTANCE -> Geo.pathLength(points)
        ShapeType.POINT -> 0.0
    }
    val canSave: Boolean get() = draft != null || when (mode) {
        ShapeType.AREA -> points.size >= 3
        ShapeType.DISTANCE -> points.size >= 2
        ShapeType.POINT -> points.size == 1
    }
}

enum class MapTool { NONE, MOVE, SPLIT, PLACEMARKS, DRAW }

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(private val dao: FieldDao, private val transfer: FileTransfer) : ViewModel() {
    private val _state = MutableStateFlow(MapState())
    val state: StateFlow<MapState> = _state.asStateFlow()

    val folders: StateFlow<List<FolderEntity>> =
        dao.observeFolders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shapes: StateFlow<List<ShapeEntity>> =
        dao.observeShapes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var focusedId: Long? = null

    /** Placemarks of the field in placemark mode. */
    val placemarks: StateFlow<List<PlacemarkEntity>> = _state
        .map { it.placemarkShape?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.observePlacemarks(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---------------- Point info ----------------

    fun inspect(p: LatLng?) = _state.update { it.copy(inspect = p) }

    // ---------------- Editing tools ----------------

    /** Replaces all corners (from the coordinates list), with undo. */
    fun setPoints(points: List<LatLng>) {
        val s = _state.value
        if (!s.editing) return
        val next = if (s.mode == ShapeType.POINT) points.take(1) else points
        change(next, -1)
        _state.update { it.copy(fitRequest = it.fitRequest + 1, fitPoints = next) }
    }

    fun toggleMove() = _state.update {
        if (!it.editing) it else it.copy(tool = if (it.tool == MapTool.MOVE) MapTool.NONE else MapTool.MOVE, selectedVertex = -1)
    }

    private var moveBase: List<LatLng> = emptyList()

    fun beginMove() {
        moveBase = _state.value.points
        beginDrag()
    }

    /** Moves the whole shape by an offset from where the move started. */
    fun moveBy(dLat: Double, dLng: Double) = _state.update {
        if (moveBase.isEmpty()) it else it.copy(points = moveBase.map { p -> LatLng(p.lat + dLat, p.lng + dLng) })
    }

    /** Joins the shape being edited with another saved field. */
    fun mergeWith(otherId: Long) {
        viewModelScope.launch {
            val other = dao.getShape(otherId) ?: return@launch
            when (val r = GeometryOps.merge(_state.value.points, other.latLngs)) {
                is GeometryOps.Result.One -> {
                    change(r.points, -1)
                    _state.update { it.copy(message = "Merged with \"${other.name}\". Save to keep it; the other field is not changed.") }
                }
                is GeometryOps.Result.Failed -> _state.update { it.copy(message = r.reason) }
                is GeometryOps.Result.Many -> Unit
            }
        }
    }

    /** Cuts away parts that overlap other saved fields. */
    fun trimOverlaps() {
        val s = _state.value
        val others = shapes.value.filter { it.shapeType == ShapeType.AREA && it.id != s.editingShape?.id }.map { it.latLngs }
        when (val r = GeometryOps.trim(s.points, others)) {
            is GeometryOps.Result.One -> { change(r.points, -1); _state.update { it.copy(message = tr("Overlaps removed")) } }
            is GeometryOps.Result.Many -> {
                change(r.pieces[0], -1)
                _state.update { it.copy(message = "Overlaps removed. The field was cut into ${r.pieces.size} parts; kept the largest.") }
            }
            is GeometryOps.Result.Failed -> _state.update { it.copy(message = r.reason) }
        }
    }

    fun duplicate(shapeId: Long) = viewModelScope.launch {
        val s = dao.getShape(shapeId) ?: return@launch
        val now = System.currentTimeMillis()
        val id = dao.insertShape(s.copy(id = 0, name = "${s.name} (copy)", createdAt = now, updatedAt = now))
        val pms = dao.getPlacemarks(listOf(shapeId))
        if (pms.isNotEmpty()) dao.insertPlacemarks(pms.map { it.copy(id = 0, shapeId = id) })
        _state.update { it.copy(selectedShapeId = id, message = "Duplicated as \"${s.name} (copy)\"") }
    }

    // ---------------- Ready-made shapes, words and drawing ----------------

    /** Puts a ready-made shape on the map, ready to be moved and turned. */
    fun startDraft(kind: ReadyShape, sizes: Map<SizeField, Double>, at: LatLng) = _state.update {
        if (!it.editing) return@update it
        val d = ShapeDraft(kind, sizes, at)
        it.copy(draft = d, tool = MapTool.NONE, selectedVertex = -1, inspect = null, fitRequest = it.fitRequest + 1, fitPoints = d.frame)
    }

    fun resizeDraft(sizes: Map<SizeField, Double>) = _state.update {
        val d = it.draft?.copy(sizes = sizes) ?: return@update it
        it.copy(draft = d, fitRequest = it.fitRequest + 1, fitPoints = d.frame)
    }

    fun turnDraft(degrees: Double) = _state.update { it.copy(draft = it.draft?.copy(turn = (degrees + 360) % 360)) }
    fun moveDraft(to: LatLng) = _state.update { it.copy(draft = it.draft?.copy(center = to)) }
    fun cancelDraft() = _state.update { it.copy(draft = null) }

    /** Turns the placed shape into ordinary corners, which can be dragged one by one. */
    fun draftToCorners() {
        val d = _state.value.draft ?: return
        if (d.kind == ReadyShape.PLOTS) return
        change(d.frame, -1)
        _state.update { it.copy(draft = null) }
    }

    /** Saves every plot as its own field, together in a new folder. */
    fun savePlots(namePrefix: String, folderName: String, color: Int) {
        val d = _state.value.draft ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val prefix = namePrefix.trim().ifEmpty { tr("Plot") }
            val plots = d.outlines.mapIndexed { i, o ->
                ShapeEntity(
                    name = "$prefix ${i + 1}", type = ShapeType.AREA.name, points = PointCodec.encode(o), color = color,
                    areaSqM = Geo.area(o), lengthM = Geo.perimeter(o), createdAt = now, updatedAt = now,
                )
            }
            val ids = dao.insertInNewFolder(FolderEntity(name = folderName.trim().ifEmpty { tr("Plots") }), plots)
            if (transfer.settings.settings.value.autoCornerNumbers) plots.zip(ids).forEach { (p, id) -> addCornerPlacemarks(p.copy(id = id)) }
            _state.update {
                MapState(fitRequest = it.fitRequest + 1, fitPoints = d.frame, message = tr("Saved") + ": ${plots.size} × ${tr("Plots")}")
            }
        }
    }

    /** Puts [words] on the map as a marker with that name. */
    fun startText(words: String, at: LatLng) = _state.update {
        MapState(editing = true, mode = ShapeType.POINT, points = listOf(at), caption = words, hideOthers = it.hideOthers, fitRequest = it.fitRequest)
    }

    fun toggleDraw() = _state.update {
        if (!it.editing) it else it.copy(tool = if (it.tool == MapTool.DRAW) MapTool.NONE else MapTool.DRAW)
    }

    /** Uses a line drawn with the finger as the corners. */
    fun finishDraw(path: List<LatLng>) {
        val s = _state.value
        if (!s.drawing || path.size < (if (s.mode == ShapeType.AREA) 3 else 2)) return
        change(path, -1)
        _state.update { it.copy(tool = MapTool.NONE) }
    }

    fun toggleHideOthers() = _state.update { if (it.editing) it.copy(hideOthers = !it.hideOthers) else it }

    // ---------------- Split ----------------

    fun startSplit(shapeId: Long) {
        viewModelScope.launch {
            val shape = dao.getShape(shapeId) ?: return@launch
            _state.update {
                MapState(tool = MapTool.SPLIT, selectedShapeId = shape.id, fitRequest = it.fitRequest + 1, fitPoints = shape.latLngs)
            }
        }
    }

    fun addSplitPoint(p: LatLng) = _state.update { it.copy(splitLine = it.splitLine + p) }
    fun undoSplitPoint() = _state.update { it.copy(splitLine = it.splitLine.dropLast(1)) }
    fun cancelTool() = _state.update { it.copy(tool = MapTool.NONE, splitLine = emptyList(), placemarkShape = null) }

    fun applySplit() {
        val s = _state.value
        val id = s.selectedShapeId ?: return
        viewModelScope.launch {
            val shape = dao.getShape(id) ?: return@launch
            when (val r = GeometryOps.split(shape.latLngs, s.splitLine)) {
                is GeometryOps.Result.Many -> {
                    val now = System.currentTimeMillis()
                    fun entity(pts: List<LatLng>, n: Int, keepId: Boolean) = shape.copy(
                        id = if (keepId) shape.id else 0,
                        name = "${shape.name} (${n})",
                        points = PointCodec.encode(pts),
                        areaSqM = Geo.area(pts), lengthM = Geo.perimeter(pts),
                        createdAt = if (keepId) shape.createdAt else now, updatedAt = now,
                    )
                    dao.updateShape(entity(r.pieces[0], 1, true))
                    r.pieces.drop(1).forEachIndexed { i, pts -> dao.insertShape(entity(pts, i + 2, false)) }
                    _state.update {
                        it.copy(tool = MapTool.NONE, splitLine = emptyList(), message = (tr("Split into") + " ${r.pieces.size} fields"))
                    }
                }
                is GeometryOps.Result.Failed -> _state.update { it.copy(message = r.reason) }
                is GeometryOps.Result.One -> Unit
            }
        }
    }

    // ---------------- Placemarks ----------------

    fun startPlacemarks(shapeId: Long) {
        viewModelScope.launch {
            val shape = dao.getShape(shapeId) ?: return@launch
            _state.update {
                MapState(
                    tool = MapTool.PLACEMARKS, placemarkShape = shape, selectedShapeId = shape.id,
                    placemarkAddByTap = true,
                    fitRequest = it.fitRequest + 1, fitPoints = shape.latLngs,
                )
            }
        }
    }

    fun setPlacemarkAddByTap(on: Boolean) = _state.update { it.copy(placemarkAddByTap = on) }

    private fun nextPlacemarkName(existing: List<PlacemarkEntity>): String {
        val maxNumber = existing.mapNotNull { it.name.trim().toIntOrNull() }.maxOrNull() ?: 0
        return (maxNumber + 1).toString()
    }

    fun addPlacemark(p: LatLng) {
        val shape = _state.value.placemarkShape ?: return
        viewModelScope.launch {
            val existing = placemarks.value
            dao.insertPlacemarks(listOf(PlacemarkEntity(
                shapeId = shape.id, name = nextPlacemarkName(existing), lat = p.lat, lng = p.lng,
                sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            )))
        }
    }

    /** Adds a numbered placemark on every corner that doesn't have one yet. */
    fun numberCorners() {
        val shape = _state.value.placemarkShape ?: return
        numberCornersOf(shape)
    }

    /** Adds placemarks 1, 2, 3… on every corner of [shape] that does not have one yet. */
    fun numberCornersOf(shape: ShapeEntity) = viewModelScope.launch {
        val added = addCornerPlacemarks(shape)
        _state.update {
            it.copy(message = if (added == 0) tr("Every corner already has a placemark") else (tr("Added") + " $added corner placemarks"))
        }
    }

    private suspend fun addCornerPlacemarks(shape: ShapeEntity): Int {
        if (shape.shapeType == ShapeType.POINT) return 0
        val existing = dao.getPlacemarks(listOf(shape.id))
        val start = existing.maxOfOrNull { it.sortOrder } ?: 0
        val new = cornerPlacemarks(shape, existing).mapIndexed { n, pm -> pm.copy(id = 0, sortOrder = start + n + 1) }
        if (new.isNotEmpty()) dao.insertPlacemarks(new)
        return new.size
    }

    fun renamePlacemark(pm: PlacemarkEntity, name: String, notes: String) = viewModelScope.launch {
        dao.updatePlacemark(pm.copy(name = name.trim().ifEmpty { pm.name }, notes = notes.trim()))
    }

    fun movePlacemark(id: Long, p: LatLng) = viewModelScope.launch {
        placemarks.value.firstOrNull { it.id == id }?.let { dao.updatePlacemark(it.copy(lat = p.lat, lng = p.lng, cornerIndex = null)) }
    }

    fun deletePlacemark(id: Long) = viewModelScope.launch { dao.deletePlacemark(id) }

    fun clearPlacemarks() {
        val shape = _state.value.placemarkShape ?: return
        viewModelScope.launch { dao.deletePlacemarksForShapes(listOf(shape.id)) }
    }

    /** Removes the most recently added placemark. */
    fun undoPlacemark() = viewModelScope.launch {
        placemarks.value.maxByOrNull { it.id }?.let { dao.deletePlacemark(it.id) }
    }

    /** Leaves placemark mode. Placemarks are stored as soon as they are added, so this just confirms it. */
    fun finishPlacemarks() {
        val n = placemarks.value.size
        _state.update {
            it.copy(tool = MapTool.NONE, splitLine = emptyList(), placemarkShape = null,
                message = if (n == 0) null else (tr("Saved") + " $n placemark(s)"))
        }
    }

    /** Numbers placemarks 1, 2, 3… in their current order. */
    fun renumberPlacemarks() = viewModelScope.launch {
        placemarks.value.forEachIndexed { i, pm -> dao.updatePlacemark(pm.copy(name = "${i + 1}", sortOrder = i + 1)) }
    }

    fun sharePlacemarks(format: ExportFormat) {
        val shape = _state.value.placemarkShape ?: return
        viewModelScope.launch {
            try {
                transfer.share(transfer.exportPlacemarks(shape.id, format))
            } catch (e: Exception) {
                _state.update { it.copy(message = (tr("Could not share") + ": ${e.message}")) }
            }
        }
    }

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

    /** Starts (true) or ends (false) walking with GPS. */
    fun setRecording(on: Boolean) = _state.update {
        if (on) it.copy(recording = !it.gpsCornersOnly, gpsOn = true)
        else it.copy(recording = false, gpsOn = false, gpsFix = null, gpsAccuracy = null)
    }

    /** Pauses or resumes automatic tracking without closing the walk panel. */
    fun pauseRecording(paused: Boolean) = _state.update { it.copy(recording = !paused && !it.gpsCornersOnly) }

    fun setCornersOnly(on: Boolean) = _state.update { it.copy(gpsCornersOnly = on, recording = !on && it.gpsOn) }

    /** Adds the current GPS position as a corner (corner-by-corner walking). */
    fun addGpsCorner() {
        val s = _state.value
        val p = s.gpsFix ?: return
        if ((s.gpsAccuracy ?: 99f) > 25f) return
        addPoint(p)
    }

    /** Adds a GPS fix while walking, skipping jitter closer than 2 m to the last point. */
    fun onGpsFix(p: LatLng, accuracyM: Float) {
        _state.update { it.copy(gpsFix = p, gpsAccuracy = accuracyM) }
        val s = _state.value
        if (!s.recording || !s.editing || accuracyM > 25f) return
        val last = s.points.lastOrNull()
        if (last != null && Geo.distance(last, p) < 2.0) return
        addPoint(p)
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun share(shapeId: Long, format: ExportFormat, placemarks: PlacemarkOptions = PlacemarkOptions()) = viewModelScope.launch {
        try {
            transfer.share(transfer.export(listOf(shapeId), format, false, placemarks))
        } catch (e: Exception) {
            _state.update { it.copy(message = (tr("Could not share") + ": ${e.message}")) }
        }
    }

    /** Saves owner, crop, survey number and notes of a field. */
    fun updateDetails(shapeId: Long, owner: String, crop: String, surveyNo: String, notes: String) = viewModelScope.launch {
        val s = dao.getShape(shapeId) ?: return@launch
        dao.updateShape(s.copy(owner = owner.trim(), crop = crop.trim(), surveyNo = surveyNo.trim(), notes = notes.trim(), updatedAt = System.currentTimeMillis()))
        _state.update { it.copy(message = tr("Details saved")) }
    }

    fun delete(shapeId: Long) = viewModelScope.launch {
        dao.deleteShapes(listOf(shapeId))
        _state.update { it.copy(selectedShapeId = null, message = tr("Deleted")) }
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
                name = name.trim().ifEmpty { tr("Untitled") },
                notes = notes.trim(),
                type = s.mode.name,
                points = PointCodec.encode(s.outline),
                color = color,
                folderId = targetFolder,
                tags = tags,
                areaSqM = s.area,
                lengthM = s.length,
                createdAt = if (base != null && !asCopy) base.createdAt else now,
                updatedAt = now,
                owner = base?.owner ?: "",
                crop = base?.crop ?: "",
                surveyNo = base?.surveyNo ?: "",
            )
            val id = if (entity.id == 0L) dao.insertShape(entity) else { dao.updateShape(entity); entity.id }
            if (base != null && !asCopy) {
                // Keep corner placemarks on their corners after editing.
                dao.getPlacemarks(listOf(id)).filter { it.cornerIndex != null }.forEach { pm ->
                    val p = s.outline.getOrNull(pm.cornerIndex!!)
                    if (p != null) dao.updatePlacemark(pm.copy(lat = p.lat, lng = p.lng))
                }
            }
            // The many short sides of a circle are not corners worth numbering.
            if (transfer.settings.settings.value.autoCornerNumbers && s.draft?.kind?.curved != true) addCornerPlacemarks(entity.copy(id = id))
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
