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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
 * The GPS camera: a live camera view with the location stamp shown on top while you frame the
 * shot. The photo gets the same stamp drawn in, and GPS tags in its EXIF.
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
    val hostView = LocalView.current

    // Re-check location and camera access when the screen comes back (for example from the phone's settings).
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
    var place by remember { mutableStateOf<Pair<Location, PlaceInfo>?>(null) }
    var mapThumb by remember { mutableStateOf<Bitmap?>(null) }
    var snapshotNow by remember { mutableStateOf<(suspend () -> Bitmap?)?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var editNote by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf<Stage>(Stage.Ready) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val count by remember { app.database.dao().observeGeoPhotos() }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1_000L * (60 - (now / 1000) % 60)) } }

    // Look up the address again whenever the phone has moved more than about 50 m.
    LaunchedEffect(fix) {
        val f = fix ?: return@LaunchedEffect
        val last = place?.first
        if (last != null && last.distanceTo(f) < 50f) return@LaunchedEffect
        store.lookUpPlace(f.latitude, f.longitude)?.let { place = f to it }
    }

    // Camera permission (asked when the screen opens).
    val hasCameraHw = remember { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY) }
    var cameraAllowed by remember { mutableStateOf(hasPermission(context, android.Manifest.permission.CAMERA)) }
    LaunchedEffect(resumes) { cameraAllowed = hasPermission(context, android.Manifest.permission.CAMERA) }
    var cameraAsks by rememberSaveable { mutableStateOf(0) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> cameraAllowed = ok; cameraAsks++ }
    LaunchedEffect(Unit) { if (hasCameraHw && !cameraAllowed && cameraAsks == 0) askCamera.launch(android.Manifest.permission.CAMERA) }
    val requestCamera: () -> Unit = {
        if (cameraAsks >= 2) {
            // Android stops showing the question after two refusals; the app's settings page is the way then.
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } else askCamera.launch(android.Manifest.permission.CAMERA)
    }

    // Android 8 and 9 need storage permission to put a copy in the gallery. Asked once; photos are kept in the app either way.
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(cameraAllowed) {
        if (cameraAllowed && !store.canSaveToGallery() && !askedStorage) {
            askedStorage = true
            askStorage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    val process: (String, Long, Float) -> Unit = { name, takenAt, aspect ->
        stage = Stage.Working
        scope.launch {
            val at = fix ?: withTimeoutOrNull(20_000) { snapshotFlow { fix }.filterNotNull().first() }
            if (at == null) {
                store.discard(name)
                Toast.makeText(context, tr("Could not get your location. Please try again outdoors."), Toast.LENGTH_LONG).show()
                stage = Stage.Ready
                return@launch
            }
            val info = place?.takeIf { it.first.distanceTo(at) < 100f }?.second ?: store.lookUpPlace(at.latitude, at.longitude)
            val thumb = snapshotNow?.invoke() ?: mapThumb
            val photo = runCatching { store.finish(name, at, info, note, thumb, takenAt, cropAspect = aspect) }.getOrNull()
            if (photo == null) {
                Toast.makeText(context, tr("The photo could not be saved"), Toast.LENGTH_LONG).show()
                stage = Stage.Ready
            } else {
                val id = app.database.dao().insertGeoPhoto(photo)
                stage = Stage.Done(photo.copy(id = id))
            }
        }
    }

    // Drawn over the whole app window (not as a dialog), so the phone reports its status and navigation bars correctly.
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, tr("Close"), tint = Color.White) }
                    Text(tr("GPS camera"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = onOpenGallery) {
                        Icon(Icons.Filled.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("My GPS photos") + if (count.isNotEmpty()) " (${count.size})" else "", color = Color.White, maxLines = 1)
                    }
                }

                when (val s = stage) {
                    is Stage.Done -> DoneView(
                        photo = s.photo,
                        onShare = { sharePhoto(context, s.photo) },
                        onShowOnMap = { onShowOnMap(s.photo) },
                        onAnother = { stage = Stage.Ready },
                        modifier = Modifier.weight(1f),
                    )
                    else -> Column(Modifier.weight(1f)) {
                        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!locationOn) {
                                Notice(tr("Location is switched off on this phone. Turn it on to stamp photos."), tr("Turn on location")) {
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
                        }
                        when {
                            !hasCameraHw -> Message(tr("This phone has no camera."), Modifier.weight(1f))
                            !cameraAllowed -> Column(
                                Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Filled.PhotoCamera, null, tint = Color(0xFF9E9E9E), modifier = Modifier.size(56.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    tr("FieldMate needs the camera to take GPS photos. Photos stay on your phone."),
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = requestCamera,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
                                ) { Text(tr("Allow camera")) }
                            }
                            else -> LiveCamera(
                                fix = fix,
                                place = place?.second,
                                note = note,
                                time = now,
                                mapType = mapType,
                                working = stage is Stage.Working,
                                onSnapshot = { mapThumb = it },
                                onSnapshotProvider = { snapshotNow = it },
                                onNote = { editNote = true },
                                onCaptured = process,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (editNote) {
        var text by remember { mutableStateOf(note) }
        AlertDialog(
            onDismissRequest = { editNote = false },
            title = { Text(tr("Note (optional)")) },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it.take(120) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { TextButton(onClick = { note = text.trim(); editNote = false }) { Text(tr("Done")) } },
            dismissButton = { TextButton(onClick = { editNote = false }) { Text(tr("Cancel")) } },
        )
    }
}

/** Opens the GPS camera over the whole app (above the tabs), from wherever it is asked for. */
object GpsCameraHost {
    class Request(
        val mapType: Int,
        val onDismiss: () -> Unit,
        val onOpenGallery: () -> Unit,
        val onShowOnMap: (GeoPhotoEntity) -> Unit,
    )
    var request by mutableStateOf<Request?>(null)
}

/** Put once at the top of the app's screen, above everything else. */
@Composable
fun GpsCameraOverlay() {
    val r = GpsCameraHost.request ?: return
    GpsCameraDialog(mapType = r.mapType, onDismiss = r.onDismiss, onOpenGallery = r.onOpenGallery, onShowOnMap = r.onShowOnMap)
}

private fun hasPermission(context: Context, permission: String) =
    androidx.core.content.ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

@Composable
private fun Message(text: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Color(0xFFB0BEC5))
    }
}

/**
 * Space to leave at the bottom for the phone's navigation bar or gesture line. Some phones don't tell a
 * full-screen dialog about it, so the app's own window is asked too, and the larger answer is used.
 */
@Composable
private fun rememberBottomBarPadding(hostView: android.view.View): androidx.compose.ui.unit.Dp {
    val density = LocalDensity.current
    val own = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val host = remember(hostView) {
        androidx.core.view.ViewCompat.getRootWindowInsets(hostView)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars() or androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures())
            ?.bottom ?: 0
    }
    return maxOf(own, with(density) { host.toDp() }) + 8.dp
}

