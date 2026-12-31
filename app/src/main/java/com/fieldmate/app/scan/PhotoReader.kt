package com.fieldmate.app.scan

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads coordinates from a photo with Google ML Kit. It runs on the phone, works offline and costs nothing. */
object PhotoReader {
    /** Coordinates in the photo, in the order they are on the paper. Tries the photo sideways and upside down too. */
    suspend fun read(photo: Bitmap, onRows: (List<String>) -> Unit = {}): List<ScanPoint> = withContext(Dispatchers.IO) {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { reader ->
            for (turn in intArrayOf(0, 90, 270, 180)) {
                val text = Tasks.await(reader.process(InputImage.fromBitmap(photo, turn)))
                val pieces = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                    val c = line.cornerPoints ?: return@mapNotNull null
                    // The true height of the letters, also when the line leans.
                    val h = Math.hypot((c[3].x - c[0].x).toDouble(), (c[3].y - c[0].y).toDouble())
                    ScanText(line.text, c.sumOf { it.x } / 4.0, c.sumOf { it.y } / 4.0, h, line.angle.toDouble())
                }
                val rows = CoordScan.rows(pieces)
                onRows(rows)
                val points = CoordScan.parse(rows)
                if (points.isNotEmpty()) return@use points
            }
            emptyList()
        }
    }
}
