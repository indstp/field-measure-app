package com.fieldmate.app.ui.camera

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.GeoPhotoEntity
import com.fieldmate.app.data.PlaceInfo
import com.fieldmate.app.geo.StampText
import com.fieldmate.app.i18n.tr
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.MarkerOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import com.google.android.gms.maps.model.LatLng as GLatLng

private sealed interface Stage {
    data object Ready : Stage
    data object Working : Stage
    data class Done(val photo: GeoPhotoEntity) : Stage
}

/**
 * The GPS camera: shows a live preview of the location stamp, opens the phone's camera, then
 * stamps the photo with a small map, the address, coordinates and time, and tags it with GPS.
 */
@Composable
fun GpsCameraDialog(
    mapType: Int,
    onDismiss: () -> Unit,
    onOpenGallery: () -> Unit,
    onShowOnMap: (GeoPhotoEntity) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val store = app.geoPhotos
    val scope = rememberCoroutineScope()

    // Re-check location when the screen comes back (for example from the phone's location settings).
    var resumes by remember { mutableStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumes++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val fix by rememberLocationFix(context, resumes)
    val locationOn = remember(resumes) { isLocationOn(context) }
    val precise = remember(resumes) { hasPrecise(context) }
    val askPrecise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resumes++ }
    var askedStorage by rememberSaveable { mutableStateOf(false) }
    var pendingShot by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf<Pair<Location, PlaceInfo>?>(null) }
    var mapThumb by remember { mutableStateOf<Bitmap?>(null) }
    var snapshotNow by remember { mutableStateOf<(suspend () -> Bitmap?)?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var rawName by rememberSaveable { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf<Stage>(Stage.Ready) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val count by remember { app.database.dao().observeGeoPhotos() }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    // Look up the address again whenever the phone has moved more than about 50 m.
    LaunchedEffect(fix) {
        val f = fix ?: return@LaunchedEffect
        val last = place?.first
        if (last != null && last.distanceTo(f) < 50f) return@LaunchedEffect
        store.lookUpPlace(f.latitude, f.longitude)?.let { place = f to it }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = rawName ?: return@rememberLauncherForActivityResult
        rawName = null
        if (!ok) { store.discard(name); return@rememberLauncherForActivityResult }
        stage = Stage.Working
        scope.launch {
            val takenAt = System.currentTimeMillis()
            val at = fix ?: withTimeoutOrNull(20_000) { snapshotFlow { fix }.filterNotNull().first() }
            if (at == null) {
                store.discard(name)
                Toast.makeText(context, tr("Could not get your location. Please try again outdoors."), Toast.LENGTH_LONG).show()
                stage = Stage.Ready
                return@launch
            }
            val info = place?.takeIf { it.first.distanceTo(at) < 100f }?.second ?: store.lookUpPlace(at.latitude, at.longitude)
            val thumb = snapshotNow?.invoke() ?: mapThumb
            val photo = runCatching { store.finish(name, at, info, note, thumb, takenAt) }.getOrNull()
            if (photo == null) {
                Toast.makeText(context, tr("The photo could not be saved"), Toast.LENGTH_LONG).show()
                stage = Stage.Ready
            } else {
                val id = app.database.dao().insertGeoPhoto(photo)
                stage = Stage.Done(photo.copy(id = id))
            }
        }
    }
    val openCamera: () -> Unit = {
        val (name, uri) = store.newCameraTarget()
        rawName = name
        runCatching { camera.launch(uri) }.onFailure {
            store.discard(name); rawName = null
            Toast.makeText(context, tr("No camera app found"), Toast.LENGTH_SHORT).show()
        }
    }
    // Android 8 and 9 need storage permission to put a copy in the gallery. Asked once; the photo is taken either way.
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pendingShot) { pendingShot = false; openCamera() }
    }
    val shoot: () -> Unit = {
        if (!store.canSaveToGallery() && !askedStorage) {
            askedStorage = true; pendingShot = true
            askStorage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else openCamera()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101418), contentColor = Color.White) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, tr("Close"), tint = Color.White) }
                    Text(tr("GPS camera"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOpenGallery) {
                        Icon(Icons.Filled.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("My GPS photos") + if (count.isNotEmpty()) " (${count.size})" else "", color = Color.White)
                    }
                }

                when (val s = stage) {
                    is Stage.Done -> DoneView(
                        photo = s.photo,
                        onShare = { sharePhoto(context, s.photo) },
                        onShowOnMap = { onShowOnMap(s.photo) },
                        onAnother = { stage = Stage.Ready; shoot() },
                        modifier = Modifier.weight(1f),
                    )
                    else -> Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                      // Scrolls on small screens, so the Take photo button below always stays on screen.
                      Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                      ) {
                        GpsChip(fix)
                        if (!locationOn) {
                            Notice(
                                tr("Location is switched off on this phone. Turn it on to stamp photos."),
                                tr("Turn on location"),
                            ) {
                                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                            }
                        } else if (!precise) {
                            Notice(
                                tr("Only approximate location is allowed, so the position can be off by more than a kilometre."),
                                tr("Allow precise location"),
                            ) {
                                askPrecise.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                            }
                        }
                        Text(
                            tr("Every photo gets this stamp: a small map, the address, latitude and longitude, date and time. The GPS position is also saved inside the photo file."),
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFFB0BEC5),
                        )
                        StampPreview(
                            fix = fix,
                            place = place?.second,
                            note = note,
                            time = now,
                            mapType = mapType,
                            onSnapshot = { mapThumb = it },
                            onSnapshotProvider = { snapshotNow = it },
                        )
                        OutlinedTextField(
                            value = note, onValueChange = { note = it.take(120) },
                            label = { Text(tr("Note (optional)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedLabelColor = Color.White, unfocusedLabelColor = Color(0xFFB0BEC5),
                            ),
                        )
                      }
                        if (stage is Stage.Working) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                                CircularProgressIndicator(Modifier.size(28.dp), color = Color.White)
                                Spacer(Modifier.width(12.dp))
                                Text(tr("Adding the location stamp…"))
                            }
                        } else {
                            Button(
                                onClick = shoot,
                                enabled = fix != null,
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
                            ) {
                                Icon(Icons.Filled.PhotoCamera, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (fix == null) tr("Waiting for GPS…") else tr("Take photo"), fontSize = 17.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF3E2723)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, color = Color(0xFFFFCCBC), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7043), contentColor = Color.White)) {
            Text(action)
        }
    }
}