/** The live camera view, 3:4 like the photo, with the stamp drawn on top exactly where it will be in the photo. */
@Composable
private fun LiveCamera(
    fix: Location?,
    place: PlaceInfo?,
    note: String,
    time: Long,
    mapType: Int,
    working: Boolean,
    onSnapshot: (Bitmap) -> Unit,
    onSnapshotProvider: ((suspend () -> Bitmap?)?) -> Unit,
    onNote: () -> Unit,
    onCaptured: (String, Long, Float) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val owner = LocalLifecycleOwner.current
    val controller = remember {
        val ratio = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
            .setAspectRatioStrategy(androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
        androidx.camera.view.LifecycleCameraController(context).apply {
            setEnabledUseCases(androidx.camera.view.CameraController.IMAGE_CAPTURE)
            previewResolutionSelector = ratio
            imageCaptureResolutionSelector = ratio
        }
    }
    DisposableEffect(owner, controller) {
        runCatching { controller.bindToLifecycle(owner) }
        onDispose { runCatching { controller.unbind() } }
    }
    var flash by rememberSaveable { mutableStateOf(androidx.camera.core.ImageCapture.FLASH_MODE_OFF) }
    LaunchedEffect(flash) { runCatching { controller.imageCaptureFlashMode = flash } }
    var front by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(front) {
        runCatching {
            controller.cameraSelector = if (front) androidx.camera.core.CameraSelector.DEFAULT_FRONT_CAMERA
            else androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    var busy by remember { mutableStateOf(false) }
    val frameAspect = remember { floatArrayOf(0.75f) } // width ÷ height of the camera view, kept without redrawing

    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // The view fills all the room there is; the saved photo is cut to the same shape, so it matches what you framed.
            val w = minOf(maxWidth, maxHeight)
            val aspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 0.75f
            frameAspect[0] = aspect
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        androidx.camera.view.PreviewView(ctx).apply {
                            scaleType = androidx.camera.view.PreviewView.ScaleType.FILL_CENTER
                            implementationMode = androidx.camera.view.PreviewView.ImplementationMode.COMPATIBLE
                            this.controller = controller
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                LiveStamp(
                    width = w, fix = fix, place = place, note = note, time = time, mapType = mapType,
                    onSnapshot = onSnapshot, onSnapshotProvider = onSnapshotProvider,
                )
                Box(
                    Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 5.dp),
                ) { GpsChip(fix) }
                if (working || busy) {
                    Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text(tr("Adding the location stamp…"))
                        }
                    }
                }
            }
        }
        // Controls: note, shutter, flash and front / back camera.
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundTool(Icons.AutoMirrored.Filled.Notes, tr("Note (optional)"), onClick = onNote)
            RoundTool(
                when (flash) {
                    androidx.camera.core.ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                    androidx.camera.core.ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                    else -> Icons.Filled.FlashOff
                },
                tr("Flash"),
            ) {
                flash = when (flash) {
                    androidx.camera.core.ImageCapture.FLASH_MODE_OFF -> androidx.camera.core.ImageCapture.FLASH_MODE_AUTO
                    androidx.camera.core.ImageCapture.FLASH_MODE_AUTO -> androidx.camera.core.ImageCapture.FLASH_MODE_ON
                    else -> androidx.camera.core.ImageCapture.FLASH_MODE_OFF
                }
            }
            val ready = fix != null && !working && !busy
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Color.White.copy(alpha = if (ready) 1f else 0.4f))
                    .clickable(enabled = ready) {
                        busy = true
                        val (name, _) = app.geoPhotos.newCameraTarget()
                        val takenAt = System.currentTimeMillis()
                        val options = androidx.camera.core.ImageCapture.OutputFileOptions.Builder(app.geoPhotos.file(name)).build()
                        runCatching {
                            controller.takePicture(
                                options,
                                androidx.core.content.ContextCompat.getMainExecutor(context),
                                object : androidx.camera.core.ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: androidx.camera.core.ImageCapture.OutputFileResults) {
                                        busy = false
                                        onCaptured(name, takenAt, frameAspect[0])
                                    }
                                    override fun onError(exception: androidx.camera.core.ImageCaptureException) {
                                        busy = false
                                        app.geoPhotos.discard(name)
                                        Toast.makeText(context, tr("The photo could not be saved"), Toast.LENGTH_LONG).show()
                                    }
                                },
                            )
                        }.onFailure {
                            busy = false
                            app.geoPhotos.discard(name)
                            Toast.makeText(context, tr("The photo could not be saved"), Toast.LENGTH_LONG).show()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(62.dp).clip(CircleShape).background(Color(0xFF2E7D32)), contentAlignment = Alignment.Center) {
                    if (fix == null) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 3.dp)
                    else Icon(Icons.Filled.PhotoCamera, tr("Take photo"), tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            RoundTool(Icons.Filled.Cameraswitch, tr("Switch camera")) { front = !front }
            Spacer(Modifier.size(48.dp))
        }
        if (fix == null) {
            Text(
                tr("Waiting for GPS…"), color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun RoundTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0x33FFFFFF)),
    ) { Icon(icon, label, tint = if (enabled) Color.White else Color(0x55FFFFFF)) }
}

