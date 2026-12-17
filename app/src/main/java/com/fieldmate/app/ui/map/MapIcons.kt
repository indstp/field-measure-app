package com.fieldmate.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

/** Draws and caches the small bitmaps used as map markers. */
class MapIcons(private val density: Float) {
    private val cache = HashMap<String, BitmapDescriptor>()
    private val textWidthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }

    fun dp(v: Float) = v * density

    /** Screen offset from a selected corner to its move handle, in pixels. */
    val handleOffset get() = dp(48f)
    private val handleRadius get() = dp(20f)
    private val handlePad get() = dp(3f)

    private fun cached(key: String, make: () -> Bitmap): BitmapDescriptor {
        if (cache.size > 400) cache.clear()
        return cache.getOrPut(key) { BitmapDescriptorFactory.fromBitmap(make()) }
    }

    fun vertex(color: Int, selected: Boolean): BitmapDescriptor = cached("v$color$selected") {
        val r = dp(if (selected) 11f else 9f)
        val stroke = dp(if (selected) 4f else 2.5f)
        val size = (2 * (r + stroke)).toInt() + 2
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke
            this.color = if (selected) 0xFFD32F2F.toInt() else color
        })
        bmp
    }

    fun midpoint(color: Int): BitmapDescriptor = cached("m$color") {
        val r = dp(6f)
        val size = (2 * r + dp(4f)).toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xEEFFFFFF.toInt() })
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(1.5f); this.color = color
        })
        bmp
    }

    fun point(color: Int): BitmapDescriptor = cached("p$color") {
        val r = dp(11f)
        val size = (2 * r + dp(6f)).toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        c.drawCircle(cx, cx, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = dp(3f); this.color = Color.WHITE
        })
        c.drawCircle(cx, cx, dp(3.5f), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        bmp
    }

    /** Size of the handle bitmap and where the corner sits inside it (as anchor fractions). */
    val handleAnchor: Float get() = handlePad / handleBitmapSize()
    private fun handleBitmapSize() = handlePad + handleOffset + handleRadius + dp(2f)

    /** A red move handle drawn down-right of the corner, with a thin guide line to it. */
    fun handle(): BitmapDescriptor = cached("handle") {
        val size = handleBitmapSize().toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = handlePad
        val hx = p + handleOffset
        val hy = p + handleOffset
        c.drawLine(p, p, hx, hy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCD32F2F.toInt(); strokeWidth = dp(1.5f)
        })
        c.drawCircle(hx, hy, handleRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6D32F2F.toInt() })
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = dp(2.5f); strokeCap = Paint.Cap.ROUND
        }
        val a = dp(9f); val t = dp(3.5f)
        c.drawLine(hx - a, hy, hx + a, hy, line)
        c.drawLine(hx, hy - a, hx, hy + a, line)
        c.drawLine(hx + a - t, hy - t, hx + a, hy, line); c.drawLine(hx + a - t, hy + t, hx + a, hy, line)
        c.drawLine(hx - a + t, hy - t, hx - a, hy, line); c.drawLine(hx - a + t, hy + t, hx - a, hy, line)
        c.drawLine(hx - t, hy - a + t, hx, hy - a, line); c.drawLine(hx + t, hy - a + t, hx, hy - a, line)
        c.drawLine(hx - t, hy + a - t, hx, hy + a, line); c.drawLine(hx + t, hy + a - t, hx, hy + a, line)
        bmp
    }

    fun edgeLabelWidth(text: String): Float {
        textWidthPaint.textSize = dp(12f)
        return textWidthPaint.measureText(text) + dp(12f)
    }

    /** Dark rounded label for side lengths. */
    fun edgeLabel(text: String): BitmapDescriptor = cached("e$text") {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = dp(12f); isFakeBoldText = true; textAlign = Paint.Align.CENTER
        }
        val w = (tp.measureText(text) + dp(12f)).toInt()
        val h = dp(20f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), dp(4f), dp(4f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1B1B1B.toInt() })
        c.drawText(text, w / 2f, h / 2f + dp(4.3f), tp)
        bmp
    }

    /** White outlined two-line label for saved fields (name and area). */
    fun fieldLabel(title: String, subtitle: String): BitmapDescriptor = cached("f$title\u0000$subtitle") {
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(13f); isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(11f); isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        val w = (maxOf(big.measureText(title), small.measureText(subtitle)) + dp(8f)).toInt().coerceAtLeast(1)
        val h = (dp(13f) + (if (subtitle.isEmpty()) 0f else dp(14f)) + dp(8f)).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        fun outlined(p: Paint, text: String, y: Float) {
            p.style = Paint.Style.STROKE; p.strokeWidth = p.textSize / 4; p.color = 0xDD000000.toInt()
            c.drawText(text, w / 2f, y, p)
            p.style = Paint.Style.FILL; p.color = Color.WHITE
            c.drawText(text, w / 2f, y, p)
        }
        outlined(big, title, dp(15f))
        if (subtitle.isNotEmpty()) outlined(small, subtitle, dp(29f))
        bmp
    }

    /** Red pin for a spot whose coordinates are shown. */
    fun inspectPin(): BitmapDescriptor = cached("inspect") {
        val w = dp(28f).toInt(); val h = dp(38f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = w / 2f - dp(2f)
        val path = android.graphics.Path().apply {
            moveTo(w / 2f, h.toFloat())
            lineTo(w / 2f - r * 0.75f, r * 1.6f)
            lineTo(w / 2f + r * 0.75f, r * 1.6f)
            close()
        }
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD32F2F.toInt() }
        c.drawPath(path, red)
        c.drawCircle(w / 2f, r + dp(2f), r, red)
        c.drawCircle(w / 2f, r + dp(2f), r * 0.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        bmp
    }

    /** Where the pin tip sits horizontally inside a placemark bitmap. */
    val placemarkAnchorX: Float get() = 0f + dp(13f) / placemarkWidthHint
    private var placemarkWidthHint = 1f

    /** Blue map pin with its name beside it, like Google Earth placemarks. */
    fun placemark(name: String, color: Int): BitmapDescriptor {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(13f); isFakeBoldText = true }
        val pinW = dp(26f); val pinH = dp(36f)
        val tw = text.measureText(name)
        val w = (pinW + dp(4f) + tw + dp(6f)).toInt().coerceAtLeast(pinW.toInt())
        placemarkWidthHint = w.toFloat()
        return cached("pm$name$color") {
            val bmp = Bitmap.createBitmap(w, pinH.toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = pinW / 2f
            val r = pinW / 2f - dp(2f)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            val path = android.graphics.Path().apply {
                moveTo(cx, pinH); lineTo(cx - r * 0.75f, r * 1.6f); lineTo(cx + r * 0.75f, r * 1.6f); close()
            }
            c.drawPath(path, fill)
            c.drawCircle(cx, r + dp(2f), r, fill)
            c.drawCircle(cx, r + dp(2f), r * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
            val x = pinW + dp(4f); val y = dp(16f)
            text.style = Paint.Style.STROKE; text.strokeWidth = dp(3f); text.color = 0xDD000000.toInt()
            c.drawText(name, x, y, text)
            text.style = Paint.Style.FILL; text.color = Color.WHITE
            c.drawText(name, x, y, text)
            bmp
        }
    }

    /** A round photo pin: the picture in a white ring with a point at the bottom (a camera badge when there is no picture yet). */
    fun photoPin(id: Long, thumb: Bitmap?): BitmapDescriptor = cached("gp$id${thumb != null}") {
        val r = dp(20f)
        val ring = dp(3f)
        val w = (2 * r + 2 * ring).toInt()
        val h = (w + dp(8f)).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = w / 2f
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        c.drawPath(android.graphics.Path().apply {
            moveTo(cx - dp(7f), cy + r * 0.8f); lineTo(cx, h.toFloat()); lineTo(cx + dp(7f), cy + r * 0.8f); close()
        }, white)
        c.drawCircle(cx, cy, r + ring, white)
        if (thumb != null) {
            val s = minOf(thumb.width, thumb.height)
            val src = android.graphics.Rect((thumb.width - s) / 2, (thumb.height - s) / 2, (thumb.width + s) / 2, (thumb.height + s) / 2)
            val dst = RectF(cx - r, cy - r, cx + r, cy + r)
            c.save()
            c.clipPath(android.graphics.Path().apply { addCircle(cx, cy, r, android.graphics.Path.Direction.CW) })
            c.drawBitmap(thumb, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            c.restore()
        } else {
            c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2E7D32.toInt() })
            // A simple camera: body, lens and top bump.
            c.drawRoundRect(RectF(cx - dp(10f), cy - dp(6f), cx + dp(10f), cy + dp(8f)), dp(2.5f), dp(2.5f), white)
            c.drawRect(RectF(cx - dp(4f), cy - dp(9f), cx + dp(4f), cy - dp(5f)), white)
            c.drawCircle(cx, cy + dp(1f), dp(4.5f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2E7D32.toInt() })
        }
        bmp
    }
}
