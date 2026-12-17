package com.fieldmate.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A full backup of everything in the app (folders, fields, placemarks, photos) as one zip file,
 * so people can move to a new phone or keep a safe copy. Restoring adds to what is already there
 * and skips fields that already exist.
 */
class Backup(private val context: Context, private val dao: FieldDao, private val photos: PhotoStore) {

    data class Result(val fields: Int, val skipped: Int, val photos: Int)

    private val geoStore = GeoPhotoStore(context)

    fun suggestedName(): String =
        "FieldMate backup " + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".zip"

    suspend fun write(uri: Uri): Int = withContext(Dispatchers.IO) {
        val folders = dao.getFolders()
        val shapes = dao.getAllShapes()
        val ids = shapes.map { it.id }
        val pms = if (ids.isEmpty()) emptyList() else dao.getPlacemarks(ids)
        val pics = dao.getAllPhotos()
        val values = if (ids.isEmpty()) emptyList() else dao.getValues(ids)
        val geo = dao.getAllGeoPhotos()
        val json = JSONObject()
            .put("app", "FieldMate").put("backupVersion", 1).put("createdAt", System.currentTimeMillis())
            .put("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("name", it.name).put("createdAt", it.createdAt) }))
            .put("shapes", JSONArray(shapes.map { s ->
                JSONObject().put("id", s.id).put("name", s.name).put("notes", s.notes).put("type", s.type)
                    .put("points", s.points).put("color", s.color).put("folderId", s.folderId ?: JSONObject.NULL)
                    .put("tags", s.tags).put("areaSqM", s.areaSqM).put("lengthM", s.lengthM)
                    .put("createdAt", s.createdAt).put("updatedAt", s.updatedAt)
                    .put("owner", s.owner).put("crop", s.crop).put("surveyNo", s.surveyNo)
            }))
            .put("placemarks", JSONArray(pms.map { p ->
                JSONObject().put("shapeId", p.shapeId).put("name", p.name).put("lat", p.lat).put("lng", p.lng)
                    .put("sortOrder", p.sortOrder).put("cornerIndex", p.cornerIndex ?: JSONObject.NULL).put("notes", p.notes)
            }))
            .put("values", JSONArray(values.map { v ->
                JSONObject().put("shapeId", v.shapeId).put("date", v.date).put("rate", v.rate).put("rateUnit", v.rateUnit)
                    .put("currency", v.currency).put("kind", v.kind).put("note", v.note)
            }))
            .put("photos", JSONArray(pics.map { p ->
                JSONObject().put("shapeId", p.shapeId).put("fileName", p.fileName).put("caption", p.caption).put("createdAt", p.createdAt)
            }))
            .put("gpsPhotos", JSONArray(geo.map { g ->
                JSONObject().put("fileName", g.fileName).put("lat", g.lat).put("lng", g.lng)
                    .put("accuracyM", g.accuracyM ?: JSONObject.NULL).put("altitudeM", g.altitudeM ?: JSONObject.NULL)
                    .put("place", g.place).put("address", g.address).put("note", g.note).put("takenAt", g.takenAt)
            }))
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json")); zip.write(json.toString().toByteArray()); zip.closeEntry()
                pics.forEach { p ->
                    val f = photos.file(p.fileName)
                    if (f.exists()) { zip.putNextEntry(ZipEntry("photos/" + p.fileName)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                }
                geo.forEach { g ->
                    val f = geoStore.file(g.fileName)
                    if (f.exists()) { zip.putNextEntry(ZipEntry("gps_photos/" + g.fileName)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                }
            }
        } ?: error("Could not open the file for writing")
        shapes.size
    }

    suspend fun restore(uri: Uri): Result = withContext(Dispatchers.IO) {
        var json: JSONObject? = null
        val photoBytes = HashMap<String, ByteArray>()
        val geoBytes = HashMap<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val bytes = ByteArrayOutputStream().also { zip.copyTo(it) }.toByteArray()
                    when {
                        e.name == "backup.json" -> json = JSONObject(String(bytes))
                        e.name.startsWith("photos/") -> photoBytes[e.name.removePrefix("photos/")] = bytes
                        e.name.startsWith("gps_photos/") -> geoBytes[e.name.removePrefix("gps_photos/")] = bytes
                    }
                    e = zip.nextEntry
                }
            }
        } ?: error("Could not open the file")
        val root = json ?: error("This is not a FieldMate backup")

        // Folders: reuse one with the same name, otherwise create it.
        val existingFolders = dao.getFolders().associateBy { it.name.trim().lowercase() }
        val folderMap = HashMap<Long, Long>()
        root.optJSONArray("folders")?.let { arr ->
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                val name = f.getString("name")
                folderMap[f.getLong("id")] = existingFolders[name.trim().lowercase()]?.id
                    ?: dao.insertFolder(FolderEntity(name = name, createdAt = f.optLong("createdAt", System.currentTimeMillis())))
            }
        }

