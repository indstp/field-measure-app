package com.fieldmate.app.kml

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.fieldmate.app.data.FieldDao
import com.fieldmate.app.data.FolderEntity
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.Geo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ExportFormat(val label: String) {
    ONE_KML("One KML file with everything"),
    SEPARATE_KML("A separate KML file for each shape"),
    ONE_KMZ("One compressed KMZ file"),
}

const val KML_MIME = "application/vnd.google-earth.kml+xml"
const val KMZ_MIME = "application/vnd.google-earth.kmz"

/** Export, share and import of KML/KMZ files. There is no limit on how many files are shared. */
class FileTransfer(private val context: Context, private val dao: FieldDao) {

    private fun exportDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    private suspend fun folderNames(): Map<Long, String> = dao.getFolders().associate { it.id to it.name }

    fun defaultDocumentName(count: Int): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (count == 1) "FieldMate $date" else "FieldMate $count shapes $date"
    }

    /** Builds export files in the app cache. */
    suspend fun buildFiles(shapeIds: List<Long>, format: ExportFormat): List<File> = withContext(Dispatchers.IO) {
        val shapes = dao.getShapes(shapeIds).sortedBy { it.name.lowercase() }
        if (shapes.isEmpty()) return@withContext emptyList()
        val folders = folderNames()
        val dir = exportDir()
        dir.listFiles()?.forEach { it.deleteRecursively() }

        when (format) {
            ExportFormat.ONE_KML -> {
                val name = if (shapes.size == 1) shapes[0].name else defaultDocumentName(shapes.size)
                val file = File(dir, safeFileName(name) + ".kml")
                file.writeText(KmlWriter.write(name, shapes, folders))
                listOf(file)
            }
            ExportFormat.SEPARATE_KML -> {
                val used = HashSet<String>()
                shapes.map { shape ->
                    var base = safeFileName(shape.name)
                    var n = 2
                    while (!used.add(base.lowercase())) base = "${safeFileName(shape.name)} ($n)".also { n++ }
                    File(dir, "$base.kml").apply { writeText(KmlWriter.write(shape.name, listOf(shape), folders)) }
                }
            }
            ExportFormat.ONE_KMZ -> {
                val name = if (shapes.size == 1) shapes[0].name else defaultDocumentName(shapes.size)
                val file = File(dir, safeFileName(name) + ".kmz")
                file.outputStream().use { writeKmz(it, name, shapes, folders) }
                listOf(file)
            }
        }
    }

    /** Writes a single KML or KMZ into a document the user picked (e.g. in Downloads). */
    suspend fun saveTo(uri: Uri, shapeIds: List<Long>, kmz: Boolean) = withContext(Dispatchers.IO) {
        val shapes = dao.getShapes(shapeIds).sortedBy { it.name.lowercase() }
        val folders = folderNames()
        val name = if (shapes.size == 1) shapes[0].name else defaultDocumentName(shapes.size)
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            if (kmz) writeKmz(out, name, shapes, folders)
            else out.write(KmlWriter.write(name, shapes, folders).toByteArray())
        } ?: error("Could not open the file for writing")
    }

    private fun writeKmz(out: OutputStream, name: String, shapes: List<ShapeEntity>, folders: Map<Long, String>) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("doc.kml"))
            zip.write(KmlWriter.write(name, shapes, folders).toByteArray())
            zip.closeEntry()
        }
    }

    /** Opens the Android share sheet with any number of files attached. */
    fun share(files: List<File>) {
        if (files.isEmpty()) return
        val authority = "${context.packageName}.fileprovider"
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, authority, it) })
        val mime = if (files.all { it.extension == "kmz" }) KMZ_MIME else if (files.all { it.extension == "kml" }) KML_MIME else "*/*"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.type = mime
        val clip = ClipData.newRawUri(files[0].name, uris[0])
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        intent.clipData = clip
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(intent, "Share ${files.size} file(s)")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    data class ImportResult(val shapes: Int, val files: Int, val failed: Int)

    /** Imports KML or KMZ files. KML folders become app folders. */
    suspend fun import(uris: List<Uri>): ImportResult = withContext(Dispatchers.IO) {
        var count = 0
        var failed = 0
        val folderIds = dao.getFolders().associate { it.name.lowercase() to it.id }.toMutableMap()
        for (uri in uris) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cannot read")
                val kmlBytes = if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                    extractKml(bytes) ?: error("No KML inside KMZ")
                } else bytes
                val parsed = KmlParser.parse(ByteArrayInputStream(kmlBytes))
                if (parsed.isEmpty()) {
                    failed++
                    continue
                }
                val now = System.currentTimeMillis()
                val entities = parsed.map { p ->
                    val folderId = p.folderName?.let { fname ->
                        folderIds.getOrPut(fname.lowercase()) { dao.insertFolder(FolderEntity(name = fname)) }
                    }
                    ShapeEntity(
                        name = p.name,
                        notes = p.description,
                        type = p.type.name,
                        points = com.fieldmate.app.data.PointCodec.encode(p.points),
                        color = p.color ?: DEFAULT_COLOR,
                        folderId = folderId,
                        tags = p.tags,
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
                count += entities.size
            } catch (e: Exception) {
                failed++
            }
        }
        ImportResult(shapes = count, files = uris.size, failed = failed)
    }

    private fun extractKml(bytes: ByteArray): ByteArray? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.lowercase().endsWith(".kml")) return zip.readBytes()
                entry = zip.nextEntry
            }
        }
        return null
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
    }
}
