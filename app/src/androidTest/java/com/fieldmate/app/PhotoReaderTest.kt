package com.fieldmate.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fieldmate.app.scan.PhotoReader
import com.fieldmate.app.scan.ScanPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reads made-up papers with the real text recognition. Run on an emulator or phone. */
@RunWith(AndroidJUnit4::class)
class PhotoReaderTest {
    private fun paper(name: String): Bitmap =
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { BitmapFactory.decodeStream(it) }

    private val corners = listOf(
        29.607312 to 79.664312, 29.607518 to 79.664835, 29.607106 to 79.664970, 29.606954 to 79.664421, 29.607088 to 79.664205,
    )

    private fun check(what: String, bmp: Bitmap, tolerance: Double) {
        var read = ""
        val got: List<ScanPoint> = runBlocking { PhotoReader.read(bmp) { rows -> read += rows.joinToString("\n", "\n") } }
        assertEquals("$what: $got$read", corners.size, got.size)
        corners.zip(got).forEach { (want, p) ->
            assertTrue("$what: wanted $want, read $p$read", p.lat != null && p.lng != null &&
                Math.abs(p.lat!! - want.first) < tolerance && Math.abs(p.lng!! - want.second) < tolerance)
        }
    }

    @Test fun decimalTable() = check("decimal", paper("decimal.jpg"), 1e-7)
    @Test fun degreesMinutesSeconds() = check("dms", paper("dms.jpg"), 2e-6)
    @Test fun tiltedAndBlurred() = check("tilted", paper("tilted.jpg"), 1e-7)

    @Test fun sideways() {
        val p = paper("decimal.jpg")
        check("sideways", Bitmap.createBitmap(p, 0, 0, p.width, p.height, Matrix().apply { postRotate(90f) }, true), 1e-7)
    }
}
