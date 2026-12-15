package com.fieldmate.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.LatLng
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/** Draws every saved field on the map with its name and area, and lets you tap one. */
class SavedShapesOverlay(private val density: Float) : Overlay() {
    var shapes: List<ShapeEntity> = emptyList()
    var hiddenId: Long? = null
    var selectedId: Long? = null
    var tapEnabled: Boolean = true
    var subtitle: (ShapeEntity) -> String = { "" }
    var onTap: (Long?) -> Unit = {}

    private data class Cached(val updatedAt: Long, val points: List<LatLng>)
    private val cache = HashMap<Long, Cached>()

    private fun dp(v: Float) = v * density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val textFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val textStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xDD000000.toInt(); textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; isFakeBoldText = true
    }

    private fun pointsOf(s: ShapeEntity): List<LatLng> {
        val c = cache[s.id]
        if (c != null && c.updatedAt == s.updatedAt) return c.points
        val pts = s.latLngs
        cache[s.id] = Cached(s.updatedAt, pts)
        return pts
    }

    private fun px(pj: Projection, p: LatLng): PointF {
        val pt = pj.toPixels(GeoPoint(p.lat, p.lng), null)
        return PointF(pt.x.toFloat(), pt.y.toFloat())
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val pj = mapView.projection
        val box = mapView.boundingBox
        val showLabels = mapView.zoomLevelDouble >= 13.5
        val w = mapView.width.toFloat(); val h = mapView.height.toFloat()

        for (s in shapes) {
            if (s.id == hiddenId) continue
            val pts = pointsOf(s)
            if (pts.isEmpty()) continue
            // Skip shapes far outside the screen.
            val minLat = pts.minOf { it.lat }; val maxLat = pts.maxOf { it.lat }
            val minLng = pts.minOf { it.lng }; val maxLng = pts.maxOf { it.lng }
            if (maxLat < box.latSouth || minLat > box.latNorth || maxLng < box.lonWest || minLng > box.lonEast) continue

            val p = pts.map { px(pj, it) }
            val sel = s.id == selectedId
            stroke.color = if (sel) 0xFFD32F2F.toInt() else s.color
            stroke.strokeWidth = if (sel) dp(4f) else dp(2.5f)
            when (s.shapeType) {
                ShapeType.AREA, ShapeType.DISTANCE -> {
                    val path = Path()
                    path.moveTo(p[0].x, p[0].y)
                    for (i in 1 until p.size) path.lineTo(p[i].x, p[i].y)
                    if (s.shapeType == ShapeType.AREA) {
                        path.close()
                        fill.color = (s.color and 0x00FFFFFF) or (if (sel) 0x88000000.toInt() else 0x66000000)
                        canvas.drawPath(path, fill)
                    }
                    canvas.drawPath(path, stroke)
                }
                ShapeType.POINT -> {
                    fill.color = s.color
                    canvas.drawCircle(p[0].x, p[0].y, dp(9f), fill)
                    stroke.color = Color.WHITE; stroke.strokeWidth = dp(2.5f)
                    canvas.drawCircle(p[0].x, p[0].y, dp(9f), stroke)
                }
            }

            if (showLabels || sel) {
                val cx = p.sumOf { it.x.toDouble() }.toFloat() / p.size
                val cy = p.sumOf { it.y.toDouble() }.toFloat() / p.size + if (s.shapeType == ShapeType.POINT) dp(24f) else 0f
                if (cx < -200 || cx > w + 200 || cy < -100 || cy > h + 100) continue
                drawLabel(canvas, s.name, cx, cy, dp(13f))
                val sub = subtitle(s)
                if (sub.isNotEmpty()) drawLabel(canvas, sub, cx, cy + dp(15f), dp(11f))
            }
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, x: Float, y: Float, size: Float) {
        textFill.textSize = size
        textStroke.textSize = size
        textStroke.strokeWidth = size / 4
        canvas.drawText(text, x, y, textStroke)
        canvas.drawText(text, x, y, textFill)
    }

    /** Finds the saved shape under a screen position, smallest area first. */
    private fun hit(pj: Projection, x: Float, y: Float): Long? {
        val candidates = mutableListOf<ShapeEntity>()
        for (s in shapes) {
            if (s.id == hiddenId) continue
            val pts = pointsOf(s)
            if (pts.isEmpty()) continue
            val p = pts.map { px(pj, it) }
            val inside = when (s.shapeType) {
                ShapeType.AREA -> p.size >= 3 && pointInPolygon(x, y, p)
                ShapeType.DISTANCE -> p.zipWithNext().any { (a, b) -> segmentDistance(x, y, a, b) < dp(16f) }
                ShapeType.POINT -> hypot(x - p[0].x, y - p[0].y) < dp(24f)
            }
            if (inside) candidates.add(s)
        }
        return candidates.minByOrNull { if (it.shapeType == ShapeType.AREA) it.areaSqM else -1.0 }?.id
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        if (!isEnabled || !tapEnabled) return false
        val id = hit(mapView.projection, e.x, e.y)
        onTap(id)
        return id != null
    }

    private fun pointInPolygon(x: Float, y: Float, p: List<PointF>): Boolean {
        var inside = false
        var j = p.size - 1
        for (i in p.indices) {
            val pi = p[i]; val pj = p[j]
            if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y) + pi.x) inside = !inside
            j = i
        }
        return inside
    }

    private fun segmentDistance(x: Float, y: Float, a: PointF, b: PointF): Float {
        val dx = b.x - a.x; val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(x - (a.x + t * dx), y - (a.y + t * dy))
    }
}
