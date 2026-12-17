package com.fieldmate.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.fieldmate.app.geo.StampText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

/** The place name and address the phone found for a spot. */
data class PlaceInfo(val title: String, val address: String, val countryCode: String?)

/**
 * GPS camera photos: the camera app writes a picture into a private file, then [finish] draws the
 * location stamp on it, writes GPS tags into its EXIF and puts a copy in the phone's gallery.
 */
class GeoPhotoStore(private val context: Context) {
    val dir: File get() = File(context.filesDir, "gps_photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    fun shareUri(name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file(name))

    /** A new empty file and its content link, for the camera app to write into. */
    fun newCameraTarget(): Pair<String, Uri> {
        val name = "raw_${System.currentTimeMillis()}.jpg"
        file(name).createNewFile()
        return name to shareUri(name)
    }

    fun discard(name: String) { file(name).delete() }

    /** Removes camera files left over from shots that were never finished. */
    fun cleanUpRaw() {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000
        dir.listFiles()?.filter { it.name.startsWith("raw_") && it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    /** Looks up the place name and address for a spot, or null when offline or nothing was found. */
    suspend fun lookUpPlace(lat: Double, lng: Double): PlaceInfo? = withTimeoutOrNull(8000) {
        if (!Geocoder.isPresent()) return@withTimeoutOrNull null
        val g = Geocoder(context, Locale.getDefault())
        val a: android.location.Address? = if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    g.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<android.location.Address>) {
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }
                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { g.getFromLocation(lat, lng, 1)?.firstOrNull() }.getOrNull()
            }
        }
        a ?: return@withTimeoutOrNull null
        val title = StampText.placeTitle(a.locality ?: a.subAdminArea ?: a.subLocality, a.adminArea, a.countryName)
        val address = (0..a.maxAddressLineIndex).mapNotNull { a.getAddressLine(it) }.joinToString(", ")
        PlaceInfo(title, address, a.countryCode)
    }

    /**
     * Turns the camera's picture in [rawName] into the finished GPS photo: resized, upright, with the
     * stamp drawn on it, GPS tags in its EXIF, and a copy in the gallery (Android 10 and newer).
     * Returns the photo to save, or null if the camera wrote nothing.
     */
    suspend fun finish(
        rawName: String,
        fix: Location,
        place: PlaceInfo?,
        note: String,
        mapThumb: Bitmap?,
        takenAt: Long = System.currentTimeMillis(),
        maxSide: Int = 3000,
        /** Width ÷ height of the camera view, so the photo is cut to what was framed. */
        cropAspect: Float? = null,
    ): GeoPhotoEntity? = withContext(Dispatchers.IO) {
        val raw = file(rawName)
        if (!raw.exists() || raw.length() == 0L) { raw.delete(); return@withContext null }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(raw.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(raw.path, BitmapFactory.Options().apply {
            inSampleSize = sample; inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: run { raw.delete(); return@withContext null }
        val camExif = runCatching { ExifInterface(raw.path) }.getOrNull()
        val rotation = when (camExif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        var bmp = if (rotation == 0) decoded else
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                .also { if (it !== decoded) decoded.recycle() }
        if (cropAspect != null && cropAspect > 0f) {
            val current = bmp.width.toFloat() / bmp.height
            val cropped = when {
                current > cropAspect * 1.02f -> {
                    val w = (bmp.height * cropAspect).toInt()
                    Bitmap.createBitmap(bmp, (bmp.width - w) / 2, 0, w, bmp.height)
                }
                current < cropAspect / 1.02f -> {
                    val h = (bmp.width / cropAspect).toInt()
                    Bitmap.createBitmap(bmp, 0, (bmp.height - h) / 2, bmp.width, h)
                }
                else -> bmp
            }
            if (cropped !== bmp) { bmp.recycle(); bmp = cropped }
        }
        if (!bmp.isMutable) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)

        val zone = TimeZone.getDefault()
        val title = place?.title?.takeIf { it.isNotBlank() }?.let { it + " " + StampText.flag(place.countryCode) }?.trim()
        GeoStamp.draw(
            bmp,
            GeoStamp.Info(
                title = title,
                address = place?.address?.takeIf { it.isNotBlank() && it != place.title },
                coordinates = StampText.latLong(fix.latitude, fix.longitude),
                dateTime = StampText.dateTime(takenAt, zone),
                note = note.trim().takeIf { it.isNotEmpty() },
            ),
            mapThumb,
        )

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(takenAt))
        val name = "GPS_${stamp}_${(takenAt % 1000).toString().padStart(3, '0')}.jpg"
        val out = file(name)
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()

        runCatching {
            val exif = ExifInterface(out.path)
            // Keep the camera's own details (make, model, exposure...) where it gave them.
            camExif?.let { src ->
                listOf(
                    ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_F_NUMBER,
                    ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                    ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
                ).forEach { tag -> src.getAttribute(tag)?.let { exif.setAttribute(tag, it) } }
            }
            exif.setGpsInfo(fix)
            if (!fix.hasAltitude()) { exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null); exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null) }
            val exifTime = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = zone }.format(Date(takenAt))
            val offset = StampText.gmtOffset(takenAt, zone).removePrefix("GMT ")
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifTime)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifTime)
            exif.setAttribute(ExifInterface.TAG_DATETIME, exifTime)
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME, offset)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "FieldMate")
            val description = listOfNotNull(place?.address?.takeIf { it.isNotBlank() } ?: place?.title, note.trim().takeIf { it.isNotEmpty() })
                .joinToString(" · ")
            if (description.isNotEmpty()) exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, description)
            if (note.isNotBlank()) exif.setAttribute(ExifInterface.TAG_USER_COMMENT, note.trim())
            exif.saveAttributes()
        }
        raw.delete()
        runCatching { copyToGallery(out) }

        GeoPhotoEntity(
            fileName = name,
            lat = fix.latitude,
            lng = fix.longitude,
            accuracyM = if (fix.hasAccuracy()) fix.accuracy.toDouble() else null,
            altitudeM = if (fix.hasAltitude()) fix.altitude else null,
            place = place?.title.orEmpty(),
            address = place?.address.orEmpty(),
            note = note.trim(),
            takenAt = takenAt,
        )
    }

    /** Puts a copy in Pictures/FieldMate so it shows in the phone's gallery (Android 10 and newer). */
    private fun copyToGallery(f: File) {
        if (Build.VERSION.SDK_INT < 29) {
            // Android 8 and 9: write into Pictures/FieldMate directly, when storage permission was given.
            if (!canSaveToGallery()) return
            @Suppress("DEPRECATION")
            val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "FieldMate").apply { mkdirs() }
            val target = File(folder, f.name)
            f.copyTo(target, overwrite = true)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("image/jpeg"), null)
            return
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FieldMate")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        runCatching {
            resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }.onFailure { resolver.delete(uri, null, null) }
    }

    /** True when photos can be copied to the gallery: always on Android 10+, with storage permission on 8 and 9. */
    fun canSaveToGallery(): Boolean = Build.VERSION.SDK_INT >= 29 ||
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    /** A small version of a photo for lists and map pins. */
    fun thumbnail(name: String, side: Int = 320): Bitmap? = runCatching {
        val f = file(name)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
