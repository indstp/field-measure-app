@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.map

import com.fieldmate.app.ui.pro.findActivity
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Description
import com.fieldmate.app.i18n.tr
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pentagon
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Money
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Satellite
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.Alignment
import com.fieldmate.app.ui.tour.tourTarget
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.Tags
import com.fieldmate.app.geo.CoordFormat
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.ReadyShape
import com.fieldmate.app.geo.Units
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private enum class StartMethod { TAP, GPS, COORDINATES, SCAN, DRAW, SHAPE }

/** "  ·  Heading 2→3: 45.3° NE" for the part of a line that ends at the picked point, or its last part. */
private fun headingText(points: List<LatLng>, picked: Int): String {
    if (points.size < 2) return ""
    val to = if (picked in points.indices) picked.coerceAtLeast(1) else points.size - 1
    val which = if (points.size > 2) " $to→${to + 1}:" else ""
    return "   ·   " + tr("Heading") + which + " " + CoordFormat.heading(Geo.bearing(points[to - 1], points[to]))
}

@Composable
fun MapScreen(shapeId: Long?) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val adScope = androidx.compose.runtime.rememberCoroutineScope()
    val vm: MapViewModel = viewModel(factory = viewModelFactory {
        initializer { MapViewModel(app.database.dao(), app.transfer) }
    })
    val state by vm.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val shapes by vm.shapes.collectAsStateWithLifecycle()
    // Ask for a Play Store rating once the app has proved useful (a few saved fields).
    LaunchedEffect(shapes.size) {
        (context as? android.app.Activity)?.let { com.fieldmate.app.RatePrompt.maybeAsk(it, shapes.size) }
    }
    val settings by app.settings.settings.collectAsStateWithLifecycle()

    LaunchedEffect(shapeId) { vm.focus(shapeId) }

    // Hands-on measuring lesson: started from the ? menu, Settings or the tour, and moved on by what the person does.
    val lessonPrefs = remember { context.getSharedPreferences("measure_lesson", Context.MODE_PRIVATE) }
    val lesson = com.fieldmate.app.ui.tour.MeasureLesson
    LaunchedEffect(lesson.pendingStart) {
        if (!lesson.pendingStart) return@LaunchedEffect
        lesson.pendingStart = false
        lessonPrefs.edit().putBoolean("seen", true).apply()
        val now = vm.state.value
        if (now.editing && now.points.isNotEmpty()) { lesson.begin(); return@LaunchedEffect } // keep their own work
        if (!now.editing) vm.startNew(ShapeType.AREA)
        // A sample field around the middle of the map, then frame it.
        val c = LastCamera.center
        lesson.beginPractice(LatLng(c.latitude, c.longitude))
    }
    LaunchedEffect(state.points.size) { if (lesson.active) lesson.onCorners(state.points.size) }
    var lessonPoints by remember { mutableStateOf(state.points) }
    LaunchedEffect(state.points) {
        if (lesson.active && lessonPoints.size == state.points.size && lessonPoints.isNotEmpty() && lessonPoints != state.points) lesson.onCornerDragged()
        lessonPoints = state.points
    }
    // Undo in the practice lesson moves it on.
    LaunchedEffect(state.redo.size) {
        if (lesson.active && lesson.practice && lesson.step == 5 && state.redo.isNotEmpty()) lesson.next()
    }
    // Test builds only: jump straight to a practice step, so screenshots of every step can be taken.
    LaunchedEffect(Unit) {
        val k = lesson.debugStep
        if (k < 0) return@LaunchedEffect
        lesson.debugStep = -1
        kotlinx.coroutines.delay(3000)
        if (!vm.state.value.editing) vm.startNew(ShapeType.AREA)
        val c = LastCamera.center
        lesson.beginPractice(LatLng(c.latitude, c.longitude))
        val n = when (k) { 0 -> 0; 1 -> 4; else -> lesson.outline.size }
        lesson.outline.take(n).forEach { vm.addPoint(it) }
        lesson.jumpTo(k)
    }
    var wasEditing by remember { mutableStateOf(state.editing) }
    LaunchedEffect(state.editing) {
        if (wasEditing && !state.editing) lesson.stop()
        wasEditing = state.editing
    }

    var color by remember { mutableIntStateOf(MapViewModel.COLORS[0]) }
    LaunchedEffect(state.editingShape?.id) { state.editingShape?.let { color = it.color } }

    var showSave by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var detailsOf by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var methodFor by remember { mutableStateOf<ShapeType?>(null) }
    var showCoords by remember { mutableStateOf(false) }
    // Saved, so the scan is still open if the phone turned while the camera app was in front.
    var showScan by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showShapes by remember { mutableStateOf(false) }
    // The shape whose size is being typed.
    var sizing by remember { mutableStateOf<ReadyShape?>(null) }
    var shapeUnit by remember { mutableStateOf(shapeUnitFor(settings.distanceUnit)) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var shareId by remember { mutableStateOf<Long?>(null) }
    var showCoordsList by remember { mutableStateOf(false) }
    var cornersOf by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    var shareCorners by remember { mutableStateOf(false) }
    var showMerge by remember { mutableStateOf(false) }
    var editingPm by remember { mutableStateOf<com.fieldmate.app.data.PlacemarkEntity?>(null) }
    var sharePlacemarks by remember { mutableStateOf(false) }
    var confirmClearPm by remember { mutableStateOf(false) }
    var photosOf by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    var convertOf by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    val photoCountList by remember { app.database.dao().observePhotoCounts() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var valueOf by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    val allValues by remember { app.database.dao().observeAllValues() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val valuesByShape = remember(allValues) { allValues.groupBy { it.shapeId } }
    val fxRates by app.fx.rates.collectAsStateWithLifecycle()
    val photoCounts = remember(photoCountList) { photoCountList.associate { it.shapeId to it.count } }
    var confirmDelete by remember { mutableStateOf<com.fieldmate.app.data.ShapeEntity?>(null) }
    val placemarks by vm.placemarks.collectAsStateWithLifecycle()

    // GPS camera photos, shown as pins on the map.
    var showGpsCamera by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showGeoList by remember { mutableStateOf(false) }
    var viewingGeo by remember { mutableStateOf<com.fieldmate.app.data.GeoPhotoEntity?>(null) }
    val camPrefs = remember { context.getSharedPreferences("gps_camera", Context.MODE_PRIVATE) }
    var pinsOnMap by remember { mutableStateOf(camPrefs.getBoolean("pins", true)) }
    val geoPhotos by remember { app.database.dao().observeGeoPhotos() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val geoThumbs = remember { androidx.compose.runtime.mutableStateMapOf<Long, android.graphics.Bitmap>() }
    LaunchedEffect(geoPhotos) {
        for (p in geoPhotos.take(500)) {
            if (p.id in geoThumbs) continue
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.geoPhotos.thumbnail(p.fileName, 120) }
                ?.let { geoThumbs[p.id] = it }
        }
    }
    val geoPins = remember(geoPhotos, geoThumbs.size) {
        geoPhotos.take(500).map { GeoPin(it.id, it.lat, it.lng, geoThumbs[it.id]) }
    }

    // Location permission handling.
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
        if (hasLocation) pendingAction?.invoke()
        else Toast.makeText(context, tr("Location permission is needed for GPS features"), Toast.LENGTH_LONG).show()
        pendingAction = null
    }
    val withLocation: (() -> Unit) -> Unit = { action ->
        if (hasLocation) action() else {
            pendingAction = action
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        app.requestImport(uris)
    }

    val holder = remember { MapController(context) }

    // Frame the practice field of the measuring lesson when it appears.
    LaunchedEffect(com.fieldmate.app.ui.tour.MeasureLesson.outline) {
        val o = com.fieldmate.app.ui.tour.MeasureLesson.outline
        if (o.isNotEmpty()) holder.fitAbove(o)
    }
    val camera = remember { mutableStateOf(CameraInfo()) }
    val magSide = remember { mutableStateOf<Boolean?>(null) }
    remember(holder) { holder.onCamera = { camera.value = it }; holder.onMagnifier = { magSide.value = it }; true }
    var showSearch by remember { mutableStateOf(false) }
    // Set when a tap picks a corner: a new corner that close needs a closer zoom. Cleared by any change.
    var closeTap by remember(state.points, state.editing) { mutableStateOf<CloseTap?>(null) }
    val showCloseTap by remember(state.points, state.editing) {
        derivedStateOf { closeTap?.let { it.zoom < 20f && camera.value.zoom < it.zoom + 0.5f } == true }
    }
    val onCloseTap by rememberUpdatedState { again: Boolean -> closeTap = CloseTap(camera.value.zoom, again) }
    val editListener = remember(vm) {
        object : EditListener {
            override fun onSelect(index: Int) {
                onCloseTap(vm.state.value.selectedVertex == index)
                vm.selectVertex(index)
            }
            override fun onDragStart() = vm.beginDrag()
            override fun onDrag(index: Int, p: LatLng) = vm.dragVertex(index, p)
            override fun onInsert(index: Int, p: LatLng) = vm.insertVertex(index, p)
            override fun onMoveStart() = vm.beginMove()
            override fun onMoveBy(dLat: Double, dLng: Double) = vm.moveBy(dLat, dLng)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, holder) {
        var created = false
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> { holder.onCreate(); created = true }
                Lifecycle.Event.ON_START -> { holder.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { holder.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> { holder.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> { holder.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) holder.onPause()
            if (started) holder.onStop()
            if (created) holder.onDestroy()
        }
    }

    LaunchedEffect(hasLocation) { if (hasLocation) holder.enableLocation() }
    // When the app opens, fly to where the user is (once per app start).
    LaunchedEffect(Unit) {
        if (!LastCamera.located && shapeId == null) {
            LastCamera.located = true
            withLocation { holder.enableLocation(); holder.goToMyLocation(automatic = true) }
        }
    }
    // While the practice field is on screen, the map stays on it (no automatic jumps).
    remember(holder) {
        holder.cameraLocked = { com.fieldmate.app.ui.tour.MeasureLesson.active && com.fieldmate.app.ui.tour.MeasureLesson.practice }
        true
    }
    LaunchedEffect(settings.mapLayer) { holder.setLayer(settings.mapLayer) }
    LaunchedEffect(state.fitRequest) {
        if (state.fitRequest > 0 && !holder.cameraLocked()) {
            // A shape being placed needs room below it for its panel.
            if (state.draft != null) holder.fitAbove(state.fitPoints) else holder.fitTo(state.fitPoints)
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    if (state.gpsOn && state.editing && hasLocation) {
        GpsRecorder(context) { p, acc -> vm.onGpsFix(p, acc) }
    }

    val leaveEditing = {
        when {
            state.draft != null -> vm.cancelDraft()
            state.points.isEmpty() -> vm.cancelEdit()
            else -> confirmDiscard = true
        }
    }
    BackHandler(enabled = state.editing) { if (state.drawing) vm.toggleDraw() else leaveEditing() }
    BackHandler(enabled = !state.editing && state.selectedShapeId != null) { vm.selectShape(null) }
    // Back leaves a tool (placemarks, split) before anything else.
    BackHandler(enabled = state.tool == MapTool.PLACEMARKS) { vm.finishPlacemarks() }
    BackHandler(enabled = state.tool == MapTool.SPLIT) { vm.cancelTool() }

    val areaText: (Double) -> String = { Units.formatArea(it, settings.areaUnit, settings.bighaSqFt) }
    val lengthText: (Double) -> String = { Units.formatDistance(it, settings.distanceUnit) }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { holder.view },
            modifier = Modifier.fillMaxSize(),
            update = {
                holder.onTap = { p, id ->
                    when {
                        state.tool == MapTool.SPLIT -> vm.addSplitPoint(p)
                        state.tool == MapTool.PLACEMARKS -> if (state.placemarkAddByTap) vm.addPlacemark(p)
                        state.tool == MapTool.MOVE -> Unit
                        state.draft != null -> vm.moveDraft(p)
                        state.drawing -> Unit
                        state.editing -> vm.addPoint(p)
                        else -> { vm.inspect(null); vm.selectShape(id) }
                    }
                }
                holder.onLongPress = { p -> if (state.draft == null) vm.inspect(p) }
                holder.onDraftMoved = vm::moveDraft
                holder.drawMode = state.drawing
                holder.onDrawn = vm::finishDraw
                holder.onPlacemarkTap = { id -> editingPm = placemarks.firstOrNull { it.id == id } }
                holder.onGeoPhotoTap = { id -> viewingGeo = geoPhotos.firstOrNull { it.id == id } }
                holder.renderGeoPhotos(if (pinsOnMap && !state.editing && state.tool == MapTool.NONE) geoPins else emptyList())
                holder.onPlacemarkMoved = { id, p -> vm.movePlacemark(id, p) }
                holder.tapSensitivity = settings.tapSensitivity
                holder.moveMode = state.tool == MapTool.MOVE
                val practicing = com.fieldmate.app.ui.tour.MeasureLesson.practice && com.fieldmate.app.ui.tour.MeasureLesson.active && state.editing
                holder.renderPractice(
                    if (!practicing) PracticeRender()
                    else PracticeRender(
                        outline = com.fieldmate.app.ui.tour.MeasureLesson.outline,
                        next = if (state.points.size < com.fieldmate.app.ui.tour.MeasureLesson.outline.size) state.points.size else -1,
                        bend = if (com.fieldmate.app.ui.tour.MeasureLesson.step == 3) com.fieldmate.app.ui.tour.MeasureLesson.bend else null,
                    )
                )
                holder.renderOverlays(
                    OverlayRender(
                        inspect = state.inspect,
                        splitLine = state.splitLine,
                        placemarks = if (state.tool == MapTool.PLACEMARKS) placemarks else emptyList(),
                    )
                )
                holder.renderDraft(
                    DraftRender(
                        outlines = state.draft?.outlines.orEmpty(),
                        frame = state.draft?.frame.orEmpty(),
                        center = state.draft?.center,
                        color = color,
                        caption = if (state.editing) state.caption else "",
                        captionAt = state.points.firstOrNull(),
                    )
                )
                holder.editListener = editListener
                holder.renderSaved(
                    SavedRender(
                        shapes = shapes,
                        hiddenId = if (state.editing) state.editingShape?.id else null,
                        hideAll = state.editing && state.hideOthers,
                        selectedId = if (state.editing) null else state.selectedShapeId,
                        subtitle = { s ->
                            when (s.shapeType) {
                                ShapeType.AREA -> areaText(s.areaSqM)
                                ShapeType.DISTANCE -> lengthText(s.lengthM)
                                ShapeType.POINT -> ""
                            }
                        },
                        unitsKey = settings,
                    )
                )
                holder.renderEdit(
                    EditRender(
                        active = state.editing && state.draft == null,
                        points = state.points,
                        type = state.mode,
                        color = color,
                        selected = state.selectedVertex,
                        formatLength = lengthText,
                    )
                )
            },
        )

        // The practice field's moving hand, over the map and under the panels.
        if (state.editing) PracticeHand(holder, camera, state.points)

        if (state.editing) {
            EditTopBar(
                title = state.draft?.let { tr(it.kind.label) } ?: state.editingShape?.name?.let { (tr("Edit") + ": $it") } ?: when (state.mode) {
                    ShapeType.AREA -> tr("New field")
                    ShapeType.DISTANCE -> tr("New distance")
                    ShapeType.POINT -> if (state.caption.isEmpty()) tr("New marker") else tr("Text") + ": " + state.caption
                },
                readout = if (state.draft?.kind == ReadyShape.PLOTS) {
                    val plots = state.draft!!.outlines
                    "${plots.size} × ${areaText(Geo.area(plots.first()))}   ·   " + tr("Total") + " ${areaText(state.area)}"
                } else when (state.mode) {
                    ShapeType.AREA -> (tr("Area") + " ${areaText(state.area)}   ·   Perimeter ${lengthText(state.length)}")
                    ShapeType.DISTANCE -> (tr("Distance") + " ${lengthText(state.length)}") + headingText(state.points, state.selectedVertex)
                    ShapeType.POINT -> state.points.firstOrNull()?.let { String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng) } ?: ""
                },
                hint = when {
                    state.draft != null -> tr("Drag the shape to move it, or tap the map where it should go.")
                    state.drawing -> tr("Draw around the edge with one finger. Use two fingers to zoom.")
                    state.caption.isNotEmpty() -> tr("Tap the map where the text should go.")
                    state.tool == MapTool.MOVE -> tr("Move mode: drag anywhere to move the whole shape. Choose Stop moving in the menu when done.")
                    showCloseTap -> tr("You tapped a corner. To add a new corner this close, zoom in first.")
                    state.gpsOn -> null
                    state.points.isEmpty() && state.mode == ShapeType.POINT -> tr("Tap the map to place the marker.")
                    state.points.isEmpty() -> tr("Tap the map to add corners.")
                    state.selectedVertex >= 0 -> tr("Drag a corner, or the red handle for precise placing. Drag a small dot to add a corner.")
                    else -> null
                },
                // In red when the corner was already picked, since the tap then changed nothing.
                hintIsAlert = state.tool == MapTool.MOVE || (showCloseTap && closeTap?.again == true),
                cornerInfo = state.points.getOrNull(state.selectedVertex)?.let {
                    (tr("Corner") + " ${state.selectedVertex + 1}: ") + com.fieldmate.app.geo.CoordFormat.decimal(it)
                },
                menu = {
                    // A marker has one spot, so there are no corners to tap apart.
                    if (state.mode != ShapeType.POINT && state.draft == null) TapSensitivityButton(settings.tapSensitivity) { v ->
                        closeTap = null
                        app.settings.update { it.copy(tapSensitivity = v) }
                    }
                    var open by remember { mutableStateOf(false) }
                    if (state.draft == null) Box {
                        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, tr("Tools")) }
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            DropdownMenuItem(text = { Text(tr("Coordinates list")) }, onClick = { open = false; showCoordsList = true })
                            if (state.mode != ShapeType.POINT) {
                                DropdownMenuItem(
                                    text = { Text(if (state.tool == MapTool.MOVE) tr("Stop moving") else tr("Move whole shape")) },
                                    onClick = { open = false; vm.toggleMove() },
                                )
                            }
                            if (state.mode == ShapeType.AREA && state.points.size >= 3) {
                                DropdownMenuItem(text = { Text(tr("Merge with a field…")) }, onClick = { open = false; showMerge = true })
                                DropdownMenuItem(text = { Text(tr("Trim overlaps with other fields")) }, onClick = { open = false; vm.trimOverlaps() })
                            }
                        }
                    }
                },
                canSave = state.canSave,
                onClose = leaveEditing,
                onSave = { vm.setRecording(false); showSave = true },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (!state.editing && state.tool == MapTool.NONE) {
            Column(
                Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SearchPill(onClick = { showSearch = true }, modifier = Modifier.weight(1f).tourTarget("search"))
                    Spacer(Modifier.width(8.dp))
                    Box {
                        var helpMenu by remember { mutableStateOf(false) }
                        HelpButton(onClick = { helpMenu = true }, modifier = Modifier.tourTarget("help"))
                        DropdownMenu(expanded = helpMenu, onDismissRequest = { helpMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(tr("App tour")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null) },
                                onClick = { helpMenu = false; com.fieldmate.app.ui.tour.Tour.start() },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("Practice measuring a field")) },
                                leadingIcon = { Icon(Icons.Filled.School, null) },
                                onClick = { helpMenu = false; com.fieldmate.app.ui.tour.MeasureLesson.request() },
                            )
                        }
                    }
                }
                ScaleBar(camera, settings.distanceUnit, Modifier.padding(start = 6.dp, top = 10.dp))
            }
        }

        MapControls(
            camera = camera,
            onLayers = { showLayers = true },
            on3D = { holder.toggle3D() },
            onNorth = { holder.resetNorth() },
            onMyLocation = { withLocation { holder.enableLocation(); holder.goToMyLocation() } },
            onFitAll = if (state.editing) null else ({ vm.fitAll() }),
            onZoomIn = { holder.zoomIn() },
            onZoomOut = { holder.zoomOut() },
            onGpsCamera = if (!state.editing && state.tool == MapTool.NONE) ({ withLocation { showGpsCamera = true } }) else null,
            onHideOthers = if (state.editing && shapes.any { it.id != state.editingShape?.id }) vm::toggleHideOthers else null,
            othersHidden = state.hideOthers,
            // Tool panels sit at the bottom, so the buttons move to the top to stay clear of them.
            modifier = if (state.tool == MapTool.PLACEMARKS) Modifier.align(Alignment.TopEnd).statusBarsPadding()
            else Modifier.align(Alignment.CenterEnd),
        )

        if (state.editing && state.gpsOn) {
            GpsPanel(
                accuracy = state.gpsAccuracy,
                recording = state.recording,
                cornersOnly = state.gpsCornersOnly,
                points = state.points.size,
                readout = if (state.mode == ShapeType.AREA) areaText(state.area) + "  ·  " + lengthText(state.length) else lengthText(state.length),
                onPause = { vm.pauseRecording(state.recording) },
                onCornersOnly = vm::setCornersOnly,
                onAddCorner = vm::addGpsCorner,
                onUndo = vm::undo,
                onStop = { vm.setRecording(false) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (state.editing && state.draft != null) {
            ShapePanel(
                draft = state.draft!!,
                unit = shapeUnit,
                onTurn = vm::turnDraft,
                onSize = { sizing = state.draft?.kind },
                onCorners = vm::draftToCorners,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (state.editing) {
            // Other ways to begin, until the first corner is there.
            if (state.points.isEmpty() && state.mode != ShapeType.POINT && !com.fieldmate.app.ui.tour.MeasureLesson.active) {
                StartChips(
                    showShapes = state.mode == ShapeType.AREA && state.editingShape == null,
                    drawing = state.drawing,
                    onShapes = { showShapes = true },
                    onDraw = vm::toggleDraw,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp),
                )
            }
            EditToolbar(
                canUndo = state.undo.isNotEmpty(),
                canRedo = state.redo.isNotEmpty(),
                canDeletePoint = state.selectedVertex in state.points.indices,
                canClear = state.points.isNotEmpty(),
                showGps = state.mode != ShapeType.POINT,
                recording = state.recording,
                onUndo = vm::undo,
                onRedo = vm::redo,
                onDeletePoint = vm::deleteSelectedVertex,
                onClear = vm::clearPoints,
                onGps = {
                    if (state.recording) vm.setRecording(false)
                    else withLocation { holder.enableLocation(); holder.goToMyLocation(); vm.setRecording(true) }
                },
                onCoordinates = { showCoords = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            if (com.fieldmate.app.ui.tour.MeasureLesson.active) {
                com.fieldmate.app.ui.tour.MeasureLessonCard(
                    corners = state.points.size,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 80.dp),
                )
            }
        } else if (state.tool == MapTool.SPLIT) {
            SplitPanel(
                fieldName = shapes.firstOrNull { it.id == state.selectedShapeId }?.name ?: "",
                points = state.splitLine.size,
                onUndo = vm::undoSplitPoint,
                onCancel = vm::cancelTool,
                onSplit = vm::applySplit,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else if (state.tool == MapTool.PLACEMARKS && state.placemarkShape != null) {
            PlacemarkPanel(
                field = state.placemarkShape!!,
                placemarks = placemarks,
                addByTap = state.placemarkAddByTap,
                onAddByTap = vm::setPlacemarkAddByTap,
                onNumberCorners = vm::numberCorners,
                onRenumber = { vm.renumberPlacemarks() },
                onClear = { confirmClearPm = true },
                onUndo = { vm.undoPlacemark() },
                onFocus = { pm -> holder.goTo(LatLng(pm.lat, pm.lng), 19f) },
                onEdit = { editingPm = it },
                onDelete = { vm.deletePlacemark(it) },
                onShare = { sharePlacemarks = true },
                onDone = vm::finishPlacemarks,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (state.inspect != null) {
            val p = state.inspect!!
            PointInfoCard(
                title = tr("Point"),
                point = p,
                insideField = null,
                onAddMarker = { vm.inspect(null); vm.startNew(ShapeType.POINT); vm.addPoint(p) },
                onClose = { vm.inspect(null) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else {
            val selected = shapes.firstOrNull { it.id == state.selectedShapeId }
            if (selected != null) {
                Card(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                        .fillMaxWidth()
                        .tourTarget("field_card")
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).background(Color(selected.color), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                selected.name, style = MaterialTheme.typography.titleLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { vm.selectShape(null) }) { Icon(Icons.Filled.Close, tr("Close")) }
                        }
                        when (selected.shapeType) {
                            ShapeType.AREA -> {
                                Text((tr("Area") + "  ${areaText(selected.areaSqM)}"), style = MaterialTheme.typography.bodyLarge)
                                val others = listOf(AreaUnit.HECTARE, AreaUnit.ACRE, AreaUnit.SQ_M, AreaUnit.SQ_FT)
                                    .filter { it != settings.areaUnit }.take(3)
                                Text(
                                    others.joinToString("  ·  ") { Units.formatArea(selected.areaSqM, it, settings.bighaSqFt) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.clickable { convertOf = selected },
                                )
                                Text((tr("Perimeter") + "  ${lengthText(selected.lengthM)}"), style = MaterialTheme.typography.bodyMedium)
                                val history = valuesByShape[selected.id].orEmpty()
                                val sum = com.fieldmate.app.geo.ValueMath.summary(history, selected.areaSqM, settings.bighaSqFt, fxRates.rateIn(settings.currencyCode))
                                if (sum != null) {
                                    Text(
                                        (tr("Value") + " ${Money.format(sum.latest, settings.currency)}") +
                                            (sum.changePct?.takeIf { history.size > 1 }?.let { "  " + com.fieldmate.app.geo.ValueMath.percent(it) } ?: ""),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { valueOf = selected },
                                    )
                                } else if (settings.rate > 0) {
                                    val v = Money.value(selected.areaSqM, settings.rate, settings.rateUnit, settings.bighaSqFt)
                                    Text(
                                        "Value ≈ ${Money.format(v, settings.currency)}  (${Money.format(settings.rate, settings.currency)} / ${settings.rateUnit.short})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { valueOf = selected },
                                    )
                                }
                            }
                            ShapeType.DISTANCE -> {
                                Text((tr("Distance") + "  ${lengthText(selected.lengthM)}"), style = MaterialTheme.typography.bodyLarge)
                                val line = remember(selected.points) { selected.latLngs }
                                if (line.size == 2) Text(
                                    tr("Heading") + "  " + CoordFormat.heading(Geo.bearing(line[0], line[1])),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            ShapeType.POINT -> selected.latLngs.firstOrNull()?.let {
                                Text(String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        if (selected.hasDetails) {
                            Text(
                                listOfNotNull(
                                    selected.surveyNo.takeIf { it.isNotBlank() }?.let { tr("No.") + " " + it },
                                    selected.owner.takeIf { it.isNotBlank() },
                                    selected.crop.takeIf { it.isNotBlank() },
                                ).joinToString("  ·  "),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { detailsOf = selected },
                            )
                        }
                        if (selected.notes.isNotBlank()) {
                            Text(selected.notes, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        val place = rememberPlaceName(selected.latLngs)
                        Text(
                            tr("Created ") + com.fieldmate.app.ui.value.shortDate(selected.createdAt) + (place?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.startEdit(selected.id) }) {
                                Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Edit"))
                            }
                            OutlinedButton(onClick = { shareId = selected.id }) {
                                Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Share"))
                            }
                            OutlinedButton(onClick = { holder.fitTo(selected.latLngs) }) {
                                Icon(Icons.Filled.CropFree, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Zoom"))
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                            OutlinedButton(onClick = { vm.startPlacemarks(selected.id) }) {
                                Icon(Icons.Filled.Place, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Placemarks"))
                            }
                            val nPhotos = photoCounts[selected.id] ?: 0
                            OutlinedButton(onClick = { photosOf = selected }) {
                                Icon(Icons.Filled.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text(if (nPhotos > 0) "Photos ($nPhotos)" else tr("Photos"))
                            }
                            if (selected.shapeType == ShapeType.AREA) {
                                OutlinedButton(onClick = { valueOf = selected }) {
                                    Icon(Icons.AutoMirrored.Filled.TrendingUp, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Value"))
                                }
                            }
                            OutlinedButton(onClick = { detailsOf = selected }) {
                                Icon(Icons.Filled.Description, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Details"))
                            }
                            OutlinedButton(onClick = { cornersOf = selected }) { Text(tr("Coordinates")) }
                            var more by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, tr("More")) }
                                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                                    if (selected.shapeType != ShapeType.POINT) {
                                        DropdownMenuItem(text = { Text(tr("Number all corners")) }, onClick = { more = false; vm.numberCornersOf(selected) })
                                    }
                                    if (selected.shapeType == ShapeType.AREA) {
                                        DropdownMenuItem(text = { Text(tr("Split with a line")) }, onClick = { more = false; vm.startSplit(selected.id) })
                                    }
                                    if (selected.shapeType == ShapeType.AREA) {
                                        DropdownMenuItem(text = { Text(tr("Convert area to other units")) }, onClick = { more = false; convertOf = selected })
                                    }
                                    DropdownMenuItem(text = { Text(tr("Duplicate")) }, onClick = { more = false; vm.duplicate(selected.id) })
                                    DropdownMenuItem(text = { Text(tr("Delete")) }, onClick = { more = false; confirmDelete = selected })
                                }
                            }
                        }
                    }
                }
            } else {
                ExtendedFloatingActionButton(
                    onClick = { showCreate = true },
                    // This kind of button hides its text from screen readers, so the icon carries the name.
                    icon = { Icon(Icons.Filled.Add, tr("New measurement")) },
                    text = { Text(tr("New measurement")) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .tourTarget("new"),
                )
            }
        }

        Magnifier(holder, magSide)
    }

    detailsOf?.let { f ->
        FieldDetailsDialog(
            field = f, onDismiss = { detailsOf = null },
            onSave = { o, c, sn, n -> vm.updateDetails(f.id, o, c, sn, n); detailsOf = null },
        )
    }
    valueOf?.let { f -> com.fieldmate.app.ui.value.ValueHistoryDialog(field = f, onDismiss = { valueOf = null }) }
    photosOf?.let { f -> com.fieldmate.app.ui.photos.PhotosDialog(field = f, onDismiss = { photosOf = null }) }
    convertOf?.let { f ->
        com.fieldmate.app.ui.settings.UnitConverterDialog(
            start = settings.areaUnit, bighaSqFt = settings.bighaSqFt, startSqM = f.areaSqM, onDismiss = { convertOf = null },
        )
    }

    if (confirmClearPm) {
        AlertDialog(
            onDismissRequest = { confirmClearPm = false },
            title = { Text(tr("Clear all placemarks?")) },
            text = { Text((tr("All") + " ${placemarks.size} placemarks of this field will be removed.")) },
            confirmButton = { TextButton(onClick = { vm.clearPlacemarks(); confirmClearPm = false }) { Text(tr("Clear all")) } },
            dismissButton = { TextButton(onClick = { confirmClearPm = false }) { Text(tr("Cancel")) } },
        )
    }

    val showGeoOnMap: (com.fieldmate.app.data.GeoPhotoEntity) -> Unit = { p ->
        showGpsCamera = false; showGeoList = false; viewingGeo = null
        if (!pinsOnMap) { pinsOnMap = true; camPrefs.edit().putBoolean("pins", true).apply() }
        holder.goTo(LatLng(p.lat, p.lng), 18f)
    }
    // The camera is drawn above the whole app (see GpsCameraOverlay in MainActivity).
    LaunchedEffect(showGpsCamera) {
        com.fieldmate.app.ui.camera.GpsCameraHost.request = if (!showGpsCamera) null else
            com.fieldmate.app.ui.camera.GpsCameraHost.Request(
                mapType = settings.mapLayer.googleType,
                onDismiss = { showGpsCamera = false },
                onOpenGallery = { showGeoList = true },
                onShowOnMap = showGeoOnMap,
            )
    }
    DisposableEffect(Unit) { onDispose { com.fieldmate.app.ui.camera.GpsCameraHost.request = null } }
    if (showGeoList) {
        com.fieldmate.app.ui.camera.GeoPhotosDialog(
            pinsOnMap = pinsOnMap,
            onPinsOnMap = { pinsOnMap = it; camPrefs.edit().putBoolean("pins", it).apply() },
            onDismiss = { showGeoList = false },
            onOpen = { viewingGeo = it },
        )
    }
    viewingGeo?.let { p ->
        com.fieldmate.app.ui.camera.GeoPhotoViewer(photo = p, onDismiss = { viewingGeo = null }, onShowOnMap = showGeoOnMap)
    }

    if (showSearch) {
        PlaceSearchDialog(
            onDismiss = { showSearch = false },
            onPick = { r -> showSearch = false; holder.goTo(r.at, 17f); vm.inspect(r.at) },
        )
    }

    if (showLayers) {
        LayerSheet(
            current = settings.mapLayer,
            onPick = { layer -> app.settings.update { it.copy(mapLayer = layer) }; showLayers = false },
            onDismiss = { showLayers = false },
        )
    }

    if (showCreate) {
        PickDialog(
            title = tr("Create new"),
            options = listOf(
                Triple(Icons.Filled.Pentagon, tr("Field"), tr("Measure an area and perimeter")),
                Triple(Icons.Filled.Straighten, tr("Distance"), tr("Measure a line or path")),
                Triple(Icons.Filled.Place, tr("Marker"), tr("Save a single location")),
                Triple(Icons.Filled.PhotoCamera, tr("GPS photo"), tr("Take a photo stamped with the map, address and time")),
                Triple(Icons.Filled.PictureAsPdf, tr("Open map PDF"), tr("Find a plot by its number and see its area")),
                Triple(Icons.Filled.FileOpen, tr("Import"), tr("Open KML or KMZ files")),
            ),
            onDismiss = { showCreate = false },
            onPick = { i ->
                showCreate = false
                when (i) {
                    0 -> methodFor = ShapeType.AREA
                    1 -> methodFor = ShapeType.DISTANCE
                    2 -> methodFor = ShapeType.POINT
                    3 -> withLocation { showGpsCamera = true }
                    4 -> importLauncher.launch(arrayOf("application/pdf"))
                    else -> importLauncher.launch(arrayOf("*/*"))
                }
            },
        )
    }

    methodFor?.let { type ->
        PickDialog(
            title = tr("Choose how"),
            options = listOf(
                Triple(Icons.Filled.TouchApp, tr("Tap on the map"), tr("Place corners with your finger")),
                if (type == ShapeType.POINT) Triple(Icons.Filled.GpsFixed, tr("My current location"), tr("Use the phone's GPS position"))
                else Triple(Icons.AutoMirrored.Filled.DirectionsWalk, tr("Walk with GPS"), tr("Record the boundary as you walk")),
                Triple(Icons.Filled.Pin, tr("Enter coordinates"), tr("Type latitude and longitude")),
                Triple(Icons.Filled.DocumentScanner, tr("Scan from a photo"), tr("Read printed latitude and longitude from a paper")),
            ) + listOfNotNull(
                Triple(Icons.Filled.Gesture, tr("Draw with a finger"), tr("Trace the edge on the map in one go")).takeIf { type != ShapeType.POINT },
                Triple(Icons.Filled.Category, tr("Ready-made shape"), tr("Circle, rectangle, plots and more")).takeIf { type == ShapeType.AREA },
            ),
            onDismiss = { methodFor = null },
            onPick = { i ->
                methodFor = null
                vm.startNew(type)
                when (StartMethod.entries[i]) {
                    StartMethod.TAP -> if (type == ShapeType.AREA && !lessonPrefs.getBoolean("seen", false)) {
                        // The first time someone measures a field by tapping, the lesson walks them through it.
                        lessonPrefs.edit().putBoolean("seen", true).apply()
                        com.fieldmate.app.ui.tour.MeasureLesson.begin()
                    }
                    StartMethod.GPS -> withLocation {
                        holder.enableLocation()
                        if (type == ShapeType.POINT) holder.goToMyLocation { p -> vm.addPoint(p) }
                        else { holder.goToMyLocation(); vm.setRecording(true) }
                    }
                    StartMethod.COORDINATES -> showCoords = true
                    StartMethod.SCAN -> showScan = true
                    StartMethod.DRAW -> vm.toggleDraw()
                    StartMethod.SHAPE -> showShapes = true
                }
            },
        )
    }

    if (showCoords) {
        CoordinatesDialog(
            single = state.mode == ShapeType.POINT,
            onDismiss = { showCoords = false },
            onAdd = { pts -> vm.addPoints(pts); showCoords = false },
            onScan = { showCoords = false; showScan = true },
        )
    }
    if (showScan) {
        ScanCoordinatesDialog(
            single = state.mode == ShapeType.POINT,
            onDismiss = { showScan = false },
            onAdd = { pts -> vm.addPoints(pts); showScan = false },
        )
    }

    if (showShapes) ShapePickerDialog(onDismiss = { showShapes = false }, onPick = { showShapes = false; sizing = it })
    sizing?.let { kind ->
        if (kind == ReadyShape.TEXT) MapTextDialog(
            onDismiss = { sizing = null },
            onDone = { words -> sizing = null; vm.startText(words, holder.mapCenter()) },
        ) else ShapeSizeDialog(
            kind = kind,
            sizes = state.draft?.takeIf { it.kind == kind }?.sizes,
            startUnit = shapeUnit,
            onDismiss = { sizing = null },
            onDone = { sizes, unit ->
                sizing = null; shapeUnit = unit
                if (state.draft != null) vm.resizeDraft(sizes) else vm.startDraft(kind, sizes, holder.mapCenter())
            },
        )
    }

    shareId?.let { id ->
        com.fieldmate.app.ui.share.ShareFormatDialog(
            count = 1,
            placemarkCount = shapes.firstOrNull { it.id == id }?.let { -1 } ?: 0,
            cornerOption = shareCorners || settings.autoCornerNumbers,
            title = if (shareCorners) tr("Export with numbered corners as") else null,
            onDismiss = { shareId = null; shareCorners = false },
            onPick = { format, _, pm -> vm.share(id, format, pm); shareId = null; shareCorners = false },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(tr("Discard changes?")) },
            text = { Text(tr("The points you placed will be lost.")) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.cancelEdit() }) { Text(tr("Discard")) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(tr("Keep editing")) } },
        )
    }

    if (showCoordsList) {
        CoordinatesListDialog(
            points = state.points, editable = true,
            onDismiss = { showCoordsList = false },
            onApply = { vm.setPoints(it); showCoordsList = false },
        )
    }
    cornersOf?.let { shape ->
        CoordinatesListDialog(
            points = shape.latLngs, editable = false, lengthText = lengthText, closed = shape.shapeType == ShapeType.AREA, onDismiss = { cornersOf = null }, onApply = {},
            onExport = if (shape.shapeType == ShapeType.POINT) null else {
                { shareCorners = true; shareId = shape.id; cornersOf = null }
            },
        )
    }
    if (showMerge) {
        val candidates = remember(shapes, state.editingShape?.id) {
            shapes.filter { it.shapeType == ShapeType.AREA && it.id != state.editingShape?.id }
                .map { it to com.fieldmate.app.geo.GeometryOps.overlaps(state.points, it.latLngs) }
                .sortedWith(compareByDescending<Pair<com.fieldmate.app.data.ShapeEntity, Boolean>> { it.second }.thenBy { it.first.name.lowercase() })
        }
        MergePickDialog(
            candidates = candidates, areaText = areaText,
            onDismiss = { showMerge = false },
            onPick = { id -> showMerge = false; vm.mergeWith(id) },
        )
    }
    editingPm?.let { pm ->
        PlacemarkEditDialog(
            pm = pm,
            onDismiss = { editingPm = null },
            onSave = { name, notes -> vm.renamePlacemark(pm, name, notes); editingPm = null },
            onDelete = { vm.deletePlacemark(pm.id); editingPm = null },
        )
    }
    if (sharePlacemarks) {
        com.fieldmate.app.ui.share.ShareFormatDialog(
            count = placemarks.size,
            title = (tr("Share") + " ${placemarks.size} placemark(s) as"),
            onDismiss = { sharePlacemarks = false },
            onPick = { format, _, _ -> vm.sharePlacemarks(format); sharePlacemarks = false },
        )
    }
    confirmDelete?.let { shape ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${shape.name}\"?") },
            text = { Text(tr("This cannot be undone.")) },
            confirmButton = { TextButton(onClick = { vm.delete(shape.id); confirmDelete = null }) { Text(tr("Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Cancel")) } },
        )
    }

    // Saving ends any GPS walk, so the field work is done; an ad never interrupts measuring.
    // The practice lesson never shows one.
    val adAfterSave = {
        if (!com.fieldmate.app.ui.tour.MeasureLesson.active && com.fieldmate.app.ui.tour.Tour.current == null) {
            context.findActivity()?.let { activity ->
                adScope.launch {
                    kotlinx.coroutines.delay(1200) // let "Saved" show first
                    com.fieldmate.app.ads.Ads.maybeShowAfterSave(activity, app.pro.isPro.value)
                }
            }
        }
    }
    if (showSave) {
        // Get a full-screen ad ready in the background in case this save may show one (rarely; see Ads).
        LaunchedEffect(Unit) { com.fieldmate.app.ads.Ads.preloadAfterSave(context, app.pro.isPro.value) }
        if (state.draft?.kind == ReadyShape.PLOTS) SavePlotsDialog(
            count = state.draft!!.outlines.size,
            onDismiss = { showSave = false },
            onSave = { name, folder -> vm.savePlots(name, folder, color); showSave = false; adAfterSave() },
        ) else SaveDialog(
            editingName = state.editingShape?.name ?: state.caption.ifEmpty { null },
            initialFolderId = state.editingShape?.folderId,
            initialTags = state.editingShape?.tags ?: "",
            initialNotes = state.editingShape?.notes ?: "",
            color = color,
            onColor = { color = it },
            folders = folders,
            isEditing = state.editingShape != null,
            onDismiss = { showSave = false },
            onSave = { name, folderId, newFolder, tags, notes, asCopy ->
                vm.save(name, folderId, newFolder, tags, notes, color, asCopy)
                showSave = false
                adAfterSave()
            },
        )
    }
}

@Composable
private fun EditTopBar(
    title: String,
    readout: String,
    hint: String?,
    hintIsAlert: Boolean,
    cornerInfo: String?,
    menu: @Composable () -> Unit,
    canSave: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), shadowElevation = 4.dp) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = tr("Cancel")) }
                Text(
                    title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                menu()
                Button(onClick = onSave, enabled = canSave, modifier = Modifier.padding(end = 8.dp).tourTarget("m_save")) { Text(tr("Save")) }
            }
            if (readout.isNotEmpty()) {
                Text(readout, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, bottom = 2.dp).tourTarget("m_readout"))
            }
            if (cornerInfo != null) {
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
                    Text(cornerInfo, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, fill = false))
                    IconButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(cornerInfo.substringAfter(": "))) }) {
                        Icon(Icons.Filled.ContentCopy, tr("Copy coordinates"), Modifier.size(16.dp))
                    }
                }
            }
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hintIsAlert) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                )
            }
        }
    }
}

