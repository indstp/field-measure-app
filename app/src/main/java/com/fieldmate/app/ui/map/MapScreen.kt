@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.fieldmate.app.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Units
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Remembers where the map was looking between visits to this screen. */
private object LastCamera {
    var center: GeoPoint = GeoPoint(22.5, 79.0)
    var zoom: Double = 5.0
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun MapScreen(shapeId: Long?) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val vm: MapViewModel = viewModel(factory = viewModelFactory { initializer { MapViewModel(app.database.dao()) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle()

    LaunchedEffect(shapeId) { vm.load(shapeId) }

    var color by remember { mutableIntStateOf(MapViewModel.COLORS[0]) }
    LaunchedEffect(state.editing?.id) { state.editing?.let { color = it.color } }

    var showSave by remember { mutableStateOf(false) }
    var topoLayer by remember { mutableStateOf(false) }

    // Location permission handling.
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
        if (hasLocation) pendingAction?.invoke()
        else Toast.makeText(context, "Location permission is needed for GPS features", Toast.LENGTH_LONG).show()
        pendingAction = null
    }
    val withLocation: (() -> Unit) -> Unit = { action ->
        if (hasLocation) action() else {
            pendingAction = action
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // The osmdroid map view and its overlays.
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(LastCamera.zoom)
            controller.setCenter(LastCamera.center)
        }
    }
    val overlays = remember(mapView) { MapOverlays(mapView) }
    overlays.onTap = { vm.addPoint(it) }
    overlays.onVertexMoved = { i, p -> vm.movePoint(i, p) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            LastCamera.center = GeoPoint(mapView.mapCenter.latitude, mapView.mapCenter.longitude)
            LastCamera.zoom = mapView.zoomLevelDouble
            mapView.onDetach()
        }
    }

    LaunchedEffect(hasLocation) { if (hasLocation) overlays.enableLocation() }
    LaunchedEffect(topoLayer) {
        mapView.setTileSource(if (topoLayer) TileSourceFactory.OpenTopo else TileSourceFactory.MAPNIK)
    }
    LaunchedEffect(state.fitRequest) { if (state.fitRequest > 0) overlays.fitTo(state.points) }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    // Walk-the-boundary GPS recording.
    if (state.recording && hasLocation) {
        GpsRecorder(context) { p, acc -> vm.onGpsFix(p, acc) }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { overlays.render(state.mode, state.points, color) },
        )

        // Top: mode selector and live measurement.
        Card(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(12.dp)
                .fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                val modes = listOf(ShapeType.AREA to "Area", ShapeType.DISTANCE to "Distance", ShapeType.POINT to "Point")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = { vm.setMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        ) { Text(label) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val title = state.editing?.name
                if (title != null) {
                    Text("Editing: $title", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                when (state.mode) {
                    ShapeType.AREA -> {
                        Text(
                            Units.formatArea(state.area, settings.areaUnit, settings.bighaSqFt),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            "Perimeter ${Units.formatDistance(state.length, settings.distanceUnit)} · ${state.points.size} points",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    ShapeType.DISTANCE -> {
                        Text(Units.formatDistance(state.length, settings.distanceUnit), style = MaterialTheme.typography.headlineSmall)
                        Text("${state.points.size} points", style = MaterialTheme.typography.bodySmall)
                    }
                    ShapeType.POINT -> {
                        val p = state.points.firstOrNull()
                        Text(
                            if (p == null) "Tap the map to drop a point" else String.format(Locale.US, "%.6f, %.6f", p.lat, p.lng),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                if (state.points.isEmpty() && state.mode != ShapeType.POINT) {
                    Text(
                        "Tap the map to add corners, or press the walk button to record with GPS. Long-press a corner to drag it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.recording) {
                    Text("Recording GPS… walk along the boundary", color = Color(0xFFC62828), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Right side: map buttons.
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallFloatingActionButton(onClick = { topoLayer = !topoLayer }) {
                Icon(Icons.Filled.Layers, contentDescription = "Change map style")
            }
            SmallFloatingActionButton(onClick = { withLocation { overlays.enableLocation(); overlays.goToMyLocation() } }) {
                Icon(Icons.Filled.MyLocation, contentDescription = "My location")
            }
        }

        // Bottom: editing tools.
        Surface(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::undo, enabled = state.points.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = vm::redo, enabled = state.redo.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = vm::clear, enabled = state.points.isNotEmpty()) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear points")
                }
                if (state.mode != ShapeType.POINT) {
                    IconButton(onClick = {
                        if (state.recording) vm.setRecording(false)
                        else withLocation { overlays.enableLocation(); overlays.goToMyLocation(); vm.setRecording(true) }
                    }) {
                        Icon(
                            if (state.recording) Icons.Filled.Stop else Icons.Filled.DirectionsWalk,
                            contentDescription = if (state.recording) "Stop GPS recording" else "Walk with GPS",
                            tint = if (state.recording) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                IconButton(onClick = vm::newShape) {
                    Icon(Icons.Filled.Add, contentDescription = "New measurement")
                }
                FilledIconButton(
                    onClick = { vm.setRecording(false); showSave = true },
                    enabled = state.canSave,
                    colors = IconButtonDefaults.filledIconButtonColors(),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = "Save")
                }
            }
        }
    }

    if (showSave) {
        SaveDialog(
            editingName = state.editing?.name,
            initialFolderId = state.editing?.folderId,
            initialTags = state.editing?.tags ?: "",
            initialNotes = state.editing?.notes ?: "",
            color = color,
            onColor = { color = it },
            folders = folders,
            isEditing = state.editing != null,
            onDismiss = { showSave = false },
            onSave = { name, folderId, newFolder, tags, notes, asCopy ->
                vm.save(name, folderId, newFolder, tags, notes, color, asCopy)
                showSave = false
            },
        )
    }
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
            Toast.makeText(context, "GPS is not available: ${e.message}", Toast.LENGTH_LONG).show()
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
        editingName ?: ("Field " + SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date()))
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
        title = { Text(if (isEditing) "Save changes" else "Save measurement") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                Text("Folder", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = folderId == null && !creatingFolder,
                        onClick = { folderId = null; creatingFolder = false },
                        label = { Text("Unfiled") },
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
                        label = { Text("New folder name") }, singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it },
                    label = { Text("Tags (comma separated)") }, singleLine = true,
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, minLines = 2)
                Text("Colour", style = MaterialTheme.typography.labelLarge)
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
                        Text("Save as a new copy")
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
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
