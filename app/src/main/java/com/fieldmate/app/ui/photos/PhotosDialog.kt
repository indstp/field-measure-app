package com.fieldmate.app.ui.photos

import com.fieldmate.app.i18n.tr

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.data.PhotoEntity
import com.fieldmate.app.data.ShapeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Photos of one field: add from the gallery or camera, view full screen, share or delete. */
@Composable
fun PhotosDialog(field: ShapeEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val dao = app.database.dao()
    val store = app.photos
    val scope = rememberCoroutineScope()
    val photos by remember(field.id) { dao.observePhotos(field.id) }.collectAsState(initial = emptyList())
    var viewing by remember { mutableStateOf<PhotoEntity?>(null) }
    var pendingCamera by remember { mutableStateOf<String?>(null) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        scope.launch {
            val names = uris.mapNotNull { store.importUri(it) }
            if (names.isNotEmpty()) dao.insertPhotos(names.map { PhotoEntity(shapeId = field.id, fileName = it) })
            if (names.size < uris.size) Toast.makeText(context, tr("Some pictures could not be added"), Toast.LENGTH_SHORT).show()
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = pendingCamera ?: return@rememberLauncherForActivityResult
        pendingCamera = null
        scope.launch {
            if (ok && store.finishCamera(name)) dao.insertPhotos(listOf(PhotoEntity(shapeId = field.id, fileName = name)))
            else withContext(Dispatchers.IO) { store.file(name).delete() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Photos · ${field.name}") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(tr("Gallery"))
                    }
                    OutlinedButton(onClick = {
                        val (name, uri) = store.newCameraTarget()
                        pendingCamera = name
                        runCatching { camera.launch(uri) }.onFailure {
                            Toast.makeText(context, tr("No camera app found"), Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Filled.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(tr("Camera"))
                    }
                }
                Spacer(Modifier.padding(4.dp))
                if (photos.isEmpty()) {
                    Text(
                        tr("Add pictures of the field, its boundary stones or documents. They are kept on this phone ") +
                            "and included when you share as KMZ or PDF.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 360.dp),
                    ) {
                        items(photos, key = { it.id }) { p ->
                            Thumb(p, Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).clickable { viewing = p })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Done")) } },
    )

    viewing?.let { p ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                val full by produceState<Bitmap?>(null, p.fileName) {
                    value = withContext(Dispatchers.IO) { store.thumbnail(p.fileName, 1600) }
                }
                full?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewing = null }) { Icon(Icons.Filled.Close, tr("Close"), tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", store.file(p.fileName))
                        val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, tr("Share photo")))
                    }) { Icon(Icons.Filled.Share, tr("Share"), tint = Color.White) }
                    IconButton(onClick = {
                        scope.launch { dao.deletePhoto(p.id); withContext(Dispatchers.IO) { store.file(p.fileName).delete() } }
                        viewing = null
                    }) { Icon(Icons.Filled.Delete, tr("Delete"), tint = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun Thumb(p: PhotoEntity, modifier: Modifier) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val bmp by produceState<Bitmap?>(null, p.fileName) {
        value = withContext(Dispatchers.IO) { app.photos.thumbnail(p.fileName) }
    }
    Box(modifier.background(Color(0xFFE0E0E0))) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