private fun isLocationOn(context: Context): Boolean {
    val lm = context.getSystemService(LocationManager::class.java) ?: return false
    return runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(true)
}

private fun hasPrecise(context: Context): Boolean =
    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

@Composable
private fun GpsChip(fix: Location?) {
    val acc = fix?.takeIf { it.hasAccuracy() }?.accuracy
    val (label, color) = when {
        fix == null -> tr("Waiting for GPS…") to Color(0xFF9E9E9E)
        acc == null -> tr("Good") to Color(0xFF66BB6A)
        acc <= 10f -> tr("Excellent") to Color(0xFF66BB6A)
        acc <= 30f -> tr("Good") to Color(0xFF9CCC65)
        acc <= 100f -> tr("Fair") to Color(0xFFFFCA28)
        else -> tr("Weak GPS. Turn on precise location, or step outside.") to Color(0xFFEF5350)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            "GPS " + (acc?.let { "±" + it.roundToInt() + " m · " } ?: "") + label,
            color = color, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** What the stamp will look like, with the live small map that is copied into the photo. */
@Composable
private fun StampPreview(
    fix: Location?,
    place: PlaceInfo?,
    note: String,
    time: Long,
    mapType: Int,
    onSnapshot: (Bitmap) -> Unit,
    onSnapshotProvider: ((suspend () -> Bitmap?)?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.size(112.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF263238))) {
            if (fix != null) StampMap(fix, mapType, onSnapshot, onSnapshotProvider, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(8.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            val title = place?.title?.takeIf { it.isNotBlank() }
            if (title != null) {
                Text("$title ${StampText.flag(place.countryCode)}".trim(), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            place?.address?.takeIf { it.isNotBlank() && it != title }?.let {
                Text(it, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
            }
            Text(fix?.let { StampText.latLong(it.latitude, it.longitude) } ?: tr("Waiting for GPS…"), fontSize = 11.sp)
            Text(StampText.dateTime(time), fontSize = 11.sp)
            if (note.isNotBlank()) Text("Note : $note", fontSize = 11.sp, color = Color(0xFFFFE082), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A small, still Google map (lite mode) of [at] with a pin, used for the stamp. */
@Composable
private fun StampMap(
    at: Location,
    mapType: Int,
    onSnapshot: (Bitmap) -> Unit,
    onSnapshotProvider: ((suspend () -> Bitmap?)?) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context, GoogleMapOptions().liteMode(true).mapToolbarEnabled(false).mapType(mapType))
    }
    var gmap by remember { mutableStateOf<GoogleMap?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        mapView.onCreate(null)
        mapView.getMapAsync { m ->
            m.uiSettings.isMapToolbarEnabled = false
            m.setOnMapClickListener { } // lite maps open Google Maps on a tap otherwise
            m.setOnMarkerClickListener { true }
            gmap = m
        }
        var started = false
        var resumed = false
        val sync = {
            val st = lifecycle.currentState
            if (st.isAtLeast(Lifecycle.State.STARTED) && !started) { mapView.onStart(); started = true }
            if (st.isAtLeast(Lifecycle.State.RESUMED) && !resumed) { mapView.onResume(); resumed = true }
        }
        sync()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            onSnapshotProvider(null)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Move only when the phone has moved more than about 10 m, so the map is not redrawn all the time.
    val key = (at.latitude * 10_000).roundToInt() to (at.longitude * 10_000).roundToInt()
    LaunchedEffect(gmap, key) {
        val m = gmap ?: return@LaunchedEffect
        val p = GLatLng(at.latitude, at.longitude)
        m.clear()
        m.moveCamera(CameraUpdateFactory.newLatLngZoom(p, 17f))
        m.addMarker(MarkerOptions().position(p))
        m.setOnMapLoadedCallback { m.snapshot { it?.let(onSnapshot) } }
        // Lite maps do not always report a redraw, so take a picture a moment later as well.
        delay(3000)
        m.snapshot { it?.let(onSnapshot) }
    }
    LaunchedEffect(gmap) {
        val m = gmap ?: return@LaunchedEffect
        val provider: suspend () -> Bitmap? = {
            withTimeoutOrNull(2000) {
                suspendCancellableCoroutine<Bitmap?> { cont -> m.snapshot { if (cont.isActive) cont.resume(it) } }
            }
        }
        onSnapshotProvider(provider)
    }
    AndroidView(factory = { mapView }, modifier = modifier)
}

@Composable
private fun DoneView(
    photo: GeoPhotoEntity,
    onShare: () -> Unit,
    onShowOnMap: () -> Unit,
    onAnother: () -> Unit,
    modifier: Modifier,
) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val bmp by produceState<Bitmap?>(null, photo.fileName) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.geoPhotos.thumbnail(photo.fileName, 1600) }
    }
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                ?: CircularProgressIndicator(color = Color.White)
        }
        Text(
            if (app.geoPhotos.canSaveToGallery()) tr("Saved. A copy is in your phone's gallery, in Pictures › FieldMate.")
            else tr("Saved in FieldMate. Use Share to send it or keep a copy."),
            style = MaterialTheme.typography.bodySmall, color = Color(0xFFB0BEC5),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(tr("Share"), color = Color.White)
            }
            OutlinedButton(onClick = onShowOnMap, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Map, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(tr("On map"), color = Color.White)
            }
        }
        Button(
            onClick = onAnother,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(bottom = 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
        ) {
            Icon(Icons.Filled.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(tr("Take another"), fontSize = 17.sp)
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** All GPS camera photos, newest first, with a switch to show them as pins on the map. */
@Composable
fun GeoPhotosDialog(
    pinsOnMap: Boolean,
    onPinsOnMap: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpen: (GeoPhotoEntity) -> Unit,
) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val photos by remember { app.database.dao().observeGeoPhotos() }.collectAsStateWithLifecycle(initialValue = emptyList())
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) }
                    Text(tr("My GPS photos") + " (${photos.size})", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
                Row(
                    Modifier.fillMaxWidth().clickable { onPinsOnMap(!pinsOnMap) }.padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Show photos as pins on the map"), modifier = Modifier.weight(1f))
                    Switch(checked = pinsOnMap, onCheckedChange = onPinsOnMap)
                }
                if (photos.isEmpty()) {
                    Text(
                        tr("No GPS photos yet. Tap the camera button on the map to take one."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                    ) {
                        items(photos, key = { it.id }) { p ->
                            Column(Modifier.clickable { onOpen(p) }) {
                                GeoThumb(p, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)))
                                Text(
                                    p.place.ifBlank { StampText.latLong(p.lat, p.lng) },
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    com.fieldmate.app.ui.value.shortDate(p.takenAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeoThumb(p: GeoPhotoEntity, modifier: Modifier) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val bmp by produceState<Bitmap?>(null, p.fileName) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.geoPhotos.thumbnail(p.fileName) }
    }
    Box(modifier.background(Color(0xFFE0E0E0))) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** One GPS photo full screen, with share, show on map and delete. */
@Composable
fun GeoPhotoViewer(photo: GeoPhotoEntity, onDismiss: () -> Unit, onShowOnMap: (GeoPhotoEntity) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val bmp by produceState<Bitmap?>(null, photo.fileName) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.geoPhotos.thumbnail(photo.fileName, 1600) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, tr("Close"), tint = Color.White) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onShowOnMap(photo) }) { Icon(Icons.Filled.Map, tr("Show on map"), tint = Color.White) }
                IconButton(onClick = { sharePhoto(context, photo) }) { Icon(Icons.Filled.Share, tr("Share"), tint = Color.White) }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, tr("Delete"), tint = Color.White) }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete this photo?")) },
            text = { Text(tr("It is removed from FieldMate. A copy already in your phone's gallery stays there.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        app.database.dao().deleteGeoPhoto(photo.id)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.geoPhotos.file(photo.fileName).delete() }
                        onDismiss()
                    }
                }) { Text(tr("Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } },
        )
    }
}

private fun sharePhoto(context: Context, photo: GeoPhotoEntity) {
    val app = context.applicationContext as FieldMateApp
    val uri = app.geoPhotos.shareUri(photo.fileName)
    val text = listOf(photo.place, StampText.latLong(photo.lat, photo.lng), "https://maps.google.com/?q=${photo.lat},${photo.lng}")
        .filter { it.isNotBlank() }.joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).setType("image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Share photo")))
}

/**
 * The phone's position, kept up to date from GPS and the network while the screen is open.
 * Starts with the last known position when it is recent.
 */
@SuppressLint("MissingPermission")
@Composable
private fun rememberLocationFix(context: Context, key: Int): androidx.compose.runtime.State<Location?> {
    val state = remember { mutableStateOf<Location?>(null) }
    DisposableEffect(key) {
        val lm = context.getSystemService(LocationManager::class.java)
        fun offer(loc: Location) {
            val old = state.value
            val better = old == null ||
                loc.time - old.time > 10_000 ||
                (loc.hasAccuracy() && (!old.hasAccuracy() || loc.accuracy <= old.accuracy + 5f))
            if (better) state.value = loc
        }
        runCatching {
            lm?.getProviders(true)?.mapNotNull { lm.getLastKnownLocation(it) }
                ?.filter { System.currentTimeMillis() - it.time < 2 * 60_000 }
                ?.minByOrNull { if (it.hasAccuracy()) it.accuracy else 9999f }
                ?.let(::offer)
        }
        val listener = LocationListener { offer(it) }
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { p ->
            runCatching { if (lm?.isProviderEnabled(p) == true) lm.requestLocationUpdates(p, 1000L, 0f, listener, Looper.getMainLooper()) }
        }
        onDispose { runCatching { lm?.removeUpdates(listener) } }
    }
    return state
}

