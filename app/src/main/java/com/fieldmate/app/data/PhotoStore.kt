package com.fieldmate.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Keeps field photos in the app's private storage, resized so they stay small. */
class PhotoStore(private val context: Context) {
    val dir: File get() = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    /** A new empty file and its content link, for the camera app to write into. */
    fun newCameraTarget(): Pair<String, Uri> {
        val name = "cam_${UUID.randomUUID()}.jpg"
        val f = file(name)
        f.createNewFile()
        return name to FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    /** Copies a picked picture into app storage as a JPEG no larger than [maxSide] pixels. Returns its file name. */
    suspend fun importUri(uri: Uri, maxSide: Int = 2048): String? = withContext(Dispatchers.IO) {
        runCatching {
            val name = "img_${UUID.randomUUID()}.jpg"
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val rotation = context.contentResolver.openInputStream(uri)?.use { exifRotation(ExifInterface(it)) } ?: 0
            save(rotate(bmp, rotation), name)
            name
        }.getOrNull()
    }

    /** Shrinks a photo the camera wrote straight into [name]. */
    suspend fun finishCamera(name: String, maxSide: Int = 2048): Boolean = withContext(Dispatchers.IO) {
        val f = file(name)
        if (!f.exists() || f.length() == 0L) { f.delete(); return@withContext false }
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            val rotation = exifRotation(ExifInterface(f.path))
            save(rotate(bmp, rotation), name)
            true
        }.getOrDefault(f.exists())
    }

    /** A small version of a photo for lists. */
    fun thumbnail(name: String, side: Int = 320): Bitmap? = runCatching {
        val f = file(name)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /** Deletes photo files that no field uses any more. */
    suspend fun cleanUp(dao: FieldDao) = withContext(Dispatchers.IO) {
        val used = dao.getAllPhotos().map { it.fileName }.toSet()
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000 // leave very new files (a camera shot in progress)
        dir.listFiles()?.filter { it.name !in used && it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    private fun save(bmp: Bitmap, name: String) {
        file(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private fun exifRotation(exif: ExifInterface): Int = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    private fun rotate(bmp: Bitmap, degrees: Int): Bitmap =
        if (degrees == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