/** Lets the user choose, while measuring, how close to a corner a tap may add a new one. */
@Composable
private fun TapSensitivityButton(current: TapSensitivity, onPick: (TapSensitivity) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.TouchApp, tr("Touch sensitivity")) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                tr("Touch sensitivity"),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            TapSensitivity.entries.forEach { s ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(tr(s.label))
                            Text(
                                tr(s.detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    trailingIcon = { if (s == current) Icon(Icons.Filled.Check, tr("Selected")) },
                    onClick = { open = false; onPick(s) },
                )
            }
        }
    }
}

/** A tap that picked a corner at map zoom [zoom]; [again] when that corner was already picked. */
private data class CloseTap(val zoom: Float, val again: Boolean)

@Composable
private fun EditToolbar(
    canUndo: Boolean,
    canRedo: Boolean,
    canDeletePoint: Boolean,
    canClear: Boolean,
    showGps: Boolean,
    recording: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDeletePoint: () -> Unit,
    onClear: () -> Unit,
    onGps: () -> Unit,
    onCoordinates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier.padding(12.dp).tourTarget("m_toolbar"),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, tr("Undo")) }
            IconButton(onClick = onRedo, enabled = canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, tr("Redo")) }
            IconButton(onClick = onDeletePoint, enabled = canDeletePoint) {
                Icon(Icons.Filled.RemoveCircleOutline, tr("Delete selected corner"))
            }
            if (showGps) {
                IconButton(onClick = onGps) {
                    Icon(
                        if (recording) Icons.Filled.Stop else Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = if (recording) tr("Stop GPS recording") else tr("Walk with GPS"),
                        tint = if (recording) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            IconButton(onClick = onCoordinates) { Icon(Icons.Filled.Pin, tr("Enter coordinates")) }
            IconButton(onClick = onClear, enabled = canClear) { Icon(Icons.Filled.DeleteSweep, tr("Clear all corners")) }
        }
    }
}

