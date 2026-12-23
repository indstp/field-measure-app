package com.fieldmate.app.formats

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.PhotoStore
import com.fieldmate.app.data.PlacemarkEntity
import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.data.SettingsStore
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.Tags
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.kml.KmlWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Result of an export: files to attach, or plain text to send. */
sealed interface ExportResult {
    data class Files(val files: List<File>, val mime: String) : ExportResult
    data class Text(val text: String) : ExportResult
}

/** One file chosen for import and what was found in it. */
data class ParsedFile(
    val name: String,
    val shapes: List<ParsedShape>,
    val error: String?,
    /** Set for a map PDF: its plots are looked up on the map instead of imported all at once. */
    val plotMap: PlotMap? = null,
)

/** Where imported shapes should go. */
sealed interface FolderChoice {
    data object KeepFromFile : FolderChoice
    data object None : FolderChoice
    data class Existing(val id: Long) : FolderChoice
    data class New(val name: String) : FolderChoice
}

/** Which placemarks go into an export: the saved ones, and/or a numbered one on every corner. */
data class PlacemarkOptions(val saved: Boolean = true, val corners: Boolean = false)

/**
 * Numbered placemarks ("1", "2", …) for every corner of [shape] that has no saved corner placemark yet.
 * They are only used for the export and are not stored.
 */
fun cornerPlacemarks(shape: ShapeEntity, saved: List<PlacemarkEntity>): List<PlacemarkEntity> {
    if (shape.shapeType == ShapeType.POINT) return emptyList()
    val taken = saved.mapNotNull { it.cornerIndex }.toSet()
    val pts = shape.latLngs
    return pts.indices.filter { it !in taken }.map { i ->
        PlacemarkEntity(
            id = 4_000_000_000_000L + shape.id * 10_000L + i,
            shapeId = shape.id, name = "${i + 1}", lat = pts[i].lat, lng = pts[i].lng,
            sortOrder = i, cornerIndex = i,
        )
    }
}

