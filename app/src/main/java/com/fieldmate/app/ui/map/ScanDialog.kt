@file:OptIn(ExperimentalMaterial3Api::class)

package com.fieldmate.app.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.i18n.tr
import com.fieldmate.app.scan.CoordScan
import com.fieldmate.app.scan.PhotoReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun inRange(text: String, max: Double): Double? = text.trim().toDoubleOrNull()?.takeIf { it in -max..max }
private fun written(v: Double?, digits: Int): String = v?.let { String.format(Locale.US, "%.${digits.coerceIn(2, 9)}f", it) } ?: ""

/**
 * Reads corners from a photo of a paper with printed coordinates. The photo stays beside the numbers,
 * so the person can check and correct every one of them before anything is added to the map.
 */
@Composable
fun ScanCoordinatesDialog(single: Boolean, onDismiss: () -> Unit, onAdd: (List<LatLng>) -> Unit) {
    val context = LocalContext.current
    val store = (context.applicationContext as FieldMateApp).photos
    val scope = rememberCoroutineScope()
    // Kept through a screen rotation. Rows are "lat,lng" texts, exactly as typed.
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var rows by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var reading by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }

    fun forget(name: String?) { if (name != null) store.file(name).delete() }
    fun close(points: List<LatLng>?) {
        forget(photo); photo = null
        if (points == null) onDismiss() else onAdd(points)
    }
    fun use(name: String?) {
        if (name == null) { Toast.makeText(context, tr("Could not open this photo"), Toast.LENGTH_LONG).show(); return }
        forget(photo)
        rows = null; picture = null; photo = name
    }

    // Shows the photo and reads it. After a rotation the numbers are already there, so only the photo is loaded.
    LaunchedEffect(photo) {
        val name = photo ?: return@LaunchedEffect
        reading = rows == null
        val bmp = withContext(Dispatchers.IO) { store.thumbnail(name, SCAN_SIDE) }
        picture = bmp
        if (rows == null) {
            val found = if (bmp == null) emptyList() else runCatching { PhotoReader.read(bmp) }
                .onFailure { Log.w("FieldMateScan", "Could not read the photo", it) }.getOrDefault(emptyList())
            rows = found.map { written(it.lat, it.latDigits) + "," + written(it.lng, it.lngDigits) }
        }
        reading = false
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { reading = true; val name = store.importUri(uri, SCAN_SIDE); reading = false; use(name) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = pendingCamera ?: return@rememberLauncherForActivityResult
        pendingCamera = null
        scope.launch {
            if (ok) { reading = true; val good = store.finishCamera(name, SCAN_SIDE); reading = false; use(name.takeIf { good }) }
            else withContext(NonCancellable + Dispatchers.IO) { forget(name) }
        }
    }
    val openCamera = {
        val (name, uri) = store.newCameraTarget()
        pendingCamera = name
        runCatching { camera.launch(uri) }.onFailure {
            pendingCamera = null; forget(name)
            Toast.makeText(context, tr("No camera app found"), Toast.LENGTH_SHORT).show()
        }
        Unit
    }
    // Android blocks even the phone's own camera app until this app's camera permission is given.
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else Toast.makeText(context, tr("Allow camera"), Toast.LENGTH_LONG).show()
    }

    Dialog(
        onDismissRequest = { close(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Scan from a photo"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { close(null) }) { Icon(Icons.Filled.Close, tr("Close")) }
                }
                val found = rows
                when {
                    reading -> Column(
                        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Text(tr("Reading the photo…"), modifier = Modifier.padding(top = 12.dp))
                    }
                    found == null || found.isEmpty() -> {
                        if (found != null) Text(
                            tr("No coordinates found in this photo. Try again from closer, in good light, with the paper flat."),
                            color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp),
                        )
                        Text(
                            tr("Take a photo of the paper, or pick one. Latitude and longitude must be printed, not handwritten. The photo is read on this phone and is not uploaded."),
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                        Button(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
                                else askCamera.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Icon(Icons.Filled.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Camera")) }
                        OutlinedButton(
                            onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) { Icon(Icons.Filled.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Gallery")) }
                    }
                    else -> Review(
                        rows = found, picture = picture, single = single,
                        onRows = { rows = it },
                        onAgain = { forget(photo); photo = null; picture = null; rows = null },
                        onAdd = { close(it) },
                    )
                }
            }
        }
    }
}

/** Large enough to read small print on a full page. */
private const val SCAN_SIDE = 2000

@Composable
private fun Review(
    rows: List<String>, picture: Bitmap?, single: Boolean,
    onRows: (List<String>) -> Unit, onAgain: () -> Unit, onAdd: (List<LatLng>) -> Unit,
) {
    val pairs = rows.map { it.substringBefore(',') to it.substringAfter(',') }
    val points = pairs.map { (a, b) ->
        val lat = inRange(a, 90.0); val lng = inRange(b, 180.0)
        if (lat != null && lng != null) LatLng(lat, lng) else null
    }
    val far = CoordScan.farAway(points)
    val short = CoordScan.shorter(pairs)
    fun set(i: Int, lat: String, lng: String) = onRows(rows.toMutableList().also { it[i] = clean(lat) + "," + clean(lng) })

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item(key = "photo") {
                picture?.let { ZoomablePhoto(it) }
                Text(
                    tr("Check every number against the paper before you add them."),
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp),
                )
                if (single && rows.size > 1) Text(tr("A marker uses only the first row."), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onRows(pairs.map { (a, b) -> "$b,$a" }) }) {
                    Icon(Icons.Filled.SwapHoriz, null); Spacer(Modifier.width(6.dp)); Text(tr("Swap latitude and longitude"))
                }
            }
            itemsIndexed(pairs) { i, (lat, lng) ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", modifier = Modifier.width(26.dp), style = MaterialTheme.typography.labelLarge)
                        NumberField(tr("Lat"), lat, 90.0, Modifier.weight(1f)) { set(i, it, lng) }
                        Spacer(Modifier.width(6.dp))
                        NumberField(tr("Lon"), lng, 180.0, Modifier.weight(1f)) { set(i, lat, it) }
                        IconButton(onClick = { onRows(rows.filterIndexed { n, _ -> n != i }) }) { Icon(Icons.Filled.Delete, tr("Delete")) }
                    }
                    if (i in far || i in short) Text(
                        if (i in far) tr("This point is far from the others. Check its numbers.")
                        else tr("A number here has fewer digits than the others. Check it."),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 26.dp),
                    )
                }
            }
            item(key = "add") {
                TextButton(onClick = { onRows(rows + ",") }) { Icon(Icons.Filled.Add, null); Text(tr("Add coordinate")) }
            }
        }
        if (points.any { it == null }) Text(
            tr("Fix the highlighted numbers: latitude −90…90, longitude −180…180."),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f)) { Text(tr("Try another photo")) }
            Button(
                onClick = { onAdd(points.filterNotNull().let { if (single) it.take(1) else it }) },
                enabled = points.isNotEmpty() && points.all { it != null }, modifier = Modifier.weight(1f),
            ) { Text(tr("Add") + if (single) "" else " (${points.size})") }
        }
    }
}

/** Only what belongs in a number, so a pasted text can never break the "lat,lng" rows. */
private fun clean(text: String) = text.filter { it.isDigit() || it == '.' || it == '-' }

@Composable
private fun NumberField(label: String, value: String, max: Double, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, label = { Text(label) }, modifier = modifier,
        isError = inRange(value, max) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}

/** The photo, to compare with. Pinch to zoom; when zoomed, drag to move around. */
@Composable
private fun ZoomablePhoto(bmp: Bitmap) {
    var zoom by remember(bmp) { mutableStateOf(1f) }
    var shift by remember(bmp) { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxWidth().height(230.dp).clipToBounds().background(Color(0xFF202020))
            .pointerInput(bmp) {
                detectTransformGestures { _, pan, by, _ ->
                    zoom = (zoom * by).coerceIn(1f, 8f)
                    val mx = size.width * (zoom - 1) / 2; val my = size.height * (zoom - 1) / 2
                    shift = Offset((shift.x + pan.x).coerceIn(-mx, mx), (shift.y + pan.y).coerceIn(-my, my))
                }
            },
    ) {
        Image(
            bmp.asImageBitmap(), null,
            Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = shift.x; translationY = shift.y },
            contentScale = ContentScale.Fit,
        )
    }
}
