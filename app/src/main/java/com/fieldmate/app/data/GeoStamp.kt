package com.fieldmate.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils

/**
 * Draws the location stamp on a photo: a small map with a pin at the bottom left, and a dark box
 * with the place, address, coordinates, date and time, and an optional note.
 */
object GeoStamp {
    data class Info(
        val title: String?,
        val address: String?,
        val coordinates: String,
        val dateTime: String,
        val note: String?,
    )

    fun draw(photo: Bitmap, info: Info, map: Bitmap?) {
        val c = Canvas(photo)
        val w = photo.width.toFloat()
        val h = photo.height.toFloat()
        // Sizes follow the short side so the stamp looks the same on portrait and landscape photos.
        val u = minOf(w, h) / 1080f
        val margin = 22 * u
        val gap = 14 * u
        val pad = 22 * u
        val radius = 18 * u
        val mapSide = if (map != null) 300 * u else 0f

        val boxLeft = margin + if (map != null) mapSide + gap else 0f
        val boxRight = minOf(w - margin, boxLeft + 1150 * u)
        val textWidth = (boxRight - boxLeft - 2 * pad).toInt().coerceAtLeast(10)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 44 * u; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 30 * u }
        val notePaint = TextPaint(bodyPaint).apply { color = 0xFFFFE082.toInt() }

        val layouts = listOfNotNull(
            info.title?.let { layout(it, titlePaint, textWidth, 2) },
            info.address?.let { layout(it, bodyPaint, textWidth, 3) },
            layout(info.coordinates, bodyPaint, textWidth, 1),
            layout(info.dateTime, bodyPaint, textWidth, 2),
            info.note?.let { layout("Note : $it", notePaint, textWidth, 2) },
        )
        val lineGap = 4 * u
        val textHeight = layouts.sumOf { it.height }.toFloat() + lineGap * (layouts.size - 1)
        val boxBottom = h - margin
        val boxTop = boxBottom - textHeight - 2 * pad

        // Dark box behind the text.
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        c.drawRoundRect(RectF(boxLeft, boxTop, boxRight, boxBottom), radius, radius, shade)
        var y = boxTop + pad
        for (l in layouts) {
            c.save(); c.translate(boxLeft + pad, y); l.draw(c); c.restore()
            y += l.height + lineGap
        }

        // "FieldMate" badge above the box, on its right.
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 24 * u }
        val badgeText = "FieldMate GPS Camera"
        val pinW = 18 * u
        val bw = badgePaint.measureText(badgeText) + pinW + 34 * u
        val bh = 44 * u
        val badge = RectF(boxRight - bw, boxTop - 8 * u - bh, boxRight, boxTop - 8 * u)
        c.drawRoundRect(badge, 10 * u, 10 * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1B1B1B.toInt() })
        drawPin(c, badge.left + 12 * u + pinW / 2, badge.centerY(), pinW, 0xFF2E7D32.toInt())
        val fm = badgePaint.fontMetrics
        c.drawText(badgeText, badge.left + 22 * u + pinW, badge.centerY() - (fm.ascent + fm.descent) / 2, badgePaint)

        // Small map, bottom aligned with the box.
        if (map != null) {
            val side = maxOf(mapSide, minOf(boxBottom - boxTop, 360 * u))
            val dst = RectF(margin, boxBottom - side, margin + side, boxBottom)
            val s = minOf(map.width, map.height)
            val src = Rect((map.width - s) / 2, (map.height - s) / 2, (map.width + s) / 2, (map.height + s) / 2)
            c.save()
            c.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
            c.drawBitmap(map, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            c.restore()
            c.drawRoundRect(dst, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3 * u; color = 0xCCFFFFFF.toInt()
            })
        }
    }

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()

    /** A map pin (teardrop with a white dot) centred on [cx], [cy]. */
    private fun drawPin(c: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val r = size / 2
        val top = cy - size * 0.65f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawCircle(cx, top + r, r, p)
        c.drawPath(Path().apply {
            moveTo(cx - r * 0.8f, top + r * 1.5f); lineTo(cx, top + size * 1.3f); lineTo(cx + r * 0.8f, top + r * 1.5f); close()
        }, p)
        c.drawCircle(cx, top + r, r * 0.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
    }
}