/** Export, share and import in many formats. There is no limit on how many shapes are shared. */
class FileTransfer(
    private val context: Context,
    private val dao: FieldDao,
    val settings: SettingsStore,
    private val photos: PhotoStore? = null,
) {

    private fun exportDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    fun defaultDocumentName(count: Int): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (count == 1) "FieldMate $date" else "FieldMate $count shapes $date"
    }

    private suspend fun load(ids: List<Long>, withPlacemarks: Boolean = true, cornerNumbers: Boolean = false): List<ExportShape> {
        val folders = dao.getFolders().associate { it.id to it.name }
        val pms = if (withPlacemarks || cornerNumbers) dao.getPlacemarks(ids).groupBy { it.shapeId } else emptyMap()
        return dao.getShapes(ids).sortedBy { it.name.lowercase() }
            .map { shape ->
                val saved = pms[shape.id].orEmpty()
                val kept = if (withPlacemarks) saved else emptyList()
                val extra = if (cornerNumbers) cornerPlacemarks(shape, saved) else emptyList()
                ExportShape(shape, shape.folderId?.let { id -> folders[id] }, kept + extra)
            }
            .filter { it.points.isNotEmpty() }
    }

    /** Fields plus their placemarks as marker shapes (PDF and images draw placemarks on the field instead). */
    private fun expand(shapes: List<ExportShape>, format: ExportFormat): List<ExportShape> =
        if (format == ExportFormat.PDF || format == ExportFormat.IMAGE) shapes
        else shapes.flatMap { listOf(it) + placemarkShapes(it) }

    suspend fun placemarkCount(ids: List<Long>): Int = withContext(Dispatchers.IO) { dao.getPlacemarks(ids).size }

    /** Shares only the placemarks of one field. */
    suspend fun exportPlacemarks(shapeId: Long, format: ExportFormat): ExportResult = withContext(Dispatchers.IO) {
        val field = load(listOf(shapeId)).firstOrNull() ?: return@withContext ExportResult.Files(emptyList(), format.mime)
        val points = placemarkShapes(field)
        if (points.isEmpty()) return@withContext ExportResult.Files(emptyList(), format.mime)
        if (format == ExportFormat.LINK) return@withContext ExportResult.Text(TextWriters.links(points, settings.settings.value))
        val dir = exportDir()
        dir.listFiles()?.forEach { it.deleteRecursively() }
        val name = "${field.name} placemarks"
        val content = if (format == ExportFormat.PDF || format == ExportFormat.IMAGE) listOf(field) else points
        val file = File(dir, safeFileName(name) + "." + format.extension)
        file.writeBytes(bytesFor(format, content, name))
        ExportResult.Files(listOf(file), format.mime)
    }

    /** Builds the bytes of one export file for the given shapes. */
    private suspend fun bytesFor(format: ExportFormat, shapes: List<ExportShape>, docName: String): ByteArray {
        val s = settings.settings.value
        return when (format) {
            ExportFormat.KMZ -> kmzWithPhotos(docName, shapes)
            ExportFormat.PDF -> ByteArrayOutputStream().also { ReportDrawing.pdf(shapes, s, it, photoFiles(shapes)) }.toByteArray()
            ExportFormat.KML -> KmlWriter.write(docName, shapes.map { it.shape }, folderMap(shapes)).toByteArray()
            ExportFormat.GEOJSON -> TextWriters.geoJson(shapes).toByteArray()
            ExportFormat.SHAPEFILE -> BinaryWriters.shapefileZip(shapes, safeFileName(docName).replace(' ', '_'))
            ExportFormat.CSV -> ("﻿" + TextWriters.csv(shapes)).toByteArray()
            ExportFormat.CORNERS_CSV -> ("﻿" + TextWriters.cornersCsv(shapes)).toByteArray()
            ExportFormat.EXCEL -> BinaryWriters.xlsx(shapes)
            ExportFormat.TXT -> TextWriters.report(shapes, s).toByteArray()
            ExportFormat.GPX -> TextWriters.gpx(shapes).toByteArray()
            ExportFormat.DXF -> TextWriters.dxf(shapes).toByteArray()
            ExportFormat.IMAGE -> ReportDrawing.png(shapes[0], s)
            ExportFormat.WKT -> TextWriters.wktFile(shapes).toByteArray()
            ExportFormat.LINK -> TextWriters.links(shapes, s).toByteArray()
        }
    }

    /** Photos of the exported fields, by field id. */
    private suspend fun photoFiles(shapes: List<ExportShape>): Map<Long, List<File>> {
        val store = photos ?: return emptyMap()
        val ids = shapes.map { it.shape.id }.filter { it > 0 }
        if (ids.isEmpty()) return emptyMap()
        return dao.getPhotos(ids).groupBy({ it.shapeId }, { store.file(it.fileName) }).mapValues { (_, f) -> f.filter { it.exists() } }
    }

    /** KMZ = doc.kml plus the fields' photos in a photos/ folder, shown in each field's balloon. */
    private suspend fun kmzWithPhotos(docName: String, shapes: List<ExportShape>): ByteArray {
        val files = photoFiles(shapes)
        val paths = files.mapValues { (_, list) -> list.map { "photos/" + it.name } }
        val kml = KmlWriter.write(docName, shapes.map { it.shape }, folderMap(shapes), paths).toByteArray()
        val entries = listOf("doc.kml" to kml) + files.values.flatten().map { "photos/" + it.name to it.readBytes() }
        return zipOf(*entries.toTypedArray())
    }

    private fun folderMap(shapes: List<ExportShape>): Map<Long, String> =
        shapes.mapNotNull { e -> e.shape.folderId?.let { id -> e.folder?.let { id to it } } }.toMap()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip -> entries.forEach { (n, b) -> zip.putNextEntry(ZipEntry(n)); zip.write(b); zip.closeEntry() } }
        return out.toByteArray()
    }

    /**
     * Exports shapes. With [separate], formats that allow it produce one file per shape.
     * Images are always one picture per shape.
     */
    suspend fun export(ids: List<Long>, format: ExportFormat, separate: Boolean, options: PlacemarkOptions = PlacemarkOptions()): ExportResult = withContext(Dispatchers.IO) {
        val shapes = load(ids, options.saved, options.corners)
        if (shapes.isEmpty()) return@withContext ExportResult.Files(emptyList(), format.mime)
        if (format == ExportFormat.LINK) return@withContext ExportResult.Text(TextWriters.links(expand(shapes, format), settings.settings.value))

        val dir = exportDir()
        dir.listFiles()?.forEach { it.deleteRecursively() }
        val used = HashSet<String>()
        fun file(base: String, ext: String): File {
            var name = safeFileName(base)
            var n = 2
            while (!used.add("$name.$ext".lowercase())) name = "${safeFileName(base)} (${n++})"
            return File(dir, "$name.$ext")
        }
        val suffix = if (format == ExportFormat.SHAPEFILE) " shapefile" else if (format == ExportFormat.CORNERS_CSV) " corners" else ""
        val perShape = format == ExportFormat.IMAGE || (separate && format.canSplit && shapes.size > 1)
        val files = if (perShape) {
            shapes.map { s -> file(s.name + suffix, format.extension).apply { writeBytes(bytesFor(format, expand(listOf(s), format), s.name)) } }
        } else {
            val name = if (shapes.size == 1) shapes[0].name else defaultDocumentName(shapes.size)
            listOf(file(name + suffix, format.extension).apply { writeBytes(bytesFor(format, expand(shapes, format), name)) })
        }
        ExportResult.Files(files, format.mime)
    }

    fun suggestedFileName(ids: List<Long>, names: List<String>, format: ExportFormat): String {
        val base = if (names.size == 1) names[0] else defaultDocumentName(ids.size)
        return safeFileName(base) + "." + format.extension
    }

    /** Writes one combined export file into a document the user picked (for example in Downloads). */
    suspend fun saveTo(uri: Uri, ids: List<Long>, format: ExportFormat, options: PlacemarkOptions = PlacemarkOptions()) = withContext(Dispatchers.IO) {
        val shapes = load(ids, options.saved, options.corners)
        val name = if (shapes.size == 1) shapes[0].name else defaultDocumentName(shapes.size)
        val bytes = if (format == ExportFormat.IMAGE && shapes.size > 1) {
            zipOf(*shapes.map { safeFileName(it.name) + ".png" to ReportDrawing.png(it, settings.settings.value) }.toTypedArray())
        } else bytesFor(format, expand(shapes, format), name)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: error("Could not open the file for writing")
    }

    /** Opens the Android share sheet with any number of files, or with text. */
    fun share(result: ExportResult) {
        val intent = when (result) {
            is ExportResult.Text -> Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, result.text)
            is ExportResult.Files -> {
                if (result.files.isEmpty()) return
                val authority = "${context.packageName}.fileprovider"
                val uris = ArrayList(result.files.map { FileProvider.getUriForFile(context, authority, it) })
                val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                i.type = result.mime
                val clip = ClipData.newRawUri(result.files[0].name, uris[0])
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                i.clipData = clip
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val title = if (result is ExportResult.Files) "Share ${result.files.size} file(s)" else "Share"
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------------- Import ----------------

    /** Reads every chosen file and lists the shapes found, without saving anything. */
    suspend fun parse(uris: List<Uri>): List<ParsedFile> = withContext(Dispatchers.IO) {
        uris.map { uri ->
            val name = displayName(uri) ?: uri.lastPathSegment ?: "file"
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the file")
                if (PdfPlotReader.isPdf(bytes)) return@map ParsedFile(name, emptyList(), null, PdfPlotReader.read(bytes))
                val shapes = Readers.read(name, bytes).filter { it.points.isNotEmpty() }
                ParsedFile(name, shapes, if (shapes.isEmpty()) "No shapes found" else null)
            } catch (e: Readers.UnsupportedFile) {
                ParsedFile(name, emptyList(), e.message)
            } catch (e: Exception) {
                ParsedFile(name, emptyList(), "Could not read this file (${e.javaClass.simpleName})")
            }
        }
    }

    /** Saves the chosen shapes. Returns how many were saved. */
    suspend fun importShapes(items: List<ParsedShape>, folder: FolderChoice, extraTags: String): Int = withContext(Dispatchers.IO) {
        val folderIds = dao.getFolders().associate { it.name.lowercase() to it.id }.toMutableMap()
        val fixedFolder: Long? = when (folder) {
            is FolderChoice.Existing -> folder.id
            is FolderChoice.New -> folderIds.getOrPut(folder.name.trim().lowercase()) { dao.insertFolder(FolderEntity(name = folder.name.trim())) }
            else -> null
        }
        val extra = Tags.parse(extraTags)
        val now = System.currentTimeMillis()
        val entities = items.map { p ->
            val folderId = when (folder) {
                FolderChoice.KeepFromFile -> p.folderName?.let { fname ->
                    folderIds.getOrPut(fname.lowercase()) { dao.insertFolder(FolderEntity(name = fname)) }
                }
                FolderChoice.None -> null
                else -> fixedFolder
            }
            val tags = Tags.parse(p.tags) + extra.filter { e -> Tags.parse(p.tags).none { it.equals(e, ignoreCase = true) } }
            ShapeEntity(
                name = p.name,
                notes = p.description,
                type = p.type.name,
                points = PointCodec.encode(p.points),
                color = p.color ?: DEFAULT_COLOR,
                folderId = folderId,
                tags = Tags.join(tags),
                owner = p.owner, crop = p.crop, surveyNo = p.surveyNo,
                areaSqM = if (p.type == ShapeType.AREA) Geo.area(p.points) else 0.0,
                lengthM = when (p.type) {
                    ShapeType.AREA -> Geo.perimeter(p.points)
                    ShapeType.DISTANCE -> Geo.pathLength(p.points)
                    ShapeType.POINT -> 0.0
                },
                createdAt = now,
                updatedAt = now,
            )
        }
        dao.insertShapes(entities)
        entities.size
    }

    /** Keys used to spot shapes that are already in the library. */
    suspend fun existingKeys(): Set<String> = withContext(Dispatchers.IO) {
        dao.getAllShapes().map { duplicateKey(it.name, it.latLngs) }.toSet()
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    companion object {
        const val DEFAULT_COLOR = 0xFF2E7D32.toInt()

        fun safeFileName(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().take(80).ifEmpty { "shape" }

        fun duplicateKey(name: String, points: List<com.fieldmate.app.geo.LatLng>): String =
            name.trim().lowercase() + "|" + points.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lat, it.lng) }
    }
}