/**
 * The stamp over the live camera view, laid out with the same proportions as [com.fieldmate.app.data.GeoStamp]
 * so what you see is what the photo gets.
 */
@Composable
private fun LiveStamp(
    width: androidx.compose.ui.unit.Dp,
    fix: Location?,
    place: PlaceInfo?,
    note: String,
    time: Long,
    mapType: Int,
    onSnapshot: (Bitmap) -> Unit,
    onSnapshotProvider: ((suspend () -> Bitmap?)?) -> Unit,
) {
    val density = LocalDensity.current
    val u = width / 1080f
    fun sp(n: Float) = with(density) { (u * n).toSp() }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = u * 22f, end = u * 22f, bottom = u * 22f),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.size(u * 300f).clip(RoundedCornerShape(u * 18f)).background(Color(0xFF263238))) {
                if (fix != null) StampMap(fix, mapType, onSnapshot, onSnapshotProvider, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(u * 14f))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Row(
                    Modifier.clip(RoundedCornerShape(u * 10f)).background(Color(0xCC1B1B1B)).padding(horizontal = u * 12f, vertical = u * 6f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(u * 16f).clip(CircleShape).background(Color(0xFF2E7D32)))
                    Spacer(Modifier.width(u * 8f))
                    Text("FieldMate GPS Camera", fontSize = sp(24f), lineHeight = sp(30f), color = Color.White, maxLines = 1)
                }
                Spacer(Modifier.height(u * 8f))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(u * 18f)).background(Color(0x99000000)).padding(u * 22f),
                    verticalArrangement = Arrangement.spacedBy(u * 4f),
                ) {
                    val title = place?.title?.takeIf { it.isNotBlank() }
                    if (title != null) {
                        Text(
                            "$title ${StampText.flag(place.countryCode)}".trim(), color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = sp(44f), lineHeight = sp(52f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    place?.address?.takeIf { it.isNotBlank() && it != title }?.let {
                        Text(it, color = Color.White, fontSize = sp(30f), lineHeight = sp(36f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        fix?.let { StampText.latLong(it.latitude, it.longitude) } ?: tr("Waiting for GPS…"),
                        color = Color.White, fontSize = sp(30f), lineHeight = sp(36f), maxLines = 1,
                    )
                    Text(StampText.dateTime(time), color = Color.White, fontSize = sp(30f), lineHeight = sp(36f), maxLines = 2)
                    if (note.isNotBlank()) {
                        Text(
                            "Note : $note", color = Color(0xFFFFE082), fontSize = sp(30f), lineHeight = sp(36f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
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
    val hostView = LocalView.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val bottomPad = rememberBottomBarPadding(hostView)
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomPad)) {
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