        val existingKeys = dao.getAllShapes().map { it.name.trim().lowercase() + "|" + it.points }.toHashSet()
        val shapeMap = HashMap<Long, Long>()
        var skipped = 0
        root.optJSONArray("shapes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val key = o.getString("name").trim().lowercase() + "|" + o.getString("points")
                if (key in existingKeys) { skipped++; continue }
                val oldFolder = if (o.isNull("folderId")) null else o.getLong("folderId")
                val entity = ShapeEntity(
                    name = o.getString("name"), notes = o.optString("notes"), type = o.getString("type"),
                    points = o.getString("points"), color = o.getInt("color"),
                    folderId = oldFolder?.let { folderMap[it] }, tags = o.optString("tags"),
                    areaSqM = o.optDouble("areaSqM", 0.0), lengthM = o.optDouble("lengthM", 0.0),
                    createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
                    owner = o.optString("owner"), crop = o.optString("crop"), surveyNo = o.optString("surveyNo"),
                )
                shapeMap[o.getLong("id")] = dao.insertShape(entity)
                existingKeys += key
            }
        }

        root.optJSONArray("placemarks")?.let { arr ->
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val sid = shapeMap[o.getLong("shapeId")] ?: return@mapNotNull null
                PlacemarkEntity(
                    shapeId = sid, name = o.getString("name"), lat = o.getDouble("lat"), lng = o.getDouble("lng"),
                    sortOrder = o.optInt("sortOrder"), cornerIndex = if (o.isNull("cornerIndex")) null else o.getInt("cornerIndex"),
                    notes = o.optString("notes"),
                )
            }
            if (items.isNotEmpty()) dao.insertPlacemarks(items)
        }

        root.optJSONArray("values")?.let { arr ->
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val sid = shapeMap[o.getLong("shapeId")] ?: return@mapNotNull null
                LandValueEntity(
                    shapeId = sid, date = o.getLong("date"), rate = o.getDouble("rate"), rateUnit = o.getString("rateUnit"),
                    currency = o.optString("currency"), kind = o.optString("kind", ValueKind.MARKET.name), note = o.optString("note"),
                )
            }
            if (items.isNotEmpty()) dao.insertValues(items)
        }

        var photoCount = 0
        root.optJSONArray("photos")?.let { arr ->
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val sid = shapeMap[o.getLong("shapeId")] ?: return@mapNotNull null
                val bytes = photoBytes[o.getString("fileName")] ?: return@mapNotNull null
                val name = "img_${UUID.randomUUID()}.jpg"
                photos.file(name).writeBytes(bytes)
                PhotoEntity(shapeId = sid, fileName = name, caption = o.optString("caption"), createdAt = o.optLong("createdAt"))
            }
            if (items.isNotEmpty()) dao.insertPhotos(items)
            photoCount = items.size
        }

        // GPS camera photos: skip ones already on this phone (same time and place).
        root.optJSONArray("gpsPhotos")?.let { arr ->
            val have = dao.getAllGeoPhotos().map { "${it.takenAt}|${it.lat}|${it.lng}" }.toHashSet()
            val items = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val key = "${o.getLong("takenAt")}|${o.getDouble("lat")}|${o.getDouble("lng")}"
                if (key in have) return@mapNotNull null
                val fileName = o.getString("fileName").substringAfterLast('/')
                val bytes = geoBytes[o.getString("fileName")] ?: return@mapNotNull null
                val name = if (geoStore.file(fileName).exists()) "GPS_${UUID.randomUUID()}.jpg" else fileName
                geoStore.file(name).writeBytes(bytes)
                GeoPhotoEntity(
                    fileName = name, lat = o.getDouble("lat"), lng = o.getDouble("lng"),
                    accuracyM = if (o.isNull("accuracyM")) null else o.optDouble("accuracyM"),
                    altitudeM = if (o.isNull("altitudeM")) null else o.optDouble("altitudeM"),
                    place = o.optString("place"), address = o.optString("address"), note = o.optString("note"),
                    takenAt = o.getLong("takenAt"),
                )
            }
            if (items.isNotEmpty()) dao.insertGeoPhotos(items)
            photoCount += items.size
        }
        Result(shapeMap.size, skipped, photoCount)
    }
}