@Composable
private fun LayerSheet(current: MapLayer, onPick: (MapLayer) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(tr("Map type"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .navigationBarsPadding(),
        ) {
            listOf(MapLayer.STREET, MapLayer.SATELLITE, MapLayer.TERRAIN, MapLayer.HYBRID).forEach { layer ->
                val sel = layer == current
                Column(
                    Modifier.weight(1f).padding(horizontal = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                if (sel) 3.dp else 1.dp,
                                if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp),
                            ),
                    ) {
                        LayerThumbnail(layer, Modifier.fillMaxSize())
                        val icon: ImageVector = when (layer) {
                            MapLayer.SATELLITE -> Icons.Filled.Satellite
                            MapLayer.HYBRID -> Icons.Filled.SatelliteAlt
                            MapLayer.STREET -> Icons.Filled.Map
                            MapLayer.TERRAIN -> Icons.Filled.Terrain
                        }
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(5.dp).size(28.dp)
                                .background(
                                    if (sel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.92f),
                                    androidx.compose.foundation.shape.CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, null, Modifier.size(17.dp), tint = if (sel) MaterialTheme.colorScheme.onPrimary else Color(0xFF263238))
                        }
                        // Sits above the preview so a tap picks the layer instead of reaching the map.
                        Box(Modifier.fillMaxSize().clickable { onPick(layer) })
                        if (sel) Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp)
                                .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                    }
                    Text(
                        layer.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        Text(
            tr("Maps and imagery by Google."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun PickDialog(
    title: String,
    options: List<Triple<ImageVector, String, String>>,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { i, (icon, label, desc) ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(i) },
                        leadingContent = { Icon(icon, null) },
                        headlineContent = { Text(label) },
                        supportingContent = { Text(desc) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun CoordinatesDialog(single: Boolean, onDismiss: () -> Unit, onAdd: (List<LatLng>) -> Unit, onScan: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val parsed = remember(text) { MapViewModel.parseCoordinates(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Enter coordinates")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (single) tr("Type latitude, longitude. Example: 28.613900, 77.209000")
                    else tr("One corner per line: latitude, longitude. Example:\n28.613900, 77.209000\n28.614500, 77.210200"),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    minLines = if (single) 1 else 4,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Coordinates")) },
                )
                Text("${parsed.size} valid point(s)", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onScan) {
                    Icon(Icons.Filled.DocumentScanner, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Scan from a photo"))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(parsed) }, enabled = parsed.isNotEmpty()) { Text(tr("Add")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@SuppressLint("MissingPermission")
@Composable
private fun GpsRecorder(context: Context, onFix: (LatLng, Float) -> Unit) {
    DisposableEffect(Unit) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { loc -> onFix(LatLng(loc.latitude, loc.longitude), loc.accuracy) }
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, listener, Looper.getMainLooper())
        } catch (e: Exception) {
            Toast.makeText(context, (tr("GPS is not available") + ": ${e.message}"), Toast.LENGTH_LONG).show()
        }
        onDispose { manager.removeUpdates(listener) }
    }
}

@Composable
private fun SaveDialog(
    editingName: String?,
    initialFolderId: Long?,
    initialTags: String,
    initialNotes: String,
    color: Int,
    onColor: (Int) -> Unit,
    folders: List<FolderEntity>,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, folderId: Long?, newFolder: String?, tags: String, notes: String, asCopy: Boolean) -> Unit,
) {
    val defaultName = remember {
        editingName ?: (tr("Field ") + SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date()))
    }
    var name by remember { mutableStateOf(defaultName) }
    var folderId by remember { mutableStateOf(initialFolderId) }
    var newFolder by remember { mutableStateOf("") }
    var creatingFolder by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(initialTags) }
    var notes by remember { mutableStateOf(initialNotes) }
    var asCopy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) tr("Save changes") else tr("Save measurement")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("Name")) }, singleLine = true)
                Text(tr("Folder"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = folderId == null && !creatingFolder,
                        onClick = { folderId = null; creatingFolder = false },
                        label = { Text(tr("Unfiled")) },
                    )
                    folders.forEach { f ->
                        FilterChip(
                            selected = folderId == f.id && !creatingFolder,
                            onClick = { folderId = f.id; creatingFolder = false },
                            label = { Text(f.name) },
                        )
                    }
                    FilterChip(
                        selected = creatingFolder,
                        onClick = { creatingFolder = true },
                        label = { Text("+ New folder") },
                    )
                }
                if (creatingFolder) {
                    OutlinedTextField(
                        value = newFolder, onValueChange = { newFolder = it },
                        label = { Text(tr("New folder name")) }, singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it },
                    label = { Text(tr("Tags (comma separated)")) }, singleLine = true,
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(tr("Notes")) }, minLines = 2)
                Text(tr("Colour"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapViewModel.COLORS.forEach { c ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .background(Color(c), CircleShape)
                                .border(
                                    width = if (c == color) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable { onColor(c) }
                        )
                    }
                }
                if (isEditing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = asCopy, onCheckedChange = { asCopy = it })
                        Text(tr("Save as a new copy"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    name,
                    if (creatingFolder) null else folderId,
                    if (creatingFolder) newFolder else null,
                    Tags.join(Tags.parse(tags)),
                    notes,
                    asCopy,
                )
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** Zoomed view of the corner being dragged, on the side of the screen away from the finger. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Magnifier(holder: MapController, side: androidx.compose.runtime.State<Boolean?>) {
    val left = side.value != false
    AndroidView(
        factory = { holder.magnifierView },
        modifier = Modifier
            .align(if (left) Alignment.TopStart else Alignment.TopEnd)
            .statusBarsPadding()
            .padding(top = 140.dp, start = 12.dp, end = 12.dp),
    )
}
